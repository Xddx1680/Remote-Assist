package com.xddx.remoteassist;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.util.DisplayMetrics;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/** ฝั่งเครื่องปลายทาง: จับภาพหน้าจอและรับคำสั่งจากผู้ช่วยที่ได้รับอนุญาตแล้วเท่านั้น */
public class ShareService extends Service implements Link.Listener {
    static ShareService instance;
    static String code = "";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<String> denied = new HashSet<>();
    private Link link;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private Bitmap latest;
    private int width, height, permission; // 0 ไม่อนุญาต, 1 สอน, 2 ควบคุม
    private boolean dirty, waiting;
    private long sentAt, sequence;
    private String helper, pending;

    public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i == null || "stop".equals(i.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (instance != null) return START_NOT_STICKY;
        instance = this;
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("share", "แชร์หน้าจอ", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, ShareService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "share")
                .setSmallIcon(android.R.drawable.ic_menu_share)
                .setContentTitle("กำลังแชร์หน้าจอ")
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "หยุดแชร์", stop).build())
                .build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(1, n);
        projection = getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK, (Intent) i.getParcelableExtra("data"));
        projection.registerCallback(new MediaProjection.Callback() {
            @Override
            public void onStop() { stopSelf(); }
        }, main);
        configure();
        link = new Link(code, true, this);
        main.post(tick);
        if (ControlService.instance != null) ControlService.instance.badge(true);
        return START_NOT_STICKY;
    }

    /** ปรับขนาดภาพตามการหมุนหน้าจอ */
    private void configure() {
        DisplayMetrics m = Ui.screen(this);
        float scale = Math.min(1f, 960f / Math.max(m.widthPixels, m.heightPixels));
        int w = Math.round(m.widthPixels * scale), h = Math.round(m.heightPixels * scale);
        if (w == width && h == height) return;
        width = w;
        height = h;
        ImageReader next = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3);
        if (display == null) {
            display = projection.createVirtualDisplay("assist", w, h, m.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, next.getSurface(), null, null);
        } else {
            display.resize(w, h, m.densityDpi);
            display.setSurface(next.getSurface());
        }
        if (reader != null) reader.close();
        reader = next;
        latest = null;
        if (ControlService.instance != null) ControlService.instance.clear();
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            configure();
            Image image = reader.acquireLatestImage();
            if (image != null) {
                Image.Plane plane = image.getPlanes()[0];
                Bitmap b = Bitmap.createBitmap(plane.getRowStride() / plane.getPixelStride(), height, Bitmap.Config.ARGB_8888);
                b.copyPixelsFromBuffer(plane.getBuffer());
                image.close();
                latest = b;
                dirty = true;
            }
            long now = SystemClock.elapsedRealtime();
            if (waiting && now - sentAt > 3000) {
                waiting = false;
                dirty = true;
            }
            // ส่งภาพถัดไปเมื่ออีกเครื่องตอบรับแล้ว จึงไม่ค้างสะสมเมื่อเน็ตช้า
            if (permission > 0 && dirty && !waiting && latest != null) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                out.write('F');
                Bitmap.createBitmap(latest, 0, 0, width, height).compress(Bitmap.CompressFormat.JPEG, 55, out);
                link.send(out.toByteArray());
                waiting = true;
                dirty = false;
                sentAt = now;
            }
            main.postDelayed(this, 80);
        }
    };

    @Override
    public void message(byte[] data) {
        String[] parts = new String(data, StandardCharsets.UTF_8).split(" ");
        main.post(() -> {
            try {
                handle(parts);
            } catch (RuntimeException e) {
                Log.w("RemoteAssist", "คำสั่งไม่ถูกต้อง", e);
            }
        });
    }

    private void reply(String to, int allowed) {
        link.send("P " + to + " " + allowed);
    }

    private void handle(String[] a) {
        ControlService control = ControlService.instance;
        if (instance != this || control == null || a.length < 2) return;
        String type = a[0], from = a[1];
        if (type.equals("H")) {
            if (from.equals(helper)) reply(from, permission);
            else if (denied.contains(from)) reply(from, 0);
            else if (pending == null) {
                pending = from;
                control.ask(choice -> {
                    pending = null;
                    if (choice > 0) {
                        control.clear();
                        helper = from;
                        permission = choice;
                        sequence = 0;
                        waiting = false;
                        dirty = true;
                    } else {
                        denied.add(from);
                    }
                    reply(from, choice);
                });
            }
            return;
        }
        if (!from.equals(helper)) return;
        if (type.equals("A")) {
            waiting = false;
        } else if (type.equals("B")) {
            helper = null;
            permission = 0;
            control.clear();
        } else {
            long n = Long.parseLong(a[2]);
            if (n <= sequence) return;
            sequence = n;
            if (type.equals("D")) control.draw(new Mark(Integer.parseInt(a[3]), Mark.points(a, 4)));
            else if (type.equals("X")) control.clear();
            else if (permission == 2 && type.equals("G")) control.gesture(Long.parseLong(a[3]), Long.parseLong(a[4]), Mark.points(a, 5));
            else if (permission == 2 && type.equals("K")) control.key(Integer.parseInt(a[3]));
        }
    }

    @Override
    public void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if (link != null) {
            link.send("B");
            link.close();
        }
        if (display != null) display.release();
        if (reader != null) reader.close();
        if (projection != null) projection.stop();
        instance = null;
        ControlService control = ControlService.instance;
        if (control != null) {
            control.dismiss();
            control.clear();
            control.badge(false);
        }
        if (Ui.debug(this)) Log.i("E2E", "stopped 1 1");
        super.onDestroy();
    }
}
