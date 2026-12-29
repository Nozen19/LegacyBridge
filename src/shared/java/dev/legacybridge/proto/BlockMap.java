package dev.legacybridge.proto;

/** Block and item ID tables used to move old clients forward to the 1.6.4 / 1.7.6 formats. */
public final class BlockMap {
    private static final int[] MAP = new int[256];
    public static final int[] TABLE_152 = new int[256];
    public static final int[] TABLE_146 = new int[256];
    public static final int[] TABLE_131 = new int[256];
    public static final int[] TABLE_125 = new int[256];
    public static final int[] TABLE_11 = new int[256];
    public static final int[] TABLE_B173 = new int[256];
    public static final int[] TABLE_B18 = new int[256];
    public static final int[] TABLE_164 = MAP;

    private BlockMap() {
    }

    static {
        for (int i = 0; i < MAP.length; i++) {
            MAP[i] = i;
        }
        MAP[95] = 20;
        MAP[160] = 102;
        MAP[161] = 18;
        MAP[162] = 17;
        MAP[163] = 53;
        MAP[164] = 53;
        MAP[174] = 79;
        MAP[175] = 31;

        System.arraycopy(MAP, 0, TABLE_152, 0, 256);
        TABLE_152[159] = 82;
        TABLE_152[170] = 35;
        TABLE_152[171] = 72;
        TABLE_152[172] = 82;
        TABLE_152[173] = 49;
        for (int i = 159; i < 256; i++) {
            if (TABLE_152[i] > 158) {
                TABLE_152[i] = 1;
            }
        }

        System.arraycopy(TABLE_152, 0, TABLE_146, 0, 256);
        TABLE_146[146] = 54;
        TABLE_146[147] = 70;
        TABLE_146[148] = 70;
        TABLE_146[149] = 93;
        TABLE_146[150] = 93;
        TABLE_146[151] = 44;
        TABLE_146[152] = 41;
        TABLE_146[153] = 87;
        TABLE_146[154] = 42;
        TABLE_146[155] = 24;
        TABLE_146[156] = 128;
        TABLE_146[157] = 27;
        TABLE_146[158] = 23;

        System.arraycopy(TABLE_146, 0, TABLE_131, 0, 256);
        TABLE_131[137] = 1;
        TABLE_131[138] = 20;
        TABLE_131[139] = 85;
        TABLE_131[140] = 0;
        TABLE_131[141] = 59;
        TABLE_131[142] = 59;
        TABLE_131[143] = 77;
        TABLE_131[144] = 0;
        TABLE_131[145] = 42;

        System.arraycopy(TABLE_131, 0, TABLE_125, 0, 256);
        TABLE_125[126] = 44;
        TABLE_125[127] = 0;
        TABLE_125[128] = 67;
        TABLE_125[129] = 15;
        TABLE_125[130] = 54;
        TABLE_125[131] = 0;
        TABLE_125[132] = 0;
        TABLE_125[133] = 42;
        TABLE_125[134] = 53;
        TABLE_125[135] = 53;
        TABLE_125[136] = 53;

        System.arraycopy(TABLE_125, 0, TABLE_11, 0, 256);
        TABLE_11[123] = 89;
        TABLE_11[124] = 89;

        System.arraycopy(TABLE_11, 0, TABLE_B173, 0, 256);
        TABLE_B173[97] = 1;
        TABLE_B173[98] = 1;
        TABLE_B173[99] = 5;
        TABLE_B173[100] = 5;
        TABLE_B173[101] = 20;
        TABLE_B173[102] = 20;
        TABLE_B173[103] = 86;
        TABLE_B173[104] = 0;
        TABLE_B173[105] = 0;
        TABLE_B173[106] = 0;
        TABLE_B173[107] = 85;
        TABLE_B173[108] = 67;
        TABLE_B173[109] = 67;
        TABLE_B173[110] = 3;
        TABLE_B173[111] = 0;
        TABLE_B173[112] = 87;
        TABLE_B173[113] = 85;
        TABLE_B173[114] = 67;
        TABLE_B173[115] = 0;
        TABLE_B173[116] = 58;
        TABLE_B173[117] = 0;
        TABLE_B173[118] = 0;
        TABLE_B173[119] = 0;
        TABLE_B173[120] = 1;
        TABLE_B173[121] = 1;
        TABLE_B173[122] = 0;

        System.arraycopy(TABLE_11, 0, TABLE_B18, 0, 256);
        for (int i = 110; i <= 122; i++) {
            TABLE_B18[i] = TABLE_B173[i];
        }
    }

