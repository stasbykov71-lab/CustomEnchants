package me.customenchants.managers;

import de.tr7zw.changeme.nbtapi.NBTItem;
import me.customenchants.Main;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Repairable;

import java.util.*;

public class AnvilManager {
    
    private final Main plugin;
    private final Map<UUID, Integer> repairCosts;
    
    // Стоимость улучшения ванильных зачарований
    private final Map<Enchantment, Map<Integer, Integer>> vanillaUpgradeCosts;
    
    public AnvilManager(Main plugin) {
        this.plugin = plugin;
        this.repairCosts = new HashMap<>();
        this.vanillaUpgradeCosts = new HashMap<>();
        
        initializeVanillaCosts();
    }
    
    private void initializeVanillaCosts() {
        // Sharpness
        Map<Integer, Integer> sharpnessCosts = new HashMap<>();
        for (int i = 6; i <= 10; i++) {
            sharpnessCosts.put(i, (i - 4) * 100); // 200, 300, 400, 500, 600
        }
        vanillaUpgradeCosts.put(Enchantment.DAMAGE_ALL, sharpnessCosts);
        
        // Protection
        Map<Integer, Integer> protectionCosts = new HashMap<>();
        for (int i = 5; i <= 8; i++) {
            protectionCosts.put(i, (i - 3) * 75); // 150, 225, 300, 375
        }
        vanillaUpgradeCosts.put(Enchantment.PROTECTION_ENVIRONMENTAL, protectionCosts);
        
        // Unbreaking
        Map<Integer, Integer> unbreakingCosts = new HashMap<>();
        for (int i = 4; i <= 10; i++) {
            unbreakingCosts.put(i, (i - 2) * 50); // 100, 150, 200, 250, 300, 350, 400
        }
        vanillaUpgradeCosts.put(Enchantment.DURABILITY, unbreakingCosts);
        
        // Efficiency
        Map<Integer, Integer> efficiencyCosts = new HashMap<>();
        for (int i = 6; i <= 10; i++) {
            efficiencyCosts.put(i, (i - 4) * 80); // 160, 240, 320, 400, 480
        }
        vanillaUpgradeCosts.put(Enchantment.DIG_SPEED, efficiencyCosts);
        
        // Fortune
        Map<Integer, Integer> fortuneCosts = new HashMap<>();
        for (int i = 4; i <= 7; i++) {
            fortuneCosts.put(i, (i - 2) * 150); // 300, 450, 600, 750
        }
        vanillaUpgradeCosts.put(Enchantment.LOOT_BONUS_BLOCKS, fortuneCosts);
    }
    
    public ItemStack handleAnvilCombine(ItemStack first, ItemStack second, Player player) {
        if (first == null || second == null) {
            return null;
        }
        
        // Если второй предмет - книга зачарования
        if (second.getType() == Material.ENCHANTED_BOOK) {
            return combineWithBook(first, second, player);
        }
        
        // Если оба предмета одинакового типа
        if (first.getType() == second.getType() && 
            first.hasItemMeta() && second.hasItemMeta()) {
            return combineSameItems(first, second, player);
        }
        
        return null;
    }
    
