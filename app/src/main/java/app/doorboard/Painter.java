package app.doorboard;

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
import java.util.List;
import java.util.Locale;

/**
 * Draws the whole board in a fixed 1280 x 800 design space, scaled to fit the screen.
 * Uses only drawing classes, so it can be checked off the tablet.
 */
final class Painter {
    static final float W = 1280f;
    static final float H = 800f;
    private static final double RAIN_THRESHOLD = 0.1;
    private static final int HOURS = 24;
    private static final int VISIBLE_HOURS = 12;
    private static final float HX = 72f;
    private static final float HW = 1136f;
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
    String songTitle;
    String songArtist;
    String songTag;
    boolean[][] qr;
    int battery = -1;
    boolean charging = true;
    boolean dimmed;
    float scroll;

    // Results of the last draw, in design units except scale and offsets.
    float scale = 1f;
    float ox;
    float oy;
    float maxScroll;
    final RectF hoursArea = new RectF(0f, 356f, W, 606f);
    final RectF gearArea = new RectF();

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();
    private final SimpleDateFormat clockFmt = new SimpleDateFormat("HH:mm", Locale.ENGLISH);
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH);
    private final SimpleDateFormat hourFmt = new SimpleDateFormat("HH", Locale.ENGLISH);
    private final SimpleDateFormat dayFmt = new SimpleDateFormat("EEE", Locale.ENGLISH);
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
        drawSong(c, t);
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
        }
    }

    private void drawClock(Canvas c, Theme t) {
        Date d = new Date(now);
        text(c, clockFmt.format(d), 38f, 42f + 0.86f * t.clockSize, t.clockSize, font(t.clockFont), t.fg, Paint.Align.LEFT);
        fit(c, dateFmt.format(d), 40f, 205f, 380f, 26f, font(t.bodyFont), t.fg);
        String line = place == null ? "" : place;
        if (status != null && status.length() > 0) line = line.length() > 0 ? line + "  \u00B7  " + status : status;
        fit(c, line, 40f, 239f, 380f, 16f, font(t.bodyFont), t.muted);
        if (lowBattery()) drawBattery(c, t, 40f, 296f);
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

        Icons.draw(c, sym, 516f, 150f, 96f, t.nowIcons, p);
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
        card(c, t, 40f, 356f, 1240f, 606f, t.card);
        hoursArea.set(0f, 356f, W, 606f);

        List<Wx.Hour> list = hourList();
        int n = list.size();
        label(c, n > 0 ? "NEXT " + n + " HOURS" : "NEXT 24 HOURS", HX, 393f, t.muted);
        if (n == 0) {
            maxScroll = 0f;
            text(c, weatherReady ? "Waiting for the forecast" : "The forecast shows here once weather is set up",
                    W / 2f, 495f, 17f, font(t.bodyFont), t.muted, Paint.Align.CENTER);
            return;
        }
        float colW = HW / Math.min(VISIBLE_HOURS, n);
        maxScroll = Math.max(0f, colW * n - HW);
        if (scroll > maxScroll) scroll = maxScroll;
        if (scroll < 0f) scroll = 0f;

        if (maxScroll > 0f) {
            text(c, "Swipe for more", 1076f, 393f, 12f, font(t.bodyFont), t.muted, Paint.Align.RIGHT);
            fillRound(c, 1088f, 386.5f, 1208f, 391.5f, 2.5f, t.scrollTrack);
            float thumb = Math.max(12f, 120f * HW / (colW * n));
            float tx = 1088f + (scroll / maxScroll) * (120f - thumb);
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
            Icons.draw(c, hr.symbol, cx, 447f, 34f, t.icons, p);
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

    private void drawSong(Canvas c, Theme t) {
        float top = 626f;
        float bottom = 764f;
        boolean inCard = t.songCard != 0;
        if (inCard) card(c, t, 40f, top, 1240f, bottom, t.songCard);

        // QR tile
        if (t.qrInset) {
            fillRound(c, 44f, top + 4f, 174f, bottom - 4f, t.qrRadius, WHITE);
        } else {
            fillRound(c, 40f, top, 178f, bottom, t.qrRadius, WHITE);
            if (t.qrBorder != 0) strokeRound(c, 40.5f, top + 0.5f, 177.5f, bottom - 0.5f, t.qrRadius, t.qrBorder, 1f);
        }
        if (qr != null) drawQr(c, 109f, (top + bottom) / 2f, 112f, t.qrDark);

        float gx = inCard ? 1168f : 1196f;
        float gy = inCard ? 706f : 720f;
        drawGear(c, gx + 22f, gy + 22f, t.gear);
        gearArea.set(gx - 24f, gy - 24f, Math.min(W, gx + 70f), Math.min(H, gy + 70f));

        float tx = 202f;
        float maxW = gx - 16f - tx;
        if (songTitle == null) {
            label(c, "SONG OF THE DAY", tx, 648f, t.songMuted);
            fit(c, "No songs in the list yet", tx, 690f, maxW, 20f, font(t.bodyFont), t.songMuted);
            return;
        }
        label(c, "SONG OF THE DAY", tx, 648f, t.songMuted);
        fit(c, songTitle, tx, 690f, maxW, t.titleSize, font(t.titleFont), t.songFg);
        fit(c, songArtist, tx, 722f, maxW, t.artistSize, font(t.bodyFont), t.songFg);
        if (songTag != null) fit(c, songTag, tx, 748f, maxW, 14f, font(t.bodyFont), t.songMuted);
    }

    private void drawQr(Canvas c, float cx, float cy, float size, int color) {
        int n = qr.length;
        if (n == 0) return;
        float m = size / n;
        float x0 = cx - size / 2f;
        float y0 = cy - size / 2f;
        Path q = new Path();
        for (int row = 0; row < n; row++) {
            int col = 0;
            while (col < qr[row].length) {
                if (!qr[row][col]) {
                    col++;
                    continue;
                }
                int start = col;
                while (col < qr[row].length && qr[row][col]) col++;
                q.addRect(x0 + start * m, y0 + row * m, x0 + col * m + 0.3f, y0 + (row + 1) * m + 0.3f, Path.Direction.CW);
            }
        }
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        p.setAntiAlias(false);
        c.drawPath(q, p);
        p.setAntiAlias(true);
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
