package app.doorboard;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** Weather symbols for MET symbol codes (clearsky_day, lightrainshowers_night, ...), drawn in a 48 x 48 box. */
final class Icons {

    /** Colours for one look. cloudStroke 0 means filled clouds without an outline. */
    static final class Style {
        final int cloud, cloudStroke, sun, moon, drop, snow, bolt;

        Style(int cloud, int cloudStroke, int sun, int moon, int drop, int snow, int bolt) {
            this.cloud = cloud;
            this.cloudStroke = cloudStroke;
            this.sun = sun;
            this.moon = moon;
            this.drop = drop;
            this.snow = snow;
            this.bolt = bolt;
        }
    }

    private static final Path CLOUD = cloud(0f, 0f);
    private static final Path CLOUD_SIDE = cloud(4f, 4f);
    private static final Path CLOUD_HIGH = cloud(0f, -6f);
    private static final Path MOON = moon();
    private static final Path BOLT = bolt();

    private Icons() {}

    /** Readable text for a symbol code, e.g. "Light rain showers". */
    static String describe(String code) {
        if (code == null || code.length() == 0) return "";
        String s = base(code);
        s = s.replace("andthunder", " and thunder")
                .replace("clearsky", "clear sky")
                .replace("partlycloudy", "partly cloudy")
                .replace("showers", " showers")
                .replace("light", "light ")
                .replace("heavy", "heavy ");
        s = s.replaceAll("\\s+", " ").trim();
        if (s.length() == 0) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String base(String code) {
        String s = code;
        int us = s.indexOf('_');
        if (us > 0) s = s.substring(0, us);
        return s.replace("lightssleet", "lightsleet").replace("lightssnow", "lightsnow");
    }

    /** Draws the symbol centred on (cx, cy) in a square of the given size. */
    static void draw(Canvas c, String code, float cx, float cy, float size, Style st, Paint p) {
        if (code == null) return;
        String b = base(code);
        boolean night = code.endsWith("_night");
        c.save();
        c.translate(cx - size / 2f, cy - size / 2f);
        c.scale(size / 48f, size / 48f);
        p.setShader(null);
        if (b.equals("clearsky")) {
            if (night) moon(c, st, p, false);
            else sun(c, st, p);
        } else if (b.equals("fair") || b.equals("partlycloudy")) {
            if (night) moon(c, st, p, true);
            else {
                fill(c, p, st.sun);
                c.drawCircle(18f, 17f, 8f, p);
            }
            cloud(c, CLOUD_SIDE, st, p);
        } else if (b.equals("cloudy")) {
            cloud(c, CLOUD, st, p);
        } else if (b.equals("fog")) {
            cloud(c, CLOUD_HIGH, st, p);
            stroke(c, p, st.cloudStroke != 0 ? st.cloudStroke : st.cloud, 2.6f);
            c.drawLine(12f, 39f, 36f, 39f, p);
            c.drawLine(16f, 44f, 32f, 44f, p);
        } else {
            cloud(c, CLOUD_HIGH, st, p);
            if (b.contains("thunder")) {
                fill(c, p, st.bolt);
                c.drawPath(BOLT, p);
            } else if (b.contains("snow")) {
                fill(c, p, st.snow);
                c.drawCircle(17f, 39f, 2.2f, p);
                c.drawCircle(25f, 43f, 2.2f, p);
                c.drawCircle(33f, 39f, 2.2f, p);
            } else if (b.contains("sleet")) {
                drops(c, st, p, new float[]{19f});
                fill(c, p, st.snow);
                c.drawCircle(30f, 41f, 2.2f, p);
            } else if (b.contains("light")) {
                drops(c, st, p, new float[]{21f, 29f});
            } else {
                drops(c, st, p, new float[]{18f, 25f, 32f});
            }
        }
        c.restore();
        p.setStyle(Paint.Style.FILL);
    }

    private static void sun(Canvas c, Style st, Paint p) {
        fill(c, p, st.sun);
        c.drawCircle(24f, 24f, 9f, p);
        stroke(c, p, st.sun, 2.5f);
        for (int k = 0; k < 8; k++) {
            double a = Math.PI / 4.0 * k;
            float cos = (float) Math.cos(a);
            float sin = (float) Math.sin(a);
            c.drawLine(24f + cos * 13.5f, 24f + sin * 13.5f, 24f + cos * 17f, 24f + sin * 17f, p);
        }
    }

    private static void moon(Canvas c, Style st, Paint p, boolean small) {
        fill(c, p, st.moon);
        if (small) {
            c.save();
            c.translate(-4f, -3f);
            c.scale(0.75f, 0.75f);
            c.drawPath(MOON, p);
            c.restore();
        } else {
            c.drawPath(MOON, p);
        }
    }

    private static void cloud(Canvas c, Path shape, Style st, Paint p) {
        fill(c, p, st.cloud);
        c.drawPath(shape, p);
        if (st.cloudStroke != 0) {
            stroke(c, p, st.cloudStroke, 2.4f);
            c.drawPath(shape, p);
        }
    }

    private static void drops(Canvas c, Style st, Paint p, float[] xs) {
        stroke(c, p, st.drop, 2.6f);
        for (float x : xs) c.drawLine(x, 37f, x - 2f, 42f, p);
    }

    private static void fill(Canvas c, Paint p, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
    }

    private static void stroke(Canvas c, Paint p, int color, float width) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(color);
    }

    private static Path cloud(float dx, float dy) {
        Path a = new Path();
        a.addCircle(34.5f + dx, 29.55f + dy, 8.5f, Path.Direction.CW);
        Path b = new Path();
        b.addCircle(24.4f + dx, 25.6f + dy, 11.5f, Path.Direction.CW);
        a.op(b, Path.Op.UNION);
        Path l = new Path();
        l.addCircle(14.1f + dx, 30.5f + dy, 7.55f, Path.Direction.CW);
        a.op(l, Path.Op.UNION);
        Path r = new Path();
        r.addRect(14.1f + dx, 25.6f + dy, 34.5f + dx, 38f + dy, Path.Direction.CW);
        a.op(r, Path.Op.UNION);
        return a;
    }

    private static Path moon() {
        Path a = new Path();
        a.addCircle(26.9f, 23f, 14f, Path.Direction.CW);
        Path b = new Path();
        b.addCircle(33f, 19.5f, 12.1f, Path.Direction.CW);
        a.op(b, Path.Op.DIFFERENCE);
        return a;
    }

    private static Path bolt() {
        Path p = new Path();
        p.moveTo(26f, 33f);
        p.lineTo(19f, 42f);
        p.lineTo(24f, 42f);
        p.lineTo(21f, 48f);
        p.lineTo(30f, 38f);
        p.lineTo(25f, 38f);
        p.lineTo(28f, 33f);
        p.close();
        return p;
    }
}
