package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;

/** Validates and copies client packets whose layout is shared between the old protocols. */
final class C2sCopy {
    private C2sCopy() {
    }

    static void copy(ByteBuf in, ByteBuf out) {
        int id = in.readUnsignedByte();
        out.writeByte(id);
        switch (id) {
            case 0:
                Spec.copy(in, out, "i");
                break;
            case 3:
                Spec.copy(in, out, "S");
                break;
            case 7:
                Spec.copy(in, out, "iib");
                break;
            case 10:
                Spec.copy(in, out, "z");
                break;
            case 11:
                Spec.copy(in, out, "ddddz");
                break;
            case 12:
                Spec.copy(in, out, "ffz");
                break;
            case 13:
                Spec.copy(in, out, "ddddffz");
                break;
            case 14:
                Spec.copy(in, out, "bibib");
                break;
            case 15:
                Spec.copy(in, out, "ibibIbbb");
                break;
            case 16:
                Spec.copy(in, out, "s");
                break;
            case 18:
                Spec.copy(in, out, "ib");
                break;
            case 19:
                Spec.copy(in, out, "ib");
                break;
            case 101:
                Spec.copy(in, out, "b");
                break;
            case 102:
                Spec.copy(in, out, "bsbsbI");
                break;
            case 106:
                Spec.copy(in, out, "bsz");
                break;
            case 107:
                Spec.copy(in, out, "sI");
                break;
            case 108:
                Spec.copy(in, out, "bb");
                break;
            case 130:
                Spec.copy(in, out, "isiSSSS");
                break;
            case 202:
                Spec.copy(in, out, "bbb");
                break;
            case 203:
                Spec.copy(in, out, "S");
                break;
            case 204:
                Spec.copy(in, out, "Sbbbz");
                break;
            case 205:
                Spec.copy(in, out, "b");
                break;
            case 250:
                Spec.copy(in, out, "SB");
                break;
            case 255:
                Spec.copy(in, out, "S");
                break;
            default:
                throw new Translator164.UnknownPacket(id);
        }
    }
}
