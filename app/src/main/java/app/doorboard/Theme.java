package app.doorboard;

/** The four looks. Colours are ARGB; sizes are in the board's 1280 x 800 design space. */
final class Theme {
    final String id;
    final String name;
    final String note;

    // Fonts, as file names under assets/fonts.
    String clockFont, tempFont, bodyFont, boldFont, chartFont, titleFont;
    float clockSize = 124f, tempSize = 104f, titleSize = 34f, artistSize = 20f, chartSize = 15f;

    // Page
    int bg;
    boolean sky;
    int fg, muted, line;

    // Cards
    int card;
    int cardBorder;
    boolean cardShadow;
    float radius = 28f;
    boolean fadeEdges = true;

    int nowCard, nowFg, nowMuted;
    int rainCard, rainFg, rainMuted, rainBar, rainDry, rainGuide, rainBase;
    int songCard, songFg, songMuted;

    // Hourly chart
    int curveTop, curveBottom;
    float curveWidth = 3f;
    int fillColor;
    float fillTopAlpha = 0.26f, fillBottomAlpha = 0f;
    boolean hollowDots;
    int tempLabel, precip, scrollThumb, scrollTrack;

    // Bits and pieces
    int qrDark, qrBorder;
    float qrRadius = 22f;
    boolean qrInset;
    int batteryBg, batteryFg;
    int gear;

    // Ride and power cards: good (tailwind, cheap), bad (headwind) and in between (side wind).
    int good, bad, mid;
    /** The price pop-up's background, always solid. */
    int panel;

    Icons.Style icons, nowIcons;

    private Theme(String id, String name, String note) {
        this.id = id;
        this.name = name;
        this.note = note;
    }

    static final Theme DUSK = dusk();
    static final Theme LINEN = linen();
    static final Theme SKY = sky();
    static final Theme POP = pop();
    static final Theme[] ALL = {DUSK, LINEN, SKY, POP};

    static Theme byId(String id) {
        for (Theme t : ALL) {
            if (t.id.equals(id)) return t;
        }
        return DUSK;
    }

    private static Theme dusk() {
        Theme t = new Theme("dusk", "Dusk", "Soft dark blue with warm accents. Easy on the eyes early in the morning.");
        t.clockFont = "manrope_300.ttf";
        t.tempFont = "manrope_300.ttf";
        t.bodyFont = "manrope_500.ttf";
        t.boldFont = "manrope_700.ttf";
        t.chartFont = "manrope_700.ttf";
        t.titleFont = "manrope_700.ttf";
        t.bg = 0xFF1E2030;
        t.fg = 0xFFF4EEE6;
        t.muted = 0xFFA7A3B3;
        t.line = 0xFF3A3E55;
        t.card = 0xFF272A3C;
        t.nowCard = t.card;
        t.nowFg = t.fg;
        t.nowMuted = t.muted;
        t.rainCard = t.card;
        t.rainFg = t.fg;
        t.rainMuted = t.muted;
        t.rainBar = 0xFF8DB4F7;
        t.rainDry = 0xFF3A3E55;
        t.rainGuide = 0xFF3A3E55;
        t.rainBase = 0xFF3A3E55;
        t.songCard = 0;
        t.songFg = t.fg;
        t.songMuted = t.muted;
        t.curveTop = 0xFFF2A66B;
        t.curveBottom = 0xFFF2A66B;
        t.fillColor = 0xFFF2A66B;
        t.tempLabel = t.fg;
        t.precip = 0xFF8DB4F7;
        t.scrollThumb = t.muted;
        t.scrollTrack = t.line;
        t.qrDark = 0xFF1E2030;
        t.batteryBg = 0xFFD93036;
        t.batteryFg = 0xFFFFFFFF;
        t.gear = t.muted;
        t.icons = new Icons.Style(0xFFD6D8E4, 0, 0xFFF2A66B, 0xFFE9DDBF, 0xFF8DB4F7, 0xFFF4F6F8, 0xFFFFD166);
        t.nowIcons = t.icons;
        t.good = 0xFF7FD1AE;
        t.bad = 0xFFF08A7E;
        t.mid = 0xFFF2C86B;
        t.panel = 0xFF272A3C;
        return t;
    }

