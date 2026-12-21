package app.doorboard;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.UnknownHostException;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLException;

/**
 * Checks for a newer build of the app, downloads it and hands it to Android's installer.
 * The newest build and a small version file live on the public doorapp repo's "apk" branch.
 */
final class Updater {
    static final String BASE = "https://raw.githubusercontent.com/burosit/doorapp/apk/";
    static final String FILE = "update.apk";

    interface CheckCallback {
        void onChecked(int versionCode, String versionName, String error);
    }

    interface DownloadCallback {
        void onProgress(int percent);

        void onDone(File apk, String error);
    }

    private Updater() {}

    static int installedVersion(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    static void check(Context c, final CheckCallback cb) {
        final Context app = c.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                int code = 0;
                String name = null;
                String error = null;
                HttpURLConnection con = null;
                try {
                    con = open(app, BASE + "version.json?t=" + System.currentTimeMillis() / 60000L);
                    int status = con.getResponseCode();
                    if (status != 200) throw new IOException("server answered " + status);
                    JSONObject o = new JSONObject(Io.readAll(con.getInputStream()));
                    code = o.getInt("versionCode");
                    name = o.optString("versionName", String.valueOf(code));
                } catch (Exception e) {
                    error = describe(e);
                } finally {
                    if (con != null) con.disconnect();
                }
                final int fc = code;
                final String fn = name;
                final String fe = error;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.onChecked(fc, fn, fe);
                    }
                });
            }
        }).start();
    }

    static void download(Context c, final int expectedVersion, final DownloadCallback cb) {
        final Context app = c.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                File out = null;
                String error = null;
                HttpURLConnection con = null;
                try {
                    File dir = app.getExternalFilesDir(null);
                    if (dir == null) throw new IOException("no storage for the download");
                    out = new File(dir, FILE);
                    con = open(app, BASE + "Doorboard.apk?v=" + expectedVersion);
                    int status = con.getResponseCode();
                    if (status != 200) throw new IOException("server answered " + status);
                    int total = con.getContentLength();
                    InputStream in = con.getInputStream();
                    OutputStream os = new FileOutputStream(out);
                    try {
                        byte[] buf = new byte[16384];
                        long done = 0;
                        int lastPercent = -1;
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            os.write(buf, 0, n);
                            done += n;
                            if (total > 0) {
                                final int percent = (int) (done * 100 / total);
                                if (percent != lastPercent) {
                                    lastPercent = percent;
                                    main.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            cb.onProgress(percent);
                                        }
                                    });
                                }
                            }
                        }
                    } finally {
                        os.close();
                        in.close();
                    }
                    // Make sure it's really a newer Doorboard before handing it over.
                    PackageInfo info = app.getPackageManager().getPackageArchiveInfo(out.getAbsolutePath(), 0);
                    if (info == null) throw new IOException("the download isn't a working app file");
                    if (!app.getPackageName().equals(info.packageName)) throw new IOException("the download is a different app");
                    if (info.versionCode <= installedVersion(app)) throw new IOException("the download isn't newer");
                } catch (Exception e) {
                    error = describe(e);
                } finally {
                    if (con != null) con.disconnect();
                }
                final File fo = error == null ? out : null;
                final String fe = error;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.onDone(fo, fe);
                    }
                });
            }
        }).start();
    }

    /** Whether Android will let this app's download be installed right now. */
    @SuppressWarnings("deprecation")
    static boolean installAllowed(Context c) {
        if (Build.VERSION.SDK_INT >= 26) return c.getPackageManager().canRequestPackageInstalls();
        return Settings.Secure.getInt(c.getContentResolver(), Settings.Secure.INSTALL_NON_MARKET_APPS, 0) == 1;
    }

    /** The settings screen where installing from unknown sources is switched on. */
    static Intent installSettings(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            return new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.getPackageName()));
        }
        return new Intent(Settings.ACTION_SECURITY_SETTINGS);
    }

    /** Opens Android's own install screen for the downloaded file. */
    @SuppressWarnings("deprecation")
    static Intent installIntent(Context c, File apk) {
        Intent i = new Intent(Intent.ACTION_VIEW);
        if (Build.VERSION.SDK_INT >= 24) {
            i.setDataAndType(Uri.parse("content://" + c.getPackageName() + ".apk/" + FILE), "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            i.setDataAndType(Uri.fromFile(apk), "application/vnd.android.package-archive");
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    private static HttpURLConnection open(Context app, String url) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        if (con instanceof HttpsURLConnection) ((HttpsURLConnection) con).setSSLSocketFactory(Tls.factory(app));
        con.setConnectTimeout(15000);
        con.setReadTimeout(30000);
        con.setUseCaches(false);
        con.setRequestProperty("Cache-Control", "no-cache");
        con.setRequestProperty("User-Agent", "Doorboard updater");
        return con;
    }

    private static String describe(Exception e) {
        if (e instanceof UnknownHostException) return "no internet";
        if (e instanceof SSLException) return "secure connection failed";
        String m = e.getMessage();
        if (m == null || m.length() == 0) m = e.getClass().getSimpleName();
        return m.length() > 80 ? m.substring(0, 80) : m;
    }
}
