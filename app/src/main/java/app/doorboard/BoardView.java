package app.doorboard;

import android.content.Context;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.widget.OverScroller;

/** The board on screen. Drawing is done by Painter; this class handles touch and the sideways scroll. */
final class BoardView extends View {

    interface Listener {
        void onSettingsTapped();

        void onBoardTapped();

        void onNotesTapped();
    }

    /** After this long without a touch, the hourly forecast slides back to the current hour. */
    private static final long SCROLL_BACK_AFTER = 60000L;
    /** And the price pop-up closes. */
    private static final long POPUP_CLOSE_AFTER = 60000L;

    private final Listener listener;
    private final Painter painter = new Painter();
    private final OverScroller scroller;
    private VelocityTracker velocity;
    private float scroll;
    private float dragFromScroll;
    private float downX;
    private float downY;
    private boolean canDrag;
    private boolean dragging;
    /** True while a drag or fling moves the price pop-up rather than the hourly forecast. */
    private boolean popupDrag;
    private float popupScroll;

    private final Runnable closePopup = new Runnable() {
        @Override
        public void run() {
            setPopup(false);
        }
    };

    private final Runnable scrollBack = new Runnable() {
        @Override
        public void run() {
            if (scroll <= 0f) return;
            if (painter.powerOpen) {
                postDelayed(this, SCROLL_BACK_AFTER);
                return;
            }
            popupDrag = false;
            scroller.forceFinished(true);
            scroller.startScroll(Math.round(scroll), 0, -Math.round(scroll), 0, 700);
            postInvalidateOnAnimation();
        }
    };

    BoardView(Context c, Listener listener, Fonts fonts) {
        super(c);
        this.listener = listener;
        painter.fonts = fonts;
        scroller = new OverScroller(c);
    }

    void setTheme(Theme t) {
        if (painter.theme != t) {
            painter.theme = t;
            invalidate();
        }
    }

    void setLocation(double lat, double lon) {
        painter.lat = lat;
        painter.lon = lon;
    }

    void setWeather(Wx.Forecast f, Wx.Nowcast n, boolean ready, String status, String place) {
        painter.forecast = f;
        painter.nowcast = n;
        painter.weatherReady = ready;
        painter.status = status == null ? "" : status;
        painter.place = place == null ? "" : place;
        invalidate();
    }

