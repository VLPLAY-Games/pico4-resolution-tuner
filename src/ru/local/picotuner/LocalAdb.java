package ru.local.picotuner;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;

/** Bounded ADB client. Connects only to loopback and stops on authentication requests. */
public final class LocalAdb {
    private static final int CNXN = code("CNXN");
    private static final int AUTH = code("AUTH");
    private static final int OPEN = code("OPEN");
    private static final int OKAY = code("OKAY");
    private static final int WRTE = code("WRTE");
    private static final int CLSE = code("CLSE");

    private static int code(String text) {
        return text.charAt(0) | (text.charAt(1) << 8) | (text.charAt(2) << 16) | (text.charAt(3) << 24);
    }

    private static void send(OutputStream output, int command, int local, int remote, byte[] payload)
            throws IOException {
        int checksum = 0;
        for (byte value : payload) checksum += value & 255;
        ByteBuffer header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        header.putInt(command).putInt(local).putInt(remote).putInt(payload.length)
                .putInt(checksum).putInt(command ^ 0xffffffff);
        output.write(header.array());
        output.write(payload);
        output.flush();
    }

    private static final class Packet {
        int cmd;
        int a;
        int b;
        byte[] data;
    }

    private static Packet read(DataInputStream input) throws IOException {
        byte[] headerBytes = new byte[24];
        input.readFully(headerBytes);
        ByteBuffer header = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN);
        Packet packet = new Packet();
        packet.cmd = header.getInt();
        packet.a = header.getInt();
        packet.b = header.getInt();
        int length = header.getInt();
        int checksum = header.getInt();
        int magic = header.getInt();
        if (length < 0 || length > 1024 * 1024 || magic != (packet.cmd ^ 0xffffffff)) {
            throw new IOException("Invalid ADB packet");
        }
        packet.data = new byte[length];
        input.readFully(packet.data);
        int actual = 0;
        for (byte value : packet.data) actual += value & 255;
        if (checksum != actual) throw new IOException("ADB checksum mismatch");
        return packet;
    }

    public static String shell(String command) throws IOException {
        return shell(5555, command);
    }

    public static String shell(int port, String command) throws IOException {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 2500);
            socket.setSoTimeout(15000);
            OutputStream output = socket.getOutputStream();
            DataInputStream input = new DataInputStream(socket.getInputStream());
            send(output, CNXN, 0x01000000, 4096, "host::\0".getBytes(StandardCharsets.UTF_8));
            Packet packet = read(input);
            if (packet.cmd == AUTH) {
                throw new IOException("ADB authorization is required. Check your existing ADB configuration.");
            }
            if (packet.cmd != CNXN) throw new IOException("ADB handshake failed");
            send(output, OPEN, 1, 0, ("shell:" + command + "\0").getBytes(StandardCharsets.UTF_8));
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            long deadline = System.nanoTime() + 30_000_000_000L;
            while (System.nanoTime() < deadline) {
                packet = read(input);
                if (packet.cmd == WRTE) {
                    if (result.size() + packet.data.length > 2 * 1024 * 1024) {
                        throw new IOException("ADB output too large");
                    }
                    result.write(packet.data);
                    send(output, OKAY, 1, packet.a, new byte[0]);
                } else if (packet.cmd == CLSE) {
                    send(output, CLSE, 1, packet.a, new byte[0]);
                    return result.toString("UTF-8").replace("\r", "");
                } else if (packet.cmd != OKAY) {
                    throw new IOException("Unexpected ADB packet");
                }
            }
            throw new IOException("ADB command timeout");
        }
    }
}
