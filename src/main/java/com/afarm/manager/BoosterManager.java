package com.afarm.manager;

import com.afarm.AFarm;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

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

    private static final class PlayerBooster {
        final BoosterType type;
        final double multiplier;
        final long totalDurationMs;
        final long endsAtMs;
        final BossBar bossBar;

        PlayerBooster(BoosterType type, double multiplier, long totalDurationMs, long endsAtMs, BossBar bossBar) {
            this.type = type;
            this.multiplier = multiplier;
            this.totalDurationMs = totalDurationMs;
            this.endsAtMs = endsAtMs;
            this.bossBar = bossBar;
        }
    }

    private final AFarm plugin;
    private final NamespacedKey typeKey;
    private final NamespacedKey multKey;
    private final NamespacedKey minutesKey;

    private final Map<UUID, PlayerBooster> activeBoosters = new ConcurrentHashMap<>();
    private final BukkitTask tickTask;

    public BoosterManager(AFarm plugin) {
        this.plugin = plugin;
        this.typeKey = new NamespacedKey(plugin, "booster_type");
        this.multKey = new NamespacedKey(plugin, "booster_mult");
        this.minutesKey = new NamespacedKey(plugin, "booster_minutes");
        this.tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 20L, 20L);
    }

    public void startForPlayer(Player player, BoosterType type, double multiplier, int minutes) {
        UUID uuid = player.getUniqueId();
        stopForPlayer(uuid, false);

        double safeMult = Math.max(1.1, multiplier);
        long durationMs = minutes * 60_000L;
        long endsAt = System.currentTimeMillis() + durationMs;

        BossBar.Color color = switch (type) {
            case DROPS -> BossBar.Color.YELLOW;
            case XP -> BossBar.Color.GREEN;
            case TUDO -> BossBar.Color.BLUE;
        };
        BossBar bar = BossBar.bossBar(buildBossBarTitle(type, safeMult, endsAt), 1.0f, color, BossBar.Overlay.PROGRESS);
        activeBoosters.put(uuid, new PlayerBooster(type, safeMult, durationMs, endsAt, bar));
        player.showBossBar(bar);

        player.sendMessage(plugin.getConfigManager().getComponent(
                "messages.booster-started",
                "type", type.getLabel(),
                "multiplier", formatMultiplier(safeMult),
                "minutes", String.valueOf(minutes)
        ));
    }

    public boolean stopForPlayer(UUID uuid, boolean announce) {
        PlayerBooster pb = activeBoosters.remove(uuid);
        if (pb == null) return false;

        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            online.hideBossBar(pb.bossBar);
            if (announce) {
                Component msg = plugin.getConfigManager().getComponent(
                        "messages.booster-ended",
                        "multiplier", formatMultiplier(pb.multiplier),
                        "type", pb.type.getLabel()
                );
                online.sendMessage(Component.empty());
                online.sendMessage(msg);
                online.sendMessage(Component.empty());
                online.sendActionBar(msg);
                online.playSound(online.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f, 0.7f);
            }
        }
        return true;
    }

    public boolean stop(boolean announce) {
        boolean any = !activeBoosters.isEmpty();
        for (UUID uuid : new ArrayList<>(activeBoosters.keySet())) {
            stopForPlayer(uuid, announce);
        }
        if (!announce && tickTask != null) {
            tickTask.cancel();
        }
        return any;
    }

    public boolean isActive(UUID uuid) {
        PlayerBooster pb = activeBoosters.get(uuid);
        return pb != null && pb.endsAtMs > System.currentTimeMillis();
    }

    public boolean isActive() {
        return !activeBoosters.isEmpty() || getGlobalBoosterMultiplier() > 1.0;
    }

    public void showBossBar(Player player) {
        PlayerBooster pb = activeBoosters.get(player.getUniqueId());
        if (pb != null && pb.endsAtMs > System.currentTimeMillis()) {
            player.showBossBar(pb.bossBar);
        }
    }

    public double getDropMultiplier(UUID uuid) {
        double personal = 1.0;
        PlayerBooster pb = activeBoosters.get(uuid);
        if (pb != null && pb.endsAtMs > System.currentTimeMillis()
                && (pb.type == BoosterType.DROPS || pb.type == BoosterType.TUDO)) {
            personal = pb.multiplier;
        }
        return personal * getGlobalBoosterMultiplier();
    }

    public double getXpMultiplier(UUID uuid) {
        double personal = 1.0;
        PlayerBooster pb = activeBoosters.get(uuid);
        if (pb != null && pb.endsAtMs > System.currentTimeMillis()
                && (pb.type == BoosterType.XP || pb.type == BoosterType.TUDO)) {
            personal = pb.multiplier;
        }
        return personal * getGlobalBoosterMultiplier();
    }

    public double getDropMultiplier() { return getGlobalBoosterMultiplier(); }
    public double getXpMultiplier() { return getGlobalBoosterMultiplier(); }

    public String getStatusText(UUID uuid) {
        PlayerBooster pb = activeBoosters.get(uuid);
        if (pb == null || pb.endsAtMs <= System.currentTimeMillis()) return "Inativo";
        long sec = Math.max(0L, (pb.endsAtMs - System.currentTimeMillis()) / 1000L);
        return formatMultiplier(pb.multiplier) + "x " + pb.type.getLabel() + " (" + String.format("%02d:%02d", sec / 60, sec % 60) + ")";
    }

    public String getStatusText() {
        double g = getGlobalBoosterMultiplier();
        return g > 1.0 ? formatMultiplier(g) + "x Global" : "Inativo";
    }

    private void tickAll() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, PlayerBooster> entry : new ArrayList<>(activeBoosters.entrySet())) {
            UUID uuid = entry.getKey();
            PlayerBooster pb = entry.getValue();
            long remainingMs = pb.endsAtMs - now;
            if (remainingMs <= 0L) {
                stopForPlayer(uuid, true);
                continue;
            }
            float progress = pb.totalDurationMs > 0
                    ? Math.max(0.0f, Math.min(1.0f, (float) remainingMs / (float) pb.totalDurationMs))
                    : 0.0f;
            pb.bossBar.progress(progress);
            pb.bossBar.name(buildBossBarTitle(pb.type, pb.multiplier, pb.endsAtMs));
        }
    }

    private Component buildBossBarTitle(BoosterType type, double mult, long endsAtMs) {
        long remainingSec = Math.max(0L, (endsAtMs - System.currentTimeMillis()) / 1000L);
        String time = String.format("%02d:%02d", remainingSec / 60, remainingSec % 60);
        return plugin.getConfigManager().getComponent(
                "messages.booster-bossbar",
                "multiplier", formatMultiplier(mult),
                "type", type.getLabel(),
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
                cfg.toComponent("&eBotão direito para ativar seu Booster pessoal!")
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

    public static double getGlobalBoosterMultiplier() {
        Plugin aCore = Bukkit.getPluginManager().getPlugin("aCore");
        if (aCore == null || !aCore.isEnabled()) return 1.0;
        try {
            Object mgr = aCore.getClass().getMethod("getGlobalBoosterManager").invoke(aCore);
            if (mgr == null) return 1.0;
            Object mult = mgr.getClass().getMethod("getMultiplier").invoke(mgr);
            if (mult instanceof Double d && d > 1.0) return d;
        } catch (ReflectiveOperationException ignored) {}
        return 1.0;
    }

    public static String formatMultiplier(double mult) {
        if (mult == Math.floor(mult)) return String.valueOf((int) mult);
        return String.format(Locale.US, "%.1f", mult);
    }
}
