package me.customenchants.managers;

import de.tr7zw.changeme.nbtapi.NBTItem;
import me.customenchants.Main;
import me.customenchants.enchantments.*;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class EnchantmentManager {
    
    private final Main plugin;
    private final Map<String, CustomEnchantment> enchantments;
    private final Map<UUID, Long> cooldowns;
    private final Set<NamespacedKey> registeredKeys;
    
    // Кэши для оптимизации
    private final Map<UUID, Map<String, Integer>> playerEnchantmentCache;
    private final Map<String, ItemStack> enchantmentBookCache;
    
    public EnchantmentManager(Main plugin) {
        this.plugin = plugin;
        this.enchantments = new LinkedHashMap<>();
        this.cooldowns = new ConcurrentHashMap<>();
        this.registeredKeys = new HashSet<>();
        this.playerEnchantmentCache = new ConcurrentHashMap<>();
        this.enchantmentBookCache = new ConcurrentHashMap<>();
        
        registerAllEnchantments();
    }
    
    private void registerAllEnchantments() {
        // Оружие
        registerEnchantment(new VampirismEnchantment(plugin));
        registerEnchantment(new PoisonEnchantment(plugin));
        registerEnchantment(new ExperienceEnchantment(plugin));
        registerEnchantment(new DetectionEnchantment(plugin));
        registerEnchantment(new OxidationEnchantment(plugin));
        registerEnchantment(new FlashEnchantment(plugin));
        
        // Инструменты
        registerEnchantment(new DrillEnchantment(plugin));
        registerEnchantment(new BulldozerEnchantment(plugin));
        registerEnchantment(new MegaBulldozerEnchantment(plugin));
        registerEnchantment(new GodTouchEnchantment(plugin));
        registerEnchantment(new AutoSmeltEnchantment(plugin));
        registerEnchantment(new RepairEnchantment(plugin));
        registerEnchantment(new VeinMinerEnchantment(plugin));
        registerEnchantment(new LumberjackEnchantment(plugin));
        registerEnchantment(new PlanterEnchantment(plugin));
        
        // Броня
        registerEnchantment(new DodgeEnchantment(plugin));
        registerEnchantment(new JellyLegsEnchantment(plugin));
        registerEnchantment(new MagnetEnchantment(plugin));
        
        // Ботинки
        registerEnchantment(new JumpBoostEnchantment(plugin));
        registerEnchantment(new LavaWalkerEnchantment(plugin));
        
        plugin.getLogger().info("Зарегистрировано кастомных зачарований: " + enchantments.size());
    }
    
    private void registerEnchantment(CustomEnchantment enchantment) {
        try {
            Field field = Enchantment.class.getDeclaredField("acceptingNew");
            field.setAccessible(true);
            field.set(null, true);
            
            Enchantment.registerEnchantment(enchantment);
            enchantments.put(enchantment.getKey().getKey().toLowerCase(), enchantment);
            registeredKeys.add(enchantment.getKey());
            
        } catch (Exception e) {
            plugin.getLogger().warning("Не удалось зарегистрировать зачарование: " + 
                enchantment.getName() + " - " + e.getMessage());
        }
    }
    
    public CustomEnchantment getEnchantment(String key) {
        return enchantments.get(key.toLowerCase());
    }
    
    public Collection<CustomEnchantment> getRegisteredEnchantments() {
        return enchantments.values();
    }
    
    public Map<String, Integer> getEnchantmentsOnItem(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) {
            return Collections.emptyMap();
        }
        
        NBTItem nbtItem = new NBTItem(item);
        Map<String, Integer> result = new HashMap<>();
        
        for (CustomEnchantment enchant : enchantments.values()) {
            int level = enchant.getLevelFromNBT(item);
            if (level > 0) {
                result.put(enchant.getKey().getKey(), level);
            }
        }
        
        return result;
    }
    
    public ItemStack applyEnchantment(ItemStack item, CustomEnchantment enchantment, int level) {
        if (item == null || enchantment == null || level < 1) {
            return item;
        }
        
        if (!enchantment.canEnchantItem(item)) {
            return item;
        }
        
        int maxLevel = enchantment.getMaxLevel();
        if (level > maxLevel) {
            level = maxLevel;
        }
        
        // Проверяем конфликты
        Map<String, Integer> currentEnchants = getEnchantmentsOnItem(item);
        for (Map.Entry<String, Integer> entry : currentEnchants.entrySet()) {
            CustomEnchantment existing = getEnchantment(entry.getKey());
            if (existing != null && existing.conflictsWith(enchantment)) {
                return item; // Конфликтующие зачарования
            }
        }
        
        // Применяем зачарование
        ItemStack result = enchantment.applyToItem(item.clone(), level);
        
        // Обновляем лор
        updateItemLore(result);
        
        return result;
    }
    
    private void updateItemLore(ItemStack item) {
        if (item == null) return;
        
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        
        List<String> lore = new ArrayList<>();
        Map<String, Integer> enchants = getEnchantmentsOnItem(item);
        
        // Сначала добавляем кастомные зачарования
        for (Map.Entry<String, Integer> entry : enchants.entrySet()) {
            CustomEnchantment enchant = getEnchantment(entry.getKey());
            if (enchant != null) {
                lore.add(enchant.getDisplayName(entry.getValue()));
            }
        }
        
        // Затем ванильные
        if (item.hasItemMeta() && item.getItemMeta().hasEnchants()) {
            lore.add(""); // Разделитель
            for (Map.Entry<Enchantment, Integer> entry : item.getEnchantments().entrySet()) {
                if (!(entry.getKey() instanceof CustomEnchantment)) {
                    lore.add("§7" + entry.getKey().getKey().getKey() + " " + 
                           toRoman(entry.getValue()));
                }
            }
        }
        
        meta.setLore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
    }
    
    private String toRoman(int number) {
        String[] roman = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return number > 0 && number <= roman.length ? roman[number - 1] : String.valueOf(number);
    }
    
    public ItemStack createEnchantmentBook(String enchantKey, int level) {
        String cacheKey = enchantKey + "_" + level;
        if (enchantmentBookCache.containsKey(cacheKey)) {
            return enchantmentBookCache.get(cacheKey).clone();
        }
        
        CustomEnchantment enchant = getEnchantment(enchantKey);
        if (enchant == null) {
            return null;
        }
        
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta meta = book.getItemMeta();
        meta.setDisplayName("§dКнига зачарования");
        
        List<String> lore = new ArrayList<>();
        lore.add("§7" + enchant.getName() + " " + toRoman(level));
        lore.add("");
        lore.add("§8ПКМ по предмету чтобы применить");
        
        meta.setLore(lore);
        book.setItemMeta(meta);
        
        // Применяем NBT
        book = enchant.applyToItem(book, level);
        
        // Кэшируем
        enchantmentBookCache.put(cacheKey, book.clone());
        
        return book;
    }
    
    public void openEnchantmentGUI(Player player) {
        plugin.getEnchantmentGUI().openMainMenu(player);
    }
    
    public boolean isOnCooldown(UUID playerId, String action) {
        String key = playerId.toString() + "_" + action;
        if (!cooldowns.containsKey(key)) {
            return false;
        }
        
        long lastUse = cooldowns.get(key);
        long cooldown = plugin.getConfigManager().getConfig()
            .getLong("cooldowns." + action, 100L);
        
        return System.currentTimeMillis() - lastUse < cooldown;
    }
    
    public void setCooldown(UUID playerId, String action) {
        String key = playerId.toString() + "_" + action;
        cooldowns.put(key, System.currentTimeMillis());
    }
    
    public void clearCache() {
        playerEnchantmentCache.clear();
        enchantmentBookCache.clear();
        cooldowns.keySet().removeIf(key -> 
            System.currentTimeMillis() - cooldowns.get(key) > 300000); // 5 минут
    }
    
    public void saveAllData() {
        // Здесь можно добавить сохранение в базу данных
        plugin.getLogger().info("Данные плагина сохранены");
    }
    
    public void updatePlayerCache(Player player) {
        Map<String, Integer> playerEnchants = new HashMap<>();
        
        // Сканируем экипировку игрока
        for (ItemStack item : player.getEquipment().getArmorContents()) {
            if (item != null) {
                playerEnchants.putAll(getEnchantmentsOnItem(item));
            }
        }
        
        ItemStack mainHand = player.getInventory().getItemInMainHand();
        if (mainHand != null) {
            playerEnchants.putAll(getEnchantmentsOnItem(mainHand));
        }
        
        playerEnchantmentCache.put(player.getUniqueId(), playerEnchants);
    }
    
    public Map<String, Integer> getPlayerEnchantments(Player player) {
        return playerEnchantmentCache.getOrDefault(player.getUniqueId(), new HashMap<>());
    }
          }
