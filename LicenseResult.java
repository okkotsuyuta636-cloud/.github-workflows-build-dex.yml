package com.licensekit;

/** A server answer whose signature, nonce, device and app have all been verified. */
public final class LicenseResult {
    public final boolean ok;
    public final String code;        // OK, INVALID_KEY, REVOKED, INACTIVE, EXPIRED, DEVICE_LIMIT, WRONG_APP
    public final String message;
    public final long serverTime;    // epoch seconds
    public final long expiresAt;     // epoch seconds, 0 = lifetime
    public final long cacheUntil;    // epoch seconds; offline grace limit

    final String rawPayload, rawSignature;  // kept so the signed answer can be re-verified later

    LicenseResult(boolean ok, String code, String message, long serverTime, long expiresAt, long cacheUntil,
                  String rawPayload, String rawSignature) {
        this.rawPayload = rawPayload; this.rawSignature = rawSignature;
        this.ok = ok; this.code = code; this.message = message;
        this.serverTime = serverTime; this.expiresAt = expiresAt; this.cacheUntil = cacheUntil;
    }
}
