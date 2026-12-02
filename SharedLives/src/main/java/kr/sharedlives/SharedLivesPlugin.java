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
import org.bukkit.GameRule;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ThreadLocalRandom;

public final class SharedLivesPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private static final String PREFIX = ChatColor.GOLD + "[공유 목숨] " + ChatColor.RESET;

    private NamespacedKey returnCompassItemKey;
    private NamespacedKey lifeCrystalItemKey;
    private NamespacedKey lastDeathWorldKey;
    private NamespacedKey lastDeathXKey;
    private NamespacedKey lastDeathYKey;
    private NamespacedKey lastDeathZKey;
    private NamespacedKey lastDeathYawKey;
    private NamespacedKey lastDeathPitchKey;
    private List<NamespacedKey> customRecipeKeys = Collections.emptyList();

    private static final class SavedPosition {
        private final String worldName;
        private final double x, y, z;
        private final float yaw, pitch;

        private SavedPosition(String worldName, double x, double y, double z, float yaw, float pitch) {
            this.worldName = worldName;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
        }

        private static SavedPosition from(Location location) {
            if (location == null || location.getWorld() == null) return null;
            return new SavedPosition(location.getWorld().getName(), location.getX(), location.getY(),
                    location.getZ(), location.getYaw(), location.getPitch());
        }

        private Location resolve() {
            World world = Bukkit.getWorld(worldName);
            return world == null ? null : new Location(world, x, y, z, yaw, pitch);
        }
    }

    private static final class RevivalEntry {
        private boolean funded;
        private boolean forcedAlive;
        private SavedPosition position;
        private GameMode returnGameMode;

        private RevivalEntry(boolean funded, SavedPosition position) {
            this(funded, position, false, null);
        }

        private RevivalEntry(boolean funded, SavedPosition position, boolean forcedAlive) {
            this(funded, position, forcedAlive, GameMode.SURVIVAL);
        }

        private RevivalEntry(
                boolean funded, SavedPosition position, boolean forcedAlive, GameMode returnGameMode
        ) {
            this.funded = funded;
            this.position = position;
            this.forcedAlive = forcedAlive;
            this.returnGameMode = returnGameMode;
        }
    }

    private int remainingLives;
    private int deathCost;
    private boolean forceAllSpectatorsOnGameOver;
    private boolean gameOverTriggered;
    private boolean immediateRespawnEnabled;
    private final Map<UUID, Boolean> previousImmediateRespawnRules = new HashMap<>();

    private boolean actionBarEnabled;
    private long actionBarIntervalTicks;
    private String actionBarFormat;
    private String cachedActionBarMessage;
    private Component cachedActionBarComponent;
    private volatile long actionBarQuietPeriodNanos;
    private BukkitTask actionBarTask;
    private PacketListenerAbstract actionBarPacketListener;
    private final ActionBarQuietPeriod actionBarQuietPeriod = new ActionBarQuietPeriod();
    private final CustomItemUseGate customItemUseGate = new CustomItemUseGate();
    // Bukkit 이벤트와 스케줄러에서만 접근하므로 메인 스레드 전용 Map을 사용한다.
    private final Map<UUID, BukkitTask> deathCountdownTasks = new HashMap<>();
    private final Map<UUID, BukkitTask> preparationTasks = new HashMap<>();
    private BukkitTask pendingSaveTask;
    private boolean pendingSaveDirty;
    private final Set<UUID> preparingPendingPlayers = new HashSet<>();
    private final Set<UUID> completingRevivals = new HashSet<>();
    private final Set<UUID> waitingForRevivalWorld = new HashSet<>();
    // LinkedHashMap preserves death order for FIFO revival allocation.
    private final LinkedHashMap<UUID, RevivalEntry> pendingRevivals = new LinkedHashMap<>();
    private final Map<UUID, Integer> pendingReturnCompassCounts = new HashMap<>();


    private void initializeCustomItemKeys() {
        returnCompassItemKey = new NamespacedKey(this, "return_compass_item");
        lifeCrystalItemKey = new NamespacedKey(this, "life_crystal_item");
        lastDeathWorldKey = new NamespacedKey(this, "last_death_world");
        lastDeathXKey = new NamespacedKey(this, "last_death_x");
        lastDeathYKey = new NamespacedKey(this, "last_death_y");
        lastDeathZKey = new NamespacedKey(this, "last_death_z");
        lastDeathYawKey = new NamespacedKey(this, "last_death_yaw");
        lastDeathPitchKey = new NamespacedKey(this, "last_death_pitch");
    }

    private void registerCustomRecipes() {
        NamespacedKey returnCompassRecipeKey = new NamespacedKey(this, "return_compass_pearls_top");
        NamespacedKey lifeCrystalRecipeKey = new NamespacedKey(this, "life_crystal");
        customRecipeKeys = List.of(returnCompassRecipeKey, lifeCrystalRecipeKey);

        // 이전 버전의 고정 배치 레시피가 플러그인 리로드 뒤 남지 않도록 제거한다.
        for (NamespacedKey legacyKey : removedReturnCompassRecipeKeys()) {
            Bukkit.removeRecipe(legacyKey);
        }
        for (NamespacedKey key : customRecipeKeys) {
            Bukkit.removeRecipe(key);
        }

        // ShapelessRecipe는 재료의 순서와 3x3 제작대 내 위치를 구분하지 않는다.
        ShapelessRecipe returnCompassRecipe = new ShapelessRecipe(
                returnCompassRecipeKey, createReturnCompassItem(1)
        );
        for (Material ingredient : CustomRecipeLayouts.RETURN_COMPASS_INGREDIENTS) {
            returnCompassRecipe.addIngredient(ingredient);
        }
        Bukkit.addRecipe(returnCompassRecipe);

        ShapedRecipe lifeCrystalRecipe = new ShapedRecipe(
                lifeCrystalRecipeKey, createLifeCrystalItem(1)
        );
        lifeCrystalRecipe.shape(CustomRecipeLayouts.LIFE_CRYSTAL_PATTERN.toArray(String[]::new));
        lifeCrystalRecipe.setIngredient('D', Material.DIAMOND);
        lifeCrystalRecipe.setIngredient('G', CustomRecipeLayouts.LIFE_CRYSTAL_CENTER_INGREDIENT);
        Bukkit.addRecipe(lifeCrystalRecipe);
    }

    private void removeCustomRecipes() {
        for (NamespacedKey key : customRecipeKeys) {
            Bukkit.removeRecipe(key);
        }
    }

    private List<NamespacedKey> removedReturnCompassRecipeKeys() {
        return List.of(
                new NamespacedKey(this, "return_compass_pearls_bottom"),
                new NamespacedKey(this, "return_compass_pearls_left"),
                new NamespacedKey(this, "return_compass_pearls_right")
        );
    }

    private void discoverCustomRecipes(Player player) {
        // 구버전 recipe book에 남아 있을 수 있는 고정 배치 레시피를 지우고 새 무형식 레시피를 등록한다.
        for (NamespacedKey legacyKey : removedReturnCompassRecipeKeys()) {
            player.undiscoverRecipe(legacyKey);
        }
        player.discoverRecipe(customRecipeKeys.getFirst());
        player.discoverRecipe(customRecipeKeys.getLast());
    }

    private ItemStack createReturnCompassItem(int amount) {
        ItemStack item = new ItemStack(Material.RECOVERY_COMPASS, amount);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.AQUA + "귀환 나침반");
        meta.setLore(List.of(ChatColor.GRAY + "마지막 사망 위치로 귀환합니다."));
        // 제작자 UUID는 저장하지 않는다. 아이템을 전달받은 플레이어도 자신의 사망 위치를 기준으로 사용할 수 있다.
        meta.getPersistentDataContainer().set(returnCompassItemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createLifeCrystalItem(int amount) {
        ItemStack item = new ItemStack(CustomRecipeLayouts.LIFE_CRYSTAL_RESULT_TYPE, amount);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.LIGHT_PURPLE + "생명의 결정");
        meta.setLore(List.of(ChatColor.GRAY + "사용하면 공유 목숨이 1개 추가됩니다."));
        meta.getPersistentDataContainer().set(lifeCrystalItemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private boolean hasCustomItemMarker(ItemStack item, Material expectedType, NamespacedKey markerKey) {
        if (item == null || item.getType() != expectedType) return false;

        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;

        Byte marker = meta.getPersistentDataContainer().get(markerKey, PersistentDataType.BYTE);
        return CustomItemMarker.isMarked(marker);
    }

    private boolean isReturnCompassItem(ItemStack item) {
        return hasCustomItemMarker(item, Material.RECOVERY_COMPASS, returnCompassItemKey);
    }

    private boolean isLifeCrystalItem(ItemStack item) {
        return hasCustomItemMarker(item, CustomRecipeLayouts.LIFE_CRYSTAL_RESULT_TYPE, lifeCrystalItemKey)
                // v1.2.2에서 제작된 황금 사과형 생명의 결정도 계속 사용할 수 있게 호환한다.
                || hasCustomItemMarker(item, CustomRecipeLayouts.LIFE_CRYSTAL_CENTER_INGREDIENT, lifeCrystalItemKey);
    }

    private ItemStack getItemInHand(Player player, EquipmentSlot hand) {
        return hand == EquipmentSlot.OFF_HAND
                ? player.getInventory().getItemInOffHand()
                : player.getInventory().getItemInMainHand();
    }

    private void consumeOneFromHand(Player player, EquipmentSlot hand) {
        ItemStack held = getItemInHand(player, hand);
        if (held == null || held.getType().isAir()) return;

        if (held.getAmount() <= 1) {
            if (hand == EquipmentSlot.OFF_HAND) {
                player.getInventory().setItemInOffHand(null);
            } else {
                player.getInventory().setItemInMainHand(null);
            }
            return;
        }

        held.setAmount(held.getAmount() - 1);
        if (hand == EquipmentSlot.OFF_HAND) {
            player.getInventory().setItemInOffHand(held);
        } else {
            player.getInventory().setItemInMainHand(held);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onCustomItemUse(PlayerInteractEvent event) {
        // RIGHT_CLICK_AIR는 바닐라가 할 동작이 없다는 이유로 블록 상호작용만 DENY가 될 수 있다.
        // ignoreCancelled=true 대신 아이템 사용 자체가 명시적으로 거부됐는지만 확인한다.
        if (!CustomItemUsePolicy.shouldHandle(event.getAction(), event.useItemInHand())) {
            return;
        }
        EquipmentSlot hand = event.getHand();
        if (hand == null) return;

        Player player = event.getPlayer();
        ItemStack held = getItemInHand(player, hand);
        boolean returnCompass = isReturnCompassItem(held);
        boolean lifeCrystal = isLifeCrystalItem(held);
        if (!returnCompass && !lifeCrystal) return;

        // 바닐라가 사용 결과가 없다고 미리 취소한 이벤트도 커스텀 아이템은 직접 처리한다.
        // 이 취소를 무시하면 황금 사과형 구버전 생명의 결정이 음식으로 소비될 수 있다.
        event.setCancelled(true);

        UUID playerId = player.getUniqueId();
        // PlayerInteractEvent는 메인 손과 보조 손으로 각각 발생할 수 있다.
        // 첫 번째 커스텀 아이템 사용을 해당 틱에 표시해 두 번째 손의 중복 사용을 막는다.
        CustomItemUseGate.Token useToken = customItemUseGate.acquire(playerId);
        if (useToken == null) {
            return;
        }
        // 로그아웃 후 즉시 재접속한 경우 이전 세션의 지연 작업이 새 사용 잠금을 해제하지 못하게 토큰을 비교한다.
        Bukkit.getScheduler().runTaskLater(this,
                () -> customItemUseGate.release(playerId, useToken), 1L);

        if (returnCompass) {
            useReturnCompass(player, hand);
        } else {
            useLifeCrystal(player, hand);
        }
    }

    private void useReturnCompass(Player player, EquipmentSlot hand) {
        UUID playerId = player.getUniqueId();
        if (pendingRevivals.containsKey(playerId)) {
            player.sendMessage(PREFIX + ChatColor.RED + "부활 절차가 끝난 뒤 사용할 수 있습니다.");
            return;
        }

        // 목적지는 아이템 제작자가 아니라 실제 우클릭한 플레이어의 개인 데이터에서 읽는다.
        Location destination = getLastDeathLocation(player);
        if (destination == null) {
            player.sendMessage(PREFIX + ChatColor.RED
                    + "마지막 사망 위치가 없거나 해당 월드가 로드되지 않았습니다.");
            return;
        }

        if (!player.teleport(destination)) {
            player.sendMessage(PREFIX + ChatColor.RED + "마지막 사망 위치로 이동하지 못했습니다. 아이템은 소모되지 않았습니다.");
            return;
        }

        consumeOneFromHand(player, hand);
        player.sendMessage(PREFIX + ChatColor.GREEN + "마지막 사망 위치로 이동했습니다.");
    }

    private void useLifeCrystal(Player player, EquipmentSlot hand) {
        if (remainingLives == Integer.MAX_VALUE) {
            player.sendMessage(PREFIX + ChatColor.RED + "공유 목숨이 최대 수에 도달해 사용할 수 없습니다.");
            return;
        }

        int previousLives = remainingLives;
        int funded = setLives(previousLives + 1);
        String detail = funded > 0
                ? " 부활 대기자 " + funded + "명에게 부활권을 배정했습니다. 남은 공유 목숨: "
                        + remainingLives + "개."
                : " (" + previousLives + " → " + remainingLives + ")";
        Bukkit.broadcastMessage(PREFIX + ChatColor.GREEN + "생명의 결정이 사용되어 공유 목숨 1개가 추가됐습니다."
                + detail);
        consumeOneFromHand(player, hand);
    }

    private void saveLastDeathLocation(Player player) {
        Location location = player.getLocation();
        if (location.getWorld() == null) return;

        PersistentDataContainer data = player.getPersistentDataContainer();
        data.set(lastDeathWorldKey, PersistentDataType.STRING, location.getWorld().getUID().toString());
        data.set(lastDeathXKey, PersistentDataType.DOUBLE, location.getX());
        data.set(lastDeathYKey, PersistentDataType.DOUBLE, location.getY());
        data.set(lastDeathZKey, PersistentDataType.DOUBLE, location.getZ());
        data.set(lastDeathYawKey, PersistentDataType.FLOAT, location.getYaw());
        data.set(lastDeathPitchKey, PersistentDataType.FLOAT, location.getPitch());
    }

    private Location getLastDeathLocation(Player player) {
        PersistentDataContainer data = player.getPersistentDataContainer();
        String rawWorldId = data.get(lastDeathWorldKey, PersistentDataType.STRING);
        if (rawWorldId == null) return null;

        UUID worldId;
        try {
            worldId = UUID.fromString(rawWorldId);
        } catch (IllegalArgumentException exception) {
            return null;
        }

        World world = Bukkit.getWorld(worldId);
        Double x = data.get(lastDeathXKey, PersistentDataType.DOUBLE);
        Double y = data.get(lastDeathYKey, PersistentDataType.DOUBLE);
        Double z = data.get(lastDeathZKey, PersistentDataType.DOUBLE);
        Float yaw = data.get(lastDeathYawKey, PersistentDataType.FLOAT);
        Float pitch = data.get(lastDeathPitchKey, PersistentDataType.FLOAT);
        if (world == null || x == null || y == null || z == null || yaw == null || pitch == null
                || !SavedPositionValidator.isFinite(x, y, z, yaw, pitch)) {
            return null;
        }
        return new Location(world, x, y, z, yaw, pitch);
    }

    private int preserveReturnCompasses(PlayerDeathEvent event) {
        Player player = event.getEntity();
        int inventoryCount = removeReturnCompassesFromInventory(player);
        int dropCount = removeReturnCompassesFromDrops(event.getDrops());
        int preservedCount = Math.max(inventoryCount, dropCount);
        if (preservedCount <= 0) return 0;

        int previous = pendingReturnCompassCounts.getOrDefault(player.getUniqueId(), 0);
        long total = (long) previous + preservedCount;
        pendingReturnCompassCounts.put(player.getUniqueId(),
                (int) Math.min(Integer.MAX_VALUE, total));
        player.sendMessage(PREFIX + ChatColor.YELLOW + "귀환 나침반 " + preservedCount
                + "개는 부활 후 반환됩니다.");
        return preservedCount;
    }

    private int removeReturnCompassesFromInventory(Player player) {
        var inventory = player.getInventory();
        ItemStack[] contents = inventory.getContents();
        int removed = 0;

        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (isReturnCompassItem(item)) {
                removed += item.getAmount();
                inventory.setItem(slot, null);
                continue;
            }

            int nestedRemoved = removeReturnCompassesFromBundle(item);
            if (nestedRemoved > 0) {
                inventory.setItem(slot, item);
                removed += nestedRemoved;
            }
        }

        // PlayerInventory#getContents에는 보조 손(40번) 슬롯도 포함된다.
        // 별도로 다시 검사하면 보조 손의 나침반을 중복 집계하므로 한 번만 순회한다.
        return removed;
    }

    private int removeReturnCompassesFromDrops(List<ItemStack> drops) {
        int removed = 0;
        Iterator<ItemStack> iterator = drops.iterator();
        while (iterator.hasNext()) {
            ItemStack item = iterator.next();
            if (isReturnCompassItem(item)) {
                removed += item.getAmount();
                iterator.remove();
                continue;
            }
            removed += removeReturnCompassesFromBundle(item);
        }
        return removed;
    }

    private int removeReturnCompassesFromBundle(ItemStack container) {
        if (container == null || container.getType().isAir() || !container.hasItemMeta()) return 0;
        ItemMeta meta = container.getItemMeta();
        if (!(meta instanceof BundleMeta bundleMeta) || !bundleMeta.hasItems()) return 0;

        List<ItemStack> retained = new ArrayList<>();
        int removed = 0;
        for (ItemStack nested : bundleMeta.getItems()) {
            if (isReturnCompassItem(nested)) {
                removed += nested.getAmount();
                continue;
            }
            removed += removeReturnCompassesFromBundle(nested);
            retained.add(nested);
        }

        if (removed > 0) {
            bundleMeta.setItems(retained);
            container.setItemMeta(bundleMeta);
        }
        return removed;
    }

    private void restorePendingReturnCompasses(Player player) {
        UUID playerId = player.getUniqueId();
        int pending = pendingReturnCompassCounts.getOrDefault(playerId, 0);
        if (pending <= 0) return;

        int remaining = pending;
        int maxStackSize = Material.RECOVERY_COMPASS.getMaxStackSize();
        while (remaining > 0) {
            int amount = Math.min(maxStackSize, remaining);
            ItemStack item = createReturnCompassItem(amount);
            for (ItemStack leftover : player.getInventory().addItem(item).values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
            remaining -= amount;
        }

        pendingReturnCompassCounts.remove(playerId);
        player.sendMessage(PREFIX + ChatColor.GREEN + "귀환 나침반 " + pending + "개를 돌려받았습니다.");
    }

    private void sendLastDeathLocation(Player player) {
        Location location = getLastDeathLocation(player);
        if (location == null || location.getWorld() == null) return;

        player.sendMessage(PREFIX + ChatColor.GRAY + "마지막 사망 위치: "
                + ChatColor.WHITE + location.getWorld().getName()
                + " X: " + location.getBlockX()
                + " Y: " + location.getBlockY()
                + " Z: " + location.getBlockZ());
    }

    @Override
    public void onEnable() {
        cancelAllPreparationTasks();
        completingRevivals.clear();
        saveDefaultConfig();
        initializeCustomItemKeys();
        registerCustomRecipes();
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            discoverCustomRecipes(onlinePlayer);
        }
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

        Bukkit.getScheduler().runTask(this, this::resumePendingRevivals);
        getLogger().info("공유 목숨 플러그인이 활성화되었습니다. 남은 목숨: " + remainingLives);
    }

    @Override
    public void onDisable() {
        flushPendingRevivals();
        cancelAllDeathCountdowns();
        cancelAllPreparationTasks();
        completingRevivals.clear();
        waitingForRevivalWorld.clear();
        if (actionBarTask != null) {
            actionBarTask.cancel();
            actionBarTask = null;
        }
        unregisterActionBarPacketListener();
        actionBarQuietPeriod.clear();
        customItemUseGate.clear();
        removeCustomRecipes();
        restoreImmediateRespawnRules();
    }

    private void loadSettings() {
        reloadConfig();
        boolean missingImmediateRespawnSetting = !getConfig().contains("respawn.immediate-respawn");

        int configVersion = getConfig().getInt("config-version", 0);
        boolean hasStartingLives = getConfig().contains("starting-lives");
        int configuredStartingLives = getConfig().getInt("starting-lives", 3);
        int startingLives = StartingLivesDefaults.resolve(
                configVersion, hasStartingLives, configuredStartingLives
        );
        getConfig().set("config-version", StartingLivesDefaults.CONFIG_VERSION);
        getConfig().set("starting-lives", startingLives);

        // 이전 버전의 설정 이름을 정리한다.
        getConfig().set("auto-respawn", null);
        getConfig().set("game-over.force-spectator", null);
        getConfig().addDefault("game-over.force-all-spectators", false);
        getConfig().addDefault("game-over.triggered", false);
        getConfig().addDefault("respawn.immediate-respawn", true);
        getConfig().addDefault("display.action-bar.enabled", true);
        getConfig().addDefault("display.action-bar.interval-ticks", 2);
        getConfig().addDefault("display.action-bar.quiet-period-ticks", 100);
        getConfig().addDefault("display.action-bar.format", "&e공유 목숨: &c%lives%");
        getConfig().options().copyDefaults(true);

        startingLives = Math.max(0, startingLives);
        getConfig().set("starting-lives", startingLives);
        deathCost = Math.max(0, getConfig().getInt("death-cost", 1));
        forceAllSpectatorsOnGameOver = getConfig().getBoolean("game-over.force-all-spectators", false);
        immediateRespawnEnabled = getConfig().getBoolean("respawn.immediate-respawn", true);

        actionBarEnabled = getConfig().getBoolean("display.action-bar.enabled", true);
        int intervalConfigVersion = getConfig().getInt(
                "display.action-bar.interval-config-version", 0
        );
        boolean hasConfiguredInterval = getConfig().contains("display.action-bar.interval-ticks");
        long configuredIntervalTicks = getConfig().getLong(
                "display.action-bar.interval-ticks", ActionBarIntervalDefaults.DEFAULT_INTERVAL_TICKS
        );
        actionBarIntervalTicks = ActionBarIntervalDefaults.resolve(
                intervalConfigVersion, hasConfiguredInterval, configuredIntervalTicks
        );
        getConfig().set("display.action-bar.interval-config-version",
                ActionBarIntervalDefaults.CONFIG_VERSION);
        getConfig().set("display.action-bar.interval-ticks", actionBarIntervalTicks);
        long quietPeriodTicks = Math.max(0L,
                Math.min(1_728_000L, getConfig().getLong("display.action-bar.quiet-period-ticks", 100L)));
        actionBarQuietPeriodNanos = TimeUnit.MILLISECONDS.toNanos(quietPeriodTicks * 50L);
        actionBarQuietPeriod.clear();

        String defaultActionBarFormat = "&e공유 목숨: &c%lives%";
        String actionBarFormatFromConfig = getConfig().getString("display.action-bar.format",
                defaultActionBarFormat);
        if (actionBarFormatFromConfig == null || actionBarFormatFromConfig.isBlank()) {
            getLogger().warning("display.action-bar.format이 비어 있어 기본 문구를 사용합니다.");
            actionBarFormatFromConfig = defaultActionBarFormat;
            getConfig().set("display.action-bar.format", defaultActionBarFormat);
        }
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
        // 목숨이 0이라는 사실만으로 게임이 끝난 것은 아니다. 실제 0목숨 상태의 사망으로 종료가 확정된 경우만 복구한다.
        gameOverTriggered = remainingLives <= 0
                && getConfig().getBoolean("game-over.triggered", false);

        loadPendingRevivals();
        restartActionBarTask();
        syncActionBarPacketListener();
        syncImmediateRespawnRules();
        if (missingImmediateRespawnSetting) {
            // 이전 버전 설정에 새 옵션을 추가한 경우에만 설정 파일을 한 번 갱신한다.
            savePendingRevivals();
        }
    }

    private void syncImmediateRespawnRules() {
        for (World world : Bukkit.getWorlds()) {
            syncImmediateRespawnRule(world);
        }
    }

    private void syncImmediateRespawnRule(World world) {
        if (immediateRespawnEnabled) {
            previousImmediateRespawnRules.putIfAbsent(
                    world.getUID(), Boolean.TRUE.equals(world.getGameRuleValue(GameRule.IMMEDIATE_RESPAWN))
            );
            if (!Boolean.TRUE.equals(world.getGameRuleValue(GameRule.IMMEDIATE_RESPAWN))) {
                world.setGameRule(GameRule.IMMEDIATE_RESPAWN, true);
            }
            return;
        }

        Boolean previousValue = previousImmediateRespawnRules.remove(world.getUID());
        if (previousValue != null) {
            world.setGameRule(GameRule.IMMEDIATE_RESPAWN, previousValue);
        }
    }

    private void restoreImmediateRespawnRules() {
        for (World world : Bukkit.getWorlds()) {
            Boolean previousValue = previousImmediateRespawnRules.remove(world.getUID());
            if (previousValue != null) {
                world.setGameRule(GameRule.IMMEDIATE_RESPAWN, previousValue);
            }
        }
        previousImmediateRespawnRules.clear();
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        World world = event.getWorld();
        syncImmediateRespawnRule(world);

        // 저장된 위치의 월드가 다시 로드되면 부활 또는 강제 관전 해제를 재개한다.
        for (UUID playerId : new ArrayList<>(waitingForRevivalWorld)) {
            RevivalEntry entry = pendingRevivals.get(playerId);
            if (entry == null || entry.position == null
                    || !entry.position.worldName.equals(world.getName())
                    || !RevivalAllocator.shouldResumeAtWorldLoad(
                            entry.funded, entry.forcedAlive, forceAllSpectatorsOnGameOver)) {
                continue;
            }

            Player player = Bukkit.getPlayer(playerId);
            if (player == null || !player.isOnline()) {
                continue;
            }

            waitingForRevivalWorld.remove(playerId);
            if (entry.funded) {
                Bukkit.getScheduler().runTask(this, () -> finishRevival(player, 0));
            } else {
                restoreForcedSpectator(player);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWorldUnload(WorldUnloadEvent event) {
        // 월드가 내려가기 전에 원래 규칙을 돌려 저장된 월드 데이터에 플러그인 임시 설정이 남지 않게 한다.
        Boolean previousValue = previousImmediateRespawnRules.remove(event.getWorld().getUID());
        if (previousValue != null) {
            event.getWorld().setGameRule(GameRule.IMMEDIATE_RESPAWN, previousValue);
        }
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

    private void syncActionBarPacketListener() {
        if (!actionBarEnabled) {
            unregisterActionBarPacketListener();
            return;
        }
        if (actionBarPacketListener != null) return;

        actionBarPacketListener = new PacketListenerAbstract(PacketListenerPriority.MONITOR) {
            @Override
            public void onPacketSend(PacketSendEvent event) {
                if (event.isCancelled()) {
                    return;
                }

                var packetType = event.getPacketType();
                // 실제 Action Bar와 overlay 시스템 채팅만 수신자의 quiet 기간으로 계산한다.
                // SET_PASSENGERS는 탑승자 목록 통지이므로 액션바 대체 메시지로 간주하지 않는다.
                if (packetType != PacketType.Play.Server.ACTION_BAR
                        && packetType != PacketType.Play.Server.SYSTEM_CHAT_MESSAGE) {
                    return;
                }

                // PacketSendEvent의 associated player는 이 패킷을 받는 플레이어다.
                Object packetPlayer = event.getPlayer();
                if (!(packetPlayer instanceof Player player)) {
                    return;
                }

                boolean isActionBar = packetType == PacketType.Play.Server.ACTION_BAR;

                // 1.19+의 일반 시스템 채팅 패킷은 overlay=true인 경우에만 액션바로 취급한다.
                if (!isActionBar && packetType == PacketType.Play.Server.SYSTEM_CHAT_MESSAGE) {
                    WrapperPlayServerSystemChatMessage systemChat =
                            new WrapperPlayServerSystemChatMessage(event);
                    isActionBar = systemChat.isOverlay();
                }

                if (!isActionBar) {
                    return;
                }

                // 원본 패킷은 변경하지 않는다. 대기 시간 기록은 공유 액션바 전송과 같은 잠금으로 보호한다.
                actionBarQuietPeriod.mark(player.getUniqueId(),
                        System.nanoTime(), actionBarQuietPeriodNanos);
            }
        };

        PacketEvents.getAPI().getEventManager().registerListener(actionBarPacketListener);
    }

    private void unregisterActionBarPacketListener() {
        if (actionBarPacketListener == null) return;
        if (Bukkit.getPluginManager().isPluginEnabled("packetevents")) {
            PacketEvents.getAPI().getEventManager().unregisterListener(actionBarPacketListener);
        }
        actionBarPacketListener = null;
        actionBarQuietPeriod.clear();
    }

    private void updateActionBar() {
        if (!actionBarEnabled) return;
        Collection<? extends Player> onlinePlayers = Bukkit.getOnlinePlayers();
        if (onlinePlayers.isEmpty()) return;

        String message = actionBarFormat
                .replace("%lives%", Integer.toString(remainingLives))
                .replace("%death-cost%", Integer.toString(deathCost));

        if (cachedActionBarComponent == null || !message.equals(cachedActionBarMessage)) {
            cachedActionBarComponent = parseLegacyActionBar(message);
            cachedActionBarMessage = message;
        }

        Component actionBarComponent = cachedActionBarComponent;
        long nowNanos = System.nanoTime();

        for (Player player : onlinePlayers) {
            if (player.isDead()) {
                continue;
            }

            UUID playerId = player.getUniqueId();

            // quiet 확인과 패킷 전송을 하나의 잠금으로 처리한다.
            // PacketEvents 수신 스레드가 새 대기 시간을 기록하는 순간에 공유 액션바가 끼어드는 경쟁 조건을 막는다.
            actionBarQuietPeriod.runIfAllowed(playerId, nowNanos, () ->
                    PacketEvents.getAPI().getPlayerManager().sendPacketSilently(
                            player, new WrapperPlayServerActionBar(actionBarComponent)
                    )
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

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        UUID playerId = player.getUniqueId();
        saveLastDeathLocation(player);
        preserveReturnCompasses(event);
        RevivalEntry existingEntry = pendingRevivals.get(playerId);
        boolean previouslyFunded = existingEntry != null && existingEntry.forcedAlive && existingEntry.funded;
        if (existingEntry != null && existingEntry.forcedAlive) {
            // 전체 관전 상태에서 실제로 사망했다면 대기열 맨 뒤에서 사망 순서를 다시 기록한다.
            pendingRevivals.remove(playerId);
        }

        int previousLives = remainingLives;
        boolean triggerGameOverAfterDeath = RevivalAllocator.shouldTriggerGameOver(
                forceAllSpectatorsOnGameOver, previousLives
        );
        boolean spentDeathLifeAssignedToOlderWaiter = false;

        if (previousLives > 0 && deathCost > 0) {
            setLives((int) Math.max(0L, (long) remainingLives - deathCost), false);
            // 이번 사망으로 차감된 목숨도 부활권 하나를 제공한다.
            // 이미 기다리던 플레이어가 있다면 FIFO 순서에 따라 현재 사망자보다 먼저 배정한다.
            spentDeathLifeAssignedToOlderWaiter = fundOneOldestPendingRevival();
            Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW + player.getName()
                    + "님이 사망했습니다. " + ChatColor.WHITE
                    + previousLives + " → " + remainingLives + "개 남았습니다.");
        } else if (previousLives > 0) {
            Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW + player.getName()
                    + "님이 사망했습니다. 목숨 차감 설정이 0이므로 공유 목숨은 유지됩니다.");
        } else {
            Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW + player.getName()
                    + "님이 사망했습니다. 부활 대기열에 등록됐습니다.");
        }

        boolean fundedForCurrentDeath = RevivalAllocator.shouldFundCurrentDeath(
                previouslyFunded,
                previousLives,
                deathCost,
                spentDeathLifeAssignedToOlderWaiter,
                remainingLives
        );
        queueRevival(player, fundedForCurrentDeath);

        // 잔액이 0이 된 시점이 아니라, 이미 0인 상태에서 추가 사망이 발생했을 때만 게임을 종료한다.
        if (triggerGameOverAfterDeath) {
            triggerGameOver();
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        actionBarQuietPeriod.remove(playerId);
        customItemUseGate.release(playerId);
        waitingForRevivalWorld.remove(playerId);
        cancelDeathCountdown(playerId);
        BukkitTask preparationTask = preparationTasks.remove(playerId);
        if (preparationTask != null) preparationTask.cancel();
        preparingPendingPlayers.remove(playerId);
        // 대기열과 배정된 부활권은 유지해 재접속 때 이어서 처리한다.
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        RevivalEntry entry = pendingRevivals.get(playerId);
        if (entry == null) return;

        // 클라이언트가 정상적인 리스폰 요청을 보낸 뒤 바닐라가 계산한 최종 위치를 저장한다.
        entry.position = SavedPosition.from(event.getRespawnLocation());
        savePendingRevivals();

        // 리스폰 패킷 처리가 끝난 다음 틱에 관전 전환을 진행한다.
        Bukkit.getScheduler().runTask(this, () -> {
            if (player.isOnline() && pendingRevivals.containsKey(playerId)) {
                preparePendingPlayer(player);
            }
        });
    }

    private int setLives(int newAmount) {
        return setLives(newAmount, true);
    }

    private int setLives(int newAmount, boolean persist) {
        int previous = remainingLives;
        remainingLives = Math.max(0, newAmount);

        // 새 목숨이 추가되면 이전에 확정된 게임 종료 상태를 먼저 해제한 뒤 FIFO 대기자를 배정한다.
        if (remainingLives > 0) {
            gameOverTriggered = false;
        }

        // 남은 목숨을 대기자에게 먼저 배정한다. 배정한 목숨은 즉시 예약해 다른 사망이 가져가지 못한다.
        int fundedCount = remainingLives > 0 ? fundPendingRevivals() : 0;

        if (previous != remainingLives) {
            // 주기 갱신을 기다리지 않고 목숨 수가 바뀐 즉시 표시한다.
            updateActionBar();
        }
        if (persist && (previous != remainingLives || fundedCount > 0)) {
            savePendingRevivals();
        }
        return fundedCount;
    }

    private boolean isGameOver() {
        return gameOverTriggered;
    }

    private void triggerGameOver() {
        if (gameOverTriggered || !forceAllSpectatorsOnGameOver) return;

        gameOverTriggered = true;
        Bukkit.broadcastMessage(PREFIX + ChatColor.RED + "공유 목숨이 0개인 상태에서 사망자가 발생했습니다. 게임이 종료됐습니다.");
        savePendingRevivals();
        Bukkit.getScheduler().runTask(this, this::forceOnlinePlayersToSpectator);
    }


    private void forceOnlinePlayersToSpectator() {
        if (!isGameOver() || !forceAllSpectatorsOnGameOver) return;

        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID playerId = player.getUniqueId();
            waitingForRevivalWorld.remove(playerId);
            RevivalEntry entry = pendingRevivals.get(playerId);

            if (player.isDead()) {
                if (entry == null || entry.forcedAlive) {
                    // 사망 화면에 있는 플레이어는 생존자 복귀 기록이 아니라 미배정 대기자로 취급한다.
                    pendingRevivals.put(playerId, new RevivalEntry(false, null));
                } else if (entry.funded) {
                    // 게임 종료 이후에는 이미 예약된 부활권도 더 이상 부활을 시작하지 않는다.
                    entry.funded = false;
                }
                cancelDeathCountdown(playerId);
                preparePendingPlayer(player);
                continue;
            }

            if (entry == null) {
                // 생존자는 전체 관전 종료 시 복구할 위치와 게임 모드를 보관한다.
                pendingRevivals.put(playerId,
                        new RevivalEntry(false, SavedPosition.from(player.getLocation()), true,
                                player.getGameMode() == GameMode.SPECTATOR
                                        ? GameMode.SURVIVAL : player.getGameMode()));
            } else if (!entry.forcedAlive && entry.funded) {
                // 이미 리스폰해 카운트다운 중이던 플레이어도 전체 관전 대상으로 전환한다.
                cancelDeathCountdown(playerId);
                BukkitTask preparationTask = preparationTasks.remove(playerId);
                if (preparationTask != null) preparationTask.cancel();
                preparingPendingPlayers.remove(playerId);
                entry.funded = false;
                entry.forcedAlive = true;
                entry.position = SavedPosition.from(player.getLocation());
                entry.returnGameMode = GameMode.SURVIVAL;
            }

            if (player.getGameMode() != GameMode.SPECTATOR) {
                player.setGameMode(GameMode.SPECTATOR);
            }
        }
        savePendingRevivals();
    }

    private void restoreOnlineForcedSpectators() {
        boolean changed = false;
        for (Player player : Bukkit.getOnlinePlayers()) {
            RevivalEntry entry = pendingRevivals.get(player.getUniqueId());
            if (entry != null && entry.forcedAlive && !entry.funded) {
                changed |= restoreForcedSpectator(player, false);
            }
        }
        // 여러 플레이어를 복구해도 config.yml은 한 번만 기록한다.
        if (changed) savePendingRevivals();
    }

    private void restoreForcedSpectator(Player player) {
        restoreForcedSpectator(player, true);
    }

    private boolean restoreForcedSpectator(Player player, boolean persist) {
        UUID playerId = player.getUniqueId();
        RevivalEntry entry = pendingRevivals.get(playerId);
        if (entry == null || !entry.forcedAlive || entry.funded || !player.isOnline()) return false;

        if (player.isDead()) {
            // 관전 전환 대상자가 실제 사망했다면, 일반 사망 처리에서 대기열 상태를 갱신하도록 둔다.
            waitingForRevivalWorld.remove(playerId);
            return false;
        }

        Location originalLocation = entry.position == null ? null : entry.position.resolve();
        if (entry.position != null && originalLocation == null) {
            waitingForRevivalWorld.add(playerId);
            getLogger().warning("플레이어 " + player.getName()
                    + "의 복귀 월드가 아직 불러와지지 않아 관전 해제를 보류합니다: "
                    + entry.position.worldName);
            return false;
        }
        if (originalLocation != null && !player.teleport(originalLocation)) {
            getLogger().warning("플레이어 " + player.getName() + "의 원래 위치로 복귀하지 못했습니다.");
            return false;
        }

        GameMode returnMode = entry.returnGameMode == null ? GameMode.SURVIVAL : entry.returnGameMode;
        if (player.getGameMode() != returnMode) {
            completingRevivals.add(playerId);
            try {
                player.setGameMode(returnMode);
            } finally {
                completingRevivals.remove(playerId);
            }
        }

        if (player.getGameMode() != returnMode) {
            getLogger().warning("플레이어 " + player.getName() + "의 생존 모드 복귀가 거부됐습니다. 기록을 유지합니다.");
            return false;
        }

        waitingForRevivalWorld.remove(playerId);
        pendingRevivals.remove(playerId);
        if (persist) savePendingRevivals();
        return true;
    }

    private boolean hasSavedPositionData(String base) {
        return getConfig().contains(base + ".world")
                || getConfig().contains(base + ".x")
                || getConfig().contains(base + ".y")
                || getConfig().contains(base + ".z")
                || getConfig().contains(base + ".yaw")
                || getConfig().contains(base + ".pitch");
    }

    private SavedPosition readSavedPosition(String base) {
        Object rawWorldName = getConfig().get(base + ".world");
        Object rawX = getConfig().get(base + ".x");
        Object rawY = getConfig().get(base + ".y");
        Object rawZ = getConfig().get(base + ".z");
        Object rawYaw = getConfig().get(base + ".yaw");
        Object rawPitch = getConfig().get(base + ".pitch");

        if (!(rawWorldName instanceof String worldName) || worldName.isBlank()
                || !SavedPositionValidator.isValid(rawX, rawY, rawZ, rawYaw, rawPitch)) {
            return null;
        }

        Number x = (Number) rawX;
        Number y = (Number) rawY;
        Number z = (Number) rawZ;
        Number yaw = (Number) rawYaw;
        Number pitch = (Number) rawPitch;
        return new SavedPosition(worldName,
                x.doubleValue(), y.doubleValue(), z.doubleValue(),
                yaw.floatValue(), pitch.floatValue());
    }

    private void loadPendingRevivals() {
        pendingRevivals.clear();
        pendingReturnCompassCounts.clear();
        List<String> order = getConfig().getStringList("game-over.pending-order");
        boolean needsSave = getConfig().contains("game-over.spectators");
        Set<UUID> loadedIds = new HashSet<>();

        var savedReturnCompasses = getConfig().getConfigurationSection("custom-items.pending-return-compasses");
        if (savedReturnCompasses != null) {
            for (String rawId : savedReturnCompasses.getKeys(false)) {
                try {
                    UUID playerId = UUID.fromString(rawId);
                    int count = getConfig().getInt(
                            "custom-items.pending-return-compasses." + rawId, 0
                    );
                    if (count > 0) {
                        pendingReturnCompassCounts.put(playerId, count);
                    } else {
                        needsSave = true;
                    }
                } catch (IllegalArgumentException exception) {
                    getLogger().warning("잘못된 귀환 나침반 보존 기록입니다: " + rawId);
                    needsSave = true;
                }
            }
        }

        for (String rawId : order) {
            try {
                UUID playerId = UUID.fromString(rawId);
                if (!loadedIds.add(playerId)) {
                    getLogger().warning("config.yml의 부활 대기열에 중복 UUID가 있습니다: " + rawId);
                    needsSave = true;
                    continue;
                }
                String base = "game-over.pending-data." + playerId;
                boolean funded = getConfig().getBoolean(base + ".funded", false);
                boolean hasPositionData = hasSavedPositionData(base);
                SavedPosition position = hasPositionData ? readSavedPosition(base) : null;
                if (hasPositionData && position == null) {
                    getLogger().warning("불완전하거나 잘못된 부활 위치를 무시합니다: " + playerId);
                    needsSave = true;
                }
                boolean forcedAlive = getConfig().getBoolean(base + ".forced-alive", false);
                GameMode returnGameMode = null;
                String rawGameMode = getConfig().getString(base + ".return-game-mode");
                if (rawGameMode != null) {
                    try {
                        returnGameMode = GameMode.valueOf(rawGameMode.toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException exception) {
                        getLogger().warning("잘못된 부활 복귀 게임 모드입니다: " + rawGameMode);
                        needsSave = true;
                    }
                }
                pendingRevivals.put(playerId,
                        new RevivalEntry(funded, position, forcedAlive, returnGameMode));
            } catch (IllegalArgumentException exception) {
                getLogger().warning("config.yml의 game-over.pending-order에 잘못된 UUID가 있습니다: " + rawId);
                needsSave = true;
            }
        }

        // 직전 버전의 관전자 UUID 목록은 부활권을 아직 받지 못한 대기자로 이전한다.
        for (String rawId : getConfig().getStringList("game-over.spectators")) {
            try {
                UUID playerId = UUID.fromString(rawId);
                if (pendingRevivals.putIfAbsent(playerId, new RevivalEntry(false, null)) == null) {
                    needsSave = true;
                }
            } catch (IllegalArgumentException exception) {
                getLogger().warning("config.yml의 game-over.spectators에 잘못된 UUID가 있습니다: " + rawId);
                needsSave = true;
            }
        }
        getConfig().set("game-over.spectators", null);
        // 기존 버전 데이터 이전이나 잘못된 항목 정리가 필요한 경우에만 시작 시 저장한다.
        if (needsSave) savePendingRevivals();
    }

    private void savePendingRevivals() {
        pendingSaveDirty = true;
        if (pendingSaveTask != null) return;

        // 같은 틱에 여러 상태 변경이 발생해도 설정 파일은 한 번만 기록한다.
        pendingSaveTask = Bukkit.getScheduler().runTaskLater(this, () -> {
            pendingSaveTask = null;
            if (pendingSaveDirty) persistPendingRevivals();
        }, 1L);
    }

    private void flushPendingRevivals() {
        if (pendingSaveTask != null) {
            pendingSaveTask.cancel();
            pendingSaveTask = null;
        }
        if (pendingSaveDirty) persistPendingRevivals();
    }

    private void persistPendingRevivals() {
        pendingSaveDirty = false;
        getConfig().set("remaining-lives", remainingLives);
        getConfig().set("game-over.triggered", gameOverTriggered);
        List<String> order = new ArrayList<>();
        getConfig().set("game-over.pending-data", null);

        for (Map.Entry<UUID, RevivalEntry> pending : pendingRevivals.entrySet()) {
            UUID playerId = pending.getKey();
            RevivalEntry entry = pending.getValue();
            order.add(playerId.toString());

            String base = "game-over.pending-data." + playerId;
            getConfig().set(base + ".funded", entry.funded);
            getConfig().set(base + ".forced-alive", entry.forcedAlive);
            if (entry.returnGameMode != null) {
                getConfig().set(base + ".return-game-mode", entry.returnGameMode.name());
            }
            if (entry.position != null) {
                getConfig().set(base + ".world", entry.position.worldName);
                getConfig().set(base + ".x", entry.position.x);
                getConfig().set(base + ".y", entry.position.y);
                getConfig().set(base + ".z", entry.position.z);
                getConfig().set(base + ".yaw", entry.position.yaw);
                getConfig().set(base + ".pitch", entry.position.pitch);
            }
        }

        getConfig().set("game-over.pending-order", order.isEmpty() ? null : order);
        getConfig().set("game-over.spectators", null);

        getConfig().set("custom-items.pending-return-compasses", null);
        for (Map.Entry<UUID, Integer> pending : pendingReturnCompassCounts.entrySet()) {
            getConfig().set("custom-items.pending-return-compasses." + pending.getKey(),
                    pending.getValue());
        }
        saveConfig();
    }

    private void queueRevival(Player player, boolean funded) {
        UUID playerId = player.getUniqueId();
        RevivalEntry entry = RevivalAllocator.getOrCreate(
                pendingRevivals, playerId, () -> new RevivalEntry(funded, null)
        );
        if (funded) {
            entry.funded = true;
        }
        // 이 플레이어가 실제로 사망한 경우에는 전체 관전 설정으로 만들어진 임시 기록이 아니다.
        entry.forcedAlive = false;
        entry.returnGameMode = null;
        savePendingRevivals();
        preparePendingPlayer(player);
    }

    private int fundPendingRevivals() {
        if (remainingLives <= 0 || pendingRevivals.isEmpty()) return 0;

        List<UUID> fundedPlayers = RevivalAllocator.allocateOldest(
                pendingRevivals, remainingLives,
                entry -> entry.funded || (entry.forcedAlive && !forceAllSpectatorsOnGameOver),
                entry -> entry.funded = true
        );
        remainingLives -= fundedPlayers.size();

        for (UUID playerId : fundedPlayers) {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null && player.isOnline()) {
                preparePendingPlayer(player);
            }
        }
        return fundedPlayers.size();
    }

    private boolean fundOneOldestPendingRevival() {
        if (pendingRevivals.isEmpty()) return false;

        // 사망으로 이미 차감된 목숨 1개를 사용하므로 remainingLives는 다시 줄이지 않는다.
        List<UUID> fundedPlayers = RevivalAllocator.allocateOldest(
                pendingRevivals, 1,
                entry -> entry.funded || (entry.forcedAlive && !forceAllSpectatorsOnGameOver),
                entry -> entry.funded = true
        );
        if (fundedPlayers.isEmpty()) return false;

        Player player = Bukkit.getPlayer(fundedPlayers.getFirst());
        if (player != null && player.isOnline()) {
            preparePendingPlayer(player);
        }
        return true;
    }

    private void resumePendingRevivals() {
        int funded = remainingLives > 0 ? fundPendingRevivals() : 0;
        if (funded > 0) {
            updateActionBar();
            savePendingRevivals();
        }

        for (UUID playerId : new ArrayList<>(pendingRevivals.keySet())) {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null && player.isOnline()) {
                RevivalEntry entry = pendingRevivals.get(playerId);
                if (entry != null && RevivalAllocator.shouldRestoreForcedSpectator(
                        entry.forcedAlive, entry.funded, forceAllSpectatorsOnGameOver)) {
                    restoreForcedSpectator(player);
                } else {
                    preparePendingPlayer(player);
                }
            }
        }

        if (isGameOver() && forceAllSpectatorsOnGameOver) {
            forceOnlinePlayersToSpectator();
        }
    }

    private void preparePendingPlayer(Player player) {
        UUID playerId = player.getUniqueId();
        if (!player.isOnline() || !pendingRevivals.containsKey(playerId) || player.isDead()) return;
        if (!preparingPendingPlayers.add(playerId)) return;

        // 사망 상태에서 서버 API로 강제 respawn하지 않는다.
        // immediate-respawn 규칙 또는 플레이어의 Respawn 입력으로 정상적인 PlayerRespawnEvent가 발생해야 한다.
        BukkitTask task = Bukkit.getScheduler().runTask(this, () -> {
            preparationTasks.remove(playerId);
            preparingPendingPlayers.remove(playerId);
            if (!player.isOnline() || player.isDead()) return;

            RevivalEntry entry = pendingRevivals.get(playerId);
            if (entry == null) return;

            if (player.getGameMode() != GameMode.SPECTATOR) {
                player.setGameMode(GameMode.SPECTATOR);
            }

            // 전체 관전 게임이 확정된 경우에는 남아 있던 예약 부활도 시작하지 않는다.
            if (isGameOver() && forceAllSpectatorsOnGameOver) return;
            if (entry.funded) startDeathCountdown(player);
        });
        preparationTasks.put(playerId, task);
    }

    private void cancelAllPreparationTasks() {
        for (BukkitTask task : preparationTasks.values()) {
            task.cancel();
        }
        preparationTasks.clear();
        preparingPendingPlayers.clear();
    }

    private void startDeathCountdown(Player player) {
        UUID playerId = player.getUniqueId();
        RevivalEntry entry = pendingRevivals.get(playerId);
        if (entry == null || !entry.funded || !player.isOnline()
                || player.getGameMode() != GameMode.SPECTATOR
                || deathCountdownTasks.containsKey(playerId)) return;

        final int[] secondsRemaining = {3};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (!player.isOnline()) {
                cancelDeathCountdown(playerId);
                return;
            }
            if (isGameOver() && forceAllSpectatorsOnGameOver) {
                cancelDeathCountdown(playerId);
                return;
            }

            RevivalEntry current = pendingRevivals.get(playerId);
            if (current == null || !current.funded) {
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
        if (!player.isOnline()) return;
        RevivalEntry entry = pendingRevivals.get(player.getUniqueId());
        if (entry == null || !entry.funded) return;

        if (player.isDead()) {
            // 리스폰 입력이 아직 처리되지 않았다면 PlayerRespawnEvent에서 준비 절차를 다시 시작한다.
            preparePendingPlayer(player);
            return;
        }

        Bukkit.getScheduler().runTask(this, () -> finishRevival(player, 0));
    }

    private void finishRevival(Player player, int retryCount) {
        if (!player.isOnline() || (isGameOver() && forceAllSpectatorsOnGameOver)) return;
        UUID playerId = player.getUniqueId();
        RevivalEntry entry = pendingRevivals.get(playerId);
        if (entry == null || !entry.funded) return;

        if (player.isDead()) {
            if (retryCount < 3) {
                Bukkit.getScheduler().runTaskLater(this,
                        () -> finishRevival(player, retryCount + 1), 1L);
            } else {
                getLogger().warning("플레이어 " + player.getName() + "의 부활 상태가 정상적으로 완료되지 않았습니다.");
            }
            return;
        }

        Location target;
        if (entry.position != null) {
            target = entry.position.resolve();
            if (target == null || target.getWorld() == null) {
                // 저장 위치의 월드가 아직 로드되지 않았다면 다른 월드로 보내지 않고 로드를 기다린다.
                if (waitingForRevivalWorld.add(playerId)) {
                    getLogger().warning("플레이어 " + player.getName() + "의 부활 월드가 로드될 때까지 복귀를 보류합니다: "
                            + entry.position.worldName);
                }
                return;
            }
        } else {
            target = findVanillaFallbackRespawnLocation(player);
        }
        if (target == null || target.getWorld() == null) {
            getLogger().severe("플레이어 " + player.getName() + "의 부활 위치를 계산하지 못했습니다.");
            return;
        }
        waitingForRevivalWorld.remove(playerId);

        if (!player.teleport(target.clone())) {
            if (retryCount < 5) {
                Bukkit.getScheduler().runTaskLater(this,
                        () -> finishRevival(player, retryCount + 1), 20L);
            } else {
                getLogger().severe("플레이어 " + player.getName() + "을(를) 부활 위치로 이동하지 못했습니다. 대기열은 유지됩니다.");
            }
            return;
        }

        // 사망자 부활은 서바이벌로, 전체 관전에서 복귀하는 생존자는 기존 게임 모드로 돌린다.
        GameMode returnMode = entry.forcedAlive && entry.returnGameMode != null
                ? entry.returnGameMode : GameMode.SURVIVAL;
        if (player.getGameMode() != returnMode) {
            completingRevivals.add(playerId);
            try {
                player.setGameMode(returnMode);
            } finally {
                completingRevivals.remove(playerId);
            }
        }

        if (player.getGameMode() != returnMode) {
            if (retryCount < 5) {
                Bukkit.getScheduler().runTaskLater(this,
                        () -> finishRevival(player, retryCount + 1), 20L);
            } else {
                getLogger().severe("플레이어 " + player.getName() + "의 생존 모드 전환이 거부됐습니다. 부활 대기열을 유지합니다.");
            }
            return;
        }

        restorePendingReturnCompasses(player);
        if (!entry.forcedAlive) {
            sendLastDeathLocation(player);
        }

        pendingRevivals.remove(playerId);
        savePendingRevivals();
    }

    private Location findVanillaFallbackRespawnLocation(Player player) {
        Location personalSpawn = player.getRespawnLocation();
        if (personalSpawn != null && personalSpawn.getWorld() != null) {
            return personalSpawn.clone();
        }

        World world = Bukkit.getWorlds().stream()
                .filter(candidate -> candidate.getEnvironment() == World.Environment.NORMAL)
                .findFirst()
                .orElse(Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().getFirst());
        if (world == null) return null;

        Location worldSpawn = world.getSpawnLocation();
        Integer configuredRadius = world.getGameRuleValue(GameRule.RESPAWN_RADIUS);
        int radius = Math.max(0, Math.min(128, configuredRadius == null ? 10 : configuredRadius));
        int centerX = worldSpawn.getBlockX();
        int centerZ = worldSpawn.getBlockZ();

        // PlayerRespawnEvent가 제공되지 않은 과거 기록에 한해 vanilla respawn_radius 범위의 안전 지점을 찾는다.
        for (int attempt = 0; attempt < 128; attempt++) {
            int x = centerX + (radius == 0 ? 0 : ThreadLocalRandom.current().nextInt(-radius, radius + 1));
            int z = centerZ + (radius == 0 ? 0 : ThreadLocalRandom.current().nextInt(-radius, radius + 1));
            var floor = world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            int y = floor.getY() + 1;
            if (floor.getType().isSolid()
                    && world.getBlockAt(x, y, z).isPassable()
                    && world.getBlockAt(x, y + 1, z).isPassable()) {
                return new Location(world, x + 0.5, y, z + 0.5,
                        worldSpawn.getYaw(), worldSpawn.getPitch());
            }
        }

        int x = worldSpawn.getBlockX();
        int z = worldSpawn.getBlockZ();
        var floor = world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        return new Location(world, x + 0.5, floor.getY() + 1, z + 0.5,
                worldSpawn.getYaw(), worldSpawn.getPitch());
    }

    private void cancelDeathCountdown(UUID playerId) {
        BukkitTask task = deathCountdownTasks.remove(playerId);
        if (task != null) task.cancel();
    }

    private void cancelAllDeathCountdowns() {
        for (BukkitTask task : deathCountdownTasks.values()) task.cancel();
        deathCountdownTasks.clear();
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        discoverCustomRecipes(player);
        UUID playerId = player.getUniqueId();

        if (isGameOver() && forceAllSpectatorsOnGameOver && !pendingRevivals.containsKey(playerId)) {
            if (player.isDead()) {
                pendingRevivals.put(playerId, new RevivalEntry(false, null));
            } else {
                pendingRevivals.put(playerId,
                        new RevivalEntry(false, SavedPosition.from(player.getLocation()), true,
                                player.getGameMode() == GameMode.SPECTATOR
                                        ? GameMode.SURVIVAL : player.getGameMode()));
            }
            savePendingRevivals();
        }

        RevivalEntry entry = pendingRevivals.get(playerId);
        if (entry != null && entry.forcedAlive && player.isDead()) {
            // 플러그인이 꺼져 있는 동안 사망한 플레이어가 재접속한 경우 사망 대기자로 전환한다.
            pendingRevivals.remove(playerId);
            pendingRevivals.put(playerId, new RevivalEntry(entry.funded, null));
            savePendingRevivals();
            entry = pendingRevivals.get(playerId);
        }
        if (entry != null && RevivalAllocator.shouldRestoreForcedSpectator(
                entry.forcedAlive, entry.funded, forceAllSpectatorsOnGameOver)) {
            restoreForcedSpectator(player);
            return;
        }

        if (entry != null) {
            waitingForRevivalWorld.remove(playerId);
            int funded = remainingLives > 0 ? fundPendingRevivals() : 0;
            if (funded > 0) {
                updateActionBar();
                savePendingRevivals();
            }
            preparePendingPlayer(player);
        }
    }

    @EventHandler
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        if (completingRevivals.contains(playerId)) return;

        boolean pending = pendingRevivals.containsKey(playerId);
        boolean allSpectatorsRequired = isGameOver() && forceAllSpectatorsOnGameOver;
        if ((pending || allSpectatorsRequired) && event.getNewGameMode() != GameMode.SPECTATOR) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(PREFIX + ChatColor.RED
                    + "부활 카운트다운이 끝날 때까지 관전 모드를 유지해야 합니다.");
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
            case "gameover": {
                if (args.length == 1 || (args.length == 2 && args[1].equalsIgnoreCase("status"))) {
                    sender.sendMessage(PREFIX + ChatColor.WHITE + "게임 종료 시 관전 방식: "
                            + (forceAllSpectatorsOnGameOver ? ChatColor.YELLOW + "전체 관전" : ChatColor.GREEN + "사망자만 관전"));
                    if (remainingLives <= 0 && !gameOverTriggered) {
                        sender.sendMessage(PREFIX + ChatColor.GRAY
                                + "목숨이 0개입니다. 추가 사망이 발생해야 게임이 종료됩니다.");
                    } else if (gameOverTriggered) {
                        sender.sendMessage(PREFIX + ChatColor.RED + "게임 종료가 확정된 상태입니다.");
                    }
                    sender.sendMessage(PREFIX + ChatColor.GRAY + "변경: /lives gameover <dead|all>");
                    return true;
                }
                if (args.length != 2) {
                    sender.sendMessage(PREFIX + ChatColor.YELLOW + "사용법: /lives gameover <dead|all>");
                    return true;
                }

                String mode = args[1].toLowerCase(Locale.ROOT);
                if (!mode.equals("dead") && !mode.equals("all")) {
                    sender.sendMessage(PREFIX + ChatColor.RED + "모드는 dead 또는 all만 사용할 수 있습니다.");
                    return true;
                }

                forceAllSpectatorsOnGameOver = mode.equals("all");
                getConfig().set("game-over.force-all-spectators", forceAllSpectatorsOnGameOver);
                saveConfig();

                if (forceAllSpectatorsOnGameOver && isGameOver()) {
                    forceOnlinePlayersToSpectator();
                } else if (!forceAllSpectatorsOnGameOver) {
                    restoreOnlineForcedSpectators();
                }

                Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW
                        + (forceAllSpectatorsOnGameOver
                        ? "목숨이 0개인 상태에서 추가 사망이 발생하면 모든 플레이어가 관전 모드로 전환됩니다."
                        : "목숨이 0개인 상태에서 사망한 플레이어만 관전 모드로 전환됩니다."));
                return true;
            }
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
                    int funded = setLives(amount);
                    Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW
                            + "공유 목숨이 " + remainingLives + "개로 설정됐습니다. ("
                            + oldAmount + " → " + remainingLives + ")"
                            + (funded > 0 ? " 부활 대기자 " + funded + "명에게 부활권을 배정했습니다." : ""));
                } else if (action.equals("add")) {
                    int funded = setLives((int) Math.min(Integer.MAX_VALUE, (long) remainingLives + amount));
                    Bukkit.broadcastMessage(PREFIX + ChatColor.GREEN
                            + "공유 목숨 " + amount + "개가 추가됐습니다. ("
                            + oldAmount + " → " + remainingLives + ")"
                            + (funded > 0 ? " 부활 대기자 " + funded + "명에게 부활권을 배정했습니다." : ""));
                } else {
                    int funded = setLives((int) Math.max(0L, (long) remainingLives - amount));
                    Bukkit.broadcastMessage(PREFIX + ChatColor.RED
                            + "공유 목숨 " + amount + "개가 차감됐습니다. ("
                            + oldAmount + " → " + remainingLives + ")"
                            + (funded > 0 ? " 부활 대기자 " + funded + "명에게 부활권을 배정했습니다." : ""));
                }
                return true;
            }
            case "reset": {
                int oldAmount = remainingLives;
                int startingLives = Math.max(0,
                        getConfig().getInt("starting-lives", StartingLivesDefaults.DEFAULT_LIVES));
                int funded = setLives(startingLives);
                Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW
                        + "공유 목숨이 초기화됐습니다. (" + oldAmount + " → " + remainingLives + ")"
                        + (funded > 0 ? " 부활 대기자 " + funded + "명에게 부활권을 배정했습니다." : ""));
                return true;
            }
            case "reload": {
                int oldAmount = remainingLives;
                flushPendingRevivals();
                cancelAllDeathCountdowns();
                completingRevivals.clear();
                loadSettings();
                Bukkit.broadcastMessage(PREFIX + ChatColor.YELLOW
                        + "공유 목숨 설정이 다시 불러와졌습니다. 현재 목숨: "
                        + oldAmount + " → " + remainingLives + "개입니다.");
                Bukkit.getScheduler().runTask(this, this::resumePendingRevivals);
                return true;
            }
            default:
                sender.sendMessage(PREFIX + ChatColor.YELLOW
                        + "사용법: /lives [set/add/remove/reset/reload/gameover]");
                return true;
        }
    }

    private void sendStatus(CommandSender sender) {
        sender.sendMessage(PREFIX + ChatColor.WHITE + "남은 공유 목숨: " + ChatColor.GREEN + remainingLives + "개");
        sender.sendMessage(PREFIX + ChatColor.GRAY + "사망 시 차감: " + deathCost + "개");
        sender.sendMessage(PREFIX + ChatColor.GRAY + "게임 종료 시 관전: "
                + (forceAllSpectatorsOnGameOver ? "전체 플레이어" : "사망한 플레이어만"));
        if (remainingLives <= 0 && !gameOverTriggered) {
            sender.sendMessage(PREFIX + ChatColor.GRAY + "추가 사망이 발생해야 게임이 종료됩니다.");
        } else if (gameOverTriggered) {
            sender.sendMessage(PREFIX + ChatColor.RED + "게임 종료가 확정된 상태입니다.");
        }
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
            return filter(List.of("set", "add", "remove", "reset", "reload", "gameover"), args[0]);
        }
        if (args.length == 2) {
            String action = args[0].toLowerCase(Locale.ROOT);
            if (action.equals("set") || action.equals("add") || action.equals("remove")) {
                return filter(List.of("1", "2", "3"), args[1]);
            }
            if (action.equals("gameover")) {
                return filter(List.of("dead", "all", "status"), args[1]);
            }
        }
        return Collections.emptyList();
    }

    private List<String> filter(List<String> options, String prefix) {
        String lowerPrefix = prefix.toLowerCase(Locale.ROOT);
        return options.stream().filter(option -> option.startsWith(lowerPrefix)).toList();
    }
}