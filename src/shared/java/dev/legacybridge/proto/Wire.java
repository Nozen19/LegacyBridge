package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;
import java.nio.charset.StandardCharsets;

/** Readers and writers for the wire formats used by pre-1.7 clients and the 1.7.6 stream. */
public final class Wire {
    private Wire() {
    }

    public static String readStr16(ByteBuf in) {
        int length = in.readShort();
        if (length < 0 || length > Short.MAX_VALUE) {
            throw new IllegalArgumentException("Bad string length " + length);
        }
        char[] chars = new char[length];
        for (int i = 0; i < length; i++) {
            chars[i] = in.readChar();
        }
        return new String(chars);
    }

    public static void writeStr16(ByteBuf out, String value) {
        int length = value.length();
        out.writeShort(length);
        for (int i = 0; i < length; i++) {
            out.writeChar(value.charAt(i));
        }
    }

    public static void skipStr16(ByteBuf in) {
        int length = in.readShort();
        if (length < 0 || length > Short.MAX_VALUE) {
            throw new IllegalArgumentException("Bad string length " + length);
        }
        in.skipBytes(length * 2);
    }

    public static String readStr8(ByteBuf in) {
        int length = readVarInt(in);
        if (length < 0 || length > 131068) {
            throw new IllegalArgumentException("Bad string length " + length);
        }
        byte[] bytes = new byte[length];
        in.readBytes(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    public static void writeStr8(ByteBuf out, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        writeVarInt(out, bytes.length);
        out.writeBytes(bytes);
    }

    public static int readVarInt(ByteBuf in) {
        int result = 0;
        int shift = 0;
        while (true) {
            byte b = in.readByte();
            result |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                return result;
            }
            shift += 7;
            if (shift > 35) {
                throw new IllegalArgumentException("VarInt too big");
            }
        }
    }

    public static void writeVarInt(ByteBuf out, int value) {
        while ((value & 0xFFFFFF80) != 0) {
            out.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.writeByte(value);
    }

    public static int peekVarInt(ByteBuf buf) {
        int index = buf.readerIndex();
        try {
            return readVarInt(buf);
        } catch (IndexOutOfBoundsException ignored) {
            return -1;
        } finally {
            buf.readerIndex(index);
        }
    }

    public static byte[] readShortBytes(ByteBuf in) {
        short length = in.readShort();
        if (length < 0 || length > 4096) {
            throw new IllegalArgumentException("Bad array length " + length);
        }
        byte[] bytes = new byte[length];
        in.readBytes(bytes);
        return bytes;
    }

    public static void writeShortBytes(ByteBuf out, byte[] bytes) {
        out.writeShort(bytes.length);
        out.writeBytes(bytes);
    }

    public static void skipShortBytes(ByteBuf in) {
        short length = in.readShort();
        if (length < 0) {
            throw new IllegalArgumentException("Bad array length " + length);
        }
        in.skipBytes(length);
    }

    public static void copy(ByteBuf in, ByteBuf out, int length) {
        out.writeBytes(in, length);
    }

    public static void skipSlot(ByteBuf in) {
        short itemId = in.readShort();
        if (itemId >= 0) {
            in.skipBytes(3);
            short nbtLength = in.readShort();
            if (nbtLength >= 0) {
                in.skipBytes(nbtLength);
            }
        }
    }

    public static void copySlot(ByteBuf in, ByteBuf out, boolean remapItem) {
        short itemId = in.readShort();
        if (itemId < 0) {
            out.writeShort(itemId);
            return;
        }
        byte count = in.readByte();
        short damage = in.readShort();
        short nbtLength = in.readShort();
        if (remapItem) {
            itemId = (short) BlockMap.itemTo164(itemId);
        }
        out.writeShort(itemId);
        out.writeByte(count);
        out.writeShort(damage);
        out.writeShort(nbtLength);
        if (nbtLength >= 0) {
            out.writeBytes(in, nbtLength);
        }
    }

    public static void copyMetadata17To16(ByteBuf in, ByteBuf out, boolean remapItem) {
        while (true) {
            int header = in.readUnsignedByte();
            out.writeByte(header);
            if (header == 127) {
                return;
            }
            int type = header >> 5;
            switch (type) {
                case 0:
                    copy(in, out, 1);
                    break;
                case 1:
                    copy(in, out, 2);
                    break;
                case 2:
                case 3:
                    copy(in, out, 4);
                    break;
                case 4:
                    writeStr16(out, readStr8(in));
                    break;
                case 5:
                    copySlot(in, out, remapItem);
                    break;
                case 6:
                    copy(in, out, 12);
                    break;
                default:
                    throw new IllegalArgumentException("Unknown metadata type " + type);
            }
        }
    }
}
