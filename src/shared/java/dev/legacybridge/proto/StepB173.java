package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** Beta 1.7.3 and Beta 1.8 - 1.9 Prerelease 4 packets. */
final class StepB173 implements Step {
    private static final boolean[] KNOWN = new boolean[256];
    private static final boolean[] OBJECTS = new boolean[256];
    private static final boolean[] OBJECTS_B18 = new boolean[256];
    private final boolean b18;
    private final boolean nbtSlots;
    private final boolean newExperience;
    private int blockedWindow = -1;

    static {
        int[] known = {
            0, 1, 2, 3, 4, 5, 6, 8, 9, 10, 11, 12, 13, 17, 18, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32,
            33, 34, 38, 39, 40, 50, 51, 52, 53, 54, 60, 61, 70, 71, 100, 101, 103, 104, 105, 106, 130, 131, 200, 255
        };
        for (int id : known) {
            KNOWN[id] = true;
        }
        int[] objects = {1, 10, 50, 60, 61, 62, 63, 70, 71, 90};
        for (int id : objects) {
            OBJECTS[id] = true;
        }
        int[] objectsB18 = {1, 10, 50, 60, 61, 62, 63, 65, 70, 71, 90};
        for (int id : objectsB18) {
            OBJECTS_B18[id] = true;
        }
    }

    StepB173(boolean b18) {
        this(b18, b18 ? 17 : 14);
    }

    StepB173(boolean b18, int protocol) {
        this.b18 = b18;
        this.nbtSlots = b18 && protocol >= 19;
        this.newExperience = b18 && protocol >= 20;
    }

    private static int dimension(int dimension) {
        return dimension == 1 ? 0 : dimension;
    }

    @Override
    public boolean s2c(ByteBuf in, ByteBuf out, LegacySession session) {
        int id = in.readUnsignedByte();
        if (!KNOWN[id] && !b18) {
            return false;
        }
        if (b18) {
            return s2cB18(id, in, out, session);
        }
        switch (id) {
            case 0: {
                int entityId = in.readInt();
                if (session.toServer != null) {
                    ByteBuf packet = session.alloc.buffer(5);
                    Wire.writeVarInt(packet, 0);
                    packet.writeInt(entityId);
                    session.toServer.accept(packet);
                }
                out.writeByte(0);
                break;
            }
            case 1:
                out.writeByte(id).writeInt(in.readInt());
                Wire.skipStr16(in);
                Wire.writeStr16(out, "");
                out.writeLong(in.readLong());
                in.skipBytes(4);
                out.writeByte(dimension(in.readByte()));
                break;
            case 8:
                out.writeByte(id).writeShort(Math.max(0, Math.min(20, in.readShort())));
                break;
            case 9:
                out.writeByte(id).writeByte(dimension(in.readByte()));
                break;
            case 23: {
                int entityId = in.readInt();
                int type = in.readUnsignedByte();
                ByteBuf coords = in.readSlice(12);
                int data = in.readInt();
                if (type == 10) {
                    type = 10 + Math.max(0, Math.min(2, data));
                    out.writeByte(id).writeInt(entityId).writeByte(type)
                            .writeBytes(coords, coords.readerIndex(), 12).writeInt(0);
                    if (data > 0) {
                        in.skipBytes(6);
                    }
                    return true;
                }
                if (!OBJECTS[type]) {
                    return false;
                }
                out.writeByte(id).writeInt(entityId).writeByte(type)
                        .writeBytes(coords, coords.readerIndex(), 12).writeInt(data);
                if (data > 0) {
                    out.writeBytes(in, 6);
                }
                break;
            }
            case 70: {
                int reason = in.readUnsignedByte();
                if (reason > 2) {
                    return false;
                }
                out.writeByte(id).writeByte(reason);
                break;
            }
            case 100: {
                int windowId = in.readUnsignedByte();
                int type = in.readUnsignedByte();
                String title = Wire.readStr16(in);
                int slots = in.readUnsignedByte();
                if (type > 3) {
                    blockedWindow = windowId;
                    if (session.toServer != null) {
                        ByteBuf packet = session.alloc.buffer(2);
                        Wire.writeVarInt(packet, 13);
                        packet.writeByte(windowId);
                        session.toServer.accept(packet);
                    }
                    return false;
                }
                out.writeByte(id).writeByte(windowId).writeByte(type);
                writeUtf(out, title);
                out.writeByte(slots);
                break;
            }
            case 101: {
                int windowId = in.getUnsignedByte(in.readerIndex());
                if (windowId == blockedWindow) {
                    blockedWindow = -1;
                    return false;
                }
                out.writeByte(id).writeBytes(in);
                break;
            }
            case 103: {
                int windowId = in.readUnsignedByte();
                if (windowId == blockedWindow) {
                    return false;
                }
                out.writeByte(id).writeByte(windowId);
                Spec.copy(in, out, "s");
                nbtless(in, out);
                break;
            }
            case 104: {
                int windowId = in.readUnsignedByte();
                if (windowId == blockedWindow) {
                    return false;
                }
                out.writeByte(id).writeByte(windowId);
                int count = in.readShort();
                out.writeShort(count);
                for (int i = 0; i < count; i++) {
                    nbtless(in, out);
                }
                break;
            }
            case 105:
            case 106: {
                int windowId = in.getUnsignedByte(in.readerIndex());
                if (windowId == blockedWindow) {
                    return false;
                }
                out.writeByte(id).writeBytes(in);
                break;
            }
            default:
                out.writeByte(id).writeBytes(in);
                break;
        }
        return true;
    }

