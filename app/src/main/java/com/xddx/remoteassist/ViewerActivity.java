package com.xddx.remoteassist;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** ฝั่งเครื่องผู้ช่วย */
public class ViewerActivity extends Activity implements Link.Listener {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final String id = Ui.newCode();
    private Link link;
    private int permission, tool;
    private boolean teach = true;
    private long sequence;
    private TextView status;
    private Button teachButton, controlButton;
    private LinearLayout tools, keys;
    private Remote remote;

    private final Runnable hello = new Runnable() {
        public void run() {
            if (permission == 0) link.send("H " + id);
            main.postDelayed(this, 3000);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root = Ui.layout(this, LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.INK);
        root.setPadding(Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4));
        LinearLayout modes = row(root);
        teachButton = Ui.button(this, modes, "โหมดสอน", Ui.BLUE, v -> mode(true));
        controlButton = Ui.button(this, modes, "โหมดควบคุม", Ui.DARK, v -> mode(false));
        status = new TextView(this);
        status.setText("กำลังรอให้อีกเครื่องอนุญาต...");
        status.setTextColor(0xFFCBD5E1);
        status.setTextSize(13);
        status.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        status.setGravity(Gravity.CENTER);
        root.addView(status);
        remote = new Remote(this);
        root.addView(remote, new LinearLayout.LayoutParams(-1, 0, 1));
        status.setOnClickListener(v -> remote.reset());
        tools = row(root);
        String[] names = {"เส้น", "วงกลม", "ลูกศร", "กรอบ"};
        Button[] choices = new Button[4];
        for (int i = 0; i < 4; i++) {
            int n = i;
            choices[i] = Ui.button(this, tools, names[i], i == 0 ? Ui.WHITE : Ui.DARK, v -> {
                tool = n;
                for (int k = 0; k < 4; k++) Ui.color(choices[k], k == n ? Ui.WHITE : Ui.DARK);
            });
        }
        Ui.button(this, tools, "ล้าง", Ui.DARK, v -> command("X", ""));
        keys = row(root);
        String[] actions = {"ย้อนกลับ", "โฮม", "ล่าสุด", "แจ้งเตือน"};
        for (int i = 0; i < 4; i++) {
            int k = i + 1;
            Ui.button(this, keys, actions[i], Ui.DARK, v -> command("K", " " + k));
        }
        keys.setVisibility(View.GONE);
        setContentView(root);
        link = new Link(getIntent().getStringExtra("code"), false, this);
        main.postDelayed(hello, 1000);
    }

    private LinearLayout row(LinearLayout root) {
        LinearLayout l = Ui.layout(this, LinearLayout.HORIZONTAL);
        root.addView(l);
        return l;
    }

    private void mode(boolean wantTeach) {
        if (!wantTeach && permission != 2) {
            Toast.makeText(this, "อีกเครื่องยังไม่ได้อนุญาตให้ควบคุม", Toast.LENGTH_SHORT).show();
            return;
        }
        teach = wantTeach;
        Ui.color(teachButton, teach ? Ui.BLUE : Ui.DARK);
        Ui.color(controlButton, teach ? Ui.DARK : Ui.BLUE);
        tools.setVisibility(teach ? View.VISIBLE : View.GONE);
        keys.setVisibility(teach ? View.GONE : View.VISIBLE);
    }

    private void command(String type, String rest) {
        if (permission > 0) link.send(type + " " + id + " " + (++sequence) + rest);
    }

    @Override
    public void online() {
        main.post(() -> { if (permission == 0) link.send("H " + id); });
    }

    @Override
    public void message(byte[] data) {
        if (data.length == 0) return;
        if (data[0] == 'F') {
            Bitmap b = BitmapFactory.decodeByteArray(data, 1, data.length - 1);
            main.post(() -> {
                if (permission == 0 || b == null) return;
                remote.show(b);
                link.send("A " + id);
            });
            return;
        }
        String[] a = new String(data, StandardCharsets.UTF_8).split(" ");
        main.post(() -> {
            if (a[0].equals("B")) {
                end("อีกเครื่องหยุดแชร์แล้ว");
            } else if (a[0].equals("P") && a.length == 3 && a[1].equals(id)) {
                if (a[2].equals("0")) {
                    end("อีกเครื่องปฏิเสธการเชื่อมต่อ");
                    return;
                }
                permission = a[2].equals("2") ? 2 : 1;
                status.setText("เชื่อมต่อแล้ว ใช้สองนิ้วซูม แตะตรงนี้เพื่อพอดีจอ");
            }
        });
    }

