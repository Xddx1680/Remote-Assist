package com.xddx.remoteassist;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.*;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

public class ControlService extends AccessibilityService {
    static ControlService instance;
    private final List<Mark> marks = new ArrayList<>();
    private View question, badge, overlay;

    @Override
    protected void onServiceConnected() {
        instance = this;
        if (ShareService.instance != null) badge(true);
    }

    public void onAccessibilityEvent(AccessibilityEvent e) {}

    public void onInterrupt() {}

    @Override
    public boolean onUnbind(Intent i) {
        stopService(new Intent(this, ShareService.class));
        instance = null;
        return false;
    }

    private WindowManager windows() {
        return (WindowManager) getSystemService(WINDOW_SERVICE);
    }

    private WindowManager.LayoutParams params(int w, int h, int flags) {
        return new WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | flags, PixelFormat.TRANSLUCENT);
    }

    private void remove(View v) {
        if (v != null) windows().removeView(v);
    }

    void badge(boolean show) {
        remove(badge);
        badge = null;
        if (!show) return;
        LinearLayout box = Ui.layout(this, LinearLayout.VERTICAL);
        Button b = Ui.button(this, box, "● กำลังแชร์ · แตะเพื่อหยุด", Ui.RED, v -> stopService(new Intent(this, ShareService.class)));
        b.setTextSize(11);
        WindowManager.LayoutParams p = params(Ui.dp(this, 190), -2, 0);
        p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        windows().addView(box, p);
        badge = box;
    }

    /** ถามเจ้าของเครื่องก่อนทุกครั้งที่มีผู้ช่วยรายใหม่ */
    void ask(IntConsumer answer) {
        dismiss();
        LinearLayout box = Ui.layout(this, LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));
        Ui.color(box, Color.WHITE);
        TextView t = new TextView(this);
        t.setText("มีผู้ขอเชื่อมต่อ\nอนุญาตเฉพาะคนที่คุณรู้จักและไว้ใจ อย่าเปิดแอปธนาคารระหว่างแชร์");
        t.setTextColor(Color.BLACK);
        t.setTextSize(17);
        box.addView(t);
        Ui.button(this, box, "อนุญาตสอน (ดูและวาด)", Ui.BLUE, v -> { dismiss(); answer.accept(1); });
        Button full = Ui.button(this, box, "อนุญาตควบคุมเครื่อง", Ui.GREEN, v -> { dismiss(); answer.accept(2); });
        Ui.button(this, box, "ปฏิเสธ", Ui.GRAY, v -> { dismiss(); answer.accept(0); });
        windows().addView(box, params(Math.min(Ui.dp(this, 320), Ui.screen(this).widthPixels), -2, 0));
        question = box;
        Ui.mark(full, "allow");
    }

    void dismiss() {
        remove(question);
        question = null;
    }

    void draw(Mark mark) {
        if (overlay == null) {
            overlay = new View(this) {
                @Override
                protected void onDraw(Canvas c) {
                    int[] at = new int[2];
                    getLocationOnScreen(at);
                    DisplayMetrics m = Ui.screen(ControlService.this);
                    Mark.draw(c, marks, -at[0], -at[1], m.widthPixels, m.heightPixels);
                }
            };
            DisplayMetrics m = Ui.screen(this);
            WindowManager.LayoutParams p = params(m.widthPixels, m.heightPixels, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            p.gravity = Gravity.TOP | Gravity.LEFT;
            if (Build.VERSION.SDK_INT >= 30) p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            windows().addView(overlay, p);
        }
        if (marks.size() >= 100) marks.remove(0);
        marks.add(mark);
        overlay.invalidate();
    }

    void clear() {
        marks.clear();
        remove(overlay);
        overlay = null;
    }

    void key(int k) {
        // เฉพาะ ย้อนกลับ(1) โฮม(2) แอปล่าสุด(3) แจ้งเตือน(4)
        if (k >= 1 && k <= 4) performGlobalAction(k);
    }

    void gesture(long hold, long duration, float[] p) {
        if (p.length < 2) return;
        DisplayMetrics m = Ui.screen(this);
        float w = m.widthPixels - 1, h = m.heightPixels - 1;
        Path path = new Path();
        path.moveTo(p[0] * w, p[1] * h);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i] * w, p[i + 1] * h);
        long time = Math.max(1, Math.min(10000, duration));
        if (hold <= 0 || p.length < 4) {
            dispatch(new GestureDescription.StrokeDescription(path, 0, time), null);
            return;
        }
        // ลาก: กดค้างก่อนแล้วจึงเลื่อน
        Path still = new Path();
        still.moveTo(p[0] * w, p[1] * h);
        GestureDescription.StrokeDescription first = new GestureDescription.StrokeDescription(still, 0, Math.min(10000, hold), true);
        dispatch(first, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription g) {
                dispatch(first.continueStroke(path, 0, time, false), null);
            }
        });
    }

    private void dispatch(GestureDescription.StrokeDescription stroke, GestureResultCallback callback) {
        dispatchGesture(new GestureDescription.Builder().addStroke(stroke).build(), callback, null);
    }
}
