**Bring old Minecraft clients back to your modern server.**

LegacyBridge lets players on Alpha, Beta, old release, snapshot and April Fools clients join a **Spigot, Paper or Purpur 1.19+** server through **ViaVersion**, **ViaBackwards** and **ViaRewind**. It runs inside the server's own network pipeline, so there is no proxy and no extra network hop.

| Requirement | Details |
| --- | --- |
| **Server** | Spigot, Paper or Purpur 1.19+ |
| **Plugins** | ViaVersion 5.x, ViaBackwards 5.x and ViaRewind 4.x (ViaAprilFools optional). Tested with ViaVersion/ViaBackwards 5.13.2 and ViaRewind 4.2.1. |
| **Java** | 17+ for the legacy JAR; 21+ for the paper JAR. Minecraft 26.3+ servers need Java 25+. |
| **Online mode** | Supported for clients 1.3 and newer; offline mode is needed only for clients older than 1.3 |
| **Source** | [github.com/Nozen19/LegacyBridge](https://github.com/Nozen19/LegacyBridge) |

## Supported clients

| Family | Versions |
| --- | --- |
| **Alpha** | 1.0.15 - 1.2.6 |
| **Beta** | 1.0 - Beta 1.9 Prerelease 6 (including Beta 1.8 Pre-release 1 and 2) |
| **Release** | 1.0 - 1.6.4 (all release protocols, including 1.2.1 - 1.2.5 and 1.3.1 - 1.6.4) |
| **Snapshots** | 1.3 era through 1.16.5 snapshots (**best effort only**, see below) |
| **15w14a** | The 2015 Love and Hugs Update April Fools version |
| **April Fools 2.0** | Blue, Red and Purple (protocols 90 - 92) |

## Install

1. Install **ViaVersion**, **ViaBackwards** and **ViaRewind** in `plugins/`.
2. Put **one** LegacyBridge JAR in `plugins/` (see the JAR table below).
3. If you want clients older than 1.3, set `online-mode=false` in `server.properties` (see **Online mode and offline mode** below).
4. Restart the server. LegacyBridge hooks the listening socket at startup, so `/reload` is not enough.
5. Optional: edit `plugins/LegacyBridge/config.yml` to switch versions or snapshots on and off.

### Which JAR do I need?

Both files are attached to this version. Install **one** of them.

| File | Use on | Java |
| --- | --- | --- |
| `LegacyBridge-<version>-legacy.jar` (primary) | Spigot, Paper or Purpur 1.19+, including Paper/Purpur 1.21.11 and 26.2 - 26.4.1 | 17 or newer (26.3+ servers need 25+) |
| `LegacyBridge-<version>-paper.jar` | Paper or Purpur 1.21.11+ only (uses Paper's channel hook) | 21 or newer (26.3+ servers need 25+) |

## Online mode and offline mode

**Clients 1.3 and newer can join online-mode servers.** LegacyBridge passes the server's encryption request to the client and returns the client's session proof, so Mojang verifies the account as usual.

**Offline mode (`online-mode=false`) is required only for clients older than 1.3.** Alpha, Beta and 1.0 - 1.2.5 clients have no Mojang session encryption and cannot complete an online-mode login. On offline-mode servers, LegacyBridge runs its own encryption handshake for 1.3 - 1.6.4 clients and the server logs them in with offline UUIDs. Proxies that require backend authentication are not supported for pre-1.3 clients.

## How it works

LegacyBridge is a ViaVersion companion plugin, not a proxy or a fork.

- **15w14a** registers a ViaVersion protocol (`dev.legacybridge.af.Protocol15w14a`) through the ViaVersion API. It has its own packet mapping for the 15w14a wire format.
- **All pre-1.7 clients** are translated in the server's own Netty pipeline into framed 1.7.10 packets (protocol 5) and passed straight to ViaVersion. ViaVersion, ViaBackwards and ViaRewind carry the connection to the modern server. There is no separate proxy, no extra network hop and no extra packet queue thread.
- **1.3 - 1.6.4** use the built-in AES-128-CFB8 handshake, legacy login and packet translator for every release protocol from 28 to 78. In online mode the server's encryption request and Mojang session check are used; in offline mode LegacyBridge runs its own key exchange.
- **Alpha 1.0.15 - Beta 1.5.2, 1.0 and 1.1**, plus 1.2.x clients that send the old handshake, use an early protocol chain adapted from [aokod/LegacyBridge](https://github.com/aokod/LegacyBridge) (GPL-3.0). It rewrites each old protocol step by step to the 1.0 / Beta 1.5.2 / Beta 1.8 layout and then uses the same 1.7.10 output.

### Performance

- The hook sniffs the first bytes of a connection and removes itself for normal modern clients, so they pay no per-packet cost.
- Legacy packets are translated in-line on the Netty event loop. No blocking calls, sleeps or artificial batching or delaying are added to movement or keep-alive packets.
- The 1.3 - 1.6.4 path keeps two reusable scratch buffers per session and reuses cipher byte arrays instead of allocating per packet.
- The early chain keeps one inbound buffer and one reusable translation scratch buffer per session. Its idle timer runs only for Alpha 1.0.17 and older, which cannot send keep-alives.
- Complete 1.7.10 frames go directly to the next handler in the server pipeline. No benchmark numbers are claimed.

## Snapshots are best effort

> **Handshake remap only.** LegacyBridge changes the protocol number in the handshake to the next full release. It does **not** translate snapshot-specific packets. Late snapshots in each range can work; most 1.8 - 1.16 snapshots will glitch or be disconnected because their packets differ from the release.

Snapshots are on by default and can be turned off under `snapshots:` in the config.

- **1.3 - 1.6 snapshots** are remapped to the next release (for example 1.3 era to 39, 1.4.2 era to 47, 1.5 era to 60, 1.6 era to 73, 1.6.4 era to 78).
- **1.7 snapshots** 13w41a - 1.7.1-pre are rewritten to protocol 4 (1.7.2).
- **1.8 - 1.16.5 snapshots** get a handshake rewrite to the next full release (for example 1.9 era to 107, 1.13 era to 393, 1.14 era to 477, 1.15 era to 573, 1.16 era to 735, 1.16.2 era to 751, 1.16.4/1.16.5 era to 754). Early 1.8 snapshots 14w03a - 14w29b (protocols 6 - 29) are also rewritten to 47; 14w02a - 14w02c share protocol 5 with 1.7.10 and are left untouched. Only the handshake changes.
- **15w14a** is not remapped; it uses the separate `april-fools.15w14a` switch.
- **20w14infinite** reports protocol 709, the same number as the 1.16 snapshots, so it gets the 1.16 remap and is not specially supported. Switch `snapshots.release-1-8-to-1-16` off if you want ViaAprilFools to handle it instead.

## Compatibility notes

- **GrimAC:** tested with GrimAC 2.3.74 on Purpur 1.19.4. GrimAC and LegacyBridge both loaded, and every legacy test login completed and stayed connected for the test window with no GrimAC alert or kick. The test client only logged in and read initial play packets; it did **not** simulate movement, combat or inventory play, so movement false positives are still possible with real clients. GrimAC sees these clients through ViaRewind as 1.7/1.8 players. Disable ViaVersion's `fix-1_21-placement-rotation` option as GrimAC asks.
- **Minecraft 26.x:** Paper 26.3 build 278 was live-tested with raw-protocol clients on Java 25 with both JARs. Versions 26.2, 26.4 and 26.4.1 were **not live-tested**. Minecraft 26.3+ servers need Java 25+. On 26.4+ ViaBackwards delays compression in a way ViaRewind cannot handle yet (`Couldn't remove compression for 1.7!`), so set `network-compression-threshold=-1` in `server.properties`. LegacyBridge prints a startup warning when it detects this combination.
- **Plugin messages:** old clients disconnect on too-long plugin channel names (16 characters up to 1.2.5, 20 up to 1.6.4). LegacyBridge drops such packets and logs a rate-limited message instead of letting the client crash.
- **Not supported:** Alpha builds before 1.0.15, Beta 1.6 Test Build 3 (protocol 12), Bedrock clients, online-mode logins for clients older than 1.3, and proxies that require backend online-mode authentication for those clients.

## Tested

Raw-protocol logins reached "joined the game" with ViaVersion/ViaBackwards 5.13.2 and ViaRewind 4.2.1, offline mode and compression 256 on:

- **Paper 26.3 build 278** (Java 25, both legacy and paper JARs): 658/658 checks passed per JAR. 41 playable login cases (one per protocol group; Alpha 1.0.15 - 1.2.6, all listed Beta builds including the Beta 1.2 and Beta 1.1_02 probe login, 1.0 - 1.6.4, April Fools 2.0, 15w14a and a 1.21.11 client), all 40 pre-1.7 remap protocol numbers (34 used by listed snapshots), and all 577 modern-handshake remap/shared protocol numbers (332 used by 1.7 - 1.16.5 snapshots; 15w14a is covered by a playable case). Early Alpha/Beta and old 1.2 cases also required LegacyBridge's own "joined with Minecraft" log line.
- **Paper 1.21.11 build 133** (Java 25, both legacy and paper JARs): the same 658/658 checks passed per JAR.
- **Paper 1.20.4** (Java 17, legacy JAR): Alpha 1.2.6; Beta 1.0, 1.2, 1.5, 1.6, 1.7.3, 1.8, 1.9 Pre-release 1 and 5; 1.0, 1.1, 1.2.5, 1.3.2, 1.6.4; and a 1.3-era snapshot handshake remapped from 34 to 39.
- **Purpur 1.19.4 + GrimAC 2.3.74** (Java 17, legacy JAR): Alpha 1.2.6; Beta 1.0, 1.6, 1.7.3, 1.8 Pre-release 1 and 2, 1.9 Pre-release 5; 1.0, 1.1, 1.2.5, 1.3.2, 1.6.4; April Fools 2.0 Blue, Red and Purple (90 - 92); and the 1.3-era snapshot handshake.
- **Purpur 1.21.11** (Java 21, paper JAR): Alpha 1.2.6; Beta 1.7.3, 1.9 Pre-release 5; 1.0, 1.2.5, 1.3.2, 1.6.4; and the 1.3-era snapshot handshake.

Also checked: snapshot status pings (including 15w14a protocol 48 left untouched), disabled-version refusal (`beta-1-7-3: false` refuses Beta 1.7.3 while Beta 1.6 still joins), and a client that disconnects mid-handshake.

**Not live-tested:** real Mojang game clients, gameplay (movement, blocks, combat, inventory), versions other than those listed above, online-mode logins for 1.3+, Spigot, and Minecraft 26.2/26.4/26.4.1. Snapshot cases only check login; snapshot-specific packets are not translated, so expect glitches or disconnects in play.

## Links

- **Source and issues:** [github.com/Nozen19/LegacyBridge](https://github.com/Nozen19/LegacyBridge)
- **Full README:** [README.md](https://github.com/Nozen19/LegacyBridge/blob/main/README.md)
- **Third-party notices:** [THIRD_PARTY_NOTICES.md](https://github.com/Nozen19/LegacyBridge/blob/main/THIRD_PARTY_NOTICES.md)
- **License:** GNU GPL v3.0 ([LICENSE](https://github.com/Nozen19/LegacyBridge/blob/main/LICENSE))

The early protocol chain is adapted from [aokod/LegacyBridge](https://github.com/aokod/LegacyBridge) (GPL-3.0). ViaVersion, ViaBackwards, ViaRewind and ViaAprilFools are by the ViaVersion team and are not bundled. LegacyBridge is maintained by Nozen19.
