package com.afarm.menu;

import com.afarm.AFarm;
import com.afarm.enums.FarmEnchant;
import com.afarm.manager.ConfigManager;
import com.afarm.manager.StatsManager;
import com.afarm.manager.ToolManager;
import io.github.airtonweb.aeconomy.api.Economy;
import io.github.airtonweb.aeconomy.api.MoneyFormat;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.*;

public class ToolEnchantMenu implements Listener {

    private static final int SLOT_TOOL_PREVIEW = 4;
    private static final int SLOT_BALANCE = 38;
    private static final int SLOT_SKINS = 40;
    private static final int SLOT_TOP = 42;
    private static final int[] TOP_SLOTS = {10, 11, 12, 13, 14, 15, 16, 20, 22, 24};

    private static final Map<Integer, FarmEnchant> SLOT_MAP = Map.of(
            19, FarmEnchant.AREA,
            21, FarmEnchant.VELOCIDADE,
            23, FarmEnchant.XP,
            25, FarmEnchant.DOBRO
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
                45,
                cfg.getComponent("menu.title")
        );
        fillStyled(inv, 5);
        updateItems(inv, player, hand);
        player.openInventory(inv);
    }

    private static final int[] PODIUM_SLOTS = {4, 12, 14, 19, 20, 21, 22, 23, 24, 25};

    public void openTopMenu(Player player) {
        ConfigManager cfg = plugin.getConfigManager();
        StatsManager stats = plugin.getStatsManager();
        Inventory inv = Bukkit.createInventory(
                new TopMenuHolder(),
                45,
                cfg.toComponent("<gradient:#FF4E00:#FFD700><bold>Rankings</bold></gradient> &8» <gradient:#56AB2F:#A8E063>Plantações</gradient>")
        );

        List<StatsManager.PlayerStat> top = stats.getTop(10);
        long leaderBlocks = top.isEmpty() ? 0L : top.get(0).blocks();

        for (int i = 0; i < PODIUM_SLOTS.length; i++) {
            int pos = i + 1;
            if (i < top.size()) {
                StatsManager.PlayerStat entry = top.get(i);
                List<String> lore = new ArrayList<>();
                lore.add("");
                lore.add(" &8▪ &7Plantações: &a" + MoneyFormat.format(entry.blocks()));
                if (pos == 1) {
                    lore.add(" &8▪ &6👑 Líder do servidor!");
                } else if (leaderBlocks > entry.blocks()) {
                    lore.add(" &8▪ &7Atrás do #1: &c-" + MoneyFormat.format(leaderBlocks - entry.blocks()));
                }
                inv.setItem(PODIUM_SLOTS[i], buildPlayerHead(entry.uuid(), entry.name(),
                        podiumTitle(pos, entry.name()), lore));
            } else {
                inv.setItem(PODIUM_SLOTS[i], buildEmptyHead(pos));
            }
        }

        ItemStack sep = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta sepMeta = sep.getItemMeta();
        sepMeta.displayName(Component.empty());
        sep.setItemMeta(sepMeta);
        for (int s = 27; s <= 35; s++) inv.setItem(s, sep);

        ItemStack allTops = new ItemStack(Material.NETHER_STAR);
        ItemMeta aMeta = allTops.getItemMeta();
        aMeta.displayName(cfg.toComponent("<gradient:#FF4E00:#FFD700><bold>Todos os Rankings</bold></gradient>"));
        aMeta.lore(List.of(Component.empty(), cfg.toComponent("&7Abrir o menu geral de &f/tops")));
        allTops.setItemMeta(aMeta);
        inv.setItem(38, allTops);

        int myRank = stats.getRank(player.getUniqueId());
        long myBlocks = stats.getBlocks(player.getUniqueId());
        inv.setItem(40, buildPlayerHead(player.getUniqueId(), player.getName(),
                "<gradient:#FF4E00:#FFD700><bold>Sua Posição</bold></gradient>",
                List.of(
                        "",
                        " &8▪ &7Posição: &e" + (myRank > 0 ? "#" + myRank : "-"),
                        " &8▪ &7Plantações: &a" + MoneyFormat.format(myBlocks)
                )));

        ItemStack back = new ItemStack(Material.ARROW);
        ItemMeta bMeta = back.getItemMeta();
        bMeta.displayName(cfg.toComponent("<gradient:#FF416C:#FF4B2B><bold>Voltar</bold></gradient>"));
        bMeta.lore(List.of(cfg.toComponent("&7Voltar para o menu da foice")));
        back.setItemMeta(bMeta);
        inv.setItem(42, back);

        player.openInventory(inv);
    }

    private ItemStack buildEmptyHead(int pos) {
        ConfigManager cfg = plugin.getConfigManager();
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta meta = head.getItemMeta();
        meta.displayName(cfg.toComponent("&8#" + pos + " &7• &7Vaga disponível"));
        meta.lore(List.of(Component.empty(), cfg.toComponent("&7Jogue para conquistar esta posição!")));
        head.setItemMeta(meta);
        return head;
    }

    private String podiumTitle(int pos, String name) {
        return switch (pos) {
            case 1 -> "<gradient:#FFD700:#FF8C00><bold>1º Lugar</bold></gradient> &8• &f" + name;
            case 2 -> "<gradient:#E0E0E0:#A8A8A8><bold>2º Lugar</bold></gradient> &8• &f" + name;
            case 3 -> "<gradient:#CD7F32:#FFAA00><bold>3º Lugar</bold></gradient> &8• &f" + name;
            default -> "&e" + pos + "º Lugar &8• &f" + name;
        };
    }

    public double getPriceForLevel(FarmEnchant enchant, int nextLevel) {
        EnchantPricing p = pricing.getOrDefault(enchant, new EnchantPricing(2000.0, 1.5));
        return Math.round(p.basePrice() * Math.pow(p.multiplier(), Math.max(0, nextLevel - 1)));
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof TopMenuHolder) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            if (event.getRawSlot() == 38) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
                player.performCommand("tops");
            } else if (event.getRawSlot() == 42) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 0.9f);
                if (toolManager.isTool(player.getInventory().getItemInMainHand())) {
                    open(player);
                } else {
                    player.closeInventory();
                }
            }
            return;
        }
        if (!(holder instanceof EnchantMenuHolder)) return;
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getInventory().getSize()) return;

        if (event.getRawSlot() == SLOT_SKINS) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
            plugin.getSkinMenu().open(player);
            return;
        }

        if (event.getRawSlot() == SLOT_TOP) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
            openTopMenu(player);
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
        StatsManager stats = plugin.getStatsManager();

        // Slot 4: Preview da própria Foice equipada
        inv.setItem(SLOT_TOOL_PREVIEW, tool.clone());

        // Linha central (19, 21, 23, 25): Encantamentos com barra de progresso
        double balance = economy != null ? economy.getBalance(player.getUniqueId(), currency) : 0.0;
        for (Map.Entry<Integer, FarmEnchant> entry : SLOT_MAP.entrySet()) {
            inv.setItem(entry.getKey(), createEnchantIcon(entry.getValue(), tool, balance));
        }

        // Slot 38: Saldo + Estatísticas de Farm
        ItemStack balItem = new ItemStack(Material.GOLD_INGOT);
        ItemMeta balMeta = balItem.getItemMeta();
        String formattedBal = economy != null
                ? MoneyFormat.format(balance)
                : cfg.getRawMessage("menu.balance-unavailable");
        int rank = stats.getRank(player.getUniqueId());
        long blocks = stats.getBlocks(player.getUniqueId());
        balMeta.displayName(cfg.getComponent("menu.balance-title"));
        balMeta.lore(List.of(
                Component.empty(),
                cfg.getComponent("menu.balance-line", "currency", currency, "balance", formattedBal),
                cfg.toComponent("<gradient:#F7971E:#FFD200>◆ Ranking:</gradient> &e" + (rank > 0 ? "#" + rank : "-")),
                cfg.toComponent("&7◆ Plantações: &f" + MoneyFormat.format(blocks))
        ));
        balItem.setItemMeta(balMeta);
        inv.setItem(SLOT_BALANCE, balItem);

        // Slot 40: Botão de Skins
        var currentSkin = toolManager.getSkin(tool);
        ItemStack skinsBtn = new ItemStack(Material.NETHER_STAR);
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

        // Slot 42: Botão Top 10 Farm
        ItemStack topBtn = new ItemStack(Material.WHEAT);
        ItemMeta topMeta = topBtn.getItemMeta();
        topMeta.displayName(cfg.toComponent("<gradient:#F7971E:#FFD200><bold>Top 10 Farm</bold></gradient>"));
        topMeta.lore(List.of(
                Component.empty(),
                cfg.toComponent("&7Veja os maiores fazendeiros"),
                cfg.toComponent("&7do servidor."),
                Component.empty(),
                cfg.toComponent("&a▸ Clique para abrir")
        ));
        topBtn.setItemMeta(topMeta);
        inv.setItem(SLOT_TOP, topBtn);
    }

    private ItemStack createEnchantIcon(FarmEnchant enchant, ItemStack tool, double playerBalance) {
        ConfigManager cfg = plugin.getConfigManager();
        int current = toolManager.getEnchantLevel(tool, enchant);
        int max = enchant.getMaxLevel();
        boolean isMax = current >= max;

        ItemStack item = new ItemStack(iconFor(enchant));
        ItemMeta meta = item.getItemMeta();
        meta.displayName(cfg.getComponent("menu.enchant-title", "enchant", enchant.getDisplayName()));

        int filled = max > 0 ? Math.min(10, (int) Math.round((current * 10.0) / max)) : 10;
        String bar = "&a" + "█".repeat(filled) + "&7" + "█".repeat(10 - filled);

        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        lore.add(cfg.getComponent("menu.enchant-description", "description", enchant.getDescription()));
        lore.add(Component.empty());
        lore.add(cfg.getComponent("menu.enchant-current",
                "current", String.valueOf(current),
                "max", String.valueOf(max)));
        lore.add(cfg.toComponent(" " + bar));

        if (isMax) {
            lore.add(Component.empty());
            lore.add(cfg.getComponent("menu.enchant-max"));
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
        } else {
            int nextLvl = current + 1;
            double price = getPriceForLevel(enchant, nextLvl);
            lore.add(Component.empty());
            lore.add(cfg.getComponent("menu.enchant-next", "next", ToolManager.toRoman(nextLvl)));
            lore.add(cfg.getComponent("menu.enchant-price",
                    "price", MoneyFormat.format(price),
                    "currency", currency));
            lore.add(playerBalance >= price
                    ? cfg.getComponent("menu.enchant-click")
                    : cfg.toComponent("&c✖ Saldo insuficiente"));
        }

        meta.lore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack buildPlayerHead(UUID uuid, String name, String title, List<String> loreLines) {
        ConfigManager cfg = plugin.getConfigManager();
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        OfflinePlayer off = Bukkit.getOfflinePlayer(uuid);
        meta.setOwningPlayer(off);
        meta.displayName(cfg.toComponent(title));
        List<Component> lore = new ArrayList<>();
        for (String line : loreLines) lore.add(cfg.toComponent(line));
        meta.lore(lore);
        head.setItemMeta(meta);
        return head;
    }

    private void fillStyled(Inventory inv, int rows) {
        ItemStack border = makePane(Material.BLACK_STAINED_GLASS_PANE);
        ItemStack inner = makePane(Material.GRAY_STAINED_GLASS_PANE);
        int size = rows * 9;
        for (int i = 0; i < size; i++) {
            int r = i / 9, c = i % 9;
            inv.setItem(i, (r == 0 || r == rows - 1 || c == 0 || c == 8) ? border : inner);
        }
    }

    private ItemStack makePane(Material mat) {
        ItemStack pane = new ItemStack(mat);
        ItemMeta meta = pane.getItemMeta();
        meta.displayName(Component.empty());
        pane.setItemMeta(meta);
        return pane;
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
        @Override public Inventory getInventory() { return null; }
    }

    private static final class TopMenuHolder implements InventoryHolder {
        @Override public Inventory getInventory() { return null; }
    }
}
