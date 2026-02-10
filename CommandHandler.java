package me.customenchants.commands;

import me.customenchants.Main;
import me.customenchants.enchantments.CustomEnchantment;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.StringUtil;

import java.util.*;

public class CommandHandler implements CommandExecutor, TabCompleter {
    
    private final Main plugin;
    
    public CommandHandler(Main plugin) {
        this.plugin = plugin;
    }
    
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }
        
        String subCommand = args[0].toLowerCase();
        
        switch (subCommand) {
            case "give":
                return handleGive(sender, args);
            case "reload":
                return handleReload(sender);
            case "list":
                return handleList(sender);
            case "anvil":
                return handleAnvil(sender, args);
            case "gui":
                return handleGUI(sender);
            case "info":
                return handleInfo(sender);
            case "help":
                sendHelp(sender);
                return true;
            default:
                sender.sendMessage("§cНеизвестная команда. Используйте §f/ce help");
                return true;
        }
    }
    
    private boolean handleGive(CommandSender sender, String[] args) {
        if (!sender.hasPermission("customenchants.give")) {
            sendNoPermission(sender);
            return true;
        }
        
        if (args.length < 3) {
            sender.sendMessage("§cИспользование: §f/ce give <игрок> <зачарование> [уровень]");
            return true;
        }
        
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) {
            sender.sendMessage("§cИгрок не найден!");
            return true;
        }
        
        String enchantKey = args[2].toLowerCase();
        CustomEnchantment enchant = plugin.getEnchantmentManager().getEnchantment(enchantKey);
        
        if (enchant == null) {
            sender.sendMessage("§cЗачарование не найдено!");
            sender.sendMessage("§cИспользуйте §f/ce list §cдля просмотра всех зачарований");
            return true;
        }
        
        int level = 1;
        if (args.length > 3) {
            try {
                level = Integer.parseInt(args[3]);
            } catch (NumberFormatException e) {
                sender.sendMessage("§cУровень должен быть числом!");
                return true;
            }
        }
        
        // Ограничиваем уровень
        level = Math.min(level, enchant.getMaxLevel());
        
        // Создаем книгу зачарования
        ItemStack book = plugin.getEnchantmentManager().createEnchantmentBook(enchantKey, level);
        if (book == null) {
            sender.sendMessage("§cНе удалось создать книгу зачарования!");
            return true;
        }
        
        // Выдаем книгу
        target.getInventory().addItem(book);
        
        // Сообщения
        sender.sendMessage("§aВыдана книга зачарования §e" + enchant.getName() + 
                          " " + toRoman(level) + " §aигроку §e" + target.getName());
        
        if (!sender.equals(target)) {
            target.sendMessage("§aВы получили книгу зачарования: §e" + 
                             enchant.getName() + " " + toRoman(level));
        }
        
        return true;
    }
    
    private boolean handleReload(CommandSender sender) {
        if (!sender.hasPermission("customenchants.admin")) {
            sendNoPermission(sender);
            return true;
        }
        
        long startTime = System.currentTimeMillis();
        
        // Перезагружаем конфигурацию
        plugin.getConfigManager().reloadConfig();
        plugin.getEnchantmentManager().clearCache();
        
        long time = System.currentTimeMillis() - startTime;
        sender.sendMessage("§aКонфигурация плагина перезагружена за §e" + time + "ms");
        
        return true;
    }
    
    private boolean handleList(CommandSender sender) {
        if (!sender.hasPermission("customenchants.use")) {
            sendNoPermission(sender);
            return true;
        }
        
        sender.sendMessage("§6=== Список зачарований ===");
        
        Collection<CustomEnchantment> enchants = plugin.getEnchantmentManager()
            .getRegisteredEnchantments();
        
        for (CustomEnchantment enchant : enchants) {
            String line = "§e- §f" + enchant.getName() + 
                         " §7(Макс: " + enchant.getMaxLevel() + ")";
            
            if (sender.hasPermission("customenchants.admin")) {
                line += " §8[" + enchant.getKey().getKey() + "]";
            }
            
            sender.sendMessage(line);
        }
        
        sender.sendMessage("§6Всего: §e" + enchants.size() + " зачарований");
        return true;
    }
    
    private boolean handleAnvil(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§cЭту команду можно использовать только в игре!");
            return true;
        }
        
        Player player = (Player) sender;
        
        if (!player.hasPermission("customenchants.use")) {
            sendNoPermission(player);
            return true;
        }
        
        // Открываем улучшенную наковальню
        plugin.getAnvilManager().openEnhancedAnvil(player);
        return true;
    }
    
    private boolean handleGUI(CommandSender sender) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§cЭту команду можно использовать только в игре!");
            return true;
        }
        
        Player player = (Player) sender;
        
        if (!player.hasPermission("customenchants.use")) {
            sendNoPermission(player);
            return true;
        }
        
        // Открываем GUI
        plugin.getEnchantmentManager().openEnchantmentGUI(player);
        return true;
    }
    
    private boolean handleInfo(CommandSender sender) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§cЭту команду можно использовать только в игре!");
            return true;
        }
        
        Player player = (Player) sender;
        ItemStack item = player.getInventory().getItemInMainHand();
        
        if (item == null || item.getType() == org.bukkit.Material.AIR) {
            player.sendMessage("§cВозьмите предмет в руку!");
            return true;
        }
        
        Map<String, Integer> enchants = plugin.getEnchantmentManager()
            .getEnchantmentsOnItem(item);
        
        if (enchants.isEmpty()) {
            player.sendMessage("§cНа этом предмете нет кастомных зачарований");
            return true;
        }
        
        player.sendMessage("§6=== Зачарования на предмете ===");
        for (Map.Entry<String, Integer> entry : enchants.entrySet()) {
            CustomEnchantment enchant = plugin.getEnchantmentManager()
                .getEnchantment(entry.getKey());
            
            if (enchant != null) {
                player.sendMessage("§e- §f" + enchant.getName() + 
                                 " §7(Уровень: " + entry.getValue() + ")");
            }
        }
        
        return true;
    }
    
    private void sendHelp(CommandSender sender) {
        String prefix = "§6[CustomEnchants] §7";
        
        sender.sendMessage("§6=== CustomEnchants Помощь ===");
        
        if (sender.hasPermission("customenchants.give")) {
            sender.sendMessage("§e/ce give <игрок> <зачарование> [уровень]");
            sender.sendMessage("§7  Выдать книгу зачарования");
        }
        
        if (sender.hasPermission("customenchants.use")) {
            sender.sendMessage("§e/ce gui");
            sender.sendMessage("§7  Открыть меню зачарований");
            
            sender.sendMessage("§e/ce anvil");
            sender.sendMessage("§7  Открыть улучшенную наковальню");
            
            sender.sendMessage("§e/ce list");
            sender.sendMessage("§7  Список всех зачарований");
            
            sender.sendMessage("§e/ce info");
            sender.sendMessage("§7  Информация о зачарованиях на предмете");
        }
        
        if (sender.hasPermission("customenchants.admin")) {
            sender.sendMessage("§e/ce reload");
            sender.sendMessage("§7  Перезагрузить конфигурацию");
        }
        
        sender.sendMessage("§e/ce help");
        sender.sendMessage("§7  Показать это сообщение");
    }
    
    private void sendNoPermission(CommandSender sender) {
        sender.sendMessage("§cУ вас нет разрешения на использование этой команды!");
    }
    
    private String toRoman(int number) {
        String[] roman = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return number > 0 && number <= roman.length ? roman[number - 1] : String.valueOf(number);
    }
    
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, 
                                    String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        List<String> commands = new ArrayList<>();
        
        if (args.length == 1) {
            commands.add("help");
            
            if (sender.hasPermission("customenchants.use")) {
                commands.add("gui");
                commands.add("anvil");
                commands.add("list");
                commands.add("info");
            }
            
            if (sender.hasPermission("customenchants.give")) {
                commands.add("give");
            }
            
            if (sender.hasPermission("customenchants.admin")) {
                commands.add("reload");
            }
            
            StringUtil.copyPartialMatches(args[0], commands, completions);
            
        } else if (args.length == 2) {
            if (args[0].equalsIgnoreCase("give") && 
                sender.hasPermission("customenchants.give")) {
                
                for (Player player : Bukkit.getOnlinePlayers()) {
                    commands.add(player.getName());
                }
                
                StringUtil.copyPartialMatches(args[1], commands, completions);
            }
            
        } else if (args.length == 3) {
            if (args[0].equalsIgnoreCase("give") && 
                sender.hasPermission("customenchants.give")) {
                
                for (CustomEnchantment enchant : plugin.getEnchantmentManager()
                    .getRegisteredEnchantments()) {
                    
                    commands.add(enchant.getKey().getKey().replace("customenchants_", ""));
                }
                
                StringUtil.copyPartialMatches(args[2], commands, completions);
            }
        }
        
        Collections.sort(completions);
        return completions;
    }
                                   }
