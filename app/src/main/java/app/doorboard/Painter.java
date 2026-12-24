package app.doorboard;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Draws the whole board in a fixed 1280 x 800 design space, scaled to fit the screen.
 * Uses only drawing classes, so it can be checked off the tablet.
 */
final class Painter {
    static final float W = 1280f;
    static final float H = 800f;
    private static final double RAIN_THRESHOLD = 0.1;
    private static final int HOURS = 24;
    private static final int VISIBLE_HOURS = 8;
    /** The left column (hours, song) ends here; the ride and power cards fill the rest. */
    private static final float LEFT_END = 820f;
    private static final float RIGHT = 840f;
    private static final float HX = 72f;
    private static final float HW = LEFT_END - 32f - HX;
    private static final int WHITE = 0xFFFFFFFF;

    // What to show. Set by BoardView before each draw.
    Theme theme = Theme.DUSK;
    Fonts fonts;
    long now;
    boolean weatherReady;
    Wx.Forecast forecast;
    Wx.Nowcast nowcast;
    String place = "";
    String status = "";
    double lat = 55.72;
    double lon = 12.54;
    /** Things to remember, one per item. */
    List<String> notes = new ArrayList<>();
    int battery = -1;
    boolean charging = true;
    boolean dimmed;
    float scroll;
    List<Ride.Leg> ride;
    Prices.Day power;
    /** False when the person has switched the power card off. */
    boolean powerOn = true;
    String powerStatus;
    /** The price pop-up: open or not, how far it's swiped, and which hour is picked (0 = the current one). */
    boolean powerOpen;
    float popupScroll;
    long selected;
    /** Which page of the price pop-up shows: 0 = timeline, 1 = when to wash. */
    int popupTab = 0;
    final RectF tabTimeline = new RectF(112f, 76f, 268f, 132f);
    final RectF tabWash = new RectF(276f, 76f, 476f, 132f);