    private ItemStack combineWithBook(ItemStack item, ItemStack book, Player player) {
        ItemStack result = item.clone();
        ItemMeta meta = result.getItemMeta();
        
        // Получаем зачарования из книги
        Map<Enchantment, Integer> bookEnchants = new HashMap<>();
        
        if (book.getItemMeta() instanceof EnchantmentStorageMeta) {
            EnchantmentStorageMeta bookMeta = (EnchantmentStorageMeta) book.getItemMeta();
            bookEnchants = bookMeta.getStoredEnchants();
        }
        
        // Также проверяем кастомные зачарования через NBT
        NBTItem nbtBook = new NBTItem(book);
        Map<String, Integer> customBookEnchants = plugin.getEnchantmentManager()
            .getEnchantmentsOnItem(book);
        
        // Применяем ванильные зачарования
        for (Map.Entry<Enchantment, Integer> entry : bookEnchants.entrySet()) {
            Enchantment enchant = entry.getKey();
            int bookLevel = entry.getValue();
            
            if (enchant.canEnchant(result)) {
                int currentLevel = meta.getEnchantLevel(enchant);
                
                if (currentLevel == 0) {
                    // Новое зачарование
                    if (canApplyVanillaEnchant(enchant, bookLevel, player)) {
                        meta.addEnchant(enchant, bookLevel, true);
                    }
                } else if (currentLevel == bookLevel && currentLevel < getMaxVanillaLevel(enchant)) {
                    // Улучшение уровня
                    int newLevel = currentLevel + 1;
                    if (canApplyVanillaEnchant(enchant, newLevel, player)) {
                        meta.removeEnchant(enchant);
                        meta.addEnchant(enchant, newLevel, true);
                    }
                }
            }
        }
        
        // Применяем кастомные зачарования
        for (Map.Entry<String, Integer> entry : customBookEnchants.entrySet()) {
            me.customenchants.enchantments.CustomEnchantment enchant = 
                plugin.getEnchantmentManager().getEnchantment(entry.getKey());
            
            if (enchant != null && enchant.canEnchantItem(result)) {
                int bookLevel = entry.getValue();
                Map<String, Integer> currentCustom = plugin.getEnchantmentManager()
                    .getEnchantmentsOnItem(result);
                
                int currentLevel = currentCustom.getOrDefault(entry.getKey(), 0);
                
                if (currentLevel == 0) {
                    // Новое кастомное зачарование
                    result = plugin.getEnchantmentManager()
                        .applyEnchantment(result, enchant, bookLevel);
                } else if (currentLevel < bookLevel) {
                    // Улучшение уровня
                    result = plugin.getEnchantmentManager()
                        .applyEnchantment(result, enchant, bookLevel);
                }
            }
        }
        
        // Обновляем стоимость ремонта
        if (meta instanceof Repairable) {
            Repairable repairable = (Repairable) meta;
            int currentCost = repairable.getRepairCost() != null ? repairable.getRepairCost() : 0;
            repairable.setRepairCost(currentCost + 1);
        }
        
        result.setItemMeta(meta);
        return result;
    }
    
    private ItemStack combineSameItems(ItemStack first, ItemStack second, Player player) {
        ItemStack result = first.clone();
        
        // Объединяем прочность
        if (first.getType().getMaxDurability() > 0 && second.getType().getMaxDurability() > 0) {
            int firstDamage = getDamage(first);
            int secondDamage = getDamage(second);
            int maxDurability = first.getType().getMaxDurability();
            
            int repaired = Math.min(maxDurability - firstDamage, 
                (int) (maxDurability * 0.12) + secondDamage);
            
            setDamage(result, Math.max(0, firstDamage - repaired));
        }
        
        // Объединяем зачарования
        ItemMeta firstMeta = first.getItemMeta();
        ItemMeta secondMeta = second.getItemMeta();
        ItemMeta resultMeta = result.getItemMeta();
        
        // Ванильные зачарования
        Map<Enchantment, Integer> firstEnchants = firstMeta.getEnchants();
        Map<Enchantment, Integer> secondEnchants = secondMeta.getEnchants();
        
        for (Map.Entry<Enchantment, Integer> entry : secondEnchants.entrySet()) {
            Enchantment enchant = entry.getKey();
            int secondLevel = entry.getValue();
            int firstLevel = firstEnchants.getOrDefault(enchant, 0);
            
            if (firstLevel == 0) {
                // Новое зачарование
                if (enchant.canEnchant(result) && canApplyVanillaEnchant(enchant, secondLevel, player)) {
                    resultMeta.addEnchant(enchant, secondLevel, true);
                }
            } else if (firstLevel == secondLevel && firstLevel < getMaxVanillaLevel(enchant)) {
                // Улучшение
                int newLevel = firstLevel + 1;
                if (canApplyVanillaEnchant(enchant, newLevel, player)) {
                    resultMeta.removeEnchant(enchant);
                    resultMeta.addEnchant(enchant, newLevel, true);
                }
            } else if (secondLevel > firstLevel) {
                // Замена на более высокий уровень
                if (canApplyVanillaEnchant(enchant, secondLevel, player)) {
                    resultMeta.removeEnchant(enchant);
                    resultMeta.addEnchant(enchant, secondLevel, true);
                }
            }
        }
        
        // Кастомные зачарования
        Map<String, Integer> firstCustom = plugin.getEnchantmentManager()
            .getEnchantmentsOnItem(first);
        Map<String, Integer> secondCustom = plugin.getEnchantmentManager()
            .getEnchantmentsOnItem(second);
        
        for (Map.Entry<String, Integer> entry : secondCustom.entrySet()) {
            me.customenchants.enchantments.CustomEnchantment enchant = 
                plugin.getEnchantmentManager().getEnchantment(entry.getKey());
            
            if (enchant != null) {
                int secondLevel = entry.getValue();
                int firstLevel = firstCustom.getOrDefault(entry.getKey(), 0);
                
                if (firstLevel == 0) {
                    // Новое зачарование
                    result = plugin.getEnchantmentManager()
                        .applyEnchantment(result, enchant, secondLevel);
                } else if (firstLevel < secondLevel) {
                    // Улучшение
                    result = plugin.getEnchantmentManager()
                        .applyEnchantment(result, enchant, secondLevel);
                }
            }
        }
        
        result.setItemMeta(resultMeta);
        return result;
    }
    
