package app.doorboard;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Hands the downloaded update to Android's installer on Android 7 and newer, which refuse plain
 * file links. Serves that one file, read-only, and nothing else. Not reachable by other apps
 * except through the one-time permission the install screen gets.
 */
public class ApkProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!Updater.FILE.equals(uri.getLastPathSegment()) || !"r".equals(mode)) throw new FileNotFoundException();
        File dir = getContext() == null ? null : getContext().getExternalFilesDir(null);
        if (dir == null) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(new File(dir, Updater.FILE), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sortOrder) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] args) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        return 0;
    }
}
