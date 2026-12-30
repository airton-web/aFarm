package com.afarm.hook;

import com.afarm.AFarm;
import com.afarm.manager.StatsManager;
import io.github.airtonweb.aeconomy.api.ExternalTopProvider;
import org.bukkit.Material;
import org.bukkit.plugin.ServicePriority;

import java.util.List;
import java.util.UUID;

public final class FarmTopHook implements ExternalTopProvider {

    private final StatsManager stats;

    private FarmTopHook(StatsManager stats) {
        this.stats = stats;
    }

    public static void register(AFarm plugin, StatsManager stats) {
        plugin.getServer().getServicesManager().register(
                ExternalTopProvider.class,
                new FarmTopHook(stats),
                plugin,
                ServicePriority.Normal
        );
    }

    @Override
    public String id() {
        return "farm";
    }

    @Override
    public String displayName() {
        return "<gradient:#56AB2F:#A8E063>Farm</gradient>";
    }

    @Override
    public String unitLabel() {
        return "colhidas";
    }

    @Override
    public Material icon() {
        return Material.DIAMOND_HOE;
    }

    @Override
    public List<TopEntry> getTop(int limit) {
        return stats.getTop(limit).stream()
                .map(s -> new TopEntry(s.uuid(), s.name(), s.blocks()))
                .toList();
    }

    @Override
    public long getScore(UUID playerId) {
        return stats.getBlocks(playerId);
    }

    @Override
    public int getRank(UUID playerId) {
        return stats.getRank(playerId);
    }
}
