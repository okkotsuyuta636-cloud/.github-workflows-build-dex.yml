package com.licensekit;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.CycleInterpolator;
import android.view.animation.TranslateAnimation;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** Branded license dialog built entirely in code (no XML/resources => easy to ship as a single dex). */
final class LicenseDialog {
    interface Listener {
        void onSubmit(String key);
        void onExit();
    }

    private final Activity act;
    private final LicenseConfig cfg;
    private final Listener listener;
    private Dialog dialog;
    private EditText input;
    private Button verifyBtn;
    private ProgressBar spinner;
    private TextView status;
    private boolean busy;

    LicenseDialog(Activity act, LicenseConfig cfg, Listener l) {
        this.act = act; this.cfg = cfg; this.listener = l;
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, act.getResources().getDisplayMetrics());
    }

    private GradientDrawable rounded(int fill, int radiusDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill); g.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) g.setStroke(dp(1), strokeColor);
        return g;
    }

    void show(String prefill) {
        if (dialog != null && dialog.isShowing()) return;
        dialog = new Dialog(act);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(false);
        dialog.setCanceledOnTouchOutside(false);

        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(24), dp(24), dp(16));
        root.setBackground(rounded(Color.WHITE, 20, 0));

        // brand badge
        TextView badge = new TextView(act);
        String name = cfg.brandName == null || cfg.brandName.length() == 0 ? "L" : cfg.brandName;
        badge.setText(name.substring(0, 1).toUpperCase());
        badge.setTextColor(Color.WHITE); badge.setTextSize(24); badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL); circle.setColor(cfg.brandColor);
        badge.setBackground(circle);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(56), dp(56));
        bp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(badge, bp);

        TextView title = text(cfg.brandName, 20, Color.parseColor("#1B1F27"), true);
        title.setGravity(Gravity.CENTER); title.setPadding(0, dp(12), 0, dp(2));
        root.addView(title);
        TextView sub = text("Enter your license key to continue", 14, Color.parseColor("#667085"), false);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub);

        input = new EditText(act);
        input.setHint("XXXXX-XXXXX-XXXXX-XXXXX");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(23)});
        input.setTextColor(Color.parseColor("#1B1F27")); input.setHintTextColor(Color.parseColor("#98A2B3"));
        input.setTypeface(Typeface.MONOSPACE); input.setGravity(Gravity.CENTER);
        input.setPadding(dp(12), dp(12), dp(12), dp(12));
        input.setBackground(rounded(Color.parseColor("#F4F5F7"), 12, Color.parseColor("#E4E7EC")));
        input.addTextChangedListener(new TextWatcher() {
            boolean self;
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable e) {
                if (self) return;
                String raw = e.toString().toUpperCase().replaceAll("[^A-Z0-9]", "");
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < raw.length() && i < 20; i++) { if (i > 0 && i % 5 == 0) sb.append('-'); sb.append(raw.charAt(i)); }
                if (!sb.toString().equals(e.toString())) { self = true; e.replace(0, e.length(), sb.toString()); self = false; }
            }
        });
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ip.topMargin = dp(20);
        root.addView(input, ip);

        verifyBtn = new Button(act);
        verifyBtn.setText("Verify License"); verifyBtn.setAllCaps(false);
        verifyBtn.setTextColor(Color.WHITE); verifyBtn.setTypeface(Typeface.DEFAULT_BOLD);
        verifyBtn.setBackground(rounded(cfg.brandColor, 12, 0));
        verifyBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { submit(); }
        });
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        vp.topMargin = dp(14);
        root.addView(verifyBtn, vp);

        spinner = new ProgressBar(act);   // indeterminate spinner = loading animation
        spinner.setIndeterminate(true); spinner.setVisibility(View.GONE);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(dp(28), dp(28));
        sp.gravity = Gravity.CENTER_HORIZONTAL; sp.topMargin = dp(12);
        root.addView(spinner, sp);

        status = text("", 13, Color.parseColor("#667085"), false);
        status.setGravity(Gravity.CENTER); status.setPadding(0, dp(10), 0, 0);
        root.addView(status);

        if (cfg.supportText != null) {
            TextView s = text(cfg.supportText, 12, Color.parseColor("#98A2B3"), false);
            s.setGravity(Gravity.CENTER); s.setPadding(0, dp(8), 0, 0);
            root.addView(s);
        }

        Button exit = new Button(act);
        exit.setText("Exit"); exit.setAllCaps(false); exit.setBackgroundColor(Color.TRANSPARENT);
        exit.setTextColor(Color.parseColor("#667085"));
        exit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { listener.onExit(); }
        });
        root.addView(exit, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (act.getResources().getDisplayMetrics().widthPixels * 0.9f), ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setWindowAnimations(android.R.style.Animation_Dialog);
        }
        if (prefill != null) input.setText(prefill);
        if (!act.isFinishing()) dialog.show();
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(act);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private void submit() {
        if (busy) return;
        String key = input.getText().toString().trim();
        if (key.replace("-", "").length() != 20) { showFailure("Please enter the full 20-character key."); return; }
        setBusy(true);
        listener.onSubmit(key);
    }

    /** Called by LicenseGate to start verification of a stored key without user interaction. */
    void submitProgrammatically(String key) {
        if (input != null) input.setText(key);
        setBusy(true);
        listener.onSubmit(key);
    }

    private void setBusy(boolean b) {
        busy = b;
        spinner.setVisibility(b ? View.VISIBLE : View.GONE);
        verifyBtn.setEnabled(!b); input.setEnabled(!b);
        verifyBtn.setAlpha(b ? 0.6f : 1f);
        verifyBtn.setText(b ? "Verifying…" : "Verify License");
        if (b) { status.setText(""); }
    }

    void showFailure(String msg) {
        if (dialog == null) return;
        setBusy(false);
        status.setTextColor(Color.parseColor("#C92A2A")); status.setText(msg);
        TranslateAnimation shake = new TranslateAnimation(0, dp(8), 0, 0);   // visual feedback
        shake.setDuration(350); shake.setInterpolator(new CycleInterpolator(3));
        input.startAnimation(shake);
    }

    void showSuccess(String msg, final Runnable done) {
        if (dialog == null) { done.run(); return; }
        setBusy(false);
        verifyBtn.setEnabled(false);
        status.setTextColor(Color.parseColor("#2B8A3E")); status.setText("✓ " + msg);
        status.setAlpha(0f); status.animate().alpha(1f).setDuration(250).start();
        status.postDelayed(new Runnable() {
            @Override public void run() { dismiss(); done.run(); }
        }, 900);
    }

    void dismiss() {
        try { if (dialog != null && dialog.isShowing()) dialog.dismiss(); } catch (Exception ignored) {}
        dialog = null;
    }

    boolean isShowing() { return dialog != null && dialog.isShowing(); }
}
