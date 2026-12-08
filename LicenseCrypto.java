package com.licensekit;

import android.util.Base64;

import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;

final class LicenseCrypto {
    private LicenseCrypto() {}

    static PublicKey parsePublicKey(String b64) throws Exception {
        byte[] der = Base64.decode(b64, Base64.DEFAULT);
        return KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(der));
    }

    /** ECDSA P-256 / SHA-256, DER-encoded signature (what the Python server produces). */
    static boolean verify(PublicKey key, byte[] payload, byte[] signature) {
        try {
            Signature s = Signature.getInstance("SHA256withECDSA");
            s.initVerify(key);
            s.update(payload);
            return s.verify(signature);
        } catch (Exception e) {
            return false;
        }
    }
}
