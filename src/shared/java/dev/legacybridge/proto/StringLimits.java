package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;

/** Clips strings to the limits of older clients (names, signs, window titles). */
public final class StringLimits implements Step {
    public static final int NAME = 16;
    public static final int SIGN_LINE = 15;
    public static final int WINDOW_TITLE = 32;

    public static String clip(String text, int limit) {
        return text.length() <= limit ? text : text.substring(0, limit);
    }

    private static void str(ByteBuf in, ByteBuf out, int limit) {
        Wire.writeStr16(out, clip(Wire.readStr16(in), limit));
    }

    @Override
    public boolean c2s(ByteBuf in, ByteBuf out, LegacySession session) {
        throw new IllegalStateException("not used for client packets");
    }

    @Override
    public boolean hasC2s() {
        return false;
    }

    @Override
    public boolean s2c(ByteBuf in, ByteBuf out, LegacySession session) {
        int id = in.readUnsignedByte();
        out.writeByte(id);
        switch (id) {
            case 20:
                out.writeBytes(in, 4);
                str(in, out, NAME);
                break;
            case 100:
                out.writeBytes(in, 2);
                str(in, out, WINDOW_TITLE);
                break;
            case 130:
                out.writeBytes(in, 10);
                for (int i = 0; i < 4; i++) {
                    str(in, out, SIGN_LINE);
                }
                break;
            case 201:
                str(in, out, NAME);
                break;
            default:
                break;
        }
        out.writeBytes(in);
        return true;
    }
}
