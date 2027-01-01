package com.afarm.manager;

import com.afarm.AFarm;
import com.afarm.enums.FarmEnchant;
import com.afarm.enums.ToolSkin;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.type.Cocoa;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class ToolManager {

    private static final String TOOL_TAG = "farmtool";
    private static final Set<String> BUILT_IN_TEXTURE_SKINS = Set.of("madeira", "pedra", "ferro", "ouro", "diamante", "netherite");
    private static final BlockFace[] CARDINALS = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    private final AFarm plugin;
    private final CropManager cropManager;
    private final CropGrowthManager growthManager;

    private final NamespacedKey toolIdKey;
    private final NamespacedKey skinKey;
    private final NamespacedKey unlockedSkinsKey;
    private final NamespacedKey skinItemKey;
    private final NamespacedKey axeKey;
    private final NamespacedKey expKey;
    private final NamespacedKey levelKey;
    private final NamespacedKey blocksKey;
    private final NamespacedKey maxKey;
    private final NamespacedKey bookEnchantKey;
    private final NamespacedKey bookLevelKey;
    private final Map<FarmEnchant, NamespacedKey> enchantKeys = new EnumMap<>(FarmEnchant.class);

    private final NavigableMap<Integer, LevelData> levels = new TreeMap<>();
    private final Map<String, ToolSkin> skins = new LinkedHashMap<>();
    private ToolSkin defaultSkin;
    private int maxLevel = 1;
    private BukkitTask effectTask;

    public ToolManager(AFarm plugin, CropManager cropManager, CropGrowthManager growthManager) {
        this.plugin = plugin;
        this.cropManager = cropManager;
        this.growthManager = growthManager;
        this.toolIdKey = new NamespacedKey(plugin, "tool_id");
        this.skinKey = new NamespacedKey(plugin, "tool_skin");
        this.unlockedSkinsKey = new NamespacedKey(plugin, "unlocked_skins");
        this.skinItemKey = new NamespacedKey(plugin, "skin_item");
        this.axeKey = new NamespacedKey(plugin, "tool_axe");
        this.expKey = new NamespacedKey(plugin, "exp");
        this.levelKey = new NamespacedKey(plugin, "level");
        this.blocksKey = new NamespacedKey(plugin, "blocos_quebrados");
        this.maxKey = new NamespacedKey(plugin, "max");
        this.bookEnchantKey = new NamespacedKey(plugin, "book_enchant");
        this.bookLevelKey = new NamespacedKey(plugin, "book_level");
        for (FarmEnchant enchant : FarmEnchant.values()) {
            enchantKeys.put(enchant, new NamespacedKey(plugin, "enchant_" + enchant.getKey()));
        }
        reload();
        startEffectTask();
    }

    public void reload() {
        levels.clear();
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("levels");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                try {
                    int lvl = Integer.parseInt(key);
                    int exp = Math.max(1, section.getInt(key + ".exp", 10));
                    int fortune = Math.max(0, section.getInt(key + ".fortune", 1));
                    levels.put(lvl, new LevelData(exp, fortune));
                } catch (NumberFormatException ignored) {
                    plugin.getLogger().warning("Nível inválido em levels." + key);
                }
            }
        }
        if (levels.isEmpty()) {
            levels.put(1, new LevelData(10, 1));
        }
        maxLevel = levels.lastKey();
        reloadSkins();
    }

    private void reloadSkins() {
        skins.clear();
        ConfigurationSection list = plugin.getConfig().getConfigurationSection("skins.list");
        if (list != null) {
            for (String rawKey : list.getKeys(false)) {
                ConfigurationSection cs = list.getConfigurationSection(rawKey);
                if (cs == null) continue;
                String key = rawKey.toLowerCase(Locale.ROOT);
                String name = cs.getString("name", rawKey);
                String colorStart = cs.getString("color-start", "#B8860B");
                String colorEnd = cs.getString("color-end", "#DEB887");
                Material hoe = Material.matchMaterial(cs.getString("hoe", "WOODEN_HOE"));
                Material axe = Material.matchMaterial(cs.getString("axe", "WOODEN_AXE"));
                double bonus = Math.max(1.0, cs.getDouble("bonus", 1.0));
                if (!Double.isFinite(bonus)) bonus = 1.0;
                int cmd = Math.max(0, cs.getInt("custom-model-data", 0));

                if (hoe == null || !hoe.isItem() || axe == null || !axe.isItem()) {
                    plugin.getLogger().warning("Material inválido na skin '" + rawKey + "'. Ignorando.");
                    continue;
                }
                skins.put(key, new ToolSkin(key, name, colorStart, colorEnd, hoe, axe, bonus, cmd));
            }
        }

        if (skins.isEmpty()) {
            skins.put("madeira", new ToolSkin("madeira", "Madeira", "#B8860B", "#DEB887", Material.WOODEN_HOE, Material.WOODEN_AXE, 1.0, 0));
            skins.put("pedra", new ToolSkin("pedra", "Pedra", "#8E9EAB", "#EEF2F3", Material.STONE_HOE, Material.STONE_AXE, 1.5, 0));
            skins.put("ferro", new ToolSkin("ferro", "Ferro", "#D7D2CC", "#FFFFFF", Material.IRON_HOE, Material.IRON_AXE, 2.0, 0));
            skins.put("ouro", new ToolSkin("ouro", "Ouro", "#F7971E", "#FFD200", Material.GOLDEN_HOE, Material.GOLDEN_AXE, 2.5, 0));
            skins.put("diamante", new ToolSkin("diamante", "Diamante", "#00C9FF", "#92FE9D", Material.DIAMOND_HOE, Material.DIAMOND_AXE, 3.0, 0));
            skins.put("netherite", new ToolSkin("netherite", "Netherite", "#8E54E9", "#4A00E0", Material.NETHERITE_HOE, Material.NETHERITE_AXE, 3.5, 0));
        }

        String defKey = plugin.getConfig().getString("skins.default", "madeira").toLowerCase(Locale.ROOT);
        defaultSkin = skins.getOrDefault(defKey, skins.values().iterator().next());
    }

    public ToolSkin getSkinByKey(String key) {
        return key == null ? null : skins.get(key.toLowerCase(Locale.ROOT));
    }

    public Collection<String> getSkinKeys() {
        return Collections.unmodifiableSet(skins.keySet());
    }

    public Collection<ToolSkin> getAllSkins() {
        return Collections.unmodifiableCollection(skins.values());
    }

    public ToolSkin getDefaultSkin() {
        return defaultSkin;
    }

    public Set<String> getUnlockedSkins(ItemStack tool) {
        Set<String> unlocked = new LinkedHashSet<>();
        unlocked.add(defaultSkin.key());
        if (!isTool(tool)) return unlocked;
        PersistentDataContainer pdc = tool.getItemMeta().getPersistentDataContainer();
        String current = pdc.get(skinKey, PersistentDataType.STRING);
        if (current != null && !current.isEmpty()) unlocked.add(current.toLowerCase(Locale.ROOT));
        String raw = pdc.get(unlockedSkinsKey, PersistentDataType.STRING);
        if (raw != null && !raw.isEmpty()) {
            for (String part : raw.split(",")) {
                String trimmed = part.trim().toLowerCase(Locale.ROOT);
                if (!trimmed.isEmpty()) unlocked.add(trimmed);
            }
        }
        return unlocked;
    }

    public boolean hasUnlockedSkin(ItemStack tool, String key) {
        return key != null && getUnlockedSkins(tool).contains(key.toLowerCase(Locale.ROOT));
    }

    public ItemStack createSkinItem(ToolSkin skin, int amount) {
        ItemStack item = new ItemStack(skin.hoe(), amount);
        ItemMeta meta = item.getItemMeta();
        ConfigManager cfg = plugin.getConfigManager();

        meta.displayName(cfg.getComponent("skin-item.name",
                "skin", skin.colored(skin.displayName()),
                "bonus", skin.formatBonus()));
        meta.lore(List.of(
                Component.empty(),
                cfg.getComponent("skin-item.lore-bonus", "bonus", skin.formatBonus()),
                Component.empty(),
                cfg.getComponent("skin-item.lore-use")
        ));
        meta.addEnchant(Enchantment.SHARPNESS, 1, true);
        if (skin.customModelData() > 0) {
            meta.setCustomModelData(skin.customModelData());
        } else if (plugin.getConfig().getBoolean("skins.custom-textures", true) && BUILT_IN_TEXTURE_SKINS.contains(skin.key())) {
            meta.setItemModel(new NamespacedKey("acore", "foice_farm_" + skin.key()));
        }
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES);
        meta.getPersistentDataContainer().set(skinItemKey, PersistentDataType.STRING, skin.key());
        item.setItemMeta(meta);
        return item;
    }

    public ToolSkin readSkinItem(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        String key = item.getItemMeta().getPersistentDataContainer().get(skinItemKey, PersistentDataType.STRING);
        return getSkinByKey(key);
    }

    public void stop() {
        if (effectTask != null) {
            effectTask.cancel();
            effectTask = null;
        }
    }

    private void startEffectTask() {
        effectTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                ItemStack hand = player.getInventory().getItemInMainHand();
                if (!isTool(hand)) continue;
                int speedLvl = getEnchantLevel(hand, FarmEnchant.VELOCIDADE);
                if (speedLvl <= 0) continue;
                int amp = speedLvl - 1;
                player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 80, amp, true, false, false));
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 80, amp, true, false, false));
            }
        }, 40L, 40L);
    }

    public boolean isTool(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return false;
        String id = item.getItemMeta().getPersistentDataContainer().get(toolIdKey, PersistentDataType.STRING);
        return TOOL_TAG.equals(id);
    }

    public boolean isAxeMode(ItemStack tool) {
        if (!isTool(tool)) return false;
        Boolean flag = tool.getItemMeta().getPersistentDataContainer().get(axeKey, PersistentDataType.BOOLEAN);
        if (flag != null) return flag;
        return tool.getType().name().endsWith("_AXE");
    }

    public ToolSkin getSkin(ItemStack tool) {
        if (!isTool(tool)) return defaultSkin;
        String raw = tool.getItemMeta().getPersistentDataContainer().get(skinKey, PersistentDataType.STRING);
        ToolSkin skin = getSkinByKey(raw);
        return skin != null ? skin : defaultSkin;
    }

    public int getEnchantLevel(ItemStack tool, FarmEnchant enchant) {
        if (!isTool(tool)) return 0;
        return tool.getItemMeta().getPersistentDataContainer()
                .getOrDefault(enchantKeys.get(enchant), PersistentDataType.INTEGER, 0);
    }

    public Map<FarmEnchant, Integer> getEnchants(ItemStack tool) {
        Map<FarmEnchant, Integer> map = new EnumMap<>(FarmEnchant.class);
        if (!isTool(tool)) return map;
        PersistentDataContainer pdc = tool.getItemMeta().getPersistentDataContainer();
        for (FarmEnchant enchant : FarmEnchant.values()) {
            int lvl = pdc.getOrDefault(enchantKeys.get(enchant), PersistentDataType.INTEGER, 0);
            if (lvl > 0) map.put(enchant, lvl);
        }
        return map;
    }

    public ItemStack createEnchantBook(FarmEnchant enchant, int level, int amount) {
        int clampedLevel = Math.max(1, Math.min(enchant.getMaxLevel(), level));
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK, amount);
        ItemMeta meta = book.getItemMeta();
        ConfigManager cfg = plugin.getConfigManager();

        meta.displayName(cfg.toComponent(
                "<gradient:#8E54E9:#4776E6>Livro de " + enchant.getDisplayName() + " " + toRoman(clampedLevel) + "</gradient>"
        ));
        meta.lore(List.of(
                cfg.toComponent(""),
                cfg.toComponent("&7" + enchant.getDescription()),
                cfg.toComponent(""),
                cfg.toComponent("&eArraste sobre a Ferramenta de Farm para aplicar.")
        ));
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(bookEnchantKey, PersistentDataType.STRING, enchant.getKey());
        pdc.set(bookLevelKey, PersistentDataType.INTEGER, clampedLevel);
        book.setItemMeta(meta);
        return book;
    }

    public BookData readEnchantBook(ItemStack item) {
        if (item == null || item.getType() != Material.ENCHANTED_BOOK || !item.hasItemMeta()) return null;
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        String key = pdc.get(bookEnchantKey, PersistentDataType.STRING);
        Integer lvl = pdc.get(bookLevelKey, PersistentDataType.INTEGER);
        if (key == null || lvl == null) return null;
        FarmEnchant enchant = FarmEnchant.fromKey(key);
        return enchant != null ? new BookData(enchant, lvl) : null;
    }

    public ItemStack applyEnchant(ItemStack tool, FarmEnchant enchant, int level) {
        PersistentDataContainer pdc = tool.getItemMeta().getPersistentDataContainer();
        int exp = pdc.getOrDefault(expKey, PersistentDataType.INTEGER, 0);
        int toolLevel = pdc.getOrDefault(levelKey, PersistentDataType.INTEGER, levels.firstKey());
        int blocks = pdc.getOrDefault(blocksKey, PersistentDataType.INTEGER, 0);
        boolean isMax = pdc.getOrDefault(maxKey, PersistentDataType.BOOLEAN, toolLevel >= maxLevel);
        Map<FarmEnchant, Integer> enchants = getEnchants(tool);
        enchants.put(enchant, Math.min(enchant.getMaxLevel(), level));
        return createTool(getSkin(tool), isAxeMode(tool), exp, toolLevel, blocks, isMax, enchants, getUnlockedSkins(tool));
    }

    public ItemStack applySkin(ItemStack tool, ToolSkin skin) {
        PersistentDataContainer pdc = tool.getItemMeta().getPersistentDataContainer();
        int exp = pdc.getOrDefault(expKey, PersistentDataType.INTEGER, 0);
        int toolLevel = pdc.getOrDefault(levelKey, PersistentDataType.INTEGER, levels.firstKey());
        int blocks = pdc.getOrDefault(blocksKey, PersistentDataType.INTEGER, 0);
        boolean isMax = pdc.getOrDefault(maxKey, PersistentDataType.BOOLEAN, toolLevel >= maxLevel);
        Set<String> unlocked = getUnlockedSkins(tool);
        unlocked.add(skin.key());
        return createTool(skin, isAxeMode(tool), exp, toolLevel, blocks, isMax, getEnchants(tool), unlocked);
    }

    public ItemStack createNewTool() {
        return createTool(defaultSkin, false, 0, levels.firstKey(), 0, levels.firstKey() >= maxLevel, Collections.emptyMap(), Set.of(defaultSkin.key()));
    }

    public ItemStack createTool(ToolSkin skin, boolean asAxe, int exp, int level, int blocksBroken, boolean isMax, Map<FarmEnchant, Integer> enchants, Set<String> unlockedSkins) {
        ToolSkin resolvedSkin = skin != null ? skin : defaultSkin;
        Material toolType = resolvedSkin.getMaterial(asAxe);
        String toolName = asAxe ? "Machado" : "Foice";

        LevelData levelData = getLevelData(level);
        int needExp = levelData.exp();
        int fortune = levelData.fortune();

        ItemStack item = new ItemStack(toolType);
        ItemMeta meta = item.getItemMeta();
        ConfigManager cfg = plugin.getConfigManager();

        meta.displayName(cfg.toComponent(
                resolvedSkin.colored(toolName + " de Farm") + " &7[" + blocksBroken + "]"
        ));

        List<Component> lore = new ArrayList<>();
        lore.add(cfg.toComponent(""));
        lore.add(cfg.toComponent("&7Quebre plantações e ganhe mais drops"));
        lore.add(cfg.toComponent("&7por farm quebrada."));
        lore.add(cfg.toComponent(""));
        lore.add(cfg.toComponent("<gradient:#56AB2F:#A8E063>◆ Nível:</gradient> &f" + level));
        lore.add(cfg.toComponent("<gradient:#F7971E:#FFD200>◆ Fortuna:</gradient> &f" + fortune));
        lore.add(cfg.toComponent("&7◆ Skin: " + resolvedSkin.colored(resolvedSkin.displayName()) + " &8(&e" + resolvedSkin.formatBonus() + "x&8)"));

        if (!enchants.isEmpty()) {
            lore.add(cfg.toComponent(""));
            for (Map.Entry<FarmEnchant, Integer> entry : enchants.entrySet()) {
                if (entry.getValue() > 0) {
                    lore.add(cfg.toComponent(
                            "<gradient:#8E54E9:#4776E6>✦ " + entry.getKey().getDisplayName() + ":</gradient> &f" + toRoman(entry.getValue())
                    ));
                }
            }
        }

        lore.add(cfg.toComponent(""));
        if (isMax) {
            lore.add(cfg.toComponent("&aEXP Necessário: <gradient:#FF416C:#FF4B2B>MÁXIMO</gradient>"));
        } else {
            int filled = Math.max(0, Math.min(10, (int) ((exp * 10.0) / needExp)));
            String bar = "&a" + "█".repeat(filled) + "&7" + "█".repeat(10 - filled);
            lore.add(cfg.toComponent(bar + " &7(" + exp + "/" + needExp + ")"));
        }
        lore.add(cfg.toComponent(""));
        lore.add(cfg.toComponent("&7Botão direito: &eMenu &8| &7Shift+Dir: &eTrocar"));

        meta.lore(lore);

        if (asAxe) {
            // Eficiência 10 garante insta-break em melancia e abóbora até na skin de Madeira
            meta.addEnchant(Enchantment.EFFICIENCY, 10, true);
        }
        if (resolvedSkin.customModelData() > 0) {
            meta.setCustomModelData(resolvedSkin.customModelData());
        } else if (plugin.getConfig().getBoolean("skins.custom-textures", true) && BUILT_IN_TEXTURE_SKINS.contains(resolvedSkin.key())) {
            meta.setItemModel(new NamespacedKey("acore", (asAxe ? "machado_farm_" : "foice_farm_") + resolvedSkin.key()));
        }
        meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ENCHANTS);

        Set<String> mergedUnlocked = new LinkedHashSet<>();
        mergedUnlocked.add(defaultSkin.key());
        mergedUnlocked.add(resolvedSkin.key());
        if (unlockedSkins != null) mergedUnlocked.addAll(unlockedSkins);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(toolIdKey, PersistentDataType.STRING, TOOL_TAG);
        pdc.set(skinKey, PersistentDataType.STRING, resolvedSkin.key());
        pdc.set(unlockedSkinsKey, PersistentDataType.STRING, String.join(",", mergedUnlocked));
        pdc.set(axeKey, PersistentDataType.BOOLEAN, asAxe);
        pdc.set(expKey, PersistentDataType.INTEGER, exp);
        pdc.set(levelKey, PersistentDataType.INTEGER, level);
        pdc.set(blocksKey, PersistentDataType.INTEGER, blocksBroken);
        pdc.set(maxKey, PersistentDataType.BOOLEAN, isMax);
        for (Map.Entry<FarmEnchant, Integer> entry : enchants.entrySet()) {
            if (entry.getValue() > 0) {
                pdc.set(enchantKeys.get(entry.getKey()), PersistentDataType.INTEGER, entry.getValue());
            }
        }

        item.setItemMeta(meta);
        return item;
    }

    public ItemStack switchToolType(ItemStack current) {
        PersistentDataContainer pdc = current.getItemMeta().getPersistentDataContainer();
        int exp = pdc.getOrDefault(expKey, PersistentDataType.INTEGER, 0);
        int level = pdc.getOrDefault(levelKey, PersistentDataType.INTEGER, levels.firstKey());
        int blocks = pdc.getOrDefault(blocksKey, PersistentDataType.INTEGER, 0);
        boolean isMax = pdc.getOrDefault(maxKey, PersistentDataType.BOOLEAN, level >= maxLevel);
        boolean nextAsAxe = !isAxeMode(current);
        return createTool(getSkin(current), nextAsAxe, exp, level, blocks, isMax, getEnchants(current), getUnlockedSkins(current));
    }

    public HarvestResult progressAndCalculateDrops(ItemStack tool, int baseExp, int blocksHarvested, int doubleFortuneCount) {
        PersistentDataContainer pdc = tool.getItemMeta().getPersistentDataContainer();
        int exp = pdc.getOrDefault(expKey, PersistentDataType.INTEGER, 0);
        int oldLevel = pdc.getOrDefault(levelKey, PersistentDataType.INTEGER, levels.firstKey());
        int level = oldLevel;
        int totalBlocks = pdc.getOrDefault(blocksKey, PersistentDataType.INTEGER, 0) + blocksHarvested;
        boolean isMax = level >= maxLevel;

        Map<FarmEnchant, Integer> enchants = getEnchants(tool);
        int xpEnchantLvl = enchants.getOrDefault(FarmEnchant.XP, 0);
        int doubleEnchantLvl = enchants.getOrDefault(FarmEnchant.DOBRO, 0);

        ToolSkin skin = getSkin(tool);
        BoosterManager booster = plugin.getBoosterManager();
        double xpMult = (1.0 + xpEnchantLvl * 0.25) * skin.bonus() * booster.getXpMultiplier();
        int gainedExp = Math.max(0, (int) Math.round(baseExp * xpMult));

        if (!isMax && gainedExp > 0) {
            exp += gainedExp;
            while (level < maxLevel && exp >= getLevelData(level).exp()) {
                exp -= getLevelData(level).exp();
                level++;
            }
            if (level >= maxLevel) {
                exp = 0;
                isMax = true;
            }
        }

        int fortune = Math.max(1, getLevelData(level).fortune());
        int dropAmount = fortune * (blocksHarvested + doubleFortuneCount);

        boolean doubled = false;
        if (doubleEnchantLvl > 0 && ThreadLocalRandom.current().nextInt(100) < doubleEnchantLvl * 10) {
            dropAmount *= 2;
            doubled = true;
        }
        dropAmount = Math.max(1, (int) Math.round(dropAmount * skin.bonus() * booster.getDropMultiplier()));

        ItemStack updated = createTool(skin, isAxeMode(tool), exp, level, totalBlocks, isMax, enchants, getUnlockedSkins(tool));
        return new HarvestResult(updated, dropAmount, gainedExp, exp, getLevelData(level).exp(), level, level > oldLevel, isMax, doubled);
    }

    public void resetHarvestedBlock(Block block) {
        Material type = block.getType();
        if (type == Material.SUGAR_CANE) {
            Block above = block.getRelative(BlockFace.UP);
            if (above.getType() == Material.SUGAR_CANE) {
                above.setType(Material.AIR);
            }
            block.setType(Material.AIR);
            growthManager.scheduleCrop(block.getRelative(BlockFace.DOWN), Material.SUGAR_CANE);
        } else if (type == Material.MELON || type == Material.PUMPKIN) {
            block.setType(Material.AIR);
            growthManager.scheduleCrop(block, type);
        } else if (type == Material.COCOA && block.getBlockData() instanceof Cocoa cocoa) {
            cocoa.setAge(0);
            block.setBlockData(cocoa);
            growthManager.scheduleCrop(block, type);
        } else if (block.getBlockData() instanceof Ageable ageable) {
            ageable.setAge(0);
            block.setBlockData(ageable);
            growthManager.scheduleCrop(block, type);
        }
    }

    public boolean isProtectingSoil(Block block) {
        Material above = block.getRelative(BlockFace.UP).getType();
        CropManager.CropData cropAbove = cropManager.getByBlock(above);
        if (cropAbove == null) return false;
        if (above == Material.SUGAR_CANE) {
            return block.getType() == Material.SAND && block.getRelative(BlockFace.DOWN).getType() != Material.SUGAR_CANE;
        }
        return cropAbove.blockType() != Material.COCOA && above != Material.MELON && above != Material.PUMPKIN;
    }

    public boolean hasAttachedCocoa(Block log) {
        for (BlockFace face : CARDINALS) {
            if (log.getRelative(face).getType() == Material.COCOA) {
                return true;
            }
        }
        return false;
    }

    private LevelData getLevelData(int level) {
        LevelData exact = levels.get(level);
        if (exact != null) return exact;
        Map.Entry<Integer, LevelData> floor = levels.floorEntry(level);
        return floor != null ? floor.getValue() : levels.firstEntry().getValue();
    }

    public static String toRoman(int number) {
        return switch (number) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(number);
        };
    }

    public record LevelData(int exp, int fortune) {}
    public record BookData(FarmEnchant enchant, int level) {}
    public record HarvestResult(
            ItemStack updatedTool,
            int dropAmount,
            int gainedExp,
            int currentExp,
            int needExp,
            int level,
            boolean leveledUp,
            boolean isMax,
            boolean doubled
    ) {}
}
