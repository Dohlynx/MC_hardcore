package kr.sharedlives;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class SharedLivesPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private static final String PREFIX = ChatColor.GOLD + "[공유 목숨] " + ChatColor.RESET;
    private static final String ADMIN_PERMISSION = "sharedlives.admin";

    private int remainingLives;
    private int deathCost;
    private boolean forceSpectatorOnGameOver;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();
        getServer().getPluginManager().registerEvents(this, this);
        PluginCommand command = getCommand("sharedlives");
        if (command == null) {
            getLogger().severe("plugin.yml에서 sharedlives 명령어를 찾을 수 없습니다.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        command.setExecutor(this);
        command.setTabCompleter(this);
        if (remainingLives <= 0 && forceSpectatorOnGameOver) {
            Bukkit.getScheduler().runTask(this, this::forceOnlinePlayersToSpectator);
        }
        getLogger().info("공유 목숨 플러그인이 활성화되었습니다. 남은 목숨: " + remainingLives);
    }

    private void loadSettings() {
        reloadConfig();
        int startingLives = Math.max(0, getConfig().getInt("starting-lives", 3));
        deathCost = Math.max(0, getConfig().getInt("death-cost", 1));
        forceSpectatorOnGameOver = getConfig().getBoolean("game-over.force-spectator", true);
        if (!getConfig().contains("remaining-lives")) {
            remainingLives = startingLives;
            saveLives();
        } else {
            remainingLives = Math.max(0, getConfig().getInt("remaining-lives", startingLives));
            saveLives();
        }
    }

    private void saveLives() {
        getConfig().set("remaining-lives", remainingLives);
        saveConfig();
    }

    private void setLives(int newAmount) {
        int previous = remainingLives;
        remainingLives = Math.max(0, newAmount);
        saveLives();
        if (previous > 0 && remainingLives == 0) {
            Bukkit.broadcastMessage(PREFIX + ChatColor.RED + "공유 목숨을 모두 사용했다. 게임이 종료되었다.");
            if (forceSpectatorOnGameOver) {
                Bukkit.getScheduler().runTask(this, this::forceOnlinePlayersToSpectator);
            }
        }
    }

    private boolean isGameOver() {
        return remainingLives <= 0;
    }

    private void forceOnlinePlayersToSpectator() {
        if (!isGameOver() || !forceSpectatorOnGameOver) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getGameMode() != GameMode.SPECTATOR) player.setGameMode(GameMode.SPECTATOR);
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (isGameOver() || deathCost <= 0) return;
        int before = remainingLives;
        setLives((int) Math.max(0L, (long) remainingLives - deathCost));
        Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW + event.getEntity().getName()
                + " 님이 사망했다. " + ChatColor.WHITE + before + " → " + remainingLives + "개 남았다.");
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!isGameOver() || !forceSpectatorOnGameOver) return;
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(this, () -> {
            if (player.isOnline() && isGameOver() && player.getGameMode() != GameMode.SPECTATOR) {
                player.setGameMode(GameMode.SPECTATOR);
            }
        });
    }

    @EventHandler
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        if (isGameOver() && forceSpectatorOnGameOver && event.getNewGameMode() != GameMode.SPECTATOR) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(PREFIX + ChatColor.RED + "공유 목숨이 모두 소진되어 관전 모드만 사용할 수 있다.");
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendStatus(sender);
            return true;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "set":
            case "add":
            case "remove":
                if (!requireAdmin(sender)) return true;
                if (args.length != 2) {
                    sender.sendMessage(PREFIX + ChatColor.YELLOW + "사용법: /lives " + action + " <숫자>");
                    return true;
                }
                Integer amount = parseAmount(args[1]);
                if (amount == null || ((action.equals("add") || action.equals("remove")) && amount == 0)) {
                    sender.sendMessage(PREFIX + ChatColor.RED + "0 이상의 정수를 입력해야 한다. add/remove는 1 이상이어야 한다.");
                    return true;
                }
                int oldAmount = remainingLives;
                if (action.equals("set")) setLives(amount);
                else if (action.equals("add")) setLives((int) Math.min(Integer.MAX_VALUE, (long) remainingLives + amount));
                else setLives((int) Math.max(0L, (long) remainingLives - amount));
                sender.sendMessage(PREFIX + ChatColor.GREEN + "공유 목숨: " + oldAmount + " → " + remainingLives);
                return true;
            case "reset":
                if (!requireAdmin(sender)) return true;
                int startingLives = Math.max(0, getConfig().getInt("starting-lives", 3));
                setLives(startingLives);
                sender.sendMessage(PREFIX + ChatColor.GREEN + "공유 목숨을 초기 설정값인 " + remainingLives + "개로 초기화했다.");
                return true;
            case "reload":
                if (!requireAdmin(sender)) return true;
                loadSettings();
                sender.sendMessage(PREFIX + ChatColor.GREEN + "설정을 다시 불러왔다. 현재 목숨: " + remainingLives + ", 사망 시 차감: " + deathCost);
                if (isGameOver() && forceSpectatorOnGameOver) {
                    Bukkit.getScheduler().runTask(this, this::forceOnlinePlayersToSpectator);
                }
                return true;
            default:
                sender.sendMessage(PREFIX + ChatColor.YELLOW + "사용법: /lives [set/add/remove/reset/reload]");
                return true;
        }
    }

    private void sendStatus(CommandSender sender) {
        sender.sendMessage(PREFIX + ChatColor.WHITE + "남은 공유 목숨: " + ChatColor.GREEN + remainingLives);
        sender.sendMessage(PREFIX + ChatColor.GRAY + "사망 시 차감: " + deathCost);
    }

    private boolean requireAdmin(CommandSender sender) {
        if (sender.hasPermission(ADMIN_PERMISSION)) return true;
        sender.sendMessage(PREFIX + ChatColor.RED + "이 명령어를 사용할 권한이 없다.");
        return false;
    }

    private Integer parseAmount(String raw) {
        try {
            long value = Long.parseLong(raw);
            if (value < 0 || value > Integer.MAX_VALUE) return null;
            return (int) value;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> suggestions = new ArrayList<>(List.of("set", "add", "remove", "reset", "reload"));
            if (!sender.hasPermission(ADMIN_PERMISSION)) suggestions.clear();
            return filter(suggestions, args[0]);
        }
        if (args.length == 2 && sender.hasPermission(ADMIN_PERMISSION)) {
            String action = args[0].toLowerCase(Locale.ROOT);
            if (action.equals("set") || action.equals("add") || action.equals("remove")) {
                return filter(List.of("1", "2", "3"), args[1]);
            }
        }
        return Collections.emptyList();
    }

    private List<String> filter(List<String> options, String prefix) {
        String lowerPrefix = prefix.toLowerCase(Locale.ROOT);
        return options.stream().filter(option -> option.startsWith(lowerPrefix)).toList();
    }
}