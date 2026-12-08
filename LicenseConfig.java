package com.licensekit;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable configuration. Contains ONLY public information (URL + public key). */
public final class LicenseConfig {
    public final String baseUrl;          // https://license.example.com (no trailing slash)
    public final String appId;            // sent to server; license may be bound to it
    public final String publicKeyB64;     // X.509 SPKI, base64 (from tools/gen_secrets.py)
    public final List<String> pins;       // optional SPKI SHA-256 pins, base64 ("sha256/" prefix optional)
    public final String brandName;
    public final int brandColor;
    public final String supportText;      // optional line shown under the form

    private LicenseConfig(Builder b) {
        if (b.baseUrl == null || !b.baseUrl.startsWith("https://"))
            throw new IllegalArgumentException("baseUrl must start with https://");
        if (b.publicKeyB64 == null || b.publicKeyB64.length() < 80)
            throw new IllegalArgumentException("publicKey missing");
        this.baseUrl = b.baseUrl.replaceAll("/+$", "");
        this.appId = b.appId;
        this.publicKeyB64 = b.publicKeyB64;
        this.pins = Collections.unmodifiableList(new ArrayList<String>(b.pins));
        this.brandName = b.brandName;
        this.brandColor = b.brandColor;
        this.supportText = b.supportText;
    }

    public static final class Builder {
        String baseUrl, appId = "*", publicKeyB64, brandName = "License", supportText;
        int brandColor = Color.parseColor("#3B5BDB");
        final List<String> pins = new ArrayList<String>();

        public Builder baseUrl(String v) { baseUrl = v; return this; }
        public Builder appId(String v) { appId = v; return this; }
        public Builder publicKey(String v) { publicKeyB64 = v == null ? null : v.replaceAll("\\s", ""); return this; }
        public Builder pin(String v) { if (v != null && v.length() > 0) pins.add(v.replace("sha256/", "").trim()); return this; }
        public Builder brandName(String v) { brandName = v; return this; }
        public Builder brandColor(int v) { brandColor = v; return this; }
        public Builder supportText(String v) { supportText = v; return this; }
        public LicenseConfig build() { return new LicenseConfig(this); }
    }

    /**
     * Reads config from AndroidManifest <meta-data> (convenient when patching an APK, because the
     * manifest is easy to edit). Keys: com.licensekit.BASE_URL, PUBLIC_KEY, APP_ID, PINS (comma separated),
     * BRAND_NAME, BRAND_COLOR (#RRGGBB), SUPPORT_TEXT.
     */
    public static LicenseConfig fromManifest(Context ctx) {
        try {
            ApplicationInfo ai = ctx.getPackageManager()
                    .getApplicationInfo(ctx.getPackageName(), PackageManager.GET_META_DATA);
            Bundle m = ai.metaData;
            if (m == null) throw new IllegalStateException("No <meta-data> found");
            Builder b = new Builder()
                    .baseUrl(m.getString("com.licensekit.BASE_URL"))
                    .publicKey(m.getString("com.licensekit.PUBLIC_KEY"))
                    .appId(m.getString("com.licensekit.APP_ID", ctx.getPackageName()))
                    .brandName(m.getString("com.licensekit.BRAND_NAME", "License"))
                    .supportText(m.getString("com.licensekit.SUPPORT_TEXT"));
            String color = m.getString("com.licensekit.BRAND_COLOR");
            if (color != null) b.brandColor(Color.parseColor(color));
            String pins = m.getString("com.licensekit.PINS");
            if (pins != null) for (String p : pins.split(",")) b.pin(p);
            return b.build();
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }
}