    private void end(String why) {
        if (isFinishing()) return;
        Toast.makeText(this, why, Toast.LENGTH_LONG).show();
        finish();
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        link.send("B " + id);
        link.close();
        super.onDestroy();
    }

    private class Remote extends View {
        private final List<float[]> points = new ArrayList<>();
        private final ScaleGestureDetector pinch;
        private Bitmap image;
        private float zoom = 1, panX, panY, startX, startY, focusX, focusY;
        private long down, hold;
        private boolean moved, multi;

        Remote(Context c) {
            super(c);
            pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector d) {
                    zoom = Math.max(1, Math.min(6, zoom * d.getScaleFactor()));
                    invalidate();
                    return true;
                }
            });
        }

        void show(Bitmap b) {
            if (image != null && (image.getWidth() > image.getHeight()) != (b.getWidth() > b.getHeight())) reset();
            image = b;
            invalidate();
        }

        void reset() {
            zoom = 1;
            panX = panY = 0;
            invalidate();
        }

        private RectF area() {
            float s = Math.min(getWidth() / (float) image.getWidth(), getHeight() / (float) image.getHeight()) * zoom;
            float w = image.getWidth() * s, h = image.getHeight() * s;
            float left = (getWidth() - w) / 2 + panX, top = (getHeight() - h) / 2 + panY;
            return new RectF(left, top, left + w, top + h);
        }

        @Override
        protected void onDraw(Canvas c) {
            if (image == null) return;
            RectF r = area();
            c.drawBitmap(image, null, r, new Paint(Paint.FILTER_BITMAP_FLAG));
            if (teach && points.size() > 1) Mark.draw(c, Collections.singletonList(new Mark(tool, flat())), r.left, r.top, r.width(), r.height());
        }

        private float[] flat() {
            float[] p = new float[points.size() * 2];
            for (int i = 0; i < points.size(); i++) {
                p[i * 2] = points.get(i)[0];
                p[i * 2 + 1] = points.get(i)[1];
            }
            return p;
        }

        private void add(float x, float y) {
            RectF r = area();
            float[] p = {Math.max(0, Math.min(1, (x - r.left) / r.width())), Math.max(0, Math.min(1, (y - r.top) / r.height()))};
            if (points.size() >= 200) points.set(points.size() - 1, p);
            else points.add(p);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (image == null) return true;
            pinch.onTouchEvent(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    points.clear();
                    multi = !area().contains(e.getX(), e.getY());
                    moved = false;
                    hold = 0;
                    down = e.getEventTime();
                    startX = e.getX();
                    startY = e.getY();
                    if (!multi) add(startX, startY);
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    multi = true;
                    points.clear();
                    focusX = (e.getX(0) + e.getX(1)) / 2;
                    focusY = (e.getY(0) + e.getY(1)) / 2;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (e.getPointerCount() > 1) {
                        float x = (e.getX(0) + e.getX(1)) / 2, y = (e.getY(0) + e.getY(1)) / 2;
                        panX += x - focusX;
                        panY += y - focusY;
                        focusX = x;
                        focusY = y;
                    } else if (!multi) {
                        if (!moved && Math.hypot(e.getX() - startX, e.getY() - startY) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
                            moved = true;
                            long waited = e.getEventTime() - down;
                            hold = waited >= 500 ? waited : 0;
                        }
                        if (moved) add(e.getX(), e.getY());
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (!multi && !points.isEmpty()) commit(e.getEventTime() - down);
                    points.clear();
                    break;
                case MotionEvent.ACTION_CANCEL:
                    points.clear();
                    break;
            }
            invalidate();
            return true;
        }

        private void commit(long total) {
            StringBuilder s = new StringBuilder();
            for (float[] p : points) s.append(' ').append(p[0]).append(',').append(p[1]);
            if (!teach) command("G", " " + hold + " " + Math.max(1, total - hold) + s);
            else if (moved) command("D", " " + tool + s);
        }
    }
}
