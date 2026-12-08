package com.licensekit;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;

/** Talks to the license server and verifies the signed answer. No third-party dependencies. */
public final class LicenseClient {
    public interface Callback {
        void onResult(LicenseResult result);   // server gave a verified answer (ok or not)
        void onError(String message);          // network / protocol / signature problem
    }

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final SecureRandom RNG = new SecureRandom();

    private final Context ctx;
    private final LicenseConfig cfg;

    public LicenseClient(Context ctx, LicenseConfig cfg) {
        this.ctx = ctx.getApplicationContext();
        this.cfg = cfg;
    }

    public void verify(final String licenseKey, final Callback cb) {
        IO.execute(new Runnable() {
            @Override public void run() {
                LicenseResult r = null; String error = null;
                try {
                    r = verifyBlocking(licenseKey);
                } catch (Exception e) {
                    error = e.getMessage() == null ? "Network error" : e.getMessage();
                }
                final LicenseResult fr = r; final String fe = error;
                MAIN.post(new Runnable() {
                    @Override public void run() { if (fr != null) cb.onResult(fr); else cb.onError(fe); }
                });
            }
        });
    }

    /** Must not be called on the main thread. */
    LicenseResult verifyBlocking(String licenseKey) throws Exception {
        String deviceId = DeviceId.get(ctx);
        byte[] n = new byte[16]; RNG.nextBytes(n);
        String nonce = DeviceId.hex(n);

        JSONObject req = new JSONObject();
        req.put("license_key", licenseKey);
        req.put("device_id", deviceId);
        req.put("app_id", cfg.appId);
        req.put("nonce", nonce);

        HttpsURLConnection c = (HttpsURLConnection) new URL(cfg.baseUrl + "/api/v1/verify").openConnection();
        try {
            if (!cfg.pins.isEmpty()) {
                SSLContext sc = SSLContext.getInstance("TLS");
                sc.init(null, new TrustManager[]{new PinningTrustManager(cfg.pins)}, null);
                c.setSSLSocketFactory(sc.getSocketFactory());
            }
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            OutputStream os = c.getOutputStream();
            os.write(req.toString().getBytes("UTF-8"));
            os.close();

            int code = c.getResponseCode();
            if (code == 429) throw new Exception("Too many attempts. Please wait and try again.");
            if (code != 200) throw new Exception("Server error (" + code + ")");
            JSONObject body = new JSONObject(readLimited(c.getInputStream()));
            return parseAndCheck(cfg, body.getString("payload"), body.getString("signature"),
                    deviceId, nonce);
        } finally {
            c.disconnect();
        }
    }

    /** Verifies signature + binding. expectedNonce==null skips the nonce check (used for cached answers). */
    static LicenseResult parseAndCheck(LicenseConfig cfg, String payloadB64, String sigB64,
                                       String deviceId, String expectedNonce) throws Exception {
        byte[] payload = Base64.decode(payloadB64, Base64.DEFAULT);
        byte[] sig = Base64.decode(sigB64, Base64.DEFAULT);
        PublicKey pk = LicenseCrypto.parsePublicKey(cfg.publicKeyB64);
        if (!LicenseCrypto.verify(pk, payload, sig)) throw new Exception("Untrusted server response");
        JSONObject p = new JSONObject(new String(payload, "UTF-8"));
        if (!deviceId.equals(p.optString("device_id"))) throw new Exception("Response not for this device");
        if (!cfg.appId.equals(p.optString("app_id"))) throw new Exception("Response not for this app");
        if (expectedNonce != null && !expectedNonce.equals(p.optString("nonce")))
            throw new Exception("Stale response");
        return new LicenseResult(p.getBoolean("ok"), p.optString("code"), p.optString("message"),
                p.optLong("server_time"), p.isNull("expires_at") ? 0 : p.optLong("expires_at"),
                p.optLong("cache_until"), payloadB64, sigB64);
    }

    private static String readLimited(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[2048]; int r;
        while ((r = in.read(buf)) > 0) {
            out.write(buf, 0, r);
            if (out.size() > 16 * 1024) throw new Exception("Response too large");
        }
        return out.toString("UTF-8");
    }
}
