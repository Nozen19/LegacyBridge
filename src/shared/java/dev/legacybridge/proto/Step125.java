package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.DataFormatException;

/** Protocol 29 (1.2.4 - 1.2.5) packets, chaining to the earlier protocol steps for older clients. */
public final class Step125 implements Step {
    private static final boolean[] HAS_NBT = new boolean[4096];
    private static final int SECTION_BLOCKS = 4096;
    private static final int SECTION_HALF = 2048;

    static {
        int[] nbtItems = {
            256, 257, 258, 259, 261, 267, 268, 269, 270, 271, 272, 273, 274, 275, 276, 277, 278, 279, 283, 284,
            285, 286, 290, 291, 292, 293, 294, 298, 299, 300, 301, 302, 303, 304, 305, 306, 307, 308, 309, 310,
            311, 312, 313, 314, 315, 316, 317, 346, 359
        };
        for (int id : nbtItems) {
            HAS_NBT[id] = true;
        }
    }

    private final int protocol;
    private final List<Step> tail = new ArrayList<Step>(3);
    private final ArrayList<Integer> starts = new ArrayList<Integer>();

    public Step125() {
        this(29);
    }

    public Step125(int protocol) {
        this.protocol = protocol;
        if (protocol <= 28) {
            tail.add(new Step128());
        }
        if (protocol <= 23) {
            tail.add(new Step123());
        }
        if (protocol <= 22) {
            tail.add(new Step122());
        }
        if (protocol <= 14) {
            tail.add(new StepB173(false));
        } else if (protocol >= 17 && protocol <= 21) {
            tail.add(new StepB173(true, protocol));
        }
    }

    static boolean hasNbt(int itemId) {
        return itemId >= 0 && itemId < HAS_NBT.length && HAS_NBT[itemId];
    }

    private boolean mobExists(int type) {
        if (protocol > 23 || type != 98 && type != 99) {
            if (protocol <= 14) {
                return type >= 50 && type <= 57 || type >= 90 && type <= 95;
            }
            return protocol >= 17 && protocol <= 21
                    ? type >= 50 && type <= 60 || type >= 90 && type <= 97
                    : type >= 50 && type <= 63 || type >= 90 && type <= 99 || type == 120;
        }
        return false;
    }

    @Override
    public boolean c2s(ByteBuf in, ByteBuf out, LegacySession session) {
        int id = in.getUnsignedByte(in.readerIndex());
        switch (id) {
            case 0:
                if (protocol <= 14) {
                    in.skipBytes(1);
                    return false;
                }
                C2sCopy.copy(in, out);
                break;
            case 9: {
                in.skipBytes(1);
                ByteBuf sink = session.alloc.buffer(16);
                try {
                    if (protocol <= 14) {
                        Spec.copy(in, sink, "b");
                    } else if (protocol <= 23) {
                        Spec.copy(in, sink, "bbbsl");
                        if (protocol == 23) {
                            Spec.copy(in, sink, "S");
                        }
                    } else {
                        Spec.copy(in, sink, "ibbsS");
                    }
                } finally {
                    sink.release();
                }
                out.writeByte(205).writeByte(1);
                break;
            }
            case 15: {
                in.skipBytes(1);
                out.writeByte(id);
                Spec.copy(in, out, "ibib");
                item10To131(in, out, protocol);
                out.writeByte(8).writeByte(8).writeByte(8);
                break;
            }
            case 27:
                in.skipBytes(19);
                return false;
            case 102:
                in.skipBytes(1);
                out.writeByte(id);
                Spec.copy(in, out, "bsbsb");
                item10To131(in, out, protocol);
                break;
            case 107:
                if (protocol >= 17 && protocol <= 20) {
                    in.skipBytes(11);
                    return false;
                }
                in.skipBytes(1);
                out.writeByte(id);
                Spec.copy(in, out, "s");
                item10To131(in, out, protocol);
                break;
            case 202: {
                in.skipBytes(1);
                int flags = 0;
                if (in.readBoolean()) {
                    flags |= 1;
                }
                if (in.readBoolean()) {
                    flags |= 2;
                }
                if (in.readBoolean()) {
                    flags |= 4;
                }
                if (in.readBoolean()) {
                    flags |= 8;
                }
                out.writeByte(id).writeByte(flags).writeByte(12).writeByte(25);
                break;
            }
            case 254:
                in.skipBytes(1);
                return false;
            default:
                C2sCopy.copy(in, out);
                break;
        }
        return true;
    }

