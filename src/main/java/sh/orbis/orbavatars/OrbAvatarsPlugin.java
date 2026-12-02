package sh.orbis.orbavatars;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.protocol.packets.interface_.Page;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSkinComponent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import sh.orbis.orbavatars.avatar.Avatar;
import sh.orbis.orbavatars.avatar.AvatarPreviewService;
import sh.orbis.orbavatars.avatar.AvatarService;
import sh.orbis.orbavatars.avatar.AvatarStore;
import sh.orbis.orbavatars.command.AvatarsCommand;
import sh.orbis.orbavatars.command.OrbAvatarsCommand;
import sh.orbis.orbavatars.selection.AvatarSelectionService;
import sh.orbis.orbavatars.selection.SelectionCamera;
import sh.orbis.orbavatars.spawn.SpawnService;
import sh.orbis.orbavatars.ui.AvatarSelectPage;
import sh.orbis.orbwardrobe.OrbWardrobePlugin;
import sh.orbis.orbwardrobe.api.WardrobeApi;

import java.util.List;

public final class OrbAvatarsPlugin extends JavaPlugin {
    private ComponentType<EntityStore, AvatarStore> avatarStoreComponent;
    public static OrbAvatarsPlugin instance;

    private final AvatarService avatarService = new AvatarService();
    private final AvatarPreviewService avatarPreviewService = new AvatarPreviewService();
    private final SpawnService spawnService = new SpawnService();
    private final AvatarSelectionService avatarSelectionService = new AvatarSelectionService();
    private AutoCloseable wardrobeListener;

    public OrbAvatarsPlugin(JavaPluginInit init) {
        super(init);
        instance = this;
    }

    public ComponentType<EntityStore, AvatarStore> getAvatarStoreComponent() {
        return avatarStoreComponent;
    }

    public AvatarService getAvatarService() {
        return avatarService;
    }

    public AvatarPreviewService getAvatarPreviewService() {
        return avatarPreviewService;
    }

    public SpawnService getSpawnService() {
        return spawnService;
    }

    public AvatarSelectionService getAvatarSelectionService() {
        return avatarSelectionService;
    }

    public AvatarSelectPage createAvatarSelectPage(PlayerRef player) {
        WardrobeApi wardrobeApi =
                OrbWardrobePlugin.instance == null ? null : OrbWardrobePlugin.instance.getApi();

        return new AvatarSelectPage(
                player,
                avatarService,
                spawnService,
                wardrobeApi,
                avatarPreviewService,
                avatarSelectionService);
    }

