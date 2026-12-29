package dev.legacybridge.net;

import dev.legacybridge.api.LegacyBridgeAPI;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import java.net.SocketAddress;
import java.security.KeyPair;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.aokod.legacybridge.protocol.LegacySession;
import org.aokod.legacybridge.protocol.crypto.ServerKeys;
import org.aokod.legacybridge.protocol.flight.Takeoff;

/**
 * Netty host for the early legacy protocol chain (Alpha 1.0.15 through Beta 1.5.2, and 1.2.x-style handshakes).
 *
 * <p>Raw pre-Netty bytes arrive from the head handler. The session turns them into framed 1.7.10 packets and passes
 * those to the next inbound handler (the server's packet splitter), where ViaVersion takes over. Outbound 1.7.10
 * frames from ViaVersion pass back through the prepender and are translated to the old wire format here.</p>
 */
public final class EarlyLegacyHandler extends ChannelDuplexHandler implements LegacySession.Host {
    public static final String NAME = "legacybridge-early";

    private final Logger log;
    private final ServerKeys keys;
    private final LegacySession.Settings settings;
    private ChannelHandlerContext ctx;
    private LegacySession session;
    private ScheduledFuture<?> idle;
    private boolean registered;
    private SocketAddress registeredAddress;
    private String registeredName;
    private int registeredProtocol;

    public EarlyLegacyHandler(Logger log, KeyPair keyPair) {
        this.log = log;
        this.keys = new ServerKeys(keyPair);
        this.settings = new LegacySession.Settings(
                nonNull(ServerInfo.msgUnsupported, "Unsupported client version (protocol %protocol%)."),
                nonNull(ServerInfo.msgDisabled, "This server does not accept %version% clients."),
                nonNull(ServerInfo.earlyDefaultHost, "localhost"), 4, Takeoff.NONE, ServerInfo.debug,
                protocol -> ServerInfo.disabled.contains(protocol)
                        || protocol <= 0 && ServerInfo.disabled.contains(1));
    }

    private static String nonNull(String value, String fallback) {
        return value == null ? fallback : value;
    }

    @Override
    public void handlerAdded(ChannelHandlerContext ctx) {
        this.ctx = ctx;
        this.session = new LegacySession(this, ctx.alloc(), keys, settings, log, describe(ctx.channel().remoteAddress()));
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (!(msg instanceof ByteBuf)) {
            ctx.fireChannelRead(msg);
            return;
        }
        ByteBuf buf = (ByteBuf) msg;
        if (session == null) {
            buf.release();
            return;
        }
        session.onClientBytes(buf);
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
        if (session == null || !(msg instanceof ByteBuf)) {
            ctx.write(msg, promise);
            return;
        }
        ByteBuf buf = (ByteBuf) msg;
        final ByteBuf out;
        try {
            out = session.onProxyBytes(buf);
        } catch (Throwable t) {
            if (buf.refCnt() > 0) {
                buf.release();
            }
            promise.tryFailure(t);
            return;
        }
        if (out.isReadable()) {
            ctx.write(out, promise);
        } else {
            out.release();
            ctx.write(Unpooled.EMPTY_BUFFER, promise);
        }
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) {
        release();
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        release();
        super.channelInactive(ctx);
    }

    private void release() {
        if (idle != null) {
            idle.cancel(false);
            idle = null;
        }
        if (registered) {
            registered = false;
            LegacyBridgeAPI.unregister(registeredAddress, registeredName, registeredProtocol);
        }
        if (session != null) {
            session.release();
            session = null;
        }
    }

    // LegacySession.Host

    @Override
    public void sendToClient(ByteBuf data) {
        ctx.writeAndFlush(data);
    }

    @Override
    public void forwardToProxy(ByteBuf frames) {
        if (!registered && session != null) {
            registered = true;
            registeredAddress = ctx.channel().remoteAddress();
            registeredName = session.username();
            // -1 means "no legacy client" to LegacyBridgeAPI, so report the earliest Alpha as protocol 0.
            registeredProtocol = Math.max(0, session.protocol());
            LegacyBridgeAPI.register(registeredAddress, registeredName, registeredProtocol);
            if (session.canFallSilent()) {
                idle = ctx.executor().scheduleAtFixedRate(new Runnable() {
                    @Override
                    public void run() {
                        if (session != null) {
                            session.idle();
                        }
                    }
                }, 1L, 1L, TimeUnit.SECONDS);
            }
        }
        ctx.fireChannelRead(frames);
    }

    @Override
    public void close() {
        if (ctx == null) {
            return;
        }
        ctx.executor().execute(new Runnable() {
            @Override
            public void run() {
                ctx.writeAndFlush(Unpooled.EMPTY_BUFFER).addListener(ChannelFutureListener.CLOSE);
            }
        });
    }

    private static String describe(SocketAddress address) {
        return address == null ? "unknown address" : address.toString();
    }
}
