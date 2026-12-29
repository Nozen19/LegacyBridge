package dev.legacybridge.net;

import dev.legacybridge.proto.LegacySession;
import dev.legacybridge.proto.Wire;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

/**
 * Replaces the length-prefix prepender. Receives 1.7.6 packets from the ViaVersion pipeline and writes the legacy
 * protocol packets that the client understands. Also runs its own encryption handshake for offline-mode logins.
 */
public final class LegacyEncoder extends ChannelOutboundHandlerAdapter {
    private final LegacySession session;
    private final LegacyHead head;
    private final KeyPair keys;
    private LegacyDecoder decoder;
    private ChannelHandlerContext ctx;
    private boolean serverEncrypts;
    private boolean ownCrypto;
    private boolean waiting;
    private byte[] verifyToken;
    private Cfb8 cipher;
    private final List<Object[]> queue = new ArrayList<Object[]>();
    private final int[] recent = new int[32];
    private int recentCount;
    private final byte[][] preview = new byte[6][];
    private final int[] previewLength = new int[6];
    private int previewCount;

    public LegacyEncoder(LegacySession session, LegacyHead head, KeyPair keys) {
        this.session = session;
        this.head = head;
        this.keys = keys;
        for (int i = 0; i < preview.length; i++) {
            preview[i] = new byte[40];
        }
    }

    void setDecoder(LegacyDecoder decoder) {
        this.decoder = decoder;
    }

    String recentSent() {
        StringBuilder sb = new StringBuilder();
        int count = Math.min(recentCount, recent.length);
        for (int i = recentCount - count; i < recentCount; i++) {
            int value = recent[i % recent.length];
            sb.append(" 0x").append(Integer.toHexString(value >> 8)).append('>').append(Integer.toHexString(value & 0xFF));
        }
        return sb.toString();
    }

    String recentBytes() {
        StringBuilder sb = new StringBuilder();
        int count = Math.min(previewCount, preview.length);
        for (int i = previewCount - count; i < previewCount; i++) {
            int slot = i % preview.length;
            sb.append("\n    ");
            for (int j = 0; j < previewLength[slot]; j++) {
                sb.append(String.format("%02x", preview[slot][j] & 0xFF));
            }
        }
        return sb.toString();
    }

    boolean ownCrypto() {
        return ownCrypto;
    }

    byte[] verifyToken() {
        return verifyToken;
    }

    @Override
    public void handlerAdded(ChannelHandlerContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
        if (!(msg instanceof ByteBuf)) {
            ctx.write(msg, promise);
            return;
        }
        ByteBuf in = (ByteBuf) msg;
        if (waiting) {
            queue.add(new Object[]{msg, promise});
            return;
        }
        LegacySession.State state = session.state;
        if (state == LegacySession.State.LOGIN && session.clientProtocol <= 29 && Wire.peekVarInt(in) == 1) {
            in.release();
            promise.setSuccess();
            head.kickRaw(ServerInfo.text(ServerInfo.msgOnlineMode, session.clientProtocol));
            return;
        }
        ByteBuf out = ctx.alloc().buffer();
        int id = -1;
        boolean translated = false;
        try {
            id = Wire.peekVarInt(in);
            translated = Translators.s2c(session, in, out);
            if (translated && out.isReadable()) {
                recent[recentCount++ % recent.length] = id << 8 | out.getUnsignedByte(out.readerIndex());
                int slot = previewCount++ % preview.length;
                int length = Math.min(40, out.readableBytes());
                out.getBytes(out.readerIndex(), preview[slot], 0, length);
                previewLength[slot] = length;
            }
            if (ServerInfo.trace) {
                session.debug("S->C 1.7 0x" + Integer.toHexString(id)
                        + (translated && out.isReadable()
                                ? " -> legacy 0x" + Integer.toHexString(out.getUnsignedByte(out.readerIndex())) + " (" + out.readableBytes() + " bytes)"
                                : " dropped"));
            }
        } catch (RuntimeException e) {
            session.warn("Could not translate server packet 0x" + Integer.toHexString(id) + " for " + session.username + ": " + e);
            if (session.debug) {
                e.printStackTrace();
            }
        } finally {
            in.release();
        }
        boolean startCrypto = state == LegacySession.State.LOGIN && id == 2 && !serverEncrypts && session.clientProtocol > 29;
        if (state == LegacySession.State.LOGIN && id == 1) {
            serverEncrypts = true;
        }
        if (translated && out.isReadable()) {
            if (cipher != null) {
                cipher.apply(out);
            }
            if (session.closeAfterWrite) {
                if (promise == ctx.voidPromise()) {
                    ctx.writeAndFlush(out).addListener(ChannelFutureListener.CLOSE);
                } else {
                    ctx.writeAndFlush(out, promise).addListener(ChannelFutureListener.CLOSE);
                }
            } else {
                ctx.write(out, promise);
            }
        } else {
            out.release();
            promise.setSuccess();
        }
        if (startCrypto) {
            startOwnCrypto();
        }
        if (state == LegacySession.State.LOGIN && session.state == LegacySession.State.PLAY && decoder != null) {
            decoder.resume();
        }
    }

    private void startOwnCrypto() {
        ownCrypto = true;
        waiting = true;
        verifyToken = new byte[4];
        new SecureRandom().nextBytes(verifyToken);
        ByteBuf packet = Unpooled.buffer();
        packet.writeByte(253);
        Wire.writeStr16(packet, "-");
        Wire.writeShortBytes(packet, keys.getPublic().getEncoded());
        Wire.writeShortBytes(packet, verifyToken);
        head.writeRaw(packet);
        session.debug("offline backend: running own key exchange");
    }

    void cryptoReady(byte[] secret) {
        cipher = new Cfb8(secret, true);
        waiting = false;
        List<Object[]> pending = new ArrayList<Object[]>(queue);
        queue.clear();
        for (Object[] entry : pending) {
            write(ctx, entry[0], (ChannelPromise) entry[1]);
        }
        ctx.flush();
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) {
        for (Object[] entry : queue) {
            ((ByteBuf) entry[0]).release();
        }
        queue.clear();
    }
}
