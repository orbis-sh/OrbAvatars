package sh.orbis.orbavatars.avatar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.hypixel.hytale.codec.lookup.Priority;
import com.hypixel.hytale.protocol.PlayerSkin;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.container.EmptyItemContainer;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.inventory.container.SimpleItemContainer;

import org.bson.BsonDocument;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

class AvatarServiceTest {
    @BeforeAll
    static void registerItemContainerCodecs() {
        if (ItemContainer.CODEC.getIdFor(SimpleItemContainer.class) == null) {
            ItemContainer.CODEC.register(
                    Priority.DEFAULT,
                    "Simple",
                    SimpleItemContainer.class,
                    SimpleItemContainer.CODEC);
        }
        if (ItemContainer.CODEC.getIdFor(EmptyItemContainer.class) == null) {
            ItemContainer.CODEC.register(
                    "Empty", EmptyItemContainer.class, EmptyItemContainer.CODEC);
        }
    }

    @Test
    void appearanceRoundTripsThroughBson() {
        PlayerSkin original = AvatarPreviewSkin.create();
        original.undertop = "LongSleeveShirt.Blue";

        BsonDocument encoded = AvatarService.encodeAppearance(original);
        PlayerSkin decoded = AvatarService.decodeAppearance(encoded);

        assertEquals(original, decoded);
    }

    @Test
    void emptyInventorySnapshotRoundTripsAllNativeSections() {
        BsonDocument snapshot = AvatarInventory.createEmptySnapshot();
        AvatarInventory.State decoded = AvatarInventory.decode(snapshot);

        assertEquals(
                InventoryComponent.DEFAULT_STORAGE_CAPACITY,
                decoded.get(AvatarInventory.STORAGE).getInventory().getCapacity());
        assertEquals(
                InventoryComponent.DEFAULT_ARMOR_CAPACITY,
                decoded.get(AvatarInventory.ARMOR).getInventory().getCapacity());
        assertEquals(
                InventoryComponent.DEFAULT_HOTBAR_CAPACITY,
                decoded.get(AvatarInventory.HOTBAR).getInventory().getCapacity());
        assertEquals((byte) 0, decoded.get(AvatarInventory.HOTBAR).getActiveSlot());
        assertEquals(
                InventoryComponent.DEFAULT_UTILITY_CAPACITY,
                decoded.get(AvatarInventory.UTILITY).getInventory().getCapacity());
        assertEquals(
                InventoryComponent.DEFAULT_TOOLS_CAPACITY,
                decoded.get(AvatarInventory.TOOL).getInventory().getCapacity());
        assertEquals((short) 0, decoded.get(AvatarInventory.BACKPACK).getInventory().getCapacity());
        assertEquals(
                InventoryComponent.DEFAULT_ABILITIES_CAPACITY,
                decoded.get(AvatarInventory.ABILITY_SLOTS).getInventory().getCapacity());
        assertEquals(
                InventoryComponent.DEFAULT_RUNE_BAG_CAPACITY,
                decoded.get(AvatarInventory.RUNE_BAG).getInventory().getCapacity());
    }

    @Test
    void activateAvatarSwapsActiveIdAndMovesInventorySnapshots() {
        AvatarStore store = new AvatarStore();
        BsonDocument appearance = AvatarService.encodeAppearance(AvatarPreviewSkin.create());

        Avatar first = new Avatar();
        first.ID = UUID.randomUUID();
        first.name = "First";
        first.appearance = appearance;
        first.inventory = null;
        store.addAvatar(first);

        Avatar second = new Avatar();
        second.ID = UUID.randomUUID();
        second.name = "Second";
        second.appearance = appearance;
        second.inventory = new BsonDocument();
        store.addAvatar(second);

        assertEquals(first.ID, store.getActiveAvatarId());
        assertNull(store.getAvatar(0).inventory);
        assertNotNull(store.getAvatar(1).inventory);

        BsonDocument outgoingSnapshot = new BsonDocument("marker", new org.bson.BsonInt32(1));
        store.activateAvatar(second.ID, outgoingSnapshot);

        assertEquals(second.ID, store.getActiveAvatarId());
        assertEquals(outgoingSnapshot, store.getAvatar(0).inventory);
        assertNull(store.getAvatar(1).inventory);

        store.activateAvatar(second.ID, null);
        assertEquals(second.ID, store.getActiveAvatarId());
        assertNull(store.getAvatar(1).inventory);
    }

    @Test
    void updateAppearanceReplacesSavedAppearanceWithoutTouchingInventory() {
        AvatarStore store = new AvatarStore();

        Avatar first = new Avatar();
        first.ID = UUID.randomUUID();
        first.name = "First";
        first.appearance = AvatarService.encodeAppearance(AvatarPreviewSkin.create());
        first.inventory = null;
        store.addAvatar(first);

        PlayerSkin updatedSkin = AvatarPreviewSkin.create();
        updatedSkin.undertop = "LongSleeveShirt.Red";
        store.updateAppearance(first.ID, AvatarService.encodeAppearance(updatedSkin));

        assertEquals(updatedSkin, AvatarService.decodeAppearance(store.getAvatar(0).appearance));
        assertNull(store.getAvatar(0).inventory);
    }
}
