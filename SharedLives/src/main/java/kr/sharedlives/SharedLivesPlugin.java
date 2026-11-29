package kr.sharedlives;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerActionBar;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSystemChatMessage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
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
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public final class SharedLivesPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private static final String PREFIX = ChatColor.GOLD + "[공유 목숨] " + ChatColor.RESET;

    private int remainingLives;
    private int deathCost;
    private boolean forceSpectatorOnGameOver;

    private boolean actionBarEnabled;
    private long actionBarIntervalTicks;
    private String actionBarFormat;
    private volatile long actionBarQuietPeriodNanos;
    private BukkitTask actionBarTask;
    private PacketListenerAbstract actionBarPacketListener;
    private final Map<UUID, Long> actionBarQuietUntilNanos = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> deathCountdownTasks = new ConcurrentHashMap<>();
    private final Set<UUID> gameOverSpectators = ConcurrentHashMap.newKeySet();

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

        registerActionBarPacketListener();

        if (isGameOver() && forceSpectatorOnGameOver) {
            Bukkit.getScheduler().runTask(this, this::forceOnlinePlayersToSpectator);
        } else if (!gameOverSpectators.isEmpty()) {
            Bukkit.getScheduler().runTask(this, this::startGameOverRecoveryCountdowns);
        }
        getLogger().info("공유 목숨 플러그인이 활성화되었습니다. 남은 목숨: " + remainingLives);
    }

    @Override
    public void onDisable() {
        cancelAllDeathCountdowns();
        if (actionBarTask != null) {
            actionBarTask.cancel();
            actionBarTask = null;
        }
        if (actionBarPacketListener != null) {
            PacketEvents.getAPI().getEventManager().unregisterListener(actionBarPacketListener);
            actionBarPacketListener = null;
        }
        actionBarQuietUntilNanos.clear();
    }

    private void loadSettings() {
        reloadConfig();
        // 이전 버전의 자동 부활 설정은 더 이상 사용하지 않는다.
        getConfig().set("auto-respawn", null);
        getConfig().addDefault("display.action-bar.enabled", true);
        getConfig().addDefault("display.action-bar.interval-ticks", 2);
        getConfig().addDefault("display.action-bar.quiet-period-ticks", 100);
        getConfig().addDefault("display.action-bar.format", "&e공유 목숨: &c%lives%");
        getConfig().options().copyDefaults(true);

        gameOverSpectators.clear();
        for (String rawId : getConfig().getStringList("game-over.spectators")) {
            try {
                gameOverSpectators.add(UUID.fromString(rawId));
            } catch (IllegalArgumentException exception) {
                getLogger().warning("config.yml의 game-over.spectators에 잘못된 UUID가 있습니다: " + rawId);
            }
        }

        int startingLives = Math.max(0, getConfig().getInt("starting-lives", 3));
        deathCost = Math.max(0, getConfig().getInt("death-cost", 1));
        forceSpectatorOnGameOver = getConfig().getBoolean("game-over.force-spectator", true);

        actionBarEnabled = getConfig().getBoolean("display.action-bar.enabled", true);
        long configuredIntervalTicks = getConfig().getLong("display.action-bar.interval-ticks", 2L);
        // 이전 기본값 20틱(1초)을 사용 중인 설정은 새 기본값 2틱(0.1초)으로 전환한다.
        if (configuredIntervalTicks == 20L) {
            configuredIntervalTicks = 2L;
            getConfig().set("display.action-bar.interval-ticks", configuredIntervalTicks);
        }
        actionBarIntervalTicks = Math.max(1L, configuredIntervalTicks);
        long quietPeriodTicks = Math.max(0L,
                getConfig().getLong("display.action-bar.quiet-period-ticks", 100L));
        actionBarQuietPeriodNanos = TimeUnit.MILLISECONDS.toNanos(quietPeriodTicks * 50L);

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

    private void registerActionBarPacketListener() {
        actionBarPacketListener = new PacketListenerAbstract(PacketListenerPriority.MONITOR) {
            @Override
            public void onPacketSend(PacketSendEvent event) {
                if (event.isCancelled()) {
                    return;
                }

                boolean isActionBar = event.getPacketType() == PacketType.Play.Server.ACTION_BAR;

                // Minecraft 1.19+에서는 액션바가 SYSTEM_CHAT_MESSAGE의 overlay=true로도 전송된다.
                // 일반 채팅(overlay=false)은 무시한다.
                if (!isActionBar && event.getPacketType() == PacketType.Play.Server.SYSTEM_CHAT_MESSAGE) {
                    WrapperPlayServerSystemChatMessage systemChat =
                            new WrapperPlayServerSystemChatMessage(event);
                    isActionBar = systemChat.isOverlay();
                }

                if (!isActionBar) {
                    return;
                }

                Object packetPlayer = event.getPlayer();
                if (!(packetPlayer instanceof Player player)) {
                    return;
                }

                // 원본 액션바 패킷은 취소하거나 수정하지 않는다.
                // 두 전송 방식을 모두 감지하고 마지막 원본 메시지 시점부터 대기 시간을 다시 시작한다.
                long quietUntil = System.nanoTime() + actionBarQuietPeriodNanos;
                actionBarQuietUntilNanos.put(player.getUniqueId(), quietUntil);
            }
        };

        PacketEvents.getAPI().getEventManager().registerListener(actionBarPacketListener);
    }

    private void updateActionBar() {
        String message = actionBarFormat
                .replace("%lives%", Integer.toString(remainingLives))
                .replace("%death-cost%", Integer.toString(deathCost));

        long now = System.nanoTime();
        Component actionBarComponent = parseLegacyActionBar(message);

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.isDead()) {
                continue;
            }

            UUID playerId = player.getUniqueId();
            Long quietUntil = actionBarQuietUntilNanos.get(playerId);
            if (quietUntil != null) {
                if (now < quietUntil) {
                    continue;
                }
                actionBarQuietUntilNanos.remove(playerId, quietUntil);
            }

            // 자체 액션바는 PacketEvents 리스너를 우회해 보내므로
            // 자기 자신을 원본 메시지로 감지해 대기 시간이 계속 초기화되지 않는다.
            PacketEvents.getAPI().getPlayerManager().sendPacketSilently(
                    player, new WrapperPlayServerActionBar(actionBarComponent)
            );
        }
    }

    private Component parseLegacyActionBar(String text) {
        Component result = Component.empty();
        StringBuilder segment = new StringBuilder();
        NamedTextColor color = NamedTextColor.WHITE;
        EnumSet<TextDecoration> decorations = EnumSet.noneOf(TextDecoration.class);

        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (current != '&' || i + 1 >= text.length()) {
                segment.append(current);
                continue;
            }

            char code = Character.toLowerCase(text.charAt(i + 1));
            NamedTextColor nextColor = legacyColor(code);
            boolean formattingCode = nextColor != null || "klmnor".indexOf(code) >= 0;
            if (!formattingCode) {
                segment.append(current);
                continue;
            }

            result = appendActionBarSegment(result, segment, color, decorations);
            segment.setLength(0);

            if (nextColor != null) {
                color = nextColor;
                decorations.clear();
            } else {
                switch (code) {
                    case 'k' -> decorations.add(TextDecoration.OBFUSCATED);
                    case 'l' -> decorations.add(TextDecoration.BOLD);
                    case 'm' -> decorations.add(TextDecoration.STRIKETHROUGH);
                    case 'n' -> decorations.add(TextDecoration.UNDERLINED);
                    case 'o' -> decorations.add(TextDecoration.ITALIC);
                    case 'r' -> {
                        color = NamedTextColor.WHITE;
                        decorations.clear();
                    }
                    default -> { }
                }
            }
            i++;
        }

        return appendActionBarSegment(result, segment, color, decorations);
    }

    private Component appendActionBarSegment(
            Component result,
            StringBuilder segment,
            NamedTextColor color,
            EnumSet<TextDecoration> decorations
    ) {
        if (segment.isEmpty()) {
            return result;
        }

        Component part = Component.text(segment.toString()).color(color);
        for (TextDecoration decoration : decorations) {
            part = part.decorate(decoration);
        }
        return result.append(part);
    }

    private NamedTextColor legacyColor(char code) {
        return switch (code) {
            case '0' -> NamedTextColor.BLACK;
            case '1' -> NamedTextColor.DARK_BLUE;
            case '2' -> NamedTextColor.DARK_GREEN;
            case '3' -> NamedTextColor.DARK_AQUA;
            case '4' -> NamedTextColor.DARK_RED;
            case '5' -> NamedTextColor.DARK_PURPLE;
            case '6' -> NamedTextColor.GOLD;
            case '7' -> NamedTextColor.GRAY;
            case '8' -> NamedTextColor.DARK_GRAY;
            case '9' -> NamedTextColor.BLUE;
            case 'a' -> NamedTextColor.GREEN;
            case 'b' -> NamedTextColor.AQUA;
            case 'c' -> NamedTextColor.RED;
            case 'd' -> NamedTextColor.LIGHT_PURPLE;
            case 'e' -> NamedTextColor.YELLOW;
            case 'f' -> NamedTextColor.WHITE;
            default -> null;
        };
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        actionBarQuietUntilNanos.remove(playerId);
        cancelDeathCountdown(playerId);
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
            cancelAllDeathCountdowns();
            Bukkit.broadcastMessage(PREFIX + ChatColor.RED + "공유 목숨을 모두 사용했습니다. 게임이 종료됐습니다.");
            if (forceSpectatorOnGameOver) {
                Bukkit.getScheduler().runTask(this, this::forceOnlinePlayersToSpectator);
            }
        } else if (previous == 0 && remainingLives > 0 && !gameOverSpectators.isEmpty()) {
            Bukkit.getScheduler().runTask(this, this::startGameOverRecoveryCountdowns);
        }
    }

    private boolean isGameOver() {
        return remainingLives <= 0;
    }

    private void forceOnlinePlayersToSpectator() {
        if (!isGameOver() || !forceSpectatorOnGameOver) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            gameOverSpectators.add(player.getUniqueId());
            if (player.getGameMode() != GameMode.SPECTATOR) {
                player.setGameMode(GameMode.SPECTATOR);
            }
        }
        saveGameOverSpectators();
    }

    private void saveGameOverSpectators() {
        List<String> ids = gameOverSpectators.stream()
                .map(UUID::toString)
                .sorted()
                .toList();
        getConfig().set("game-over.spectators", ids.isEmpty() ? null : ids);
        saveConfig();
    }

    private void startGameOverRecoveryCountdowns() {
        if (isGameOver()) return;
        for (UUID playerId : new ArrayList<>(gameOverSpectators)) {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null && player.isOnline() && !deathCountdownTasks.containsKey(playerId)) {
                startDeathCountdown(player);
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
                    + "님이 사망했습니다. " + ChatColor.WHITE + before + " → " + remainingLives + "개 남았습니다.");
        } else {
            Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW + player.getName()
                    + "님이 사망했습니다. 목숨 차감 설정이 0이므로 공유 목숨은 유지됩니다.");
        }

        // 목숨이 남아 있으면 사망한 플레이어에게만 3초 카운트다운을 보낸다.
        // 하드코어 사망 화면은 유지하고, 카운트다운이 끝나면 서버에서 부활시킨다.
        if (!isGameOver()) {
            startDeathCountdown(player);
        }
    }

    private void startDeathCountdown(Player player) {
        UUID playerId = player.getUniqueId();
        cancelDeathCountdown(playerId);

        final int[] secondsRemaining = {3};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (!player.isOnline() || isGameOver()) {
                cancelDeathCountdown(playerId);
                return;
            }

            if (secondsRemaining[0] > 0) {
                player.sendMessage(PREFIX + ChatColor.YELLOW
                        + secondsRemaining[0] + "초 후 부활합니다.");
                secondsRemaining[0]--;
                return;
            }

            cancelDeathCountdown(playerId);
            completeRevival(player);
        }, 0L, 20L);

        deathCountdownTasks.put(playerId, task);
    }

    private void completeRevival(Player player) {
        if (!player.isOnline() || isGameOver()) return;

        try {
            // 아직 하드코어 사망 화면에 있으면 먼저 서버 측 부활을 실행한다.
            if (player.isDead()) {
                player.spigot().respawn();
            }
            Bukkit.getScheduler().runTask(this, () -> finishRevival(player, 0));
        } catch (RuntimeException exception) {
            getLogger().severe("플레이어 " + player.getName() + " 부활 처리에 실패했습니다: "
                    + exception.getMessage());
        }
    }

    private void finishRevival(Player player, int retryCount) {
        if (!player.isOnline() || isGameOver()) return;

        if (player.isDead()) {
            if (retryCount < 3) {
                Bukkit.getScheduler().runTaskLater(this,
                        () -> finishRevival(player, retryCount + 1), 1L);
            } else {
                getLogger().warning("플레이어 " + player.getName() + "의 부활 상태가 정상적으로 완료되지 않았습니다.");
            }
            return;
        }

        Location target = player.getRespawnLocation();
        if (target == null || target.getWorld() == null) {
            if (Bukkit.getWorlds().isEmpty()) {
                getLogger().severe("부활할 기본 월드를 찾을 수 없습니다.");
                return;
            }
            target = Bukkit.getWorlds().getFirst().getSpawnLocation();
        }

        if (!player.teleport(target.clone())) {
            getLogger().warning("플레이어 " + player.getName() + "을(를) 부활 지점으로 이동하지 못했습니다.");
            return;
        }

        if (player.getGameMode() != GameMode.SURVIVAL) {
            player.setGameMode(GameMode.SURVIVAL);
        }

        if (gameOverSpectators.remove(player.getUniqueId())) {
            saveGameOverSpectators();
        }
    }

    private void cancelDeathCountdown(UUID playerId) {
        BukkitTask task = deathCountdownTasks.remove(playerId);
        if (task != null) {
            task.cancel();
        }
    }

    private void cancelAllDeathCountdowns() {
        for (BukkitTask task : deathCountdownTasks.values()) {
            task.cancel();
        }
        deathCountdownTasks.clear();
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();

        if (isGameOver() && forceSpectatorOnGameOver) {
            Bukkit.getScheduler().runTask(this, () -> {
                if (!player.isOnline() || !isGameOver()) return;
                gameOverSpectators.add(playerId);
                if (player.getGameMode() != GameMode.SPECTATOR) {
                    player.setGameMode(GameMode.SPECTATOR);
                }
                saveGameOverSpectators();
            });
        } else if (gameOverSpectators.contains(playerId)) {
            Bukkit.getScheduler().runTask(this, () -> {
                if (player.isOnline() && !isGameOver() && gameOverSpectators.contains(playerId)) {
                    startDeathCountdown(player);
                }
            });
        }
    }

    @EventHandler
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        if (isGameOver() && forceSpectatorOnGameOver && event.getNewGameMode() != GameMode.SPECTATOR) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(PREFIX + ChatColor.RED
                    + "공유 목숨이 모두 소진되어 관전 모드만 사용할 수 있습니다.");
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
            case "remove": {
                if (args.length != 2) {
                    sender.sendMessage(PREFIX + ChatColor.YELLOW + "사용법: /lives " + action + " <숫자>");
                    return true;
                }
                Integer amount = parseAmount(args[1]);
                if (amount == null || ((action.equals("add") || action.equals("remove")) && amount == 0)) {
                    sender.sendMessage(PREFIX + ChatColor.RED
                            + "0 이상의 정수를 입력해야 합니다. add/remove는 1 이상이어야 합니다.");
                    return true;
                }

                int oldAmount = remainingLives;
                if (action.equals("set")) {
                    setLives(amount);
                    Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW
                            + "공유 목숨이 " + remainingLives + "개로 설정됐습니다. ("
                            + oldAmount + " → " + remainingLives + ")");
                } else if (action.equals("add")) {
                    setLives((int) Math.min(Integer.MAX_VALUE, (long) remainingLives + amount));
                    Bukkit.broadcastMessage(PREFIX + ChatColor.GREEN
                            + "공유 목숨 " + amount + "개가 추가됐습니다. ("
                            + oldAmount + " → " + remainingLives + ")");
                } else {
                    setLives((int) Math.max(0L, (long) remainingLives - amount));
                    Bukkit.broadcastMessage(PREFIX + ChatColor.RED
                            + "공유 목숨 " + amount + "개가 차감됐습니다. ("
                            + oldAmount + " → " + remainingLives + ")");
                }
                return true;
            }
            case "reset": {
                int oldAmount = remainingLives;
                int startingLives = Math.max(0, getConfig().getInt("starting-lives", 3));
                setLives(startingLives);
                Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW
                        + "공유 목숨이 초기화됐습니다. (" + oldAmount + " → " + remainingLives + ")");
                return true;
            }
            case "reload": {
                int oldAmount = remainingLives;
                loadSettings();
                Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW
                        + "공유 목숨 설정이 다시 불러와졌습니다. 현재 목숨: "
                        + oldAmount + " → " + remainingLives + "개입니다.");
                if (isGameOver() && forceSpectatorOnGameOver) {
                    Bukkit.getScheduler().runTask(this, this::forceOnlinePlayersToSpectator);
                } else if (!gameOverSpectators.isEmpty()) {
                    Bukkit.getScheduler().runTask(this, this::startGameOverRecoveryCountdowns);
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
        sender.sendMessage(PREFIX + ChatColor.WHITE + "남은 공유 목숨: " + ChatColor.GREEN + remainingLives + "개");
        sender.sendMessage(PREFIX + ChatColor.GRAY + "사망 시 차감: " + deathCost + "개");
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