package sh.orbis.orbavatars.avatar;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.codec.codecs.array.ArrayCodec;
import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import org.bson.BsonDocument;

import sh.orbis.orbavatars.OrbAvatarsPlugin;

import java.util.Arrays;
import java.util.UUID;

public class AvatarStore implements Component<EntityStore> {
    private static final BuilderCodec<Avatar> AVATAR_CODEC =
            BuilderCodec.builder(Avatar.class, Avatar::new)
                    .append(
                            new KeyedCodec<>("Id", Codec.UUID_STRING),
                            (avatar, value) -> avatar.ID = value,
                            avatar -> avatar.ID)
                    .add()
                    .append(
                            new KeyedCodec<>("Name", Codec.STRING),
                            (avatar, value) -> avatar.name = value,
                            avatar -> avatar.name)
                    .add()
                    .append(
                            new KeyedCodec<>("Appearance", Codec.BSON_DOCUMENT),
                            (avatar, value) -> avatar.appearance = value,
                            avatar -> avatar.appearance)
                    .add()
                    .append(
                            new KeyedCodec<>("Inventory", Codec.BSON_DOCUMENT),
                            (avatar, value) -> avatar.inventory = value,
                            avatar -> avatar.inventory)
                    .add()
                    .build();

    public static final BuilderCodec<AvatarStore> CODEC =
            BuilderCodec.builder(AvatarStore.class, AvatarStore::new)
                    .append(
                            new KeyedCodec<>("Version", Codec.INTEGER),
                            (store, value) -> store.version = value,
                            store -> store.version)
                    .add()
                    .append(
                            new KeyedCodec<>("ActiveAvatarId", Codec.UUID_STRING),
                            (store, value) -> store.activeAvatarId = value,
                            store -> store.activeAvatarId)
                    .add()
                    .append(
                            new KeyedCodec<>(
                                    "Avatars", new ArrayCodec<>(AVATAR_CODEC, Avatar[]::new)),
                            (store, value) -> store.avatars = value,
                            store -> store.avatars)
                    .add()
                    .build();

    private int version = 1;
    private UUID activeAvatarId;
    private Avatar[] avatars = new Avatar[0];

    public static ComponentType<EntityStore, AvatarStore> getComponentType() {
        return OrbAvatarsPlugin.instance.getAvatarStoreComponent();
    }

    @Override
    public AvatarStore clone() {
        AvatarStore copy = new AvatarStore();
        copy.version = version;
        copy.activeAvatarId = activeAvatarId;
        copy.avatars = avatars == null ? new Avatar[0] : new Avatar[avatars.length];

        if (avatars != null) {
            for (int i = 0; i < avatars.length; i++) {
                Avatar original = avatars[i];
                if (original == null) continue;

                Avatar avatar = new Avatar();
                avatar.ID = original.ID;
                avatar.name = original.name;
                avatar.appearance =
                        original.appearance == null ? null : original.appearance.clone();
                avatar.inventory = original.inventory == null ? null : original.inventory.clone();
                copy.avatars[i] = avatar;
            }
        }

        return copy;
    }

    public UUID getActiveAvatarId() {
        return activeAvatarId;
    }

    public Avatar[] getAvatars() {
        return clone().avatars;
    }

    public Avatar getAvatar(int index) {
        return clone().avatars[index];
    }

    public void updateAppearance(UUID avatarId, BsonDocument appearance) {
        if (avatarId == null) {
            throw new IllegalArgumentException("Avatar ID is required.");
        }
        if (appearance == null) {
            throw new IllegalArgumentException("Avatar appearance is required.");
        }

        Avatar target = findAvatar(avatarId);
        if (target == null) {
            throw new IllegalArgumentException("Avatar not found: " + avatarId);
        }

        target.appearance = appearance.clone();
    }

    public void activateAvatar(UUID targetId, BsonDocument outgoingInventorySnapshot) {
        if (targetId == null) {
            throw new IllegalArgumentException("Avatar ID is required.");
        }

        Avatar target = findAvatar(targetId);
        if (target == null) {
            throw new IllegalArgumentException("Avatar not found: " + targetId);
        }

        if (targetId.equals(activeAvatarId)) {
            return;
        }

        if (activeAvatarId != null) {
            Avatar outgoing = findAvatar(activeAvatarId);
            if (outgoing != null) {
                if (outgoingInventorySnapshot == null) {
                    throw new IllegalArgumentException(
                            "Outgoing avatar requires an inventory snapshot.");
                }
                outgoing.inventory = outgoingInventorySnapshot.clone();
            }
        }

        target.inventory = null;
        activeAvatarId = target.ID;
    }

    private Avatar findAvatar(UUID id) {
        if (avatars == null) return null;

        for (Avatar avatar : avatars) {
            if (avatar != null && id.equals(avatar.ID)) {
                return avatar;
            }
        }
        return null;
    }

    public void addAvatar(Avatar avatar) {
        if (avatar == null) {
            throw new IllegalArgumentException("Avatar is required.");
        }
        if (avatar.ID == null) {
            throw new IllegalArgumentException("Avatar ID is required.");
        }
        if (avatar.name == null || avatar.name.isBlank()) {
            throw new IllegalArgumentException("Avatar name is required.");
        }
        if (avatar.appearance == null) {
            throw new IllegalArgumentException("Avatar appearance is required.");
        }

        for (Avatar existing : avatars) {
            if (existing.ID.equals(avatar.ID)) {
                throw new IllegalArgumentException("Avatar ID already exists.");
            }
        }

        boolean firstAvatar = avatars.length == 0;

        if (firstAvatar && avatar.inventory != null) {
            throw new IllegalArgumentException("The first avatar uses the live player inventory.");
        }
        if (!firstAvatar && avatar.inventory == null) {
            throw new IllegalArgumentException("An inactive avatar needs an inventory snapshot.");
        }

        Avatar saved = new Avatar();
        saved.ID = avatar.ID;
        saved.name = avatar.name;
        saved.appearance = avatar.appearance == null ? null : avatar.appearance.clone();
        saved.inventory = avatar.inventory == null ? null : avatar.inventory.clone();

        Avatar[] updated = Arrays.copyOf(avatars, avatars.length + 1);
        updated[avatars.length] = saved;
        avatars = updated;

        if (firstAvatar) {
            activeAvatarId = saved.ID;
        }
    }
}
