package dev.legacybridge.net;

import dev.legacybridge.api.LegacyBridgeAPI;
import dev.legacybridge.proto.LegacySession;
import dev.legacybridge.proto.Translator164;
import dev.legacybridge.proto.Wire;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import java.io.IOException;
import java.net.SocketAddress;
import java.nio.channels.ClosedChannelException;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import javax.crypto.Cipher;

/**
 * Replaces the packet splitter. Reads the unframed byte stream of a pre-Netty client, handles its login handshake,
 * and turns every packet into the 1.7.6 framed packet that ViaVersion expects.
 */
public final class LegacyDecoder extends ChannelInboundHandlerAdapter {
    private static final int MAX_BUFFER = 0x400000;

    private final LegacySession session;
    private final LegacyHead head;
    private final LegacyEncoder encoder;
    private final KeyPair keys;
    private ChannelHandlerContext ctx;
    private ByteBuf cum;
    private Cfb8 cipher;
    private boolean keyDone;
    private boolean oldLoginSeen;
    private boolean handshakeNameBad;
    private String handshakeRaw = "";
    private boolean errorLogged;
    private String deferredHost = "localhost";
    private int deferredPort = 25565;
    private boolean stopped;
    private final byte[] history = new byte[96];
    private int historyLen;
    private final int[] recentIds = new int[12];
    private int recentCount;
    private SocketAddress registered;

    public LegacyDecoder(LegacySession session, LegacyHead head, LegacyEncoder encoder, KeyPair keys) {
        this.session = session;
        this.head = head;
        this.encoder = encoder;
        this.keys = keys;
        encoder.setDecoder(this);
    }

    @Override
    public void handlerAdded(ChannelHandlerContext ctx) {
        this.ctx = ctx;
        session.alloc = ctx.alloc();
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (!(msg instanceof ByteBuf)) {
            ctx.fireChannelRead(msg);
            return;
        }
        ByteBuf buf = (ByteBuf) msg;
        try {
            if (stopped) {
                return;
            }
            if (cipher != null) {
                cipher.apply(buf);
            }
            remember(buf);
            if (cum == null) {
                cum = ctx.alloc().buffer();
            }
            cum.writeBytes(buf);
        } finally {
            buf.release();
        }
        if (cum.readableBytes() > MAX_BUFFER) {
            session.warn("Client sent too much unparsable data, closing");
            stop();
        } else {
            drain();
        }
    }

    void resume() {
        if (ctx != null && cum != null && cum.isReadable()) {
            ctx.executor().execute(new Runnable() {
                @Override
                public void run() {
                    drain();
                }
            });
        }
    }

    private void enableCipher(byte[] secret) {
        cipher = new Cfb8(secret, false);
    }

    private void unregister() {
        if (registered != null) {
            LegacyBridgeAPI.unregister(registered, session.username, session.reportedProtocol != 0 ? session.reportedProtocol : session.clientProtocol);
            registered = null;
        }
    }

    private void stop() {
        stopped = true;
        unregister();
        session.releaseScratch();
        if (cum != null) {
            cum.release();
            cum = null;
        }
        ctx.close();
    }

    private void drain() {
        if (stopped || cum == null) {
            return;
        }
        int start = 0;
        try {
            while (!stopped && cum != null && cum.isReadable()) {
                start = cum.readerIndex();
                boolean progress;
                try {
                    progress = step(start);
                } catch (IndexOutOfBoundsException incomplete) {
                    cum.readerIndex(start);
                    break;
                }
                if (!progress) {
                    cum.readerIndex(start);
                    break;
                }
            }
        } catch (Translator164.UnknownPacket unknown) {
            session.warn("Client " + session.username + " sent " + unknown.getMessage() + " (protocol " + session.clientProtocol + "); that packet is not mapped yet so the connection was closed. " + dump(start));
            stop();
            return;
        } catch (RuntimeException e) {
            session.warn("Failed to read packet from " + session.username + ": " + e + ". " + dump(start));
            if (session.debug) {
                e.printStackTrace();
            }
            stop();
            return;
        }
        if (cum != null) {
            cum.discardReadBytes();
        }
    }