    public static int item146(int id) {
        if (id >= 0 && id < 256) {
            return TABLE_146[id];
        }
        switch (id) {
            case 404:
                return 356;
            case 405:
            case 406:
                return 336;
            case 407:
            case 408:
                return 328;
            default:
                return item152(id);
        }
    }

    public static int item144(int id) {
        switch (id) {
            case 401:
                return 289;
            case 402:
                return 348;
            case 403:
                return 340;
            default:
                return item146(id);
        }
    }

    public static int item142(int id) {
        return id >= 2267 && id < 4096 ? 2256 : item144(id);
    }

    public static int item131(int id) {
        if (id >= 0 && id < 256) {
            return TABLE_131[id];
        }
        switch (id) {
            case 389:
                return 321;
            case 390:
                return 336;
            case 391:
            case 392:
            case 393:
            case 396:
            case 400:
                return 297;
            case 394:
                return 367;
            case 395:
                return 358;
            case 397:
                return 352;
            case 398:
                return 346;
            case 399:
                return 348;
            case 422:
                return 287;
            default:
                return id >= 2267 && id < 4096 ? 2256 : item142(id);
        }
    }

    public static int item125(int id) {
        if (id >= 0 && id < 256) {
            return TABLE_125[id];
        }
        switch (id) {
            case 386:
            case 387:
                return 340;
            case 388:
                return 264;
            default:
                return item131(id);
        }
    }

    public static int item11(int id) {
        if (id >= 0 && id < 256) {
            return TABLE_11[id];
        }
        switch (id) {
            case 384:
                return 374;
            case 385:
                return 289;
            default:
                return item125(id);
        }
    }

    public static int item10(int id) {
        return id == 383 ? 352 : item11(id);
    }

    public static int itemB173(int id) {
        if (id >= 0 && id < 256) {
            return TABLE_B173[id];
        }
        switch (id) {
            case 360:
                return 357;
            case 361:
            case 362:
                return 295;
            case 363:
            case 365:
            case 367:
                return 319;
            case 364:
            case 366:
                return 320;
            case 368:
                return 332;
            default:
                int mapped = item10(id);
                if (mapped >= 369 && mapped < 2256) {
                    return 280;
                }
                return mapped > 2257 ? 2256 : mapped;
        }
    }

    public static int itemB18(int id) {
        if (id >= 0 && id < 256) {
            return TABLE_B18[id];
        }
        if (id >= 360 && id <= 368) {
            return id;
        }
        int mapped = item10(id);
        if (mapped >= 369 && mapped < 2256) {
            return 280;
        }
        return mapped > 2257 ? 2256 : mapped;
    }

    public static int item152(int id) {
        if (id >= 0 && id < 256) {
            return TABLE_152[id];
        }
        switch (id) {
            case 417:
            case 418:
            case 419:
                return 280;
            case 420:
                return 287;
            case 421:
                return 339;
            default:
                return id;
        }
    }

    public static int damage(int protocol, int itemId, int damage) {
        if (protocol <= 28) {
            if ((itemId == 5 && damage == 3) || (itemId == 24 && (damage == 1 || damage == 2))) {
                return 0;
            }
        }
        if (protocol <= 23 && damage == 3 && (itemId == 6 || itemId == 17 || itemId == 18 || itemId == 98)) {
            return 0;
        }
        return damage;
    }

    public static int map(int[] table, int id) {
        return id >= 0 && id < 256 ? table[id] : id;
    }

    public static int block(int id) {
        return id >= 0 && id < 256 ? MAP[id] : id;
    }

    public static int itemTo164(int id) {
        return id >= 0 && id < 256 ? MAP[id] : id;
    }

    public static boolean isRemapped(int id) {
        return id >= 0 && id < 256 && MAP[id] != id;
    }
}
