package com.afarm.manager;

import com.afarm.AFarm;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class StatsManager {

    private final AFarm plugin;
    private final File file;
    private final Map<UUID, PlayerStat> stats = new ConcurrentHashMap<>();
    private BukkitTask autoSaveTask;
    private volatile boolean dirty;

    public StatsManager(AFarm plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "stats.yml");
        load();
        // Auto-save a cada 5 minutos fora da main thread
        autoSaveTask = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, () -> {
            if (dirty) save();
        }, 6000L, 6000L);
    }

    public void addBlocks(UUID uuid, String playerName, long amount) {
        if (amount <= 0) return;
        stats.compute(uuid, (k, existing) -> {
            long total = (existing != null ? existing.blocks() : 0L) + amount;
            return new PlayerStat(uuid, playerName, total);
        });
        dirty = true;
    }

    public long getBlocks(UUID uuid) {
        PlayerStat stat = stats.get(uuid);
        return stat != null ? stat.blocks() : 0L;
    }

    public List<PlayerStat> getTop(int limit) {
        return stats.values().stream()
                .sorted(Comparator.comparingLong(PlayerStat::blocks).reversed())
                .limit(limit)
                .toList();
    }

    public int getRank(UUID uuid) {
        if (!stats.containsKey(uuid)) return 0;
        long target = stats.get(uuid).blocks();
        int rank = 1;
        for (PlayerStat stat : stats.values()) {
            if (stat.blocks() > target) rank++;
        }
        return rank;
    }

    public void load() {
        stats.clear();
        if (!file.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = yaml.getConfigurationSection("players");
        if (section == null) return;
        for (String key : section.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                String name = section.getString(key + ".name", "Desconhecido");
                long blocks = section.getLong(key + ".blocks", 0L);
                stats.put(uuid, new PlayerStat(uuid, name, blocks));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public synchronized void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (PlayerStat stat : stats.values()) {
            String path = "players." + stat.uuid();
            yaml.set(path + ".name", stat.name());
            yaml.set(path + ".blocks", stat.blocks());
        }
        try {
            yaml.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().severe("Erro ao salvar stats.yml: " + e.getMessage());
        }
    }

    public void shutdown() {
        if (autoSaveTask != null) {
            autoSaveTask.cancel();
            autoSaveTask = null;
        }
        if (dirty) save();
    }

    public record PlayerStat(UUID uuid, String name, long blocks) {}
}
