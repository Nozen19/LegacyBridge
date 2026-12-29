# Changelog

## 0.18.0 - 2026-12-29

First Modrinth release.

- Lets Alpha 1.0.15 - 1.2.6, Beta 1.0 - Beta 1.9 Prerelease 6 (including Beta 1.8 Pre-release 1 and 2), 1.0 - 1.6.4, April Fools 2.0 (90 - 92) and 15w14a clients join modern Spigot, Paper and Purpur 1.19+ servers through ViaVersion, ViaBackwards and ViaRewind.
- Adds best-effort handshake remaps for snapshots from the 1.3 era through 1.16.5 snapshots. Snapshot packets are not translated.
- Adds a ViaVersion 5 protocol for 15w14a.
- Provides two JARs in this version:
  - `LegacyBridge-0.18.0-legacy.jar` for Spigot, Paper and Purpur 1.19+ on Java 17 or newer (including Paper/Purpur 1.21.11+).
  - `LegacyBridge-0.18.0-paper.jar` for Paper and Purpur 1.21.11+ on Java 21 or newer.
- Requires ViaVersion, ViaBackwards and ViaRewind. Clients older than 1.3 need `online-mode=false` in `server.properties`; clients 1.3 and newer can join online-mode servers.
- Snapshots are enabled by default and use handshake remaps only. Disable them in `plugins/LegacyBridge/config.yml` if a snapshot causes trouble.
- Tested with raw-protocol logins on Paper 1.20.4, Purpur 1.19.4 with GrimAC 2.3.74, and Purpur 1.21.11. Real game clients and gameplay were not live-tested.
- Lists Minecraft 1.19 through 1.21.11 plus 26.2, 26.3, 26.4 and 26.4.1. The 26.x servers were not live-tested. Minecraft 26.3+ needs Java 25+; on 26.4+ set `network-compression-threshold=-1`.
