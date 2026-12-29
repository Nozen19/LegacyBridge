package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** Protocol 39 (1.3.1 - 1.3.2) packets. */
public final class Step131 implements Step {
    @Override
    public boolean c2s(ByteBuf in, ByteBuf out, LegacySession session) {
        int id = in.getUnsignedByte(in.readerIndex());
        if (id == 254) {
            in.skipBytes(1);
            return false;
        }
        if (id == 204) {
            in.skipBytes(1);
            out.writeByte(id);
            Spec.copy(in, out, "Sbbb");
            out.writeBoolean(true);
            return true;
        }
        C2sCopy.copy(in, out);
        return true;
    }

    @Override
    public boolean s2c(ByteBuf in, ByteBuf out, LegacySession session) {
        int id = in.readUnsignedByte();
        switch (id) {
            case 4: {
                in.skipBytes(8);
                long time = in.readLong();
                if (time < 0L) {
                    time = -time;
                }
                out.writeByte(id).writeLong(time);
                break;
            }
            case 20:
                out.writeByte(id);
                Spec.copy(in, out, "iSiiibbs");
                metadata131(in, out);
                break;
            case 21:
                out.writeByte(id);
                Spec.copy(in, out, "i");
                nbtLessItem(in, out);
                Spec.copy(in, out, "iiibbb");
                break;
            case 23: {
                int type = in.getByte(in.readerIndex() + 4);
                if (type == 66 || type == 71) {
                    return false;
                }
                out.writeByte(id);
                out.writeBytes(in);
                break;
            }
            case 24: {
                int type = in.getUnsignedByte(in.readerIndex() + 4);
                if (type == 64 || type == 65 || type == 66) {
                    return false;
                }
                out.writeByte(id);
                Spec.copy(in, out, "ibiiibbbsss");
                metadata131(in, out);
                break;
            }
            case 25:
                out.writeByte(id);
                Spec.copy(in, out, "iSiii");
                int dimension = in.readInt();
                out.writeInt(dimension == 0 ? 2 : (dimension == 2 ? 0 : dimension));
                break;
            case 40:
                out.writeByte(id);
                Spec.copy(in, out, "i");
                metadata131(in, out);
                break;
            case 61:
                out.writeByte(id);
                Spec.copy(in, out, "iibii");
                in.skipBytes(1);
                break;
            case 131: {
                out.writeByte(id);
                Spec.copy(in, out, "ss");
                int length = in.readUnsignedByte();
                byte[] data = new byte[length];
                in.readBytes(data);
                if (length > 0 && data[0] == 1) {
                    int index = 0;
                    while (index + 3 < length) {
                        int value = data[index + 1] & 0xFF;
                        data[index + 1] = (byte) ((value & 0xF) << 4 | value >> 4);
                        index += 3;
                    }
                }
                out.writeByte(length).writeBytes(data);
                break;
            }
            case 250:
                tradeList(in, out);
                break;
            default:
                out.writeByte(id);
                out.writeBytes(in);
                break;
        }
        return true;
    }

    static void nbtLessItem(ByteBuf in, ByteBuf out) {
        short itemId = in.readShort();
        if (itemId < 0) {
            out.writeShort(-1).writeByte(0).writeShort(0);
        } else {
            out.writeShort(itemId).writeByte(in.readByte()).writeShort(in.readShort());
            short nbtLength = in.readShort();
            if (nbtLength >= 0) {
                in.skipBytes(nbtLength);
            }
        }
    }

    static void metadata131(ByteBuf in, ByteBuf out) {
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
                    if (itemId < 0) {
                        out.writeShort(-1).writeByte(0).writeShort(0);
                    } else {
                        out.writeShort(itemId).writeBytes(in, 3);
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

    private static void tradeList(ByteBuf in, ByteBuf out) {
        String channel = Wire.readStr16(in);
        int length = in.readUnsignedShort();
        if (!channel.equals("MC|TrList")) {
            Wire.writeStr16(out.writeByte(250), channel);
            out.writeShort(length).writeBytes(in, length);
            return;
        }
        ByteBuf source = in.readSlice(length);
        ByteBuf target = Unpooled.buffer();
        try {
            target.writeInt(source.readInt());
            int count = source.readUnsignedByte();
            target.writeByte(count);
            for (int i = 0; i < count; i++) {
                Wire.copySlot(source, target, false);
                Wire.copySlot(source, target, false);
                boolean hasThird = source.readBoolean();
                target.writeBoolean(hasThird);
                if (hasThird) {
                    Wire.copySlot(source, target, false);
                }
                source.skipBytes(1);
            }
            Wire.writeStr16(out.writeByte(250), channel);
            out.writeShort(target.readableBytes()).writeBytes(target);
        } finally {
            target.release();
        }
    }
}
