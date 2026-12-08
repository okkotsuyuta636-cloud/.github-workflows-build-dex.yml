package com.licensekit;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Remembers the key and the last SIGNED server answer. The answer is re-verified on every read,
 * so editing the preferences file cannot fabricate a valid license.
 */
final class LicenseStore {
    private static final long CLOCK_SLACK_MS = 5 * 60 * 1000L;
    private final SharedPreferences sp;
    private final LicenseConfig cfg;
    private final String deviceId;

    LicenseStore(Context ctx, LicenseConfig cfg) {
        this.sp = ctx.getSharedPreferences("licensekit_state", Context.MODE_PRIVATE);
        this.cfg = cfg;
        this.deviceId = DeviceId.get(ctx);
    }

    String savedKey() { return sp.getString("key", null); }

    void save(String key, String payloadB64, String sigB64, LicenseResult r) {
        sp.edit().putString("key", key).putString("payload", payloadB64).putString("sig", sigB64)
                .putLong("last_server_time", r.serverTime).putLong("last_seen", System.currentTimeMillis()).apply();
    }

    void clear() { sp.edit().clear().apply(); }

    /** Returns a still-valid cached answer or null (=> must go online). */
    LicenseResult validCached() {
        try {
            String p = sp.getString("payload", null), s = sp.getString("sig", null);
            if (p == null || s == null) return null;
            LicenseResult r = LicenseClient.parseAndCheck(cfg, p, s, deviceId, null);
            long now = System.currentTimeMillis();
            long floor = Math.max(sp.getLong("last_seen", 0), r.serverTime * 1000L);
            if (now + CLOCK_SLACK_MS < floor) return null;           // clock rolled back
            sp.edit().putLong("last_seen", Math.max(now, sp.getLong("last_seen", 0))).apply();
            if (!r.ok || now >= r.cacheUntil * 1000L) return null;   // grace period over
            if (r.expiresAt != 0 && now >= r.expiresAt * 1000L) return null;
            return r;
        } catch (Exception e) {
            return null;
        }
    }
}
