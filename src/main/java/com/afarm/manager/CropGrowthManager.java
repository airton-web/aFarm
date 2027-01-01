package com.afarm.manager;

import com.afarm.AFarm;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.scheduler.BukkitTask;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class CropGrowthManager {

    private static final BlockFace[] CARDINALS = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    private final AFarm plugin;
    private final Map<BlockPos, GrowthEntry> pending = new HashMap<>();

    private boolean enabled = true;
    private int minSeconds = 30;
    private int maxSeconds = 60;
    private BukkitTask task;
    private int ticksSinceSave = 0;

    public CropGrowthManager(AFarm plugin) {
        this.plugin = plugin;
        loadPending();
        reload();
    }

    public void reload() {
        stopTaskOnly();
        var config = plugin.getConfig();
        enabled = config.getBoolean("options.growth.enabled", true);
        minSeconds = Math.max(1, config.getInt("options.growth.min-seconds", 30));
        maxSeconds = Math.max(minSeconds, config.getInt("options.growth.max-seconds", 60));

        if (enabled) {
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        }
    }

    public void stop() {
        stopTaskOnly();
        savePending();
    }

    private void stopTaskOnly() {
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
            World world = Bukkit.getWorld(pos.worldName());
            // Se o mundo ainda não carregou ou o chunk está descarregado, mantém na fila até o jogador voltar
            if (world == null || !world.isChunkLoaded(pos.x() >> 4, pos.z() >> 4)) {
                continue;
            }

            // Compensa todos os estágios que passaram enquanto o chunk ficou descarregado
            int stepsElapsed = (int) Math.min(16L, 1L + ((now - entry.nextAtMs()) / entry.stepMs()));
            Block block = world.getBlockAt(pos.x(), pos.y(), pos.z());
            boolean done = false;
            for (int i = 0; i < stepsElapsed && !done; i++) {
                done = advanceBlock(block, entry.expectedType());
            }

            if (done) {
                it.remove();
            } else {
                mapEntry.setValue(new GrowthEntry(entry.expectedType(), entry.stepMs(), now + entry.stepMs()));
            }
        }

        if (++ticksSinceSave >= 60) {
            ticksSinceSave = 0;
            savePending();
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
        Block base = block;
        while (base.getRelative(BlockFace.DOWN).getType() == Material.SUGAR_CANE) {
            base = base.getRelative(BlockFace.DOWN);
        }
        Block up1 = base.getRelative(BlockFace.UP);
        if (up1.getType() == Material.AIR) {
            up1.setType(Material.SUGAR_CANE);
            return false;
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

    private void savePending() {
        File file = new File(plugin.getDataFolder(), "growth_queue.txt");
        if (pending.isEmpty()) {
            if (file.exists()) file.delete();
            return;
        }
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8))) {
            for (Map.Entry<BlockPos, GrowthEntry> e : pending.entrySet()) {
                BlockPos p = e.getKey();
                GrowthEntry g = e.getValue();
                writer.write(p.worldName() + ";" + p.x() + ";" + p.y() + ";" + p.z() + ";"
                        + g.expectedType().name() + ";" + g.stepMs() + ";" + g.nextAtMs());
                writer.newLine();
            }
        } catch (IOException ex) {
            plugin.getLogger().warning("Falha ao salvar fila de crescimento: " + ex.getMessage());
        }
    }

    private void loadPending() {
        File file = new File(plugin.getDataFolder(), "growth_queue.txt");
        if (!file.exists()) return;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(";");
                if (parts.length != 7) continue;
                try {
                    BlockPos pos = new BlockPos(parts[0], Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                    Material mat = Material.matchMaterial(parts[4]);
                    if (mat == null) continue;
                    long stepMs = Math.max(1000L, Long.parseLong(parts[5]));
                    long nextAtMs = Long.parseLong(parts[6]);
                    pending.put(pos, new GrowthEntry(mat, stepMs, nextAtMs));
                } catch (NumberFormatException ignored) {}
            }
        } catch (IOException ex) {
            plugin.getLogger().warning("Falha ao carregar fila de crescimento: " + ex.getMessage());
        }
    }

    private long randomTotalMillis() {
        if (minSeconds == maxSeconds) return minSeconds * 1000L;
        return ThreadLocalRandom.current().nextLong(minSeconds * 1000L, maxSeconds * 1000L + 1L);
    }

    private record BlockPos(String worldName, int x, int y, int z) {
        static BlockPos of(Block b) {
            return new BlockPos(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
        }
    }

    private record GrowthEntry(Material expectedType, long stepMs, long nextAtMs) {}
}
