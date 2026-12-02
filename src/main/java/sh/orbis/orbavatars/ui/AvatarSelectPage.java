package sh.orbis.orbavatars.ui;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.PlayerSkin;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSkinComponent;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import sh.orbis.orbavatars.avatar.Avatar;
import sh.orbis.orbavatars.avatar.AvatarPreviewService;
import sh.orbis.orbavatars.avatar.AvatarPreviewSkin;
import sh.orbis.orbavatars.avatar.AvatarService;
import sh.orbis.orbavatars.avatar.AvatarStore;
import sh.orbis.orbavatars.selection.AvatarSelectionService;
import sh.orbis.orbavatars.selection.AvatarSelectionSession;
import sh.orbis.orbavatars.spawn.SpawnService;
import sh.orbis.orbwardrobe.api.WardrobeApi;
import sh.orbis.orbwardrobe.ui.WardrobePanel;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class AvatarSelectPage extends InteractiveCustomUIPage<AvatarSelectPage.Action> {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final long RETURN_DELAY_MS = 150L;

    private Avatar[] avatars = new Avatar[0];
    private int selected = -1;
    private boolean creating;
    private boolean wardrobeOpen;
    private PlayerSkin previewSkin;

    private final AvatarService avatarService;
    private final SpawnService spawnService;
    private final WardrobePanel wardrobePanel;
    private final AvatarPreviewService previewService;
    private final AvatarSelectionService selectionService;

    public AvatarSelectPage(
            PlayerRef player,
            AvatarService avatarService,
            SpawnService spawnService,
            WardrobeApi wardrobeApi,
            AvatarPreviewService previewService,
            AvatarSelectionService selectionService) {
        super(player, CustomPageLifetime.CanDismiss, Action.CODEC);
        this.avatarService = avatarService;
        this.spawnService = spawnService;
        this.wardrobePanel =
                wardrobeApi == null
                        ? new WardrobePanel(null, null)
                        : new WardrobePanel(wardrobeApi.getCatalog(), wardrobeApi.getThumbnails());
        this.previewService = previewService;
        this.selectionService = selectionService;
    }

    @Override
    public void build(
            Ref<EntityStore> ref,
            UICommandBuilder commands,
            UIEventBuilder events,
            Store<EntityStore> store) {
        AvatarStore avatarStore = store.getComponent(ref, AvatarStore.getComponentType());
        avatars = avatarStore == null ? new Avatar[0] : avatarStore.getAvatars();
        selected = resolveInitialSelection(avatarStore);
        previewSkin =
                selected >= 0
                        ? resolveAvatarSkin(avatars[selected], ref, store)
                        : resolveInitialPreviewSkin(ref, store);

        commands.append("Avatars/Select.ui");
        appendAvatarRows(commands, events);

        bind(events, "#WardrobeButton", "wardrobe:toggle");
        bind(events, "#WardrobePanel #CloseButton", "wardrobe:close");
        bind(events, "#NewAvatar", "new");
        bind(events, "#CancelCreate", "cancel");
        bind(events, "#Play", "play");
        bind(events, "#CreateDialog #CloseButton", "cancel");

        events.addEventBinding(
                CustomUIEventBindingType.Activating,
                "#Create",
                EventData.of("Action", "create").append("@Name", "#Name.Value"),
                false);

        updateSelectionState(commands);
        wardrobePanel.rebuild(commands, events, previewSkin);
    }

    @Override
    public void handleDataEvent(Ref<EntityStore> ref, Store<EntityStore> store, Action data) {
        if (data.action == null) return;

        UICommandBuilder commands = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        boolean wardrobeDirty = false;
        boolean eventsDirty = false;

        commands.set("#Status.Text", "");
        commands.set("#CreateStatus.Text", "");

        switch (data.action) {
            case "select" -> {
                int index = parseIndex(data.value);
                if (creating || index < 0 || index >= avatars.length) return;

                selected = index;
                previewSkin = resolveAvatarSkin(avatars[selected], ref, store);
                if (wardrobeOpen) wardrobeDirty = true;
            }

            case "wardrobe:toggle" -> {
                if (creating || selected < 0) return;

                wardrobeOpen = !wardrobeOpen;
                if (wardrobeOpen) wardrobeDirty = true;
            }

            case "wardrobe:close" -> {
                if (creating) return;

                wardrobeOpen = false;
            }

            case "wardrobe:slot" -> {
                if (creating || !wardrobeOpen) return;

                if (wardrobePanel.selectSlot(data.value)) {
                    wardrobeDirty = true;
                }
            }

            case "wardrobe:none" -> {
                if (creating || !wardrobeOpen || selected < 0) return;

                PlayerSkin candidate = wardrobePanel.skinWithNone(previewSkin);
                if (applyAndSaveWardrobeSkin(ref, store, candidate, commands)) {
                    wardrobeDirty = true;
                }
            }

            case "wardrobe:item" -> {
                if (creating || !wardrobeOpen || selected < 0) return;

                int idx = parseIndex(data.value);
                PlayerSkin candidate = wardrobePanel.skinWithItem(previewSkin, idx);
                if (candidate != null
                        && applyAndSaveWardrobeSkin(ref, store, candidate, commands)) {
                    wardrobeDirty = true;
                }
            }

            case "wardrobe:style" -> {
                if (creating || !wardrobeOpen || selected < 0) return;

                int idx = parseIndex(data.value);
                PlayerSkin candidate = wardrobePanel.skinWithStyle(previewSkin, idx);
                if (candidate != null
                        && applyAndSaveWardrobeSkin(ref, store, candidate, commands)) {
                    wardrobeDirty = true;
                }
            }

            case "wardrobe:color" -> {
                if (creating || !wardrobeOpen || selected < 0) return;

                int idx = parseIndex(data.value);
                PlayerSkin candidate = wardrobePanel.skinWithColor(previewSkin, idx);
                if (candidate != null
                        && applyAndSaveWardrobeSkin(ref, store, candidate, commands)) {
                    wardrobeDirty = true;
                }
            }

            case "new" -> {
                if (creating) return;

                creating = true;
                wardrobeOpen = false;
                commands.set("#Name.Value", "");
            }

            case "cancel" -> creating = false;

            case "create" -> {
                if (!creating) return;

                String name = data.name == null ? "" : data.name.strip();
                if (name.isEmpty()
                        || name.length() > 24
                        || name.codePoints().anyMatch(Character::isISOControl)) {
                    commands.set(
                            "#CreateStatus.Text",
                            "Enter a name with 1-24 characters and no control characters.");
                } else {
                    try {
                        avatarService.createAvatar(ref, store, name);

                        AvatarStore avatarStore =
                                store.getComponent(ref, AvatarStore.getComponentType());
                        avatars = avatarStore == null ? new Avatar[0] : avatarStore.getAvatars();
                        selected = avatars.length - 1;
                        creating = false;

                        commands.clear("#AvatarList");
                        appendAvatarRows(commands, events);
                        eventsDirty = true;

                        previewSkin = resolveAvatarSkin(avatars[selected], ref, store);
                        applyPreviewSkin(store);
                    } catch (RuntimeException ex) {
                        LOGGER.atWarning().withCause(ex).log(
                                "Failed to create avatar for player %s", playerRef.getUuid());
                        commands.set(
                                "#CreateStatus.Text",
                                "Couldn't create avatar. Check the server logs.");
                    }
                }
            }

            case "play" -> {
                if (creating || selected < 0) return;

                if (!avatarService.ensureAvatar(ref, store, selected)) {
                    commands.set(
                            "#Status.Text", "Couldn't load that avatar. Check the server logs.");
                    break;
                }

                AvatarSelectionSession session = selectionService.get(playerRef.getUuid());

                if (session != null
                        && session.getState() == AvatarSelectionSession.State.SELECTING) {
                    if (!session.startReturning()) return;

                    close();

                    World instanceWorld = store.getExternalData().getWorld();
                    CompletableFuture.delayedExecutor(RETURN_DELAY_MS, TimeUnit.MILLISECONDS)
                            .execute(
                                    () ->
                                            instanceWorld.execute(
                                                    () -> {
                                                        if (!ref.isValid()
                                                                || selectionService.get(
                                                                                playerRef.getUuid())
                                                                        != session
                                                                || session.getState()
                                                                        != AvatarSelectionSession
                                                                                .State.RETURNING) {
                                                            return;
                                                        }

                                                        if (!spawnService.returnPlayer(
                                                                session, ref, store)) {
                                                            Player entity =
                                                                    store.getComponent(
                                                                            ref,
                                                                            Player
                                                                                    .getComponentType());
                                                            if (entity != null) {
                                                                entity.getPageManager()
                                                                        .openCustomPage(
                                                                                ref, store, this);
                                                            }
                                                        }
                                                    }));

                    return;
                }

                if (session != null
                        && session.getState() == AvatarSelectionSession.State.RETURNING) {
                    return;
                }

                close();
                return;
            }

            default -> {
                return;
            }
        }

        updateSelectionState(commands);

        if (wardrobeDirty) {
            wardrobePanel.rebuild(commands, events, previewSkin);
            sendUpdate(commands, events, false);
        } else if (eventsDirty) {
            sendUpdate(commands, events, false);
        } else {
            sendUpdate(commands);
        }
    }

    @Override
    public void onDismiss(Ref<EntityStore> ref, Store<EntityStore> store) {
        if (selectionService == null) return;

        AvatarSelectionSession session = selectionService.get(playerRef.getUuid());
        if (session == null || session.getState() != AvatarSelectionSession.State.SELECTING) {
            return;
        }

        store.getExternalData()
                .getWorld()
                .execute(
                        () -> {
                            if (!ref.isValid()) return;
                            if (selectionService.get(playerRef.getUuid()) != session
                                    || session.getState()
                                            != AvatarSelectionSession.State.SELECTING) {
                                return;
                            }

                            Player entity = store.getComponent(ref, Player.getComponentType());
                            if (entity != null && entity.getPageManager().getCustomPage() == null) {
                                entity.getPageManager().openCustomPage(ref, store, this);
                            }
                        });
    }

    private void appendAvatarRows(UICommandBuilder commands, UIEventBuilder events) {
        for (int i = 0; i < avatars.length; i++) {
            commands.append("#AvatarList", "Avatars/AvatarRow.ui");
            String row = "#AvatarList[" + i + "]";
            commands.set(row + " #Select.Text", avatars[i].name);
            bind(events, row + " #Select", "select", String.valueOf(i));
        }
    }

    private void updateSelectionState(UICommandBuilder commands) {
        boolean hasSelection = selected >= 0;

        commands.set("#EmptyList.Visible", avatars.length == 0);
        commands.set("#SelectedDetails.Visible", hasSelection);
        commands.set("#CreateOverlay.Visible", creating);
        commands.set("#WardrobePanel.Visible", wardrobeOpen && !creating && hasSelection);

        commands.set(
                "#WardrobeButton.Disabled",
                creating || !hasSelection || !wardrobePanel.hasAnyItems());
        commands.set("#NewAvatar.Disabled", creating);
        commands.set("#Play.Disabled", creating || !hasSelection);

        commands.set("#Subtitle.Text", "Choose an avatar, or create a new one to begin.");
        if (hasSelection) commands.set("#SelectedName.Text", avatars[selected].name);

        for (int i = 0; i < avatars.length; i++) {
            commands.set("#AvatarList[" + i + "] #Highlight.Visible", i == selected);
            commands.set("#AvatarList[" + i + "] #Select.Disabled", creating);
        }
    }

    private boolean applyAndSaveWardrobeSkin(
            Ref<EntityStore> ref,
            Store<EntityStore> store,
            PlayerSkin candidate,
            UICommandBuilder commands) {
        if (!avatarService.updateAppearance(ref, store, selected, candidate)) {
            commands.set("#Status.Text", "Couldn't apply that item.");
            return false;
        }

        AvatarStore avatarStore = store.getComponent(ref, AvatarStore.getComponentType());
        if (avatarStore != null) {
            avatars = avatarStore.getAvatars();
        }

        previewSkin = candidate;
        applyPreviewSkin(store);
        return true;
    }

    private int resolveInitialSelection(AvatarStore avatarStore) {
        if (avatars.length == 0) return -1;

        var activeId = avatarStore == null ? null : avatarStore.getActiveAvatarId();
        if (activeId != null) {
            for (int i = 0; i < avatars.length; i++) {
                if (avatars[i] != null && activeId.equals(avatars[i].ID)) {
                    return i;
                }
            }
        }

        return 0;
    }

    private PlayerSkin resolveAvatarSkin(
            Avatar avatar, Ref<EntityStore> ref, Store<EntityStore> store) {
        if (avatar != null && avatar.appearance != null) {
            try {
                return AvatarService.decodeAppearance(avatar.appearance);
            } catch (RuntimeException ignored) {
            }
        }

        return resolveInitialPreviewSkin(ref, store);
    }

    private PlayerSkin resolveInitialPreviewSkin(Ref<EntityStore> ref, Store<EntityStore> store) {
        Ref<EntityStore> mannequin = findActiveMannequin();

        if (mannequin != null && mannequin.isValid()) {
            PlayerSkinComponent skinComp =
                    store.getComponent(mannequin, PlayerSkinComponent.getComponentType());
            if (skinComp != null && skinComp.getPlayerSkin() != null) {
                return skinComp.getPlayerSkin().clone();
            }
        }

        PlayerSkinComponent playerSkin =
                store.getComponent(ref, PlayerSkinComponent.getComponentType());
        if (playerSkin != null && playerSkin.getPlayerSkin() != null) {
            return playerSkin.getPlayerSkin().clone();
        }

        return AvatarPreviewSkin.create();
    }

    private void applyPreviewSkin(Store<EntityStore> store) {
        if (previewService == null || previewSkin == null) return;

        Ref<EntityStore> mannequin = findActiveMannequin();
        if (mannequin != null && mannequin.isValid()) {
            previewService.updatePreviewSkin(store, mannequin, previewSkin);
        }
    }

    private Ref<EntityStore> findActiveMannequin() {
        if (selectionService == null) return null;

        AvatarSelectionSession session = selectionService.get(playerRef.getUuid());
        if (session == null) return null;

        List<Ref<EntityStore>> previews = session.getPreviewEntities();
        if (selected < 0 || selected >= previews.size()) return null;

        return previews.get(selected);
    }

    private static void bind(UIEventBuilder events, String selector, String action) {
        events.addEventBinding(
                CustomUIEventBindingType.Activating,
                selector,
                EventData.of("Action", action),
                false);
    }

    private static void bind(UIEventBuilder events, String selector, String action, String value) {
        events.addEventBinding(
                CustomUIEventBindingType.Activating,
                selector,
                EventData.of("Action", action).append("Value", value),
                false);
    }

    private static int parseIndex(String value) {
        if (value == null) return -1;
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    public static final class Action {
        public static final BuilderCodec<Action> CODEC =
                BuilderCodec.builder(Action.class, Action::new)
                        .append(
                                new KeyedCodec<>("Action", Codec.STRING),
                                (d, v) -> d.action = v,
                                d -> d.action)
                        .add()
                        .append(
                                new KeyedCodec<>("Value", Codec.STRING),
                                (d, v) -> d.value = v,
                                d -> d.value)
                        .add()
                        .append(
                                new KeyedCodec<>("@Name", Codec.STRING),
                                (d, v) -> d.name = v,
                                d -> d.name)
                        .add()
                        .build();

        private String action;
        private String value;
        private String name;
    }
}
