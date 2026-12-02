package sh.orbis.orbavatars.avatar;

import com.hypixel.hytale.codec.EmptyExtraInfo;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.inventory.SetActiveSlot;
import com.hypixel.hytale.server.core.inventory.ActiveSlotInventoryComponent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import org.bson.BsonDocument;
import org.bson.BsonValue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class AvatarInventory {
    public static final Section<InventoryComponent.Storage> STORAGE =
            new Section<>(
                    "StorageInventory",
                    InventoryComponent.Storage.CODEC,
                    () ->
                            new InventoryComponent.Storage(
                                    InventoryComponent.DEFAULT_STORAGE_CAPACITY),
                    InventoryComponent.Storage::getComponentType);

    public static final Section<InventoryComponent.Armor> ARMOR =
            new Section<>(
                    "ArmorInventory",
                    InventoryComponent.Armor.CODEC,
                    () -> new InventoryComponent.Armor(InventoryComponent.DEFAULT_ARMOR_CAPACITY),
                    InventoryComponent.Armor::getComponentType);

    public static final Section<InventoryComponent.Hotbar> HOTBAR =
            new Section<>(
                    "HotbarInventory",
                    InventoryComponent.Hotbar.CODEC,
                    () -> new InventoryComponent.Hotbar(InventoryComponent.DEFAULT_HOTBAR_CAPACITY),
                    InventoryComponent.Hotbar::getComponentType);

    public static final Section<InventoryComponent.Utility> UTILITY =
            new Section<>(
                    "UtilityInventory",
                    InventoryComponent.Utility.CODEC,
                    () ->
                            new InventoryComponent.Utility(
                                    InventoryComponent.DEFAULT_UTILITY_CAPACITY),
                    InventoryComponent.Utility::getComponentType);

    public static final Section<InventoryComponent.Tool> TOOL =
            new Section<>(
                    "ToolInventory",
                    InventoryComponent.Tool.CODEC,
                    () -> new InventoryComponent.Tool(InventoryComponent.DEFAULT_TOOLS_CAPACITY),
                    InventoryComponent.Tool::getComponentType);

    public static final Section<InventoryComponent.Backpack> BACKPACK =
            new Section<>(
                    "BackpackInventory",
                    InventoryComponent.Backpack.CODEC,
                    () -> new InventoryComponent.Backpack((short) 0),
                    InventoryComponent.Backpack::getComponentType);

    public static final Section<InventoryComponent.AbilitySlots> ABILITY_SLOTS =
            new Section<>(
                    "AbilitySlotsInventory",
                    InventoryComponent.AbilitySlots.CODEC,
                    () ->
                            new InventoryComponent.AbilitySlots(
                                    InventoryComponent.DEFAULT_ABILITIES_CAPACITY),
                    InventoryComponent.AbilitySlots::getComponentType);

    public static final Section<InventoryComponent.RuneBag> RUNE_BAG =
            new Section<>(
                    "RuneBagInventory",
                    InventoryComponent.RuneBag.CODEC,
                    () ->
                            new InventoryComponent.RuneBag(
                                    InventoryComponent.DEFAULT_RUNE_BAG_CAPACITY),
                    InventoryComponent.RuneBag::getComponentType);

    public static final List<Section<?>> SECTIONS =
            List.of(STORAGE, ARMOR, HOTBAR, UTILITY, TOOL, BACKPACK, ABILITY_SLOTS, RUNE_BAG);

    private AvatarInventory() {}

    record PreparedSection<T extends InventoryComponent>(Section<T> section, T component) {
        void apply(Ref<EntityStore> ref, Store<EntityStore> store, PlayerRef playerRef) {
            section.apply(ref, store, component, playerRef);
        }
    }

    static final class State {
        private final List<PreparedSection<?>> entries;

        private State(List<PreparedSection<?>> entries) {
            this.entries = List.copyOf(entries);
        }

        <T extends InventoryComponent> T get(Section<T> section) {
            for (PreparedSection<?> entry : entries) {
                if (entry.section() == section) {
                    return section.codec.getInnerClass().cast(entry.component());
                }
            }
            return null;
        }
    }

    public static BsonDocument createEmptySnapshot() {
        BsonDocument doc = new BsonDocument();

        for (Section<?> section : SECTIONS) {
            section.encodeDefault(doc);
        }

        return doc;
    }

    public static BsonDocument capture(Ref<EntityStore> ref, Store<EntityStore> store) {
        store.assertThread();

        BsonDocument doc = new BsonDocument();

        for (Section<?> section : SECTIONS) {
            section.capture(ref, store, doc);
        }

        return doc;
    }

    static State decode(BsonDocument doc) {
        List<PreparedSection<?>> entries = new ArrayList<>(SECTIONS.size());

        for (Section<?> section : SECTIONS) {
            entries.add(section.decodePrepared(doc));
        }

        return new State(entries);
    }

    static void apply(Ref<EntityStore> ref, Store<EntityStore> store, State state) {
        store.assertThread();

        if (store.isProcessing()) {
            throw new IllegalStateException(
                    "Cannot replace inventory components during ECS processing.");
        }

        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());

        for (PreparedSection<?> entry : state.entries) {
            entry.apply(ref, store, playerRef);
        }

        InventoryComponent.Combined combined =
                store.getComponent(ref, InventoryComponent.Combined.getComponentType());
        if (combined != null) {
            combined.getInventories().clear();
        }

        EntityStatMap statMap = store.getComponent(ref, EntityStatMap.getComponentType());
        if (statMap != null) {
            statMap.getStatModifiersManager().scheduleRecalculate();
        }
    }

    public static final class Section<T extends InventoryComponent> {
        private final String key;
        private final BuilderCodec<T> codec;
        private final Supplier<T> defaults;
        private final Supplier<ComponentType<EntityStore, T>> componentType;

        private Section(
                String key,
                BuilderCodec<T> codec,
                Supplier<T> defaults,
                Supplier<ComponentType<EntityStore, T>> componentType) {
            this.key = key;
            this.codec = codec;
            this.defaults = defaults;
            this.componentType = componentType;
        }

        public String key() {
            return key;
        }

        private void encodeDefault(BsonDocument target) {
            encode(target, defaults.get());
        }

        private void capture(Ref<EntityStore> ref, Store<EntityStore> store, BsonDocument target) {
            T component = store.getComponent(ref, componentType.get());
            encode(target, component == null ? defaults.get() : component);
        }

        private void encode(BsonDocument target, T component) {
            target.put(key, codec.encode(component, EmptyExtraInfo.EMPTY));
        }

        private PreparedSection<T> decodePrepared(BsonDocument source) {
            return new PreparedSection<>(this, decode(source));
        }

        private T decode(BsonDocument source) {
            BsonValue raw = source.get(key);
            if (raw == null || raw.isNull()) {
                return defaults.get();
            }

            T component = codec.decode(raw, EmptyExtraInfo.EMPTY);
            if (component == null || component.getInventory() == null) {
                throw new IllegalArgumentException("Invalid inventory section: " + key);
            }

            if (component instanceof ActiveSlotInventoryComponent active) {
                int slot = active.getActiveSlot();
                if (slot < InventoryComponent.INACTIVE_SLOT_INDEX
                        || slot >= component.getInventory().getCapacity()) {
                    throw new IllegalArgumentException("Invalid active slot in section: " + key);
                }
            }

            return component;
        }

        private void apply(
                Ref<EntityStore> ref, Store<EntityStore> store, T component, PlayerRef playerRef) {
            component.markDirty();

            if (component instanceof InventoryComponent.Armor armor) {
                armor.setOutdatedEquipment(true);
            }
            if (component instanceof InventoryComponent.Hotbar hotbar) {
                hotbar.setOutdatedEquipment(true);
            }
            if (component instanceof InventoryComponent.Utility utility) {
                utility.setOutdatedEquipment(true);
            }

            store.putComponent(ref, componentType.get(), component);

            if (playerRef != null && component instanceof ActiveSlotInventoryComponent active) {
                playerRef
                        .getPacketHandler()
                        .writeNoCache(
                                new SetActiveSlot(active.getSectionId(), active.getActiveSlot()));
            }
        }
    }
}
