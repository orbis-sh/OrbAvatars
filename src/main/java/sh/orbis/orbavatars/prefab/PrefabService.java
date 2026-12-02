package sh.orbis.orbavatars.prefab;

import com.hypixel.hytale.server.core.asset.type.blocktype.config.Rotation;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.prefab.PrefabRotation;
import com.hypixel.hytale.server.core.prefab.PrefabStore;
import com.hypixel.hytale.server.core.prefab.selection.buffer.PrefabBufferUtil;
import com.hypixel.hytale.server.core.prefab.selection.buffer.impl.IPrefabBuffer;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.util.PrefabUtil;

import org.joml.Vector3i;
import org.joml.Vector3ic;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.CompletableFuture;

public final class PrefabService {
    private static final String SELECTION_ROOM = "OrbAvatars/SelectionRoom.prefab.json";

    public CompletableFuture<Void> pasteSelectionRoom(World world, Vector3ic position) {
        Objects.requireNonNull(world, "world");
        Vector3i anchor = new Vector3i(Objects.requireNonNull(position, "position"));

        return CompletableFuture.supplyAsync(
                        () -> {
                            Path path = PrefabStore.get().findAssetPrefabPath(SELECTION_ROOM);
                            if (path == null)
                                throw new IllegalStateException(
                                        "Selection room prefab was not found: " + SELECTION_ROOM);
                            IPrefabBuffer prefab = PrefabBufferUtil.getCached(path);
                            if (prefab == null)
                                throw new IllegalStateException(
                                        "Could not load selection room prefab: " + path);
                            return prefab;
                        })
                .thenCompose(
                        prefab ->
                                PrefabUtil.loadPasteRegionAsync(
                                                prefab, world, anchor, PrefabRotation.ROTATION_0, 0)
                                        .thenAcceptAsync(
                                                region ->
                                                        PrefabUtil.paste(
                                                                prefab,
                                                                world,
                                                                anchor,
                                                                Rotation.None,
                                                                new Random(),
                                                                0,
                                                                0,
                                                                region,
                                                                PrefabUtil
                                                                        .NOOP_BLOCK_ENTITY_CONSUMER,
                                                                holder ->
                                                                        holder.putComponent(
                                                                                UUIDComponent
                                                                                        .getComponentType(),
                                                                                UUIDComponent
                                                                                        .randomUUID()),
                                                                world.getEntityStore().getStore()),
                                                world));
    }
}
