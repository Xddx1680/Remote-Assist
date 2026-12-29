package com.xddx.remoteassist;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.concurrent.*;
import javax.imageio.ImageIO;

/** เครื่องผู้ช่วยจำลองบน PC: ใช้ Link ตัวเดียวกับแอป  args: code stopX stopY */
public class E2E {
    static final BlockingQueue<byte[]> queue = new LinkedBlockingQueue<>();

    public static void main(String[] args) throws Exception {
        Link link = new Link(args[0], false, queue::add);
        long end = System.currentTimeMillis() + 90000;
        boolean allowed = false, drawn = false;
        while (!drawn) {
            if (System.currentTimeMillis() > end) fail(allowed ? "ไม่เห็นกรอบที่วาด" : "ไม่ได้รับอนุญาต");
            if (!allowed) link.send("H e2e");
            byte[] m = queue.poll(3, TimeUnit.SECONDS);
            if (m == null) continue;
            if (m[0] == 'P') {
                if (!allowed && new String(m).equals("P e2e 2")) {
                    allowed = true;
                    System.out.println("OK สิทธิ์ควบคุม");
                    link.send("D e2e 1 3 0.2,0.5 0.8,0.7");
                }
            } else if (m[0] == 'F') {
                BufferedImage image = ImageIO.read(new ByteArrayInputStream(m, 1, m.length - 1));
                if (image == null) fail("ภาพเสีย");
                System.out.println("OK ภาพ " + image.getWidth() + "x" + image.getHeight());
                drawn = red(image, (int) (image.getWidth() * 0.2), (int) (image.getHeight() * 0.6));
                link.send("A e2e");
            }
        }
        System.out.println("OK กรอบอยู่ตรงพิกัด");
        link.send("G e2e 2 0 100 " + args[1] + "," + args[2]);
        while (System.currentTimeMillis() < end) {
            byte[] m = queue.poll(3, TimeUnit.SECONDS);
            if (m != null && m[0] == 'F') link.send("A e2e");
            if (m != null && m[0] == 'B') {
                System.out.println("OK แตะปุ่มหยุดแชร์จากระยะไกลได้");
                System.exit(0);
            }
        }
        fail("การแตะระยะไกลไม่ทำงาน");
    }

    static boolean red(BufferedImage image, int x, int y) {
        for (int i = -8; i <= 8; i++) {
            int c = image.getRGB(x + i, y);
            if ((c >> 16 & 255) > 180 && (c >> 8 & 255) < 120 && (c & 255) < 120) return true;
        }
        return false;
    }

    static void fail(String why) {
        System.out.println("FAIL " + why);
        System.exit(1);
    }
}