    private boolean step(int start) {
        if (session.state == LegacySession.State.HANDSHAKE) {
            handshake();
            return true;
        }
        if (session.state != LegacySession.State.PLAY && cum.getUnsignedByte(start) == 0) {
            int length = session.clientProtocol <= 14 ? 1 : 5;
            if (cum.readableBytes() < length) {
                return false;
            }
            cum.skipBytes(length);
            session.debug("dropped a keep-alive the client sent before the login finished");
            return true;
        }
        if (!keyDone) {
            keyResponse();
            return true;
        }
        if (session.clientProtocol <= 29 && !oldLoginSeen) {
            int id = cum.readUnsignedByte();
            if (id != 1) {
                throw new IllegalStateException("Expected login, got 0x" + Integer.toHexString(id));
            }
            int protocol = cum.readInt();
            String name = Wire.readStr16(cum);
            if (ServerInfo.disabled.contains(protocol) && LegacySession.isSupported(protocol)) {
                oldLoginSeen = true;
                head.kickRaw(ServerInfo.text(ServerInfo.msgDisabled, protocol));
                stopped = true;
                return true;
            }
            if (LegacySession.isSupported(protocol) && protocol <= 29) {
                if (protocol <= 23) {
                    cum.skipBytes(8);
                    if (protocol == 14 || protocol == 13) {
                        cum.skipBytes(1);
                    } else {
                        if (protocol == 23) {
                            Wire.skipStr16(cum);
                        }
                        cum.skipBytes(8);
                    }
                } else {
                    Wire.skipStr16(cum);
                    cum.skipBytes(11);
                }
                oldLoginSeen = true;
                String chosen = chooseOldName(name);
                if (chosen == null) {
                    return true;
                }
                session.username = chosen;
                session.reportedProtocol = protocol;
                session.clientProtocol = LegacySession.chainProtocol(protocol);
                final LegacySession target = session;
                session.toServer = new java.util.function.Consumer<ByteBuf>() {
                    @Override
                    public void accept(ByteBuf packet) {
                        ctx.fireChannelRead(packet);
                    }
                };
                contactBackend(protocol, session.username, deferredHost, deferredPort);
                return true;
            }
            oldLoginSeen = true;
            head.kickRaw(ServerInfo.text(ServerInfo.msgUnsupported, protocol));
            stopped = true;
            return true;
        }
        if (session.state == LegacySession.State.LOGIN) {
            return false;
        }
        ByteBuf out = ctx.alloc().buffer();
        boolean ok = false;
        int id = cum.getUnsignedByte(cum.readerIndex());
        try {
            ok = Translators.c2sPlay(session, cum, out);
            if (ServerInfo.trace) {
                session.debug("C->S legacy 0x" + Integer.toHexString(id)
                        + (ok && out.isReadable() ? " -> 1.7 " + out.readableBytes() + " bytes" : " dropped"));
            }
        } finally {
            if (!ok || !out.isReadable()) {
                out.release();
            }
        }
        recentIds[recentCount++ % recentIds.length] = id;
        if (ok && out.isReadable()) {
            ctx.fireChannelRead(out);
        }
        if (session.closeAfterWrite) {
            stop();
        }
        return true;
    }

    private void remember(ByteBuf buf) {
        int length = buf.readableBytes();
        if (length >= history.length) {
            buf.getBytes(buf.writerIndex() - history.length, history);
            historyLen = history.length;
        } else {
            System.arraycopy(history, length, history, 0, history.length - length);
            buf.getBytes(buf.readerIndex(), history, history.length - length, length);
            historyLen = Math.min(history.length, historyLen + length);
        }
    }

    private String recentReceived() {
        StringBuilder sb = new StringBuilder();
        int count = Math.min(recentCount, recentIds.length);
        for (int i = recentCount - count; i < recentCount; i++) {
            sb.append(" 0x").append(Integer.toHexString(recentIds[i % recentIds.length]));
        }
        return sb.length() == 0 ? " none" : sb.toString();
    }

    private String dump(int start) {
        StringBuilder sb = new StringBuilder();
        sb.append("recent packet ids:");
        int count = Math.min(recentCount, recentIds.length);
        for (int i = recentCount - count; i < recentCount; i++) {
            sb.append(" 0x").append(Integer.toHexString(recentIds[i % recentIds.length]));
        }
        sb.append("; last bytes received (decrypted):");
        int offset = cum == null ? -1 : cum.writerIndex() - start;
        for (int i = history.length - historyLen; i < history.length; i++) {
            if (history.length - i == offset) {
                sb.append(" [");
            } else {
                sb.append(' ');
            }
            sb.append(String.format("%02x", history[i] & 0xFF));
        }
        return sb.toString();
    }

