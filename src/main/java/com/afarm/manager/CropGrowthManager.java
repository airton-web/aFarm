package com.afarm.manager;

import com.afarm.AFarm;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class CropGrowthManager {

    private static final BlockFace[] CARDINALS = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    private final AFarm plugin;
    // shortcut: fila de crescimento fica em memória e reinicia no restart (o vanilla segue crescendo os blocos carregados)
    private final Map<BlockPos, GrowthEntry> pending = new HashMap<>();

    private boolean enabled = true;
    private int minSeconds = 30;
    private int maxSeconds = 60;
    private BukkitTask task;

    public CropGrowthManager(AFarm plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        stop();
        var config = plugin.getConfig();
        enabled = config.getBoolean("options.growth.enabled", true);
        minSeconds = Math.max(1, config.getInt("options.growth.min-seconds", 30));
        maxSeconds = Math.max(minSeconds, config.getInt("options.growth.max-seconds", 60));

        if (enabled) {
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        }
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    public void scheduleCrop(Block block, Material expectedType) {
        if (!enabled) return;

        int steps;
        if (expectedType == Material.SUGAR_CANE) {
            steps = 2; // altura 1 -> 2 -> 3
        } else if (expectedType == Material.MELON || expectedType == Material.PUMPKIN) {
            steps = 1; // fruto nasce direto
        } else if (block.getBlockData() instanceof Ageable ageable) {
            steps = Math.max(1, ageable.getMaximumAge() - ageable.getAge());
        } else {
            return;
        }

        long totalMs = randomTotalMillis();
        long stepMs = Math.max(1000L, totalMs / steps);
        BlockPos pos = BlockPos.of(block);
        pending.put(pos, new GrowthEntry(expectedType, stepMs, System.currentTimeMillis() + stepMs));
    }

    public void unschedule(Block block) {
        pending.remove(BlockPos.of(block));
    }

    private void tick() {
        if (pending.isEmpty()) return;

        long now = System.currentTimeMillis();
        Iterator<Map.Entry<BlockPos, GrowthEntry>> it = pending.entrySet().iterator();

        while (it.hasNext()) {
            Map.Entry<BlockPos, GrowthEntry> mapEntry = it.next();
            GrowthEntry entry = mapEntry.getValue();
            if (now < entry.nextAtMs()) continue;

            BlockPos pos = mapEntry.getKey();
            World world = Bukkit.getWorld(pos.worldId());
            if (world == null) {
                it.remove();
                continue;
            }
            if (!world.isChunkLoaded(pos.x() >> 4, pos.z() >> 4)) {
                continue;
            }

            Block block = world.getBlockAt(pos.x(), pos.y(), pos.z());
            boolean done = advanceBlock(block, entry.expectedType());
            if (done) {
                it.remove();
            } else {
                mapEntry.setValue(new GrowthEntry(entry.expectedType(), entry.stepMs(), now + entry.stepMs()));
            }
        }
    }

    private boolean advanceBlock(Block block, Material expectedType) {
        if (expectedType == Material.SUGAR_CANE) {
            return growSugarCane(block);
        }
        if (expectedType == Material.MELON || expectedType == Material.PUMPKIN) {
            return regrowFruit(block, expectedType);
        }
        if (block.getType() != expectedType || !(block.getBlockData() instanceof Ageable ageable)) {
            return true;
        }
        int nextAge = ageable.getAge() + 1;
        if (nextAge >= ageable.getMaximumAge()) {
            ageable.setAge(ageable.getMaximumAge());
            block.setBlockData(ageable);
            // Caules de melancia/abóbora maduros geram um fruto adjacente se houver espaço livre
            if (expectedType == Material.MELON_STEM) {
                trySpawnFruitAround(block, Material.MELON);
            } else if (expectedType == Material.PUMPKIN_STEM) {
                trySpawnFruitAround(block, Material.PUMPKIN);
            }
            return true;
        }
        ageable.setAge(nextAge);
        block.setBlockData(ageable);
        return false;
    }

    private boolean growSugarCane(Block block) {
        if (block.getType() != Material.SUGAR_CANE) return true;
        // Desce até a base real da cana para nunca ultrapassar 3 blocos de altura
        Block base = block;
        while (base.getRelative(BlockFace.DOWN).getType() == Material.SUGAR_CANE) {
            base = base.getRelative(BlockFace.DOWN);
        }
        Block up1 = base.getRelative(BlockFace.UP);
        if (up1.getType() == Material.AIR) {
            up1.setType(Material.SUGAR_CANE);
            return false; // ainda pode crescer até 3 blocos
        }
        if (up1.getType() == Material.SUGAR_CANE) {
            Block up2 = up1.getRelative(BlockFace.UP);
            if (up2.getType() == Material.AIR) {
                up2.setType(Material.SUGAR_CANE);
            }
        }
        return true;
    }

    private void trySpawnFruitAround(Block stem, Material fruitType) {
        for (BlockFace face : CARDINALS) {
            Block target = stem.getRelative(face);
            if (target.getType() == Material.AIR && target.getRelative(BlockFace.DOWN).getType().isSolid()) {
                target.setType(fruitType);
                return;
            }
        }
    }

    private boolean regrowFruit(Block fruitBlock, Material fruitType) {
        if (fruitBlock.getType() != Material.AIR || !fruitBlock.getRelative(BlockFace.DOWN).getType().isSolid()) {
            return true;
        }
        Material stemType = fruitType == Material.MELON ? Material.MELON_STEM : Material.PUMPKIN_STEM;
        Material attachedType = fruitType == Material.MELON ? Material.ATTACHED_MELON_STEM : Material.ATTACHED_PUMPKIN_STEM;
        for (BlockFace face : CARDINALS) {
            Block adj = fruitBlock.getRelative(face);
            Material adjType = adj.getType();
            if (adjType == attachedType) {
                fruitBlock.setType(fruitType);
                return true;
            }
            if (adjType == stemType && adj.getBlockData() instanceof Ageable a && a.getAge() >= a.getMaximumAge()) {
                fruitBlock.setType(fruitType);
                return true;
            }
        }
        return true;
    }

    private long randomTotalMillis() {
        if (minSeconds == maxSeconds) return minSeconds * 1000L;
        return ThreadLocalRandom.current().nextLong(minSeconds * 1000L, maxSeconds * 1000L + 1L);
    }

    private record BlockPos(UUID worldId, int x, int y, int z) {
        static BlockPos of(Block b) {
            return new BlockPos(b.getWorld().getUID(), b.getX(), b.getY(), b.getZ());
        }
    }

    private record GrowthEntry(Material expectedType, long stepMs, long nextAtMs) {}
}
