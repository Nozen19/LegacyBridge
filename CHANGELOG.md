# Changelog

## 0.18.1 - 2026-12-30

Fixes from live join tests on Paper 26.3 and Paper 1.21.11.

- Fixes encrypted early logins (Alpha 1.0.17 - Beta 1.9, protocols 1 - 23): legacy proxy login now starts right after the encryption response instead of waiting for a client status packet. The client status packet `0xCD` is accepted for Beta 1.8+ and releases.
- Remaps early 1.8 snapshot protocols 6 - 29 (14w03a - 14w29b) to 1.8, in addition to protocols 30 - 46. Protocol 5 is left alone because 1.7.10 and 14w02a - 14w02c share it.
- Lists 26.2 - 26.4.1 as supported server versions for the legacy JAR, so it no longer warns on Paper 1.21.11+ or 26.3.
- Tested with raw-protocol clients on Paper 26.3 build 278 and Paper 1.21.11 build 133 (both Java 25, offline mode, compression 256, ViaVersion/ViaBackwards 5.13.2, ViaRewind 4.2.1): both the legacy and paper JARs passed 658/658 checks per server. That is 41 playable login cases (one per protocol group), all 40 pre-1.7 remap protocol numbers (34 used by listed snapshots), and all 577 modern-handshake remap/shared protocol numbers (332 used by snapshots; 15w14a is covered by a playable case). Real Mojang game clients, gameplay, online-mode logins for 1.3+ and Minecraft 26.2/26.4/26.4.1 were not live-tested.
- Snapshot tests cover login only. Snapshot-specific packets are still not translated, so 1.8 - 1.16 snapshots are still best effort.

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
