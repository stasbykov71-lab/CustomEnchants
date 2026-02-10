package me.customenchants.listeners;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import me.customenchants.Main;
import me.customenchants.enchantments.CustomEnchantment;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;

public class MiningListener implements Listener {
    
    private final Main plugin;
    private final Random random;
    private final Map<UUID, Long> lastMineTime;
    private final Map<UUID, Queue<Block>> blockQueues;
    
    public MiningListener(Main plugin) {
        this.plugin = plugin;
        this.random = new Random();
        this.lastMineTime = new HashMap<>();
        this.blockQueues = new HashMap<>();
    }
    
    @EventHandler(priority = EventPriority.HIGH)
    public void onBlockBreak(BlockBreakEvent event) {
        if (event.isCancelled()) return;
        
        Player player = event.getPlayer();
        Block block = event.getBlock();
        ItemStack tool = player.getInventory().getItemInMainHand();
        
        if (tool == null || tool.getType() == Material.AIR) return;
        
        // Проверяем задержку (анти-спам)
        if (isOnCooldown(player.getUniqueId())) {
            return;
        }
        updateCooldown(player.getUniqueId());
        
        // Получаем зачарования на инструменте
        Map<String, Integer> enchants = plugin.getEnchantmentManager()
            .getEnchantmentsOnItem(tool);
        
        // Обрабатываем каждое зачарование
        for (Map.Entry<String, Integer> entry : enchants.entrySet()) {
            CustomEnchantment enchant = plugin.getEnchantmentManager()
                .getEnchantment(entry.getKey());
            
            if (enchant == null) continue;
            
            int level = entry.getValue();
            String enchantKey = enchant.getKey().getKey();
            
            switch (enchantKey) {
                case "customenchants_drill":
                    handleDrill(event, player, block, tool, level);
                    break;
                    
                case "customenchants_bulldozer":
                    handleBulldozer(event, player, block, tool, level);
                    break;
                    
                case "customenchants_megabulldozer":
                    handleMegaBulldozer(event, player, block, tool, level);
                    break;
                    
                case "customenchants_veinminer":
                    handleVeinMiner(event, player, block, tool, level);
                    break;
                    
                case "customenchants_lumberjack":
                    handleLumberjack(event, player, block, tool, level);
                    break;
                    
                case "customenchants_autosmelt":
                    handleAutoSmelt(event, block, tool);
                    break;
                    
                case "customenchants_godtouch":
                    handleGodTouch(event, block, tool);
                    break;
                    
                case "customenchants_planter":
                    handlePlanter(event, player, block);
                    break;
            }
        }
        
        // Обработка зачарования "Восстановление"
        if (enchants.containsKey("customenchants_repair")) {
            handleRepair(tool, enchants.get("customenchants_repair"));
        }
    }
    
    private void handleDrill(BlockBreakEvent event, Player player, Block block, 
                           ItemStack tool, int level) {
        // Проверяем тип инструмента (только кирка)
        if (!isPickaxe(tool.getType())) return;
        
        // Проверяем тип блока (только руды и камень)
        if (!isMineableOre(block.getType())) return;
        
        // Проверяем права на регион
        if (!canBreakInRegion(player, block.getLocation())) return;
        
        // Определяем область добычи
        int radius = Math.min(level, 
            plugin.getConfigManager().getConfig().getInt("enchantments.drill.radius", 1));
        
        List<Block> blocksToBreak = getBlocksInRadius(block, radius, 
            block.getType(), player);
        
        // Асинхронная добыча
        breakBlocksAsync(player, tool, blocksToBreak, 
            plugin.getConfigManager().getConfig()
                .getDouble("enchantments.drill.durability-cost-multiplier", 2.0));
    }
    
    private void handleBulldozer(BlockBreakEvent event, Player player, Block block, 
                               ItemStack tool, int level) {
        // Проверяем тип инструмента (только лопата)
        if (!isShovel(tool.getType())) return;
        
        // Проверяем тип блока
        if (!isShovelable(block.getType())) return;
        
        // Проверяем права на регион
        if (!canBreakInRegion(player, block.getLocation())) return;
        
        // Определяем область добычи
        int radius = Math.min(level, 
            plugin.getConfigManager().getConfig().getInt("enchantments.bulldozer.radius", 1));
        
        List<Block> blocksToBreak = getBlocksInRadius(block, radius, 
            block.getType(), player);
        
        // Асинхронная добыча
        breakBlocksAsync(player, tool, blocksToBreak,
            plugin.getConfigManager().getConfig()
                .getDouble("enchantments.bulldozer.durability-cost-multiplier", 1.5));
    }
    
