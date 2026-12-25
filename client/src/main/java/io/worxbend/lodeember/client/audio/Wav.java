package io.worxbend.lodeember.client.audio;

import com.badlogic.gdx.files.FileHandle;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** Hands samples to libGDX as a file that exists only in memory. The name must end in .wav: libGDX goes by it. */
final class Wav extends FileHandle {
    private final byte[] bytes;

    Wav(String name, short[] mono, int rate) {
        super(name + ".wav");
        bytes = encode(mono, rate);
    }

    static byte[] encode(short[] mono, int rate) {
        ByteBuffer b = ByteBuffer.allocate(44 + mono.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        b.put(ascii("RIFF")).putInt(36 + mono.length * 2).put(ascii("WAVEfmt ")).putInt(16);
        b.putShort((short) 1).putShort((short) 1).putInt(rate).putInt(rate * 2).putShort((short) 2).putShort((short) 16);
        b.put(ascii("data")).putInt(mono.length * 2);
        for (short s : mono) {
            b.putShort(s);
        }
        return b.array();
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    @Override
    public InputStream read() {
        return new ByteArrayInputStream(bytes);
    }

    @Override
    public long length() {
        return bytes.length;
    }

    @Override
    public boolean exists() {
        return true;
    }
}
