package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import io.netty.buffer.UnpooledByteBufAllocator;
import java.util.HashMap;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Per-connection state while a legacy client is translated into the 1.7.6 stream. */
public final class LegacySession {
    public static final int B1_6 = 13;
    public static final int B1_7_3 = 14;
    public static final int B1_8 = 17;
    public static final int V1_0 = 22;
    public static final int V1_1 = 23;
    public static final int V1_2_1 = 28;
    public static final int V1_2_5 = 29;
    public static final int V1_3_1 = 39;
    public static final int V1_4_2 = 47;
    public static final int V1_4_4 = 49;
    public static final int V1_4_6 = 51;
    public static final int V1_5_0 = 60;
    public static final int V1_5_2 = 61;
    public static final int V1_6_1 = 73;
    public static final int V1_6_2 = 74;
    public static final int V1_6_4 = 78;
    public static final int AF_2_0_BLUE = 90;
    public static final int AF_2_0_RED = 91;
    public static final int AF_2_0_PURPLE = 92;

    /** Protocol version of the modern stream that is handed to ViaVersion (Minecraft 1.7.6). */
    public static final int SERVER_PROTOCOL = 5;

    private static final int MAX_SCRATCH_CAPACITY = 1 << 20;

    public volatile State state = State.HANDSHAKE;
    public int reportedProtocol;
    public int clientProtocol;
    public String username = "";
    public String host = "";
    public int port = 25565;
    public int entityId = -1;
    public boolean initialStatusSeen;
    public final HashMap<Integer, Integer> kinds = new HashMap<Integer, Integer>();
    public int vehicleId = -1;
    public List<Step> steps;
    public Consumer<ByteBuf> toServer;
    public boolean closeAfterWrite;
    public final Logger log;
    public final boolean debug;
    public static volatile boolean onlyAprilFools;
    public volatile long contactedAt;

    /** Allocator used for temporary buffers. The network handlers set this to the channel allocator. */
    public ByteBufAllocator alloc = UnpooledByteBufAllocator.DEFAULT;

    private ByteBuf scratchA;
    private ByteBuf scratchB;
    private int limitedWarnings;

    public LegacySession(Logger logger, boolean debug) {
        this.log = logger;
        this.debug = debug;
    }

    public static int chainProtocol(int protocol) {
        if (protocol >= AF_2_0_BLUE && protocol <= AF_2_0_PURPLE) {
            return V1_5_2;
        }
        return protocol == B1_6 ? B1_7_3 : protocol;
    }

    public static boolean isSupported(int protocol) {
        if (onlyAprilFools) {
            return protocol >= AF_2_0_BLUE && protocol <= AF_2_0_PURPLE;
        }
        switch (protocol) {
            case 13:
            case 14:
            case 17:
            case 18:
            case 19:
            case 20:
            case 21:
            case 22:
            case 23:
            case 28:
            case 29:
            case 39:
            case 47:
            case 49:
            case 51:
            case 60:
            case 61:
            case 73:
            case 74:
            case 78:
            case 90:
            case 91:
            case 92:
                return true;
            default:
                return false;
        }
    }

    /**
     * Returns a cleared scratch buffer that is not {@code current}. Two buffers are kept per session so the
     * translation steps can hand packets to each other without allocating a new ByteBuf per step.
     */
    public ByteBuf nextScratch(ByteBuf current) {
        if (current == scratchA) {
            scratchB = reset(scratchB);
            return scratchB;
        }
        scratchA = reset(scratchA);
        return scratchA;
    }

    private ByteBuf reset(ByteBuf buffer) {
        if (buffer != null && buffer.refCnt() > 0) {
            if (buffer.capacity() > MAX_SCRATCH_CAPACITY) {
                buffer.release();
                buffer = null;
            } else {
                buffer.clear();
            }
        }
        return buffer != null ? buffer : alloc.buffer(512);
    }

    public void releaseScratch() {
        if (scratchA != null) {
            scratchA.release();
            scratchA = null;
        }
        if (scratchB != null) {
            scratchB.release();
            scratchB = null;
        }
    }

    public void info(String message) {
        log.log(Level.INFO, "[LegacyBridge] " + message);
    }

    public void warn(String message) {
        log.log(Level.WARNING, "[LegacyBridge] " + message);
    }

    public void warnLimited(String message) {
        limitedWarnings++;
        if (limitedWarnings <= 3) {
            warn(message);
        } else if (limitedWarnings == 4) {
            warn("(further chunk problems for this player are only shown with debug: true)");
        } else {
            debug(message);
        }
    }

    public void debug(String message) {
        if (debug) {
            log.log(Level.INFO, "[LegacyBridge] " + message);
        }
    }

    public enum State {
        HANDSHAKE,
        LOGIN,
        PLAY
    }
}
