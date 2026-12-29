package dev.legacybridge.af;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.ViaManager;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.protocol.version.VersionProvider;
import com.viaversion.viaversion.api.protocol.version.VersionType;
import com.viaversion.viaversion.protocol.SpecialProtocolVersion;
import java.util.logging.Logger;

/** Registers the 15w14a protocol into ViaVersion 5 when it is available. */
public final class Snapshot15w14a {
    private static ProtocolVersion version;

    private Snapshot15w14a() {
    }

    public static void install(Logger logger) {
        final ViaManager manager = Via.getManager();
        if (manager.isInitialized()) {
            register(logger);
        } else {
            manager.addEnableListener(new Runnable() {
                @Override
                public void run() {
                    register(logger);
                }
            });
        }
    }

    private static synchronized void register(Logger logger) {
        if (version != null) {
            return;
        }
        try {
            ViaManager manager = Via.getManager();
            version = new SpecialProtocolVersion(48, -1, "15w14a", null, ProtocolVersion.v1_8) {
                @Override
                public ProtocolVersion getBaseProtocolVersion() {
                    return ProtocolVersion.v1_8;
                }
            };
            ProtocolVersion.register(version);
            manager.getProtocolManager().registerProtocol(new Protocol15w14a(), version, ProtocolVersion.v1_8);
            final VersionProvider delegate = manager.getProviders().get(VersionProvider.class);
            manager.getProviders().use(VersionProvider.class, new Provider(delegate));
            logger.info("15w14a (protocol 48) clients can join.");
        } catch (Throwable t) {
            version = null;
            logger.warning("Could not add 15w14a to ViaVersion: " + t);
        }
    }

    static final class Provider implements VersionProvider {
        private final VersionProvider delegate;

        Provider(VersionProvider delegate) {
            this.delegate = delegate;
        }

        @Override
        public ProtocolVersion getClientProtocol(UserConnection connection) {
            ProtocolVersion current = connection.getProtocolInfo().protocolVersion();
            if (!current.isKnown()) {
                ProtocolVersion special = ProtocolVersion.getProtocol(VersionType.SPECIAL, current.getOriginalVersion());
                if (special != null) {
                    return special;
                }
            }
            return delegate.getClientProtocol(connection);
        }

        @Override
        public ProtocolVersion getClosestServerProtocol(UserConnection connection) throws Exception {
            ProtocolVersion protocol = delegate.getClosestServerProtocol(connection);
            if (connection.isClientSide() && !protocol.isKnown()) {
                return ProtocolVersion.getProtocol(VersionType.SPECIAL, protocol.getOriginalVersion());
            }
            return protocol instanceof SpecialProtocolVersion ? ((SpecialProtocolVersion) protocol).getDelegate() : protocol;
        }
    }
}
