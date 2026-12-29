package com.xddx.remoteassist;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Button access, share, copy, stop;
    private TextView hint, codeView;
    private boolean wasSharing;

    private final Runnable refresh = new Runnable() {
        public void run() {
            boolean sharing = ShareService.instance != null;
            boolean granted = ControlService.instance != null;
            String code = ShareService.code;
            access.setText(granted ? "✓  เปิดสิทธิ์แล้ว" : "1.  เปิดสิทธิ์การช่วยเหลือ");
            access.setEnabled(!granted);
            access.setTextColor(granted ? Ui.GREEN : Ui.INK);
            access.setVisibility(sharing ? View.GONE : View.VISIBLE);
            share.setVisibility(sharing ? View.GONE : View.VISIBLE);
            int shown = sharing ? View.VISIBLE : View.GONE;
            codeView.setVisibility(shown);
            copy.setVisibility(shown);
            stop.setVisibility(shown);
            hint.setText(sharing ? "กำลังแชร์อยู่ บอกรหัสนี้ให้ผู้ช่วยที่คุณไว้ใจ" : "ให้คนที่คุณไว้ใจดูหน้าจอและช่วยแนะนำ");
            codeView.setText(sharing ? code.substring(0, 5) + "-" + code.substring(5) : "");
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
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout root = Ui.layout(this, LinearLayout.VERTICAL);
        root.setPadding(Ui.dp(this, 18), Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 20));
        scroll.addView(root);
        setContentView(scroll);

        Ui.text(root, "ช่วยเหลือระยะไกล", 24, Ui.INK, true);
        Ui.text(root, "การเชื่อมต่อเข้ารหัส และต้องได้รับอนุญาตทุกครั้ง", 14, Ui.MUTED, false);

        LinearLayout receive = Ui.card(root);
        Ui.text(receive, "รับความช่วยเหลือ", 18, Ui.INK, true);
        hint = Ui.text(receive, "", 14, Ui.MUTED, false);
        access = Ui.button(this, receive, "1.  เปิดสิทธิ์การช่วยเหลือ", Ui.WHITE, v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        share = Ui.button(this, receive, "2.  แชร์หน้าจอเครื่องนี้", Ui.BLUE, v -> share());
        codeView = Ui.text(receive, "", 32, Ui.INK, false);
        codeView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        codeView.setGravity(Gravity.CENTER);
        codeView.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        codeView.setVisibility(View.GONE);
        copy = Ui.button(this, receive, "คัดลอกรหัส", Ui.WHITE, v -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("code", ShareService.code));
            Toast.makeText(this, "คัดลอกรหัสแล้ว", Toast.LENGTH_SHORT).show();
        });
        stop = Ui.button(this, receive, "หยุดแชร์", Ui.SOFT, v -> stopService(new Intent(this, ShareService.class)));
        copy.setVisibility(View.GONE);
        stop.setVisibility(View.GONE);

        LinearLayout give = Ui.card(root);
        Ui.text(give, "ช่วยเหลือผู้อื่น", 18, Ui.INK, true);
        Ui.text(give, "ใส่รหัส 10 ตัวจากอีกเครื่อง", 14, Ui.MUTED, false);
        EditText input = new EditText(this);
        input.setHint("XXXXX-XXXXX");
        input.setTextSize(20);
        input.setTypeface(Typeface.MONOSPACE);
        input.setGravity(Gravity.CENTER);
        input.setTextColor(Ui.INK);
        input.setHintTextColor(0xFF94A3B8);
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(11)});
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        GradientDrawable field = new GradientDrawable();
        field.setColor(Ui.BG);
        field.setCornerRadius(Ui.dp(this, 10));
        field.setStroke(Ui.dp(this, 1), Ui.LINE);
        input.setBackground(field);
        input.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        LinearLayout.LayoutParams fieldParams = new LinearLayout.LayoutParams(-1, -2);
        fieldParams.setMargins(Ui.dp(this, 3), Ui.dp(this, 8), Ui.dp(this, 3), Ui.dp(this, 4));
        give.addView(input, fieldParams);
        Ui.button(this, give, "เชื่อมต่อ", Ui.BLUE, v -> {
            String code = input.getText().toString().toUpperCase().replaceAll("[^A-Z0-9]", "");
            if (code.length() != 10) input.setError("รหัสต้องมี 10 ตัว");
            else startActivity(new Intent(this, ViewerActivity.class).putExtra("code", code));
        });
        TextView warning = Ui.text(root, "ธนาคารและหน่วยงานรัฐจะไม่ขอให้คุณแชร์หน้าจอ หากมีคนโทรมาขอรหัส ให้วางสาย", 13, Ui.MUTED, false);
        warning.setGravity(Gravity.CENTER);
        warning.setPadding(Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8), 0);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        Ui.mark(share, "share");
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
