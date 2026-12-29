package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;

/** Protocol 22 (1.0) packets. */
final class Step122 implements Step {
    @Override
    public boolean s2c(ByteBuf in, ByteBuf out, LegacySession session) {
        int id = in.readUnsignedByte();
        switch (id) {
            case 1:
                out.writeByte(id).writeInt(in.readInt());
                Wire.writeStr16(out, Wire.readStr16(in));
                out.writeLong(in.readLong());
                Wire.skipStr16(in);
                out.writeBytes(in);
                break;
            case 9:
                out.writeByte(id);
                Spec.copy(in, out, "bbbsl");
                Wire.skipStr16(in);
                break;
            case 250:
                return false;
            default:
                out.writeByte(id);
                out.writeBytes(in);
                break;
        }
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
