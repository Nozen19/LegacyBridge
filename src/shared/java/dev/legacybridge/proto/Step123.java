package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;
import java.util.Arrays;
import java.util.zip.DataFormatException;

/** Protocol 23 (1.1) packets. */
final class Step123 implements Step {
    private static final int HEIGHT = 128;

    @Override
    public boolean s2c(ByteBuf in, ByteBuf out, LegacySession session) {
        int id = in.readUnsignedByte();
        switch (id) {
            case 1:
                out.writeByte(id).writeInt(in.readInt());
                Wire.writeStr16(out, Wire.readStr16(in));
                out.writeLong(0L);
                Wire.writeStr16(out, levelType(Wire.readStr16(in)));
                out.writeInt(in.readInt());
                out.writeByte(in.readInt());
                out.writeByte(in.readByte());
                in.skipBytes(1);
                out.writeByte(HEIGHT);
                out.writeByte(in.readByte());
                break;
            case 9:
                out.writeByte(id).writeByte(in.readInt());
                Spec.copy(in, out, "bb");
                in.skipBytes(2);
                out.writeShort(HEIGHT).writeLong(0L);
                Wire.writeStr16(out, levelType(Wire.readStr16(in)));
                break;
            case 24:
                Spec.copy(in, out.writeByte(id), "ibiiibb");
                in.skipBytes(1);
                Spec.copyMetadata131(in, out);
                break;
            case 35:
            case 132:
                return false;
            case 51:
                return chunk(in, out, session);
            case 52:
                return blockChanges(in, out);
            case 61: {
                out.writeByte(id);
                int effectId = in.readInt();
                out.writeInt(effectId);
                Spec.copy(in, out, "ibi");
                int data = in.readInt();
                out.writeInt(effectId == 2001 ? (data & 0xFF) | ((data >> 12 & 0xF) << 8) : data);
                break;
            }
            default:
                out.writeByte(id);
                out.writeBytes(in);
                break;
        }
        return true;
    }

    private static String levelType(String type) {
        return type.equalsIgnoreCase("flat") ? "flat" : "default";
    }

