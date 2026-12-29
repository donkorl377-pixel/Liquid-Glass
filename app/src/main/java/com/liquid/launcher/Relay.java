package com.liquid.launcher;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.SecureRandom;
import java.util.zip.Deflater;
import java.util.zip.InflaterInputStream;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** One line to the online relay: a small WebSocket client, with what it carries squeezed to save data. */
class Relay implements Closeable {
    private final Socket socket;
    private final DataInputStream raw;
    private final OutputStream wire;
    private final SecureRandom random = new SecureRandom();
    private final Thread beat;
    private volatile boolean shut;

    private byte[] held = new byte[0];
    private int at;

    private Relay(Socket socket) throws IOException {
        this.socket = socket;
        raw = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        wire = socket.getOutputStream();
        beat = new Thread(() -> {
            try {
                while (!shut) {
                    Thread.sleep(20000);
                    frame(1, new byte[]{'k'}, 1);
                }
            } catch (Exception ignored) {
            }
        });
        beat.setDaemon(true);
    }

    /** "name.onrender.com", with or without https:// in front. Plain http is only for testing. */
    static Relay open(String address, String path) throws IOException {
        String host = address.trim();
        boolean secure = true;
        int mark = host.indexOf("://");
        if (mark >= 0) {
            String scheme = host.substring(0, mark).toLowerCase(java.util.Locale.US);
            secure = !scheme.equals("http") && !scheme.equals("ws");
            host = host.substring(mark + 3);
        }
        int slash = host.indexOf('/');
        if (slash >= 0) host = host.substring(0, slash);
        int port = secure ? 443 : 80, colon = host.indexOf(':');
        if (colon >= 0) {
            try {
                port = Integer.parseInt(host.substring(colon + 1));
            } catch (NumberFormatException e) {
                throw new IOException("Bad server address");
            }
            host = host.substring(0, colon);
        }
        if (host.isEmpty() || port < 1 || port > 65535) throw new IOException("Bad server address");
        Socket plain = new Socket();
        Socket socket = plain;
        try {
            plain.connect(new InetSocketAddress(host, port), 15000);
            // A sleeping free server takes about a minute to answer.
            plain.setSoTimeout(100000);
            plain.setTcpNoDelay(true);
            if (secure) {
                SSLSocket tls = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(plain, host, port, true);
                socket = tls;
                tls.startHandshake();
                if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(host, tls.getSession())) {
                    throw new IOException("The server's certificate is for someone else");
                }
            }
            Relay relay = new Relay(socket);
            relay.greet(host, path);
            relay.beat.start();
            return relay;
        } catch (IOException e) {
            socket.close();
            throw e;
        }
    }

    private void greet(String host, String path) throws IOException {
        byte[] nonce = new byte[16];
        random.nextBytes(nonce);
        String key = base64(nonce);
        wire.write(("GET " + path + " HTTP/1.1\r\nHost: " + host + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                + "Sec-WebSocket-Key: " + key + "\r\nSec-WebSocket-Version: 13\r\n\r\n").getBytes("US-ASCII"));
        wire.flush();
        String status = line();
        for (int i = 0; i < 80; i++) if (line().isEmpty()) {
            if (!status.startsWith("HTTP/1.1 101")) throw new IOException("The server is not ready. Try again in a minute.");
            return;
        }
        throw new IOException("That address is not a game server");
    }

    private static String base64(byte[] d) {
        String abc = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < d.length; i += 3) {
            int n = (d[i] & 255) << 16 | (i + 1 < d.length ? (d[i + 1] & 255) << 8 : 0) | (i + 2 < d.length ? d[i + 2] & 255 : 0);
            out.append(abc.charAt(n >> 18)).append(abc.charAt(n >> 12 & 63));
            out.append(i + 1 < d.length ? abc.charAt(n >> 6 & 63) : '=').append(i + 2 < d.length ? abc.charAt(n & 63) : '=');
        }
        return out.toString();
    }

    private String line() throws IOException {
        StringBuilder s = new StringBuilder();
        for (int c = raw.read(); c != '\n'; c = raw.read()) {
            if (c < 0 || s.length() > 2000) throw new IOException("The server hung up");
            if (c != '\r') s.append((char) c);
        }
        return s.toString();
    }

    private synchronized void frame(int opcode, byte[] data, int length) throws IOException {
        ByteArrayOutputStream f = new ByteArrayOutputStream(length + 8);
        f.write(0x80 | opcode);
        if (length < 126) f.write(0x80 | length);
        else {
            if (length > 65535) throw new IOException("Too much at once");
            f.write(0x80 | 126);
            f.write(length >> 8);
            f.write(length & 255);
        }
        byte[] mask = new byte[4];
        random.nextBytes(mask);
        f.write(mask, 0, 4);
        for (int i = 0; i < length; i++) f.write(data[i] ^ mask[i & 3]);
        wire.write(f.toByteArray());
        wire.flush();
    }

    /** The next piece of game data, or null after a note was put in words[0]. */
    private byte[] next(String[] words) throws IOException {
        while (true) {
            int first = raw.readUnsignedByte(), second = raw.readUnsignedByte();
            int length = second & 127;
            if (length == 126) length = raw.readUnsignedShort();
            else if (length == 127 || (second & 128) != 0) throw new IOException("Bad answer from the server");
            byte[] data = new byte[length];
            raw.readFully(data);
            int opcode = first & 15;
            if (opcode == 8) throw new IOException("The server closed the line");
            if (opcode == 2) return data;
            if (opcode != 1) continue;
            String text = new String(data, "UTF-8");
            if (text.equals("k")) continue;
            if (text.startsWith("err:")) throw new IOException(text.substring(4));
            words[0] = text;
            return null;
        }
    }

    /** Waits for the server to say something: the room code, a friend arriving, or that both ends are in. */
    String word() throws IOException {
        String[] words = new String[1];
        while (next(words) != null) {
            // Nothing but words is expected yet.
        }
        return words[0];
    }

    /** Once both ends are in, a silent line means a lost one. */
    void settle() throws IOException {
        socket.setSoTimeout(70000);
    }

    InputStream in() {
        return new InflaterInputStream(new InputStream() {
            @Override
            public int read() throws IOException {
                byte[] one = new byte[1];
                return read(one, 0, 1) < 0 ? -1 : one[0] & 255;
            }

            @Override
            public int read(byte[] into, int from, int most) throws IOException {
                while (at >= held.length) {
                    byte[] more = next(new String[1]);
                    if (more == null) continue;
                    held = more;
                    at = 0;
                }
                int n = Math.min(most, held.length - at);
                System.arraycopy(held, at, into, from, n);
                at += n;
                return n;
            }
        });
    }

    /** Collects what is written and sends it, squeezed, at each flush. */
    OutputStream out() {
        Deflater squeeze = new Deflater();
        ByteArrayOutputStream pending = new ByteArrayOutputStream();
        byte[] room = new byte[4096];
        return new OutputStream() {
            @Override
            public void write(int b) {
                pending.write(b);
            }

            @Override
            public void write(byte[] b, int from, int length) {
                pending.write(b, from, length);
            }

            @Override
            public void flush() throws IOException {
                if (pending.size() == 0) return;
                squeeze.setInput(pending.toByteArray());
                pending.reset();
                ByteArrayOutputStream small = new ByteArrayOutputStream();
                int n;
                do {
                    n = squeeze.deflate(room, 0, room.length, Deflater.SYNC_FLUSH);
                    small.write(room, 0, n);
                } while (n == room.length);
                byte[] all = small.toByteArray();
                for (int sent = 0; sent < all.length; sent += 60000) {
                    int part = Math.min(60000, all.length - sent);
                    frame(2, java.util.Arrays.copyOfRange(all, sent, sent + part), part);
                }
            }
        };
    }

    @Override
    public void close() {
        shut = true;
        beat.interrupt();
        // Android forbids network work on the screen's thread, and hanging up a secure line counts.
        new Thread(() -> {
            try { socket.close(); } catch (Exception ignored) {}
        }).start();
    }
}
