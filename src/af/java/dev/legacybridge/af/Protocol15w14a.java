package dev.legacybridge.af;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.minecraft.entitydata.types.EntityDataTypes1_8;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.protocol.AbstractProtocol;
import com.viaversion.viaversion.api.protocol.packet.ClientboundPacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.ServerboundPacketType;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v1_8to1_9.packet.ClientboundPackets1_8;
import com.viaversion.viaversion.protocols.v1_8to1_9.packet.ServerboundPackets1_8;
import com.viaversion.viaversion.rewriter.ItemRewriter;
import java.util.List;

/** ViaVersion protocol for the April Fools 15w14a snapshot (protocol 48), based on 1.8.9. */
public final class Protocol15w14a extends AbstractProtocol<ClientboundPackets1_8, ClientboundPackets1_8, ServerboundPackets1_8, ServerboundPackets1_8> {
    public static final int SERVER_ID = 398;
    public static final int CLIENT_ID = 346;
    private final Items items = new Items(this);

    public Protocol15w14a() {
        super(ClientboundPackets1_8.class, ClientboundPackets1_8.class, ServerboundPackets1_8.class, ServerboundPackets1_8.class);
    }

    @Override
    protected void registerPackets() {
        items.registerSetContent(ClientboundPackets1_8.CONTAINER_SET_CONTENT);
        items.registerSetSlot(ClientboundPackets1_8.CONTAINER_SET_SLOT);
        items.registerSetCreativeModeSlot(ServerboundPackets1_8.SET_CREATIVE_MODE_SLOT);
        items.registerContainerClick(ServerboundPackets1_8.CONTAINER_CLICK);
        registerClientbound(ClientboundPackets1_8.SET_EQUIPPED_ITEM, wrapper -> {
            wrapper.passthrough(Types.VAR_INT);
            wrapper.passthrough(Types.SHORT);
            Item item = wrapper.passthrough(Types.ITEM1_8);
            if (item != null) {
                swap(item, SERVER_ID, CLIENT_ID);
            }
        });
        registerClientbound(ClientboundPackets1_8.SET_ENTITY_DATA, wrapper -> {
            wrapper.passthrough(Types.VAR_INT);
            List<EntityData> data = wrapper.passthrough(Types.ENTITY_DATA_LIST1_8);
            for (EntityData entry : data) {
                if (entry.dataType() == EntityDataTypes1_8.ITEM) {
                    Item item = (Item) entry.value();
                    if (item != null) {
                        swap(item, SERVER_ID, CLIENT_ID);
                    }
                }
            }
        });
        registerServerbound(ServerboundPackets1_8.USE_ITEM_ON, wrapper -> {
            wrapper.passthrough(Types.BLOCK_POSITION1_8);
            wrapper.passthrough(Types.BYTE);
            Item item = wrapper.passthrough(Types.ITEM1_8);
            if (item != null) {
                swap(item, CLIENT_ID, SERVER_ID);
            }
        });
    }

    static void swap(Item item, int from, int to) {
        if (item.identifier() == from) {
            item.setIdentifier(to);
        }
    }

    private static final class Items extends ItemRewriter<ClientboundPackets1_8, ServerboundPackets1_8, Protocol15w14a> {
        Items(Protocol15w14a protocol) {
            super(protocol, Types.ITEM1_8, Types.ITEM1_8_SHORT_ARRAY);
        }

        @Override
        public Item handleItemToClient(UserConnection connection, Item item) {
            if (item != null) {
                swap(item, SERVER_ID, CLIENT_ID);
            }
            return item;
        }

        @Override
        public Item handleItemToServer(UserConnection connection, Item item) {
            if (item != null) {
                swap(item, CLIENT_ID, SERVER_ID);
            }
            return item;
        }
    }
}