    private boolean s2cB18(int id, ByteBuf in, ByteBuf out, LegacySession session) {
        switch (id) {
            case 1:
                out.writeByte(id).writeInt(in.readInt());
                Wire.writeStr16(out, Wire.readStr16(in));
                out.writeLong(in.readLong());
                out.writeInt(in.readInt());
                out.writeByte(dimension(in.readByte()));
                out.writeBytes(in);
                break;
            case 9:
                out.writeByte(id).writeByte(dimension(in.readByte())).writeBytes(in);
                break;
            case 23: {
                int entityId = in.readInt();
                int type = in.readUnsignedByte();
                ByteBuf coords = in.readSlice(12);
                int data = in.readInt();
                if (type == 10) {
                    type = 10 + Math.max(0, Math.min(2, data));
                    out.writeByte(id).writeInt(entityId).writeByte(type)
                            .writeBytes(coords, coords.readerIndex(), 12).writeInt(0);
                    if (data > 0) {
                        in.skipBytes(6);
                    }
                    return true;
                }
                if (!OBJECTS_B18[type]) {
                    return false;
                }
                out.writeByte(id).writeInt(entityId).writeByte(type)
                        .writeBytes(coords, coords.readerIndex(), 12).writeInt(data);
                if (data > 0) {
                    out.writeBytes(in, 6);
                }
                break;
            }
            case 43:
                if (newExperience) {
                    out.writeByte(id).writeBytes(in);
                    break;
                }
                {
                    float experienceBar = in.readFloat();
                    short level = in.readShort();
                    short total = in.readShort();
                    int bar = level <= 0 ? 0 : Math.max(0, Math.min(127, Math.round(experienceBar * 10.0f * level) + 1));
                    out.writeByte(id).writeByte(bar).writeByte(Math.max(0, Math.min(127, level))).writeShort(total);
                }
                break;
            case 70: {
                int reason = in.readUnsignedByte();
                if (reason > 3) {
                    return false;
                }
                out.writeByte(id).writeByte(reason).writeBytes(in);
                break;
            }
            case 100: {
                int windowId = in.readUnsignedByte();
                int type = in.readUnsignedByte();
                if (type > 3) {
                    blockedWindow = windowId;
                    if (session.toServer != null) {
                        ByteBuf packet = session.alloc.buffer(2);
                        Wire.writeVarInt(packet, 13);
                        packet.writeByte(windowId);
                        session.toServer.accept(packet);
                    }
                    return false;
                }
                out.writeByte(id).writeByte(windowId).writeByte(type).writeBytes(in);
                break;
            }
            case 101: {
                int windowId = in.getUnsignedByte(in.readerIndex());
                if (windowId == blockedWindow) {
                    blockedWindow = -1;
                    return false;
                }
                out.writeByte(id).writeBytes(in);
                break;
            }
            case 103: {
                int windowId = in.readUnsignedByte();
                if (windowId == blockedWindow) {
                    return false;
                }
                out.writeByte(id).writeByte(windowId);
                if (nbtSlots) {
                    out.writeBytes(in);
                    break;
                }
                Spec.copy(in, out, "s");
                nbtless(in, out);
                break;
            }
            case 104: {
                int windowId = in.readUnsignedByte();
                if (windowId == blockedWindow) {
                    return false;
                }
                out.writeByte(id).writeByte(windowId);
                if (nbtSlots) {
                    out.writeBytes(in);
                    break;
                }
                int count = in.readShort();
                out.writeShort(count);
                for (int i = 0; i < count; i++) {
                    nbtless(in, out);
                }
                break;
            }
            case 105:
            case 106: {
                int windowId = in.getUnsignedByte(in.readerIndex());
                if (windowId == blockedWindow) {
                    return false;
                }
                out.writeByte(id).writeBytes(in);
                break;
            }
            default:
                out.writeByte(id).writeBytes(in);
                break;
        }
        return true;
    }

    static void nbtless(ByteBuf in, ByteBuf out) {
        short itemId = in.readShort();
        if (itemId < 0) {
            out.writeShort(-1);
            return;
        }
        out.writeShort(itemId).writeByte(in.readByte()).writeShort(in.readShort());
        if (Step125.hasNbt(itemId)) {
            short nbtLength = in.readShort();
            if (nbtLength > 0) {
                in.skipBytes(nbtLength);
            }
        }
    }

    private static void writeUtf(ByteBuf out, String value) {
        if (value.length() > 20000) {
            value = value.substring(0, 20000);
        }
        int length = value.length();
        int utfLength = 0;
        for (int i = 0; i < length; i++) {
            char c = value.charAt(i);
            if (c >= 0x0001 && c <= 0x007F) {
                utfLength += 1;
            } else if (c > 0x07FF) {
                utfLength += 3;
            } else {
                utfLength += 2;
            }
        }
        out.writeShort(utfLength);
        for (int i = 0; i < length; i++) {
            char c = value.charAt(i);
            if (c >= 0x0001 && c <= 0x007F) {
                out.writeByte(c);
            } else if (c > 0x07FF) {
                out.writeByte(0xE0 | (c >> 12 & 0x0F));
                out.writeByte(0x80 | (c >> 6 & 0x3F));
                out.writeByte(0x80 | (c & 0x3F));
            } else {
                out.writeByte(0xC0 | (c >> 6 & 0x1F));
                out.writeByte(0x80 | (c & 0x3F));
            }
        }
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
