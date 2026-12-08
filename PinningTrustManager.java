package com.licensekit;

import android.util.Base64;

import java.security.MessageDigest;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.List;

import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/** Normal system validation PLUS: at least one cert in the chain must match a pinned SPKI hash. */
final class PinningTrustManager implements X509TrustManager {
    private final X509TrustManager delegate;
    private final List<String> pins;

    PinningTrustManager(List<String> pins) throws Exception {
        TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        f.init((java.security.KeyStore) null);
        X509TrustManager found = null;
        for (TrustManager tm : f.getTrustManagers()) if (tm instanceof X509TrustManager) found = (X509TrustManager) tm;
        if (found == null) throw new IllegalStateException("No X509TrustManager");
        this.delegate = found;
        this.pins = pins;
    }

    @Override public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
        delegate.checkClientTrusted(chain, authType);
    }

    @Override public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
        delegate.checkServerTrusted(chain, authType);
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (X509Certificate c : chain) {
                String h = Base64.encodeToString(md.digest(c.getPublicKey().getEncoded()), Base64.NO_WRAP);
                if (pins.contains(h)) return;
            }
        } catch (Exception e) {
            throw new CertificateException(e);
        }
        throw new CertificateException("Certificate pin mismatch");
    }

    @Override public X509Certificate[] getAcceptedIssuers() { return delegate.getAcceptedIssuers(); }
}
