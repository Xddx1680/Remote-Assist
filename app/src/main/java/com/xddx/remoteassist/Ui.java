package com.xddx.remoteassist;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.hardware.display.DisplayManager;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.View;
import android.widget.*;
import java.security.SecureRandom;

final class Ui {
    static final int BG = 0xFFF5F7FA, WHITE = 0xFFFFFFFF, SOFT = 0xFFFEF2F2, LINE = 0xFFDCE3EC;
    static final int INK = 0xFF0F172A, MUTED = 0xFF5B6B82;
    static final int BLUE = 0xFF1D4ED8, RED = 0xFFB91C1C, GREEN = 0xFF047857, GRAY = 0xFF334155, DARK = 0xFF1E293B;

    static int dp(Context c, int v) {
        return (int) (v * c.getResources().getDisplayMetrics().density);
    }

    static DisplayMetrics screen(Context c) {
        DisplayMetrics m = new DisplayMetrics();
        c.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m);
        return m;
    }

    static LinearLayout layout(Context c, int orientation) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(orientation);
        return l;
    }

    /** พื้นหลังมุมมน ปุ่มมีเอฟเฟกต์แตะ สีอ่อนมีเส้นขอบและตัวอักษรเข้ม */
    static void color(View v, int fill) {
        Context c = v.getContext();
        boolean light = fill == WHITE || fill == SOFT;
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, v instanceof Button ? 10 : 16));
        if (light) g.setStroke(dp(c, 1), fill == SOFT ? 0xFFF5C2C2 : LINE);
        if (v instanceof Button) {
            ((Button) v).setTextColor(fill == SOFT ? RED : light ? INK : WHITE);
            v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33808080), g, null));
        } else {
            v.setBackground(g);
        }
    }

    static Button button(Context c, LinearLayout parent, String text, int color, View.OnClickListener click) {
        Button b = new Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setStateListAnimator(null);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(c, 48));
        b.setMinimumHeight(dp(c, 48));
        color(b, color);
        b.setPadding(dp(c, 6), dp(c, 6), dp(c, 6), dp(c, 6));
        b.setOnClickListener(click);
        boolean row = parent.getOrientation() == LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(row ? 0 : -1, -2, row ? 1 : 0);
        p.setMargins(dp(c, 3), dp(c, 4), dp(c, 3), dp(c, 4));
        parent.addView(b, p);
        return b;
    }

    static TextView text(LinearLayout parent, String s, int sp, int color, boolean bold) {
        Context c = parent.getContext();
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(dp(c, 3), dp(c, 2), dp(c, 3), dp(c, 4));
        parent.addView(t);
        return t;
    }

    static LinearLayout card(LinearLayout parent) {
        Context c = parent.getContext();
        LinearLayout box = layout(c, LinearLayout.VERTICAL);
        box.setPadding(dp(c, 14), dp(c, 16), dp(c, 14), dp(c, 14));
        color(box, WHITE);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(c, 16);
        parent.addView(box, p);
        return box;
    }

    static String newCode() {
        String letters = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
        SecureRandom r = new SecureRandom();
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 10; i++) s.append(letters.charAt(r.nextInt(letters.length())));
        return s.toString();
    }

    static boolean debug(Context c) {
        return (c.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
    }

    /** เฉพาะ debug build: บอกตำแหน่งปุ่มให้ชุดทดสอบ */
    static void mark(View v, String name) {
        if (!debug(v.getContext())) return;
        v.postDelayed(() -> {
            int[] l = new int[2];
            v.getLocationOnScreen(l);
            Log.i("E2E", name + " " + (l[0] + v.getWidth() / 2) + " " + (l[1] + v.getHeight() / 2));
        }, 1000);
    }
}
