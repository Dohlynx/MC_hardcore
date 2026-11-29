package kr.sharedlives;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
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
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class SharedLivesPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private static final String PREFIX = ChatColor.GOLD + "[공유 목숨] " + ChatColor.RESET;

    private int remainingLives;
    private int deathCost;
    private boolean forceSpectatorOnGameOver;
    private boolean autoRespawn;

    private boolean actionBarEnabled;
    private long actionBarIntervalTicks;
    private String actionBarFormat;
    private long pauseAfterBedFailureTicks;
    private BukkitTask actionBarTask;
    private final Map<UUID, BukkitTask> actionBarPauseTasks = new HashMap<>();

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

        if (isGameOver() && forceSpectatorOnGameOver) {
            Bukkit.getScheduler().runTask(this, this::forceOnlinePlayersToSpectator);
        }
        getLogger().info("공유 목숨 플러그인이 활성화되었습니다. 남은 목숨: " + remainingLives);
    }

    @Override
    public void onDisable() {
        if (actionBarTask != null) {
            actionBarTask.cancel();
            actionBarTask = null;
        }
        for (BukkitTask task : actionBarPauseTasks.values()) {
            task.cancel();
        }
        actionBarPauseTasks.clear();
    }

    private void loadSettings() {
        reloadConfig();
        getConfig().addDefault("auto-respawn", true);
        getConfig().addDefault("display.action-bar.enabled", true);
        getConfig().addDefault("display.action-bar.interval-ticks", 20);
        getConfig().addDefault("display.action-bar.pause-after-bed-failure-ticks", 100);
        getConfig().addDefault("display.action-bar.format", "&e공유 목숨: &c%lives%");
        getConfig().options().copyDefaults(true);

        int startingLives = Math.max(0, getConfig().getInt("starting-lives", 3));
        deathCost = Math.max(0, getConfig().getInt("death-cost", 1));
        forceSpectatorOnGameOver = getConfig().getBoolean("game-over.force-spectator", true);
        autoRespawn = getConfig().getBoolean("auto-respawn", true);

        actionBarEnabled = getConfig().getBoolean("display.action-bar.enabled", true);
        actionBarIntervalTicks = Math.max(10L, getConfig().getLong("display.action-bar.interval-ticks", 20L));
        pauseAfterBedFailureTicks = Math.max(0L,
                getConfig().getLong("display.action-bar.pause-after-bed-failure-ticks", 100L));

        String defaultActionBarFormat = "&e공유 목숨: &c%lives%";
        String actionBarFormatFromConfig = getConfig().getString("display.action-bar.format",
                defaultActionBarFormat);
        String previousDefaultActionBarFormat =
                "&e공유 목숨: &c%lives% &7| 사망 시 -%death-cost%";
        // 기존 버전의 기본 문구를 사용 중이었다면 새 기본 문구로 자동 변경한다.
        if (previousDefaultActionBarFormat.equals(actionBarFormatFromConfig)) {
            actionBarFormatFromConfig = defaultActionBarFormat;
            getConfig().set("display.action-bar.format", defaultActionBarFormat);
        }
        actionBarFormat = actionBarFormatFromConfig;

        if (!getConfig().contains("remaining-lives")) {
            remainingLives = startingLives;
        } else {
            remainingLives = Math.max(0, getConfig().getInt("remaining-lives", startingLives));
        }
        saveLives();
        saveConfig();
        restartActionBarTask();
    }

    private void restartActionBarTask() {
        if (actionBarTask != null) {
            actionBarTask.cancel();
            actionBarTask = null;
        }
        if (!actionBarEnabled) return;

        actionBarTask = Bukkit.getScheduler().runTaskTimer(
                this, this::updateActionBar, 0L, actionBarIntervalTicks
        );
    }

    private void updateActionBar() {
        String message = actionBarFormat
                .replace("%lives%", Integer.toString(remainingLives))
                .replace("%death-cost%", Integer.toString(deathCost));
        message = ChatColor.translateAlternateColorCodes('&', message);

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.isDead() && !actionBarPauseTasks.containsKey(player.getUniqueId())) {
                player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(message));
            }
        }
    }

    @EventHandler
    public void onBedEnter(PlayerBedEnterEvent event) {
        // 침대 진입에 실패하면 바닐라가 표시하는 안내 문구가 끝날 때까지
        // 공유 목숨 액션바를 일시 중지한다.
        if (event.getBedEnterResult() == PlayerBedEnterEvent.BedEnterResult.OK && !event.isCancelled()) {
            return;
        }
        if (pauseAfterBedFailureTicks <= 0) return;

        UUID playerId = event.getPlayer().getUniqueId();
        BukkitTask previousTask = actionBarPauseTasks.remove(playerId);
        if (previousTask != null) {
            previousTask.cancel();
        }

        BukkitTask resumeTask = Bukkit.getScheduler().runTaskLater(this, () -> {
            actionBarPauseTasks.remove(playerId);
            Player player = Bukkit.getPlayer(playerId);
            if (player != null && player.isOnline() && !player.isDead() && actionBarEnabled) {
                String message = actionBarFormat
                        .replace("%lives%", Integer.toString(remainingLives))
                        .replace("%death-cost%", Integer.toString(deathCost));
                message = ChatColor.translateAlternateColorCodes('&', message);
                player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(message));
            }
        }, pauseAfterBedFailureTicks);
        actionBarPauseTasks.put(playerId, resumeTask);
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
            if (player.getGameMode() != GameMode.SPECTATOR) {
                player.setGameMode(GameMode.SPECTATOR);
            }
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (isGameOver()) return;

        int before = remainingLives;
        if (deathCost > 0) {
            setLives((int) Math.max(0L, (long) remainingLives - deathCost));
            Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW + player.getName()
                    + " 님이 사망했다. " + ChatColor.WHITE + before + " → " + remainingLives + "개 남았다.");
        } else {
            Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW + player.getName()
                    + " 님이 사망했다. 목숨 차감 설정이 0이므로 공유 목숨은 유지된다.");
        }

        if (isGameOver() || !autoRespawn) return;
        Bukkit.getScheduler().runTaskLater(this, () -> respawnWithSharedLives(player), 1L);
    }

    private void respawnWithSharedLives(Player player) {
        if (!player.isOnline() || !player.isDead() || isGameOver()) return;

        try {
            player.spigot().respawn();
            Bukkit.getScheduler().runTask(this, () -> {
                if (!player.isOnline() || isGameOver()) return;

                if (player.getGameMode() != GameMode.SURVIVAL) {
                    player.setGameMode(GameMode.SURVIVAL);
                }
                player.sendMessage(PREFIX + ChatColor.GREEN
                        + "공유 목숨이 남아 있어 자동으로 부활했다. 남은 목숨: " + remainingLives);
            });
        } catch (RuntimeException exception) {
            getLogger().severe("플레이어 " + player.getName() + " 자동 부활 처리에 실패했다: "
                    + exception.getMessage());
        }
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
            event.getPlayer().sendMessage(PREFIX + ChatColor.RED
                    + "공유 목숨이 모두 소진되어 관전 모드만 사용할 수 있다.");
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendStatus(sender);
            return true;
        }

        String action = args[0].toLowerCase(Locale.ROOT);
        String actor = sender instanceof Player ? sender.getName() : "서버";

        switch (action) {
            case "set":
            case "add":
            case "remove": {
                if (args.length != 2) {
                    sender.sendMessage(PREFIX + ChatColor.YELLOW + "사용법: /lives " + action + " <숫자>");
                    return true;
                }
                Integer amount = parseAmount(args[1]);
                if (amount == null || ((action.equals("add") || action.equals("remove")) && amount == 0)) {
                    sender.sendMessage(PREFIX + ChatColor.RED
                            + "0 이상의 정수를 입력해야 한다. add/remove는 1 이상이어야 한다.");
                    return true;
                }

                int oldAmount = remainingLives;
                if (action.equals("set")) {
                    setLives(amount);
                    Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW + actor
                            + "님이 공유 목숨을 " + remainingLives + "개로 설정했다. ("
                            + oldAmount + " → " + remainingLives + ")");
                } else if (action.equals("add")) {
                    setLives((int) Math.min(Integer.MAX_VALUE, (long) remainingLives + amount));
                    Bukkit.broadcastMessage(PREFIX + ChatColor.GREEN + actor
                            + "님이 공유 목숨을 " + amount + "개 추가했다. ("
                            + oldAmount + " → " + remainingLives + ")");
                } else {
                    setLives((int) Math.max(0L, (long) remainingLives - amount));
                    Bukkit.broadcastMessage(PREFIX + ChatColor.RED + actor
                            + "님이 공유 목숨을 " + amount + "개 차감했다. ("
                            + oldAmount + " → " + remainingLives + ")");
                }
                return true;
            }
            case "reset": {
                int oldAmount = remainingLives;
                int startingLives = Math.max(0, getConfig().getInt("starting-lives", 3));
                setLives(startingLives);
                Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW + actor
                        + "님이 공유 목숨을 초기화했다. (" + oldAmount + " → " + remainingLives + ")");
                return true;
            }
            case "reload": {
                int oldAmount = remainingLives;
                loadSettings();
                Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW + actor
                        + "님이 공유 목숨 설정을 다시 불러왔다. 현재 목숨: " + oldAmount + " → " + remainingLives);
                if (isGameOver() && forceSpectatorOnGameOver) {
                    Bukkit.getScheduler().runTask(this, this::forceOnlinePlayersToSpectator);
                }
                return true;
            }
            default:
                sender.sendMessage(PREFIX + ChatColor.YELLOW
                        + "사용법: /lives [set/add/remove/reset/reload]");
                return true;
        }
    }

    private void sendStatus(CommandSender sender) {
        sender.sendMessage(PREFIX + ChatColor.WHITE + "남은 공유 목숨: " + ChatColor.GREEN + remainingLives);
        sender.sendMessage(PREFIX + ChatColor.GRAY + "사망 시 차감: " + deathCost);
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
            return filter(List.of("set", "add", "remove", "reset", "reload"), args[0]);
        }
        if (args.length == 2) {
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