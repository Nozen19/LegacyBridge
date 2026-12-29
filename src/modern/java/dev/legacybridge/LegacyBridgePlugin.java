package dev.legacybridge;

import dev.legacybridge.inject.PaperInjector;
import dev.legacybridge.net.LegacyHead;
import dev.legacybridge.net.ServerInfo;
import dev.legacybridge.net.SnapshotHandshake;
import io.netty.channel.Channel;
import java.lang.reflect.InvocationTargetException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Logger;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Paper 1.21.11+ main class: Paper only, Java 21, uses Paper's channel initialisation listener. */
public final class LegacyBridgePlugin extends JavaPlugin {
    private static final String[] CLIENT_KEYS = {
        "alpha-1-0-to-1-2-6", "beta-1-0-to-1-1", "beta-1-2", "beta-1-3", "beta-1-4", "beta-1-5",
        "beta-1-6", "beta-1-7-3", "beta-1-8-pre", "beta-1-8", "beta-1-9-pre1", "beta-1-9-pre2-pre3", "beta-1-9-pre4",
        "beta-1-9-pre5", "release-1-0", "release-1-1", "release-1-2-1-to-1-2-3", "release-1-2-4-to-1-2-5",
        "release-1-3", "release-1-4-2", "release-1-4-4-to-1-4-5", "release-1-4-6-to-1-4-7", "release-1-5-0-to-1-5-1",
        "release-1-5-2", "release-1-6-1", "release-1-6-2", "release-1-6-4", "april-fools-2-0"
    };
    private static final int[][] CLIENT_PROTOCOLS = {
        {1, 2, 3, 4, 5, 6}, {7}, {8}, {9}, {10}, {11}, {13}, {14}, {15, 16}, {17}, {18}, {19}, {20}, {21}, {22}, {23}, {28}, {29},
        {39}, {47}, {49}, {51}, {60}, {61}, {73}, {74}, {78}, {90, 91, 92}
    };

    private KeyPair keys;
    private Sched.Handle infoTask;
    private PaperInjector paper;
    private boolean snapshotInstalled;
    private String motdOverride = "";
    private boolean motdWarned;

    @Override
    public void onLoad() {
        installSnapshots();
    }

    private void installSnapshots() {
        if (snapshotInstalled) {
            return;
        }
        saveDefaultConfig();
        if (!getConfig().getBoolean("april-fools.15w14a", true)
                || Bukkit.getPluginManager().getPlugin("ViaVersion") == null
                || javaMajor() < 17) {
            return;
        }
        try {
            Class.forName("com.viaversion.viaversion.api.ViaManager").getMethod("addEnableListener", Runnable.class);
            Class.forName("dev.legacybridge.af.Snapshot15w14a", true, getClass().getClassLoader())
                    .getMethod("install", Logger.class).invoke(null, getLogger());
            snapshotInstalled = true;
        } catch (LinkageError | ReflectiveOperationException | RuntimeException e) {
            Throwable cause = e instanceof InvocationTargetException && e.getCause() != null ? e.getCause() : e;
            getLogger().info("15w14a support is not available with this Java/ViaVersion (" + cause + "); everything else works as usual.");
        }
    }

    static int javaMajor() {
        String version = System.getProperty("java.specification.version", "21");
        try {
            return version.startsWith("1.") ? Integer.parseInt(version.substring(2)) : Integer.parseInt(version);
        } catch (NumberFormatException e) {
            return 21;
        }
    }

