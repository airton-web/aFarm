package com.afarm.menu;

import com.afarm.AFarm;
import com.afarm.enums.ToolSkin;
import com.afarm.manager.ConfigManager;
import com.afarm.manager.ToolManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public class ToolSkinMenu implements Listener {

    private static final int[] SKIN_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25
    };

    private final AFarm plugin;
    private final ToolManager toolManager;

    public ToolSkinMenu(AFarm plugin, ToolManager toolManager) {
        this.plugin = plugin;
        this.toolManager = toolManager;
    }

    public void open(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!toolManager.isTool(hand)) return;

        List<ToolSkin> allSkins = new ArrayList<>(toolManager.getAllSkins());
        int size = allSkins.size() > 7 ? 36 : 27;
        int backSlot = size - 5;

        SkinMenuHolder holder = new SkinMenuHolder(backSlot);
        Inventory inv = Bukkit.createInventory(holder, size, plugin.getConfigManager().getComponent("skin-menu.title"));
        holder.inventory = inv;

        fill(inv);
        populate(inv, holder, hand, allSkins);
        player.openInventory(inv);
    }

    private void populate(Inventory inv, SkinMenuHolder holder, ItemStack tool, List<ToolSkin> allSkins) {
        ConfigManager cfg = plugin.getConfigManager();
        ToolSkin equipped = toolManager.getSkin(tool);
        Set<String> unlocked = toolManager.getUnlockedSkins(tool);

        holder.slotSkins.clear();
        int count = Math.min(allSkins.size(), SKIN_SLOTS.length);
        for (int i = 0; i < count; i++) {
            ToolSkin skin = allSkins.get(i);
            int slot = SKIN_SLOTS[i];
            boolean isEquipped = skin.key().equals(equipped.key());
            boolean isUnlocked = unlocked.contains(skin.key());

            inv.setItem(slot, buildSkinIcon(skin, isUnlocked, isEquipped));
            holder.slotSkins.put(slot, skin.key());
        }

        ItemStack back = new ItemStack(Material.ARROW);
        ItemMeta backMeta = back.getItemMeta();
        backMeta.displayName(cfg.getComponent("skin-menu.back-name"));
        backMeta.lore(List.of(cfg.getComponent("skin-menu.back-lore")));
        back.setItemMeta(backMeta);
        inv.setItem(holder.backSlot, back);
    }

    private ItemStack buildSkinIcon(ToolSkin skin, boolean unlocked, boolean equipped) {
        ConfigManager cfg = plugin.getConfigManager();
        ItemStack item = new ItemStack(unlocked ? skin.hoe() : Material.GRAY_DYE);
        ItemMeta meta = item.getItemMeta();

        meta.displayName(cfg.getComponent("skin-menu.skin-name",
                "skin", skin.colored(skin.displayName())));

        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        lore.add(cfg.getComponent("skin-menu.skin-bonus", "bonus", skin.formatBonus()));
        lore.add(Component.empty());

        if (equipped) {
            lore.add(cfg.getComponent("skin-menu.status-equipped"));
            meta.addEnchant(Enchantment.SHARPNESS, 1, true);
        } else if (unlocked) {
            lore.add(cfg.getComponent("skin-menu.status-unlocked"));
        } else {
            lore.add(cfg.getComponent("skin-menu.status-locked"));
        }

        if (unlocked) {
            if (skin.customModelData() > 0) {
                meta.setCustomModelData(skin.customModelData());
            } else if (plugin.getConfig().getBoolean("skins.custom-textures", true)
                    && Set.of("madeira", "pedra", "ferro", "ouro", "diamante", "netherite").contains(skin.key())) {
                meta.setItemModel(new NamespacedKey("acore", "foice_farm_" + skin.key()));
            }
        }

        meta.lore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof SkinMenuHolder holder)) return;
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getInventory()) return;

        int slot = event.getSlot();
        if (slot == holder.backSlot) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 0.9f);
            plugin.getEnchantMenu().open(player);
            return;
        }

        String skinKey = holder.slotSkins.get(slot);
        if (skinKey == null) return;

        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!toolManager.isTool(hand)) {
            player.closeInventory();
            return;
        }

        ToolSkin skin = toolManager.getSkinByKey(skinKey);
        if (skin == null) return;

        ConfigManager cfg = plugin.getConfigManager();
        if (!toolManager.hasUnlockedSkin(hand, skinKey)) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            cfg.msg(player, "messages.skin-locked");
            return;
        }

        if (toolManager.getSkin(hand).key().equals(skinKey)) {
            return;
        }

        ItemStack updated = toolManager.applySkin(hand, skin);
        player.getInventory().setItemInMainHand(updated);
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
        cfg.msg(player, "messages.skin-equipped", "skin", skin.displayName());

        populate(event.getInventory(), holder, updated, new ArrayList<>(toolManager.getAllSkins()));
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof SkinMenuHolder) {
            event.setCancelled(true);
        }
    }

    private void fill(Inventory inv) {
        ItemStack border = makePane(Material.BLACK_STAINED_GLASS_PANE);
        ItemStack inner = makePane(Material.GRAY_STAINED_GLASS_PANE);
        int rows = inv.getSize() / 9;
        for (int i = 0; i < inv.getSize(); i++) {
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

    private static final class SkinMenuHolder implements InventoryHolder {
        private final int backSlot;
        private final Map<Integer, String> slotSkins = new HashMap<>();
        private Inventory inventory;

        private SkinMenuHolder(int backSlot) {
            this.backSlot = backSlot;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
