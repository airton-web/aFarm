package com.afarm.manager;

import com.afarm.AFarm;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;

public class BoosterManager {

    public enum BoosterType {
        DROPS("Drops"),
        XP("XP"),
        TUDO("Drops e XP");

        private final String label;
        BoosterType(String label) { this.label = label; }
        public String getLabel() { return label; }

        public static BoosterType fromString(String s) {
            if (s == null) return null;
            return switch (s.toLowerCase()) {
                case "drops", "drop" -> DROPS;
                case "xp", "exp" -> XP;
                case "tudo", "all" -> TUDO;
                default -> null;
            };
        }
    }

    public record BoosterItemData(BoosterType type, double multiplier, int minutes) {}

    private final AFarm plugin;
    private final NamespacedKey typeKey;
    private final NamespacedKey multKey;
    private final NamespacedKey minutesKey;

    private BoosterType activeType;
    private double multiplier = 1.0;
    private long totalDurationMs;
    private long endsAtMs;
    private BossBar bossBar;
    private BukkitTask tickTask;

    public BoosterManager(AFarm plugin) {
        this.plugin = plugin;
        this.typeKey = new NamespacedKey(plugin, "booster_type");
        this.multKey = new NamespacedKey(plugin, "booster_mult");
        this.minutesKey = new NamespacedKey(plugin, "booster_minutes");
    }

    public void start(BoosterType type, double multiplier, int minutes) {
        start(type, multiplier, minutes, null);
    }

    public void start(BoosterType type, double multiplier, int minutes, String activatedBy) {
        stop(false);
        this.activeType = type;
        this.multiplier = Math.max(1.0, multiplier);
        this.totalDurationMs = minutes * 60_000L;
        this.endsAtMs = System.currentTimeMillis() + totalDurationMs;

        if (activatedBy != null) {
            Bukkit.broadcast(plugin.getConfigManager().getComponent(
                    "messages.booster-activated-by",
                    "player", activatedBy,
                    "type", type.getLabel(),
                    "multiplier", formatMultiplier(this.multiplier),
                    "minutes", String.valueOf(minutes)
            ));
        } else {
            Bukkit.broadcast(plugin.getConfigManager().getComponent(
                    "messages.booster-started",
                    "type", type.getLabel(),
                    "multiplier", formatMultiplier(this.multiplier),
                    "minutes", String.valueOf(minutes)
            ));
        }

        BossBar.Color color = switch (type) {
            case DROPS -> BossBar.Color.YELLOW;
            case XP -> BossBar.Color.GREEN;
            case TUDO -> BossBar.Color.PURPLE;
        };
        bossBar = BossBar.bossBar(buildBossBarTitle(), 1.0f, color, BossBar.Overlay.PROGRESS);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.showBossBar(bossBar);
        }

        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::updateBossBar, 20L, 20L);
    }

    public boolean stop(boolean announce) {
        boolean wasActive = isActive();
        double prevMult = this.multiplier;
        BoosterType prevType = this.activeType;
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        if (bossBar != null) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.hideBossBar(bossBar);
            }
            bossBar = null;
        }
        activeType = null;
        multiplier = 1.0;
        totalDurationMs = 0L;
        endsAtMs = 0L;

        if (wasActive && announce) {
            String multStr = formatMultiplier(prevMult);
            String typeStr = prevType != null ? prevType.getLabel() : "Farm";
            Component msg = plugin.getConfigManager().getComponent(
                    "messages.booster-ended",
                    "multiplier", multStr,
                    "type", typeStr
            );
            Bukkit.broadcast(Component.empty());
            Bukkit.broadcast(msg);
            Bukkit.broadcast(Component.empty());
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.sendActionBar(msg);
                player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f, 0.7f);
            }
        }
        return wasActive;
    }

    public void showBossBar(Player player) {
        if (bossBar != null && isActive()) {
            player.showBossBar(bossBar);
        }
    }

    private void updateBossBar() {
        long remainingMs = endsAtMs - System.currentTimeMillis();
        if (remainingMs <= 0L) {
            stop(true);
            return;
        }
        if (bossBar != null) {
            float progress = totalDurationMs > 0
                    ? Math.max(0.0f, Math.min(1.0f, (float) remainingMs / (float) totalDurationMs))
                    : 0.0f;
            bossBar.progress(progress);
            bossBar.name(buildBossBarTitle());
        }
    }

    private Component buildBossBarTitle() {
        long remainingSec = Math.max(0L, (endsAtMs - System.currentTimeMillis()) / 1000L);
        String time = String.format("%02d:%02d", remainingSec / 60, remainingSec % 60);
        return plugin.getConfigManager().getComponent(
                "messages.booster-bossbar",
                "multiplier", formatMultiplier(multiplier),
                "type", activeType != null ? activeType.getLabel() : "",
                "time", time
        );
    }

    public ItemStack createBoosterItem(BoosterType type, double mult, int minutes, int amount) {
        ItemStack item = new ItemStack(Material.NETHER_STAR, amount);
        ItemMeta meta = item.getItemMeta();
        ConfigManager cfg = plugin.getConfigManager();
        String multStr = formatMultiplier(mult);
        String minStr = String.valueOf(minutes);

        meta.displayName(cfg.getComponent("booster-item.name",
                "type", type.getLabel(),
                "multiplier", multStr,
                "minutes", minStr));
        meta.lore(List.of(
                Component.empty(),
                cfg.getComponent("booster-item.lore-type", "type", type.getLabel()),
                cfg.getComponent("booster-item.lore-mult", "multiplier", multStr),
                cfg.getComponent("booster-item.lore-duration", "minutes", minStr),
                Component.empty(),
                cfg.getComponent("booster-item.lore-use")
        ));
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(typeKey, PersistentDataType.STRING, type.name());
        pdc.set(multKey, PersistentDataType.DOUBLE, mult);
        pdc.set(minutesKey, PersistentDataType.INTEGER, minutes);

        item.setItemMeta(meta);
        return item;
    }

    public BoosterItemData readBoosterItem(ItemStack item) {
        if (item == null || item.getType() != Material.NETHER_STAR || !item.hasItemMeta()) return null;
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        String rawType = pdc.get(typeKey, PersistentDataType.STRING);
        Double mult = pdc.get(multKey, PersistentDataType.DOUBLE);
        Integer minutes = pdc.get(minutesKey, PersistentDataType.INTEGER);
        if (rawType == null || mult == null || minutes == null || mult <= 1.0 || minutes <= 0) return null;
        try {
            return new BoosterItemData(BoosterType.valueOf(rawType), mult, minutes);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public boolean isActive() {
        return activeType != null && System.currentTimeMillis() < endsAtMs;
    }

    public double getDropMultiplier() {
        if (!isActive()) return 1.0;
        return (activeType == BoosterType.DROPS || activeType == BoosterType.TUDO) ? multiplier : 1.0;
    }

    public double getXpMultiplier() {
        if (!isActive()) return 1.0;
        return (activeType == BoosterType.XP || activeType == BoosterType.TUDO) ? multiplier : 1.0;
    }

    public String getStatusText() {
        if (!isActive()) return "Nenhum";
        long remainingSec = Math.max(0L, (endsAtMs - System.currentTimeMillis()) / 1000L);
        long min = remainingSec / 60;
        long sec = remainingSec % 60;
        return formatMultiplier(multiplier) + "x " + activeType.getLabel() + " (" + min + "m " + sec + "s)";
    }

    public static String formatMultiplier(double m) {
        return m == (long) m ? String.valueOf((long) m) : String.valueOf(m);
    }
}
