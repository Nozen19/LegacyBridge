package dev.legacybridge.net;

import dev.legacybridge.proto.LegacySession;
import dev.legacybridge.proto.Wire;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

/**
 * First handler in every connection pipeline. It peeks at the first bytes to tell legacy clients, legacy pings and
 * normal handshakes apart, and installs the legacy codecs when needed.
 */
public final class LegacyHead extends ChannelDuplexHandler {
    public static final String NAME = "legacybridge-head";
    private static final AtomicInteger UNUSUAL_COUNT = new AtomicInteger();

    private final Logger log;
    private final KeyPair keys;
    private ChannelHandlerContext ctx;
    private ByteBuf pending;
    private boolean decided;
    private boolean forwardedPing;
    private boolean pingReplied;
    private byte[] pingRequest;
    private boolean unusualLogged;

    public LegacyHead(Logger log, KeyPair keys) {
        this.log = log;
        this.keys = keys;
    }

    @Override
    public void handlerAdded(ChannelHandlerContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (decided || !(msg instanceof ByteBuf)) {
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
        int first = buf.getUnsignedByte(buf.readerIndex());
        if (first == 254 && ServerInfo.pingEnabled) {
            decided = true;
            if (ServerInfo.pingViaServer && serverPingHandler(ctx.pipeline())) {
                forwardedPing = true;
                int length = Math.min(buf.readableBytes(), 64);
                pingRequest = new byte[length];
                buf.getBytes(buf.readerIndex(), pingRequest);
                ctx.executor().schedule(new Runnable() {
                    @Override
                    public void run() {
                        pingFallback(ctx);
                    }
                }, 1500L, TimeUnit.MILLISECONDS);
                ctx.fireChannelRead(buf);
            } else {
                answerPing(ctx, buf);
            }
            return;
        }
        if (first == 1 && !LegacySession.onlyAprilFools) {
            decided = true;
            installEarly(ctx, buf);
            return;
        }
        if (first != 2) {
            decided = true;
            logUnusualStart(ctx, buf, first);
            ctx.pipeline().remove(this);
            ctx.fireChannelRead(buf);
            return;
        }
        if (buf.readableBytes() < 2) {
            pending = buf;
            return;
        }
        int protocol = buf.getUnsignedByte(buf.readerIndex() + 1);
        if (protocol == 0 && buf.readableBytes() < 3) {
            pending = buf;
            return;
        }
        decided = true;
        boolean oldStyle = protocol == 0 && buf.readableBytes() >= 3 && buf.getUnsignedByte(buf.readerIndex() + 2) > 0;
        // Alpha 1.0.17 through Beta 1.5.2 (1-11) and Beta 1.6 through 1.0/1.1 (13-23) use the early chain.
        // Protocol 12 (Beta 1.6 Test Build 3) is not supported; protocols 28+ stay on the existing chain.
        if (!LegacySession.onlyAprilFools
                && (oldStyle || protocol >= 1 && protocol <= 23 && protocol != 12)) {
            installEarly(ctx, buf);
            return;
        }
        if (!LegacySession.onlyAprilFools && ServerInfo.snapshotMapPre17) {
            int target = SnapshotMap.legacyTarget(protocol);
            if (target >= 0) {
                buf.setByte(buf.readerIndex() + 1, target);
                log.info("[LegacyBridge] Snapshot handshake protocol " + protocol + " remapped to release protocol " + target
                        + " from " + ctx.channel().remoteAddress() + " (best effort; snapshot packets are not translated)");
                protocol = target;
            }
        }
        boolean handle = LegacySession.onlyAprilFools
                ? !oldStyle && LegacySession.isSupported(protocol)
                : oldStyle || protocol >= 28 && protocol <= 92;
        if (handle) {
            LegacySession session = new LegacySession(log, ServerInfo.debug);
            LegacyEncoder encoder = new LegacyEncoder(session, this, keys);
            LegacyDecoder decoder = new LegacyDecoder(session, this, encoder, keys);
            try {
                ChannelPipeline pipeline = ctx.pipeline();
                pipeline.replace(find(pipeline, "splitter", "Varint21FrameDecoder", "PacketSplitter"), "splitter", decoder);
                pipeline.replace(find(pipeline, "prepender", "Varint21LengthFieldPrepender", "PacketPrepender"), "prepender", encoder);
            } catch (RuntimeException e) {
                log.severe("[LegacyBridge] Could not install legacy codecs; pipeline is " + ctx.pipeline().names() + " (" + e + ")");
                buf.release();
                ctx.close();
                return;
            }
            log.info("[LegacyBridge] Legacy client connecting from " + ctx.channel().remoteAddress()
                    + " (protocol " + (oldStyle ? "1.2.x" : String.valueOf(protocol)) + ")");
            ctx.fireChannelRead(buf);
        } else {
            ctx.pipeline().remove(this);
            ctx.fireChannelRead(buf);
        }
    }

    private void installEarly(ChannelHandlerContext ctx, ByteBuf buf) {
        try {
            ctx.pipeline().replace(this, EarlyLegacyHandler.NAME, new EarlyLegacyHandler(log, keys));
        } catch (RuntimeException e) {
            log.severe("[LegacyBridge] Could not install the early legacy handler; pipeline is " + ctx.pipeline().names()
                    + " (" + e + ")");
            buf.release();
            ctx.close();
            return;
        }
        log.info("[LegacyBridge] Early legacy client connecting from " + ctx.channel().remoteAddress());
        ctx.fireChannelRead(buf);
    }

    private static String find(ChannelPipeline pipeline, String preferred, String... classNames) {
        if (pipeline.get(preferred) != null) {
            return preferred;
        }
        for (Map.Entry<String, ChannelHandler> entry : pipeline) {
            String simpleName = entry.getValue().getClass().getSimpleName();
            for (String className : classNames) {
                if (simpleName.equals(className)) {
                    return entry.getKey();
                }
            }
        }
        throw new IllegalStateException("No '" + preferred + "' handler in pipeline");
    }

    public void writeRaw(ByteBuf buf) {
        ctx.writeAndFlush(buf);
    }

    public void kickRaw(String message) {
        ByteBuf buf = Unpooled.buffer();
        buf.writeByte(255);
        Wire.writeStr16(buf, message);
        ctx.writeAndFlush(buf).addListener(ChannelFutureListener.CLOSE);
    }

    static boolean serverPingHandler(ChannelPipeline pipeline) {
        if (pipeline.get("legacy_ping") != null || pipeline.get("legacy_query") != null) {
            return true;
        }
        for (Map.Entry<String, ChannelHandler> entry : pipeline) {
            String simpleName = entry.getValue().getClass().getSimpleName();
            if (simpleName.equals("LegacyQueryHandler") || simpleName.equals("LegacyPingHandler")) {
                return true;
            }
        }
        return false;
    }

    private void pingFallback(ChannelHandlerContext ctx) {
        if (!pingReplied && ctx.channel().isActive()) {
            pingReplied = true;
            log.info("[LegacyBridge] The server did not answer a legacy ping in time; answering it directly.");
            answerPing(ctx, Unpooled.wrappedBuffer(pingRequest));
        }
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        if (forwardedPing && !pingReplied && msg instanceof ByteBuf) {
            ByteBuf buf = (ByteBuf) msg;
            if (buf.isReadable() && buf.getUnsignedByte(buf.readerIndex()) == 255) {
                pingReplied = true;
                try {
                    ByteBuf rewritten = rewritePing(buf);
                    buf.release();
                    msg = rewritten;
                } catch (RuntimeException e) {
                    log.warning("[LegacyBridge] Could not adjust the server's legacy ping reply (" + e + "); sending it unchanged.");
                }
            }
        }
        super.write(ctx, msg, promise);
    }

    static Object[] pingVersion(byte[] request, int length) {
        int protocol = ServerInfo.pingLegacyProtocol;
        String version = ServerInfo.pingLegacyVersion;
        if (length > 29 && (request[2] & 0xFF) == 250) {
            int clientProtocol = request[29] & 0xFF;
            if (LegacySession.isSupported(clientProtocol)) {
                protocol = clientProtocol;
                version = clientProtocol >= 73 ? "1.6.4" : version;
            } else {
                protocol = ServerInfo.pingProtocol;
                version = ServerInfo.pingVersion;
            }
        }
        return new Object[]{protocol, version};
    }

    static String oneLinePlain(String text) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00a7') {
                i++;
                continue;
            }
            if (c == '\n' || c == '\r') {
                sb.append(' ');
            } else if (c != '\u0000') {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    static String oneLine(String text) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r') {
                sb.append(' ');
            } else if (c != '\u0000') {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private ByteBuf rewritePing(ByteBuf buf) {
        int chars = buf.getUnsignedShort(buf.readerIndex() + 1);
        String response = buf.toString(buf.readerIndex() + 3, chars * 2, StandardCharsets.UTF_16BE);
        String rewritten;
        if (response.startsWith("\u00a71\u0000")) {
            String[] parts = response.split("\u0000", -1);
            if (parts.length < 6) {
                throw new IllegalStateException("unexpected ping reply");
            }
            Object[] version = pingVersion(pingRequest, pingRequest.length);
            rewritten = "\u00a71\u0000" + version[0] + "\u0000" + version[1] + "\u0000"
                    + oneLine(parts[3]) + "\u0000" + parts[4] + "\u0000" + parts[5];
        } else {
            int last = response.lastIndexOf(167);
            int secondLast = last <= 0 ? -1 : response.lastIndexOf(167, last - 1);
            if (secondLast < 0) {
                throw new IllegalStateException("unexpected ping reply");
            }
            rewritten = oneLinePlain(response.substring(0, secondLast)) + response.substring(secondLast);
        }
        return frame(rewritten);
    }

    private static ByteBuf frame(String text) {
        ByteBuf buf = Unpooled.buffer();
        buf.writeByte(255);
        buf.writeShort(text.length());
        buf.writeBytes(text.getBytes(StandardCharsets.UTF_16BE));
        return buf;
    }

    private void logUnusualStart(ChannelHandlerContext ctx, ByteBuf buf, int first) {
        boolean knownPrefix = first >= 128 || buf.readableBytes() >= 2 && buf.getUnsignedByte(buf.readerIndex() + 1) == 0;
        if (first != 0 && first != 1 && !knownPrefix && !unusualLogged) {
            int count = UNUSUAL_COUNT.incrementAndGet();
            if (count <= 25) {
                unusualLogged = true;
                StringBuilder sb = new StringBuilder();
                int length = Math.min(24, buf.readableBytes());
                for (int i = 0; i < length; i++) {
                    sb.append(String.format("%02x ", buf.getUnsignedByte(buf.readerIndex() + i)));
                }
                log.info("[LegacyBridge] Connection from " + ctx.channel().remoteAddress()
                        + " does not start like a Minecraft handshake or a legacy client; first bytes: " + sb.toString().trim());
            }
        }
    }

    private void answerPing(ChannelHandlerContext ctx, ByteBuf buf) {
        boolean modernPing = buf.readableBytes() > 1;
        byte[] request = new byte[Math.min(buf.readableBytes(), 64)];
        buf.getBytes(buf.readerIndex(), request);
        Object[] version = pingVersion(request, buf.readableBytes());
        buf.release();
        String motd = ServerInfo.motd == null ? "" : ServerInfo.motd;
        String response = modernPing
                ? "\u00a71\u0000" + version[0] + "\u0000" + version[1] + "\u0000" + oneLine(motd)
                        + "\u0000" + ServerInfo.online + "\u0000" + ServerInfo.max
                : oneLinePlain(motd) + "\u00a7" + ServerInfo.online + "\u00a7" + ServerInfo.max;
        ctx.writeAndFlush(frame(response)).addListener(ChannelFutureListener.CLOSE);
    }
}
