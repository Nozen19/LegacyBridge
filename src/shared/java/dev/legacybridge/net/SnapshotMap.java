package dev.legacybridge.net;

/**
 * Best-effort protocol-number remaps for snapshots. A snapshot client names the protocol number of the snapshot;
 * these ranges map it to the next full release. The handshake is rewritten, but the packets are not translated, so
 * a snapshot can join only as far as its packets happen to match the release.
 */
final class SnapshotMap {
    private SnapshotMap() {
    }

    /** Pre-Netty snapshots (1.3 through 1.6), using the classic 0x02 handshake. Returns the release protocol or -1. */
    static int legacyTarget(int protocol) {
        if (protocol >= 30 && protocol <= 38) {
            return 39; // 12w16a - 12w30e snapshots -> 1.3.1/1.3.2
        }
        if (protocol >= 40 && protocol <= 46) {
            return 47; // 12w32a - 12w42b snapshots -> 1.4.2
        }
        if (protocol == 48) {
            return 49; // 1.4.3-pre -> 1.4.4/1.4.5
        }
        if (protocol == 50) {
            return 51; // 12w49a/12w50a -> 1.4.6/1.4.7
        }
        if (protocol >= 52 && protocol <= 59) {
            return 60; // 13w01a - 13w10b snapshots -> 1.5/1.5.1
        }
        if (protocol >= 62 && protocol <= 72) {
            return 73; // 13w11a - 1.6-pre snapshots -> 1.6.1
        }
        if (protocol >= 75 && protocol <= 77) {
            return 78; // 1.6.2/1.6.4 snapshots -> 1.6.4
        }
        return -1;
    }

    /**
     * Netty-era snapshots (1.7 through 1.16.5) using a modern handshake. Returns the release protocol or -1.
     * 15w14a (48) is excluded: it has its own ViaVersion protocol.
     */
    static int modernTarget(int protocol) {
        if (protocol >= 0 && protocol <= 3) {
            return 4; // 13w41a - 1.7.1-pre -> 1.7.2
        }
        if (protocol >= 6 && protocol <= 46) {
            return 47; // 14w03a - 1.8-pre3 snapshots -> 1.8 (protocol 5 is shared with 1.7.10 and is left alone)
        }
        if (protocol >= 49 && protocol <= 106) {
            return 107; // 15w31a - 1.9-pre4 snapshots -> 1.9
        }
        if (protocol >= 201 && protocol <= 209) {
            return 210; // 1.10 snapshots -> 1.10
        }
        if (protocol >= 301 && protocol <= 314) {
            return 315; // 1.11 snapshots -> 1.11
        }
        if (protocol >= 317 && protocol <= 334) {
            return 335; // 1.12 snapshots -> 1.12
        }
        if (protocol >= 336 && protocol <= 337) {
            return 338; // 1.12.1 snapshots -> 1.12.1
        }
        if (protocol == 339) {
            return 340; // 1.12.2 snapshots -> 1.12.2
        }
        if (protocol >= 341 && protocol <= 392) {
            return 393; // 1.13 snapshots -> 1.13
        }
        if (protocol >= 394 && protocol <= 400) {
            return 401; // 1.13.1 snapshots -> 1.13.1
        }
        if (protocol >= 402 && protocol <= 403) {
            return 404; // 1.13.2 snapshots -> 1.13.2
        }
        if (protocol >= 405 && protocol <= 476) {
            return 477; // 1.14 snapshots -> 1.14
        }
        if (protocol >= 478 && protocol <= 479) {
            return 480; // 1.14.1 snapshots -> 1.14.1
        }
        if (protocol >= 481 && protocol <= 484) {
            return 485; // 1.14.2 snapshots -> 1.14.2
        }
        if (protocol >= 486 && protocol <= 489) {
            return 490; // 1.14.3 snapshots -> 1.14.3
        }
        if (protocol >= 491 && protocol <= 497) {
            return 498; // 1.14.4 snapshots -> 1.14.4
        }
        if (protocol >= 499 && protocol <= 572) {
            return 573; // 1.15 snapshots -> 1.15
        }
        if (protocol == 574) {
            return 575; // 1.15.1 snapshot -> 1.15.1
        }
        if (protocol >= 576 && protocol <= 577) {
            return 578; // 1.15.2 snapshots -> 1.15.2
        }
        if (protocol >= 579 && protocol <= 734) {
            return 735; // 1.16 snapshots (20w06a - 1.16-rc1) -> 1.16
        }
        if (protocol >= 737 && protocol <= 750) {
            return 751; // 1.16.2 snapshots -> 1.16.2
        }
        if (protocol == 752) {
            return 753; // 1.16.3 snapshot -> 1.16.3
        }
        if (protocol >= 1073741825 && protocol <= 1073741827) {
            return 754; // 1.16.4-pre1, pre2, rc1 -> 1.16.4/1.16.5
        }
        if (protocol == 1073741834) {
            return 754; // 1.16.5-rc1 -> 1.16.4/1.16.5
        }
        return -1;
    }
}
