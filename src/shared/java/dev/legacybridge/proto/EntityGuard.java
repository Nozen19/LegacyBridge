package dev.legacybridge.proto;

import io.netty.buffer.ByteBuf;

/** Drops entity packets that the older client never saw spawn. */
public final class EntityGuard implements Step {
    private static boolean living(LegacySession session, int entityId) {
        Integer kind = session.kinds.get(entityId);
        return entityId == session.entityId || kind != null && kind < 1000;
    }

    private static boolean player(LegacySession session, int entityId) {
        return entityId == session.entityId || Integer.valueOf(-1).equals(session.kinds.get(entityId));
    }

    @Override
    public boolean c2s(ByteBuf in, ByteBuf out, LegacySession session) {
        throw new IllegalStateException("not used for client packets");
    }

    @Override
    public boolean hasC2s() {
        return false;
    }

    @Override
    public boolean s2c(ByteBuf in, ByteBuf out, LegacySession session) {
        int id = in.getUnsignedByte(in.readerIndex());
        int entityId = in.readableBytes() >= 5 ? in.getInt(in.readerIndex() + 1) : 0;
        boolean keep = true;
        switch (id) {
            case 5:
                keep = living(session, entityId);
                break;
            case 17:
                keep = player(session, entityId);
                break;
            case 18: {
                int kind = in.getUnsignedByte(in.readerIndex() + 5);
                switch (kind) {
                    case 1:
                        keep = living(session, entityId);
                        break;
                    case 2:
                    case 6:
                    case 7:
                        keep = session.kinds.containsKey(entityId) || entityId == session.entityId;
                        break;
                    default:
                        keep = player(session, entityId);
                        break;
                }
                break;
            }
            case 22: {
                int target = in.getInt(in.readerIndex() + 5);
                keep = !session.kinds.containsKey(target) || living(session, target);
                break;
            }
            case 41:
            case 42:
                keep = living(session, entityId);
                break;
            default:
                break;
        }
        if (!keep) {
            session.debug("EntityGuard dropped packet 0x" + Integer.toHexString(id) + " for entity " + entityId + " (" + session.kinds.get(entityId) + ")");
            return false;
        }
        out.writeBytes(in);
        return true;
    }
}