    private void handshake() {
        int id = cum.readUnsignedByte();
        if (id != 2) {
            throw new IllegalStateException("Expected handshake, got 0x" + Integer.toHexString(id));
        }
        boolean oldStyle = false;
        int protocol;
        int port;
        String host;
        String name;
        if (cum.getUnsignedByte(cum.readerIndex()) == 0) {
            oldStyle = true;
            String data = Wire.readStr16(cum);
            int semicolon = data.indexOf(';');
            String hostPort = semicolon < 0 ? "" : data.substring(semicolon + 1);
            int colon = hostPort.lastIndexOf(':');
            name = semicolon < 0 ? data : data.substring(0, semicolon);
            host = colon < 0 ? hostPort : hostPort.substring(0, colon);
            int parsedPort = 25565;
            if (colon >= 0) {
                try {
                    parsedPort = Integer.parseInt(hostPort.substring(colon + 1).trim());
                } catch (NumberFormatException ignored) {
                }
            }
            port = parsedPort;
            protocol = 29;
        } else {
            protocol = cum.readUnsignedByte();
            name = Wire.readStr16(cum);
            host = Wire.readStr16(cum);
            port = cum.readInt();
        }
        String problem = invalidName(name);
        if (problem != null && oldStyle) {
            handshakeNameBad = true;
            handshakeRaw = name;
            session.info("The handshake name has " + problem + " (bytes: " + dump(0) + "); the login packet will be used instead");
            String cleaned = clean(name);
            name = cleaned.isEmpty() ? "unknown" : cleaned;
            problem = null;
        } else if (problem != null) {
            String accepted = acceptName(name, "the handshake");
            if (accepted == null) {
                return;
            }
            name = accepted;
            problem = null;
        }
        if (problem != null) {
            stopped = true;
            return;
        }
        session.reportedProtocol = protocol;
        session.clientProtocol = LegacySession.chainProtocol(protocol);
        session.username = name;
        session.host = host;
        session.port = port;
        if (protocol == 29 && oldStyle) {
            keyDone = true;
            head.writeRaw(plainHandshakeReply());
            session.state = LegacySession.State.LOGIN;
            session.info(name + " sent a 1.2.x-style handshake; answered it and waiting for the client's login packet");
            final String stalledName = name;
            ctx.executor().schedule(new Runnable() {
                @Override
                public void run() {
                    if (!stopped && !oldLoginSeen) {
                        session.warn(stalledName + " did not send a login packet within " + ServerInfo.stallWarnSeconds + " s after the handshake was answered (the client is waiting for something else; last bytes: " + dump(0) + ")");
                    }
                }
            }, ServerInfo.stallWarnSeconds, TimeUnit.SECONDS);
            deferredHost = host.isEmpty() ? "localhost" : host;
            deferredPort = port;
            session.host = deferredHost;
        } else if (!LegacySession.isSupported(protocol)) {
            head.kickRaw(ServerInfo.text(ServerInfo.msgUnsupported, protocol));
            stopped = true;
        } else if (ServerInfo.disabled.contains(protocol)) {
            head.kickRaw(ServerInfo.text(ServerInfo.msgDisabled, protocol));
            stopped = true;
        } else {
            session.state = LegacySession.State.LOGIN;
            contactBackend(protocol, name, host, port);
        }
    }

    private String chooseOldName(String name) {
        if (invalidName(name) == null) {
            if (!name.equals(session.username) && !handshakeNameBad) {
                session.info("Handshake name '" + session.username + "' differs from the login name '" + name + "'; using the login name");
            }
            return name;
        }
        if (!handshakeNameBad) {
            return session.username;
        }
        return acceptName(name, "the login packet");
    }

    private String acceptName(String name, String source) {
        String problem = invalidName(name);
        if (problem == null) {
            return name;
        }
        String cleaned = ServerInfo.stripInvalidNameCharacters ? clean(name) : "";
        if (cleaned.isEmpty() && ServerInfo.stripInvalidNameCharacters && !handshakeRaw.isEmpty()) {
            cleaned = clean(handshakeRaw);
        }
        if (!cleaned.isEmpty()) {
            session.info("Username from " + source + " is not valid (" + problem + "); using '" + cleaned + "' (names.strip-invalid-characters)");
            return cleaned;
        }
        session.warn("Refusing a legacy client whose username is not valid on this server: " + problem + "; bytes: " + dump(0));
        head.kickRaw("Invalid username: " + problem);
        stopped = true;
        return null;
    }

