package com.afarm.manager;

import com.afarm.AFarm;
import com.afarm.enums.FarmEnchant;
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
    private static final BlockFace[] CARDINALS = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    private final AFarm plugin;
    private final CropManager cropManager;
    private final CropGrowthManager growthManager;

    private final NamespacedKey toolIdKey;
    private final NamespacedKey expKey;
    private final NamespacedKey levelKey;
    private final NamespacedKey blocksKey;
    private final NamespacedKey maxKey;
    private final NamespacedKey bookEnchantKey;
    private final NamespacedKey bookLevelKey;
    private final Map<FarmEnchant, NamespacedKey> enchantKeys = new EnumMap<>(FarmEnchant.class);

    private final NavigableMap<Integer, LevelData> levels = new TreeMap<>();
    private int maxLevel = 1;
    private BukkitTask effectTask;

    public ToolManager(AFarm plugin, CropManager cropManager, CropGrowthManager growthManager) {
        this.plugin = plugin;
        this.cropManager = cropManager;
        this.growthManager = growthManager;
        this.toolIdKey = new NamespacedKey(plugin, "tool_id");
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
        if (item.getType() != Material.DIAMOND_HOE && item.getType() != Material.DIAMOND_AXE) return false;
        String id = item.getItemMeta().getPersistentDataContainer().get(toolIdKey, PersistentDataType.STRING);
        return TOOL_TAG.equals(id);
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
        return createTool(tool.getType(), exp, toolLevel, blocks, isMax, enchants);
    }

    public ItemStack createNewTool() {
        return createTool(Material.DIAMOND_HOE, 0, levels.firstKey(), 0, levels.firstKey() >= maxLevel, Collections.emptyMap());
    }

    public ItemStack createTool(Material type, int exp, int level, int blocksBroken, boolean isMax, Map<FarmEnchant, Integer> enchants) {
        Material toolType = type == Material.DIAMOND_AXE ? Material.DIAMOND_AXE : Material.DIAMOND_HOE;
        String toolName = toolType == Material.DIAMOND_HOE ? "Enxada" : "Machado";

        LevelData levelData = getLevelData(level);
        int needExp = levelData.exp();
        int fortune = levelData.fortune();

        ItemStack item = new ItemStack(toolType);
        ItemMeta meta = item.getItemMeta();
        ConfigManager cfg = plugin.getConfigManager();

        meta.displayName(cfg.toComponent(
                "<gradient:#F7971E:#FFD200>" + toolName + " de Farm</gradient> &7[" + blocksBroken + "]"
        ));

        List<Component> lore = new ArrayList<>();
        lore.add(cfg.toComponent(""));
        lore.add(cfg.toComponent("&7Quebre plantações e ganhe mais drops"));
        lore.add(cfg.toComponent("&7por farm quebrada."));
        lore.add(cfg.toComponent(""));
        lore.add(cfg.toComponent("<gradient:#56AB2F:#A8E063>◆ Nível:</gradient> &f" + level));
        lore.add(cfg.toComponent("<gradient:#F7971E:#FFD200>◆ Fortuna:</gradient> &f" + fortune));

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
        lore.add(cfg.toComponent("&7Botão direito: &eEncantamentos &8| &7Shift+Dir: &eTrocar"));

        meta.lore(lore);

        if (toolType == Material.DIAMOND_AXE) {
            meta.addEnchant(Enchantment.EFFICIENCY, 5, true);
        }
        meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(toolIdKey, PersistentDataType.STRING, TOOL_TAG);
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
        Material next = current.getType() == Material.DIAMOND_HOE ? Material.DIAMOND_AXE : Material.DIAMOND_HOE;
        return createTool(next, exp, level, blocks, isMax, getEnchants(current));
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

        BoosterManager booster = plugin.getBoosterManager();
        double xpMult = (1.0 + xpEnchantLvl * 0.25) * booster.getXpMultiplier();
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
        dropAmount = Math.max(1, (int) Math.round(dropAmount * booster.getDropMultiplier()));

        ItemStack updated = createTool(tool.getType(), exp, level, totalBlocks, isMax, enchants);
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
