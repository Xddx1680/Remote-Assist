package com.xddx.remoteassist;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.widget.*;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Button share, stop;
    private TextView codeView;
    private boolean wasSharing;

    private final Runnable refresh = new Runnable() {
        public void run() {
            boolean sharing = ShareService.instance != null;
            String code = ShareService.code;
            share.setEnabled(!sharing);
            stop.setVisibility(sharing ? View.VISIBLE : View.GONE);
            codeView.setText(sharing ? "รหัสจับคู่\n" + code.substring(0, 5) + "-" + code.substring(5) : "");
            if (sharing && !wasSharing) {
                if (Ui.debug(MainActivity.this)) Log.i("E2E", "code " + code + " 0");
                Ui.mark(stop, "stop");
            }
            wasSharing = sharing;
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = Ui.layout(this, LinearLayout.VERTICAL);
        root.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));
        scroll.addView(root);
        setContentView(scroll);

        title(root, "เครื่องที่ต้องการความช่วยเหลือ");
        Ui.button(this, root, "1. เปิดสิทธิ์การช่วยเหลือพิเศษ", Ui.GRAY, v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        share = Ui.button(this, root, "2. แชร์หน้าจอเครื่องนี้", Ui.BLUE, v -> share());
        codeView = title(root, "");
        codeView.setTextSize(30);
        codeView.setTextIsSelectable(true);
        stop = Ui.button(this, root, "หยุดแชร์", Ui.RED, v -> stopService(new Intent(this, ShareService.class)));

        title(root, "เครื่องผู้ช่วย");
        EditText input = new EditText(this);
        input.setHint("รหัสจับคู่ 10 ตัว");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        root.addView(input);
        Ui.button(this, root, "เชื่อมต่อ", Ui.GREEN, v -> {
            String code = input.getText().toString().toUpperCase().replaceAll("[^A-Z0-9]", "");
            if (code.length() != 10) input.setError("รหัสต้องมี 10 ตัว");
            else startActivity(new Intent(this, ViewerActivity.class).putExtra("code", code));
        });
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        Ui.mark(share, "share");
    }

    private TextView title(LinearLayout root, String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(19);
        t.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 6));
        root.addView(t);
        return t;
    }

    private void share() {
        if (ControlService.instance == null) {
            Toast.makeText(this, "เปิดสิทธิ์ข้อ 1 ก่อน", Toast.LENGTH_LONG).show();
            return;
        }
        startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(), 1);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request != 1 || result != RESULT_OK) return;
        ShareService.code = Ui.newCode();
        startForegroundService(new Intent(this, ShareService.class).putExtra("data", data));
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(refresh);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }
}
