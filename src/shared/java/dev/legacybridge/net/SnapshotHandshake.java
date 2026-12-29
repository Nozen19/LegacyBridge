package dev.legacybridge.net;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import java.util.logging.Logger;

/**
 * First handler on a connection (before LegacyHead). For modern Netty-era snapshot handshakes, rewrites the protocol
 * number to the release protocol that {@link SnapshotMap} picks. Only the handshake is changed; the snapshot's
 * packets are left as they are. The handler removes itself after the first handshake frame has been inspected.
 */
public final class SnapshotHandshake extends ChannelDuplexHandler {
    public static final String NAME = "legacybridge-snapshots";

    private static final int MAX_FRAME_LENGTH = 1100;
    private static final int PASS_ACTION = -1;
    private static final int REWRITE = 1;
    private static final Inspection PASS = new Inspection(PASS_ACTION, -1, -1, 0, 0, 0, 0, 0);

    private final Logger log;
    private final boolean netty17;
    private final boolean modern;
    private ByteBuf pending;

    public SnapshotHandshake(Logger log, boolean netty17, boolean modern) {
        this.log = log;
        this.netty17 = netty17;
        this.modern = modern;
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (!(msg instanceof ByteBuf)) {
            remove(ctx);
            ctx.fireChannelRead(msg);
            return;
        }
        ByteBuf buf = (ByteBuf) msg;
        if (pending != null) {
            buf = Unpooled.wrappedBuffer(pending, buf);
            pending = null;
        }
        if (!buf.isReadable()) {
            buf.release();
            return;
        }
        Inspection inspected = inspect(buf);
        if (inspected == null) {
            if (buf.readableBytes() > MAX_FRAME_LENGTH + 16) {
                pass(ctx, buf);
            } else {
                pending = buf;
            }
            return;
        }
        if (inspected.action == PASS_ACTION) {
            pass(ctx, buf);
            return;
        }
        int target = inspected.target;
        int original = inspected.protocol;
        ByteBuf rewritten = rewrite(buf, inspected, target);
        buf.release();
        remove(ctx);
        log.info("[LegacyBridge] Snapshot handshake protocol " + original + " remapped to release protocol " + target
                + " from " + ctx.channel().remoteAddress() + " (best effort; snapshot packets are not translated)");
        ctx.fireChannelRead(rewritten);
    }

    private void pass(ChannelHandlerContext ctx, ByteBuf buf) {
        remove(ctx);
        ctx.fireChannelRead(buf);
    }

    private void remove(ChannelHandlerContext ctx) {
        if (ctx.pipeline().get(NAME) == this) {
            ctx.pipeline().remove(this);
        }
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) {
        if (pending != null) {
            pending.release();
            pending = null;
        }
    }

    /**
     * Returns null when more bytes are needed, a PASS result, or a REWRITE result. Never changes the buffer indexes.
     */
    private Inspection inspect(ByteBuf buf) {
        int start = buf.readerIndex();
        int end = buf.writerIndex();
        int index = start;
        int frameLength = 0;
        int shift = 0;
        int count = 0;
        while (true) {
            if (index >= end) {
                return null;
            }
            int b = buf.getUnsignedByte(index++);
            frameLength |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                break;
            }
            shift += 7;
            if (++count >= 5) {
                return PASS;
            }
        }
        if (frameLength <= 0 || frameLength > MAX_FRAME_LENGTH) {
            return PASS;
        }
        int bodyStart = index;
        if (end - bodyStart < frameLength) {
            return null;
        }
        int bodyEnd = bodyStart + frameLength;
        VarInt id = readVarInt(buf, bodyStart, bodyEnd);
        if (id == null || id.value != 0) {
            return PASS;
        }
        VarInt protocol = readVarInt(buf, id.end, bodyEnd);
        if (protocol == null || protocol.value < 0) {
            return PASS;
        }
        int target;
        if (protocol.value <= 3) {
            if (!netty17) {
                return PASS;
            }
            target = SnapshotMap.modernTarget(protocol.value);
        } else {
            if (!modern) {
                return PASS;
            }
            target = SnapshotMap.modernTarget(protocol.value);
        }
        if (target < 0) {
            return PASS;
        }
        return new Inspection(REWRITE, protocol.value, target, bodyStart, bodyEnd, id.end, protocol.end, frameLength);
    }

    private static ByteBuf rewrite(ByteBuf buf, Inspection in, int target) {
        int protocolBytes = in.protocolEnd - in.protocolStart;
        int targetBytes = varIntSize(target);
        int newBodyLength = in.frameLength - protocolBytes + targetBytes;
        ByteBuf out = buf.alloc().buffer(varIntSize(newBodyLength) + newBodyLength + (buf.writerIndex() - in.bodyEnd));
        writeVarInt(out, newBodyLength);
        out.writeBytes(buf, in.bodyStart, in.protocolStart - in.bodyStart);
        writeVarInt(out, target);
        out.writeBytes(buf, in.protocolEnd, in.bodyEnd - in.protocolEnd);
        int extra = buf.writerIndex() - in.bodyEnd;
        if (extra > 0) {
            out.writeBytes(buf, in.bodyEnd, extra);
        }
        return out;
    }

    private static VarInt readVarInt(ByteBuf buf, int index, int limit) {
        int value = 0;
        int shift = 0;
        for (int i = 0; i < 5; i++) {
            if (index >= limit) {
                return null;
            }
            int b = buf.getUnsignedByte(index++);
            value |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                return new VarInt(value, index);
            }
            shift += 7;
        }
        return null;
    }

    private static int varIntSize(int value) {
        int size = 1;
        while ((value & ~0x7F) != 0) {
            value >>>= 7;
            size++;
        }
        return size;
    }

    private static void writeVarInt(ByteBuf out, int value) {
        while ((value & ~0x7F) != 0) {
            out.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.writeByte(value);
    }

    private static final class VarInt {
        final int value;
        final int end;

        VarInt(int value, int end) {
            this.value = value;
            this.end = end;
        }
    }

    private static final class Inspection {
        final int action;
        final int protocol;
        final int target;
        final int bodyStart;
        final int bodyEnd;
        final int protocolStart;
        final int protocolEnd;
        final int frameLength;

        Inspection(int action, int protocol, int target, int bodyStart, int bodyEnd, int protocolStart, int protocolEnd,
                   int frameLength) {
            this.action = action;
            this.protocol = protocol;
            this.target = target;
            this.bodyStart = bodyStart;
            this.bodyEnd = bodyEnd;
            this.protocolStart = protocolStart;
            this.protocolEnd = protocolEnd;
            this.frameLength = frameLength;
        }
    }
}
