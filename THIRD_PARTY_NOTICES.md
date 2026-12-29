# Third-party notices

LegacyBridge is licensed under the GNU General Public License v3.0 (`LICENSE`).

## aokod/LegacyBridge (bundled, adapted)

- Source: https://github.com/aokod/LegacyBridge
- Commit: `c149bd1de3d67121ffd51e2690d4fb5b2e8cc9c6`
- License: GNU General Public License v3.0
- Files: `src/shared/java/org/aokod/legacybridge/protocol/**` (early protocol chain for Alpha 1.0.15 - Beta 1.5.2,
  1.0, 1.1 and the old 1.2.x handshake style)
- Copyright: aokod and the aokod/LegacyBridge contributors.

Changes made for LegacyBridge (2026-12-29):

- Moved the sources into the LegacyBridge plugin package tree and drive them from a new host
  (`dev.legacybridge.net.EarlyLegacyHandler`) instead of a standalone proxy.
- Replaced the SLF4J logging calls with `java.util.logging` and added a `LegacySession.Settings` record with
  configurable messages, default host, chunk compression level and disabled-protocol checks.
- Made logging strings server-generic and added server-version names for the supported protocol range.
- Replaced Velocity-era Java APIs with Java 17-compatible code (`List.get(0)`, local `Math.clamp`/`ceilDiv`
  equivalents, explicit `Deque` accessors).
- Added Beta 1.8 Pre-release 1/2 and Beta 1.9 Pre-release 1 - 5 to version detection and the old-login parser.
- Added the dependencies it needs on the 1.19+ server classpath (Netty 4.1, Guava 17, Gson 2.8.9, JDK AES ciphers).

See `src/shared/java/org/aokod/legacybridge/protocol/NOTICE.txt` for the notice kept next to the adapted files.

## Compile-time and runtime dependencies (not bundled)

- **ViaVersion 5.13.2 API** (`com.viaversion:viaversion:5.13.2`) - compileOnly / provided by the server plugin.
  GNU GPL v3.0. Used for the 15w14a ViaVersion protocol and compile-time API references.
- **Spigot API 1.8.8-R0.1-SNAPSHOT** - compileOnly, provided by the server.
- **Paper API 1.21.11-R0.1-SNAPSHOT** - compileOnly, provided by the server.
- **Netty 4.1.45.Final, Guava 17.0, Gson 2.8.9** - compileOnly, provided by the 1.19+ server.
- **ViaVersion, ViaBackwards, ViaRewind, ViaAprilFools** - separate server plugins by the ViaVersion team; not included
  in LegacyBridge JARs.

## Protocol references

Protocol layouts and packet IDs were checked against public community documentation, including the Minecraft Wiki /
wiki.vg archives, PrismarineJS minecraft-data, and the protocol documentation linked from the respective projects. No
code from those projects is bundled.
