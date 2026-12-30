package com.afarm;

import com.afarm.command.CommandManager;
import com.afarm.commands.FarmCommands;
import com.afarm.listener.FarmListener;
import com.afarm.manager.BoosterManager;
import com.afarm.manager.ConfigManager;
import com.afarm.manager.CropGrowthManager;
import com.afarm.manager.CropManager;
import com.afarm.manager.StatsManager;
import com.afarm.manager.ToolManager;
import com.afarm.placeholders.AFarmPlaceholders;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public final class AFarm extends JavaPlugin {

    private static AFarm instance;

    private ConfigManager configManager;
    private CropManager cropManager;
    private CropGrowthManager growthManager;
    private BoosterManager boosterManager;
    private StatsManager statsManager;
    private ToolManager toolManager;
    private CommandManager commandManager;

    @Override
    public void onLoad() {
        instance = this;
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        configManager = new ConfigManager(this);
        cropManager = new CropManager(this);
        growthManager = new CropGrowthManager(this);
        boosterManager = new BoosterManager(this);
        statsManager = new StatsManager(this);
        toolManager = new ToolManager(this, cropManager, growthManager);
        commandManager = new CommandManager(this);

        getServer().getPluginManager().registerEvents(new FarmListener(this, cropManager, growthManager, toolManager), this);
        new FarmCommands(this);

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new AFarmPlaceholders(this).register();
            getLogger().info("Integração com PlaceholderAPI ativada.");
        }

        getLogger().info("aFarm habilitado com sucesso!");
    }

    @Override
    public void onDisable() {
        if (boosterManager != null) boosterManager.stop(false);
        if (toolManager != null) toolManager.stop();
        if (growthManager != null) growthManager.stop();
        if (statsManager != null) statsManager.shutdown();
        getLogger().info("aFarm desabilitado.");
    }

    public static AFarm getInstance() { return instance; }
    public ConfigManager getConfigManager() { return configManager; }
    public CropManager getCropManager() { return cropManager; }
    public CropGrowthManager getGrowthManager() { return growthManager; }
    public BoosterManager getBoosterManager() { return boosterManager; }
    public StatsManager getStatsManager() { return statsManager; }
    public ToolManager getToolManager() { return toolManager; }
    public CommandManager getCommandManager() { return commandManager; }
}