    @Override
    public boolean s2c(ByteBuf in, ByteBuf out, LegacySession session) {
        if (tail.isEmpty()) {
            return core(in, out, session);
        }
        starts.clear();
        ByteBuf intermediate = session.alloc.buffer();
        try {
            if (!core(in, intermediate, session) || !intermediate.isReadable()) {
                return false;
            }
            List<Integer> chunks = starts.isEmpty() ? Collections.singletonList(0) : new ArrayList<Integer>(starts);
            boolean any = false;
            for (int i = 0; i < chunks.size(); i++) {
                int start = chunks.get(i);
                int end = i + 1 < chunks.size() ? chunks.get(i + 1) : intermediate.writerIndex();
                ByteBuf current = intermediate.copy(start, end - start);
                boolean ok = true;
                try {
                    for (Step step : tail) {
                        ByteBuf next = session.alloc.buffer();
                        try {
                            ok = step.s2c(current, next, session);
                        } catch (RuntimeException e) {
                            next.release();
                            throw e;
                        }
                        current.release();
                        current = next;
                        if (!ok || !next.isReadable()) {
                            ok = false;
                            break;
                        }
                    }
                    if (ok) {
                        out.writeBytes(current);
                        any = true;
                    }
                } finally {
                    current.release();
                }
            }
            return any;
        } finally {
            intermediate.release();
        }
    }

    private boolean core(ByteBuf in, ByteBuf out, LegacySession session) {
        int id = in.readUnsignedByte();
        switch (id) {
            case 1:
                out.writeByte(id).writeInt(in.readInt());
                Wire.writeStr16(out, session.username == null ? "" : StringLimits.clip(session.username, 16));
                Wire.writeStr16(out, Wire.readStr16(in));
                out.writeInt(in.readByte());
                out.writeInt(in.readByte());
                out.writeBytes(in, 3);
                break;
            case 3:
                for (String line : ChatSplit.split(Wire.readStr16(in))) {
                    starts.add(out.writerIndex());
                    out.writeByte(id);
                    Wire.writeStr16(out, line);
                }
                break;
            case 5: {
                out.writeByte(id);
                Spec.copy(in, out, "is");
                short itemId = in.readShort();
                if (itemId < 0) {
                    out.writeShort(-1).writeShort(0);
                    break;
                }
                in.skipBytes(1);
                out.writeShort(itemId).writeShort(BlockMap.damage(protocol, itemId, in.readShort()));
                short nbtLength = in.readShort();
                if (nbtLength >= 0) {
                    in.skipBytes(nbtLength);
                }
                break;
            }
            case 20:
                out.writeByte(id);
                Spec.copy(in, out, "iSiiibbs");
                break;
            case 23:
                object(in, out);
                break;
            case 24: {
                int mobType = in.getUnsignedByte(in.readerIndex() + 4);
                if (!mobExists(mobType)) {
                    return false;
                }
                out.writeByte(id);
                Spec.copy(in, out, "ibiiibbb");
                in.skipBytes(6);
                Spec.copyMetadata131(in, out);
                break;
            }
            case 29: {
                int count = in.readUnsignedByte();
                for (int i = 0; i < count; i++) {
                    starts.add(out.writerIndex());
                    out.writeByte(id).writeInt(in.readInt());
                }
                return count > 0;
            }
            case 40:
                out.writeByte(id);
                Spec.copy(in, out, "i");
                Spec.copyMetadata131(in, out);
                break;
            case 51:
                return chunk(in, out, session);
            case 53:
                out.writeByte(id);
                Spec.copy(in, out, "ibi");
                out.writeByte(in.readUnsignedShort() & 0xFF);
                Spec.copy(in, out, "b");
                break;
            case 54:
                out.writeByte(id);
                Spec.copy(in, out, "isibb");
                break;
            case 55:
            case 62:
            case 132:
            case 203:
                return false;
            case 56:
                return bulk(in, out, session);
            case 60: {
                out.writeByte(id);
                Spec.copy(in, out, "dddf");
                int count = in.readInt();
                out.writeInt(count);
                out.writeBytes(in, count * 3);
                break;
            }
            case 103:
                out.writeByte(id);
                Spec.copy(in, out, "bs");
                item131To10(in, out, protocol);
                break;
            case 104: {
                out.writeByte(id);
                Spec.copy(in, out, "b");
                int count = in.readShort();
                out.writeShort(count);
                for (int i = 0; i < count; i++) {
                    item131To10(in, out, protocol);
                }
                break;
            }
            case 107:
                out.writeByte(id);
                Spec.copy(in, out, "s");
                item131To10(in, out, protocol);
                break;
            case 202: {
                int flags = in.readUnsignedByte();
                out.writeByte(id)
                        .writeBoolean((flags & 1) != 0)
                        .writeBoolean((flags & 2) != 0)
                        .writeBoolean((flags & 4) != 0)
                        .writeBoolean((flags & 8) != 0);
                break;
            }
            case 250: {
                String channel = Wire.readStr16(in);
                int length = in.readUnsignedShort();
                if (channel.equals("MC|TrList")) {
                    return false;
                }
                if (channel.length() > 16 || length >= Short.MAX_VALUE) {
                    in.skipBytes(Math.min(length, in.readableBytes()));
                    session.warnLimited("Dropped plugin message '" + clipForLog(channel) + "' (" + channel.length() + " characters, " + length + " bytes): clients up to 1.2.5 accept channel names of at most 16 characters and payloads under 32767 bytes and would disconnect");
                    return false;
                }
                Wire.writeStr16(out.writeByte(id), channel);
                out.writeShort(length).writeBytes(in, length);
                break;
            }
            default:
                out.writeByte(id);
                out.writeBytes(in);
                break;
        }
        return true;
    }

