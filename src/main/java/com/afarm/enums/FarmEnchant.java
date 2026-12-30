package com.afarm.enums;

import java.util.Locale;

public enum FarmEnchant {

    AREA("area", "Área", 2, "Colhe plantações em área (3x3 / 5x5)."),
    VELOCIDADE("velocidade", "Velocidade", 3, "Concede Pressa e Velocidade ao segurar."),
    XP("xp", "Bônus de XP", 5, "+25% de XP por nível na evolução."),
    DOBRO("dobro", "Drop Dobrado", 5, "+10% de chance por nível de dobrar drops.");

    private final String key;
    private final String displayName;
    private final int maxLevel;
    private final String description;

    FarmEnchant(String key, String displayName, int maxLevel, String description) {
        this.key = key;
        this.displayName = displayName;
        this.maxLevel = maxLevel;
        this.description = description;
    }

    public String getKey() { return key; }
    public String getDisplayName() { return displayName; }
    public int getMaxLevel() { return maxLevel; }
    public String getDescription() { return description; }

    public static FarmEnchant fromKey(String input) {
        if (input == null) return null;
        String lower = input.toLowerCase(Locale.ROOT);
        for (FarmEnchant enchant : values()) {
            if (enchant.key.equals(lower) || enchant.name().equalsIgnoreCase(lower)) {
                return enchant;
            }
        }
        return null;
    }
}