    // Results of the last draw, in design units except scale and offsets.
    float scale = 1f;
    float ox;
    float oy;
    float maxScroll;
    final RectF hoursArea = new RectF(0f, 356f, LEFT_END + 10f, 606f);
    final RectF gearArea = new RectF();
    final RectF notesArea = new RectF();
    final RectF powerArea = new RectF(RIGHT, 552f, 1240f, 764f);
    final RectF panelArea = new RectF(80f, 60f, 1200f, 740f);
    final RectF chartArea = new RectF(80f, 232f, 1200f, 660f);
    final RectF closeArea = new RectF(1110f, 60f, 1200f, 140f);
    float popupMax;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();
    private final SimpleDateFormat clockFmt = new SimpleDateFormat("HH:mm", Locale.ENGLISH);
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH);
    private final SimpleDateFormat hourFmt = new SimpleDateFormat("HH", Locale.ENGLISH);
    private final SimpleDateFormat dayFmt = new SimpleDateFormat("EEE", Locale.ENGLISH);
    private final SimpleDateFormat washDateFmt = new SimpleDateFormat("EEE d MMM", Locale.ENGLISH);
    private final Calendar cal = Calendar.getInstance();

    boolean lowBattery() {
        return battery >= 0 && battery < 20 && !charging;
    }

    void draw(Canvas c, int width, int height) {
        scale = Math.min(width / W, height / H);
        ox = (width - W * scale) / 2f;
        oy = (height - H * scale) / 2f;
        Theme t = theme;
        p.setShader(null);
        p.setPathEffect(null);

        if (dimmed) {
            c.drawColor(0xFF0B0C10);
            c.save();
            c.translate(ox, oy);
            c.scale(scale, scale);
            drawDim(c, t);
            c.restore();
            return;
        }

        if (t.sky) {
            int[] g = Sky.colors(lat, lon, now, currentSymbol());
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0f, 0f, 0f, height, g, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0f, 0f, width, height, p);
            p.setShader(null);
        } else {
            c.drawColor(t.bg);
        }

        c.save();
        c.translate(ox, oy);
        c.scale(scale, scale);
        drawClock(c, t);
        if (weatherReady && (forecast != null || nowcast != null)) {
            drawNow(c, t);
            drawRain(c, t);
        } else {
            drawWeatherMessage(c, t);
        }
        drawHours(c, t);
        drawNotes(c, t);
        drawRide(c, t);
        drawPower(c, t);
        if (powerOpen) drawPricePopup(c, t);
        c.restore();
    }

    // ---- Sections ----

    private void drawDim(Canvas c, Theme t) {
        Date d = new Date(now);
        text(c, clockFmt.format(d), W / 2f, 440f, 208f, font(t.clockFont), 0xFF5C6067, Paint.Align.CENTER);
        text(c, dateFmt.format(d), W / 2f, 500f, 29f, font(t.bodyFont), 0xFF45484E, Paint.Align.CENTER);
        if (lowBattery()) {
            text(c, "Battery " + battery + "% \u00B7 plug in before you leave", W / 2f, 548f, 22f,
                    font(t.boldFont), 0xFFA33A3D, Paint.Align.CENTER);
        } else if (battery >= 0) {
            text(c, "Battery " + battery + "%" + (charging ? " \u00B7 charging" : ""), W / 2f, 548f, 18f,
                    font(t.bodyFont), 0xFF45484E, Paint.Align.CENTER);
        }
    }

    private void drawClock(Canvas c, Theme t) {
        Date d = new Date(now);
        text(c, clockFmt.format(d), 38f, 42f + 0.86f * t.clockSize, t.clockSize, font(t.clockFont), t.fg, Paint.Align.LEFT);
        fit(c, dateFmt.format(d), 40f, 205f, 380f, 26f, font(t.bodyFont), t.fg);
        String line = place == null ? "" : place;
        if (status != null && status.length() > 0) line = line.length() > 0 ? line + "  \u00B7  " + status : status;
        fit(c, line, 40f, 239f, 380f, 16f, font(t.bodyFont), t.muted);
        if (lowBattery()) {
            drawBattery(c, t, 40f, 296f);
        } else if (battery >= 0) {
            drawBatterySmall(c, t, 40f, 304f);
        }
    }

    /** The everyday battery level: a small outline filled to the level, and the percentage. */
    private void drawBatterySmall(Canvas c, Theme t, float x, float y) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.6f);
        p.setColor(t.muted);
        r.set(x + 1f, y + 1f, x + 22f, y + 13f);
        c.drawRoundRect(r, 3f, 3f, p);
        p.setStyle(Paint.Style.FILL);
        r.set(x + 23f, y + 4.5f, x + 25f, y + 9.5f);
        c.drawRoundRect(r, 1f, 1f, p);
        float level = Math.max(0.08f, Math.min(1f, battery / 100f));
        r.set(x + 3.5f, y + 3.5f, x + 3.5f + 15f * level, y + 10.5f);
        p.setColor(charging ? t.good : t.muted);
        c.drawRoundRect(r, 1.5f, 1.5f, p);
        text(c, battery + "%" + (charging ? " \u00B7 charging" : ""), x + 34f, y + 12.5f, 15f, font(t.bodyFont),
                t.muted, Paint.Align.LEFT);
    }

    private void drawBattery(Canvas c, Theme t, float x, float y) {
        String s = battery + "% \u00B7 plug in before you leave";
        Typeface tf = font(t.boldFont);
        tp.setTypeface(tf);
        tp.setTextSize(15f);
        tp.setLetterSpacing(0f);
        float tw = tp.measureText(s);
        float w = 16f + 24f + 10f + tw + 16f;
        fillRound(c, x, y, x + w, y + 40f, 20f, t.batteryBg);
        // Battery glyph, 24 x 14
        float gx = x + 16f;
        float gy = y + 13f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.6f);
        p.setColor(t.batteryFg);
        r.set(gx + 1f, gy + 1f, gx + 20f, gy + 13f);
        c.drawRoundRect(r, 3f, 3f, p);
        p.setStyle(Paint.Style.FILL);
        r.set(gx + 21f, gy + 4.5f, gx + 23f, gy + 9.5f);
        c.drawRoundRect(r, 1f, 1f, p);
        r.set(gx + 3.5f, gy + 3.5f, gx + 7.5f, gy + 10.5f);
        c.drawRoundRect(r, 1.5f, 1.5f, p);
        text(c, s, gx + 34f, y + 25.5f, 15f, tf, t.batteryFg, Paint.Align.LEFT);
    }

    private void drawWeatherMessage(Canvas c, Theme t) {
        card(c, t, 440f, 36f, 1240f, 336f, t.card);
        label(c, "WEATHER", 468f, 73f, t.muted);
        String msg;
        if (!weatherReady) {
            msg = "Weather starts once you add your email and accept MET Norway's terms. "
                    + "Tap the settings button in the bottom right corner.";
        } else {
            msg = status != null && status.length() > 0 ? status : "Getting weather\u2026";
        }
        wrap(c, msg, 468f, 120f, 680f, 22f, 32f, font(t.bodyFont), t.fg, 5);
    }

    private void drawNow(Canvas c, Theme t) {
        if (t.nowCard != 0) card(c, t, 440f, 36f, 760f, 336f, t.nowCard);
        label(c, "NOW", 468f, 73f, t.nowMuted);
        Wx.Hour cur = forecast != null ? forecast.at(now) : null;
        boolean fresh = nowcast != null && nowcast.isFresh(now);
        double temp = fresh && !Double.isNaN(nowcast.temp) ? nowcast.temp : (cur != null ? cur.temp : Double.NaN);
        double wind = fresh && !Double.isNaN(nowcast.wind) ? nowcast.wind : (cur != null ? cur.wind : Double.NaN);
        String sym = currentSymbol();

        icon(c, sym, 516f, 150f, 96f, t.nowIcons);
        String ts = formatTemp(temp);
        Typeface tf = font(t.tempFont);
        float size = t.tempSize;
        tp.setTypeface(tf);
        tp.setTextSize(size);
        tp.setLetterSpacing(0f);
        float maxW = 732f - 570f;
        float tw = tp.measureText(ts);
        if (tw > maxW) size = size * maxW / tw;
        text(c, ts, 570f, 188f + (t.tempSize - size) * -0.4f, size, tf, t.nowFg, Paint.Align.LEFT);
        fit(c, Icons.describe(sym), 468f, 274f, 264f, 24f, font(t.boldFont), t.nowFg);
        if (!Double.isNaN(wind)) {
            fit(c, "Wind " + Math.round(wind) + " m/s", 468f, 305f, 264f, 16f, font(t.bodyFont), t.nowMuted);
        }
    }

    private void drawRain(Canvas c, Theme t) {
        card(c, t, 780f, 36f, 1240f, 336f, t.rainCard);
        label(c, "RAIN \u00B7 NEXT 90 MIN", 808f, 73f, t.rainMuted);
        float left = 808f;
        float right = 1212f;
        float base = 230f;
        float ch = 130f;

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1f);
        p.setColor(t.rainBase);
        c.drawLine(left, base + 0.5f, right, base + 0.5f, p);
        p.setColor(t.rainGuide);
        p.setPathEffect(new DashPathEffect(new float[]{4f, 4f}, 0f));
        c.drawLine(left, base - rainHeight(0.5, ch), right, base - rainHeight(0.5, ch), p);
        c.drawLine(left, base - rainHeight(4.0, ch), right, base - rainHeight(4.0, ch), p);
        p.setPathEffect(null);

        List<Wx.RainPoint> pts = upcomingRain();
        boolean radar = nowcast != null && nowcast.isFresh(now) && nowcast.hasRadar() && !pts.isEmpty();
        if (radar) {
            float gap = 8f;
            float bw = (right - left - 17f * gap) / 18f;
            p.setStyle(Paint.Style.FILL);
            for (int k = 0; k < 18; k++) {
                double rate = rateAt(pts, now + k * 5 * 60000L);
                boolean wet = !Double.isNaN(rate) && rate >= 0.02;
                float h = wet ? Math.max(rainHeight(rate, ch), 4f) : 4f;
                float bx = left + k * (bw + gap);
                p.setColor(wet ? t.rainBar : t.rainDry);
                r.set(bx, base - h, bx + bw, base);
                c.drawRoundRect(r, Math.min(6f, h / 2f), Math.min(6f, h / 2f), p);
            }
        } else {
            text(c, nowcast == null ? "Waiting for radar data" : "No radar data right now",
                    (left + right) / 2f, base - ch / 2f + 6f, 17f, font(t.bodyFont), t.rainMuted, Paint.Align.CENTER);
        }

        for (int k = 0; k <= 3; k++) {
            String s = clockFmt.format(new Date(now + k * 30 * 60000L));
            Paint.Align a = k == 0 ? Paint.Align.LEFT : (k == 3 ? Paint.Align.RIGHT : Paint.Align.CENTER);
            text(c, s, left + k * (right - left) / 3f, 253f, 13f, font(t.bodyFont), t.rainMuted, a);
        }
        if (radar) fit(c, rainSummary(pts), left, 305f, right - left, 20f, font(t.boldFont), t.rainFg);
    }

    private void drawHours(Canvas c, Theme t) {
        card(c, t, 40f, 356f, LEFT_END, 606f, t.card);
        hoursArea.set(0f, 356f, LEFT_END + 10f, 606f);

        List<Wx.Hour> list = hourList();
        int n = list.size();
        label(c, n > 0 ? "NEXT " + n + " HOURS" : "NEXT 24 HOURS", HX, 393f, t.muted);
        if (n == 0) {
            maxScroll = 0f;
            text(c, weatherReady ? "Waiting for the forecast" : "The forecast shows here once weather is set up",
                    (40f + LEFT_END) / 2f, 495f, 17f, font(t.bodyFont), t.muted, Paint.Align.CENTER);
            return;
        }
        float colW = HW / Math.min(VISIBLE_HOURS, n);
        maxScroll = Math.max(0f, colW * n - HW);
        if (scroll > maxScroll) scroll = maxScroll;
        if (scroll < 0f) scroll = 0f;

        if (maxScroll > 0f) {
            float trackR = HX + HW;
            float trackL = trackR - 120f;
            text(c, "Swipe for more", trackL - 12f, 393f, 12f, font(t.bodyFont), t.muted, Paint.Align.RIGHT);
            fillRound(c, trackL, 386.5f, trackR, 391.5f, 2.5f, t.scrollTrack);
            float thumb = Math.max(12f, 120f * HW / (colW * n));
            float tx = trackL + (scroll / maxScroll) * (120f - thumb);
            fillRound(c, tx, 386.5f, tx + thumb, 391.5f, 2.5f, t.scrollThumb);
        }

        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (Wx.Hour hr : list) {
            min = Math.min(min, hr.temp);
            max = Math.max(max, hr.temp);
        }
        if (max - min < 4) {
            double mid = (max + min) / 2.0;
            min = mid - 2.0;
            max = mid + 2.0;
        }
        float tTop = 498f;
        float tBot = 560f;
        float floor = 584f;

        c.save();
        c.clipRect(HX, 398f, HX + HW, 592f);

        float[] px = new float[n];
        float[] py = new float[n];
        for (int i = 0; i < n; i++) {
            Wx.Hour hr = list.get(i);
            px[i] = HX + colW * (i + 0.5f) - scroll;
            py[i] = (float) (tBot - (hr.temp - min) / (max - min) * (tBot - tTop));
        }

        for (int i = 0; i < n; i++) {
            float cx = px[i];
            if (cx < HX - colW || cx > HX + HW + colW) continue;
            Wx.Hour hr = list.get(i);
            cal.setTimeInMillis(hr.time);
            boolean midnight = i > 0 && cal.get(Calendar.HOUR_OF_DAY) == 0;
            if (midnight) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1f);
                p.setColor(t.line);
                c.drawLine(cx - colW / 2f, 402f, cx - colW / 2f, floor, p);
                text(c, dayFmt.format(new Date(hr.time)), cx, 422f, 14f, font(t.boldFont), t.fg, Paint.Align.CENTER);
            } else if (i == 0) {
                text(c, "Now", cx, 422f, 14f, font(t.boldFont), t.fg, Paint.Align.CENTER);
            } else {
                text(c, hourFmt.format(new Date(hr.time)), cx, 422f, 14f, font(t.bodyFont), t.muted, Paint.Align.CENTER);
            }
            icon(c, hr.symbol, cx, 447f, 34f, t.icons);
        }

        // Temperature curve with a soft fill under it.
        smooth(path, px, py);
        Path area = new Path(path);
        area.lineTo(px[n - 1], floor);
        area.lineTo(px[0], floor);
        area.close();
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0f, tTop, 0f, floor,
                withAlpha(t.fillColor, t.fillTopAlpha), withAlpha(t.fillColor, t.fillBottomAlpha), Shader.TileMode.CLAMP));
        c.drawPath(area, p);
        p.setShader(null);

        Shader curve = t.curveTop == t.curveBottom ? null
                : new LinearGradient(0f, tTop, 0f, tBot, t.curveTop, t.curveBottom, Shader.TileMode.CLAMP);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(t.curveWidth);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(t.curveTop);
        p.setShader(curve);
        c.drawPath(path, p);

        for (int i = 0; i < n; i++) {
            if (px[i] < HX - colW || px[i] > HX + HW + colW) continue;
            if (t.hollowDots) {
                p.setShader(null);
                p.setStyle(Paint.Style.FILL);
                p.setColor(t.card);
                c.drawCircle(px[i], py[i], 4.5f, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.5f);
                p.setColor(t.curveTop);
                c.drawCircle(px[i], py[i], 4.5f, p);
            } else {
                p.setStyle(Paint.Style.FILL);
                p.setShader(curve);
                p.setColor(t.curveTop);
                c.drawCircle(px[i], py[i], curve != null ? 4.5f : 4f, p);
            }
            p.setShader(null);
            text(c, formatTemp(list.get(i).temp), px[i], py[i] - 12f, t.chartSize, font(t.chartFont), t.tempLabel,
                    Paint.Align.CENTER);
        }
        p.setShader(null);

        // Rain per hour, as small bars along the bottom.
        for (int i = 0; i < n; i++) {
            if (px[i] < HX - colW || px[i] > HX + HW + colW) continue;
            double mm = list.get(i).precip;
            if (Double.isNaN(mm) || mm < 0.05) continue;
            float bh = Math.max((float) Math.sqrt(Math.min(mm, 4.0) / 4.0) * 22f, 3f);
            fillRound(c, px[i] - 18f, floor - bh, px[i] + 18f, floor, 3f, t.precip);
            if (mm >= 0.1) {
                text(c, String.format(Locale.US, "%.1f", mm), px[i], floor - bh - 5f, 11f, font(t.boldFont), t.precip,
                        Paint.Align.CENTER);
            }
        }

        if (t.fadeEdges) {
            if (scroll > 0.5f) fade(c, HX, HX + 34f, t.card);
            if (scroll < maxScroll - 0.5f) fade(c, HX + HW, HX + HW - 34f, t.card);
        }
        c.restore();
    }

    private void drawNotes(Canvas c, Theme t) {
        float top = 626f;
        float bottom = 764f;
        boolean inCard = t.songCard != 0;
        // The card only stands out (yellow in Pop) when there's something to remember.
        boolean empty = notes.isEmpty();
        int fg = empty ? t.fg : t.songFg;
        int muted = empty ? t.muted : t.songMuted;
        if (inCard) card(c, t, 40f, top, LEFT_END, bottom, empty ? t.card : t.songCard);

        float gx = inCard ? LEFT_END - 72f : LEFT_END - 44f;
        float gy = inCard ? 706f : 720f;
        drawGear(c, gx + 22f, gy + 22f, empty && inCard ? t.muted : t.gear);
        gearArea.set(gx - 24f, gy - 24f, Math.min(RIGHT, gx + 70f), Math.min(H, gy + 70f));

        float tx = inCard ? 68f : 44f;
        float maxW = gx - 30f - tx;
        notesArea.set(40f, top, gx - 26f, bottom);
        label(c, "REMEMBER", tx, 652f, muted);
        Typeface body = font(t.bodyFont);
        if (notes.isEmpty()) {
            fit(c, "Tap here to add things to remember", tx, 694f, maxW, 20f, body, muted);
            return;
        }
        // Up to three lines in each of two columns.
        int shown = Math.min(notes.size(), 6);
        int perCol = 3;
        int cols = shown > perCol ? 2 : 1;
        float colW = (maxW - (cols - 1) * 24f) / cols;
        for (int i = 0; i < shown; i++) {
            int col = i / perCol;
            int row = i % perCol;
            float x = tx + col * (colW + 24f);
            float y = 688f + row * 30f;
            String s = notes.get(i);
            if (i == shown - 1 && notes.size() > shown) s = "+" + (notes.size() - shown + 1) + " more";
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(muted);
            c.drawCircle(x + 4f, y - 7f, 3.5f, p);
            fit(c, s, x + 16f, y, colW - 16f, 20f, body, fg);
        }
    }

    private void drawRide(Canvas c, Theme t) {
        float top = 356f;
        float bottom = 532f;
        card(c, t, RIGHT, top, 1240f, bottom, t.card);
        float x = RIGHT + 28f;
        float right = 1212f;
        label(c, "RIDE TO NORDHAVN", x, top + 37f, t.muted);
        if (ride == null || ride.isEmpty()) {
            wrap(c, !weatherReady ? "Wind for your ride shows once weather is set up"
                    : (forecast == null ? "Wind for your ride shows once the forecast is in"
                    : "The forecast doesn't reach your next ride yet"),
                    x, top + 92f, right - x, 17f, 24f, font(t.bodyFont), t.muted, 3);
            return;
        }
        for (int i = 0; i < ride.size() && i < 2; i++) {
            Ride.Leg leg = ride.get(i);
            float rowTop = top + 56f + i * 60f;
            int color = leg.kind == Ride.TAIL ? t.good : (leg.kind == Ride.HEAD ? t.bad
                    : (leg.kind == Ride.SIDE ? t.mid : t.muted));
            float cx = x + 22f;
            float cy = rowTop + 26f;
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(color, 0.18f));
            c.drawCircle(cx, cy, 22f, p);
            if (leg.kind == Ride.CALM) {
                p.setColor(color);
                c.drawCircle(cx, cy, 4f, p);
            } else {
                drawArrow(c, cx, cy, (float) leg.towards, color);
            }

            float tx = x + 60f;
            String when = clockFmt.format(new Date(leg.start));
            if (!"Today".equals(leg.day)) when = leg.day + " " + when;
            fit(c, (leg.toWork ? "To work, " : "Home, ") + when, tx, rowTop + 15f, right - tx, 13f,
                    font(t.bodyFont), t.muted);

            String kind = Ride.kindName(leg.kind);
            String speed = " " + Math.round(leg.speed) + " m/s";
            StringBuilder extra = new StringBuilder();
            if (leg.side != null) extra.append(" ").append(leg.side);
            if (!Double.isNaN(leg.gust) && leg.kind != Ride.CALM && Math.round(leg.gust) > Math.round(leg.speed)) {
                extra.append(extra.length() > 0 ? ", " : " ").append("gusts ").append(Math.round(leg.gust));
            }
            Typeface bold = font(t.boldFont);
            float y = rowTop + 42f;
            float w1 = measure(kind, 22f, bold);
            float w2 = measure(speed, 22f, bold);
            String more = extra.toString();
            float w3 = measure(more, 14f, font(t.bodyFont));
            if (tx + w1 + w2 + w3 > right && leg.side != null) {
                more = " " + leg.side;
                w3 = measure(more, 14f, font(t.bodyFont));
            }
            if (tx + w1 + w2 + w3 > right) more = "";
            text(c, kind, tx, y, 22f, bold, color, Paint.Align.LEFT);
            text(c, speed, tx + w1, y, 22f, bold, t.fg, Paint.Align.LEFT);
            if (more.length() > 0) text(c, more, tx + w1 + w2, y, 14f, font(t.bodyFont), t.muted, Paint.Align.LEFT);
        }
    }

    /** An arrow pointing the way the wind pushes, where straight up is the way you ride. */
    private void drawArrow(Canvas c, float cx, float cy, float degrees, int color) {
        c.save();
        c.rotate(degrees, cx, cy);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(color);
        c.drawLine(cx, cy + 10f, cx, cy - 10f, p);
        path.reset();
        path.moveTo(cx - 8f, cy - 2f);
        path.lineTo(cx, cy - 10f);
        path.lineTo(cx + 8f, cy - 2f);
        c.drawPath(path, p);
        c.restore();
    }

    private void drawPower(Canvas c, Theme t) {
        float top = 552f;
        float bottom = 764f;
        card(c, t, RIGHT, top, 1240f, bottom, t.card);
        float x = RIGHT + 28f;
        float right = 1212f;
        label(c, "CHEAPEST POWER", x, top + 37f, t.muted);
        if (!powerOn) {
            wrap(c, "Power prices are switched off in Settings", x, top + 92f, right - x, 17f, 24f,
                    font(t.bodyFont), t.muted, 3);
            return;
        }
        List<Prices.Window> four = power == null ? new ArrayList<Prices.Window>() : Prices.cheapest(power, now, 4, 3);
        List<Prices.Window> one = power == null ? new ArrayList<Prices.Window>() : Prices.cheapest(power, now, 1, 1);
        if (four.isEmpty() && one.isEmpty()) {
            String msg = powerStatus != null && powerStatus.length() > 0 ? powerStatus : "Getting prices\u2026";
            wrap(c, msg, x, top + 92f, right - x, 17f, 24f, font(t.bodyFont), t.muted, 3);
            return;
        }
        Prices.Price cur = power.at(now);
        if (cur != null) {
            text(c, "Now " + kr(cur.price), right, top + 37f, 12f, font(t.bodyFont), t.muted, Paint.Align.RIGHT);
        }

        float tx = x + 62f;
        float[] ys = {top + 70f, top + 97f, top + 122f};
        for (int i = 0; i < four.size(); i++) {
            Prices.Window w = four.get(i);
            if (i == 0) text(c, "4 h wash", x, ys[i], 13f, font(t.bodyFont), t.muted, Paint.Align.LEFT);
            boolean best = i == 0;
            text(c, span(w), tx, ys[i], best ? 20f : 17f, font(best ? t.boldFont : t.bodyFont),
                    best ? t.good : t.fg, Paint.Align.LEFT);
            text(c, (w.forecast ? "est. " : "") + kr(w.average), right, ys[i], best ? 15f : 14f,
                    font(t.bodyFont), t.muted, Paint.Align.RIGHT);
        }
        if (!one.isEmpty()) {
            Prices.Window w = one.get(0);
            float y = top + 154f;
            text(c, "1 h wash", x, y, 13f, font(t.bodyFont), t.muted, Paint.Align.LEFT);
            text(c, span(w), tx, y, 20f, font(t.boldFont), t.good, Paint.Align.LEFT);
            text(c, (w.forecast ? "est. " : "") + kr(w.average), right, y, 15f, font(t.bodyFont), t.muted,
                    Paint.Align.RIGHT);
        }

        // The next 24 hours as small bars, with the 4-hour windows picked out.
        List<Prices.Price> strip = power.from(now, 24);
        if (strip.size() < 2) return;
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (Prices.Price pr : strip) {
            min = Math.min(min, pr.price);
            max = Math.max(max, pr.price);
        }
        if (max - min < 0.01) max = min + 0.01;
        float gap = 3f;
        float bw = (right - x - 23f * gap) / 24f;
        float base = bottom - 18f;
        for (int i = 0; i < strip.size(); i++) {
            Prices.Price pr = strip.get(i);
            int color = t.line;
            for (int k = 0; k < four.size(); k++) {
                Prices.Window w = four.get(k);
                if (pr.time >= w.start && pr.time < w.end) color = k == 0 ? t.good : withAlpha(t.good, 0.45f);
            }
            float h = 5f + (float) ((pr.price - min) / (max - min)) * 19f;
            float bx = x + i * (bw + gap);
            fillRound(c, bx, base - h, bx + bw, base, 2f, color);
        }
    }

    // ---- Price pop-up ----

    private static final float POP_X = 120f;
    private static final float POP_W = 1040f;
    private static final int POP_VISIBLE = 24;
    /** As far ahead as Strømligning has prices (about a week, mostly its forecast). */
    private static final int POP_HOURS = 8 * 24;
    /** The wash planner's three programmes: hours long, and their names. */
    private static final int[] WASH_HOURS = {1, 4, 8};
    private static final String[] WASH_NAMES = {"1-hour wash", "4-hour wash", "8 h, wash + dry"};

    private List<Prices.Price> popupHours() {
        return power == null ? new ArrayList<Prices.Price>() : power.from(now, POP_HOURS);
    }

    /** The hour under a tap in the chart, or 0. */
    long hourAt(float x) {
        List<Prices.Price> list = popupHours();
        if (list.isEmpty()) return 0L;
        float colW = POP_W / POP_VISIBLE;
        int i = (int) Math.floor((x - POP_X + popupScroll) / colW);
        if (i < 0 || i >= list.size()) return 0L;
        return list.get(i).time;
    }

    private void drawPricePopup(Canvas c, Theme t) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xA6000000);
        c.drawRect(-ox / scale, -oy / scale, W + ox / scale, H + oy / scale, p);
        fillRound(c, panelArea.left, panelArea.top, panelArea.right, panelArea.bottom, t.radius, t.panel);
        if (t.cardBorder != 0) {
            strokeRound(c, panelArea.left + 0.5f, panelArea.top + 0.5f, panelArea.right - 0.5f, panelArea.bottom - 0.5f,
                    t.radius, t.cardBorder, 1f);
        }

        // Close button
        float cx = 1155f;
        float cy = 104f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.4f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(t.muted);
        c.drawLine(cx - 9f, cy - 9f, cx + 9f, cy + 9f, p);
        c.drawLine(cx - 9f, cy + 9f, cx + 9f, cy - 9f, p);

        drawTab(c, t, tabTimeline, "Timeline", popupTab == 0);
        drawTab(c, t, tabWash, "When to wash", popupTab == 1);
        text(c, "kr/kWh with grid tariffs, taxes and VAT", 1100f, 110f, 13f, font(t.bodyFont), t.muted,
                Paint.Align.RIGHT);
        if (popupTab == 1) {
            drawWashTab(c, t);
            return;
        }

        List<Prices.Price> list = popupHours();
        if (list.isEmpty()) {
            text(c, "No prices yet", W / 2f, 400f, 20f, font(t.bodyFont), t.muted, Paint.Align.CENTER);
            popupMax = 0f;
            return;
        }

        // The picked hour, big, with the cheapest 4 hours under it.
        Prices.Price pick = list.get(0);
        for (Prices.Price pr : list) {
            if (pr.time == selected) pick = pr;
        }
        Typeface bold = font(t.boldFont);
        String when = washDateFmt.format(new Date(pick.time)) + "  " + clockFmt.format(new Date(pick.time)) + "\u2013"
                + clockFmt.format(new Date(pick.time + Prices.HOUR));
        text(c, when, POP_X, 168f, 32f, bold, t.fg, Paint.Align.LEFT);
        String rel = relative(pick.time);
        if (rel.equals("Start now")) rel = "Now";
        if (rel.length() > 0) {
            text(c, rel, POP_X + measure(when, 32f, bold) + 14f, 168f, 18f, font(t.bodyFont), t.muted,
                    Paint.Align.LEFT);
        }
        String price = kr(pick.price);
        text(c, price, 1160f, 168f, 32f, bold, t.fg, Paint.Align.RIGHT);
        if (pick.forecast) {
            text(c, "estimate  ", 1160f - measure(price, 32f, bold), 168f, 15f, font(t.bodyFont), t.muted,
                    Paint.Align.RIGHT);
        }
        List<Prices.Window> best = Prices.cheapest(power, now, 4, 1);
        if (!best.isEmpty()) {
            Prices.Window w = best.get(0);
            String hours = clockFmt.format(new Date(w.start)) + "\u2013" + clockFmt.format(new Date(w.end));
            text(c, "Cheapest 4 hours in the next day: " + washDateFmt.format(new Date(w.start)) + " " + hours
                    + ", average " + (w.forecast ? "est. " : "") + kr(w.average), POP_X, 202f, 16f,
                    font(t.bodyFont), t.muted, Paint.Align.LEFT);
        }

        // Bars, swipeable sideways.
        int n = list.size();
        float colW = POP_W / POP_VISIBLE;
        popupMax = Math.max(0f, colW * n - POP_W);
        if (popupScroll > popupMax) popupScroll = popupMax;
        if (popupScroll < 0f) popupScroll = 0f;
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (Prices.Price pr : list) {
            min = Math.min(min, pr.price);
            max = Math.max(max, pr.price);
        }
        if (max - min < 0.01) max = min + 0.01;
        float base = 580f;
        float top = 300f;
        float bw = colW - 10f;

        c.save();
        c.clipRect(POP_X - 4f, 228f, POP_X + POP_W + 4f, 650f);
        // Soft band behind the cheapest 4 hours.
        if (!best.isEmpty()) {
            Prices.Window w = best.get(0);
            for (int i = 0; i < n; i++) {
                if (list.get(i).time == w.start) {
                    float bx = POP_X + i * colW - popupScroll;
                    fillRound(c, bx, 240f, bx + 4f * colW, base + 4f, 14f, withAlpha(t.good, 0.12f));
                }
            }
        }
        boolean forecastMarked = false;
        for (int i = 0; i < n; i++) {
            Prices.Price pr = list.get(i);
            float x0 = POP_X + i * colW - popupScroll;
            if (x0 > POP_X + POP_W + colW || x0 + colW < POP_X - colW) continue;
            float mid = x0 + colW / 2f;
            double f = (pr.price - min) / (max - min);
            int color = f < 0.34 ? t.good : (f > 0.66 ? t.bad : withAlpha(t.muted, 0.6f));
            if (pr.forecast) color = withAlpha(color, 0.5f);
            // Heights from zero, so a bar twice as tall really is twice the price.
            float h = Math.max(6f, (float) (pr.price / max) * (base - top));
            fillRound(c, mid - bw / 2f, base - h, mid + bw / 2f, base, 5f, color);
            if (pr == pick) {
                strokeRound(c, mid - bw / 2f - 3f, base - h - 3f, mid + bw / 2f + 3f, base + 3f, 7f, t.fg, 2f);
            }
            text(c, String.format(Locale.US, "%.2f", pr.price), mid, base - h - 10f, 12f, font(t.boldFont),
                    pr == pick ? t.fg : t.muted, Paint.Align.CENTER);

            cal.setTimeInMillis(pr.time);
            boolean midnight = cal.get(Calendar.HOUR_OF_DAY) == 0;
            if (midnight && i > 0) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1f);
                p.setColor(t.line);
                c.drawLine(x0, 250f, x0, 636f, p);
                text(c, washDateFmt.format(new Date(pr.time)), x0 + 6f, 630f, 13f, font(t.boldFont), t.fg,
                        Paint.Align.LEFT);
            } else if (i == 0) {
                text(c, "Today, " + washDateFmt.format(new Date(pr.time)), x0 + 6f, 630f, 13f, font(t.boldFont),
                        t.fg, Paint.Align.LEFT);
            }
            text(c, i == 0 ? "Now" : hourFmt.format(new Date(pr.time)), mid, 604f, 13f,
                    font(i == 0 ? t.boldFont : t.bodyFont), i == 0 ? t.fg : t.muted, Paint.Align.CENTER);
            if (pr.forecast && !forecastMarked) {
                forecastMarked = true;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.5f);
                p.setColor(t.muted);
                p.setPathEffect(new DashPathEffect(new float[]{4f, 4f}, 0f));
                c.drawLine(x0, 252f, x0, base, p);
                p.setPathEffect(null);
                text(c, "Estimates from here", x0 + 8f, 264f, 12f, font(t.bodyFont), t.muted, Paint.Align.LEFT);
            }
        }
        c.restore();

        // Scroll bar and hint
        if (popupMax > 0f) {
            fillRound(c, POP_X, 666f, POP_X + 160f, 671f, 2.5f, t.scrollTrack);
            float thumb = Math.max(16f, 160f * POP_W / (colW * n));
            float tx = POP_X + (popupScroll / popupMax) * (160f - thumb);
            fillRound(c, tx, 666f, tx + thumb, 671f, 2.5f, t.scrollThumb);
        }
        text(c, "Swipe for more hours \u00B7 tap a bar for its price \u00B7 tap outside to close", 1160f, 706f, 14f,
                font(t.bodyFont), t.muted, Paint.Align.RIGHT);
    }

    private void drawTab(Canvas c, Theme t, RectF r, String name, boolean on) {
        float top = r.top + 6f;
        float bottom = r.bottom - 6f;
        if (on) {
            fillRound(c, r.left, top, r.right, bottom, (bottom - top) / 2f, withAlpha(t.fg, 0.14f));
        } else {
            strokeRound(c, r.left + 0.5f, top + 0.5f, r.right - 0.5f, bottom - 0.5f, (bottom - top) / 2f,
                    withAlpha(t.muted, 0.5f), 1f);
        }
        text(c, name, r.centerX(), r.centerY() + 6f, 17f, font(t.boldFont), on ? t.fg : t.muted, Paint.Align.CENTER);
    }

    /**
     * Three columns (1 h, 4 h, 8 h), each with the three cheapest start times in all the prices we
     * have, written out with weekday and date so there's no guessing what "tonight" means.
     */
    private void drawWashTab(Canvas c, Theme t) {
        popupMax = 0f;
        if (power == null || power.hours.isEmpty()) {
            text(c, "No prices yet", W / 2f, 400f, 20f, font(t.bodyFont), t.muted, Paint.Align.CENTER);
            return;
        }
        Typeface bold = font(t.boldFont);
        Typeface body = font(t.bodyFont);
        float gap = 24f;
        float colW = (POP_W - 2f * gap) / 3f;
        for (int k = 0; k < WASH_HOURS.length; k++) {
            float x = POP_X + k * (colW + gap);
            text(c, WASH_NAMES[k], x + 4f, 182f, 22f, bold, t.fg, Paint.Align.LEFT);
            List<Prices.Window> opts = Prices.options(power, now, WASH_HOURS[k], 3, 12 * Prices.HOUR);
            if (opts.isEmpty()) {
                wrap(c, "Not enough prices ahead yet", x + 4f, 236f, colW - 8f, 16f, 22f, body, t.muted, 2);
                continue;
            }
            for (int j = 0; j < opts.size(); j++) {
                Prices.Window w = opts.get(j);
                float top = 202f + j * 152f;
                float bottom = top + 138f;
                if (j == 0) {
                    fillRound(c, x, top, x + colW, bottom, 18f, withAlpha(t.fg, 0.12f));
                    strokeRound(c, x + 0.75f, top + 0.75f, x + colW - 0.75f, bottom - 0.75f, 18f,
                            withAlpha(t.fg, 0.45f), 1.5f);
                } else {
                    fillRound(c, x, top, x + colW, bottom, 18f, withAlpha(t.fg, 0.06f));
                }
                float ix = x + 18f;
                float iw = colW - 36f;
                label(c, j == 0 ? "CHEAPEST" : (j == 1 ? "2ND CHEAPEST" : "3RD CHEAPEST"), ix, top + 30f,
                        j == 0 ? t.fg : t.muted);
                // Confirmed prices and estimates in different colours.
                int status = w.forecast ? t.mid : t.good;
                String price = kr(w.average);
                text(c, price, x + colW - 18f, top + 32f, 20f, bold, status, Paint.Align.RIGHT);
                text(c, "avg", x + colW - 24f - measure(price, 20f, bold), top + 32f, 13f, body, t.muted,
                        Paint.Align.RIGHT);

                String date = washDateFmt.format(new Date(w.start));
                text(c, date, ix, top + 68f, 24f, bold, t.fg, Paint.Align.LEFT);
                String rel = relative(w.start);
                if (rel.length() > 0) {
                    float dx = measure(date, 24f, bold) + 10f;
                    fit(c, rel, ix + dx, top + 68f, iw - dx, 16f, body, t.muted);
                }

                String start = w.start <= now ? "Now" : clockFmt.format(new Date(w.start));
                text(c, start + " – " + clockFmt.format(new Date(w.end)), ix, top + 100f, 22f, body, t.fg,
                        Paint.Align.LEFT);

                String endText = ends(w) + "  ·  ";
                text(c, endText, ix, top + 126f, 14f, body, t.muted, Paint.Align.LEFT);
                float sx = ix + measure(endText, 14f, body);
                fit(c, w.forecast ? "Estimate" : "Confirmed price", sx, top + 126f, ix + iw - sx, 14f, bold, status);
            }
        }
        long last = Prices.lastHour(power);
        String upTo = last == 0L ? "" : "Prices known up to " + washDateFmt.format(new Date(last + Prices.HOUR)) + " "
                + clockFmt.format(new Date(last + Prices.HOUR)) + "  ·  ";
        // Legend: what the two price colours mean.
        float lx = POP_X;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(t.good);
        c.drawCircle(lx + 5f, 677f, 5f, p);
        text(c, "Confirmed price", lx + 16f, 682f, 14f, bold, t.good, Paint.Align.LEFT);
        lx += 16f + measure("Confirmed price", 14f, bold) + 24f;
        p.setColor(t.mid);
        c.drawCircle(lx + 5f, 677f, 5f, p);
        text(c, "Estimate (firms up around 13:00 each day)", lx + 16f, 682f, 14f, bold, t.mid, Paint.Align.LEFT);
        text(c, "Prices are the average over the whole slot, kr/kWh", 1160f, 682f, 14f, body, t.muted,
                Paint.Align.RIGHT);
        text(c, upTo + "Options are at least 12 hours apart", POP_X, 712f, 14f, body, t.muted, Paint.Align.LEFT);

    }

    /** "Today", "Tonight", "Tomorrow", or for a start before 06:00 the night it belongs to ("Fri night"). */
    private String relative(long time) {
        if (time <= now + 5 * 60000L) return "Start now";
        cal.setTimeInMillis(now);
        int today = cal.get(Calendar.DAY_OF_YEAR);
        int year = cal.get(Calendar.YEAR);
        cal.setTimeInMillis(time);
        int d = cal.get(Calendar.DAY_OF_YEAR) + (cal.get(Calendar.YEAR) - year) * 366;
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        if (hour < 6 && d > today) {
            // Before 06:00 counts as the night before, which is how a late wash is thought of.
            if (d == today + 1) return "Late tonight";
            if (d == today + 2) return "Tomorrow night";
            return dayFmt.format(new Date(time - 6 * Prices.HOUR)) + " night";
        }
        if (d == today) return hour >= 18 ? "Tonight" : "Today";
        if (d == today + 1) return hour >= 18 ? "Tomorrow night" : "Tomorrow";
        return "";
    }

    /** When a window ends, spelled out if that's on another day. */
    private String ends(Prices.Window w) {
        cal.setTimeInMillis(w.start);
        int d0 = cal.get(Calendar.DAY_OF_YEAR);
        cal.setTimeInMillis(w.end - 1L);
        int d1 = cal.get(Calendar.DAY_OF_YEAR);
        if (d1 != d0) return "Ends " + washDateFmt.format(new Date(w.end)) + " " + clockFmt.format(new Date(w.end));
        cal.setTimeInMillis(w.end);
        if (cal.get(Calendar.HOUR_OF_DAY) == 0) return "Ends at midnight";
        return "Ends same day";
    }

    /** "Today", "Tonight", "Tomorrow" or a short weekday, for the pop-up. */
    private String dayWord(long time) {
        cal.setTimeInMillis(now);
        int today = cal.get(Calendar.DAY_OF_YEAR);
        int year = cal.get(Calendar.YEAR);
        cal.setTimeInMillis(time);
        int d = cal.get(Calendar.DAY_OF_YEAR) + (cal.get(Calendar.YEAR) - year) * 366;
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        if (d == today) return hour >= 18 ? "Tonight" : "Today";
        if (d == today + 1 && hour < 6) return "Tonight";
        if (d == today + 1) return "Tomorrow";
        return dayFmt.format(new Date(time));
    }

    /** "23:00\u201303:00", with the weekday in front for a daytime window that isn't today. */
    private String span(Prices.Window w) {
        String s = clockFmt.format(new Date(w.start)) + "\u2013" + clockFmt.format(new Date(w.end));
        cal.setTimeInMillis(now);
        int today = cal.get(Calendar.DAY_OF_YEAR);
        cal.setTimeInMillis(w.start);
        if (cal.get(Calendar.DAY_OF_YEAR) != today && cal.get(Calendar.HOUR_OF_DAY) >= 6) {
            s = dayFmt.format(new Date(w.start)) + " " + s;
        }
        return s;
    }

    private static String kr(double v) {
        return String.format(Locale.US, "%.2f kr", v);
    }

    private float measure(String s, float size, Typeface tf) {
        tp.setTypeface(tf);
        tp.setTextSize(size);
        tp.setLetterSpacing(0f);
        return tp.measureText(s);
    }

    // ---- Weather icons ----

    private final Map<String, Bitmap> iconCache = new HashMap<>();
    private float iconScale = -1f;
    private final Paint iconPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);

    /**
     * Draws a weather icon from a picture made at the screen's real resolution. Drawn straight onto
     * the scaled board, the tablet's graphics chip rendered some shapes (the clouds especially) small
     * and stretched them, which looked pixelated.
     */
    private void icon(Canvas c, String sym, float cx, float cy, float size, Icons.Style st) {
        if (sym == null) return;
        if (scale != iconScale) {
            iconCache.clear();
            iconScale = scale;
        }
        float box = size * 1.4f;
        String key = sym + "|" + size + "|" + System.identityHashCode(st);
        Bitmap b = iconCache.get(key);
        if (b == null) {
            int px = Math.max(1, Math.round(box * scale));
            b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas bc = new Canvas(b);
            bc.scale(px / box, px / box);
            Icons.draw(bc, sym, box / 2f, box / 2f, size, st, new Paint(Paint.ANTI_ALIAS_FLAG));
            if (iconCache.size() > 60) iconCache.clear();
            iconCache.put(key, b);
        }
        r.set(cx - box / 2f, cy - box / 2f, cx + box / 2f, cy + box / 2f);
        c.drawBitmap(b, null, r, iconPaint);
    }

    private void drawGear(Canvas c, float cx, float cy, int color) {
        // A "sliders" settings icon, 24 x 24.
        float x = cx - 12f;
        float y = cy - 12f;
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.8f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(color);
        c.drawLine(x + 4f, y + 7f, x + 13f, y + 7f, p);
        c.drawLine(x + 17f, y + 7f, x + 20f, y + 7f, p);
        c.drawLine(x + 4f, y + 17f, x + 7f, y + 17f, p);
        c.drawLine(x + 11f, y + 17f, x + 20f, y + 17f, p);
        c.drawCircle(x + 15f, y + 7f, 2f, p);
        c.drawCircle(x + 9f, y + 17f, 2f, p);
    }

    // ---- Data ----

    String currentSymbol() {
        Wx.Hour cur = forecast != null ? forecast.at(now) : null;
        boolean fresh = nowcast != null && nowcast.isFresh(now);
        return fresh && nowcast.symbol != null ? nowcast.symbol : (cur != null ? cur.symbol : null);
    }

    private List<Wx.Hour> hourList() {
        List<Wx.Hour> list = new ArrayList<>();
        if (forecast == null || !weatherReady) return list;
        cal.setTimeInMillis(now);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long hourStart = cal.getTimeInMillis();
        long prev = 0L;
        for (Wx.Hour hr : forecast.hours) {
            if (hr.time < hourStart || Double.isNaN(hr.temp)) continue;
            // Further out MET switches to 6-hour steps, which wouldn't line up.
            if (prev != 0L && hr.time - prev > 90 * 60000L) break;
            list.add(hr);
            prev = hr.time;
            if (list.size() >= HOURS) break;
        }
        return list;
    }

    private List<Wx.RainPoint> upcomingRain() {
        List<Wx.RainPoint> out = new ArrayList<>();
        if (nowcast == null) return out;
        for (Wx.RainPoint pt : nowcast.points) {
            long dt = pt.time - now;
            if (dt >= -4 * 60000L && dt <= 90 * 60000L) out.add(pt);
        }
        return out;
    }

    /** The rate at the point closest to the given time, or NaN if none is within 4 minutes. */
    private static double rateAt(List<Wx.RainPoint> pts, long time) {
        Wx.RainPoint best = null;
        long bestDt = Long.MAX_VALUE;
        for (Wx.RainPoint pt : pts) {
            long dt = Math.abs(pt.time - time);
            if (dt < bestDt) {
                bestDt = dt;
                best = pt;
            }
        }
        return best != null && bestDt <= 4 * 60000L ? best.rate : Double.NaN;
    }

    private String rainSummary(List<Wx.RainPoint> pts) {
        boolean rainingNow = rate(pts.get(0)) >= RAIN_THRESHOLD;
        for (int i = 1; i < pts.size(); i++) {
            Wx.RainPoint pt = pts.get(i);
            boolean wet = rate(pt) >= RAIN_THRESHOLD;
            if (wet != rainingNow) {
                long min = Math.max(0L, Math.round((pt.time - now) / 60000.0));
                if (rainingNow) return min <= 5 ? "Rain stopping now" : "Rain stops in about " + min + " min";
                return min <= 5 ? "Rain starting now" : "Rain from " + clockFmt.format(new Date(pt.time)) + ", in about " + min + " min";
            }
        }
        return rainingNow ? "Rain for the next 90 min" : "No rain next 90 min";
    }

    private static double rate(Wx.RainPoint pt) {
        return Double.isNaN(pt.rate) ? 0.0 : pt.rate;
    }

    private static float rainHeight(double mmPerHour, float max) {
        return (float) Math.min(1.0, Math.sqrt(mmPerHour / 8.0)) * max;
    }

    // ---- Drawing helpers ----

    private Typeface font(String file) {
        return fonts != null ? fonts.get(file) : Typeface.DEFAULT;
    }

    private void card(Canvas c, Theme t, float l, float tp0, float rt, float b, int color) {
        if (color == 0) return;
        if (t.cardShadow) {
            fillRound(c, l, tp0 + 6f, rt, b + 6f, t.radius, 0x0A3C2814);
            fillRound(c, l, tp0 + 2f, rt, b + 2f, t.radius, 0x0A3C2814);
        }
        fillRound(c, l, tp0, rt, b, t.radius, color);
        if (t.cardBorder != 0) strokeRound(c, l + 0.5f, tp0 + 0.5f, rt - 0.5f, b - 0.5f, t.radius, t.cardBorder, 1f);
    }

    private void fillRound(Canvas c, float l, float t, float rt, float b, float rad, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        r.set(l, t, rt, b);
        c.drawRoundRect(r, rad, rad, p);
    }

    private void strokeRound(Canvas c, float l, float t, float rt, float b, float rad, int color, float width) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setColor(color);
        r.set(l, t, rt, b);
        c.drawRoundRect(r, rad, rad, p);
    }

    private void fade(Canvas c, float from, float to, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(from, 0f, to, 0f, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRect(Math.min(from, to), 398f, Math.max(from, to), 592f, p);
        p.setShader(null);
    }

    private void label(Canvas c, String s, float x, float y, int color) {
        tp.setLetterSpacing(0.14f);
        text(c, s, x, y, 12f, font(theme.boldFont), color, Paint.Align.LEFT);
        tp.setLetterSpacing(0f);
    }

    private void text(Canvas c, String s, float x, float y, float size, Typeface tf, int color, Paint.Align align) {
        if (s == null) return;
        tp.setShader(null);
        tp.setTypeface(tf);
        tp.setTextSize(size);
        tp.setColor(color);
        tp.setTextAlign(align);
        c.drawText(s, x, y, tp);
        tp.setTextAlign(Paint.Align.LEFT);
    }

    /** One line, shrunk to 80% and then cut with an ellipsis to fit. */
    private void fit(Canvas c, String s, float x, float y, float maxW, float size, Typeface tf, int color) {
        if (s == null || s.length() == 0 || maxW <= 0) return;
        tp.setShader(null);
        tp.setTypeface(tf);
        tp.setColor(color);
        tp.setTextAlign(Paint.Align.LEFT);
        tp.setLetterSpacing(0f);
        float sz = size;
        tp.setTextSize(sz);
        while (tp.measureText(s) > maxW && sz > size * 0.8f) {
            sz -= size * 0.05f;
            tp.setTextSize(sz);
        }
        CharSequence out = TextUtils.ellipsize(s, tp, maxW, TextUtils.TruncateAt.END);
        c.drawText(out, 0, out.length(), x, y, tp);
    }

    /** Wraps text into lines no wider than maxW. */
    private void wrap(Canvas c, String s, float x, float y, float maxW, float size, float lineH, Typeface tf,
                      int color, int maxLines) {
        tp.setTypeface(tf);
        tp.setTextSize(size);
        tp.setLetterSpacing(0f);
        String[] words = s.split(" ");
        StringBuilder line = new StringBuilder();
        int lines = 0;
        for (String w : words) {
            String test = line.length() == 0 ? w : line + " " + w;
            if (tp.measureText(test) > maxW && line.length() > 0) {
                text(c, line.toString(), x, y + lines * lineH, size, tf, color, Paint.Align.LEFT);
                lines++;
                if (lines >= maxLines) return;
                line = new StringBuilder(w);
            } else {
                line = new StringBuilder(test);
            }
        }
        if (line.length() > 0) text(c, line.toString(), x, y + lines * lineH, size, tf, color, Paint.Align.LEFT);
    }

    private static void smooth(Path out, float[] xs, float[] ys) {
        out.reset();
        out.moveTo(xs[0], ys[0]);
        int n = xs.length;
        for (int i = 0; i < n - 1; i++) {
            float x0 = i > 0 ? xs[i - 1] : xs[i];
            float y0 = i > 0 ? ys[i - 1] : ys[i];
            float x3 = i + 2 < n ? xs[i + 2] : xs[i + 1];
            float y3 = i + 2 < n ? ys[i + 2] : ys[i + 1];
            out.cubicTo(xs[i] + (xs[i + 1] - x0) / 6f, ys[i] + (ys[i + 1] - y0) / 6f,
                    xs[i + 1] - (x3 - xs[i]) / 6f, ys[i + 1] - (y3 - ys[i]) / 6f,
                    xs[i + 1], ys[i + 1]);
        }
    }

    private static int withAlpha(int color, float alpha) {
        int a = Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f);
        return (a << 24) | (color & 0x00FFFFFF);
    }

    static String formatTemp(double t) {
        if (Double.isNaN(t)) return "\u2013";
        long v = Math.round(t);
        if (v == 0) v = 0;
        return v + "\u00B0";
    }
}
