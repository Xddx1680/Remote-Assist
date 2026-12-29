package com.xddx.remoteassist;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.concurrent.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import javax.net.ssl.*;

/** ช่องทางเข้ารหัสระหว่างสองเครื่องผ่าน MQTT relay (Java ล้วน ใช้ทดสอบบน PC ได้) */
public class Link implements Runnable {
    static final String HOST = "broker.emqx.io";

    public interface Listener {
        void message(byte[] data);
        default void online() {}
    }

    private final String code;
    private final boolean target;
    private final Listener listener;
    private final ScheduledExecutorService sender = Executors.newSingleThreadScheduledExecutor();
    private final SecureRandom random = new SecureRandom();
    private SecretKeySpec key;
    private String base;
    private volatile OutputStream out;
    private volatile SSLSocket socket;
    private volatile boolean closed;

    public Link(String code, boolean target, Listener listener) {
        this.code = code;
        this.target = target;
        this.listener = listener;
        sender.scheduleAtFixedRate(() -> { if (out != null) write(0xC0, new byte[0]); }, 15, 15, TimeUnit.SECONDS);
        new Thread(this).start();
    }

    public void run() {
        try {
            byte[] k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(
                    new PBEKeySpec(code.toCharArray(), "remote-assist-v1".getBytes(StandardCharsets.UTF_8), 100000, 256)).getEncoded();
            key = new SecretKeySpec(k, "AES");
            byte[] h = MessageDigest.getInstance("SHA-256").digest(k);
            StringBuilder s = new StringBuilder("ra1/");
            for (int i = 0; i < 12; i++) s.append(String.format("%02x", h[i]));
            base = s.toString();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
        while (!closed) {
            try (SSLSocket s = (SSLSocket) SSLSocketFactory.getDefault().createSocket(HOST, 8883)) {
                socket = s;
                SSLParameters p = s.getSSLParameters();
                p.setEndpointIdentificationAlgorithm("HTTPS");
                s.setSSLParameters(p);
                s.setSoTimeout(45000);
                OutputStream o = s.getOutputStream();
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream d = new DataOutputStream(bytes);
                d.writeUTF("MQTT");
                d.writeByte(4);
                d.writeByte(2);
                d.writeShort(30);
                d.writeUTF("ra" + Long.toHexString(random.nextLong()));
                packet(o, 0x10, bytes.toByteArray());
                bytes.reset();
                d.writeShort(1);
                d.writeUTF(base + (target ? "/c" : "/t"));
                d.writeByte(0);
                packet(o, 0x82, bytes.toByteArray());
                DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
                while (!closed) {
                    int type = in.readUnsignedByte() >> 4;
                    int length = 0, shift = 0, b;
                    do {
                        b = in.readUnsignedByte();
                        length |= (b & 127) << shift;
                        shift += 7;
                    } while (b >= 128 && shift < 28);
                    if (length > 2_000_000) throw new IOException("packet too large");
                    byte[] body = new byte[length];
                    in.readFully(body);
                    if (type == 9) {
                        out = o;
                        listener.online();
                    } else if (type == 3) {
                        receive(body);
                    }
                }
            } catch (IOException e) {
                out = null;
                try { Thread.sleep(2000); } catch (InterruptedException x) { return; }
            }
        }
    }

    private void receive(byte[] body) {
        int start = 2 + ((body[0] & 255) << 8 | body[1] & 255);
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, body, start, 12));
            c.updateAAD((base + (target ? "/c" : "/t")).getBytes(StandardCharsets.UTF_8));
            listener.message(c.doFinal(body, start + 12, body.length - start - 12));
        } catch (GeneralSecurityException | IllegalArgumentException ignored) {
            // ข้อความที่ไม่ได้เข้ารหัสด้วยรหัสจับคู่นี้
        }
    }

    public void send(String text) {
        send(text.getBytes(StandardCharsets.UTF_8));
    }

    public void send(byte[] data) {
        if (closed) return;
        sender.execute(() -> {
            if (out == null) return;
            try {
                byte[] iv = new byte[12];
                random.nextBytes(iv);
                String topic = base + (target ? "/t" : "/c");
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
                c.updateAAD(topic.getBytes(StandardCharsets.UTF_8));
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream d = new DataOutputStream(bytes);
                d.writeUTF(topic);
                d.write(iv);
                d.write(c.doFinal(data));
                write(0x30, bytes.toByteArray());
            } catch (IOException | GeneralSecurityException e) {
                drop();
            }
        });
    }

    private void write(int type, byte[] body) {
        try {
            packet(out, type, body);
        } catch (IOException e) {
            drop();
        }
    }

    private static void packet(OutputStream o, int type, byte[] body) throws IOException {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        p.write(type);
        int n = body.length;
        do {
            p.write(n % 128 | (n >= 128 ? 128 : 0));
            n /= 128;
        } while (n > 0);
        p.write(body);
        o.write(p.toByteArray());
        o.flush();
    }

    private void drop() {
        out = null;
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
    }

    /** ส่งข้อความที่ค้างในคิวให้หมดก่อนปิด */
    public void close() {
        if (closed) return;
        sender.execute(() -> { closed = true; drop(); });
        sender.shutdown();
    }
}
