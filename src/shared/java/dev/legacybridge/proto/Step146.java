package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;

/** Protocol 51 (1.4.6 - 1.4.7) packets. */
public final class Step146 implements Step {
    @Override
    public boolean hasC2s() {
        return false;
    }

    @Override
    public boolean c2s(ByteBuf in, ByteBuf out, LegacySession session) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean s2c(ByteBuf in, ByteBuf out, LegacySession session) {
        int id = in.readUnsignedByte();
        switch (id) {
            case 23: {
                int entityId = in.readInt();
                int type = in.readByte();
                int x = in.readInt();
                int y = in.readInt();
                int z = in.readInt();
                int yaw = in.readByte();
                int pitch = in.readByte();
                int data = in.readInt();
                if (type == 10) {
                    type = 10 + (data >= 0 && data <= 2 ? data : 0);
                    out.writeByte(id).writeInt(entityId).writeByte(type).writeInt(x).writeInt(y).writeInt(z)
                            .writeByte(yaw).writeByte(pitch).writeInt(0);
                    break;
                }
                out.writeByte(id).writeInt(entityId).writeByte(type).writeInt(x).writeInt(y).writeInt(z)
                        .writeByte(yaw).writeByte(pitch).writeInt(data);
                out.writeBytes(in);
                break;
            }
            case 63:
            case 206:
            case 207:
            case 208:
            case 209:
                return false;
            case 100:
                out.writeByte(id);
                Spec.copy(in, out, "bbSb");
                break;
            default:
                out.writeByte(id);
                out.writeBytes(in);
                break;
        }
        return true;
    }
}