    private static String clipForLog(String channel) {
        return channel.length() <= 40 ? channel : channel.substring(0, 40) + "...";
    }

    private static void object(ByteBuf in, ByteBuf out) {
        int entityId = in.readInt();
        int type = in.readUnsignedByte();
        out.writeByte(23).writeInt(entityId);
        ByteBuf coords = in.readSlice(12);
        int data = in.readInt();
        if (type == 70) {
            int mapped;
            switch (data & 0xFFFF) {
                case 13:
                    mapped = 71;
                    break;
                case 122:
                    mapped = 74;
                    break;
                default:
                    mapped = 70;
                    break;
            }
            out.writeByte(mapped).writeBytes(coords).writeInt(0);
            if (data > 0) {
                in.skipBytes(6);
            }
        } else {
            out.writeByte(type).writeBytes(coords).writeInt(data);
            if (data > 0) {
                out.writeBytes(in, 6);
            }
        }
    }

    static void item131To10(ByteBuf in, ByteBuf out) {
        item131To10(in, out, 29);
    }

    static void item131To10(ByteBuf in, ByteBuf out, int protocol) {
        short itemId = in.readShort();
        if (itemId < 0) {
            out.writeShort(-1);
            return;
        }
        out.writeShort(itemId).writeByte(in.readByte()).writeShort(BlockMap.damage(protocol, itemId, in.readShort()));
        int nbtLength = in.readShort();
        byte[] nbt = nbtLength > 0 ? new byte[nbtLength] : new byte[0];
        in.readBytes(nbt);
        if (hasNbt(itemId)) {
            out.writeShort(nbtLength > 0 ? nbtLength : -1).writeBytes(nbt);
        }
    }

    static void item10To131(ByteBuf in, ByteBuf out) {
        item10To131(in, out, 29);
    }

    static void item10To131(ByteBuf in, ByteBuf out, int protocol) {
        short itemId = in.readShort();
        if (itemId < 0) {
            out.writeShort(-1);
            return;
        }
        out.writeShort(itemId).writeByte(in.readByte()).writeShort(in.readShort());
        if (protocol <= 18) {
            out.writeShort(-1);
        } else if (hasNbt(itemId)) {
            short nbtLength = in.readShort();
            if (nbtLength > 0) {
                out.writeShort(nbtLength).writeBytes(in, nbtLength);
            } else {
                out.writeShort(-1);
            }
        } else {
            out.writeShort(-1);
        }
    }

