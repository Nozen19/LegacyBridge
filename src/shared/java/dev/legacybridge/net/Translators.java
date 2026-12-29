package dev.legacybridge.net;

import dev.legacybridge.proto.BlockMap;
import dev.legacybridge.proto.ChatSplit;
import dev.legacybridge.proto.EntityGuard;
import dev.legacybridge.proto.LegacySession;
import dev.legacybridge.proto.Step;
import dev.legacybridge.proto.Step125;
import dev.legacybridge.proto.Step131;
import dev.legacybridge.proto.Step142;
import dev.legacybridge.proto.Step144;
import dev.legacybridge.proto.Step146;
import dev.legacybridge.proto.Step152;
import dev.legacybridge.proto.StringLimits;
import dev.legacybridge.proto.Translator164;
import dev.legacybridge.proto.Wire;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/** Builds the per-protocol translation chain and runs it with reusable session buffers. */
final class Translators {
    private Translators() {
    }

    static List<Step> steps(LegacySession session) {
        if (session.steps != null) {
            return session.steps;
        }
        List<Step> list = new ArrayList<Step>(3);
        int protocol = session.clientProtocol;
        if (protocol <= 61) {
            if (protocol <= 51) {
                int base = protocol >= 18 && protocol <= 21 ? 17 : protocol;
                int[] table = base <= 14 ? BlockMap.TABLE_B173
                        : base == 17 ? BlockMap.TABLE_B18
                        : base <= 23 ? BlockMap.TABLE_11
                        : base <= 29 ? BlockMap.TABLE_125
                        : base <= 39 ? BlockMap.TABLE_131
                        : BlockMap.TABLE_146;
                IntUnaryOperator items;
                if (base <= 14) {
                    items = BlockMap::itemB173;
                } else if (base == 17) {
                    items = BlockMap::itemB18;
                } else if (base <= 22) {
                    items = BlockMap::item10;
                } else if (base <= 23) {
                    items = BlockMap::item11;
                } else if (base <= 29) {
                    items = BlockMap::item125;
                } else if (base <= 39) {
                    items = BlockMap::item131;
                } else if (base <= 47) {
                    items = BlockMap::item142;
                } else if (base <= 49) {
                    items = BlockMap::item144;
                } else {
                    items = BlockMap::item146;
                }
                list.add(new Step152(table, items));
                list.add(new StringLimits());
                if (protocol <= 39) {
                    list.add(new EntityGuard());
                }
                list.add(new Step146());
                if (protocol <= 49) {
                    list.add(new Step144());
                }
                if (protocol <= 47) {
                    list.add(new Step142());
                }
                if (protocol <= 39) {
                    list.add(new Step131());
                }
                if (protocol <= 29) {
                    list.add(new Step125(protocol));
                }
            } else {
                list.add(new Step152());
                list.add(new StringLimits());
            }
        }
        session.steps = list;
        return list;
    }

    static boolean s2c(LegacySession session, ByteBuf in, ByteBuf out) {
        List<Step> steps = steps(session);
        if (steps.isEmpty() || session.state != LegacySession.State.PLAY) {
            return Translator164.s2c(in, out, session);
        }
        ByteBuf current = session.nextScratch(null);
        if (!Translator164.s2c(in, current, session) || !current.isReadable()) {
            current.clear();
            return false;
        }
        for (int i = 0; i < steps.size(); i++) {
            ByteBuf next = session.nextScratch(current);
            boolean ok;
            try {
                ok = steps.get(i).s2c(current, next, session);
            } catch (RuntimeException e) {
                current.clear();
                next.clear();
                throw e;
            }
            current = next;
            if (!ok || !current.isReadable()) {
                current.clear();
                return false;
            }
        }
        if (session.clientProtocol > 29 && current.getUnsignedByte(current.readerIndex()) == 3) {
            splitChat(current, out);
        } else {
            out.writeBytes(current);
        }
        current.clear();
        return true;
    }

    private static void splitChat(ByteBuf in, ByteBuf out) {
        in.readUnsignedByte();
        String message = Wire.readStr16(in);
        for (String line : ChatSplit.split(message)) {
            out.writeByte(3);
            Wire.writeStr16(out, line);
        }
        out.writeBytes(in);
    }

    static boolean c2sPlay(LegacySession session, ByteBuf in, ByteBuf out) {
        if (in.getUnsignedByte(in.readerIndex()) == 1) {
            in.skipBytes(1);
            in.skipBytes(4);
            Wire.skipStr16(in);
            if (session.clientProtocol <= 29) {
                Wire.skipStr16(in);
                in.skipBytes(11);
            } else {
                in.skipBytes(5);
            }
            session.debug("ignored client 0x01 login-shaped packet");
            return false;
        }
        List<Step> steps = steps(session);
        if (steps.isEmpty()) {
            return Translator164.c2sPlay(in, out, session);
        }
        ByteBuf current = in;
        for (int i = steps.size() - 1; i >= 0; i--) {
            Step step = steps.get(i);
            if (!step.hasC2s()) {
                continue;
            }
            ByteBuf next = session.nextScratch(current);
            boolean ok;
            try {
                ok = step.c2s(current, next, session);
            } catch (RuntimeException e) {
                next.clear();
                throw e;
            }
            current = next;
            if (!ok) {
                current.clear();
                return false;
            }
        }
        boolean result = Translator164.c2sPlay(current, out, session);
        if (current != in) {
            current.clear();
        }
        return result;
    }
}
