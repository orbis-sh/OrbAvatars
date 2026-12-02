package sh.orbis.orbavatars.command;

import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;

public final class OrbAvatarsCommand extends CommandBase {
    private final String version;

    public OrbAvatarsCommand(String version) {
        super("orbavatars", "Show OrbAvatars status.");
        requireNoPermission();
        this.version = version;
    }

    @Override
    protected void executeSync(CommandContext context) {
        context.sendMessage(Message.raw("orbavatars " + version + " loaded"));
    }
}
