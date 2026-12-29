package com.xddx.remoteassist;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.View;
import android.widget.*;
import java.security.SecureRandom;

final class Ui {
    static final int BLUE = Color.rgb(37, 99, 235), RED = Color.rgb(220, 38, 38), GREEN = Color.rgb(5, 150, 105), GRAY = Color.rgb(107, 114, 128);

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

    static void color(View v, int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(v.getContext(), 10));
        v.setBackground(g);
    }

    static Button button(Context c, LinearLayout parent, String text, int color, View.OnClickListener click) {
        Button b = new Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        color(b, color);
        b.setOnClickListener(click);
        boolean row = parent.getOrientation() == LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(row ? 0 : -1, -2, row ? 1 : 0);
        p.setMargins(dp(c, 3), dp(c, 4), dp(c, 3), dp(c, 4));
        parent.addView(b, p);
        return b;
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
