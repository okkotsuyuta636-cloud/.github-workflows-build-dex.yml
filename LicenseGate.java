package com.licensekit;

import android.app.Activity;
import android.content.Context;

/**
 * Entry point.
 *
 *   LicenseGate.check(activity);                    // config from manifest <meta-data>
 *   LicenseGate.check(activity, config, listener);  // config from code
 *
 * Flow: a valid cached (signed) answer => allow immediately + silent re-check in background.
 * Otherwise show the dialog. Revocation/expiry detected in the background re-check re-opens the dialog.
 */
public final class LicenseGate {
    public interface Listener {
        void onAllowed(LicenseResult result);
        void onDenied();   // user pressed Exit
    }

    private static LicenseDialog current;   // one dialog at a time

    private LicenseGate() {}

    public static void check(Activity activity) {
        check(activity, LicenseConfig.fromManifest(activity), null);
    }

    public static void check(final Activity activity, final LicenseConfig cfg, final Listener listener) {
        final Context app = activity.getApplicationContext();
        final LicenseStore store = new LicenseStore(app, cfg);
        final LicenseClient client = new LicenseClient(app, cfg);

        LicenseResult cached = store.validCached();
        if (cached != null) {
            if (listener != null) listener.onAllowed(cached);
            final String key = store.savedKey();
            if (key != null) backgroundRecheck(activity, cfg, store, client, key, listener);
            return;
        }
        showDialog(activity, cfg, store, client, listener, store.savedKey(), null);
    }

    private static void backgroundRecheck(final Activity activity, final LicenseConfig cfg, final LicenseStore store,
                                          final LicenseClient client, final String key, final Listener listener) {
        client.verify(key, new LicenseClient.Callback() {
            @Override public void onResult(LicenseResult r) {
                if (r.ok) { store.save(key, r.rawPayload, r.rawSignature, r); return; }
                store.clear();   // revoked / deactivated / expired on the server
                if (!activity.isFinishing())
                    showDialog(activity, cfg, store, client, listener, null, r.message);
            }
            @Override public void onError(String message) { /* offline: keep grace period */ }
        });
    }

    private static void showDialog(final Activity activity, final LicenseConfig cfg, final LicenseStore store,
                                   final LicenseClient client, final Listener listener,
                                   final String prefill, final String initialMessage) {
        if (current != null && current.isShowing()) return;
        final LicenseDialog[] holder = new LicenseDialog[1];
        holder[0] = new LicenseDialog(activity, cfg, new LicenseDialog.Listener() {
            @Override public void onSubmit(final String key) {
                client.verify(key, new LicenseClient.Callback() {
                    @Override public void onResult(final LicenseResult r) {
                        if (!r.ok) { store.clear(); holder[0].showFailure(r.message); return; }
                        store.save(key, r.rawPayload, r.rawSignature, r);
                        holder[0].showSuccess("License verified. Thank you!", new Runnable() {
                            @Override public void run() { current = null; if (listener != null) listener.onAllowed(r); }
                        });
                    }
                    @Override public void onError(String message) { holder[0].showFailure(message); }
                });
            }
            @Override public void onExit() {
                holder[0].dismiss(); current = null;
                if (listener != null) listener.onDenied();
                activity.finishAffinity();
            }
        });
        current = holder[0];
        holder[0].show(prefill);
        if (initialMessage != null) holder[0].showFailure(initialMessage);
        else if (prefill != null) holder[0].submitProgrammatically(prefill);
    }
}