    private void handleMegaBulldozer(BlockBreakEvent event, Player player, Block block, 
                                   ItemStack tool, int level) {
        // Проверяем оставшееся количество использований
        int usesLeft = getRemainingUses(tool, "megabulldozer");
        if (usesLeft <= 0) {
            // Удаляем зачарование
            removeEnchantment(tool, "customenchants_megabulldozer");
            player.sendMessage("§cЗачарование 'Мега Бульдозер' израсходовано!");
            return;
        }
        
        // Проверяем тип инструмента
        if (!isShovel(tool.getType())) return;
        
        // Проверяем тип блока
        if (!isShovelable(block.getType())) return;
        
        // Проверяем права на регион
        if (!canBreakInRegion(player, block.getLocation())) return;
        
        // Большая область добычи
        int radius = plugin.getConfigManager().getConfig()
            .getInt("enchantments.megabulldozer.radius", 2);
        
        List<Block> blocksToBreak = getBlocksInRadius(block, radius, 
            block.getType(), player);
        
        // Уменьшаем количество использований
        setRemainingUses(tool, "megabulldozer", usesLeft - 1);
        
        // Асинхронная добыча
        breakBlocksAsync(player, tool, blocksToBreak,
            plugin.getConfigManager().getConfig()
                .getDouble("enchantments.megabulldozer.durability-cost-multiplier", 3.0));
    }
    
    private void handleVeinMiner(BlockBreakEvent event, Player player, Block block, 
                               ItemStack tool, int level) {
        // Проверяем, является ли блок рудой
        if (!isOre(block.getType())) return;
        
        // Получаем все связанные блоки руды
        List<Block> veinBlocks = findVeinBlocks(block, 
            plugin.getConfigManager().getConfig().getInt("enchantments.veinminer.max-blocks", 64));
        
        // Удаляем центральный блок (уже сломан)
        veinBlocks.remove(block);
        
        // Асинхронная добыча
        breakBlocksAsync(player, tool, veinBlocks,
            plugin.getConfigManager().getConfig()
                .getDouble("enchantments.veinminer.durability-cost-per-block", 0.5));
    }
    
    private void handleLumberjack(BlockBreakEvent event, Player player, Block block, 
                                ItemStack tool, int level) {
        // Проверяем, является ли блок деревом
        if (!isLog(block.getType())) return;
        
        // Проверяем, что это нижний блок дерева
        Block below = block.getRelative(BlockFace.DOWN);
        if (isLog(below.getType()) || isLeaves(below.getType())) {
            return; // Не нижний блок
        }
        
        // Находим всё дерево
        List<Block> treeBlocks = findTreeBlocks(block,
            plugin.getConfigManager().getConfig().getInt("enchantments.lumberjack.max-logs", 200));
        
        // Удаляем центральный блок
        treeBlocks.remove(block);
        
        // Асинхронная добыча
        breakBlocksAsync(player, tool, treeBlocks,
            plugin.getConfigManager().getConfig()
                .getDouble("enchantments.lumberjack.durability-cost-per-log", 0.3));
    }
    
    private void handleAutoSmelt(BlockBreakEvent event, Block block, ItemStack tool) {
        // Отменяем стандартный дроп
        event.setDropItems(false);
        
        // Определяем, что должно выпасть после переплавки
        ItemStack smelted = getSmeltedResult(block.getType());
        if (smelted == null) return;
        
        // Учитываем Fortune
        if (tool.containsEnchantment(Enchantment.LOOT_BONUS_BLOCKS)) {
            int fortuneLevel = tool.getEnchantmentLevel(Enchantment.LOOT_BONUS_BLOCKS);
            smelted.setAmount(1 + random.nextInt(fortuneLevel + 1));
        }
        
        // Выбрасываем предмет
        block.getWorld().dropItemNaturally(block.getLocation(), smelted);
        
        // Эффекты
        if (plugin.getConfigManager().getBoolean("enchantments.autosmelt.show-effects", true) &&
            !plugin.getConfigManager().isPerformanceMode()) {
            block.getWorld().spawnParticle(Particle.FLAME, 
                block.getLocation().add(0.5, 0.5, 0.5), 5);
        }
    }
    
