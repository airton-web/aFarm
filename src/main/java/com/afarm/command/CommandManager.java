package com.afarm.command;

import com.afarm.AFarm;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;

public class CommandManager {

    private final AFarm plugin;

    public CommandManager(AFarm plugin) {
        this.plugin = plugin;
    }

    public void register(String command, BaseCommand executor) {
        PluginCommand pluginCommand = plugin.getCommand(command);
        if (pluginCommand == null) {
            plugin.getLogger().warning("Comando '" + command + "' não encontrado no plugin.yml.");
            return;
        }
        pluginCommand.setExecutor(executor);
        if (executor instanceof TabCompleter completer) {
            pluginCommand.setTabCompleter(completer);
        }
    }
}
