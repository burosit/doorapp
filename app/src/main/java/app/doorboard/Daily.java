package app.doorboard;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.TimeZone;

/** Song of the day, read from the list in assets. */
final class Daily {

    static final class Song {
        final String title;
        final String artist;
        final String url;
        final String tag;

        Song(String title, String artist, String url, String tag) {
            this.title = title;
            this.artist = artist;
            this.url = url;
            this.tag = tag;
        }
    }

    private final List<Song> songs = new ArrayList<>();
    private final int[] songOrder;

    Daily(Context c) {
        try {
            JSONArray a = new JSONArray(Io.readAsset(c, "songs.json"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String tag = o.optString("tag", "");
                songs.add(new Song(o.getString("title"), o.getString("artist"), o.getString("url"),
                        tag.length() == 0 ? null : tag));
            }
        } catch (Exception ignored) {
            // No songs then.
        }
        songOrder = order(songs.size(), 13L);
    }

    /** Days since 1970 in local time, so the pick changes at local midnight. */
    static long dayNumber(long now) {
        return (now + TimeZone.getDefault().getOffset(now)) / 86400000L;
    }

    Song song(long day) {
        if (songs.isEmpty()) return null;
        return songs.get(songOrder[(int) (day % songs.size())]);
    }

    /** A fixed shuffle, so the list isn't shown in file order but stays the same between restarts. */
    private static int[] order(int n, long seed) {
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < n; i++) list.add(i);
        Collections.shuffle(list, new Random(seed));
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = list.get(i);
        return out;
    }
}
