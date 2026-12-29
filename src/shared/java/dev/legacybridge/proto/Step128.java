package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;

/** Protocol 28 (1.2.1 - 1.2.3) packets. */
final class Step128 implements Step {
    @Override
    public boolean s2c(ByteBuf in, ByteBuf out, LegacySession session) {
        if (in.getUnsignedByte(in.readerIndex()) == 202) {
            return false;
        }
        out.writeBytes(in);
        return true;
    }

    @Override
    public boolean c2s(ByteBuf in, ByteBuf out, LegacySession session) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasC2s() {
        return false;
    }
}
