package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;

/** Copies fixed-layout packet tails between the legacy formats. */
public final class Spec {
    private Spec() {
    }

    public static void copy(ByteBuf in, ByteBuf out, String spec) {
        for (int i = 0; i < spec.length(); i++) {
            switch (spec.charAt(i)) {
                case 'B':
                    int length = in.readUnsignedShort();
                    out.writeShort(length);
                    out.writeBytes(in, length);
                    break;
                case 'I':
                    Wire.copySlot(in, out, false);
                    break;
                case 'M':
                    copyMetadata(in, out);
                    break;
                case 'S':
                    short chars = in.readShort();
                    if (chars < 0 || chars > Short.MAX_VALUE) {
                        throw new IllegalArgumentException("Bad string length " + chars);
                    }
                    out.writeShort(chars);
                    out.writeBytes(in, chars * 2);
                    break;
                case 'b':
                case 'z':
                    out.writeBytes(in, 1);
                    break;
                case 'd':
                case 'l':
                    out.writeBytes(in, 8);
                    break;
                case 'f':
                case 'i':
                    out.writeBytes(in, 4);
                    break;
                case 's':
                    out.writeBytes(in, 2);
                    break;
                default:
                    throw new IllegalArgumentException("bad spec " + spec);
            }
        }
    }

    public static void copyMetadata(ByteBuf in, ByteBuf out) {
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
                    copy(in, out, "S");
                    break;
                case 5:
                    Wire.copySlot(in, out, false);
                    break;
                case 6:
                    out.writeBytes(in, 12);
                    break;
                default:
                    throw new IllegalArgumentException("Unknown metadata type " + type);
            }
        }
    }

    public static void copyMetadata131(ByteBuf in, ByteBuf out) {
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
                    copy(in, out, "S");
                    break;
                case 5:
                    out.writeBytes(in, 5);
                    break;
                case 6:
                    out.writeBytes(in, 12);
                    break;
                default:
                    throw new IllegalArgumentException("Unknown metadata type " + type);
            }
        }
    }
}
