package com.liquid.launcher;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Lines between friends, over Bluetooth or through the online relay: the host holds up to three, a joining phone
 * holds one.
 */
class Link {
    interface Listener {
        void connected(int peer);
        void message(int peer, byte[] data) throws IOException;
        /** A friend's line dropped; -1 means the whole thing is over. */
        void lost(int peer);
    }

    static final int FRIENDS = 3;
    private static final UUID GAME = UUID.fromString("6f1c8a2e-5d0b-4a53-9a77-2c9d61b4e7a1");
    final boolean hosting;
    private final Listener listener;
    private final Peer[] peers = new Peer[FRIENDS];
    private BluetoothServerSocket server;
    private BluetoothSocket dialling;
    volatile boolean closed;
    /** Set for a room on the internet. */
    boolean online;
    /** The code friends type to reach an online room, once the server has given it. */
    volatile String code = "";
    /** Why an online line failed, in words for the player. */
    volatile String problem;
    private Relay desk;

    /** The two streams of one line, and the way to hang it up. */
    private interface Wire extends java.io.Closeable {
        InputStream in() throws IOException;
        OutputStream out() throws IOException;
    }

    private static Wire wire(BluetoothSocket socket) {
        return new Wire() {
            public InputStream in() throws IOException { return socket.getInputStream(); }
            public OutputStream out() throws IOException { return socket.getOutputStream(); }
            public void close() throws IOException { socket.close(); }
        };
    }

    private static Wire wire(Relay relay) {
        return new Wire() {
            public InputStream in() { return relay.in(); }
            public OutputStream out() { return relay.out(); }
            public void close() { relay.close(); }
        };
    }

    private class Peer {
        final int number;
        final Wire socket;
        final LinkedBlockingQueue<byte[]> waiting = new LinkedBlockingQueue<>();
        Thread writer;
        volatile boolean gone;

        Peer(int number, Wire socket) {
            this.number = number;
            this.socket = socket;
        }

        /** Reads until the line drops. */
        void run() {
            try {
                DataInputStream in = new DataInputStream(socket.in());
                DataOutputStream out = new DataOutputStream(socket.out());
                writer = new Thread(() -> {
                    try {
                        while (!closed && !gone) {
                            byte[] data = waiting.take();
                            out.writeInt(data.length);
                            out.write(data);
                            out.flush();
                        }
                    } catch (Exception e) {
                        drop(Peer.this);
                    }
                });
                writer.start();
                listener.connected(number);
                while (!closed && !gone) {
                    int length = in.readInt();
                    if (length < 1 || length > 40000) throw new IOException("Bad message");
                    byte[] data = new byte[length];
                    in.readFully(data);
                    listener.message(number, data);
                }
            } catch (Exception e) {
                drop(this);
            }
        }

        void close() {
            gone = true;
            try { socket.close(); } catch (Exception ignored) {}
            if (writer != null) writer.interrupt();
        }
    }

    private Link(boolean hosting, Listener listener) {
        this.hosting = hosting;
        this.listener = listener;
    }

    /** Waits for friends to join. */
    static Link host(Listener listener) {
        Link link = new Link(true, listener);
        new Thread(() -> {
            try {
                link.server = BluetoothAdapter.getDefaultAdapter()
                        .listenUsingRfcommWithServiceRecord("GlassStrike", GAME);
                while (!link.closed) {
                    BluetoothSocket joined = link.server.accept();
                    link.admit(wire(joined));
                }
            } catch (Exception e) {
                if (link.count() == 0) link.end();
            }
        }).start();
        return link;
    }

    static Link join(BluetoothDevice friend, Listener listener) {
        Link link = new Link(false, listener);
        new Thread(() -> {
            try {
                link.dialling = friend.createRfcommSocketToServiceRecord(GAME);
                if (link.closed) throw new IOException("Cancelled");
                link.dialling.connect();
                Peer host = link.new Peer(0, wire(link.dialling));
                synchronized (link) {
                    link.peers[0] = host;
                }
                host.run();
            } catch (Exception e) {
                link.end();
            }
        }).start();
        return link;
    }

