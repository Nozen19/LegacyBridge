package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;

/** Protocol 47 (1.4.2) packets. */
public final class Step142 implements Step {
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
            case 20:
                out.writeByte(id);
                Spec.copy(in, out, "iSiiibbs");
                nbtLessMetadata(in, out);
                break;
            case 24:
                out.writeByte(id);
                Spec.copy(in, out, "ibiiibbbsss");
                nbtLessMetadata(in, out);
                break;
            case 40:
                out.writeByte(id);
                Spec.copy(in, out, "i");
                nbtLessMetadata(in, out);
                break;
            case 131: {
                out.writeByte(id);
                Spec.copy(in, out, "ss");
                int length = in.readUnsignedShort();
                int kept = Math.min(length, 255);
                out.writeByte(kept);
                out.writeBytes(in, kept);
                in.skipBytes(length - kept);
                break;
            }
            default:
                out.writeByte(id);
                out.writeBytes(in);
                break;
        }
        return true;
    }

    static void nbtLessMetadata(ByteBuf in, ByteBuf out) {
        while (true) {
            int header = in.readUnsignedByte();
            out.writeByte(header);
            if (header == 127) {
                return;
            }
            int type = header >> 5;
            switch (type) {
                case 0:
                    out.writeBytes(in, 1);
                    break;
                case 1:
                    out.writeBytes(in, 2);
                    break;
                case 2:
                case 3:
                    out.writeBytes(in, 4);
                    break;
                case 4:
                    Spec.copy(in, out, "S");
                    break;
                case 5: {
                    short itemId = in.readShort();
                    out.writeShort(itemId);
                    if (itemId < 0) {
                        break;
                    }
                    out.writeByte(in.readByte());
                    out.writeShort(in.readShort());
                    short nbtLength = in.readShort();
                    if (nbtLength >= 0) {
                        in.skipBytes(nbtLength);
                    }
                    break;
                }
                case 6:
                    out.writeBytes(in, 12);
                    break;
                default:
                    throw new IllegalArgumentException("Unknown metadata type " + type);
            }
        }
    }
}