    private static Theme linen() {
        Theme t = new Theme("linen", "Linen", "Warm paper colours with serif numbers. Bright, so best in a well-lit hallway.");
        t.clockFont = "fraunces_300.ttf";
        t.tempFont = "fraunces_300.ttf";
        t.bodyFont = "dmsans_500.ttf";
        t.boldFont = "dmsans_700.ttf";
        t.chartFont = "fraunces_400.ttf";
        t.titleFont = "fraunces_400.ttf";
        t.clockSize = 128f;
        t.tempSize = 108f;
        t.titleSize = 36f;
        t.artistSize = 19f;
        t.chartSize = 17f;
        t.bg = 0xFFF3EEE6;
        t.fg = 0xFF2D2823;
        t.muted = 0xFF6F665C;
        t.line = 0xFFDDD3C5;
        t.card = 0xFFFBF8F3;
        t.cardBorder = 0xFFE7DFD3;
        t.cardShadow = true;
        t.radius = 24f;
        t.nowCard = t.card;
        t.nowFg = t.fg;
        t.nowMuted = t.muted;
        t.rainCard = t.card;
        t.rainFg = t.fg;
        t.rainMuted = t.muted;
        t.rainBar = 0xFF4F7FAE;
        t.rainDry = 0xFFE7DFD3;
        t.rainGuide = 0xFFE7DFD3;
        t.rainBase = 0xFFDDD3C5;
        t.songCard = 0;
        t.songFg = t.fg;
        t.songMuted = t.muted;
        t.curveTop = 0xFFB8572F;
        t.curveBottom = 0xFFB8572F;
        t.curveWidth = 2.5f;
        t.fillColor = 0xFFB8572F;
        t.fillTopAlpha = 0.07f;
        t.fillBottomAlpha = 0.07f;
        t.hollowDots = true;
        t.tempLabel = t.fg;
        t.precip = 0xFF3F6E9E;
        t.scrollThumb = 0xFFB8572F;
        t.scrollTrack = 0xFFE7DFD3;
        t.qrDark = 0xFF2D2823;
        t.qrBorder = 0xFFE7DFD3;
        t.qrRadius = 20f;
        t.batteryBg = 0xFFC8322F;
        t.batteryFg = 0xFFFFFFFF;
        t.gear = t.muted;
        t.icons = new Icons.Style(0xFFFFFFFF, 0xFF4A433C, 0xFFE39A6F, 0xFFD8C39A, 0xFF4F7FAE, 0xFF8A8178, 0xFFE0A030);
        t.nowIcons = t.icons;
        t.good = 0xFF2F7D5B;
        t.bad = 0xFFB23A2B;
        t.mid = 0xFF9A6A0E;
        t.panel = 0xFFFBF8F3;
        return t;
    }

