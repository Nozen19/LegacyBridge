# LegacyBridge

[![Modrinth](https://img.shields.io/badge/Modrinth-LegacyBridge-00AF5C?logo=modrinth&logoColor=white)](https://modrinth.com/plugin/legacybridge)

LegacyBridge is a Spigot / Paper / Purpur 1.19+ plugin that lets very old Minecraft clients join a modern server
through [ViaVersion](https://viaversion.com), ViaBackwards and ViaRewind. Download the latest release on
[Modrinth](https://modrinth.com/plugin/legacybridge).

Supported clients:

- Alpha 1.0.15 - 1.2.6
- Beta 1.0 - Beta 1.9 Prerelease 6 (including Beta 1.8 Pre-release 1/2)
- 1.0 - 1.6.4 (all release protocols, including 1.2.1 - 1.2.5 and 1.3.1 - 1.6.4)
- Snapshots from the 1.3 era through 1.16.5 snapshots (**best effort, see [Snapshots](#snapshots)**)
- 15w14a (the 2015 Love and Hugs Update April Fools version)
- April Fools 2.0 (Blue / Red / Purple, protocols 90 - 92)

## Requirements

- Server: **Spigot, Paper or Purpur 1.19 or newer**.
- Plugins: **ViaVersion 5.x, ViaBackwards 5.x and ViaRewind 4.x**. Tested with ViaVersion/ViaBackwards 5.13.2 and
  ViaRewind 4.2.1. ViaVersion 5.13.2 prints a warning that it wants Java 25; it still ran on Java 17, 21 and 25 in tests.
  `ViaAprilFools` is optional (for 3D Shareware, Combat Test 8c and 25w14craftmine; not for 15w14a or April Fools 2.0).
- **Online mode:** clients **1.3 and newer** can join an `online-mode=true` server. LegacyBridge passes the server's
  encryption request to the client and returns the client's session proof, so Mojang verifies the account as usual.
  Clients **older than 1.3** (Alpha, Beta, 1.0 - 1.2.5) have no encryption and need `online-mode=false` in
  `server.properties`. Proxies that require backend authentication are not supported for pre-1.3 clients. On
  offline-mode servers, LegacyBridge runs the encryption handshake locally for 1.3 - 1.6.4 clients, and the server
  logs them in with offline UUIDs.
- Java and JAR choice:

| JAR | Server | Java |
| --- | --- | --- |
| `LegacyBridge-<version>-legacy.jar` | Spigot / Paper / Purpur 1.19+, including Paper/Purpur 1.21.11 and 26.2 - 26.4.1 (uses Paper's channel hook there) | 17+ (26.3+ servers need 25+) |
| `LegacyBridge-<version>-paper.jar` | Paper / Purpur 1.21.11+ only (Paper channel hook) | 21+ (26.3+ servers need 25+) |

  One JAR per server. Live tests passed with both JARs on Paper 26.3 build 278 and Paper 1.21.11 build 133 on Java 25.

## Install

1. Install ViaVersion, ViaBackwards and ViaRewind in `plugins/`.
2. Put the matching LegacyBridge JAR in `plugins/`.
3. If you want clients older than 1.3, set `online-mode=false` in `server.properties` (see above). Clients 1.3 and
   newer work in online mode.
4. Restart the server. LegacyBridge hooks the listening socket at startup, so `/reload` is not enough for pipeline
   changes. Edit `plugins/LegacyBridge/config.yml` to switch versions or snapshots on and off.

## How it works

LegacyBridge is a ViaVersion companion plugin, not a fork or a proxy:

- **15w14a** registers a ViaVersion protocol (`dev.legacybridge.af.Protocol15w14a`) through the ViaVersion API. It is a
  real ViaVersion protocol with its own packet mapping for the 15w14a wire format (this version is the 2015 Love and
  Hugs Update, not the 2019 3D Shareware version).
- **All pre-1.7 clients** are translated in the server's own Netty pipeline into framed 1.7.10 packets (protocol 5)
  and injected straight into ViaVersion's pipeline. ViaVersion, ViaBackwards and ViaRewind then carry the connection to
  the modern server. There is no separate proxy, no extra network hop and no extra packet queue thread.
- **1.3 - 1.6.4** use the built-in translator chain: AES-128-CFB8 encryption, legacy handshake/login and
  packet translation for every release protocol from 28 to 78, including the 1.2.x old-style handshake path.
  Online-mode servers use the normal Mojang session check; offline-mode servers use LegacyBridge's own key
  exchange for these clients.
- **Alpha 1.0.15 - Beta 1.5.2, 1.0 and 1.1**, plus 1.2.x clients that send the old handshake, use the early protocol
  chain. It is adapted from [aokod/LegacyBridge](https://github.com/aokod/LegacyBridge) (GPL-3.0); see
  [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). The chain rewrites each old protocol step by step up to the
  1.0 / Beta 1.5.2 / Beta 1.8 layout and then uses the same 1.7.10 output as the release chain.
- **Snapshots** only have their handshake protocol number remapped before ViaVersion sees them. Snapshot packets are not
  translated (see below).

### Packet speed

The hot path is built to stay out of the way:

- The hook does one small sniff of the first bytes on a channel and removes itself for normal modern clients, so they
  pay no per-packet cost.
- Legacy packets are translated in-line on the Netty event loop. No blocking calls, no sleeps and no artificial
  batching/delaying are added to movement or keep-alive packets.
- The 1.3 - 1.6.4 path keeps two reusable scratch buffers per session, reuses small preview arrays for diagnostics,
  and its AES/CFB8 cipher reuses byte arrays instead of allocating per packet.
- The early chain keeps one inbound buffer and one reusable translation scratch buffer per session. Its idle helper
  timer runs only for Alpha 1.0.17 and older, which cannot send keep-alives.
- Complete 1.7.10 frames are passed directly to the next handler in the server pipeline; compression and framing are
  handled by the server/ViaVersion as usual.

No benchmark numbers are claimed. If you need numbers for your setup, profile the server under load.

## Snapshots

Snapshot support is **best effort only**. LegacyBridge remaps the protocol number in the handshake to the next full
release; it does not translate snapshot-specific packets. A snapshot can join and play if its packets happen to match
the release, or it can glitch or be disconnected. Snapshots are off-switchable under `snapshots:` in the config.

- **1.3 - 1.6 snapshots** (raw protocols 30 - 38, 40 - 46, 48, 50, 52 - 59, 62 - 72, 75 - 77) are remapped to the next
  release in `LegacyHead`: 1.3 era to 39, 1.4.2 era to 47, 1.4.3-pre to 49, 1.4.6/1.4.7 era to 51, 1.5 era to 60,
  1.6 era to 73, and 1.6.2/1.6.4 era to 78. Later snapshots in each range match their release most closely, so they
  have the best chance.
- **1.7 snapshots** 13w41a - 1.7.1-pre (protocols 0 - 3) get a handshake rewrite to protocol 4 (1.7.2).
- **1.8 - 1.16.5 snapshots** get a handshake rewrite to the next release (for example 1.8-era to 47, 1.9-era to 107,
  1.13-era to 393, 1.14-era to 477, 1.15-era to 573, 1.16-era to 735, 1.16.2-era to 751, 1.16.4/1.16.5-era to 754).
  Early 1.8 snapshots 14w03a - 14w29b (protocols 6 - 29) are also rewritten to 47. 14w02a - 14w02c share protocol 5
  with 1.7.10 and are left untouched. Only the handshake is rewritten. Do not expect a 1.14 snapshot client to
  understand a 1.14.4 server's packets.
- **15w14a** (protocol 48) is **not** remapped. It uses its own ViaVersion protocol from the `april-fools.15w14a`
  switch. A pre-1.7 client reporting protocol 48 on the old handshake is the 1.4.3-pre snapshot and is remapped to 49.
- **20w14infinite** reports protocol 709, the same number as the 1.16 snapshots, so it gets the 1.16 remap and is
  not specially supported. If you want ViaAprilFools to handle it instead, switch `snapshots.release-1-8-to-1-16` off
  (that also stops the normal 1.16 snapshot remap).
- **1.16.4** also uses protocol 754, the same target as the remapped 1.16.4 snapshots, so it is left untouched.

## Config

`config.yml` has these groups:

- `clients:` one true/false switch per version group. A disabled version is refused with `messages.disabled-client`
  (for example `beta-1-7-3: false`).
- `ping:` old-client server-list ping handling, including the fallback to LegacyBridge's own answer.
- `names.strip-invalid-characters:` cleans unusable characters in old usernames.
- `messages:` disconnect text for unsupported, disabled and online-mode clients (`%version%`, `%protocol%`).
- `snapshots.pre-1-7`, `snapshots.netty-1-7`, `snapshots.release-1-8-to-1-16`: snapshot remap groups.
- `early.default-host`: host name used for early clients that send no server address.
- `april-fools.15w14a`: switch for the 15w14a ViaVersion protocol.
- `logging:`, `check-via:`, `debug:`, `trace:`: diagnostics.

## Compatibility notes

- **GrimAC**: tested with GrimAC 2.3.74 on Purpur 1.19.4 (Paper API). GrimAC and LegacyBridge both loaded, and all
  legacy test logins completed and stayed connected for the test window with no GrimAC alert or kick. That test used a
  raw-protocol client that logs in and reads initial play packets; it did **not** simulate movement, combat or
  inventory play, so movement-check false positives are still possible with real clients. GrimAC sees these clients
  through ViaRewind (as 1.7/1.8 players). Disable ViaVersion's `fix-1_21-placement-rotation` option as GrimAC asks;
  with it on, GrimAC prints a startup error on its own.
- **Compression / newer servers**: on servers 26.4+ (including 26.4.1), ViaBackwards delays compression in a way
  ViaRewind cannot handle yet (`Couldn't remove compression for 1.7!`), so set `network-compression-threshold=-1` in
  `server.properties`. LegacyBridge warns at startup when it detects that combination.
- **Plugin messages**: old clients disconnect on too-long plugin channel names (16 characters up to 1.2.5, 20 up to
  1.6.4). LegacyBridge drops such packets and logs a rate-limited message instead of letting the client crash.
- **Not supported**: Alpha builds before 1.0.15, Beta 1.6 Test Build 3 (protocol 12), Bedrock clients, online-mode
  logins for clients older than 1.3, and proxies that require backend online-mode authentication for those clients.
- **Spigot hook**: the generic Spigot injector is included in the legacy JAR; live tests in this repository were done
  on Paper and Purpur only.

## Build

```bash
./gradlew assemble
```

Outputs go to `build/libs/`:

- `LegacyBridge-0.18.1-legacy.jar` (Java 17 bytecode, Spigot API 1.8.8 / Netty 4.1 compile classpath)
- `LegacyBridge-0.18.1-paper.jar` (Java 21 bytecode, Paper API 1.21.11 compile classpath)

Building requires JDK 21 because the paper jar compiles against the Paper 1.21.11 API. The ViaVersion 5.13.2 API is
pulled from the ViaVersion Maven repository for the 15w14a protocol. Runtime dependencies are provided by the server.

## Tested

Raw-protocol tests use a custom test client that performs the real handshake/login and waits for the server (and,
where it applies, LegacyBridge) to log the join. They are not full game clients. Tests used ViaVersion/ViaBackwards
5.13.2 and ViaRewind 4.2.1, offline mode and compression 256.

- **Paper 26.3 build 278**, Java 25, both legacy and paper JARs: 658/658 checks passed per JAR. That is 41 playable
  login cases (one per protocol group; Alpha 1.0.15 - 1.2.6, all listed Beta builds including the Beta 1.2 and
  Beta 1.1_02 probe login, 1.0 - 1.6.4, April Fools 2.0, 15w14a and a 1.21.11 client), all 40 pre-1.7 remap
  protocol numbers (34 of them are used by listed snapshots), and all 577 modern-handshake remap/shared protocol
  numbers (332 of them are used by 1.7 - 1.16.5 snapshots; 15w14a is covered by a playable case). Each case reached
  "joined the game" in the server log. Early Alpha/Beta and old 1.2 cases also required LegacyBridge's own
  "joined with Minecraft" log line.
- **Paper 1.21.11 build 133**, Java 25, both legacy and paper JARs: the same 658/658 checks passed per JAR.
- **Paper 1.20.4**, Java 17, legacy JAR: logins for Alpha 1.2.6; Beta 1.0, 1.2, 1.5, 1.6, 1.7.3, 1.8, 1.9
  Pre-release 1 and 5; 1.0, 1.1, 1.2.5, 1.3.2, 1.6.4; and a 1.3-era snapshot handshake (protocol 34 remapped to
  39). Status pings for snapshot protocols 1, 34, 46, 106, 709, 1073741826 and 15w14a (protocol 48 left untouched).
- **Purpur 1.19.4 + GrimAC 2.3.74**, Java 17, legacy JAR: logins for Alpha 1.2.6; Beta 1.0, 1.6, 1.7.3, 1.8
  Pre-release 1 and 2, 1.9 Pre-release 5; 1.0, 1.1, 1.2.5, 1.3.2, 1.6.4; April Fools 2.0 Blue, Red and Purple
  (90 - 92); and the 1.3-era snapshot handshake (34 remapped to 39). With `beta-1-7-3: false`, Beta 1.7.3 was
  refused and Beta 1.6 still joined. A client that sent only one handshake byte and disconnected did not cause
  errors. Status ping for 15w14a.
- **Purpur 1.21.11**, Java 21, paper JAR: logins for Alpha 1.2.6; Beta 1.7.3, Beta 1.9 Pre-release 5; 1.0, 1.2.5,
  1.3.2, 1.6.4; and the 1.3-era snapshot handshake (34 remapped to 39). Status pings for 15w14a (48) and snapshot
  protocol 709 (remapped to 735).

Not live-tested: real Mojang game clients, gameplay (movement, blocks, combat, inventory), online-mode logins for
1.3+, Spigot, and Minecraft 26.2, 26.4 and 26.4.1. Snapshot cases only check login; snapshot-specific packets are
not translated, so expect glitches or disconnects in play.

## Credits and license

- Download: [LegacyBridge on Modrinth](https://modrinth.com/plugin/legacybridge)
- Source and issues: [github.com/Nozen19/LegacyBridge](https://github.com/Nozen19/LegacyBridge)

LegacyBridge is licensed under the GNU General Public License v3.0 (see `LICENSE`).

- The early protocol chain (`src/shared/java/org/aokod/legacybridge/protocol/`) is adapted from
  [aokod/LegacyBridge](https://github.com/aokod/LegacyBridge) at commit
  `c149bd1de3d67121ffd51e2690d4fb5b2e8cc9c6`, also GPL-3.0. See `NOTICE.txt` in that package and
  [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
- ViaVersion, ViaBackwards, ViaRewind and ViaAprilFools are by the ViaVersion team and are not bundled.
- Protocol information came from the Minecraft Wiki, wiki.vg (now minecraft.wiki), PrismarineJS minecraft-data and
  community protocol documentation.
- LegacyBridge is maintained by Nozen19.
