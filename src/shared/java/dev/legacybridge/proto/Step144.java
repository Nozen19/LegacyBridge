package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.DataFormatException;

/** Protocol 49 (1.4.4 - 1.4.5) packets, including delayed object spawning for lightning. */
public final class Step144 implements Step {
    private final Map<Integer, int[]> pending = new HashMap<Integer, int[]>();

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
            case 16:
                return false;
            case 23: {
                int entityId = in.readInt();
                int type = in.readByte();
                int x = in.readInt();
                int y = in.readInt();
                int z = in.readInt();
                in.skipBytes(2);
                int data = in.readInt();
                short velocityX = 0;
                short velocityY = 0;
                short velocityZ = 0;
                if (data > 0) {
                    velocityX = in.readShort();
                    velocityY = in.readShort();
                    velocityZ = in.readShort();
                }
                if (type == 2) {
                    pending.put(entityId, new int[]{x, y, z, velocityX, velocityY, velocityZ});
                    return false;
                }
                out.writeByte(id).writeInt(entityId).writeByte(type).writeInt(x).writeInt(y).writeInt(z).writeInt(data);
                if (data > 0) {
                    out.writeShort(velocityX).writeShort(velocityY).writeShort(velocityZ);
                }
                break;
            }
            case 29: {
                int count = in.getUnsignedByte(in.readerIndex());
                for (int i = 0; i < count; i++) {
                    pending.remove(in.getInt(in.readerIndex() + 1 + i * 4));
                }
                out.writeByte(id);
                out.writeBytes(in);
                break;
            }
            case 40: {
                int entityId = in.getInt(in.readerIndex());
                int[] spawn = pending.get(entityId);
                if (spawn == null) {
                    out.writeByte(id);
                    out.writeBytes(in);
                    return true;
                }
                in.skipBytes(4);
                int start = out.writerIndex();
                out.writeByte(21).writeInt(entityId);
                boolean any = false;
                while (true) {
                    int header = in.readUnsignedByte();
                    if (header == 127) {
                        break;
                    }
                    int type = header >> 5;
                    int metadataId = header & 0x1F;
                    switch (type) {
                        case 0:
                            in.skipBytes(1);
                            break;
                        case 1:
                            in.skipBytes(2);
                            break;
                        case 2:
                        case 3:
                            in.skipBytes(4);
                            break;
                        case 4:
                            Wire.skipStr16(in);
                            break;
                        case 5:
                            if (metadataId == 10) {
                                Wire.copySlot(in, out, false);
                                any = true;
                            } else {
                                Wire.skipSlot(in);
                            }
                            break;
                        case 6:
                            in.skipBytes(12);
                            break;
                        default:
                            throw new IllegalArgumentException("Unknown metadata type " + type);
                    }
                }
                if (!any) {
                    out.writerIndex(start);
                    return false;
                }
                pending.remove(entityId);
                out.writeInt(spawn[0]).writeInt(spawn[1]).writeInt(spawn[2]);
                out.writeByte((int) (spawn[3] / 8000.0f * 128.0f));
                out.writeByte((int) (spawn[4] / 8000.0f * 128.0f));
                out.writeByte((int) (spawn[5] / 8000.0f * 128.0f));
                return true;
            }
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
                if (!skyLight) {
                    try {
                        data = ChunkRemap.addSkyLight(data, primaryMasks, secondaryMasks);
                    } catch (DataFormatException e) {
                        session.warn("Could not pad sky light for 1.4.4: " + e.getMessage());
                        return false;
                    }
                }
                out.writeByte(id).writeShort(count).writeInt(data.length).writeBytes(data);
                for (int i = 0; i < count; i++) {
                    out.writeInt(xs[i]).writeInt(zs[i]).writeShort(primaryMasks[i]).writeShort(secondaryMasks[i]);
                }
                break;
            }
            default:
                out.writeByte(id);
                out.writeBytes(in);
                break;
        }
        return true;
    }
}