    @Override
    public void onEnable() {
        if (!PaperInjector.available()) {
            getLogger().severe("This is the Paper 1.21.11+ build of LegacyBridge. It needs Paper's channel hook and does not support Spigot or other server software. Use the legacy build (LegacyBridge-<version>-legacy.jar) on Spigot, other server software or older servers.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        saveDefaultConfig();
        FileConfiguration config = getConfig();
        ServerInfo.debug = config.getBoolean("debug", false);
        ServerInfo.trace = ServerInfo.debug && config.getBoolean("trace", false);
        ServerInfo.pingEnabled = config.getBoolean("ping.enabled", true);
        ServerInfo.pingProtocol = config.getInt("ping.protocol", 78);
        ServerInfo.pingVersion = config.getString("ping.version", "1.6.4");
        ServerInfo.pingLegacyProtocol = config.getInt("ping.legacy-protocol", 61);
        ServerInfo.pingLegacyVersion = config.getString("ping.legacy-version", "1.5.2");
        motdOverride = config.getString("ping.motd", "");
        ServerInfo.pingViaServer = config.getBoolean("ping.use-server-handler", true)
                && (motdOverride == null || motdOverride.isEmpty());
        ServerInfo.stripInvalidNameCharacters = config.getBoolean("names.strip-invalid-characters", true);
        ServerInfo.snapshotMapPre17 = config.getBoolean("snapshots.pre-1-7", true);
        ServerInfo.snapshotMap17 = config.getBoolean("snapshots.netty-1-7", true);
        ServerInfo.snapshotMapModern = config.getBoolean("snapshots.release-1-8-to-1-16", true);
        ServerInfo.earlyDefaultHost = config.getString("early.default-host", "localhost");
        Set<Integer> disabled = new HashSet<Integer>();
        for (int i = 0; i < CLIENT_KEYS.length; i++) {
            if (!config.getBoolean("clients." + CLIENT_KEYS[i], true)) {
                for (int protocol : CLIENT_PROTOCOLS[i]) {
                    disabled.add(protocol);
                }
            }
        }
        ServerInfo.disabled = disabled;
        ServerInfo.logConnections = config.getBoolean("logging.connections", true);
        ServerInfo.stallWarnSeconds = Math.max(1, config.getInt("logging.stalled-login-warning-seconds", 10));
        ServerInfo.msgUnsupported = config.getString("messages.unsupported-client", ServerInfo.msgUnsupported);
        ServerInfo.msgDisabled = config.getString("messages.disabled-client", ServerInfo.msgDisabled);
        ServerInfo.msgOnlineMode = config.getString("messages.online-mode", ServerInfo.msgOnlineMode);
        if (!disabled.isEmpty()) {
            getLogger().info("Client versions switched off in the config (protocol numbers): " + disabled);
        }
        TargetInfo.report(getLogger());
        CompressionCheck.run(getLogger());
        installSnapshots();
        if (config.getBoolean("check-via", true)) {
            ViaCheck.run(getLogger());
        }
        warnMissingDependencies();
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(1024);
            keys = generator.generateKeyPair();
        } catch (Exception e) {
            getLogger().severe("Could not create RSA key: " + e);
            return;
        }
        try {
            paper = new PaperInjector(new java.util.function.Consumer<Channel>() {
                @Override
                public void accept(Channel channel) {
                    onChannel(channel);
                }
            });
            paper.inject();
            getLogger().info("Legacy client support enabled (Alpha 1.0 - 1.2.6, Beta 1.0 - Beta 1.9 Prerelease 6, 1.0 - 1.6.4, April Fools 2.0) through Paper's channel hook.");
        } catch (Throwable t) {
            paper = null;
            getLogger().severe("Could not register the Paper channel hook: " + t);
            if (ServerInfo.debug) {
                t.printStackTrace();
            }
        }
        refreshInfo();
        infoTask = Sched.timerAsync(this, new Runnable() {
            @Override
            public void run() {
                refreshInfo();
            }
        }, 20L, 100L);
    }

    private void warnMissingDependencies() {
        for (String name : new String[]{"ViaVersion", "ViaBackwards", "ViaRewind"}) {
            if (Bukkit.getPluginManager().getPlugin(name) == null) {
                getLogger().warning(name + " is not installed. LegacyBridge needs ViaVersion, ViaBackwards and ViaRewind to carry the 1.7.6 stream to this server; legacy clients will not be able to play without them.");
            }
        }
    }

    @Override
    public void onDisable() {
        if (infoTask != null) {
            infoTask.cancel();
        }
        if (paper != null) {
            paper.uninject();
            paper = null;
        }
    }

    private void refreshInfo() {
        try {
            ServerInfo.max = Bukkit.getMaxPlayers();
        } catch (Throwable ignored) {
        }
        try {
            ServerInfo.online = Bukkit.getOnlinePlayers().size();
        } catch (Throwable ignored) {
        }
        String motd = motdOverride != null && !motdOverride.isEmpty() ? motdOverride.replace('&', '\u00a7') : readMotd();
        if (motd != null) {
            ServerInfo.motd = motd;
        } else if (!motdWarned) {
            motdWarned = true;
            getLogger().warning("Could not read the server's MOTD; legacy clients will see the default one until ping.motd is set in the config. (Pings are normally answered by the server itself, see ping.use-server-handler.)");
        }
    }

    static String readMotd() {
        try {
            return LegacyComponentSerializer.legacySection().serialize(Bukkit.getServer().motd());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void onChannel(Channel channel) {
        try {
            if (channel.pipeline().get(LegacyHead.NAME) == null) {
                if (channel.pipeline().get(SnapshotHandshake.NAME) == null
                        && (ServerInfo.snapshotMap17 || ServerInfo.snapshotMapModern)) {
                    channel.pipeline().addFirst(SnapshotHandshake.NAME,
                            new SnapshotHandshake(getLogger(), ServerInfo.snapshotMap17, ServerInfo.snapshotMapModern));
                }
                channel.pipeline().addFirst(LegacyHead.NAME, new LegacyHead(getLogger(), keys));
            }
        } catch (Throwable t) {
            getLogger().warning("Could not attach LegacyBridge to a channel: " + t);
        }
    }
}
