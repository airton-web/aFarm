package com.afarm.placeholders;

import com.afarm.AFarm;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class AFarmPlaceholders extends PlaceholderExpansion {

    private final AFarm plugin;

    public AFarmPlaceholders(AFarm plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "afarm";
    }

    @Override
    public @NotNull String getAuthor() {
        return "aFarm";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onPlaceholderRequest(Player player, @NotNull String params) {
        return switch (params.toLowerCase()) {
            case "booster" -> plugin.getBoosterManager().getStatusText();
            case "blocks" -> player != null ? String.valueOf(plugin.getStatsManager().getBlocks(player.getUniqueId())) : "0";
            case "rank" -> {
                if (player == null) yield "0";
                int rank = plugin.getStatsManager().getRank(player.getUniqueId());
                yield rank > 0 ? String.valueOf(rank) : "-";
            }
            default -> null;
        };
    }
}
