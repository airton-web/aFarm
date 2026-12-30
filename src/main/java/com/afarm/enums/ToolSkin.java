package com.afarm.enums;

import org.bukkit.Material;

public record ToolSkin(
        String key,
        String displayName,
        String colorStart,
        String colorEnd,
        Material hoe,
        Material axe,
        double bonus,
        int customModelData
) {
    public Material getMaterial(boolean asAxe) {
        return asAxe ? axe : hoe;
    }

    public String colored(String text) {
        return "<gradient:" + colorStart + ":" + colorEnd + ">" + text + "</gradient>";
    }

    public String formatBonus() {
        return bonus == (long) bonus ? String.valueOf((long) bonus) : String.valueOf(bonus);
    }
}