    private void handleGodTouch(BlockBreakEvent event, Block block, ItemStack tool) {
        if (block.getType() != Material.SPAWNER) return;
        
        // Отменяем стандартный дроп
        event.setDropItems(false);
        
        // Выдаем спавнер как предмет
        ItemStack spawner = new ItemStack(Material.SPAWNER);
        block.getWorld().dropItemNaturally(block.getLocation(), spawner);
        
        // Эффекты
        block.getWorld().playSound(block.getLocation(), 
            Sound.BLOCK_GLASS_BREAK, 1.0f, 1.0f);
    }
    
    private void handlePlanter(BlockBreakEvent event, Player player, Block block) {
        Material blockType = block.getType();
        
        // Проверяем, является ли блок урожаем
        if (!isCrop(blockType)) return;
        
        // Проверяем, есть ли семена в инвентаре
        ItemStack seeds = getSeedsForCrop(blockType);
        if (seeds == null) return;
        
        if (!player.getInventory().containsAtLeast(seeds, 1)) {
            return;
        }
        
        // Откладываем пересадку на следующий тик
        new BukkitRunnable() {
            @Override
            public void run() {
                // Пересаживаем
                block.setType(blockType);
                block.setBlockData(block.getBlockData());
                
                // Убираем семена из инвентаря
                player.getInventory().removeItem(seeds);
            }
        }.runTaskLater(plugin, 1L);
    }
    
    private void handleRepair(ItemStack tool, int level) {
        double chance = plugin.getConfigManager().getConfig()
            .getDouble("enchantments.repair.chance-per-level", 2.0) * level;
        
        if (random.nextDouble() * 100 <= chance) {
            // Восстанавливаем прочность
            if (tool.getItemMeta() instanceof Damageable) {
                Damageable damageable = (Damageable) tool.getItemMeta();
                int damage = damageable.getDamage();
                int repair = plugin.getConfigManager().getConfig()
                    .getInt("enchantments.repair.durability-saved", 1);
                
                damageable.setDamage(Math.max(0, damage - repair));
                tool.setItemMeta((org.bukkit.inventory.meta.ItemMeta) damageable);
            }
        }
    }
    
    // Вспомогательные методы
    private boolean isPickaxe(Material material) {
        return material.name().endsWith("_PICKAXE");
    }
    
    private boolean isShovel(Material material) {
        return material.name().endsWith("_SHOVEL");
    }
    
    private boolean isMineableOre(Material material) {
        return material.name().endsWith("_ORE") || 
               material == Material.STONE ||
               material == Material.COBBLESTONE ||
               material == Material.NETHERRACK ||
               material == Material.END_STONE;
    }
    
    private boolean isShovelable(Material material) {
        return material == Material.DIRT ||
               material == Material.GRASS_BLOCK ||
               material == Material.SAND ||
               material == Material.GRAVEL ||
               material == Material.CLAY;
    }
    
    private boolean isOre(Material material) {
        return material.name().endsWith("_ORE");
    }
    
    private boolean isLog(Material material) {
        return material.name().endsWith("_LOG") || 
               material.name().endsWith("_WOOD");
    }
    
    private boolean isLeaves(Material material) {
        return material.name().endsWith("_LEAVES");
    }
    
    private boolean isCrop(Material material) {
        return material == Material.WHEAT ||
               material == Material.POTATOES ||
               material == Material.CARROTS ||
               material == Material.BEETROOTS ||
               material == Material.NETHER_WART;
    }
    
    private ItemStack getSeedsForCrop(Material crop) {
        switch (crop) {
            case WHEAT: return new ItemStack(Material.WHEAT_SEEDS);
            case POTATOES: return new ItemStack(Material.POTATO);
            case CARROTS: return new ItemStack(Material.CARROT);
            case BEETROOTS: return new ItemStack(Material.BEETROOT_SEEDS);
            case NETHER_WART: return new ItemStack(Material.NETHER_WART);
            default: return null;
        }
    }
    