    private int getDamage(ItemStack item) {
        if (item.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable) {
            return ((org.bukkit.inventory.meta.Damageable) item.getItemMeta()).getDamage();
        }
        return 0;
    }
    
    private void setDamage(ItemStack item, int damage) {
        if (item.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable) {
            org.bukkit.inventory.meta.Damageable damageable = 
                (org.bukkit.inventory.meta.Damageable) item.getItemMeta();
            damageable.setDamage(damage);
            item.setItemMeta((ItemMeta) damageable);
        }
    }
    
    public int calculateAnvilCost(ItemStack result, ItemStack first, ItemStack second, Player player) {
        int baseCost = 0;
        
        // Базовая стоимость
        if (first != null && first.hasItemMeta()) {
            if (first.getItemMeta() instanceof Repairable) {
                Integer repairCost = ((Repairable) first.getItemMeta()).getRepairCost();
                baseCost += repairCost != null ? repairCost : 0;
            }
        }
        
        if (second != null && second.hasItemMeta()) {
            if (second.getItemMeta() instanceof Repairable) {
                Integer repairCost = ((Repairable) second.getItemMeta()).getRepairCost();
                baseCost += repairCost != null ? repairCost : 0;
            }
        }
        
        // Стоимость зачарований
        Map<Enchantment, Integer> newEnchants = new HashMap<>();
        if (result.hasItemMeta()) {
            newEnchants = result.getItemMeta().getEnchants();
        }
        
        for (Map.Entry<Enchantment, Integer> entry : newEnchants.entrySet()) {
            int level = entry.getValue();
            if (level > entry.getKey().getMaxLevel()) {
                Map<Integer, Integer> costs = vanillaUpgradeCosts.get(entry.getKey());
                if (costs != null && costs.containsKey(level)) {
                    baseCost += costs.get(level);
                } else {
                    baseCost += level * 50; // Дефолтная стоимость
                }
            }
        }
        
        // Кастомные зачарования
        Map<String, Integer> customEnchants = plugin.getEnchantmentManager()
            .getEnchantmentsOnItem(result);
        baseCost += customEnchants.size() * 30;
        
        // Учет предыдущих ремонтов
        UUID playerId = player.getUniqueId();
        int priorWork = repairCosts.getOrDefault(playerId, 0);
        baseCost += priorWork * 2;
        
        // Ограничение максимальной стоимости
        int maxCost = plugin.getConfigManager().getConfig().getInt("anvil.max-cost", 10000);
        return Math.min(baseCost, maxCost);
    }
    
    private boolean canApplyVanillaEnchant(Enchantment enchant, int level, Player player) {
        // Проверка максимального уровня из конфига
        int maxLevel = getMaxVanillaLevel(enchant);
        if (level > maxLevel && !player.hasPermission("customenchants.bypass.limit")) {
            return false;
        }
        
        // Проверка конфликтов
        // (упрощенно, в реальности нужно проверять на конкретном предмете)
        return true;
    }
    
    private int getMaxVanillaLevel(Enchantment enchant) {
        String configPath = "anvil.max-" + enchant.getKey().getKey().toLowerCase()
            .replace("minecraft:", "")
            .replace("_", "-");
        
        return plugin.getConfigManager().getConfig().getInt(configPath, 
            enchant.getMaxLevel());
    }
    
    public void openEnhancedAnvil(Player player) {
        // Создаем кастомный интерфейс наковальни
        Bukkit.getScheduler().runTask(plugin, () -> {
            player.openInventory(Bukkit.createInventory(null, 54, "§8Улучшенная наковальня"));
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 1.0f, 1.0f);
        });
    }
    
    public void updateRepairCost(UUID playerId, int cost) {
        repairCosts.put(playerId, cost);
    }
    }
