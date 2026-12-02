package sh.orbis.orbavatars.avatar;

import com.google.gson.Gson;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.PlayerSkin;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.cosmetics.CosmeticsModule;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSkinComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import org.bson.BsonDocument;

import java.util.UUID;

public class AvatarService {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final Gson GSON = new Gson();

    public void createAvatar(Ref<EntityStore> ref, Store<EntityStore> store, String name) {
        store.assertThread();

        AvatarStore avatarStore = store.getComponent(ref, AvatarStore.getComponentType());
        if (avatarStore == null) {
            throw new IllegalStateException("AvatarStore is not available for the player.");
        }

        // we grab the current account skin on the first avatar
        PlayerSkinComponent playerSkinComponent =
                store.getComponent(ref, PlayerSkinComponent.getComponentType());

        if (playerSkinComponent == null || playerSkinComponent.getPlayerSkin() == null) {
            throw new IllegalStateException("Player appearance is not available.");
        }

        boolean firstAvatar = avatarStore.getAvatars().length == 0;
        PlayerSkin playerSkin = playerSkinComponent.getPlayerSkin().clone();

        Avatar avatar = new Avatar();
        avatar.ID = UUID.randomUUID();
        avatar.name = name;
        avatar.appearance = encodeAppearance(playerSkin);
        avatar.inventory = firstAvatar ? null : AvatarInventory.createEmptySnapshot();

        avatarStore.addAvatar(avatar);
        markPlayerNeedsSave(ref, store);
    }

    public void saveActiveAppearance(
            Ref<EntityStore> ref, Store<EntityStore> store, PlayerSkin skin) {
        if (skin == null) return;

        try {
            store.assertThread();

            AvatarStore avatarStore = store.getComponent(ref, AvatarStore.getComponentType());
            if (avatarStore == null) return;

            UUID activeId = avatarStore.getActiveAvatarId();
            if (activeId == null) return;

            avatarStore.updateAppearance(activeId, encodeAppearance(skin));
            markPlayerNeedsSave(ref, store);
        } catch (RuntimeException ex) {
            PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
            UUID playerId = playerRef != null ? playerRef.getUuid() : null;

            LOGGER.atWarning().withCause(ex).log(
                    "Failed to sync active avatar appearance for player %s", playerId);
        }
    }

    public boolean updateAppearance(
            Ref<EntityStore> ref, Store<EntityStore> store, int avatarIdx, PlayerSkin skin) {
        try {
            store.assertThread();

            if (skin == null) {
                throw new IllegalArgumentException("Avatar appearance is required.");
            }

            AvatarStore avatarStore = store.getComponent(ref, AvatarStore.getComponentType());
            if (avatarStore == null) {
                throw new IllegalStateException("AvatarStore is not available for the player.");
            }

            Avatar[] avatars = avatarStore.getAvatars();
            if (avatarIdx < 0 || avatarIdx >= avatars.length) {
                throw new IllegalArgumentException("Invalid avatar index: " + avatarIdx);
            }

            Avatar target = avatars[avatarIdx];
            if (target == null || target.ID == null) {
                throw new IllegalStateException("Selected avatar record is missing.");
            }

            Model model = CosmeticsModule.get().createModel(skin);
            if (model == null) {
                throw new IllegalStateException("Avatar appearance is invalid.");
            }

            avatarStore.updateAppearance(target.ID, encodeAppearance(skin));

            if (target.ID.equals(avatarStore.getActiveAvatarId())) {
                applyAppearance(ref, store, skin, model);
            }

            markPlayerNeedsSave(ref, store);
            return true;
        } catch (RuntimeException ex) {
            PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
            UUID playerId = playerRef != null ? playerRef.getUuid() : null;

            LOGGER.atWarning().withCause(ex).log(
                    "Failed to update appearance for avatar index %d of player %s",
                    avatarIdx, playerId);
            return false;
        }
    }

    public boolean ensureAvatar(Ref<EntityStore> ref, Store<EntityStore> store, int avatarIdx) {
        try {
            store.assertThread();

            AvatarStore avatarStore = store.getComponent(ref, AvatarStore.getComponentType());
            if (avatarStore == null) {
                throw new IllegalStateException("AvatarStore is not available for the player.");
            }

            Avatar[] avatars = avatarStore.getAvatars();
            if (avatarIdx < 0 || avatarIdx >= avatars.length) {
                throw new IllegalArgumentException("Invalid avatar index: " + avatarIdx);
            }

            Avatar target = avatars[avatarIdx];
            if (target == null || target.ID == null) {
                throw new IllegalStateException("Selected avatar record is missing.");
            }

            PlayerSkin targetSkin = decodeAppearance(target.appearance);
            Model targetModel = CosmeticsModule.get().createModel(targetSkin);
            if (targetModel == null) {
                throw new IllegalStateException("Avatar appearance is invalid.");
            }

            boolean switching = !target.ID.equals(avatarStore.getActiveAvatarId());

            if (switching) {
                if (target.inventory == null) {
                    throw new IllegalStateException(
                            "Inactive avatar is missing an inventory snapshot.");
                }

                AvatarInventory.State incomingInventory = AvatarInventory.decode(target.inventory);
                BsonDocument outgoingSnapshot = AvatarInventory.capture(ref, store);

                avatarStore.activateAvatar(target.ID, outgoingSnapshot);
                AvatarInventory.apply(ref, store, incomingInventory);
            }

            applyAppearance(ref, store, targetSkin, targetModel);
            markPlayerNeedsSave(ref, store);
            return true;
        } catch (RuntimeException ex) {
            PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
            UUID playerId = playerRef != null ? playerRef.getUuid() : null;

            LOGGER.atWarning().withCause(ex).log(
                    "Failed to activate avatar index %d for player %s", avatarIdx, playerId);
            return false;
        }
    }

    public static BsonDocument encodeAppearance(PlayerSkin skin) {
        return BsonDocument.parse(GSON.toJson(skin));
    }

    public static PlayerSkin decodeAppearance(BsonDocument doc) {
        if (doc == null) {
            throw new IllegalStateException("Avatar appearance is missing.");
        }

        PlayerSkin skin = GSON.fromJson(doc.toJson(), PlayerSkin.class);
        if (skin == null) {
            throw new IllegalStateException("Could not decode avatar appearance.");
        }

        return skin;
    }

    private static void applyAppearance(
            Ref<EntityStore> ref, Store<EntityStore> store, PlayerSkin skin, Model model) {
        PlayerSkinComponent skinComponent = new PlayerSkinComponent(skin.clone());
        skinComponent.setNetworkOutdated();

        store.putComponent(ref, PlayerSkinComponent.getComponentType(), skinComponent);
        store.putComponent(ref, ModelComponent.getComponentType(), new ModelComponent(model));
    }

    private static void markPlayerNeedsSave(Ref<EntityStore> ref, Store<EntityStore> store) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player != null) {
            player.markNeedsSave();
        }
    }
}
