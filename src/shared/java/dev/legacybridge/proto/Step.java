package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;

/** One protocol conversion stage. */
public interface Step {
    boolean s2c(ByteBuf in, ByteBuf out, LegacySession session);

    boolean c2s(ByteBuf in, ByteBuf out, LegacySession session);

    default boolean hasC2s() {
        return true;
    }
}