    private boolean chunk(ByteBuf in, ByteBuf out, LegacySession session) {
        int x = in.readInt();
        int z = in.readInt();
        boolean full = in.readBoolean();
        int primaryMask = in.readUnsignedShort();
        int secondaryMask = in.readUnsignedShort();
        byte[] data = new byte[in.readInt()];
        in.readBytes(data);
        try {
            byte[] raw = ChunkRemap.inflate(data);
            if (full && primaryMask == 0 && secondaryMask == 0 && raw.length == 0) {
                preChunk(out, x, z, false);
                return true;
            }
            byte[] withSky = withSkyLight(raw, primaryMask, secondaryMask, full);
            if (full) {
                preChunk(out, x, z, true);
            }
            chunkPacket(out, x, z, full, primaryMask, secondaryMask, withSky);
            return true;
        } catch (RuntimeException | DataFormatException e) {
            session.warnLimited("Could not convert chunk " + x + "," + z + " for 1.2.5: " + e);
            return false;
        }
    }

    private boolean bulk(ByteBuf in, ByteBuf out, LegacySession session) {
        int count = in.readUnsignedShort();
        byte[] data = new byte[in.readInt()];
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
            byte[] raw = ChunkRemap.inflate(data);
            int offset = 0;
            for (int i = 0; i < count; i++) {
                int expected = expected(primaryMasks[i], secondaryMasks[i], true, true);
                if (offset + expected > raw.length) {
                    throw new DataFormatException("Bulk chunk data is shorter than its headers say");
                }
                byte[] chunk = Arrays.copyOfRange(raw, offset, offset + expected);
                offset += expected;
                preChunk(out, xs[i], zs[i], true);
                chunkPacket(out, xs[i], zs[i], true, primaryMasks[i], secondaryMasks[i], chunk);
            }
            return out.isReadable();
        } catch (RuntimeException | DataFormatException e) {
            session.warnLimited("Could not convert bulk chunks for 1.2.5: " + e);
            return false;
        }
    }

    private static int expected(int primaryMask, int secondaryMask, boolean full, boolean withSkyLight) {
        int primary = Integer.bitCount(primaryMask & 0xFFFF);
        int secondary = Integer.bitCount(secondaryMask & 0xFFFF);
        return primary * (8192 + (withSkyLight ? SECTION_HALF : 0)) + secondary * SECTION_HALF + (full ? 256 : 0);
    }

    static byte[] withSkyLight(byte[] data, int primaryMask, int secondaryMask, boolean full) {
        int primary = Integer.bitCount(primaryMask & 0xFFFF);
        int expectedWithSky = expected(primaryMask, secondaryMask, full, true);
        int expectedWithoutSky = expected(primaryMask, secondaryMask, full, false);
        if (data.length == expectedWithSky) {
            return data;
        }
        byte[] result = new byte[expectedWithSky];
        if (data.length == expectedWithoutSky) {
            int blocks = primary * 8192;
            System.arraycopy(data, 0, result, 0, blocks);
            System.arraycopy(data, blocks, result, blocks + primary * SECTION_HALF, data.length - blocks);
        } else {
            System.arraycopy(data, 0, result, 0, Math.min(data.length, expectedWithSky));
        }
        return result;
    }

    private void preChunk(ByteBuf out, int x, int z, boolean load) {
        starts.add(out.writerIndex());
        out.writeByte(50).writeInt(x).writeInt(z).writeBoolean(load);
    }

    private void chunkPacket(ByteBuf out, int x, int z, boolean full, int primaryMask, int secondaryMask, byte[] data) {
        byte[] compressed = ChunkRemap.deflate(data);
        starts.add(out.writerIndex());
        out.writeByte(51).writeInt(x).writeInt(z).writeBoolean(full).writeShort(primaryMask).writeShort(secondaryMask)
                .writeInt(compressed.length).writeInt(0).writeBytes(compressed);
    }
}
