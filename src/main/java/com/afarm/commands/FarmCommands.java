package com.afarm.commands;

import com.afarm.AFarm;
import com.afarm.command.BaseCommand;
import com.afarm.command.CommandManager;
import com.afarm.enums.FarmEnchant;
import com.afarm.enums.ToolSkin;
import com.afarm.manager.BoosterManager;
import com.afarm.manager.ConfigManager;
import com.afarm.manager.CropManager;
import com.afarm.manager.StatsManager;
import com.afarm.manager.ToolManager;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;

public class FarmCommands {

    private final AFarm core;
    private final ConfigManager cfg;

    public FarmCommands(AFarm core) {
        this.core = core;
        this.cfg = core.getConfigManager();
        CommandManager cm = core.getCommandManager();

        cm.register("afarm", new AFarmCmd());
        cm.register("enxada", new ToolCmd());
        cm.register("crop", new CropCmd());
        cm.register("enchantfarm", new EnchantGiveCmd());
        cm.register("farmtop", new FarmTopCmd());
    }

    private List<String> filterPrefix(Collection<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String opt : options) {
            if (opt.toLowerCase(Locale.ROOT).startsWith(lower)) result.add(opt);
        }
        return result;
    }

    private List<String> onlineNames(String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getName().toLowerCase(Locale.ROOT).startsWith(lower)) result.add(p.getName());
        }
        return result;
    }

    private class AFarmCmd extends BaseCommand implements TabCompleter {
        AFarmCmd() { super(core, "afarm", "afarm.admin"); }

        @Override protected boolean requiresPlayer() { return false; }

        @Override
        protected boolean execute(CommandSender sender, String[] args) {
            if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
                cfg.reload();
                core.getCropManager().reload();
                core.getGrowthManager().reload();
                core.getToolManager().reload();
                core.getEnchantMenu().reload();
                cfg.msg(sender, "messages.reloaded");
                return true;
            }

            // /afarm skin give <jogador> <skin> [quantia]  OU  /afarm skin <jogador> <skin>
            if (args.length >= 1 && args[0].equalsIgnoreCase("skin")) {
                ToolManager tm = core.getToolManager();
                if (args.length >= 2 && args[1].equalsIgnoreCase("give")) {
                    if (args.length < 4 || args.length > 5) {
                        cfg.msg(sender, "messages.usage-skin-give");
                        cfg.msg(sender, "messages.skin-list", "skins", String.join(", ", tm.getSkinKeys()));
                        return true;
                    }
                    Player target = Bukkit.getPlayerExact(args[2]);
                    if (target == null) {
                        cfg.msg(sender, "messages.player-not-found");
                        return true;
                    }
                    ToolSkin skin = tm.getSkinByKey(args[3]);
                    if (skin == null) {
                        cfg.msg(sender, "messages.usage-skin-give");
                        cfg.msg(sender, "messages.skin-list", "skins", String.join(", ", tm.getSkinKeys()));
                        return true;
                    }
                    int amount = 1;
                    if (args.length == 5) {
                        try {
                            amount = Integer.parseInt(args[4]);
                        } catch (NumberFormatException e) {
                            cfg.msg(sender, "messages.invalid-number");
                            return true;
                        }
                        if (amount <= 0) {
                            cfg.msg(sender, "messages.invalid-number");
                            return true;
                        }
                    }
                    var overflow = target.getInventory().addItem(tm.createSkinItem(skin, amount));
                    for (var drop : overflow.values()) {
                        target.getWorld().dropItemNaturally(target.getLocation(), drop);
                    }
                    cfg.msg(target, "messages.skin-item-received", "amount", String.valueOf(amount), "skin", skin.displayName());
                    if (!target.equals(sender)) {
                        cfg.msg(sender, "messages.skin-item-sent", "amount", String.valueOf(amount), "skin", skin.displayName(), "target", target.getName());
                    }
                    return true;
                }

                if (args.length != 3) {
                    cfg.msg(sender, "messages.usage-skin");
                    cfg.msg(sender, "messages.skin-list", "skins", String.join(", ", tm.getSkinKeys()));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    cfg.msg(sender, "messages.player-not-found");
                    return true;
                }
                ToolSkin skin = tm.getSkinByKey(args[2]);
                if (skin == null) {
                    cfg.msg(sender, "messages.usage-skin");
                    cfg.msg(sender, "messages.skin-list", "skins", String.join(", ", tm.getSkinKeys()));
                    return true;
                }
                var inv = target.getInventory();
                int foundSlot = -1;
                if (tm.isTool(inv.getItemInMainHand())) {
                    foundSlot = inv.getHeldItemSlot();
                } else {
                    for (int i = 0; i < inv.getSize(); i++) {
                        if (tm.isTool(inv.getItem(i))) {
                            foundSlot = i;
                            break;
                        }
                    }
                }
                if (foundSlot == -1) {
                    cfg.msg(sender, "messages.skin-no-tool", "target", target.getName());
                    return true;
                }
                inv.setItem(foundSlot, tm.applySkin(inv.getItem(foundSlot), skin));
                cfg.msg(target, "messages.skin-received", "skin", skin.displayName());
                if (!target.equals(sender)) {
                    cfg.msg(sender, "messages.skin-applied", "skin", skin.displayName(), "target", target.getName());
                }
                return true;
            }

            if (args.length >= 2 && args[0].equalsIgnoreCase("booster")) {
                if (args[1].equalsIgnoreCase("stop")) {
                    if (!core.getBoosterManager().stop(true)) {
                        cfg.msg(sender, "messages.booster-none");
                    }
                    return true;
                }
                // /afarm booster give <jogador> <drops|xp|tudo> <mult> <minutos> [quantia]
                if (args[1].equalsIgnoreCase("give")) {
                    if (args.length < 6 || args.length > 7) {
                        cfg.msg(sender, "messages.usage-booster-give");
                        return true;
                    }
                    Player target = Bukkit.getPlayerExact(args[2]);
                    if (target == null) {
                        cfg.msg(sender, "messages.player-not-found");
                        return true;
                    }
                    BoosterManager.BoosterType type = BoosterManager.BoosterType.fromString(args[3]);
                    if (type == null) {
                        cfg.msg(sender, "messages.usage-booster-give");
                        return true;
                    }
                    double mult;
                    int minutes;
                    int amount = 1;
                    try {
                        mult = Double.parseDouble(args[4]);
                        minutes = Integer.parseInt(args[5]);
                        if (args.length == 7) amount = Integer.parseInt(args[6]);
                    } catch (NumberFormatException e) {
                        cfg.msg(sender, "messages.invalid-number");
                        return true;
                    }
                    if (!Double.isFinite(mult) || mult <= 1.0 || minutes <= 0 || amount <= 0) {
                        cfg.msg(sender, "messages.invalid-number");
                        return true;
                    }
                    var item = core.getBoosterManager().createBoosterItem(type, mult, minutes, amount);
                    var overflow = target.getInventory().addItem(item);
                    for (var drop : overflow.values()) {
                        target.getWorld().dropItemNaturally(target.getLocation(), drop);
                    }
                    String multStr = BoosterManager.formatMultiplier(mult);
                    cfg.msg(target, "messages.booster-item-received",
                            "amount", String.valueOf(amount),
                            "multiplier", multStr,
                            "type", type.getLabel(),
                            "minutes", String.valueOf(minutes));
                    if (!target.equals(sender)) {
                        cfg.msg(sender, "messages.booster-item-sent",
                                "amount", String.valueOf(amount),
                                "multiplier", multStr,
                                "type", type.getLabel(),
                                "minutes", String.valueOf(minutes),
                                "target", target.getName());
                    }
                    return true;
                }
                if (args.length == 4 || args.length == 5) {
                    // /afarm booster <jogador> <tipo> <mult> <min> OU /afarm booster <tipo> <mult> <min> (para si mesmo)
                    Player target;
                    int offset;
                    if (args.length == 5) {
                        target = Bukkit.getPlayerExact(args[1]);
                        offset = 2;
                    } else if (sender instanceof Player p) {
                        target = p;
                        offset = 1;
                    } else {
                        cfg.msg(sender, "messages.usage-booster");
                        return true;
                    }
                    if (target == null) {
                        cfg.msg(sender, "messages.player-not-found");
                        return true;
                    }
                    BoosterManager.BoosterType type = BoosterManager.BoosterType.fromString(args[offset]);
                    if (type == null) {
                        cfg.msg(sender, "messages.usage-booster");
                        return true;
                    }
                    double mult;
                    int minutes;
                    try {
                        mult = Double.parseDouble(args[offset + 1]);
                        minutes = Integer.parseInt(args[offset + 2]);
                    } catch (NumberFormatException e) {
                        cfg.msg(sender, "messages.invalid-number");
                        return true;
                    }
                    if (!Double.isFinite(mult) || mult <= 1.0 || minutes <= 0) {
                        cfg.msg(sender, "messages.invalid-number");
                        return true;
                    }
                    core.getBoosterManager().startForPlayer(target, type, mult, minutes);
                    return true;
                }
                cfg.msg(sender, "messages.usage-booster");
                return true;
            }

            cfg.msg(sender, "messages.usage-afarm");
            return true;
        }

        @Override
        public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
            if (args.length == 1) return filterPrefix(List.of("reload", "booster", "skin"), args[0]);
            if (args[0].equalsIgnoreCase("skin")) {
                if (args.length == 2) {
                    List<String> opts = new ArrayList<>();
                    opts.add("give");
                    opts.addAll(onlineNames(""));
                    return filterPrefix(opts, args[1]);
                }
                if (args[1].equalsIgnoreCase("give")) {
                    if (args.length == 3) return onlineNames(args[2]);
                    if (args.length == 4) return filterPrefix(core.getToolManager().getSkinKeys(), args[3]);
                    if (args.length == 5) return List.of("1", "3", "5");
                    return List.of();
                }
                if (args.length == 3) return filterPrefix(core.getToolManager().getSkinKeys(), args[2]);
                return List.of();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("booster")) {
                return filterPrefix(List.of("drops", "xp", "tudo", "give", "stop"), args[1]);
            }
            if (args[0].equalsIgnoreCase("booster") && args[1].equalsIgnoreCase("give")) {
                if (args.length == 3) return onlineNames(args[2]);
                if (args.length == 4) return filterPrefix(List.of("drops", "xp", "tudo"), args[3]);
                if (args.length == 5) return List.of("2", "3", "5");
                if (args.length == 6) return List.of("5", "15", "30", "60");
                if (args.length == 7) return List.of("1", "3", "5");
                return List.of();
            }
            if (args.length == 3 && args[0].equalsIgnoreCase("booster") && !args[1].equalsIgnoreCase("stop")) {
                return List.of("2", "3", "5");
            }
            if (args.length == 4 && args[0].equalsIgnoreCase("booster") && !args[1].equalsIgnoreCase("stop")) {
                return List.of("5", "15", "30", "60");
            }
            return List.of();
        }
    }

    private class ToolCmd extends BaseCommand implements TabCompleter {
        ToolCmd() { super(core, "enxada", "afarm.admin"); }

        @Override protected boolean requiresPlayer() { return false; }

        @Override
        protected boolean execute(CommandSender sender, String[] args) {
            Player target;
            if (args.length == 0 && sender instanceof Player p) {
                target = p;
            } else if (args.length == 1) {
                target = Bukkit.getPlayerExact(args[0]);
                if (target == null) {
                    cfg.msg(sender, "messages.player-not-found");
                    return true;
                }
            } else {
                cfg.msg(sender, "messages.usage-tool");
                return true;
            }

            if (target.getInventory().firstEmpty() == -1) {
                cfg.msg(sender, "messages.target-inventory-full");
                return true;
            }

            target.getInventory().addItem(core.getToolManager().createNewTool());
            cfg.msg(target, "messages.tool-received");
            if (!target.equals(sender)) {
                cfg.msg(sender, "messages.tool-sent", "target", target.getName());
            }
            return true;
        }

        @Override
        public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
            return args.length == 1 ? onlineNames(args[0]) : List.of();
        }
    }

    private class CropCmd extends BaseCommand implements TabCompleter {
        CropCmd() { super(core, "crop", "afarm.admin"); }

        @Override protected boolean requiresPlayer() { return false; }

        @Override
        protected boolean execute(CommandSender sender, String[] args) {
            if (args.length != 3) {
                cfg.msg(sender, "messages.usage-crop");
                cfg.msg(sender, "messages.crop-list", "crops", String.join(", ", core.getCropManager().getKeys()));
                return true;
            }

            Player target = Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                cfg.msg(sender, "messages.player-not-found");
                return true;
            }

            CropManager.CropData crop = core.getCropManager().getByKey(args[1]);
            if (crop == null) {
                cfg.msg(sender, "messages.usage-crop");
                cfg.msg(sender, "messages.crop-list", "crops", String.join(", ", core.getCropManager().getKeys()));
                return true;
            }

            int amount;
            try {
                amount = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                cfg.msg(sender, "messages.invalid-number");
                return true;
            }

            if (amount <= 0) {
                cfg.msg(sender, "messages.invalid-number");
                return true;
            }

            var overflow = target.getInventory().addItem(core.getCropManager().createSeedItem(crop, amount));
            for (var drop : overflow.values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), drop);
            }
            cfg.msg(target, "messages.crop-received", "amount", String.valueOf(amount), "crop", crop.displayName());
            if (!target.equals(sender)) {
                cfg.msg(sender, "messages.crop-sent", "amount", String.valueOf(amount), "crop", crop.displayName(), "target", target.getName());
            }
            return true;
        }

        @Override
        public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
            if (args.length == 1) return onlineNames(args[0]);
            if (args.length == 2) return filterPrefix(core.getCropManager().getKeys(), args[1]);
            if (args.length == 3) return List.of("1", "16", "64");
            return List.of();
        }
    }

    private class EnchantGiveCmd extends BaseCommand implements TabCompleter {
        EnchantGiveCmd() { super(core, "enchantfarm", "afarm.admin"); }

        @Override protected boolean requiresPlayer() { return false; }

        @Override
        protected boolean execute(CommandSender sender, String[] args) {
            if (args.length < 3 || args.length > 4) {
                cfg.msg(sender, "messages.usage-enchantfarm");
                return true;
            }

            Player target = Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                cfg.msg(sender, "messages.player-not-found");
                return true;
            }

            FarmEnchant enchant = FarmEnchant.fromKey(args[1]);
            if (enchant == null) {
                cfg.msg(sender, "messages.usage-enchantfarm");
                return true;
            }

            int level;
            int amount = 1;
            try {
                level = Integer.parseInt(args[2]);
                if (args.length == 4) amount = Integer.parseInt(args[3]);
            } catch (NumberFormatException e) {
                cfg.msg(sender, "messages.invalid-number");
                return true;
            }

            if (level <= 0 || level > enchant.getMaxLevel() || amount <= 0) {
                cfg.msg(sender, "messages.invalid-number");
                return true;
            }

            if (target.getInventory().firstEmpty() == -1) {
                cfg.msg(sender, "messages.target-inventory-full");
                return true;
            }

            target.getInventory().addItem(core.getToolManager().createEnchantBook(enchant, level, amount));
            String lvlRoman = ToolManager.toRoman(level);
            cfg.msg(target, "messages.enchant-received", "enchant", enchant.getDisplayName(), "level", lvlRoman, "amount", String.valueOf(amount));
            if (!target.equals(sender)) {
                cfg.msg(sender, "messages.enchant-sent", "enchant", enchant.getDisplayName(), "level", lvlRoman, "amount", String.valueOf(amount), "target", target.getName());
            }
            return true;
        }

        @Override
        public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
            if (args.length == 1) return onlineNames(args[0]);
            if (args.length == 2) {
                List<String> keys = new ArrayList<>();
                for (FarmEnchant e : FarmEnchant.values()) keys.add(e.getKey());
                return filterPrefix(keys, args[1]);
            }
            if (args.length == 3) {
                FarmEnchant e = FarmEnchant.fromKey(args[1]);
                if (e == null) return List.of("1");
                List<String> lvls = new ArrayList<>();
                for (int i = 1; i <= e.getMaxLevel(); i++) lvls.add(String.valueOf(i));
                return lvls;
            }
            if (args.length == 4) return List.of("1", "5", "10");
            return List.of();
        }
    }

    private class FarmTopCmd extends BaseCommand {
        FarmTopCmd() { super(core, "farmtop", "afarm.farmtop"); }

        @Override protected boolean requiresPlayer() { return false; }

        @Override
        protected boolean execute(CommandSender sender, String[] args) {
            if (sender instanceof Player player) {
                core.getEnchantMenu().openTopMenu(player);
                return true;
            }
            List<StatsManager.PlayerStat> top = core.getStatsManager().getTop(10);
            cfg.msg(sender, "messages.farmtop-header");
            if (top.isEmpty()) {
                cfg.msg(sender, "messages.farmtop-empty");
                return true;
            }
            for (int i = 0; i < top.size(); i++) {
                StatsManager.PlayerStat stat = top.get(i);
                cfg.msg(sender, "messages.farmtop-entry",
                        "pos", String.valueOf(i + 1),
                        "player", stat.name(),
                        "blocks", String.valueOf(stat.blocks()));
            }
            return true;
        }
    }
}
