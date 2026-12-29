package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.function.IntUnaryOperator;
import java.util.zip.DataFormatException;

/** Protocol 61 (1.5.2) packets and the common "bring older data to 1.5.2" conversions. */
public final class Step152 implements Step {
    public static final int PLAYER = -1;
    public static final int OBJECT_BASE = 1000;
    private static final Map<String, String> SOUNDS = new HashMap<String, String>();

    static {
        InputStream input = Step152.class.getResourceAsStream("/sounds152.properties");
        if (input != null) {
            try {
                Properties properties = new Properties();
                properties.load(input);
                for (String key : properties.stringPropertyNames()) {
                    SOUNDS.put(key, properties.getProperty(key));
                }
            } catch (IOException ignored) {
            } finally {
                try {
                    input.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private final int[] table;
    private final IntUnaryOperator items;

    public Step152() {
        this(BlockMap.TABLE_152, new IntUnaryOperator() {
            @Override
            public int applyAsInt(int value) {
                return BlockMap.item152(value);
            }
        });
    }

    public Step152(int[] table, IntUnaryOperator items) {
        this.table = table;
        this.items = items;
    }

    @Override
    public boolean c2s(ByteBuf in, ByteBuf out, LegacySession session) {
        int id = in.readUnsignedByte();
        switch (id) {
            case 0:
                out.writeByte(id);
                Spec.copy(in, out, "i");
                break;
            case 3:
                out.writeByte(id);
                Spec.copy(in, out, "S");
                break;
            case 7: {
                int vehicle = in.readInt();
                int entityId = in.readInt();
                int button = in.readByte();
                if (session.vehicleId != -1 && entityId == session.vehicleId && button == 0) {
                    out.writeByte(27).writeFloat(0.0f).writeFloat(0.0f).writeBoolean(false).writeBoolean(true);
                    break;
                }
                out.writeByte(id).writeInt(vehicle).writeInt(entityId).writeByte(button);
                break;
            }
            case 9:
                in.skipBytes(8);
                Wire.skipStr16(in);
                return false;
            case 10:
                out.writeByte(id);
                Spec.copy(in, out, "z");
                break;
            case 11:
                out.writeByte(id);
                Spec.copy(in, out, "ddddz");
                break;
            case 12:
                out.writeByte(id);
                Spec.copy(in, out, "ffz");
                break;
            case 13:
                out.writeByte(id);
                Spec.copy(in, out, "ddddffz");
                break;
            case 14:
                out.writeByte(id);
                Spec.copy(in, out, "bibib");
                break;
            case 15:
                out.writeByte(id);
                Spec.copy(in, out, "ibibIbbb");
                break;
            case 16:
                out.writeByte(id);
                Spec.copy(in, out, "s");
                break;
            case 18:
                out.writeByte(id);
                Spec.copy(in, out, "ib");
                break;
            case 19: {
                int entityId = in.readInt();
                int action = in.readByte();
                if (action > 5) {
                    return false;
                }
                out.writeByte(id).writeInt(entityId).writeByte(action).writeInt(0);
                break;
            }
            case 101:
                out.writeByte(id);
                Spec.copy(in, out, "b");
                break;
            case 102:
                out.writeByte(id);
                Spec.copy(in, out, "bsbsbI");
                break;
            case 106:
                out.writeByte(id);
                Spec.copy(in, out, "bsz");
                break;
            case 107:
                out.writeByte(id);
                Spec.copy(in, out, "sI");
                break;
            case 108:
                out.writeByte(id);
                Spec.copy(in, out, "bb");
                break;
            case 130:
                out.writeByte(id);
                Spec.copy(in, out, "isiSSSS");
                break;
            case 202:
                out.writeByte(id);
                out.writeByte(in.readByte());
                out.writeFloat(in.readUnsignedByte() / 255.0f);
                out.writeFloat(in.readUnsignedByte() / 255.0f);
                break;
            case 203:
                out.writeByte(id);
                Spec.copy(in, out, "S");
                break;
            case 204:
                out.writeByte(id);
                Spec.copy(in, out, "Sbbbz");
                break;
            case 205:
                out.writeByte(id);
                Spec.copy(in, out, "b");
                break;
            case 250:
                out.writeByte(id);
                Spec.copy(in, out, "SB");
                break;
            case 255:
                out.writeByte(id);
                Spec.copy(in, out, "S");
                break;
            default:
                throw new Translator164.UnknownPacket(id);
        }
        return true;
    }

    @Override
    public boolean s2c(ByteBuf in, ByteBuf out, LegacySession session) {
        int id = in.readUnsignedByte();
        switch (id) {
            case 1:
                session.kinds.put(in.getInt(in.readerIndex()), -1);
                return passthrough(id, in, out);
            case 3:
                out.writeByte(id);
                Wire.writeStr16(out, ChatJson.toLegacy(Wire.readStr16(in)));
                break;
            case 5:
                out.writeByte(id);
                Spec.copy(in, out, "is");
                slot(in, out);
                break;
            case 8: {
                out.writeByte(id);
                float progress = in.readFloat();
                out.writeShort(progress > 0.0f && progress < 1.0f ? 1 : (int) Math.ceil(progress));
                Spec.copy(in, out, "sf");
                break;
            }
            case 20:
                out.writeByte(id);
                session.kinds.put(in.getInt(in.readerIndex()), -1);
                Spec.copy(in, out, "iSiiibb");
                out.writeShort(items.applyAsInt(in.readUnsignedShort()));
                meta(in, out, -1);
                break;
            case 23: {
                int entityId = in.readInt();
                int type = in.readByte();
                if (type == 77) {
                    return false;
                }
                out.writeByte(id).writeInt(entityId).writeByte(type);
                Spec.copy(in, out, "iiibb");
                int data = in.readInt();
                if (type == 70) {
                    data = (BlockMap.map(table, data & 0xFFFF) & 0xFFFF) | (data & 0xFFFF0000);
                }
                out.writeInt(data);
                if (data > 0) {
                    Spec.copy(in, out, "sss");
                }
                session.kinds.put(entityId, OBJECT_BASE + type);
                break;
            }
            case 24: {
                int entityId = in.readInt();
                int type = in.readUnsignedByte();
                if (type == 100) {
                    return false;
                }
                out.writeByte(id).writeInt(entityId).writeByte(type);
                Spec.copy(in, out, "iiibbbsss");
                meta(in, out, type);
                session.kinds.put(entityId, type);
                break;
            }
            case 29: {
                int count = in.getUnsignedByte(in.readerIndex());
                for (int i = 0; i < count; i++) {
                    session.kinds.remove(in.getInt(in.readerIndex() + 1 + i * 4));
                }
                return passthrough(id, in, out);
            }
            case 39: {
                int entityId = in.readInt();
                int vehicle = in.readInt();
                if (entityId == session.entityId) {
                    session.vehicleId = vehicle;
                }
                out.writeByte(id).writeInt(entityId).writeInt(vehicle);
                break;
            }
            case 40: {
                int entityId = in.readInt();
                Integer kind = session.kinds.get(entityId);
                if (kind == null) {
                    return false;
                }
                out.writeByte(id).writeInt(entityId);
                if (meta(in, out, kind) == 0) {
                    return false;
                }
                break;
            }
            case 41:
            case 42:
                in.skipBytes(4);
                if (in.readUnsignedByte() >= 21) {
                    return false;
                }
                in.readerIndex(1);
                return passthrough(id, in, out);
            case 44:
                return false;
            case 51: {
                out.writeByte(id);
                Spec.copy(in, out, "iib");
                int primaryMask = in.getUnsignedShort(in.readerIndex());
                int secondaryMask = in.getUnsignedShort(in.readerIndex() + 2);
                Spec.copy(in, out, "ss");
                byte[] data = new byte[in.readInt()];
                in.readBytes(data);
                try {
                    data = ChunkRemap.remapSingle(table, data, primaryMask, secondaryMask, true, true);
                } catch (DataFormatException e) {
                    session.warnLimited("Could not remap chunk for 1.5.2: " + e.getMessage());
                }
                out.writeInt(data.length).writeBytes(data);
                break;
            }
            case 52: {
                out.writeByte(id);
                Spec.copy(in, out, "iis");
                int count = in.readInt();
                out.writeInt(count);
                int read = 0;
                while (read + 4 <= count) {
                    int record = in.readInt();
                    int oldId = record >>> 4 & 0xFFF;
                    int newId = BlockMap.map(table, oldId);
                    out.writeInt(newId == oldId ? record : (record & 0xFFFF000F) | newId << 4);
                    read += 4;
                }
                break;
            }
            case 53:
                out.writeByte(id);
                Spec.copy(in, out, "ibi");
                out.writeShort(BlockMap.map(table, in.readShort()));
                Spec.copy(in, out, "b");
                break;
            case 56: {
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
                    data = ChunkRemap.remapBulk(table, data, primaryMasks, secondaryMasks, skyLight);
                } catch (DataFormatException e) {
                    session.warnLimited("Could not remap bulk chunks for 1.5.2: " + e.getMessage());
                }
                out.writeByte(id).writeShort(count).writeInt(data.length).writeBoolean(skyLight).writeBytes(data);
                for (int i = 0; i < count; i++) {
                    out.writeInt(xs[i]).writeInt(zs[i]).writeShort(primaryMasks[i]).writeShort(secondaryMasks[i]);
                }
                break;
            }
            case 61: {
                out.writeByte(id);
                int effectId = in.readInt();
                out.writeInt(effectId);
                Spec.copy(in, out, "ibi");
                int data = in.readInt();
                if (effectId == 2001) {
                    data = (BlockMap.map(table, data & 0xFFF) & 0xFFF) | (data & 0xFFFFF000);
                }
                out.writeInt(data);
                Spec.copy(in, out, "z");
                break;
            }
            case 62: {
                String sound = Wire.readStr16(in);
                out.writeByte(id);
                Wire.writeStr16(out, SOUNDS.getOrDefault(sound, sound));
                Spec.copy(in, out, "iiifb");
                break;
            }
            case 63: {
                String particle = Wire.readStr16(in);
                if (particle.startsWith("tilecrack_")) {
                    String[] parts = particle.split("_", 3);
                    try {
                        particle = "tilecrack_" + BlockMap.map(table, Integer.parseInt(parts[1])) + "_" + parts[2];
                    } catch (RuntimeException e) {
                        return false;
                    }
                }
                out.writeByte(id);
                Wire.writeStr16(out, particle);
                Spec.copy(in, out, "fffffffi");
                break;
            }
            case 70:
                if (in.getUnsignedByte(in.readerIndex()) > 5) {
                    return false;
                }
                return passthrough(id, in, out);
            case 100:
                in.skipBytes(1);
                if (in.readByte() == 11) {
                    return false;
                }
                in.readerIndex(1);
                return passthrough(id, in, out);
            case 103:
                out.writeByte(id);
                Spec.copy(in, out, "bs");
                slot(in, out);
                break;
            case 104: {
                out.writeByte(id);
                Spec.copy(in, out, "b");
                int count = in.readShort();
                out.writeShort(count);
                for (int i = 0; i < count; i++) {
                    slot(in, out);
                }
                break;
            }
            case 202:
                out.writeByte(id);
                out.writeByte(in.readByte());
                out.writeByte((int) (in.readFloat() * 255.0f));
                out.writeByte((int) (in.readFloat() * 255.0f));
                break;
            default:
                return passthrough(id, in, out);
        }
        return true;
    }

    private static boolean passthrough(int id, ByteBuf in, ByteBuf out) {
        out.writeByte(id);
        out.writeBytes(in);
        return true;
    }

    private void slot(ByteBuf in, ByteBuf out) {
        short itemId = in.readShort();
        if (itemId < 0) {
            out.writeShort(itemId);
            return;
        }
        int count = in.readByte();
        int damage = in.readShort();
        short nbtLength = in.readShort();
        if (itemId == 383 && damage == 100) {
            damage = 50;
        }
        out.writeShort(items.applyAsInt(itemId)).writeByte(count).writeShort(damage).writeShort(nbtLength);
        if (nbtLength >= 0) {
            out.writeBytes(in, nbtLength);
        }
    }

    int meta(ByteBuf in, ByteBuf out, int entityType) {
        boolean living = entityType == -1 || entityType >= 0 && entityType < 1000;
        boolean object = !living && (entityType == 1001 || entityType >= 1010 && entityType <= 1012);
        int written = 0;
        while (true) {
            int header = in.readUnsignedByte();
            if (header == 127) {
                out.writeByte(127);
                return written;
            }
            int metadataId = header & 0x1F;
            int type = header >> 5;
            boolean drop = false;
            int newId = metadataId;
            int newType = type;
            boolean ceilToInt = false;
            boolean plainToInt = false;
            boolean floatToByte = false;
            if (living) {
                switch (metadataId) {
                    case 6:
                        if (type == 3) {
                            if (entityType != 63 && entityType != 64) {
                                drop = true;
                            } else {
                                newId = 16;
                                newType = 2;
                                ceilToInt = true;
                            }
                        }
                        break;
                    case 7:
                        newId = 8;
                        break;
                    case 8:
                        newId = 9;
                        break;
                    case 9:
                        newId = 10;
                        break;
                    case 10:
                        if (type == 4) {
                            newId = 5;
                        }
                        break;
                    case 11:
                        if (type == 0) {
                            newId = 6;
                        }
                        break;
                    case 17:
                        if (entityType == -1 && type == 3) {
                            newType = 0;
                            floatToByte = true;
                        }
                        break;
                    case 18:
                        if (entityType == 95 && type == 3) {
                            newType = 2;
                            ceilToInt = true;
                        }
                        break;
                    default:
                        break;
                }
            } else if (object && metadataId == 19 && type == 3) {
                newType = 2;
                plainToInt = true;
            }

            switch (type) {
                case 0: {
                    int value = in.readUnsignedByte();
                    if (!drop) {
                        out.writeByte(newType << 5 | newId);
                        out.writeByte(value);
                    }
                    break;
                }
                case 1: {
                    int value = in.readUnsignedShort();
                    if (!drop) {
                        out.writeByte(newType << 5 | newId);
                        out.writeShort(value);
                    }
                    break;
                }
                case 2: {
                    int value = in.readInt();
                    if (!drop) {
                        out.writeByte(newType << 5 | newId);
                        out.writeInt(value);
                    }
                    break;
                }
                case 3: {
                    float value = in.readFloat();
                    if (!drop) {
                        out.writeByte(newType << 5 | newId);
                        if (floatToByte) {
                            out.writeByte((int) value);
                        } else if (ceilToInt) {
                            out.writeInt((int) Math.ceil(value));
                        } else if (plainToInt) {
                            out.writeInt((int) value);
                        } else {
                            out.writeFloat(value);
                        }
                    }
                    break;
                }
                case 4:
                    if (drop) {
                        Wire.skipStr16(in);
                    } else {
                        out.writeByte(newType << 5 | newId);
                        Spec.copy(in, out, "S");
                    }
                    break;
                case 5:
                    if (drop) {
                        Wire.skipSlot(in);
                    } else {
                        out.writeByte(newType << 5 | newId);
                        slot(in, out);
                    }
                    break;
                case 6:
                    if (drop) {
                        in.skipBytes(12);
                    } else {
                        out.writeByte(newType << 5 | newId);
                        out.writeBytes(in, 12);
                    }
                    break;
                default:
                    throw new IllegalArgumentException("Unknown metadata type " + type);
            }
            written++;
        }
    }

    static {
        // Keep the table initialised even when this list is empty; the static blocks above load the resources.
    }
}