    @Override
    protected void setup() {
        this.avatarStoreComponent =
                this.getEntityStoreRegistry()
                        .registerComponent(
                                AvatarStore.class, "OrbAvatarsAvatarStore", AvatarStore.CODEC);

        getCommandRegistry()
                .registerCommand(new OrbAvatarsCommand(getManifest().getVersion().toString()));
        getCommandRegistry().registerCommand(new AvatarsCommand());

        getEventRegistry()
                .register(
                        PlayerDisconnectEvent.class,
                        event -> {
                            var session =
                                    avatarSelectionService.get(event.getPlayerRef().getUuid());
                            if (session == null || !avatarSelectionService.close(session)) return;

                            var worldId = session.getInstanceWorldId();
                            if (worldId != null) {
                                spawnService.removeWhenEmpty(
                                        session, Universe.get().getWorld(worldId));
                            }
                        });

        getEventRegistry()
                .registerGlobal(
                        PlayerReadyEvent.class,
                        event -> {
                            Ref<EntityStore> ref = event.getPlayerRef();
                            Store<EntityStore> store = ref.getStore();
                            PlayerRef player =
                                    store.getComponent(ref, PlayerRef.getComponentType());

                            if (player == null) return;

                            store.getExternalData()
                                    .getWorld()
                                    .execute(
                                            () -> {
                                                if (!ref.isValid()
                                                        || store.getComponent(
                                                                        ref, avatarStoreComponent)
                                                                != null) return;
                                                Player entity =
                                                        store.getComponent(
                                                                ref, Player.getComponentType());
                                                if (entity == null) return;
                                                store.putComponent(
                                                        ref,
                                                        avatarStoreComponent,
                                                        new AvatarStore());
                                                entity.markNeedsSave();
                                            });

                            var playerId = player.getUuid();

                            TransformComponent transform =
                                    store.getComponent(ref, TransformComponent.getComponentType());
                            if (transform == null) {
                                return;
                            }

                            Transform returnPoint = new Transform(transform.getTransform());

                            var playerSession = avatarSelectionService.get(playerId);

                            if (playerSession == null) {
                                player.sendMessage(
                                        Message.raw(
                                                String.format(
                                                        "welcome back, %s", player.getUsername())));

                                var newSession = avatarSelectionService.start(playerId);
                                if (newSession == null) return;

                                var currentWorld = store.getExternalData().getWorld();
                                getSpawnService()
                                        .teleportPlayer(
                                                newSession,
                                                ref,
                                                store,
                                                playerId,
                                                currentWorld,
                                                returnPoint,
                                                () -> avatarSelectionService.close(newSession));

                                return;
                            }

                            var arrivedSession = playerSession;
                            var world = store.getExternalData().getWorld();
                            var arrivedWorld = world.getWorldConfig().getUuid();

                            world.execute(
                                    () -> {
                                        if (!ref.isValid()
                                                || avatarSelectionService.get(playerId)
                                                        != arrivedSession) return;

                                        if (!arrivedWorld.equals(
                                                arrivedSession.getInstanceWorldId())) {
                                            if (arrivedSession.finishReturning()) {
                                                arrivedSession.setPreviewEntities(List.of());
                                                SelectionCamera.reset(ref, store);

                                                PlayerSkinComponent skinComponent =
                                                        store.getComponent(
                                                                ref,
                                                                PlayerSkinComponent
                                                                        .getComponentType());
                                                if (skinComponent != null) {
                                                    skinComponent.setNetworkOutdated();
                                                }

                                                Player entity =
                                                        store.getComponent(
                                                                ref, Player.getComponentType());
                                                if (entity != null) {
                                                    entity.getPageManager()
                                                            .setPage(ref, store, Page.None);
                                                }
                                            }
                                            return;
                                        }

                                        if (!arrivedSession.startSelecting(arrivedWorld)) return;

                                        Player entity =
                                                store.getComponent(ref, Player.getComponentType());
                                        if (entity == null) return;

                                        AvatarStore avatarStore =
                                                store.getComponent(ref, avatarStoreComponent);
                                        Avatar[] savedAvatars =
                                                avatarStore == null
                                                        ? new Avatar[0]
                                                        : avatarStore.getAvatars();

                                        try {
                                            var previews =
                                                    avatarPreviewService.spawnPreviews(
                                                            store,
                                                            spawnService.getRoomAnchor(),
                                                            savedAvatars);
                                            arrivedSession.setPreviewEntities(previews);
                                        } catch (RuntimeException error) {
                                            getLogger()
                                                    .atWarning()
                                                    .withCause(error)
                                                    .log(
                                                            "Couldn't spawn avatar previews for %s",
                                                            playerId);
                                            player.sendMessage(
                                                    Message.raw(
                                                            "Avatar previews couldn't load. Check"
                                                                    + " the server logs."));
                                        }

                                        SelectionCamera.apply(
                                                ref, store, spawnService.getRoomAnchor());
                                        entity.getPageManager()
                                                .openCustomPage(
                                                        ref, store, createAvatarSelectPage(player));
                                    });
                        });
    }

    @Override
    protected void start() {
        if (OrbWardrobePlugin.instance != null) {
            wardrobeListener =
                    OrbWardrobePlugin.instance
                            .getApi()
                            .onSkinApplied(avatarService::saveActiveAppearance);
        }

        getLogger().atInfo().log("orbavatars %s started", getManifest().getVersion());
    }

    @Override
    protected void shutdown() {
        if (wardrobeListener != null) {
            try {
                wardrobeListener.close();
            } catch (Exception ignored) {
            }
            wardrobeListener = null;
        }
    }
}