    private static Theme sky() {
        Theme t = new Theme("sky", "Sky", "The background follows the time of day and the weather: dawn, day, grey, rain and night.");
        t.clockFont = "figtree_300.ttf";
        t.tempFont = "figtree_300.ttf";
        t.bodyFont = "figtree_500.ttf";
        t.boldFont = "figtree_700.ttf";
        t.chartFont = "figtree_700.ttf";
        t.titleFont = "figtree_700.ttf";
        t.clockSize = 128f;
        t.tempSize = 112f;
        t.sky = true;
        t.bg = 0xFF2E4672;
        t.fg = 0xFFFFFFFF;
        t.muted = 0xE6FFFFFF;
        t.line = 0x4DFFFFFF;
        t.card = 0x4D0E1426;
        t.fadeEdges = false;
        t.nowCard = 0;
        t.nowFg = t.fg;
        t.nowMuted = t.muted;
        t.rainCard = t.card;
        t.rainFg = t.fg;
        t.rainMuted = t.muted;
        t.rainBar = 0xFFBFD6FF;
        t.rainDry = 0x38FFFFFF;
        t.rainGuide = 0x2EFFFFFF;
        t.rainBase = 0x4DFFFFFF;
        t.songCard = 0x520E1426;
        t.songFg = t.fg;
        t.songMuted = t.muted;
        t.curveTop = 0xFFFFFFFF;
        t.curveBottom = 0xFFFFFFFF;
        t.fillColor = 0xFFFFFFFF;
        t.fillTopAlpha = 0.22f;
        t.tempLabel = t.fg;
        t.precip = 0xFFBFD6FF;
        t.scrollThumb = 0xD9FFFFFF;
        t.scrollTrack = 0x33FFFFFF;
        t.qrDark = 0xFF2E3550;
        t.qrRadius = 28f;
        t.batteryBg = 0xFFD93036;
        t.batteryFg = 0xFFFFFFFF;
        t.gear = 0xD9FFFFFF;
        t.icons = new Icons.Style(0xFFFFFFFF, 0, 0xFFFFD08A, 0xFFFFE9BF, 0xFFBFD6FF, 0xFFFFFFFF, 0xFFFFD166);
        t.nowIcons = t.icons;
        t.good = 0xFFA8F0C8;
        t.bad = 0xFFFFB3A6;
        t.mid = 0xFFFFE08A;
        t.panel = 0xFF26334F;
        return t;
    }

    private static Theme pop() {
        Theme t = new Theme("pop", "Pop", "Dark, with blocks of coral, cobalt and sunflower yellow.");
        t.clockFont = "jakarta_300.ttf";
        t.tempFont = "jakarta_500.ttf";
        t.bodyFont = "jakarta_500.ttf";
        t.boldFont = "jakarta_800.ttf";
        t.chartFont = "jakarta_800.ttf";
        t.titleFont = "jakarta_800.ttf";
        t.tempSize = 108f;
        t.bg = 0xFF16161D;
        t.fg = 0xFFF7F4EF;
        t.muted = 0xFFB4B1C2;
        t.line = 0xFF3A3946;
        t.card = 0xFF24232E;
        t.nowCard = 0xFFFF8A5B;
        t.nowFg = 0xFF1B1420;
        t.nowMuted = 0xFF3A1F1A;
        t.rainCard = 0xFF3F5EF2;
        t.rainFg = 0xFFFFFFFF;
        t.rainMuted = 0xFFFFFFFF;
        t.rainBar = 0xFFFFFFFF;
        t.rainDry = 0x4DFFFFFF;
        t.rainGuide = 0x40FFFFFF;
        t.rainBase = 0x66FFFFFF;
        t.songCard = 0xFFFFD24D;
        t.songFg = 0xFF1B1420;
        t.songMuted = 0xFF4A3A12;
        t.curveTop = 0xFFFFB547;
        t.curveBottom = 0xFF6FD3FF;
        t.curveWidth = 3.5f;
        t.fillColor = 0xFFFFB547;
        t.fillTopAlpha = 0.22f;
        t.tempLabel = t.fg;
        t.precip = 0xFF6FD3FF;
        t.scrollThumb = 0xFFFFD24D;
        t.scrollTrack = 0xFF3A3946;
        t.qrDark = 0xFF1B1420;
        t.qrRadius = 24f;
        t.qrInset = true;
        t.batteryBg = 0xFFFF4D4F;
        t.batteryFg = 0xFF1B1420;
        t.gear = 0xFF1B1420;
        t.icons = new Icons.Style(0xFFE8E6F0, 0, 0xFFFFB547, 0xFFFFE9A8, 0xFF6FD3FF, 0xFFFFFFFF, 0xFFFFD24D);
        t.nowIcons = new Icons.Style(0xFFFFFFFF, 0, 0xFFFFF1C9, 0xFFFFF1C9, 0xFF1B1420, 0xFFFFFFFF, 0xFFFFF1C9);
        t.good = 0xFF4FD1A5;
        t.bad = 0xFFFF7A6B;
        t.mid = 0xFFFFD24D;
        t.panel = 0xFF24232E;
        return t;
    }
}
