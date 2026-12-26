import ru.local.picotuner.LocalAdb;
import java.io.*;
import java.lang.reflect.*;
import java.nio.*;
import java.util.*;

public class AdbFrameTest {
    private static final byte[] GOOD = {
        0x57, 0x52, 0x54, 0x45, 1, 0, 0, 0, 7, 0, 0, 0, 3, 0, 0, 0,
        (byte) 198, 0, 0, 0, (byte) 0xa8, (byte) 0xad, (byte) 0xab, (byte) 0xba, 65, 66, 67
    };

    public static void main(String[] args) throws Exception {
        Method read = LocalAdb.class.getDeclaredMethod("read", DataInputStream.class);
        read.setAccessible(true);
        Object packet = read.invoke(null, new DataInputStream(new ByteArrayInputStream(GOOD)));
        Field data = packet.getClass().getDeclaredField("data");
        data.setAccessible(true);
        if (!Arrays.equals((byte[]) data.get(packet), new byte[]{65, 66, 67})) {
            throw new AssertionError("Payload");
        }
        for (int mode = 0; mode < 4; mode++) {
            byte[] bad = GOOD.clone();
            if (mode == 0) bad[24] = 66;
            if (mode == 1) bad[20] = 0;
            if (mode == 2) ByteBuffer.wrap(bad).order(ByteOrder.LITTLE_ENDIAN).putInt(12, 2 * 1024 * 1024);
            if (mode == 3) bad = Arrays.copyOf(bad, 25);
            try {
                read.invoke(null, new DataInputStream(new ByteArrayInputStream(bad)));
                throw new AssertionError("Invalid frame accepted: " + mode);
            } catch (InvocationTargetException error) {
                if (!(error.getCause() instanceof IOException)) throw error;
            }
        }
        Method send = LocalAdb.class.getDeclaredMethod("send", OutputStream.class,
                int.class, int.class, int.class, byte[].class);
        send.setAccessible(true);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        send.invoke(null, output, 0x45545257, 1, 7, new byte[]{65, 66, 67});
        if (!Arrays.equals(output.toByteArray(), GOOD)) throw new AssertionError("ADB wire encoding");
        System.out.println("ADB protocol vectors: PASS (valid, checksum, magic, length, truncation, wire encoding)");
    }
}
