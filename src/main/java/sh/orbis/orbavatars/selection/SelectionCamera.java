package sh.orbis.orbavatars.selection;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.AttachedToType;
import com.hypixel.hytale.protocol.ClientCameraView;
import com.hypixel.hytale.protocol.Direction;
import com.hypixel.hytale.protocol.Position;
import com.hypixel.hytale.protocol.PositionDistanceOffsetType;
import com.hypixel.hytale.protocol.PositionType;
import com.hypixel.hytale.protocol.RotationType;
import com.hypixel.hytale.protocol.ServerCameraSettings;
import com.hypixel.hytale.protocol.packets.camera.SetServerCamera;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.CameraManager;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector3ic;

import java.util.Set;

public final class SelectionCamera {
    private static final double OFFSET_X = 0.5;
    private static final double OFFSET_Y = 2.6;
    private static final double OFFSET_Z = -2.5;
    private static final float YAW = (float) Math.PI;
    private static final float PITCH = 0f;
    private static final float ROLL = 0f;

    private SelectionCamera() {}

    public static void apply(Ref<EntityStore> ref, Store<EntityStore> store, Vector3ic roomAnchor) {
        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        if (playerRef == null) return;

        ServerCameraSettings settings = new ServerCameraSettings();
        settings.isFirstPerson = false;
        settings.hideHeldItem = true;
        settings.displayReticle = false;
        settings.attachedToType = AttachedToType.None;
        settings.positionDistanceOffsetType = PositionDistanceOffsetType.None;
        settings.positionType = PositionType.Custom;
        settings.position =
                new Position(
                        roomAnchor.x() + OFFSET_X,
                        roomAnchor.y() + OFFSET_Y,
                        roomAnchor.z() + OFFSET_Z);
        settings.rotationType = RotationType.Custom;
        settings.rotation = new Direction(YAW, PITCH, ROLL);
        settings.lookMultiplier = new Vector2f(0f, 0f);
        settings.movementMultiplier = new Vector3f(0f, 0f, 0f);

        playerRef
                .getPacketHandler()
                .writeNoCache(new SetServerCamera(ClientCameraView.Custom, true, settings));

        Player player = store.getComponent(ref, Player.getComponentType());
        if (player != null) {
            player.getHudManager().setVisibleHudComponents(playerRef, Set.of());
        }
    }

    public static void reset(Ref<EntityStore> ref, Store<EntityStore> store) {
        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        if (playerRef == null) return;

        CameraManager cameraManager = store.getComponent(ref, CameraManager.getComponentType());
        if (cameraManager != null) {
            cameraManager.resetCamera(playerRef);
        } else {
            playerRef
                    .getPacketHandler()
                    .writeNoCache(new SetServerCamera(ClientCameraView.Custom, false, null));
        }

        Player player = store.getComponent(ref, Player.getComponentType());
        if (player != null) {
            player.getHudManager().resetVisibleHudComponents(playerRef);
        }
    }
}
