package app.doorboard;

import android.content.res.AssetManager;
import android.graphics.Typeface;

import java.util.HashMap;
import java.util.Map;

/** Loads the bundled fonts once. Falls back to the system font if one can't be read. */
final class Fonts {
    private final AssetManager assets;
    private final Map<String, Typeface> cache = new HashMap<>();

    Fonts(AssetManager assets) {
        this.assets = assets;
    }

    Typeface get(String file) {
        if (file == null) return Typeface.DEFAULT;
        Typeface t = cache.get(file);
        if (t != null) return t;
        try {
            t = Typeface.createFromAsset(assets, "fonts/" + file);
        } catch (RuntimeException e) {
            t = Typeface.DEFAULT;
        }
        cache.put(file, t);
        return t;
    }
}
