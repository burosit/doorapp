package app.doorboard;

import android.content.Context;
import android.content.res.AssetManager;

import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * Android 6 does not know some of the newer certificate authorities that websites use today
 * (Let's Encrypt among them). This trusts the tablet's own list first, then a few newer root
 * certificates shipped inside the app.
 */
final class Tls {
    private static SSLSocketFactory factory;

    private Tls() {}

    static synchronized SSLSocketFactory factory(Context c) throws GeneralSecurityException, IOException {
        if (factory != null) return factory;

        TrustManagerFactory systemTmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        systemTmf.init((KeyStore) null);
        final X509TrustManager system = first(systemTmf);

        KeyStore store = KeyStore.getInstance(KeyStore.getDefaultType());
        store.load(null, null);
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        AssetManager assets = c.getAssets();
        String[] names = assets.list("certs");
        int count = 0;
        if (names != null) {
            for (String name : names) {
                InputStream in = assets.open("certs/" + name);
                try {
                    Certificate cert = cf.generateCertificate(in);
                    store.setCertificateEntry("extra" + count++, cert);
                } catch (CertificateException ignored) {
                    // Skip a file that cannot be read.
                } finally {
                    in.close();
                }
            }
        }
        TrustManagerFactory extraTmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        extraTmf.init(store);
        final X509TrustManager extra = first(extraTmf);

        X509TrustManager both = new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
                system.checkClientTrusted(chain, authType);
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
                try {
                    system.checkServerTrusted(chain, authType);
                } catch (CertificateException e) {
                    extra.checkServerTrusted(chain, authType);
                }
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                X509Certificate[] a = system.getAcceptedIssuers();
                X509Certificate[] b = extra.getAcceptedIssuers();
                X509Certificate[] out = new X509Certificate[a.length + b.length];
                System.arraycopy(a, 0, out, 0, a.length);
                System.arraycopy(b, 0, out, a.length, b.length);
                return out;
            }
        };

        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(null, new TrustManager[]{both}, null);
        factory = ctx.getSocketFactory();
        return factory;
    }

    private static X509TrustManager first(TrustManagerFactory tmf) throws GeneralSecurityException {
        for (TrustManager tm : tmf.getTrustManagers()) {
            if (tm instanceof X509TrustManager) return (X509TrustManager) tm;
        }
        throw new GeneralSecurityException("No X509TrustManager");
    }
}
