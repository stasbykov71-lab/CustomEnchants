package me.customenchants.listeners;

import me.customenchants.Main;
import me.customenchants.enchantments.CustomEnchantment;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Map;
import java.util.Random;

public class CombatListener implements Listener {
    
    private final Main plugin;
    private final Random random;
    
    public CombatListener(Main plugin) {
        this.plugin = plugin;
        this.random = new Random();
    }
    
    @EventHandler(priority = EventPriority.HIGH)
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        if (event.isCancelled()) return;
        
        // Проверяем, является ли атакующий игроком
        Player attacker = null;
        ItemStack weapon = null;
        
        if (event.getDamager() instanceof Player) {
            attacker = (Player) event.getDamager();
            weapon = attacker.getInventory().getItemInMainHand();
        } else if (event.getDamager() instanceof Projectile) {
            Projectile projectile = (Projectile) event.getDamager();
            if (projectile.getShooter() instanceof Player) {
                attacker = (Player) projectile.getShooter();
                weapon = attacker.getInventory().getItemInMainHand();
            }
        }
        
        if (attacker == null || weapon == null) return;
        
        // Получаем зачарования на оружии
        Map<String, Integer> enchants = plugin.getEnchantmentManager()
            .getEnchantmentsOnItem(weapon);
        
        // Обработка каждого зачарования
        for (Map.Entry<String, Integer> entry : enchants.entrySet()) {
            CustomEnchantment enchant = plugin.getEnchantmentManager()
                .getEnchantment(entry.getKey());
            
            if (enchant == null) continue;
            
            int level = entry.getValue();
            
            // Проверяем тип зачарования и обрабатываем
            String enchantKey = enchant.getKey().getKey();
            
            switch (enchantKey) {
                case "customenchants_vampirism":
                    handleVampirism(event, attacker, level);
                    break;
                    
                case "customenchants_poison":
                    handlePoison(event, level);
                    break;
                    
                case "customenchants_oxidation":
                    handleOxidation(event, level);
                    break;
                    
                case "customenchants_flash":
                    handleFlash(event, attacker, level);
                    break;
                    
                case "customenchants_detection":
                    handleDetection(event, level);
                    break;
            }
        }
    }
    
    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        Player killer = entity.getKiller();
        
        if (killer == null) return;
        
        ItemStack weapon = killer.getInventory().getItemInMainHand();
        if (weapon == null) return;
        
        // Проверяем зачарование "Опытный"
        Map<String, Integer> enchants = plugin.getEnchantmentManager()
            .getEnchantmentsOnItem(weapon);
        
        if (enchants.containsKey("customenchants_experience")) {
            int level = enchants.get("customenchants_experience");
            handleExperience(event, killer, level);
        }
    }
    
    private void handleVampirism(EntityDamageByEntityEvent event, Player attacker, int level) {
        double healPercent = plugin.getConfigManager().getConfig()
            .getDouble("enchantments.vampirism.heal-percent-per-level", 5.0);
        
        double damage = event.getDamage();
        double healAmount = damage * (healPercent * level) / 100.0;
        
        // Ограничиваем максимальное лечение
        double maxHeal = plugin.getConfigManager().getConfig()
            .getDouble("enchantments.vampirism.max-heal-per-hit", 5.0);
        healAmount = Math.min(healAmount, maxHeal);
        
        // Восстанавливаем здоровье
        double newHealth = Math.min(attacker.getHealth() + healAmount, 
            attacker.getMaxHealth());
        attacker.setHealth(newHealth);
        
        // Эффекты
        if (plugin.getConfigManager().getBoolean("enchantments.vampirism.show-effects", true)) {
            attacker.playSound(attacker.getLocation(), 
                Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.5f);
            
            if (!plugin.getConfigManager().isPerformanceMode()) {
                attacker.getWorld().spawnParticle(org.bukkit.Particle.HEART,
                    event.getEntity().getLocation().add(0, 1, 0), 3);
            }
        }
    }
    
    private void handlePoison(EntityDamageByEntityEvent event, int level) {
        if (!(event.getEntity() instanceof LivingEntity)) return;
        
        LivingEntity target = (LivingEntity) event.getEntity();
        
        // Проверяем шанс
        double chance = plugin.getConfigManager().getConfig()
            .getDouble("enchantments.poison.chance", 30.0);
        if (random.nextDouble() * 100 > chance) return;
        
        int duration = plugin.getConfigManager().getConfig()
            .getInt("enchantments.poison.duration-per-level", 3);
        
        // Накладываем эффект
        target.addPotionEffect(new PotionEffect(
            PotionEffectType.POISON,
            duration * level * 20, // в тиках
            level - 1, // уровень эффекта
            true, // частицы
            true // иконка
        ));
        
        // Эффекты
        if (!plugin.getConfigManager().isPerformanceMode()) {
            target.getWorld().playSound(target.getLocation(),
                Sound.ENTITY_SPLASH_POTION_BREAK, 1.0f, 1.0f);
        }
    }
    
    private void handleOxidation(EntityDamageByEntityEvent event, int level) {
        if (!(event.getEntity() instanceof LivingEntity)) return;
        
        LivingEntity target = (LivingEntity) event.getEntity();
        
        // Проверяем шанс
        double chance = plugin.getConfigManager().getConfig()
            .getDouble("enchantments.oxidation.chance", 20.0);
        if (random.nextDouble() * 100 > chance) return;
        
        // Повреждаем броню
        if (target instanceof Player) {
            Player player = (Player) target;
            ItemStack[] armor = player.getInventory().getArmorContents();
            
            for (ItemStack item : armor) {
                if (item != null && item.getType().getMaxDurability() > 0) {
                    damageArmor(item, level);
                }
            }
        }
        
        // Эффекты
        if (!plugin.getConfigManager().isPerformanceMode()) {
            target.getWorld().spawnParticle(org.bukkit.Particle.CRIT_MAGIC,
                target.getLocation().add(0, 1, 0), 5);
        }
    }
    
    private void handleFlash(EntityDamageByEntityEvent event, Player attacker, int level) {
        // Проверяем шанс
        double chance = plugin.getConfigManager().getConfig()
            .getDouble("enchantments.flash.chance", 15.0);
        if (random.nextDouble() * 100 > chance) return;
        
        int duration = plugin.getConfigManager().getConfig()
            .getInt("enchantments.flash.duration", 5);
        
        // Даем ускорение
        attacker.addPotionEffect(new PotionEffect(
            PotionEffectType.SPEED,
            duration * 20, // в тиках
            level, // уровень эффекта
            true, // частицы
            false // иконка
        ));
        
        // Эффекты
        if (!plugin.getConfigManager().isPerformanceMode()) {
            attacker.getWorld().spawnParticle(org.bukkit.Particle.SPELL_INSTANT,
                attacker.getLocation().add(0, 1, 0), 10);
        }
    }
    
    private void handleDetection(EntityDamageByEntityEvent event, int level) {
        if (!(event.getEntity() instanceof LivingEntity)) return;
        
        LivingEntity target = (LivingEntity) event.getEntity();
        
        int duration = plugin.getConfigManager().getConfig()
            .getInt("enchantments.detection.glow-duration", 10);
        
        int slownessLevel = plugin.getConfigManager().getConfig()
            .getInt("enchantments.detection.slowness-level", 1);
        
        // Подсвечиваем цель
        target.setGlowing(true);
        
        // Замедляем
        target.addPotionEffect(new PotionEffect(
            PotionEffectType.SLOWNESS,
            duration * 20, // в тиках
            slownessLevel,
            true,
            true
        ));
        
        // Отменяем подсветку через время
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (target.isValid()) {
                target.setGlowing(false);
            }
        }, duration * 20L);
    }
    
    private void handleExperience(EntityDeathEvent event, Player killer, int level) {
        double multiplier = plugin.getConfigManager().getConfig()
            .getDouble("enchantments.experience.multiplier-per-level", 0.2);
        
        int baseExp = event.getDroppedExp();
        int bonusExp = (int) (baseExp * multiplier * level);
        
        // Добавляем опыт
        killer.giveExp(bonusExp);
        
        // Эффекты
        if (!plugin.getConfigManager().isPerformanceMode()) {
            killer.playSound(killer.getLocation(),
                Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.3f, 1.0f);
        }
    }
    
    private void damageArmor(ItemStack armor, int level) {
        if (!(armor.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable)) {
            return;
        }
        
        org.bukkit.inventory.meta.Damageable damageable = 
            (org.bukkit.inventory.meta.Damageable) armor.getItemMeta();
        
        int damage = plugin.getConfigManager().getConfig()
            .getInt("enchantments.oxidation.durability-damage", 5) * level;
        
        damageable.setDamage(damageable.getDamage() + damage);
        armor.setItemMeta((org.bukkit.inventory.meta.ItemMeta) damageable);
        
        // Проверяем, не сломалась ли броня
        if (damageable.getDamage() >= armor.getType().getMaxDurability()) {
            armor.setAmount(0);
        }
    }
    }
