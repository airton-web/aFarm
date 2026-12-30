package com.afarm.command;

import com.afarm.AFarm;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public abstract class BaseCommand implements CommandExecutor {

    protected final AFarm plugin;
    protected final String name;
    protected final String permission;

    public BaseCommand(AFarm plugin, String name, String permission) {
        this.plugin = plugin;
        this.name = name;
        this.permission = permission;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (permission != null && !sender.hasPermission(permission)) {
            plugin.getConfigManager().msg(sender, "commands.no-permission");
            return true;
        }

        if (!(sender instanceof Player) && requiresPlayer()) {
            plugin.getConfigManager().msg(sender, "commands.player-only");
            return true;
        }

        return execute(sender, args);
    }

    protected boolean requiresPlayer() { return true; }

    protected boolean execute(CommandSender sender, String[] args) {
        return execute((Player) sender, args);
    }

    protected boolean execute(Player player, String[] args) {
        return false;
    }
}
