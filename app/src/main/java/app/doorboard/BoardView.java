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
    }

    /** After this long without a touch, the hourly forecast slides back to the current hour. */
    private static final long SCROLL_BACK_AFTER = 60000L;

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

    private final Runnable scrollBack = new Runnable() {
        @Override
        public void run() {
            if (scroll <= 0f) return;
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

    void setDaily(Daily.Song s, boolean[][] code) {
        painter.songTitle = s == null ? null : s.title;
        painter.songArtist = s == null ? null : s.artist;
        painter.songTag = s == null ? null : s.tag;
        painter.qr = code;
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
        painter.draw(c, w, h);
        scroll = painter.scroll;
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
                canDrag = !painter.dimmed && painter.maxScroll > 0f
                        && painter.hoursArea.contains(designX(downX), designY(downY));
                if (canDrag) {
                    scroller.forceFinished(true);
                    removeCallbacks(scrollBack);
                    dragFromScroll = scroll;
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
                        dragFromScroll = scroll;
                    }
                    if (dragging) setScroll(dragFromScroll - (e.getX() - downX) / painter.scale);
                }
                break;
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    velocity.addMovement(e);
                    velocity.computeCurrentVelocity(1000);
                    int vx = Math.round(-velocity.getXVelocity() / painter.scale);
                    scroller.fling(Math.round(scroll), 0, vx, 0, 0, Math.round(painter.maxScroll), 0, 0);
                    postInvalidateOnAnimation();
                    listener.onBoardTapped();
                } else if (Math.abs(e.getX() - downX) < slop && Math.abs(e.getY() - downY) < slop) {
                    performClick();
                    if (!painter.dimmed && painter.gearArea.contains(designX(e.getX()), designY(e.getY()))) {
                        listener.onSettingsTapped();
                    } else {
                        listener.onBoardTapped();
                    }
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

    private void endDrag() {
        if (velocity != null) {
            velocity.recycle();
            velocity = null;
        }
        dragging = false;
        if (canDrag) {
            removeCallbacks(scrollBack);
            postDelayed(scrollBack, SCROLL_BACK_AFTER);
        }
        canDrag = false;
    }

    private void setScroll(float s) {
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
        super.onDetachedFromWindow();
    }
}