    static String clean(String name) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < name.length() && sb.length() < 16; i++) {
            char c = name.charAt(i);
            if (c > ' ' && c < '\u007f') {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    static String invalidName(String name) {
        if (name.isEmpty()) {
            return "it is empty";
        }
        if (name.length() > 16) {
            return "it is " + name.length() + " characters long (the limit is 16)";
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c <= ' ' || c >= '\u007f') {
                return "character U+" + String.format("%04X", (int) c) + " at position " + (i + 1) + " of " + name.length();
            }
        }
        return null;
    }

    private void contactBackend(final int protocol, final String name, String host, int port) {
        session.debug("handshake from " + name + " protocol " + protocol);
        session.contactedAt = System.nanoTime();
        if (ServerInfo.logConnections) {
            session.info(name + " connected with a legacy client (protocol " + protocol + ", " + LegacyBridgeAPI.getVersionName(protocol) + ") from " + ctx.channel().remoteAddress());
        }
        ctx.executor().schedule(new Runnable() {
            @Override
            public void run() {
                if (!stopped && session.state == LegacySession.State.LOGIN) {
                    String sent = encoder.recentSent();
                    session.warn(name + " (protocol " + protocol + ") has waited " + ServerInfo.stallWarnSeconds + " s for the server to accept the login and nothing came back. Check that ViaVersion, ViaBackwards and ViaRewind are installed and enabled, and look above this line for their errors. Packets sent to the client so far (server id>client id):" + (sent.isEmpty() ? " none (the server has not sent anything back)" : sent));
                }
            }
        }, ServerInfo.stallWarnSeconds, TimeUnit.SECONDS);
        registered = ctx.channel().remoteAddress();
        LegacyBridgeAPI.register(registered, name, protocol);
        ByteBuf handshake = ctx.alloc().buffer();
        Wire.writeVarInt(handshake, 0);
        Wire.writeVarInt(handshake, LegacySession.SERVER_PROTOCOL);
        Wire.writeStr8(handshake, host);
        handshake.writeShort(port);
        Wire.writeVarInt(handshake, 2);
        ByteBuf login = ctx.alloc().buffer();
        Wire.writeVarInt(login, 0);
        Wire.writeStr8(login, name);
        ctx.fireChannelRead(handshake);
        ctx.fireChannelRead(login);
    }

    private void keyResponse() {
        int id = cum.readUnsignedByte();
        if (id != 252) {
            throw new IllegalStateException("Expected encryption response, got 0x" + Integer.toHexString(id));
        }
        byte[] secret = Wire.readShortBytes(cum);
        byte[] token = Wire.readShortBytes(cum);
        keyDone = true;
        if (!encoder.ownCrypto()) {
            head.writeRaw(plaintextKeyReply());
            ByteBuf packet = ctx.alloc().buffer();
            Wire.writeVarInt(packet, 1);
            Wire.writeShortBytes(packet, secret);
            Wire.writeShortBytes(packet, token);
            ctx.fireChannelRead(packet);
        } else {
            try {
                Cipher rsa = Cipher.getInstance("RSA/ECB/PKCS1Padding");
                rsa.init(Cipher.DECRYPT_MODE, keys.getPrivate());
                byte[] decryptedSecret = rsa.doFinal(secret);
                byte[] decryptedToken = rsa.doFinal(token);
                if (!Arrays.equals(decryptedToken, encoder.verifyToken()) || decryptedSecret.length != 16) {
                    head.kickRaw("Bad encryption response");
                    stopped = true;
                    return;
                }
                head.writeRaw(plaintextKeyReply());
                enableCipher(decryptedSecret);
                encoder.cryptoReady(decryptedSecret);
            } catch (GeneralSecurityException e) {
                head.kickRaw("Encryption failed");
                stopped = true;
            }
        }
    }

    private static ByteBuf plainHandshakeReply() {
        ByteBuf buf = Unpooled.buffer();
        buf.writeByte(2);
        Wire.writeStr16(buf, "-");
        return buf;
    }

    private static ByteBuf plaintextKeyReply() {
        ByteBuf buf = Unpooled.buffer(5);
        buf.writeByte(252);
        buf.writeShort(0);
        buf.writeShort(0);
        return buf;
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        if (session.contactedAt != 0L) {
            long seconds = (System.nanoTime() - session.contactedAt) / 1000000000L;
            if (session.state != LegacySession.State.PLAY || seconds < 30L) {
                int reported = session.reportedProtocol != 0 ? session.reportedProtocol : session.clientProtocol;
                session.warn(session.username + " (protocol " + reported + ") disconnected after " + seconds + " s"
                        + (session.state != LegacySession.State.PLAY ? " without finishing the login" : "")
                        + "; last packets sent (server id>client id):" + encoder.recentSent()
                        + "\n  last packets received from the client (client ids):" + recentReceived()
                        + "\n  start of the last packets sent (hex):" + encoder.recentBytes());
            } else if (session.debug) {
                session.debug(session.username + " left; last packets sent (server id>client id):" + encoder.recentSent());
            }
        }
        stopped = true;
        unregister();
        session.releaseScratch();
        if (cum != null) {
            cum.release();
            cum = null;
        }
        ctx.fireChannelInactive();
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        if (isViaCancel(cause)) {
            session.debug("Packet cancelled by ViaVersion for " + session.username);
            return;
        }
        if (stopped || cause instanceof ClosedChannelException) {
            return;
        }
        if (cause instanceof IOException) {
            session.debug("Connection problem for " + session.username + ": " + cause);
        } else if (!errorLogged) {
            errorLogged = true;
            session.warn("Connection error for " + session.username + " (protocol " + session.clientProtocol + ", state " + session.state + "): " + cause
                    + "\n  Cause chain: " + causeChain(cause) + "\n  " + dump(0));
            if (compressionProblem(cause)) {
                session.warn(ServerInfo.COMPRESSION_HELP);
            }
            if (session.debug) {
                cause.printStackTrace();
            }
        }
        stopped = true;
        if (!(cause instanceof IOException) && ctx.channel().isActive()) {
            if (compressionProblem(cause)) {
                head.kickRaw("Server setup problem: old clients need network-compression-threshold=-1 on 26.4+ (see the server log)");
                return;
            }
            String message = String.valueOf(rootCause(cause).getMessage());
            head.kickRaw("LegacyBridge error: " + (message.length() > 80 ? message.substring(0, 80) : message) + " (see the server log)");
        } else {
            ctx.close();
        }
    }

    static String causeChain(Throwable throwable) {
        StringBuilder sb = new StringBuilder();
        for (int depth = 0; throwable != null && depth < 8; depth++, throwable = throwable.getCause()) {
            if (depth > 0) {
                sb.append(" <- ");
            }
            String message = String.valueOf(throwable.getMessage());
            sb.append(throwable.getClass().getName()).append(": ")
                    .append(message.length() > 160 ? message.substring(0, 160) + "..." : message.replace('\n', ' '));
        }
        return sb.toString();
    }

    static Throwable rootCause(Throwable throwable) {
        for (int depth = 0; throwable.getCause() != null && throwable.getCause() != throwable && depth < 8; depth++) {
            throwable = throwable.getCause();
        }
        return throwable;
    }

    static boolean compressionProblem(Throwable throwable) {
        for (int depth = 0; throwable != null && depth < 8; depth++, throwable = throwable.getCause()) {
            String message = throwable.getMessage();
            if (message != null && message.contains("remove compression for 1.7")) {
                return true;
            }
        }
        return false;
    }

    static boolean isViaCancel(Throwable throwable) {
        for (int depth = 0; throwable != null && depth < 16; depth++, throwable = throwable.getCause()) {
            if (implementsCancel(throwable.getClass())) {
                return true;
            }
        }
        return false;
    }

    private static boolean implementsCancel(Class<?> type) {
        while (type != null) {
            if (type.getName().equals("com.viaversion.viaversion.exception.CancelCodecException")) {
                return true;
            }
            for (Class<?> iface : type.getInterfaces()) {
                if (implementsCancel(iface)) {
                    return true;
                }
            }
            type = type.getSuperclass();
        }
        return false;
    }
}