    void setNotes(String text) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (String l : text.split("\n")) {
            String t = l.trim();
            if (t.length() > 0) lines.add(t);
        }
        if (lines.equals(painter.notes)) return;
        painter.notes = lines;
        invalidate();
    }

    void setRide(java.util.List<Ride.Leg> legs) {
        painter.ride = legs;
        invalidate();
    }

    void setPower(Prices.Day day, boolean on, String status) {
        painter.power = day;
        painter.powerOn = on;
        painter.powerStatus = status;
        invalidate();
    }

    void setBattery(int percent, boolean charging) {
        boolean before = painter.lowBattery();
        painter.battery = percent;
        painter.charging = charging;
        if (before != painter.lowBattery() || painter.lowBattery()) invalidate();
    }

    void setDimmed(boolean d) {
        if (d != painter.dimmed) {
            painter.dimmed = d;
            if (d) {
                setPopup(false);
                removeCallbacks(scrollBack);
                scroller.forceFinished(true);
                scroll = 0f;
            }
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;
        painter.now = System.currentTimeMillis();
        painter.scroll = scroll;
        painter.popupScroll = popupScroll;
        painter.draw(c, w, h);
        scroll = painter.scroll;
        popupScroll = painter.popupScroll;
    }

    // ---- Touch ----

    private float designX(float x) {
        return (x - painter.ox) / painter.scale;
    }

    private float designY(float y) {
        return (y - painter.oy) / painter.scale;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float slop = getHeight() * 0.04f;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                dragging = false;
                if (painter.powerOpen) {
                    popupDrag = true;
                    canDrag = painter.popupTab == 0 && painter.popupMax > 0f
                            && painter.chartArea.contains(designX(downX), designY(downY));
                    removeCallbacks(closePopup);
                } else {
                    popupDrag = false;
                    canDrag = !painter.dimmed && painter.maxScroll > 0f
                            && painter.hoursArea.contains(designX(downX), designY(downY));
                }
                if (canDrag) {
                    scroller.forceFinished(true);
                    if (!popupDrag) removeCallbacks(scrollBack);
                    dragFromScroll = popupDrag ? popupScroll : scroll;
                    velocity = VelocityTracker.obtain();
                    velocity.addMovement(e);
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (canDrag) {
                    velocity.addMovement(e);
                    if (!dragging && Math.abs(e.getX() - downX) > slop * 0.5f) {
                        dragging = true;
                        downX = e.getX();
                        dragFromScroll = popupDrag ? popupScroll : scroll;
                    }
                    if (dragging) setScroll(dragFromScroll - (e.getX() - downX) / painter.scale);
                }
                break;
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    velocity.addMovement(e);
                    velocity.computeCurrentVelocity(1000);
                    int vx = Math.round(-velocity.getXVelocity() / painter.scale);
                    float from = popupDrag ? popupScroll : scroll;
                    float max = popupDrag ? painter.popupMax : painter.maxScroll;
                    scroller.fling(Math.round(from), 0, vx, 0, 0, Math.round(max), 0, 0);
                    postInvalidateOnAnimation();
                    listener.onBoardTapped();
                } else if (Math.abs(e.getX() - downX) < slop && Math.abs(e.getY() - downY) < slop) {
                    performClick();
                    onTap(designX(e.getX()), designY(e.getY()));
                }
                endDrag();
                break;
            case MotionEvent.ACTION_CANCEL:
                endDrag();
                break;
            default:
                break;
        }
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void onTap(float x, float y) {
        if (painter.powerOpen) {
            if (painter.closeArea.contains(x, y) || !painter.panelArea.contains(x, y)) {
                setPopup(false);
            } else if (painter.tabTimeline.contains(x, y) || painter.tabWash.contains(x, y)) {
                int tab = painter.tabTimeline.contains(x, y) ? 0 : 1;
                if (tab != painter.popupTab) {
                    painter.popupTab = tab;
                    popupScroll = 0f;
                    painter.selected = 0L;
                    invalidate();
                }
            } else if (painter.popupTab == 0 && painter.chartArea.contains(x, y)) {
                long hour = painter.hourAt(x);
                if (hour != 0L) {
                    painter.selected = hour;
                    invalidate();
                }
            }
            listener.onBoardTapped();
            return;
        }
        if (painter.dimmed) {
            listener.onBoardTapped();
            return;
        }
        if (painter.gearArea.contains(x, y)) {
            listener.onSettingsTapped();
            return;
        }
        if (painter.notesArea.contains(x, y)) {
            listener.onNotesTapped();
            return;
        }
        if (painter.powerArea.contains(x, y) && painter.powerOn && painter.power != null) setPopup(true);
        listener.onBoardTapped();
    }

    private void setPopup(boolean open) {
        removeCallbacks(closePopup);
        if (open) {
            scroller.forceFinished(true);
            popupScroll = 0f;
            painter.selected = 0L;
            painter.popupTab = 0;
            postDelayed(closePopup, POPUP_CLOSE_AFTER);
        }
        if (painter.powerOpen != open) {
            painter.powerOpen = open;
            invalidate();
        }
    }

    private void endDrag() {
        if (velocity != null) {
            velocity.recycle();
            velocity = null;
        }
        dragging = false;
        if (popupDrag) {
            if (painter.powerOpen) postDelayed(closePopup, POPUP_CLOSE_AFTER);
        } else if (canDrag) {
            removeCallbacks(scrollBack);
            postDelayed(scrollBack, SCROLL_BACK_AFTER);
        }
        canDrag = false;
    }

    private void setScroll(float s) {
        if (popupDrag) {
            float clamped = Math.max(0f, Math.min(painter.popupMax, s));
            if (clamped != popupScroll) {
                popupScroll = clamped;
                invalidate();
            }
            return;
        }
        float clamped = Math.max(0f, Math.min(painter.maxScroll, s));
        if (clamped != scroll) {
            scroll = clamped;
            invalidate();
        }
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            setScroll(scroller.getCurrX());
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(scrollBack);
        removeCallbacks(closePopup);
        super.onDetachedFromWindow();
    }
}
