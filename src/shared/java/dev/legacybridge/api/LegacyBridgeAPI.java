package dev.legacybridge.api;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Public lookup API: tells which real legacy protocol a connection or player is using. */
public final class LegacyBridgeAPI {
    private static final Map<String, Integer> BY_ADDRESS = new ConcurrentHashMap<String, Integer>();
    private static final Map<String, Integer> BY_NAME = new ConcurrentHashMap<String, Integer>();

    private LegacyBridgeAPI() {
    }

    public static int getClientProtocol(SocketAddress address, String name) {
        Integer protocol;
        if (address != null && (protocol = BY_ADDRESS.get(key(address))) != null) {
            return protocol;
        }
        if (name != null && (protocol = BY_NAME.get(name.toLowerCase(Locale.ROOT))) != null) {
            return protocol;
        }
        return -1;
    }

    public static boolean isLegacyClient(SocketAddress address, String name) {
        return getClientProtocol(address, name) != -1;
    }

    public static String getVersionName(int protocol) {
        switch (protocol) {
            case -1:
                return "Alpha 1.0.15";
            case 0:
                return "Alpha 1.0.16";
            case 1:
                return "Alpha 1.0.17";
            case 2:
                return "Alpha 1.1.0-1.1.2_01";
            case 3:
                return "Alpha 1.2.0-1.2.1_01";
            case 4:
                return "Alpha 1.2.2";
            case 5:
                return "Alpha 1.2.3-1.2.3_04";
            case 6:
                return "Alpha 1.2.3_05-1.2.6";
            case 7:
                return "Beta 1.0-1.1_01 (or Beta 1.1_02: same protocol 7)";
            case 8:
                return "Beta 1.2-1.2_02";
            case 9:
                return "Beta 1.3";
            case 10:
                return "Beta 1.4";
            case 11:
                return "Beta 1.5-1.5_02";
            case 13:
                return "Beta 1.6-1.6.6";
            case 14:
                return "Beta 1.7.3";
            case 15:
                return "Beta 1.8 Pre-release 1";
            case 16:
                return "Beta 1.8 Pre-release 2";
            case 17:
                return "Beta 1.8 - 1.8.1";
            case 18:
                return "Beta 1.9 Prerelease 1";
            case 19:
                return "Beta 1.9 Prerelease 2-3";
            case 20:
                return "Beta 1.9 Prerelease 4";
            case 21:
                return "Beta 1.9 Prerelease 5";
            case 22:
                return "1.0.0-1.0.1 (or Beta 1.9 Prerelease 6, 1.0.0 RC1-RC2: same protocol 22)";
            case 23:
                return "1.1";
            case 28:
                return "1.2.1-1.2.3";
            case 29:
                return "1.2.4-1.2.5";
            case 39:
                return "1.3.1-1.3.2";
            case 47:
                return "1.4.2";
            case 49:
                return "1.4.4-1.4.5";
            case 51:
                return "1.4.6-1.4.7";
            case 60:
                return "1.5.0-1.5.1";
            case 61:
                return "1.5.2";
            case 73:
                return "1.6.1";
            case 74:
                return "1.6.2";
            case 78:
                return "1.6.4";
            case 90:
                return "2.0 Blue (April Fools)";
            case 91:
                return "2.0 Red (April Fools)";
            case 92:
                return "2.0 Purple (April Fools)";
            default:
                return "legacy protocol " + protocol;
        }
    }

    public static Collection<String> getLegacyPlayerNames() {
        return Collections.unmodifiableList(new ArrayList<String>(BY_NAME.keySet()));
    }

    public static void register(SocketAddress address, String name, int protocol) {
        if (address != null) {
            BY_ADDRESS.put(key(address), protocol);
        }
        if (name != null) {
            BY_NAME.put(name.toLowerCase(Locale.ROOT), protocol);
        }
    }

    public static void unregister(SocketAddress address, String name, int protocol) {
        if (address != null) {
            BY_ADDRESS.remove(key(address), protocol);
        }
        if (name != null) {
            BY_NAME.remove(name.toLowerCase(Locale.ROOT), protocol);
        }
    }

    private static String key(SocketAddress address) {
        if (address instanceof InetSocketAddress) {
            InetSocketAddress inet = (InetSocketAddress) address;
            if (inet.getAddress() != null) {
                return inet.getAddress().getHostAddress() + ":" + inet.getPort();
            }
        }
        return String.valueOf(address);
    }
}