    private static boolean chunk(ByteBuf in, ByteBuf out, LegacySession session) {
        int x = in.readInt();
        int z = in.readInt();
        boolean full = in.readBoolean();
        int primaryMask = in.readUnsignedShort();
        in.skipBytes(2);
        byte[] compressed = new byte[in.readInt()];
        in.skipBytes(4);
        in.readBytes(compressed);
        byte[] data;
        try {
            data = ChunkRemap.inflate(compressed);
        } catch (RuntimeException | DataFormatException e) {
            session.warnLimited("Could not convert chunk " + x + "," + z + " for 1.1: " + e);
            return false;
        }
        int sections = Integer.bitCount(primaryMask & 0xFFFF);
        int blocksEnd = sections * 4096;
        int blockLightEnd = blocksEnd + sections * 2048;
        int skyLightEnd = blockLightEnd + sections * 2048;
        if (data.length < skyLightEnd + sections * 2048) {
            session.warnLimited("Chunk " + x + "," + z + " is too short for 1.1 (" + data.length + " bytes for " + sections + " sections)");
            return false;
        }
        if (full) {
            byte[] blocks = new byte[32768];
            byte[] blockLight = new byte[16384];
            byte[] skyLight = new byte[16384];
            byte[] oldSkyLight = new byte[16384];
            Arrays.fill(oldSkyLight, (byte) -1);
            int section = 0;
            for (int y = 0; y < 16; y++) {
                if ((primaryMask & (1 << y)) == 0) {
                    continue;
                }
                if (y < 8) {
                    for (int zz = 0; zz < 16; zz++) {
                        for (int xx = 0; xx < 16; xx++) {
                            for (int yy = 0; yy < 16; yy++) {
                                int oldIndex = zz << 8 | xx << 4 | yy;
                                int newIndex = yy << 11 | xx << 7 | y << 4 | zz;
                                blocks[newIndex] = data[section * 4096 + oldIndex];
                                setNibble(blockLight, newIndex, nibble(data, blocksEnd + section * 2048, oldIndex));
                                setNibble(skyLight, newIndex, nibble(data, blockLightEnd + section * 2048, oldIndex));
                                setNibble(oldSkyLight, newIndex, nibble(data, skyLightEnd + section * 2048, oldIndex));
                            }
                        }
                    }
                }
                section++;
            }
            byte[] combined = new byte[blocks.length * 5 / 2];
            System.arraycopy(blocks, 0, combined, 0, blocks.length);
            System.arraycopy(blockLight, 0, combined, blocks.length, blockLight.length);
            System.arraycopy(skyLight, 0, combined, blocks.length + blockLight.length, skyLight.length);
            System.arraycopy(oldSkyLight, 0, combined, blocks.length + blockLight.length + skyLight.length, oldSkyLight.length);
            box(out, x << 4, 0, z << 4, 16, HEIGHT, 16, combined);
            return true;
        }
        boolean sent = false;
        int section = 0;
        for (int y = 0; y < 16; y++) {
            if ((primaryMask & (1 << y)) == 0) {
                continue;
            }
            if (y < 8) {
                byte[] block = new byte[10240];
                int index = 0;
                for (int zz = 0; zz < 16; zz++) {
                    for (int xx = 0; xx < 16; xx++) {
                        for (int yy = 0; yy < 16; yy++) {
                            block[index++] = data[section * 4096 + (yy << 8 | xx << 4 | zz)];
                        }
                    }
                }
                int[] nibbleOffsets = {blocksEnd, blockLightEnd, skyLightEnd};
                for (int offset : nibbleOffsets) {
                    for (int zz = 0; zz < 16; zz++) {
                        for (int xx = 0; xx < 16; xx++) {
                            for (int yy = 0; yy < 16; yy += 2) {
                                block[index++] = (byte) (nibble(data, offset + section * 2048, yy << 8 | xx << 4 | zz)
                                        | nibble(data, offset + section * 2048, (yy + 1) << 8 | xx << 4 | zz) << 4);
                            }
                        }
                    }
                }
                box(out, x << 4, y << 4, z << 4, 16, 16, 16, block);
                sent = true;
            }
            section++;
        }
        return sent;
    }

    private static void box(ByteBuf out, int x, int y, int z, int sizeX, int sizeY, int sizeZ, byte[] data) {
        byte[] compressed = ChunkRemap.deflate(data);
        out.writeByte(51).writeInt(x).writeShort(y).writeInt(z)
                .writeByte(sizeX - 1).writeByte(sizeY - 1).writeByte(sizeZ - 1)
                .writeInt(compressed.length).writeBytes(compressed);
    }

    private static int nibble(byte[] data, int offset, int index) {
        byte value = data[offset + (index >> 1)];
        return (index & 1) == 0 ? value & 0xF : value >> 4 & 0xF;
    }

    private static void setNibble(byte[] data, int index, int value) {
        int i = index >> 1;
        data[i] = (byte) ((index & 1) == 0 ? (data[i] & 0xF0) | value : (data[i] & 0xF) | value << 4);
    }

    private static boolean blockChanges(ByteBuf in, ByteBuf out) {
        int x = in.readInt();
        int z = in.readInt();
        int count = in.readUnsignedShort();
        in.skipBytes(4);
        short[] positions = new short[count];
        byte[] blocks = new byte[count];
        byte[] metadata = new byte[count];
        int kept = 0;
        for (int i = 0; i < count; i++) {
            int record = in.readInt();
            int y = record >>> 16 & 0xFF;
            int blockId = record >>> 4 & 0xFFF;
            if (y >= HEIGHT || blockId > 255) {
                continue;
            }
            positions[kept] = (short) ((record >>> 28 & 0xF) << 12 | (record >>> 24 & 0xF) << 8 | y);
            blocks[kept] = (byte) blockId;
            metadata[kept] = (byte) (record & 0xF);
            kept++;
        }
        if (kept == 0) {
            return false;
        }
        out.writeByte(52).writeInt(x).writeInt(z).writeShort(kept);
        for (int i = 0; i < kept; i++) {
            out.writeShort(positions[i]);
        }
        out.writeBytes(blocks, 0, kept);
        out.writeBytes(metadata, 0, kept);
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
