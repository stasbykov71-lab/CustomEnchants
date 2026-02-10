package me.customenchants;

import me.customenchants.commands.CommandHandler;
import me.customenchants.gui.EnchantmentGUI;
import me.customenchants.listeners.*;
import me.customenchants.managers.*;
import me.customenchants.utils.ConfigManager;
import me.customenchants.utils.Metrics;
import org.bukkit.Bukkit;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class Main extends JavaPlugin {
    
    private static Main instance;
    private EnchantmentManager enchantmentManager;
    private AnvilManager anvilManager;
    private DropManager dropManager;
    private ConfigManager configManager;
    private CompatibilityManager compatibilityManager;
    private EnchantmentGUI enchantmentGUI;
    
    private ScheduledExecutorService scheduler;
    private Metrics metrics;
    
    @Override
    public void onEnable() {
        instance = this;
        
        long startTime = System.currentTimeMillis();
        
        // Инициализация менеджеров
        configManager = new ConfigManager(this);
        enchantmentManager = new EnchantmentManager(this);
        anvilManager = new AnvilManager(this);
        dropManager = new DropManager(this);
        compatibilityManager = new CompatibilityManager(this);
        
        // Загрузка конфигурации
        configManager.loadConfig();
        
        // Инициализация GUI
        enchantmentGUI = new EnchantmentGUI(this);
        
        // Регистрация команд
        getCommand("customenchants").setExecutor(new CommandHandler(this));
        getCommand("customenchants").setTabCompleter(new CommandHandler(this));
        
        // Регистрация слушателей
        registerListeners();
        
        // Инициализация совместимости
        setupCompatibility();
        
        // Запуск задач
        startScheduledTasks();
        
        // Метрики (bStats)
        setupMetrics();
        
        long loadTime = System.currentTimeMillis() - startTime;
        getLogger().info("§a======================================");
        getLogger().info("§aCustomEnchants успешно запущен!");
        getLogger().info("§aВерсия: §e" + getDescription().getVersion());
        getLogger().info("§aЗагружено зачарований: §e" + enchantmentManager.getRegisteredEnchantments().size());
        getLogger().info("§aВремя загрузки: §e" + loadTime + "ms");
        getLogger().info("§a======================================");
    }
    
    @Override
    public void onDisable() {
        // Сохранение данных при отключении
        if (enchantmentManager != null) {
            enchantmentManager.saveAllData();
        }
        
        // Остановка планировщика
        if (scheduler != null && !scheduler.isShutdown()) {
            scheduler.shutdown();
            try {
                if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                    scheduler.shutdownNow();
                }
            } catch (InterruptedException e) {
                scheduler.shutdownNow();
            }
        }
        
        getLogger().info("§cCustomEnchants отключен");
    }
    
    private void registerListeners() {
        PluginManager pm = Bukkit.getPluginManager();
        
        pm.registerEvents(new CombatListener(this), this);
        pm.registerEvents(new MiningListener(this), this);
        pm.registerEvents(new AnvilListener(this), this);
        pm.registerEvents(new MovementListener(this), this);
        pm.registerEvents(new InventoryListener(this), this);
        pm.registerEvents(new EntityListener(this), this);
        pm.registerEvents(new PlayerListener(this), this);
        
        getLogger().info("§aЗарегистрировано слушателей: §e7");
    }
    
    private void setupCompatibility() {
        if (compatibilityManager.setupWorldGuard()) {
            getLogger().info("§aWorldGuard: §eподключен");
        }
        
        if (compatibilityManager.setupVault()) {
            getLogger().info("§aVault: §eподключен");
        }
        
        if (compatibilityManager.setupPlaceholderAPI()) {
            getLogger().info("§aPlaceholderAPI: §eподключен");
        }
    }
    
    private void startScheduledTasks() {
        scheduler = Executors.newScheduledThreadPool(2);
        
        // Очистка кэша каждые 5 минут
        scheduler.scheduleAtFixedRate(() -> {
            if (enchantmentManager != null) {
                enchantmentManager.clearCache();
            }
        }, 5, 5, TimeUnit.MINUTES);
        
        // Автосохранение данных каждые 10 минут
        scheduler.scheduleAtFixedRate(() -> {
            if (enchantmentManager != null) {
                enchantmentManager.saveAllData();
            }
        }, 10, 10, TimeUnit.MINUTES);
        
        // Мониторинг TPS каждые 5 секунд
        scheduler.scheduleAtFixedRate(() -> {
            double tps = Bukkit.getTPS()[0];
            configManager.setCurrentTPS(tps);
            
            if (tps < 18.0) {
                configManager.setPerformanceMode(true);
                if (tps < 15.0) {
                    getLogger().warning("§cНизкий TPS (" + tps + ")! Уменьшаем эффекты плагина...");
                }
            } else {
                configManager.setPerformanceMode(false);
            }
        }, 5, 5, TimeUnit.SECONDS);
    }
    
    private void setupMetrics() {
        metrics = new Metrics(this, 18000); // ID плагина для bStats
        
        // Добавляем кастомные графики
        metrics.addCustomChart(new Metrics.SimplePie("enchantments_count", () -> 
            String.valueOf(enchantmentManager.getRegisteredEnchantments().size())));
        
        metrics.addCustomChart(new Metrics.SimplePie("anvil_enabled", () -> 
            String.valueOf(configManager.getConfig().getBoolean("anvil.enabled", true))));
        
        getLogger().info("§aМетрики (bStats): §eвключены");
    }
    
    // Геттеры
    public static Main getInstance() {
        return instance;
    }
    
    public EnchantmentManager getEnchantmentManager() {
        return enchantmentManager;
    }
    
    public AnvilManager getAnvilManager() {
        return anvilManager;
    }
    
    public DropManager getDropManager() {
        return dropManager;
    }
    
    public ConfigManager getConfigManager() {
        return configManager;
    }
    
    public CompatibilityManager getCompatibilityManager() {
        return compatibilityManager;
    }
    
    public EnchantmentGUI getEnchantmentGUI() {
        return enchantmentGUI;
    }
              }
