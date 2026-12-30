package com.afarm.listener;

import com.afarm.AFarm;
import com.afarm.enums.FarmEnchant;
import com.afarm.manager.ConfigManager;
import com.afarm.manager.CropGrowthManager;
import com.afarm.manager.CropManager;
import com.afarm.manager.ToolManager;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class FarmListener implements Listener {

    private static final Title.Times LEVEL_UP_TIMES = Title.Times.times(
            Duration.ofMillis(200), Duration.ofMillis(1200), Duration.ofMillis(400)
    );

    private final AFarm plugin;
    private final CropManager cropManager;
    private final CropGrowthManager growthManager;
    private final ToolManager toolManager;
    private final ConfigManager cfg;

    public FarmListener(AFarm plugin, CropManager cropManager, CropGrowthManager growthManager, ToolManager toolManager) {
        this.plugin = plugin;
        this.cropManager = cropManager;
        this.growthManager = growthManager;
        this.toolManager = toolManager;
        this.cfg = plugin.getConfigManager();
    }

    private boolean isAllowedWorld(String worldName) {
        List<String> allowed = plugin.getConfig().getStringList("options.worlds");
        if (allowed.isEmpty()) return true;
        for (String w : allowed) {
            if (w.equalsIgnoreCase(worldName)) return true;
        }
        return false;
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlant(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block clicked = event.getClickedBlock();
        ItemStack item = event.getItem();
        if (clicked == null || item == null) return;

        CropManager.CropData crop = cropManager.getBySeedItem(item.getType());
        if (crop == null) return;

        Player player = event.getPlayer();
        Material clickedType = clicked.getType();

        if (clickedType == Material.SUGAR_CANE && crop.blockType() == Material.SUGAR_CANE) {
            event.setCancelled(true);
            return;
        }

        if (clickedType != crop.soil()) {
            if (crop.blockType() == Material.SUGAR_CANE && (clickedType == Material.GRASS_BLOCK || clickedType == Material.DIRT)) {
                cfg.msg(player, "messages.sugar-cane-sand-only");
                event.setCancelled(true);
            }
            return;
        }

        if (crop.blockType() == Material.COCOA) {
            if (event.getBlockFace() == BlockFace.UP || event.getBlockFace() == BlockFace.DOWN) {
                event.setCancelled(true);
                return;
            }
        } else {
            if (event.getBlockFace() != BlockFace.UP || clicked.getRelative(BlockFace.UP).getType() != Material.AIR) {
                return;
            }
        }

        if (!isAllowedWorld(clicked.getWorld().getName())) {
            cfg.msg(player, "messages.world-blocked-plant");
            event.setCancelled(true);
            return;
        }

        if (!crop.active()) {
            cfg.msg(player, "messages.crop-disabled");
            event.setCancelled(true);
            return;
        }

        if (plugin.getConfig().getBoolean("options.require-custom-seed", true) && !cropManager.isCustomSeed(item)) {
            cfg.msg(player, "messages.custom-seed-required");
            event.setCancelled(true);
            return;
        }

        if (!player.hasPermission(crop.permission())) {
            cfg.msg(player, "messages.no-permission-plant");
            event.setCancelled(true);
            return;
        }

        Block placed = clicked.getRelative(event.getBlockFace());
        Material expectedType = crop.stemType() != null ? crop.stemType() : crop.blockType();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (placed.getType() == expectedType) {
                growthManager.scheduleCrop(placed, expectedType);
            }
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        Material type = block.getType();

        if (type == Material.PUMPKIN && !plugin.getConfig().getBoolean("options.break-pumpkin", true)) {
            event.setCancelled(true);
            return;
        }
        if (type == Material.MELON && !plugin.getConfig().getBoolean("options.break-melon", true)) {
            event.setCancelled(true);
            return;
        }

        if (toolManager.isProtectingSoil(block)) {
            cfg.msg(player, "messages.cannot-break-soil");
            event.setCancelled(true);
            return;
        }

        if (type == Material.JUNGLE_LOG && toolManager.hasAttachedCocoa(block)) {
            cfg.msg(player, "messages.cannot-break-cocoa-log");
            event.setCancelled(true);
            return;
        }

        CropManager.CropData crop = cropManager.getByBlock(type);
        if (crop == null) return;

        event.setCancelled(true);

        if (!crop.active()) {
            cfg.msg(player, "messages.crop-disabled");
            return;
        }

        if (!isAllowedWorld(block.getWorld().getName())) {
            cfg.msg(player, "messages.world-blocked-break");
            return;
        }

        if (player.isSneaking()) {
            if (type == Material.SUGAR_CANE && block.getRelative(BlockFace.DOWN).getType() == Material.SUGAR_CANE) {
                block.setType(Material.AIR);
                return;
            }
            if (type == Material.SUGAR_CANE) {
                Block up1 = block.getRelative(BlockFace.UP);
                Block up2 = up1.getRelative(BlockFace.UP);
                if (up2.getType() == Material.SUGAR_CANE) up2.setType(Material.AIR);
                if (up1.getType() == Material.SUGAR_CANE) up1.setType(Material.AIR);
            }
            block.setType(Material.AIR);
            growthManager.unschedule(block);
            player.getInventory().addItem(cropManager.createSeedItem(crop, 1));
            return;
        }

        if (type == Material.MELON_STEM || type == Material.PUMPKIN_STEM) {
            return;
        }

        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!toolManager.isTool(hand)) {
            cfg.msg(player, "messages.require-farm-tool");
            return;
        }

        if (!player.hasPermission(crop.permission())) {
            cfg.msg(player, "messages.no-permission-harvest");
            return;
        }

        if (player.getInventory().firstEmpty() == -1) {
            player.showTitle(Title.title(cfg.getComponent("messages.inventory-full"), cfg.toComponent("")));
            return;
        }

        if (!isReadyToHarvest(block)) return;

        // Colheita em área (encantamento Área: nível 1 = 3x3, nível 2 = 5x5)
        int radius = toolManager.getEnchantLevel(hand, FarmEnchant.AREA);
        List<Block> targets = collectHarvestTargets(block, type, radius);

        int doubleFortuneCount = 0;
        for (Block target : targets) {
            if (target.getType() == Material.SUGAR_CANE && target.getRelative(BlockFace.UP).getType() == Material.SUGAR_CANE) {
                doubleFortuneCount++;
            }
            toolManager.resetHarvestedBlock(target);
        }

        int baseExp = crop.exp() * targets.size();
        ToolManager.HarvestResult result = toolManager.progressAndCalculateDrops(hand, baseExp, targets.size(), doubleFortuneCount);
        player.getInventory().setItemInMainHand(result.updatedTool());
        player.getInventory().addItem(cropManager.createDropItem(crop, result.dropAmount()));
        plugin.getStatsManager().addBlocks(player.getUniqueId(), player.getName(), targets.size());

        sendHarvestFeedback(player, result);
    }

    @EventHandler(ignoreCancelled = true)
    public void onApplyEnchantBook(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack cursor = event.getCursor();
        ItemStack target = event.getCurrentItem();

        ToolManager.BookData book = toolManager.readEnchantBook(cursor);
        if (book == null || !toolManager.isTool(target)) return;

        event.setCancelled(true);

        int currentLvl = toolManager.getEnchantLevel(target, book.enchant());
        if (currentLvl >= book.level()) {
            cfg.msg(player, "messages.enchant-already-higher");
            return;
        }

        ItemStack upgraded = toolManager.applyEnchant(target, book.enchant(), book.level());
        event.setCurrentItem(upgraded);

        if (cursor.getAmount() > 1) {
            cursor.setAmount(cursor.getAmount() - 1);
            event.getWhoClicked().setItemOnCursor(cursor);
        } else {
            event.getWhoClicked().setItemOnCursor(null);
        }

        player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 0.8f, 1.2f);
        cfg.msg(player, "messages.enchant-applied",
                "enchant", book.enchant().getDisplayName(),
                "level", ToolManager.toRoman(book.level()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onTrample(PlayerInteractEvent event) {
        if (event.getAction() == Action.PHYSICAL && event.getClickedBlock() != null
                && event.getClickedBlock().getType() == Material.FARMLAND) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSwitchTool(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        if (!player.isSneaking()) return;

        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!toolManager.isTool(hand)) return;

        event.setCancelled(true);
        ItemStack switched = toolManager.switchToolType(hand);
        player.getInventory().setItemInMainHand(switched);

        String messageKey = switched.getType() == Material.DIAMOND_AXE
                ? "messages.tool-switched-axe"
                : "messages.tool-switched-hoe";
        cfg.msg(player, messageKey);
    }

    private boolean isReadyToHarvest(Block block) {
        Material type = block.getType();
        if (type == Material.SUGAR_CANE) {
            return block.getRelative(BlockFace.DOWN).getType() == Material.SUGAR_CANE;
        }
        if (type == Material.MELON || type == Material.PUMPKIN) {
            return true;
        }
        return !(block.getBlockData() instanceof Ageable ageable) || ageable.getAge() >= ageable.getMaximumAge();
    }

    private List<Block> collectHarvestTargets(Block origin, Material type, int radius) {
        List<Block> list = new ArrayList<>();
        list.add(origin);
        if (radius <= 0) return list;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx == 0 && dz == 0) continue;
                Block rel = origin.getRelative(dx, 0, dz);
                if (rel.getType() == type && isReadyToHarvest(rel)) {
                    list.add(rel);
                }
            }
        }
        return list;
    }

    private void sendHarvestFeedback(Player player, ToolManager.HarvestResult result) {
        String bonusTag = result.doubled() ? " &8| <gradient:#F7971E:#FFD200>2x DROP!</gradient>" : "";
        if (result.isMax()) {
            player.sendActionBar(cfg.toComponent(
                    "<gradient:#56AB2F:#A8E063>+" + result.dropAmount() + "x</gradient> &8| <gradient:#FF416C:#FF4B2B>LVL MÁX</gradient>" + bonusTag
            ));
        } else {
            player.sendActionBar(cfg.toComponent(
                    "<gradient:#56AB2F:#A8E063>+" + result.gainedExp() + " XP</gradient> &7(" + result.currentExp() + "/" + result.needExp() + ") &8| &a+" + result.dropAmount() + "x" + bonusTag
            ));
        }

        if (result.leveledUp()) {
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.1f);
            player.spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1.0, 0), 20, 0.5, 0.5, 0.5);
            player.showTitle(Title.title(
                    cfg.getComponent("messages.level-up-title"),
                    cfg.getComponent("messages.level-up-subtitle", "level", String.valueOf(result.level())),
                    LEVEL_UP_TIMES
            ));
            cfg.msg(player, "messages.level-up-chat", "level", String.valueOf(result.level()));
        }
    }
}
