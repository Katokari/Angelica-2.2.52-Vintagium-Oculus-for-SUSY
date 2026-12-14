package net.coderbot.iris.compat;

import org.lwjgl.BufferUtils;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * High-performance LWJGL2/lwjgl3ify + Java 25 compatible MemoryUtil layer.
 * Uses org.lwjgl.MemoryUtil.getAddress (redirected by lwjgl3ify to LWJGL 3.4.3 native memAddress)
 * with a cached sun.misc.Unsafe Buffer.address field offset fallback.
 */
public class MemoryUtil {
    public static final long NULL = 0L;

    private static final Unsafe UNSAFE;
    private static final long BUFFER_ADDRESS_OFFSET;

    static {
        try {
            Field f = Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            UNSAFE = (Unsafe) f.get(null);

            long offset = -1L;
            try {
                Field addrField = Buffer.class.getDeclaredField("address");
                offset = UNSAFE.objectFieldOffset(addrField);
            } catch (Throwable ignored) {
            }
            BUFFER_ADDRESS_OFFSET = offset;
        } catch (Exception e) {
            throw new RuntimeException("Unable to initialize Unsafe instance", e);
        }
    }

    public static short memGetShort(long address) {
        return UNSAFE.getShort(address);
    }

    public static int memGetInt(long address) {
        return UNSAFE.getInt(address);
    }

    public static float memGetFloat(long address) {
        return UNSAFE.getFloat(address);
    }

    public static long memGetLong(long address) {
        return UNSAFE.getLong(address);
    }

    public static byte memGetByte(long address) {
        return UNSAFE.getByte(address);
    }

    public static void memPutShort(long address, short value) {
        UNSAFE.putShort(address, value);
    }

    public static void memPutInt(long address, int value) {
        UNSAFE.putInt(address, value);
    }

    public static void memPutFloat(long address, float value) {
        UNSAFE.putFloat(address, value);
    }

    public static void memPutLong(long address, long value) {
        UNSAFE.putLong(address, value);
    }

    public static void memPutByte(long address, byte value) {
        UNSAFE.putByte(address, value);
    }

    public static long memAddress(ByteBuffer buffer) {
        if (!buffer.isDirect()) {
            throw new IllegalArgumentException("Buffer must be direct");
        }
        if (BUFFER_ADDRESS_OFFSET >= 0L) {
            return UNSAFE.getLong(buffer, BUFFER_ADDRESS_OFFSET);
        }
        return org.lwjgl.MemoryUtil.getAddress(buffer, 0);
    }

    public static long memAddress(ByteBuffer buffer, int offset) {
        return memAddress(buffer) + offset;
    }

    public static ByteBuffer encodeUTF8(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = BufferUtils.createByteBuffer(bytes.length + 1);
        buffer.put(bytes);
        buffer.put((byte) 0);
        buffer.flip();
        return buffer;
    }

    public static ByteBuffer memAlloc(int size) {
        return BufferUtils.createByteBuffer(size);
    }

    public static void memFree(ByteBuffer buffer) {
        // Managed by GC for BufferUtils direct buffers
    }
}