    private List<Block> getBlocksInRadius(Block center, int radius, 
                                        Material targetType, Player player) {
        List<Block> blocks = new ArrayList<>();
        World world = center.getWorld();
        
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    if (x == 0 && y == 0 && z == 0) continue;
                    
                    Block block = world.getBlockAt(
                        center.getX() + x,
                        center.getY() + y,
                        center.getZ() + z
                    );
                    
                    if (block.getType() == targetType && 
                        canBreakInRegion(player, block.getLocation())) {
                        blocks.add(block);
                    }
                }
            }
        }
        
        return blocks;
    }
    
    private List<Block> findVeinBlocks(Block start, int maxBlocks) {
        List<Block> blocks = new ArrayList<>();
        Set<Location> visited = new HashSet<>();
        Queue<Block> queue = new LinkedList<>();
        
        queue.add(start);
        visited.add(start.getLocation());
        
        Material targetType = start.getType();
        
        while (!queue.isEmpty() && blocks.size() < maxBlocks) {
            Block current = queue.poll();
            blocks.add(current);
            
            // Проверяем соседние блоки
            for (BlockFace face : new BlockFace[]{
                BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, 
                BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
                
                Block neighbor = current.getRelative(face);
                if (neighbor.getType() == targetType && 
                    !visited.contains(neighbor.getLocation())) {
                    
                    queue.add(neighbor);
                    visited.add(neighbor.getLocation());
                }
            }
        }
        
        return blocks;
    }
    
    private List<Block> findTreeBlocks(Block start, int maxBlocks) {
        List<Block> blocks = new ArrayList<>();
        Set<Location> visited = new HashSet<>();
        Queue<Block> queue = new LinkedList<>();
        
        queue.add(start);
        visited.add(start.getLocation());
        
        while (!queue.isEmpty() && blocks.size() < maxBlocks) {
            Block current = queue.poll();
            
            // Добавляем только бревна
            if (isLog(current.getType())) {
                blocks.add(current);
            }
            
            // Проверяем соседние блоки (включая диагонали)
            for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    for (int z = -1; z <= 1; z++) {
                        if (x == 0 && y == 0 && z == 0) continue;
                        
                        Block neighbor = current.getRelative(x, y, z);
                        Location loc = neighbor.getLocation();
                        
                        if (!visited.contains(loc) && 
                            (isLog(neighbor.getType()) || 
                             (plugin.getConfigManager().getBoolean("enchantments.lumberjack.check-leaves", true) && 
                              isLeaves(neighbor.getType())))) {
                            
                            queue.add(neighbor);
                            visited.add(loc);
                        }
                    }
                }
            }
        }
        
        return blocks;
    }
    
    private ItemStack getSmeltedResult(Material original) {
        switch (original) {
            case IRON_ORE: return new ItemStack(Material.IRON_INGOT);
            case GOLD_ORE: return new ItemStack(Material.GOLD_INGOT);
            case COPPER_ORE: return new ItemStack(Material.COPPER_INGOT);
            case ANCIENT_DEBRIS: return new ItemStack(Material.NETHERITE_SCRAP);
            case RAW_IRON: return new ItemStack(Material.IRON_INGOT);
            case RAW_GOLD: return new ItemStack(Material.GOLD_INGOT);
            case RAW_COPPER: return new ItemStack(Material.COPPER_INGOT);
            case SAND: return new ItemStack(Material.GLASS);
            case COBBLESTONE: return new ItemStack(Material.STONE);
            case CLAY: return new ItemStack(Material.TERRACOTTA);
            case NETHERRACK: return new ItemStack(Material.NETHER_BRICK);
            case BEEF: return new ItemStack(Material.COOKED_BEEF);
            case PORKCHOP: return new ItemStack(Material.COOKED_PORKCHOP);
            case CHICKEN: return new ItemStack(Material.COOKED_CHICKEN);
            case MUTTON: return new ItemStack(Material.COOKED_MUTTON);
            case RABBIT: return new ItemStack(Material.COOKED_RABBIT);
            case COD: return new ItemStack(Material.COOKED_COD);
            case SALMON: return new ItemStack(Material.COOKED_SALMON);
            case POTATO: return new ItemStack(Material.BAKED_POTATO);
            default: return null;
        }
    }
    
    private void breakBlocksAsync(Player player, ItemStack tool, 
                                List<Block> blocks, double durabilityMultiplier) {
        if (blocks.isEmpty()) return;
        
        // Ограничиваем количество блоков для оптимизации
        int maxBlocks = plugin.getConfigManager().getConfig()
            .getInt("performance.max-blocks-per-tick", 25);
        
        if (blocks.size() > maxBlocks) {
            blocks = blocks.subList(0, maxBlocks);
        }
        
        // Асинхронная обработка
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Queue<Block> blockQueue = new ConcurrentLinkedQueue<>(blocks);
            
            // Разбиваем на пакеты по 5 блоков
            int packets = (int) Math.ceil(blocks.size() / 5.0);
            
            for (int i = 0; i < packets; i++) {
                final int packetNumber = i;
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    for (int j = 0; j < 5 && !blockQueue.isEmpty(); j++) {
                        Block block = blockQueue.poll();
                        if (block != null && canBreakInRegion(player, block.getLocation())) {
                            // Ломаем блок
                            block.breakNaturally(tool);
                            
                            // Начисляем опыт
                            if (isOre(block.getType())) {
                                player.giveExp(2);
                            }
                        }
                    }
                    
                    // Наносим урон инструменту после пакета
                    if (packetNumber == packets - 1 || blockQueue.isEmpty()) {
                        damageTool(tool, blocks.size(), durabilityMultiplier);
                    }
                }, i); // Задержка между пакетами
            }
        });
    }
    
    private void damageTool(ItemStack tool, int blocksBroken, double multiplier) {
        if (!(tool.getItemMeta() instanceof Damageable)) return;
        
        Damageable damageable = (Damageable) tool.getItemMeta();
        int damage = (int) (blocksBroken * multiplier);
        
        damageable.setDamage(damageable.getDamage() + damage);
        tool.setItemMeta((org.bukkit.inventory.meta.ItemMeta) damageable);
        
        // Проверяем, не сломался ли инструмент
        if (damageable.getDamage() >= tool.getType().getMaxDurability()) {
            tool.setAmount(0);
        }
    }
    
    private boolean canBreakInRegion(Player player, Location location) {
        if (!plugin.getConfigManager().getBoolean("compatibility.worldguard", true)) {
            return true;
        }
        
        if (!Bukkit.getPluginManager().isPluginEnabled("WorldGuard")) {
            return true;
        }
        
        try {
            com.sk89q.worldguard.bukkit.WorldGuardPlugin wg = 
                (com.sk89q.worldguard.bukkit.WorldGuardPlugin) 
                Bukkit.getPluginManager().getPlugin("WorldGuard");
            
            ApplicableRegionSet regions = wg.getRegionContainer().createQuery()
                .getApplicableRegions(BukkitAdapter.adapt(location));
            
            return regions.testState(wg.wrapPlayer(player), Flags.BLOCK_BREAK);
        } catch (Exception e) {
            return true;
        }
    }
    
    private boolean isOnCooldown(UUID playerId) {
        if (!lastMineTime.containsKey(playerId)) {
            return false;
        }
        
        long lastTime = lastMineTime.get(playerId);
        long cooldown = 100; // 100ms задержка
        return System.currentTimeMillis() - lastTime < cooldown;
    }
    
    private void updateCooldown(UUID playerId) {
        lastMineTime.put(playerId, System.currentTimeMillis());
    }
    
    private int getRemainingUses(ItemStack item, String enchantKey) {
        // Реализация через NBT
        de.tr7zw.changeme.nbtapi.NBTItem nbtItem = new de.tr7zw.changeme.nbtapi.NBTItem(item);
        return nbtItem.getInteger("customenchants_" + enchantKey + "_uses");
    }
    
    private void setRemainingUses(ItemStack item, String enchantKey, int uses) {
        de.tr7zw.changeme.nbtapi.NBTItem nbtItem = new de.tr7zw.changeme.nbtapi.NBTItem(item);
        nbtItem.setInteger("customenchants_" + enchantKey + "_uses", uses);
        nbtItem.applyNBT(item);
    }
    
    private void removeEnchantment(ItemStack item, String enchantKey) {
        // Удаляем зачарование из NBT
        de.tr7zw.changeme.nbtapi.NBTItem nbtItem = new de.tr7zw.changeme.nbtapi.NBTItem(item);
        nbtItem.removeKey("customenchants_" + enchantKey.replace("customenchants_", "") + "_level");
        nbtItem.removeKey("customenchants_" + enchantKey.replace("customenchants_", "") + "_uses");
        nbtItem.applyNBT(item);
        
        // Обновляем лор
        plugin.getEnchantmentManager().updateItemLore(item);
    }
          }
