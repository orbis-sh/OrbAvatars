package sh.orbis.orbavatars.command;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import sh.orbis.orbavatars.OrbAvatarsPlugin;

public final class AvatarsCommand extends AbstractPlayerCommand {
    public AvatarsCommand() {
        super("avatars", "Open avatar selection and creation.");
        requireNoPermission();
    }

    @Override
    protected void execute(
            CommandContext context,
            Store<EntityStore> store,
            Ref<EntityStore> ref,
            PlayerRef playerRef,
            World world) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player != null) {
            player.getPageManager()
                    .openCustomPage(
                            ref,
                            store,
                            OrbAvatarsPlugin.instance.createAvatarSelectPage(playerRef));
        }
    }
}
