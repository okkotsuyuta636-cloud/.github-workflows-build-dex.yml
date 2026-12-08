package com.licensekit;

import android.content.Context;
import android.provider.Settings;

import java.security.MessageDigest;

/** SHA-256(ANDROID_ID | packageName). Raw identifiers never leave the device. */
final class DeviceId {
    private DeviceId() {}

    static String get(Context ctx) {
        try {
            String aid = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.ANDROID_ID);
            byte[] h = MessageDigest.getInstance("SHA-256")
                    .digest(((aid == null ? "" : aid) + "|" + ctx.getPackageName()).getBytes("UTF-8"));
            return hex(h);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }
}
