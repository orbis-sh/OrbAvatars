package sh.orbis.orbavatars.avatar;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.PlayerSkin;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.cosmetics.CosmeticsModule;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.Invulnerable;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSkinComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import org.joml.Vector3d;
import org.joml.Vector3ic;

import java.util.ArrayList;
import java.util.List;

public final class AvatarPreviewService {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    private static final double[][] PLATFORMS = {
        {0.5, 1.2, 1.5}, {2.5, 1.2, 2.5}, {-1.5, 1.2, 2.5}
    };

    public List<Ref<EntityStore>> spawnPreviews(
            Store<EntityStore> store, Vector3ic anchor, Avatar[] avatars) {
        store.assertThread();

        PlayerSkin fallbackSkin = AvatarPreviewSkin.create();
        Model fallbackModel = CosmeticsModule.get().createModel(fallbackSkin);
        if (fallbackModel == null) {
            throw new IllegalStateException("Could not build the avatar preview model");
        }

        List<Ref<EntityStore>> previews = new ArrayList<>();

        try {
            for (int i = 0; i < PLATFORMS.length; i++) {
                double[] platform = PLATFORMS[i];
                PlayerSkin skin = fallbackSkin;
                Model model = fallbackModel;

                if (avatars != null && i < avatars.length && avatars[i] != null) {
                    PlayerSkin savedSkin = tryDecodeSkin(avatars[i]);
                    if (savedSkin != null) {
                        Model savedModel = CosmeticsModule.get().createModel(savedSkin);
                        if (savedModel != null) {
                            skin = savedSkin;
                            model = savedModel;
                            LOGGER.atInfo().log(
                                    "Preview slot %d using saved avatar '%s' (undertop=%s,"
                                            + " overtop=%s, pants=%s)",
                                    i,
                                    avatars[i].name,
                                    savedSkin.undertop,
                                    savedSkin.overtop,
                                    savedSkin.pants);
                        } else {
                            LOGGER.atWarning().log(
                                    "Saved avatar '%s' skin failed model validation;"
                                            + " falling back to placeholder",
                                    avatars[i].name);
                        }
                    }
                }

                Vector3d position =
                        new Vector3d(
                                anchor.x() + platform[0],
                                anchor.y() + platform[1],
                                anchor.z() + platform[2]);
                Rotation3f rotation = new Rotation3f(0, 0, 0);

                Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
                holder.ensureComponent(EntityStore.REGISTRY.getNonSerializedComponentType());
                holder.addComponent(UUIDComponent.getComponentType(), UUIDComponent.randomUUID());
                holder.addComponent(
                        NetworkId.getComponentType(),
                        new NetworkId(store.getExternalData().takeNextNetworkId()));
                holder.addComponent(
                        TransformComponent.getComponentType(),
                        new TransformComponent(position, rotation));
                holder.addComponent(HeadRotation.getComponentType(), new HeadRotation(rotation));
                holder.addComponent(ModelComponent.getComponentType(), new ModelComponent(model));
                holder.addComponent(
                        PlayerSkinComponent.getComponentType(),
                        new PlayerSkinComponent(skin.clone()));
                holder.addComponent(
                        BoundingBox.getComponentType(), new BoundingBox(model.getBoundingBox()));
                holder.addComponent(Invulnerable.getComponentType(), Invulnerable.INSTANCE);

                Ref<EntityStore> preview = store.addEntity(holder, AddReason.SPAWN);
                if (preview == null) {
                    throw new IllegalStateException(
                            "Hytale removed the avatar preview during entity creation at "
                                    + position);
                }

                previews.add(preview);
            }

            return List.copyOf(previews);
        } catch (RuntimeException error) {
            for (Ref<EntityStore> preview : previews) {
                if (preview.isValid()) {
                    try {
                        store.removeEntity(preview, RemoveReason.REMOVE);
                    } catch (RuntimeException cleanupError) {
                        error.addSuppressed(cleanupError);
                    }
                }
            }

            throw error;
        }
    }

    public void updatePreviewSkin(
            Store<EntityStore> store, Ref<EntityStore> previewRef, PlayerSkin skin) {
        if (previewRef == null || !previewRef.isValid() || skin == null) return;

        store.assertThread();

        var model = CosmeticsModule.get().createModel(skin);
        if (model == null) return;

        PlayerSkinComponent skinComponent = new PlayerSkinComponent(skin.clone());
        skinComponent.setNetworkOutdated();

        store.putComponent(previewRef, PlayerSkinComponent.getComponentType(), skinComponent);
        store.putComponent(
                previewRef, ModelComponent.getComponentType(), new ModelComponent(model));
    }

    private static PlayerSkin tryDecodeSkin(Avatar avatar) {
        if (avatar.appearance == null) return null;

        try {
            return AvatarService.decodeAppearance(avatar.appearance);
        } catch (RuntimeException error) {
            LOGGER.atWarning().withCause(error).log(
                    "Couldn't decode saved appearance for avatar %s", avatar.ID);
            return null;
        }
    }
}
