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
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
            if (crop.blockType() == Material.SUGAR_CANE && isVanillaSugarCaneSoil(clickedType)) {
                cfg.msg(player, "messages.sugar-cane-sand-only");
                event.setCancelled(true);
            } else if (crop.blockType() == Material.COCOA && isVanillaCocoaWood(clickedType)) {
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
            giveOrDrop(player, cropManager.createSeedItem(crop, 1));
            return;
        }

        if (type == Material.MELON_STEM || type == Material.PUMPKIN_STEM
                || type == Material.ATTACHED_MELON_STEM || type == Material.ATTACHED_PUMPKIN_STEM) {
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
        List<HarvestTarget> targets = collectHarvestTargets(player, block, crop, radius);

        Map<CropManager.CropData, Integer> unitsByCrop = new LinkedHashMap<>();
        int totalBlocksBroken = 0;
        int totalBaseExp = 0;

        for (HarvestTarget target : targets) {
            boolean isDoubleCane = target.block().getType() == Material.SUGAR_CANE
                    && target.block().getRelative(BlockFace.UP).getType() == Material.SUGAR_CANE;
            int brokenHere = isDoubleCane ? 2 : 1;

            toolManager.resetHarvestedBlock(target.block());
            unitsByCrop.merge(target.crop(), brokenHere, Integer::sum);
            totalBlocksBroken += brokenHere;
            totalBaseExp += target.crop().exp() * brokenHere;
        }

        // totalBlocksBroken já inclui o 2º bloco da cana dupla, então doubleFortuneCount = 0
        ToolManager.HarvestResult result = toolManager.progressAndCalculateDrops(
                player.getUniqueId(), hand, totalBaseExp, totalBlocksBroken, 0);
        player.getInventory().setItemInMainHand(result.updatedTool());

        // Distribui os drops proporcionalmente quando a área colhe culturas diferentes juntas
        int totalUnits = Math.max(1, totalBlocksBroken);
        int distributed = 0;
        int remainingCrops = unitsByCrop.size();
        for (Map.Entry<CropManager.CropData, Integer> entry : unitsByCrop.entrySet()) {
            remainingCrops--;
            int amount = remainingCrops == 0
                    ? Math.max(1, result.dropAmount() - distributed)
                    : Math.max(1, (int) Math.round(result.dropAmount() * (entry.getValue() / (double) totalUnits)));
            distributed += amount;
            giveOrDrop(player, cropManager.createDropItem(entry.getKey(), amount));
        }

        plugin.getStatsManager().addBlocks(player.getUniqueId(), player.getName(), totalBlocksBroken);
        sendHarvestFeedback(player, result);
    }

    @EventHandler(ignoreCancelled = true)
    public void onApplyEnchantBook(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack cursor = event.getCursor();
        ItemStack current = event.getCurrentItem();

        ToolManager.BookData book = toolManager.readEnchantBook(cursor);
        boolean bookOnCursor = book != null && toolManager.isTool(current);
        boolean toolOnCursor = !bookOnCursor && toolManager.isTool(cursor) && (book = toolManager.readEnchantBook(current)) != null;

        if (!bookOnCursor && !toolOnCursor) return;

        ItemStack toolItem = bookOnCursor ? current : cursor;
        ItemStack bookItem = bookOnCursor ? cursor : current;

        event.setCancelled(true);

        int currentLvl = toolManager.getEnchantLevel(toolItem, book.enchant());
        if (currentLvl >= book.level()) {
            cfg.msg(player, "messages.enchant-already-higher");
            return;
        }

        ItemStack upgraded = toolManager.applyEnchant(toolItem, book.enchant(), book.level());
        if (bookOnCursor) {
            event.setCurrentItem(upgraded);
            if (bookItem.getAmount() > 1) {
                bookItem.setAmount(bookItem.getAmount() - 1);
                event.getWhoClicked().setItemOnCursor(bookItem);
            } else {
                event.getWhoClicked().setItemOnCursor(null);
            }
        } else {
            event.getWhoClicked().setItemOnCursor(upgraded);
            if (bookItem.getAmount() > 1) {
                bookItem.setAmount(bookItem.getAmount() - 1);
                event.setCurrentItem(bookItem);
            } else {
                event.setCurrentItem(null);
            }
        }

        player.updateInventory();
        player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 0.8f, 1.2f);
        cfg.msg(player, "messages.enchant-applied",
                "enchant", book.enchant().getDisplayName(),
                "level", ToolManager.toRoman(book.level()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onApplySkinItem(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack cursor = event.getCursor();
        ItemStack current = event.getCurrentItem();

        var skin = toolManager.readSkinItem(cursor);
        boolean skinOnCursor = skin != null && toolManager.isTool(current);
        boolean toolOnCursor = !skinOnCursor && toolManager.isTool(cursor) && (skin = toolManager.readSkinItem(current)) != null;

        if (!skinOnCursor && !toolOnCursor) return;

        ItemStack toolItem = skinOnCursor ? current : cursor;
        ItemStack skinItem = skinOnCursor ? cursor : current;

        event.setCancelled(true);

        if (toolManager.hasUnlockedSkin(toolItem, skin.key())) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            cfg.msg(player, "messages.skin-already-unlocked");
            return;
        }

        ItemStack updated = toolManager.applySkin(toolItem, skin);
        if (skinOnCursor) {
            event.setCurrentItem(updated);
            if (skinItem.getAmount() > 1) {
                skinItem.setAmount(skinItem.getAmount() - 1);
                event.getWhoClicked().setItemOnCursor(skinItem);
            } else {
                event.getWhoClicked().setItemOnCursor(null);
            }
        } else {
            event.getWhoClicked().setItemOnCursor(updated);
            if (skinItem.getAmount() > 1) {
                skinItem.setAmount(skinItem.getAmount() - 1);
                event.setCurrentItem(skinItem);
            } else {
                event.setCurrentItem(null);
            }
        }

        player.updateInventory();
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
        cfg.msg(player, "messages.skin-unlocked", "skin", skin.displayName(), "bonus", skin.formatBonus());
    }

    @EventHandler(ignoreCancelled = true)
    public void onTrample(PlayerInteractEvent event) {
        if (event.getAction() == Action.PHYSICAL && event.getClickedBlock() != null
                && event.getClickedBlock().getType() == Material.FARMLAND) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        plugin.getBoosterManager().showBossBar(event.getPlayer());
    }

    @EventHandler
    public void onUseBoosterItem(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        ItemStack hand = player.getInventory().getItemInMainHand();
        var data = plugin.getBoosterManager().readBoosterItem(hand);
        if (data == null) return;

        event.setCancelled(true);

        if (plugin.getBoosterManager().isActive(player.getUniqueId())) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            cfg.msg(player, "messages.booster-already-active", "status", plugin.getBoosterManager().getStatusText(player.getUniqueId()));
            return;
        }

        if (hand.getAmount() > 1) {
            hand.setAmount(hand.getAmount() - 1);
            player.getInventory().setItemInMainHand(hand);
        } else {
            player.getInventory().setItemInMainHand(null);
        }

        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.1f);
        plugin.getBoosterManager().startForPlayer(player, data.type(), data.multiplier(), data.minutes());
    }

    @EventHandler
    public void onSwitchTool(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!toolManager.isTool(hand)) return;

        event.setCancelled(true);

        if (!player.isSneaking()) {
            plugin.getEnchantMenu().open(player);
            return;
        }

        ItemStack switched = toolManager.switchToolType(hand);
        player.getInventory().setItemInMainHand(switched);

        String messageKey = toolManager.isAxeMode(switched)
                ? "messages.tool-switched-axe"
                : "messages.tool-switched-hoe";
        cfg.msg(player, messageKey);
    }

    private void giveOrDrop(Player player, ItemStack item) {
        var overflow = player.getInventory().addItem(item);
        for (ItemStack drop : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), drop);
        }
    }

    private boolean isVanillaSugarCaneSoil(Material m) {
        return m == Material.GRASS_BLOCK || m == Material.DIRT || m == Material.COARSE_DIRT
                || m == Material.PODZOL || m == Material.ROOTED_DIRT || m == Material.MUD
                || m == Material.MOSS_BLOCK || m == Material.RED_SAND;
    }

    private boolean isVanillaCocoaWood(Material m) {
        return m == Material.JUNGLE_WOOD || m == Material.STRIPPED_JUNGLE_LOG || m == Material.STRIPPED_JUNGLE_WOOD;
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

    private List<HarvestTarget> collectHarvestTargets(Player player, Block origin, CropManager.CropData originCrop, int radius) {
        List<HarvestTarget> list = new ArrayList<>();
        list.add(new HarvestTarget(origin, originCrop));
        if (radius <= 0) return list;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx == 0 && dz == 0) continue;
                Block rel = origin.getRelative(dx, 0, dz);
                Material relType = rel.getType();
                if (relType == Material.MELON_STEM || relType == Material.PUMPKIN_STEM
                        || relType == Material.ATTACHED_MELON_STEM || relType == Material.ATTACHED_PUMPKIN_STEM) {
                    continue;
                }
                CropManager.CropData relCrop = cropManager.getByBlock(relType);
                if (relCrop != null && relCrop.active()
                        && player.hasPermission(relCrop.permission())
                        && isReadyToHarvest(rel)) {
                    list.add(new HarvestTarget(rel, relCrop));
                }
            }
        }
        return list;
    }

    private record HarvestTarget(Block block, CropManager.CropData crop) {}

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
