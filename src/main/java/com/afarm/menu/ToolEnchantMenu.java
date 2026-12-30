package com.afarm.menu;

import com.afarm.AFarm;
import com.afarm.enums.FarmEnchant;
import com.afarm.manager.ConfigManager;
import com.afarm.manager.ToolManager;
import io.github.airtonweb.aeconomy.api.Economy;
import io.github.airtonweb.aeconomy.api.MoneyFormat;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public class ToolEnchantMenu implements Listener {

    private static final int SLOT_BALANCE = 4;
    private static final int SLOT_SKINS = 22;
    private static final Map<Integer, FarmEnchant> SLOT_MAP = Map.of(
            10, FarmEnchant.AREA,
            12, FarmEnchant.VELOCIDADE,
            14, FarmEnchant.XP,
            16, FarmEnchant.DOBRO
    );

    private final AFarm plugin;
    private final ToolManager toolManager;
    private final Economy economy;

    private String currency = "coins";
    private final Map<FarmEnchant, EnchantPricing> pricing = new EnumMap<>(FarmEnchant.class);

    public ToolEnchantMenu(AFarm plugin, ToolManager toolManager, Economy economy) {
        this.plugin = plugin;
        this.toolManager = toolManager;
        this.economy = economy;
        reload();
    }

    public void reload() {
        pricing.clear();
        var config = plugin.getConfig();
        currency = config.getString("enchants.currency", "coins");

        Map<FarmEnchant, EnchantPricing> defaults = Map.of(
                FarmEnchant.AREA, new EnchantPricing(5000.0, 1.5),
                FarmEnchant.VELOCIDADE, new EnchantPricing(2500.0, 1.5),
                FarmEnchant.XP, new EnchantPricing(1500.0, 1.4),
                FarmEnchant.DOBRO, new EnchantPricing(3000.0, 1.5)
        );

        ConfigurationSection section = config.getConfigurationSection("enchants");
        for (FarmEnchant enchant : FarmEnchant.values()) {
            EnchantPricing def = defaults.get(enchant);
            double base = def.basePrice();
            double mult = def.multiplier();
            if (section != null) {
                ConfigurationSection es = section.getConfigurationSection(enchant.getKey());
                if (es != null) {
                    base = Math.max(1.0, es.getDouble("base-price", base));
                    mult = Math.max(1.0, es.getDouble("price-multiplier", mult));
                }
            }
            pricing.put(enchant, new EnchantPricing(base, mult));
        }
    }

    public void open(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!toolManager.isTool(hand)) return;

        ConfigManager cfg = plugin.getConfigManager();
        Inventory inv = Bukkit.createInventory(
                new EnchantMenuHolder(),
                27,
                cfg.getComponent("menu.title")
        );
        updateItems(inv, player, hand);
        player.openInventory(inv);
    }

    public double getPriceForLevel(FarmEnchant enchant, int nextLevel) {
        EnchantPricing p = pricing.getOrDefault(enchant, new EnchantPricing(2000.0, 1.5));
        return Math.round(p.basePrice() * Math.pow(p.multiplier(), Math.max(0, nextLevel - 1)));
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof EnchantMenuHolder)) return;
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getInventory().getSize()) return;

        if (event.getRawSlot() == SLOT_SKINS) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
            plugin.getSkinMenu().open(player);
            return;
        }

        FarmEnchant enchant = SLOT_MAP.get(event.getRawSlot());
        if (enchant == null) return;

        ConfigManager cfg = plugin.getConfigManager();
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!toolManager.isTool(hand)) {
            player.closeInventory();
            return;
        }

        int currentLvl = toolManager.getEnchantLevel(hand, enchant);
        if (currentLvl >= enchant.getMaxLevel()) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            cfg.msg(player, "messages.enchant-max-level");
            return;
        }

        if (economy == null) {
            cfg.msg(player, "messages.economy-unavailable");
            return;
        }

        int nextLvl = currentLvl + 1;
        double price = getPriceForLevel(enchant, nextLvl);
        if (!economy.removeBalance(player.getUniqueId(), currency, price)) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            cfg.msg(player, "messages.not-enough-money",
                    "price", MoneyFormat.format(price),
                    "currency", currency);
            return;
        }

        ItemStack upgraded = toolManager.applyEnchant(hand, enchant, nextLvl);
        player.getInventory().setItemInMainHand(upgraded);
        player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 0.8f, 1.2f);
        cfg.msg(player, "messages.enchant-bought",
                "enchant", enchant.getDisplayName(),
                "level", ToolManager.toRoman(nextLvl),
                "price", MoneyFormat.format(price),
                "currency", currency);

        updateItems(event.getInventory(), player, upgraded);
    }

    private void updateItems(Inventory inv, Player player, ItemStack tool) {
        ConfigManager cfg = plugin.getConfigManager();

        // Saldo do jogador no topo
        ItemStack balItem = new ItemStack(Material.GOLD_INGOT);
        ItemMeta balMeta = balItem.getItemMeta();
        String formattedBal = economy != null
                ? MoneyFormat.format(economy.getBalance(player.getUniqueId(), currency))
                : cfg.getRawMessage("menu.balance-unavailable");
        balMeta.displayName(cfg.getComponent("menu.balance-title"));
        balMeta.lore(List.of(
                Component.empty(),
                cfg.getComponent("menu.balance-line", "currency", currency, "balance", formattedBal)
        ));
        balItem.setItemMeta(balMeta);
        inv.setItem(SLOT_BALANCE, balItem);

        for (Map.Entry<Integer, FarmEnchant> entry : SLOT_MAP.entrySet()) {
            inv.setItem(entry.getKey(), createEnchantIcon(entry.getValue(), tool));
        }

        var currentSkin = toolManager.getSkin(tool);
        ItemStack skinsBtn = new ItemStack(currentSkin.hoe());
        ItemMeta skinsMeta = skinsBtn.getItemMeta();
        skinsMeta.displayName(cfg.getComponent("menu.skins-button-name"));
        skinsMeta.lore(List.of(
                Component.empty(),
                cfg.getComponent("menu.skins-button-current",
                        "skin", currentSkin.colored(currentSkin.displayName()),
                        "bonus", currentSkin.formatBonus()),
                cfg.getComponent("menu.skins-button-unlocked",
                        "unlocked", String.valueOf(toolManager.getUnlockedSkins(tool).size()),
                        "total", String.valueOf(toolManager.getAllSkins().size())),
                Component.empty(),
                cfg.getComponent("menu.skins-button-click")
        ));
        skinsMeta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        skinsBtn.setItemMeta(skinsMeta);
        inv.setItem(SLOT_SKINS, skinsBtn);
    }

    private ItemStack createEnchantIcon(FarmEnchant enchant, ItemStack tool) {
        ConfigManager cfg = plugin.getConfigManager();
        int current = toolManager.getEnchantLevel(tool, enchant);
        boolean isMax = current >= enchant.getMaxLevel();

        ItemStack item = new ItemStack(iconFor(enchant));
        ItemMeta meta = item.getItemMeta();
        meta.displayName(cfg.getComponent("menu.enchant-title", "enchant", enchant.getDisplayName()));

        List<Component> lore = new ArrayList<>();
        lore.add(cfg.getComponent("menu.enchant-description", "description", enchant.getDescription()));
        lore.add(Component.empty());
        lore.add(cfg.getComponent("menu.enchant-current",
                "current", String.valueOf(current),
                "max", String.valueOf(enchant.getMaxLevel())));

        if (isMax) {
            lore.add(Component.empty());
            lore.add(cfg.getComponent("menu.enchant-max"));
        } else {
            int nextLvl = current + 1;
            double price = getPriceForLevel(enchant, nextLvl);
            lore.add(cfg.getComponent("menu.enchant-next", "next", ToolManager.toRoman(nextLvl)));
            lore.add(cfg.getComponent("menu.enchant-price",
                    "price", MoneyFormat.format(price),
                    "currency", currency));
            lore.add(Component.empty());
            lore.add(cfg.getComponent("menu.enchant-click"));
        }

        meta.lore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
        return item;
    }

    private Material iconFor(FarmEnchant enchant) {
        return switch (enchant) {
            case AREA -> Material.GOLDEN_HOE;
            case VELOCIDADE -> Material.SUGAR;
            case XP -> Material.EXPERIENCE_BOTTLE;
            case DOBRO -> Material.EMERALD;
        };
    }

    private record EnchantPricing(double basePrice, double multiplier) {}

    private static final class EnchantMenuHolder implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }
}
