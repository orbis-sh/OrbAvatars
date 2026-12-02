package sh.orbis.orbavatars.spawn;

import com.hypixel.hytale.builtin.instances.InstancesPlugin;
import com.hypixel.hytale.builtin.instances.config.InstanceWorldConfig;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.spawn.GlobalSpawnProvider;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import org.joml.Vector3i;

import sh.orbis.orbavatars.OrbAvatarsPlugin;
import sh.orbis.orbavatars.prefab.PrefabService;
import sh.orbis.orbavatars.selection.AvatarSelectionSession;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class SpawnService {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final String TEMPLATE = "Defaults/Default_Flat";
    private static final Vector3i ROOM_ANCHOR = new Vector3i(0, 79, 0);
    private final PrefabService prefabService = new PrefabService();

    public Vector3i getRoomAnchor() {
        return new Vector3i(ROOM_ANCHOR);
    }

    public void teleportPlayer(
            AvatarSelectionSession session,
            Ref<EntityStore> playerRef,
            ComponentAccessor<EntityStore> store,
            UUID playerId,
            World currentWorld,
            Transform returnPoint,
            Runnable onLoadFailed) {
        InstancesPlugin plugin = InstancesPlugin.get();
        String instanceName = session.getInstanceName();

        CompletableFuture<World> worldFuture =
                plugin.spawnInstance(
                                TEMPLATE,
                                instanceName,
                                currentWorld,
                                returnPoint,
                                config -> {
                                    config.setDeleteOnRemove(true);
                                    config.setDeleteOnUniverseStart(true);
                                    config.setSpawnProvider(
                                            new GlobalSpawnProvider(
                                                    new Transform(
                                                            0.5, 80, -3.5, 0, (float) Math.PI, 0)));
                                })
                        .thenCompose(
                                world -> {
                                    UUID worldId = world.getWorldConfig().getUuid();

                                    if (!session.setInstanceWorldId(worldId)) {
                                        removeWhenEmpty(session, world);
                                        throw new IllegalStateException(
                                                "Selection session has ended.");
                                    }

                                    return prefabService
                                            .pasteSelectionRoom(world, ROOM_ANCHOR)
                                            .thenApply(
                                                    ignored -> {
                                                        if (session.getState()
                                                                != AvatarSelectionSession.State
                                                                        .LOADING) {
                                                            throw new IllegalStateException(
                                                                    "Selection session has ended.");
                                                        }
                                                        return world;
                                                    })
                                            .whenComplete(
                                                    (readyWorld, error) -> {
                                                        if (error != null)
                                                            removeWhenEmpty(session, world);
                                                    });
                                })
                        .whenComplete(
                                (readyWorld, error) -> {
                                    if (error != null) {
                                        LOGGER.atWarning().withCause(error).log(
                                                "Failed to prepare selection instance for"
                                                        + " player %s",
                                                playerId);
                                        if (onLoadFailed != null) onLoadFailed.run();
                                    }
                                });

        InstancesPlugin.teleportPlayerToLoadingInstance(playerRef, store, worldFuture, null);
    }

    public void removeWhenEmpty(AvatarSelectionSession session, World world) {
        if (world == null || !session.getInstanceName().equals(world.getName())) return;
        world.execute(
                () -> {
                    if (!session.getInstanceName().equals(world.getName())) return;

                    InstanceWorldConfig instance = InstanceWorldConfig.get(world.getWorldConfig());
                    if (instance == null || !TEMPLATE.equals(instance.getInstanceName())) return;

                    UUID recordedId = session.getInstanceWorldId();
                    if (recordedId != null && !recordedId.equals(world.getWorldConfig().getUuid()))
                        return;

                    InstancesPlugin.safeRemoveInstance(world);
                });
    }

    public boolean returnPlayer(
            AvatarSelectionSession session, Ref<EntityStore> ref, Store<EntityStore> store) {
        World instanceWorld = store.getExternalData().getWorld();
        CompletableFuture<Void> exitFuture;

        try {
            exitFuture = InstancesPlugin.exitInstance(ref, store);
        } catch (RuntimeException error) {
            session.cancelReturning();
            LOGGER.atWarning().withCause(error).log(
                    "Failed to exit selection instance for player %s", session.getPlayerId());
            return false;
        }

        exitFuture.whenComplete(
                (ignored, error) -> {
                    if (error == null) {
                        removeWhenEmpty(session, instanceWorld);
                        return;
                    }

                    LOGGER.atWarning().withCause(error).log(
                            "Async exit from selection instance failed for player %s",
                            session.getPlayerId());

                    instanceWorld.execute(
                            () -> {
                                if (!ref.isValid() || !session.cancelReturning()) return;

                                PlayerRef playerRef =
                                        store.getComponent(ref, PlayerRef.getComponentType());
                                Player entity = store.getComponent(ref, Player.getComponentType());
                                if (playerRef == null || entity == null) return;

                                playerRef.sendMessage(
                                        Message.raw(
                                                "Couldn't return to the world. Check the server"
                                                        + " logs."));
                                entity.getPageManager()
                                        .openCustomPage(
                                                ref,
                                                store,
                                                OrbAvatarsPlugin.instance.createAvatarSelectPage(
                                                        playerRef));
                            });
                });

        return true;
    }
}
