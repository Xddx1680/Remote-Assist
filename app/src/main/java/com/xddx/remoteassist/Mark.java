package com.xddx.remoteassist;

import android.graphics.*;
import java.util.List;

/** เครื่องหมายสอน พิกัด 0..1 จึงตรงกันทุกความละเอียด */
final class Mark {
    final int type; // 0 เส้น, 1 วงกลม, 2 ลูกศร, 3 กรอบ
    final float[] p;

    Mark(int type, float[] p) {
        this.type = type;
        this.p = p;
    }

    static float[] points(String[] parts, int from) {
        float[] p = new float[Math.min(parts.length - from, 300) * 2];
        for (int i = 0; i < p.length / 2; i++) {
            String[] xy = parts[from + i].split(",");
            for (int k = 0; k < 2; k++) p[i * 2 + k] = Math.max(0, Math.min(1, Float.parseFloat(xy[k])));
        }
        return p;
    }

    static void draw(Canvas c, List<Mark> marks, float left, float top, float w, float h) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.rgb(255, 45, 45));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.min(w, h) * 0.01f);
        for (Mark m : marks) {
            int n = m.p.length;
            if (n < 4) continue;
            float x0 = left + m.p[0] * w, y0 = top + m.p[1] * h, x1 = left + m.p[n - 2] * w, y1 = top + m.p[n - 1] * h;
            RectF box = new RectF(Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1), Math.max(y0, y1));
            if (m.type == 1) c.drawOval(box, paint);
            else if (m.type == 3) c.drawRect(box, paint);
            else if (m.type == 2) {
                c.drawLine(x0, y0, x1, y1, paint);
                double angle = Math.atan2(y1 - y0, x1 - x0), head = paint.getStrokeWidth() * 5;
                for (double side : new double[]{-0.5, 0.5})
                    c.drawLine(x1, y1, (float) (x1 - head * Math.cos(angle + side)), (float) (y1 - head * Math.sin(angle + side)), paint);
            } else {
                Path path = new Path();
                path.moveTo(x0, y0);
                for (int i = 2; i < n; i += 2) path.lineTo(left + m.p[i] * w, top + m.p[i + 1] * h);
                c.drawPath(path, paint);
            }
        }
    }
}