    /** Opens a room on the relay and lets friends in as they ask. */
    static Link hostOnline(String server, Listener listener) {
        Link link = new Link(true, listener);
        link.online = true;
        new Thread(() -> {
            try {
                Relay desk = Relay.open(server, "/host");
                synchronized (link) {
                    link.desk = desk;
                    if (link.closed) desk.close();
                }
                while (!link.closed) {
                    String word = desk.word();
                    if (word.startsWith("code:")) {
                        link.code = word.substring(5);
                        desk.settle();
                    } else if (word.startsWith("join:")) {
                        String ticket = word.substring(5);
                        new Thread(() -> {
                            try {
                                Relay friend = Relay.open(server, "/accept/" + link.code + "/" + ticket);
                                friend.word();
                                friend.settle();
                                link.admit(wire(friend));
                            } catch (Exception ignored) {
                                // That friend can try again.
                            }
                        }).start();
                    }
                }
            } catch (Exception e) {
                link.problem = why(e);
                link.code = "";
                if (link.count() == 0) link.end();
            }
        }).start();
        return link;
    }

    static Link joinOnline(String server, String code, Listener listener) {
        Link link = new Link(false, listener);
        link.online = true;
        new Thread(() -> {
            try {
                Relay relay = Relay.open(server, "/join/" + code);
                synchronized (link) {
                    link.desk = relay;
                    if (link.closed) throw new IOException("Cancelled");
                }
                relay.word();
                relay.settle();
                Peer host = link.new Peer(0, wire(relay));
                synchronized (link) {
                    link.peers[0] = host;
                }
                host.run();
            } catch (Exception e) {
                link.problem = why(e);
                link.end();
            }
        }).start();
        return link;
    }

    private static String why(Exception e) {
        if (e instanceof java.net.UnknownHostException) return "Cannot find the server. Check the address and your internet.";
        if (e instanceof java.net.SocketTimeoutException) return "The server did not answer. Try again.";
        String said = e.getMessage();
        return said == null || said.isEmpty() ? "The connection failed" : said;
    }

    private synchronized void admit(Wire socket) {
        if (closed) {
            try { socket.close(); } catch (Exception ignored) {}
            return;
        }
        for (int i = 0; i < FRIENDS; i++) {
            if (peers[i] != null) continue;
            Peer peer = new Peer(i, socket);
            peers[i] = peer;
            new Thread(peer::run).start();
            return;
        }
        try { socket.close(); } catch (Exception ignored) {}
    }

    private void drop(Peer peer) {
        synchronized (this) {
            if (closed || peers[peer.number] != peer) return;
            peers[peer.number] = null;
            peer.close();
        }
        // Told outside the lock, so two threads can never wait on each other.
        if (hosting) listener.lost(peer.number);
        else end();
    }

    synchronized int count() {
        int n = 0;
        for (Peer p : peers) if (p != null) n++;
        return n;
    }

    synchronized boolean has(int peer) {
        return peers[peer] != null;
    }

    boolean open() {
        return !closed && count() > 0;
    }

    /** Queues a message. A picture of the match is dropped if older ones are still waiting. */
    synchronized void send(int peer, byte[] data, boolean mayDrop) {
        Peer p = peers[peer];
        if (p == null || (mayDrop && p.waiting.size() > 2)) return;
        p.waiting.add(data);
    }

    void sendAll(byte[] data, boolean mayDrop) {
        for (int i = 0; i < FRIENDS; i++) send(i, data, mayDrop);
    }

    private void end() {
        boolean tell;
        synchronized (this) {
            tell = !closed;
            close();
        }
        if (tell) listener.lost(-1);
    }

    synchronized void close() {
        closed = true;
        try { if (server != null) server.close(); } catch (Exception ignored) {}
        try { if (dialling != null) dialling.close(); } catch (Exception ignored) {}
        if (desk != null) desk.close();
        for (int i = 0; i < FRIENDS; i++) {
            if (peers[i] != null) peers[i].close();
            peers[i] = null;
        }
    }
}
