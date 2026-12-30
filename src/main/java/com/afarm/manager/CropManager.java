package com.afarm.manager;

import com.afarm.AFarm;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

public class CropManager {

    private static final String SEED_TAG = "modifiedCropSeeds";

    private final AFarm plugin;
    private final NamespacedKey seedKey;
    private final NamespacedKey cropItemKey;

    private final Map<String, CropData> byKey = new LinkedHashMap<>();
    private final Map<Material, CropData> byBlock = new EnumMap<>(Material.class);
    private final Map<Material, CropData> bySeedItem = new EnumMap<>(Material.class);

    private boolean customDropEnabled = true;
    private List<String> defaultDropLore = List.of();

    public CropManager(AFarm plugin) {
        this.plugin = plugin;
        this.seedKey = new NamespacedKey(plugin, "seeds");
        this.cropItemKey = new NamespacedKey(plugin, "crop_item");
        reload();
    }

    public void reload() {
        byKey.clear();
        byBlock.clear();
        bySeedItem.clear();

        customDropEnabled = plugin.getConfig().getBoolean("options.custom-drop", true);
        defaultDropLore = plugin.getConfig().getStringList("options.default-drop-lore");
        if (defaultDropLore.isEmpty()) {
            defaultDropLore = List.of("", "&7Item especial de farm.", "&7Use para compactar e vender.");
        }

        List<CropSpec> defaults = List.of(
                new CropSpec("trigo", "Trigo", Material.WHEAT, null, Material.WHEAT_SEEDS, Material.WHEAT, Material.FARMLAND),
                new CropSpec("batata", "Batata", Material.POTATOES, null, Material.POTATO, Material.POTATO, Material.FARMLAND),
                new CropSpec("cenoura", "Cenoura", Material.CARROTS, null, Material.CARROT, Material.CARROT, Material.FARMLAND),
                new CropSpec("fungo", "Nether Wart", Material.NETHER_WART, null, Material.NETHER_WART, Material.NETHER_WART, Material.SOUL_SAND),
                new CropSpec("abobora", "Abóbora", Material.PUMPKIN, Material.PUMPKIN_STEM, Material.PUMPKIN_SEEDS, Material.PUMPKIN, Material.FARMLAND),
                new CropSpec("melancia", "Melancia", Material.MELON, Material.MELON_STEM, Material.MELON_SEEDS, Material.MELON_SLICE, Material.FARMLAND),
                new CropSpec("cana", "Cana de Açúcar", Material.SUGAR_CANE, null, Material.SUGAR_CANE, Material.SUGAR_CANE, Material.SAND),
                new CropSpec("cacau", "Cacau", Material.COCOA, null, Material.COCOA_BEANS, Material.COCOA_BEANS, Material.JUNGLE_LOG)
        );

        ConfigurationSection section = plugin.getConfig().getConfigurationSection("crops");
        for (CropSpec spec : defaults) {
            boolean active = true;
            int exp = 1;
            Material dropItem = spec.defaultDrop();
            String dropName = "<gradient:#56AB2F:#A8E063>" + spec.displayName() + "</gradient>";
            List<String> dropLore = defaultDropLore;

            if (section != null) {
                ConfigurationSection cs = section.getConfigurationSection(spec.key());
                if (cs != null) {
                    active = cs.getBoolean("active", true);
                    exp = Math.max(0, cs.getInt("exp", 1));
                    String itemName = cs.getString("item");
                    if (itemName != null) {
                        Material parsed = Material.matchMaterial(itemName);
                        if (parsed != null && parsed.isItem()) {
                            dropItem = parsed;
                        } else {
                            plugin.getLogger().warning("Item inválido em crops." + spec.key() + ".item: " + itemName);
                        }
                    }
                    String customName = cs.getString("drop-name");
                    if (customName != null && !customName.isEmpty()) {
                        dropName = customName;
                    }
                    List<String> customLore = cs.getStringList("drop-lore");
                    if (!customLore.isEmpty()) {
                        dropLore = customLore;
                    }
                }
            }

            CropData data = new CropData(
                    spec.key(),
                    spec.displayName(),
                    spec.blockType(),
                    spec.stemType(),
                    spec.seedItem(),
                    dropItem,
                    dropName,
                    List.copyOf(dropLore),
                    spec.soil(),
                    "afarm.farm." + spec.key(),
                    active,
                    exp
            );

            byKey.put(spec.key(), data);
            byBlock.put(spec.blockType(), data);
            if (spec.stemType() != null) {
                byBlock.put(spec.stemType(), data);
                if (spec.stemType() == Material.MELON_STEM) {
                    byBlock.put(Material.ATTACHED_MELON_STEM, data);
                } else if (spec.stemType() == Material.PUMPKIN_STEM) {
                    byBlock.put(Material.ATTACHED_PUMPKIN_STEM, data);
                }
            }
            bySeedItem.put(spec.seedItem(), data);
        }
    }

    public CropData getByKey(String key) {
        return key == null ? null : byKey.get(key.toLowerCase(Locale.ROOT));
    }

    public CropData getByBlock(Material material) {
        return byBlock.get(material);
    }

    public CropData getBySeedItem(Material material) {
        return bySeedItem.get(material);
    }

    public Collection<String> getKeys() {
        return Collections.unmodifiableSet(byKey.keySet());
    }

    public NamespacedKey getCropItemKey() {
        return cropItemKey;
    }

    public boolean isCustomSeed(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return false;
        String id = item.getItemMeta().getPersistentDataContainer().get(seedKey, PersistentDataType.STRING);
        return SEED_TAG.equals(id);
    }

    public String getCustomDropKey(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(cropItemKey, PersistentDataType.STRING);
    }

    public boolean isCustomDrop(ItemStack item) {
        return getCustomDropKey(item) != null;
    }

    public ItemStack createDropItem(CropData crop, int amount) {
        ItemStack item = new ItemStack(crop.dropItem(), amount);
        if (!customDropEnabled) {
            return item;
        }

        ItemMeta meta = item.getItemMeta();
        ConfigManager cfg = plugin.getConfigManager();

        meta.displayName(cfg.toComponent(crop.dropName()));
        List<Component> lore = new ArrayList<>(crop.dropLore().size());
        for (String line : crop.dropLore()) {
            lore.add(cfg.toComponent(line));
        }
        meta.lore(lore);
        meta.getPersistentDataContainer().set(cropItemKey, PersistentDataType.STRING, crop.key());

        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createSeedItem(CropData crop, int amount) {
        ItemStack item = new ItemStack(crop.seedItem(), amount);
        ItemMeta meta = item.getItemMeta();
        ConfigManager cfg = plugin.getConfigManager();

        meta.displayName(cfg.toComponent("<gradient:#F7971E:#FFD200>Semente de " + crop.displayName() + "</gradient>"));
        meta.lore(List.of(
                cfg.toComponent(""),
                cfg.toComponent("&7Você só pode plantar com esta semente.")
        ));
        meta.addEnchant(Enchantment.SHARPNESS, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(seedKey, PersistentDataType.STRING, SEED_TAG);

        // Seta o ItemMeta depois de gravar o PDC para não perder a marcação da semente
        item.setItemMeta(meta);
        return item;
    }

    private record CropSpec(
            String key,
            String displayName,
            Material blockType,
            Material stemType,
            Material seedItem,
            Material defaultDrop,
            Material soil
    ) {}

    public record CropData(
            String key,
            String displayName,
            Material blockType,
            Material stemType,
            Material seedItem,
            Material dropItem,
            String dropName,
            List<String> dropLore,
            Material soil,
            String permission,
            boolean active,
            int exp
    ) {}
}
