package com.afarm.manager;

import com.afarm.AFarm;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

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

    private final AFarm plugin;
    private BoosterType activeType;
    private double multiplier = 1.0;
    private long endsAtMs;
    private BukkitTask expireTask;

    public BoosterManager(AFarm plugin) {
        this.plugin = plugin;
    }

    public void start(BoosterType type, double multiplier, int minutes) {
        stop(false);
        this.activeType = type;
        this.multiplier = Math.max(1.0, multiplier);
        this.endsAtMs = System.currentTimeMillis() + (minutes * 60_000L);

        Bukkit.broadcast(plugin.getConfigManager().getComponent(
                "messages.booster-started",
                "type", type.getLabel(),
                "multiplier", formatMultiplier(this.multiplier),
                "minutes", String.valueOf(minutes)
        ));

        expireTask = Bukkit.getScheduler().runTaskLater(plugin, () -> stop(true), minutes * 1200L);
    }

    public boolean stop(boolean announce) {
        boolean wasActive = isActive();
        if (expireTask != null) {
            expireTask.cancel();
            expireTask = null;
        }
        activeType = null;
        multiplier = 1.0;
        endsAtMs = 0L;

        if (wasActive && announce) {
            Bukkit.broadcast(plugin.getConfigManager().getComponent("messages.booster-ended"));
        }
        return wasActive;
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

    private String formatMultiplier(double m) {
        return m == (long) m ? String.valueOf((long) m) : String.valueOf(m);
    }
}
