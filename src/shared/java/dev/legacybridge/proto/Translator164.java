package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.zip.DataFormatException;

/**
 * Translates between the canonical 1.6.4 wire format (protocol 78) and the 1.7.6 stream (protocol 5) that ViaVersion
 * and ViaRewind translate to the actual server version.
 */
public final class Translator164 {
    private static final Map<String, String> SOUNDS = new HashMap<String, String>();

    static {
        InputStream input = Translator164.class.getResourceAsStream("/sounds164.properties");
        if (input != null) {
            try {
                Properties properties = new Properties();
                properties.load(input);
                for (String key : properties.stringPropertyNames()) {
                    SOUNDS.put(key, properties.getProperty(key));
                }
            } catch (IOException ignored) {
                // The sound table is optional.
            } finally {
                try {
                    input.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private Translator164() {
    }

    private static void fix(ByteBuf in, ByteBuf out, String spec) {
        int bytes = 0;
        for (int i = 0; i < spec.length(); i++) {
            switch (spec.charAt(i)) {
                case 'b':
                case 'z':
                    bytes += 1;
                    break;
                case 'd':
                case 'l':
                    bytes += 8;
                    break;
                case 'f':
                case 'i':
                    bytes += 4;
                    break;
                case 's':
                    bytes += 2;
                    break;
                default:
                    throw new IllegalArgumentException("bad spec " + spec);
            }
        }
        out.writeBytes(in, bytes);
    }

    private static void eid(ByteBuf in, ByteBuf out) {
        out.writeInt(Wire.readVarInt(in));
    }

    private static void str8to16(ByteBuf in, ByteBuf out) {
        Wire.writeStr16(out, Wire.readStr8(in));
    }

    private static void str16to8(ByteBuf in, ByteBuf out) {
        Wire.writeStr8(out, Wire.readStr16(in));
    }

    private static void shortBytes(ByteBuf in, ByteBuf out) {
        int length = in.readUnsignedShort();
        out.writeShort(length);
        out.writeBytes(in, length);
    }

    public static boolean s2c(ByteBuf in, ByteBuf out, LegacySession session) {
        int id = Wire.readVarInt(in);
        switch (session.state) {
            case LOGIN:
                return s2cLogin(id, in, out, session);
            case PLAY:
                return s2cPlay(id, in, out, session);
            default:
                return false;
        }
    }

    private static boolean s2cLogin(int id, ByteBuf in, ByteBuf out, LegacySession session) {
        switch (id) {
            case 0:
                out.writeByte(255);
                Wire.writeStr16(out, ChatJson.toLegacy(Wire.readStr8(in)));
                session.closeAfterWrite = true;
                return true;
            case 1:
                out.writeByte(253);
                str8to16(in, out);
                Wire.writeShortBytes(out, Wire.readShortBytes(in));
                Wire.writeShortBytes(out, Wire.readShortBytes(in));
                return true;
            case 2:
                session.state = LegacySession.State.PLAY;
                session.debug("login success for " + session.username);
                return false;
            default:
                session.warn("Unmapped login packet 0x" + Integer.toHexString(id));
                return false;
        }
    }

    private static boolean s2cPlay(int id, ByteBuf in, ByteBuf out, LegacySession session) {
        switch (id) {
            case 0:
                out.writeByte(0);
                fix(in, out, "i");
                break;
            case 1: {
                out.writeByte(1);
                int entityId = in.readInt();
                session.entityId = entityId;
                int gamemode = in.readUnsignedByte();
                int dimension = in.readByte();
                int difficulty = in.readUnsignedByte();
                int maxPlayers = in.readUnsignedByte();
                String levelType = Wire.readStr8(in);
                out.writeInt(entityId);
                Wire.writeStr16(out, levelType);
                out.writeByte(gamemode);
                out.writeByte(dimension);
                out.writeByte(difficulty);
                out.writeByte(0);
                out.writeByte(maxPlayers);
                break;
            }
            case 2:
                out.writeByte(3);
                Wire.writeStr16(out, ChatJson.wrapAs16(ChatJson.toLegacy(Wire.readStr8(in))));
                break;
            case 3:
                out.writeByte(4);
                fix(in, out, "ll");
                break;
            case 4:
                out.writeByte(5);
                fix(in, out, "is");
                Wire.copySlot(in, out, true);
                break;
            case 5:
                out.writeByte(6);
                fix(in, out, "iii");
                break;
            case 6:
                out.writeByte(8);
                fix(in, out, "fsf");
                break;
            case 7: {
                out.writeByte(9);
                out.writeInt(in.readInt());
                out.writeByte(in.readUnsignedByte());
                out.writeByte(in.readUnsignedByte());
                out.writeShort(256);
                str8to16(in, out);
                break;
            }
            case 8: {
                out.writeByte(13);
                double x = in.readDouble();
                double y = in.readDouble();
                double z = in.readDouble();
                out.writeDouble(x);
                out.writeDouble(y);
                out.writeDouble(y - 1.62);
                out.writeDouble(z);
                fix(in, out, "ffz");
                break;
            }
            case 9:
                out.writeByte(16);
                out.writeShort(in.readByte());
                break;
            case 10:
                out.writeByte(17);
                out.writeInt(in.readInt());
                out.writeByte(0);
                fix(in, out, "ibi");
                break;
            case 11: {
                out.writeByte(18);
                eid(in, out);
                int type = in.readUnsignedByte();
                out.writeByte(type <= 2 ? type + 1 : type + 2);
                break;
            }
            case 12:
                spawnPlayer(in, out);
                break;
            case 13:
                out.writeByte(22);
                fix(in, out, "ii");
                break;
            case 14: {
                out.writeByte(23);
                eid(in, out);
                int type = in.readByte();
                out.writeByte(type);
                fix(in, out, "iii");
                fix(in, out, "bb");
                int data = in.readInt();
                if (type == 70) {
                    data = (BlockMap.block(data & 0xFFFF) & 0xFFFF) | (data & 0xFFFF0000);
                }
                out.writeInt(data);
                if (data > 0) {
                    fix(in, out, "sss");
                }
                break;
            }
            case 15:
                out.writeByte(24);
                eid(in, out);
                fix(in, out, "b");
                fix(in, out, "iii");
                fix(in, out, "bbb");
                fix(in, out, "sss");
                Wire.copyMetadata17To16(in, out, true);
                break;
            case 16:
                out.writeByte(25);
                eid(in, out);
                str8to16(in, out);
                fix(in, out, "iiii");
                break;
            case 17:
                out.writeByte(26);
                eid(in, out);
                fix(in, out, "iiis");
                break;
            case 18:
                out.writeByte(28);
                fix(in, out, "isss");
                break;
            case 19: {
                out.writeByte(29);
                int count = in.readUnsignedByte();
                out.writeByte(count);
                out.writeBytes(in, count * 4);
                break;
            }
            case 20:
                out.writeByte(30);
                fix(in, out, "i");
                break;
            case 21:
                out.writeByte(31);
                fix(in, out, "ibbb");
                break;
            case 22:
                out.writeByte(32);
                fix(in, out, "ibb");
                break;
            case 23:
                out.writeByte(33);
                fix(in, out, "ibbbbb");
                break;
            case 24:
                out.writeByte(34);
                fix(in, out, "iiiibb");
                break;
            case 25:
                out.writeByte(35);
                fix(in, out, "ib");
                break;
            case 26:
                out.writeByte(38);
                fix(in, out, "ib");
                break;
            case 27:
                out.writeByte(39);
                fix(in, out, "iiz");
                break;
            case 28:
                out.writeByte(40);
                fix(in, out, "i");
                Wire.copyMetadata17To16(in, out, true);
                break;
            case 29:
                out.writeByte(41);
                fix(in, out, "ibbs");
                break;
            case 30:
                out.writeByte(42);
                fix(in, out, "ib");
                break;
            case 31:
                out.writeByte(43);
                fix(in, out, "fss");
                break;
            case 32:
                attributes(in, out, session);
                break;
            case 33:
                return chunk(in, out, session);
            case 34: {
                out.writeByte(52);
                fix(in, out, "iis");
                int count = in.readInt();
                out.writeInt(count);
                int read = 0;
                while (read + 4 <= count) {
                    int record = in.readInt();
                    int oldId = record >>> 4 & 0xFFF;
                    int newId = BlockMap.block(oldId);
                    out.writeInt(newId == oldId ? record : (record & 0xFFFF000F) | newId << 4);
                    read += 4;
                }
                break;
            }
            case 35:
                out.writeByte(53);
                fix(in, out, "ibi");
                out.writeShort(BlockMap.block(Wire.readVarInt(in)));
                fix(in, out, "b");
                break;
            case 36:
                out.writeByte(54);
                fix(in, out, "isibb");
                out.writeShort(Wire.readVarInt(in));
                break;
            case 37:
                out.writeByte(55);
                eid(in, out);
                fix(in, out, "iiib");
                break;
            case 38:
                return bulkChunk(in, out, session);
            case 39:
                out.writeByte(60);
                out.writeDouble(in.readFloat());
                out.writeDouble(in.readFloat());
                out.writeDouble(in.readFloat());
                fix(in, out, "f");
                int count = in.readInt();
                out.writeInt(count);
                out.writeBytes(in, count * 3);
                fix(in, out, "fff");
                break;
            case 40: {
                out.writeByte(61);
                int effectId = in.readInt();
                out.writeInt(effectId);
                fix(in, out, "ibi");
                int data = in.readInt();
                boolean disableRelative = in.readBoolean();
                if (effectId == 2001 && !disableRelative) {
                    data = (BlockMap.block(data & 0xFFF) & 0xFFF) | (data & 0xFFFFF000);
                }
                out.writeInt(data);
                out.writeBoolean(disableRelative);
                break;
            }
            case 41: {
                String sound = Wire.readStr8(in);
                out.writeByte(62);
                Wire.writeStr16(out, SOUNDS.getOrDefault(sound, sound));
                fix(in, out, "iiifb");
                break;
            }
            case 42: {
                String particle = Wire.readStr8(in);
                String mapped = particle;
                if (particle.startsWith("blockdust")) {
                    return false;
                }
                if (particle.startsWith("blockcrack_")) {
                    String[] parts = particle.split("_", 3);
                    try {
                        mapped = "tilecrack_" + BlockMap.block(Integer.parseInt(parts[1])) + "_" + parts[2];
                    } catch (RuntimeException e) {
                        return false;
                    }
                }
                out.writeByte(63);
                Wire.writeStr16(out, mapped);
                fix(in, out, "fffffffi");
                break;
            }
            case 43: {
                int reason = in.readUnsignedByte();
                float health = in.readFloat();
                if (reason > 6) {
                    return false;
                }
                out.writeByte(70);
                out.writeByte(reason);
                out.writeByte((int) health);
                break;
            }
            case 44:
                out.writeByte(71);
                eid(in, out);
                fix(in, out, "biii");
                break;
            case 45: {
                out.writeByte(100);
                fix(in, out, "bb");
                int type = in.getUnsignedByte(in.readerIndex() - 1);
                str8to16(in, out);
                fix(in, out, "bz");
                if (type == 11) {
                    fix(in, out, "i");
                }
                break;
            }
            case 46:
                out.writeByte(101);
                fix(in, out, "b");
                break;
            case 47:
                out.writeByte(103);
                fix(in, out, "bs");
                Wire.copySlot(in, out, true);
                break;
            case 48: {
                out.writeByte(104);
                fix(in, out, "b");
                int slotCount = in.readShort();
                out.writeShort(slotCount);
                for (int i = 0; i < slotCount; i++) {
                    Wire.copySlot(in, out, true);
                }
                break;
            }
            case 49:
                out.writeByte(105);
                fix(in, out, "bss");
                break;
            case 50:
                out.writeByte(106);
                fix(in, out, "bsz");
                break;
            case 51:
                out.writeByte(130);
                fix(in, out, "isi");
                for (int i = 0; i < 4; i++) {
                    str8to16(in, out);
                }
                break;
            case 52: {
                out.writeByte(131);
                int mode = Wire.readVarInt(in);
                out.writeShort(358);
                out.writeShort(mode);
                shortBytes(in, out);
                break;
            }
            case 53:
                out.writeByte(132);
                fix(in, out, "isib");
                shortBytes(in, out);
                break;
            case 54:
                if (session.clientProtocol < 74) {
                    return false;
                }
                out.writeByte(133);
                out.writeByte(0);
                fix(in, out, "iii");
                break;
            case 55:
                return false;
            case 56:
                out.writeByte(201);
                str8to16(in, out);
                fix(in, out, "zs");
                break;
            case 57:
                out.writeByte(202);
                fix(in, out, "bff");
                break;
            case 58: {
                out.writeByte(203);
                int matches = Wire.readVarInt(in);
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < matches; i++) {
                    if (i > 0) {
                        sb.append('\u0000');
                    }
                    sb.append(Wire.readStr8(in));
                }
                Wire.writeStr16(out, sb.toString());
                break;
            }
            case 59:
                out.writeByte(206);
                str8to16(in, out);
                str8to16(in, out);
                fix(in, out, "b");
                break;
            case 60: {
                out.writeByte(207);
                str8to16(in, out);
                int action = in.readByte();
                out.writeByte(action);
                if (action != 1) {
                    str8to16(in, out);
                    fix(in, out, "i");
                }
                break;
            }
            case 61:
                out.writeByte(208);
                fix(in, out, "b");
                str8to16(in, out);
                break;
            case 62: {
                out.writeByte(209);
                str8to16(in, out);
                int action = in.readByte();
                out.writeByte(action);
                if (action == 0 || action == 2) {
                    str8to16(in, out);
                    str8to16(in, out);
                    str8to16(in, out);
                    fix(in, out, "b");
                }
                if (action == 0 || action == 3 || action == 4) {
                    int lineCount = in.readShort();
                    out.writeShort(lineCount);
                    for (int i = 0; i < lineCount; i++) {
                        str8to16(in, out);
                    }
                }
                break;
            }
            case 63: {
                String channel = Wire.readStr8(in);
                int length = in.readUnsignedShort();
                if (channel.length() > 20 || length >= Short.MAX_VALUE) {
                    in.skipBytes(Math.min(length, in.readableBytes()));
                    session.warnLimited("Dropped plugin message '" + (channel.length() <= 40 ? channel : channel.substring(0, 40) + "...") + "' (" + channel.length() + " characters, " + length + " bytes): old clients accept channel names of at most 20 characters and payloads under 32767 bytes and would disconnect");
                    return false;
                }
                out.writeByte(250);
                Wire.writeStr16(out, channel);
                out.writeShort(length).writeBytes(in, length);
                break;
            }
            case 64:
                out.writeByte(255);
                Wire.writeStr16(out, ChatJson.toLegacy(Wire.readStr8(in)));
                session.closeAfterWrite = true;
                break;
            default:
                session.warn("Unmapped server->client packet 0x" + Integer.toHexString(id) + " (dropped)");
                return false;
        }
        return true;
    }

    private static void spawnPlayer(ByteBuf in, ByteBuf out) {
        out.writeByte(20);
        eid(in, out);
        Wire.readStr8(in);
        str8to16(in, out);
        int properties = Wire.readVarInt(in);
        for (int i = 0; i < properties; i++) {
            Wire.readStr8(in);
            Wire.readStr8(in);
            Wire.readStr8(in);
        }
        fix(in, out, "iii");
        fix(in, out, "bb");
        out.writeShort(BlockMap.itemTo164(in.readShort()));
        Wire.copyMetadata17To16(in, out, true);
    }

    private static void attributes(ByteBuf in, ByteBuf out, LegacySession session) {
        out.writeByte(44);
        fix(in, out, "i");
        int count = in.readInt();
        out.writeInt(count);
        for (int i = 0; i < count; i++) {
            str8to16(in, out);
            fix(in, out, "d");
            int modifiers = in.readUnsignedShort();
            if (session.clientProtocol != 73) {
                out.writeShort(modifiers);
            }
            for (int j = 0; j < modifiers; j++) {
                if (session.clientProtocol == 73) {
                    in.skipBytes(25);
                } else {
                    out.writeBytes(in, 25);
                }
            }
        }
    }

    private static boolean chunk(ByteBuf in, ByteBuf out, LegacySession session) {
        int x = in.readInt();
        int z = in.readInt();
        boolean full = in.readBoolean();
        int primaryMask = in.readUnsignedShort();
        int secondaryMask = in.readUnsignedShort();
        byte[] data = new byte[in.readInt()];
        in.readBytes(data);
        try {
            data = ChunkRemap.remapSingle(data, primaryMask, secondaryMask, full, true);
        } catch (DataFormatException e) {
            session.warnLimited("Could not remap chunk " + x + "," + z + ": " + e.getMessage());
        }
        out.writeByte(51);
        out.writeInt(x);
        out.writeInt(z);
        out.writeBoolean(full);
        out.writeShort(primaryMask);
        out.writeShort(secondaryMask);
        out.writeInt(data.length);
        out.writeBytes(data);
        return true;
    }

    private static boolean bulkChunk(ByteBuf in, ByteBuf out, LegacySession session) {
        int count = in.readUnsignedShort();
        int length = in.readInt();
        boolean skyLight = in.readBoolean();
        byte[] data = new byte[length];
        in.readBytes(data);
        int[] xs = new int[count];
        int[] zs = new int[count];
        int[] primaryMasks = new int[count];
        int[] secondaryMasks = new int[count];
        for (int i = 0; i < count; i++) {
            xs[i] = in.readInt();
            zs[i] = in.readInt();
            primaryMasks[i] = in.readUnsignedShort();
            secondaryMasks[i] = in.readUnsignedShort();
        }
        try {
            data = ChunkRemap.remapBulk(data, primaryMasks, secondaryMasks, skyLight);
        } catch (DataFormatException e) {
            session.warnLimited("Could not remap bulk chunks: " + e.getMessage());
        }
        out.writeByte(56);
        out.writeShort(count);
        out.writeInt(data.length);
        out.writeBoolean(skyLight);
        out.writeBytes(data);
        for (int i = 0; i < count; i++) {
            out.writeInt(xs[i]);
            out.writeInt(zs[i]);
            out.writeShort(primaryMasks[i]);
            out.writeShort(secondaryMasks[i]);
        }
        return true;
    }

    public static boolean c2sPlay(ByteBuf in, ByteBuf out, LegacySession session) {
        int id = in.readUnsignedByte();
        switch (id) {
            case 0:
                Wire.writeVarInt(out, 0);
                fix(in, out, "i");
                break;
            case 3:
                Wire.writeVarInt(out, 1);
                str16to8(in, out);
                break;
            case 7:
                Wire.writeVarInt(out, 2);
                in.skipBytes(4);
                fix(in, out, "ib");
                break;
            case 9:
                in.skipBytes(8);
                Wire.skipStr16(in);
                return false;
            case 10:
                Wire.writeVarInt(out, 3);
                fix(in, out, "z");
                break;
            case 11:
                Wire.writeVarInt(out, 4);
                fix(in, out, "ddddz");
                break;
            case 12:
                Wire.writeVarInt(out, 5);
                fix(in, out, "ffz");
                break;
            case 13:
                Wire.writeVarInt(out, 6);
                fix(in, out, "ddddffz");
                break;
            case 14:
                Wire.writeVarInt(out, 7);
                fix(in, out, "bibib");
                break;
            case 15:
                Wire.writeVarInt(out, 8);
                fix(in, out, "ibib");
                Wire.copySlot(in, out, false);
                fix(in, out, "bbb");
                break;
            case 16:
                Wire.writeVarInt(out, 9);
                fix(in, out, "s");
                break;
            case 18:
                Wire.writeVarInt(out, 10);
                fix(in, out, "ib");
                break;
            case 19:
                Wire.writeVarInt(out, 11);
                fix(in, out, "ibi");
                break;
            case 27:
                Wire.writeVarInt(out, 12);
                fix(in, out, "ffzz");
                break;
            case 101:
                Wire.writeVarInt(out, 13);
                fix(in, out, "b");
                break;
            case 102:
                Wire.writeVarInt(out, 14);
                fix(in, out, "bsbsb");
                Wire.copySlot(in, out, false);
                break;
            case 106:
                Wire.writeVarInt(out, 15);
                fix(in, out, "bsz");
                break;
            case 107:
                Wire.writeVarInt(out, 16);
                fix(in, out, "s");
                Wire.copySlot(in, out, false);
                break;
            case 108:
                Wire.writeVarInt(out, 17);
                fix(in, out, "bb");
                break;
            case 130:
                Wire.writeVarInt(out, 18);
                fix(in, out, "isi");
                for (int i = 0; i < 4; i++) {
                    str16to8(in, out);
                }
                break;
            case 202:
                Wire.writeVarInt(out, 19);
                fix(in, out, "bff");
                break;
            case 203:
                Wire.writeVarInt(out, 20);
                str16to8(in, out);
                break;
            case 204: {
                Wire.writeVarInt(out, 21);
                str16to8(in, out);
                int action = in.readByte();
                int rotation = in.readByte();
                int param = in.readByte();
                boolean rightClick = in.readBoolean();
                int mode;
                switch (action) {
                    case 0:
                        mode = 16;
                        break;
                    case 1:
                        mode = 8;
                        break;
                    case 2:
                        mode = 4;
                        break;
                    default:
                        mode = 2;
                        break;
                }
                out.writeByte(mode);
                out.writeByte(rotation & 7);
                out.writeBoolean((rotation & 8) != 0);
                out.writeByte(param);
                out.writeBoolean(rightClick);
                break;
            }
            case 205: {
                int action = in.readByte();
                if (action == 0 && !session.initialStatusSeen) {
                    session.initialStatusSeen = true;
                    return false;
                }
                session.initialStatusSeen = true;
                if (action != 1) {
                    return false;
                }
                Wire.writeVarInt(out, 22);
                Wire.writeVarInt(out, 0);
                break;
            }
            case 250:
                Wire.writeVarInt(out, 23);
                str16to8(in, out);
                shortBytes(in, out);
                break;
            case 255:
                Wire.skipStr16(in);
                session.closeAfterWrite = true;
                return false;
            default:
                throw new UnknownPacket(id);
        }
        return true;
    }

    public static final class UnknownPacket extends RuntimeException {
        public final int id;

        public UnknownPacket(int id) {
            super("Unknown legacy packet id 0x" + Integer.toHexString(id));
            this.id = id;
        }
    }
}
