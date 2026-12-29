package dev.legacybridge.proto;

import java.io.ByteArrayOutputStream;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** Inflates, remaps and deflates legacy chunk data. */
public final class ChunkRemap {
    private static final byte[] EMPTY_STREAM = {120, -100, 3, 0, 0, 0, 0, 1};

    private ChunkRemap() {
    }

    public static byte[] remapSingle(byte[] data, int primaryMask, int secondaryMask, boolean fullChunk, boolean addSkyLight) throws DataFormatException {
        return remapSingle(BlockMap.TABLE_164, data, primaryMask, secondaryMask, fullChunk, addSkyLight);
    }

    public static byte[] remapBulk(byte[] data, int[] primaryMasks, int[] secondaryMasks, boolean addSkyLight) throws DataFormatException {
        return remapBulk(BlockMap.TABLE_164, data, primaryMasks, secondaryMasks, addSkyLight);
    }

    public static byte[] remapSingle(int[] table, byte[] data, int primaryMask, int secondaryMask, boolean fullChunk, boolean addSkyLight) throws DataFormatException {
        if (data.length == 0 && (primaryMask & 0xFFFF) == 0) {
            return EMPTY_STREAM.clone();
        }
        byte[] raw = inflate(data);
        int sections = Integer.bitCount(primaryMask & 0xFFFF);
        boolean changed = remapBlockArray(table, raw, 0, sections * 4096);
        return changed ? deflate(raw) : data;
    }

    public static byte[] remapBulk(int[] table, byte[] data, int[] primaryMasks, int[] secondaryMasks, boolean addSkyLight) throws DataFormatException {
        byte[] raw = inflate(data);
        int offset = 0;
        boolean changed = false;
        for (int i = 0; i < primaryMasks.length; i++) {
            int primary = Integer.bitCount(primaryMasks[i] & 0xFFFF);
            int secondary = Integer.bitCount(secondaryMasks[i] & 0xFFFF);
            if (remapBlockArray(table, raw, offset, primary * 4096)) {
                changed = true;
            }
            offset += primary * (8192 + (addSkyLight ? 2048 : 0)) + secondary * 2048 + 256;
            if (offset > raw.length) {
                throw new DataFormatException("Bulk chunk data shorter than its section masks imply");
            }
        }
        return changed ? deflate(raw) : data;
    }

    private static boolean remapBlockArray(int[] table, byte[] raw, int offset, int length) throws DataFormatException {
        if (offset + length > raw.length) {
            throw new DataFormatException("Chunk data shorter than its section mask implies");
        }
        boolean changed = false;
        int end = offset + length;
        for (int i = offset; i < end; i++) {
            int oldId = raw[i] & 0xFF;
            int newId = table[oldId];
            if (newId != oldId) {
                raw[i] = (byte) newId;
                changed = true;
            }
        }
        return changed;
    }

    public static byte[] inflate(byte[] data) throws DataFormatException {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(data);
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(256, data.length * 4));
            byte[] buffer = new byte[8192];
            while (!inflater.finished()) {
                int read = inflater.inflate(buffer);
                if (read == 0) {
                    if (inflater.needsDictionary()) {
                        throw new DataFormatException("Chunk data needs a dictionary");
                    }
                    if (inflater.needsInput()) {
                        break;
                    }
                }
                out.write(buffer, 0, read);
                if (out.size() > 0x1000000) {
                    throw new DataFormatException("Chunk data too large");
                }
            }
            return out.toByteArray();
        } finally {
            inflater.end();
        }
    }

    public static byte[] deflate(byte[] data) {
        Deflater deflater = new Deflater(4);
        try {
            deflater.setInput(data);
            deflater.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream(data.length / 2 + 64);
            byte[] buffer = new byte[8192];
            while (!deflater.finished()) {
                out.write(buffer, 0, deflater.deflate(buffer));
            }
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    public static byte[] addSkyLight(byte[] data, int[] primaryMasks, int[] secondaryMasks) throws DataFormatException {
        byte[] raw = inflate(data);
        ByteArrayOutputStream out = new ByteArrayOutputStream(raw.length + raw.length / 4);
        byte[] zeros = new byte[8192];
        int offset = 0;
        for (int i = 0; i < primaryMasks.length; i++) {
            int primary = Integer.bitCount(primaryMasks[i] & 0xFFFF);
            int blockBytes = primary * 8192;
            int secondary = Integer.bitCount(secondaryMasks[i] & 0xFFFF);
            int rest = secondary * 2048 + 256;
            if (offset + blockBytes + rest > raw.length) {
                throw new DataFormatException("Bulk chunk data shorter than its section masks imply");
            }
            out.write(raw, offset, blockBytes);
            int skyBytes = primary * 2048;
            while (skyBytes > 0) {
                int chunk = Math.min(skyBytes, zeros.length);
                out.write(zeros, 0, chunk);
                skyBytes -= chunk;
            }
            out.write(raw, offset + blockBytes, rest);
            offset += blockBytes + rest;
        }
        return deflate(out.toByteArray());
    }
}
