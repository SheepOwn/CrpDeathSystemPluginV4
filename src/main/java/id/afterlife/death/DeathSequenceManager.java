package id.afterlife.death;

import id.afterlife.AfterlifePlugin;
import id.afterlife.corpse.CorpseData;
import io.papermc.paper.entity.TeleportFlag;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class DeathSequenceManager implements Listener {

    private final AfterlifePlugin plugin;
    private final Set<UUID> dyingPlayers = new HashSet<>();
    private final Set<UUID> ascendingPlayers = new HashSet<>();
    private final Set<UUID> testModePlayers = new HashSet<>();
    private final Map<UUID, Integer> afterlifeRemainingSeconds = new HashMap<>();
    private final Map<UUID, Integer> afterlifeTotalSeconds = new HashMap<>();
    private final Map<UUID, BossBar> afterlifeBossBars = new HashMap<>();
    private final Map<UUID, Location> lastSafeLocations = new HashMap<>();
    private final Map<UUID, ItemStack[]> pendingInventories = new HashMap<>();
    private final Map<UUID, UUID> spawnedCorpseIds = new HashMap<>();

    public DeathSequenceManager(AfterlifePlugin plugin) {
        this.plugin = plugin;
        int defaultWait = Math.max(1, plugin.getConfig().getInt("afterlife-wait-seconds", 30));
        for (UUID uuid : plugin.getPlayerDataManager().getAllSavedAfterlifeUuids()) {
            int saved = plugin.getPlayerDataManager().getSavedAfterlifeSeconds(uuid);
            if (saved > 0) {
                afterlifeRemainingSeconds.put(uuid, saved);
                afterlifeTotalSeconds.put(uuid, Math.max(defaultWait, saved));
            }
        }
        startAfterlifeTimer();
    }

    public boolean isInDeathSequence(UUID uuid) {
        return dyingPlayers.contains(uuid) || ascendingPlayers.contains(uuid);
    }

    public int getRemainingAfterlifeSeconds(UUID uuid) {
        return afterlifeRemainingSeconds.getOrDefault(uuid, plugin.getPlayerDataManager().getSavedAfterlifeSeconds(uuid));
    }

    public Set<UUID> getTrackedAfterlifePlayers() {
        Set<UUID> all = new HashSet<>(afterlifeRemainingSeconds.keySet());
        all.addAll(dyingPlayers);
        all.addAll(ascendingPlayers);
        all.addAll(plugin.getPlayerDataManager().getAllSavedAfterlifeUuids());
        return all;
    }

    public void startTestDeathSequence(Player player) {
        testModePlayers.add(player.getUniqueId());
        beginDeathSequence(player, null, true);
    }

    private void hidePlayerFromOthers(Player dyingPlayer) {
        dyingPlayer.setCollidable(false);
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (!other.getUniqueId().equals(dyingPlayer.getUniqueId())) {
                other.hidePlayer(plugin, dyingPlayer);
            }
        }
    }

    private void showPlayerToOthers(Player player) {
        player.setCollidable(true);
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (!other.getUniqueId().equals(player.getUniqueId())) {
                other.showPlayer(plugin, player);
            }
        }
    }

    private BossBar.Color parseBossBarColor(String raw) {
        if (raw == null || raw.isBlank()) return BossBar.Color.BLUE;
        try {
            return BossBar.Color.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return BossBar.Color.BLUE;
        }
    }

    private BossBar.Overlay parseBossBarOverlay(String raw) {
        if (raw == null || raw.isBlank()) return BossBar.Overlay.PROGRESS;
        try {
            return BossBar.Overlay.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return BossBar.Overlay.PROGRESS;
        }
    }

    private void updateAfterlifeBossBar(Player player, int remainingSeconds) {
        UUID uuid = player.getUniqueId();
        if (!plugin.getConfig().getBoolean("bossbar.enabled", true)) {
            removeAfterlifeBossBar(player);
            return;
        }

        int defaultWait = Math.max(1, plugin.getConfig().getInt("afterlife-wait-seconds", 30));
        int totalSeconds = Math.max(1, afterlifeTotalSeconds.getOrDefault(uuid, Math.max(defaultWait, remainingSeconds)));
        float progress = Math.max(0.0f, Math.min(1.0f, (float) remainingSeconds / (float) totalSeconds));

        String rawTitle = plugin.getConfig().getString(
                "bossbar.title",
                "<aqua><bold>ALAM BAKA</bold> <gray>• <white>Hidup kembali dalam <yellow>{time} detik"
        );
        Component titleComponent = plugin.getMiniMessage().deserialize(
                rawTitle.replace("{time}", String.valueOf(Math.max(0, remainingSeconds)))
                        .replace("{total}", String.valueOf(totalSeconds))
        );
        BossBar.Color color = parseBossBarColor(plugin.getConfig().getString("bossbar.color", "BLUE"));
        BossBar.Overlay overlay = parseBossBarOverlay(plugin.getConfig().getString("bossbar.style", "PROGRESS"));

        BossBar bar = afterlifeBossBars.get(uuid);
        if (bar == null) {
            bar = BossBar.bossBar(titleComponent, progress, color, overlay);
            afterlifeBossBars.put(uuid, bar);
        } else {
            bar.name(titleComponent);
            bar.progress(progress);
            bar.color(color);
            bar.overlay(overlay);
        }
        player.showBossBar(bar);
    }

    private void removeAfterlifeBossBar(Player player) {
        UUID uuid = player.getUniqueId();
        BossBar bar = afterlifeBossBars.remove(uuid);
        afterlifeTotalSeconds.remove(uuid);
        if (bar != null && player.isOnline()) {
            player.hideBossBar(bar);
        }
    }

    public boolean forceRevive(OfflinePlayer targetOffline, String adminName) {
        UUID uuid = targetOffline.getUniqueId();
        Player target = targetOffline.getPlayer();

        if (target != null && target.isOnline()) {
            boolean wasDying = dyingPlayers.remove(uuid);
            boolean wasAscending = ascendingPlayers.remove(uuid);
            boolean wasInAfterlife = afterlifeRemainingSeconds.containsKey(uuid)
                    || plugin.getPlayerDataManager().getSavedAfterlifeSeconds(uuid) > 0;
            String afterlifeWorldName = plugin.getConfig().getString("afterlife-world", "Gladiator");
            boolean isInAfterlifeWorld = target.getWorld().getName().equalsIgnoreCase(afterlifeWorldName);

            if (!wasDying && !wasAscending && !wasInAfterlife && !isInAfterlifeWorld) {
                return false;
            }

            boolean isTest = testModePlayers.remove(uuid);
            showPlayerToOthers(target);
            removeAfterlifeBossBar(target);

            if (wasDying || wasAscending) {
                ItemStack[] saved = pendingInventories.remove(uuid);
                UUID corpseId = spawnedCorpseIds.remove(uuid);
                if (!isTest && saved != null) {
                    if (corpseId != null) {
                        plugin.getCorpseManager().removeCorpseById(corpseId);
                    }
                    target.getInventory().setContents(saved);
                }
            }

            afterlifeRemainingSeconds.remove(uuid);
            plugin.getPlayerDataManager().setSavedAfterlifeSeconds(uuid, 0, true);
            plugin.getPlayerDataManager().consumePendingRevive(uuid);

            if (wasInAfterlife || isInAfterlifeWorld) {
                respawnPlayerFromAfterlife(target);
            } else {
                target.clearTitle();
                target.getActivePotionEffects().forEach(effect -> target.removePotionEffect(effect.getType()));
                target.setGameMode(GameMode.SURVIVAL);
                double maxHealth = target.getAttribute(Attribute.MAX_HEALTH) != null
                        ? target.getAttribute(Attribute.MAX_HEALTH).getValue() : 20.0;
                target.setHealth(maxHealth);
                target.setFoodLevel(20);
                target.playSound(target.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.2f);
            }

            String msg = plugin.getConfig().getString("messages.revived-by-admin", "<green>Kamu dihidupkan kembali oleh {admin}!")
                    .replace("{admin}", adminName);
            if (!msg.isEmpty()) {
                target.sendMessage(plugin.getMiniMessage().deserialize(msg));
            }
            return true;
        } else {
            boolean hasSavedTimer = afterlifeRemainingSeconds.remove(uuid) != null
                    || plugin.getPlayerDataManager().getSavedAfterlifeSeconds(uuid) > 0;
            afterlifeTotalSeconds.remove(uuid);
            afterlifeBossBars.remove(uuid);
            if (!hasSavedTimer && !targetOffline.hasPlayedBefore()) {
                return false;
            }
            plugin.getPlayerDataManager().setPendingRevive(uuid, adminName);
            return true;
        }
    }

    private void setEyesClosed(Player player, boolean closed, int durationTicks) {
        if (closed) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, durationTicks, 1, false, false, false));
            player.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, durationTicks, 1, false, false, false));
        } else {
            player.removePotionEffect(PotionEffectType.BLINDNESS);
            player.removePotionEffect(PotionEffectType.DARKNESS);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFatalDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;

        if (isInDeathSequence(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }

        String afterlifeWorldName = plugin.getConfig().getString("afterlife-world", "Gladiator");
        if (player.getWorld().getName().equalsIgnoreCase(afterlifeWorldName)) {
            if (player.getHealth() - event.getFinalDamage() <= 0) {
                event.setCancelled(true);
                player.setHealth(20.0);
                player.teleport(plugin.getAfterlifeSpawn(player.getWorld()));
            }
            return;
        }

        if (player.getHealth() - event.getFinalDamage() > 0) {
            return;
        }

        if (player.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING ||
            player.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING) {
            return;
        }

        event.setCancelled(true);
        beginDeathSequence(player, event, false);
    }

    private void beginDeathSequence(Player player, EntityDamageEvent fatalEvent, boolean isTestMode) {
        UUID uuid = player.getUniqueId();
        dyingPlayers.add(uuid);

        Location deathVisualLoc = player.getLocation().clone();

        hidePlayerFromOthers(player);
        if (deathVisualLoc.getWorld() != null) {
            deathVisualLoc.getWorld().playSound(deathVisualLoc, Sound.ENTITY_PLAYER_DEATH, 1.0f, 1.0f);
            for (Player other : deathVisualLoc.getWorld().getPlayers()) {
                if (!other.getUniqueId().equals(uuid)) {
                    other.spawnParticle(Particle.POOF, deathVisualLoc.clone().add(0, 0.9, 0), 20, 0.35, 0.5, 0.35, 0.05);
                }
            }
        }

        if (!isTestMode) {
            plugin.getPlayerDataManager().incrementDeaths(uuid);
            ItemStack[] contents = player.getInventory().getContents().clone();
            Location safeDeathLoc = resolveSafeCorpseLocation(player);
            player.getInventory().clear();

            pendingInventories.put(uuid, contents);
            CorpseData corpse = plugin.getCorpseManager().createCorpse(player, safeDeathLoc, contents);
            if (corpse != null) {
                spawnedCorpseIds.put(uuid, corpse.getCorpseId());
            }

            if (plugin.getConfig().getBoolean("broadcast-death-message", true)) {
                broadcastVanillaStyleDeathMessage(player, fatalEvent);
            }
        }

        player.setHealth(20.0);
        player.setFoodLevel(20);
        player.setFireTicks(0);
        player.getActivePotionEffects().forEach(effect -> player.removePotionEffect(effect.getType()));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 300, 10, false, false, false));

        String hint = plugin.getConfig().getString("messages.give-up-hint", "");
        if (!hint.isEmpty()) {
            player.sendMessage(plugin.getMiniMessage().deserialize(hint));
        }

        int blinkSeconds = plugin.getConfig().getInt("blink-duration-seconds", 5);
        int maxBlinkTicks = Math.max(20, blinkSeconds * 20);
        int giveUpTicksRequired = plugin.getConfig().getInt("give-up-hold-seconds", 3) * 20;

        new BukkitRunnable() {
            int ticks = 0;
            int sneakTicks = 0;
            int nextToggleTick = 0;
            boolean eyesClosed = false;
            int closedDuration = 14;
            int openDuration = 14;

            @Override
            public void run() {
                if (!player.isOnline() || !dyingPlayers.contains(uuid)) {
                    cancel();
                    return;
                }

                if (player.isSneaking()) {
                    sneakTicks++;
                    int filled = Math.min(10, (sneakTicks * 10) / giveUpTicksRequired);
                    String bar = "■".repeat(filled) + "□".repeat(10 - filled);
                    String progMsg = plugin.getConfig().getString("messages.give-up-progress", "<red>Menyerah: {bar}")
                            .replace("{bar}", bar);
                    player.sendActionBar(plugin.getMiniMessage().deserialize(progMsg));

                    if (sneakTicks >= giveUpTicksRequired) {
                        cancel();
                        beginAscentToClouds(player, isTestMode);
                        return;
                    }
                } else {
                    sneakTicks = 0;
                }

                if (ticks >= nextToggleTick) {
                    eyesClosed = !eyesClosed;
                    if (eyesClosed) {
                        setEyesClosed(player, true, closedDuration + 6);
                        player.playSound(player.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1.0f, 0.85f);
                        nextToggleTick = ticks + closedDuration;
                        closedDuration = Math.min(24, closedDuration + 3);
                    } else {
                        setEyesClosed(player, false, 0);
                        nextToggleTick = ticks + openDuration;
                        openDuration = Math.max(6, openDuration - 4);
                    }
                }

                ticks++;
                if (ticks >= maxBlinkTicks) {
                    cancel();
                    beginAscentToClouds(player, isTestMode);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void beginAscentToClouds(Player player, boolean isTestMode) {
        UUID uuid = player.getUniqueId();
        dyingPlayers.remove(uuid);
        ascendingPlayers.add(uuid);

        pendingInventories.remove(uuid);
        spawnedCorpseIds.remove(uuid);

        int ascentSeconds = plugin.getConfig().getInt("ascent-duration-seconds", 3);
        int totalAscentTicks = ascentSeconds * 20;
        double speed = plugin.getConfig().getDouble("ascent-speed", 0.35);

        setEyesClosed(player, true, totalAscentTicks + 40);
        player.playSound(player.getLocation(), Sound.PARTICLE_SOUL_ESCAPE, 1.2f, 0.7f);

        Location startLoc = player.getLocation().clone();
        ArmorStand carrier = startLoc.getWorld().spawn(startLoc, ArmorStand.class, stand -> {
            stand.setInvisible(true);
            stand.setGravity(false);
            stand.setMarker(true);
            stand.setInvulnerable(true);
            stand.setPersistent(false);
        });
        carrier.addPassenger(player);

        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (!player.isOnline() || !ascendingPlayers.contains(uuid)) {
                    carrier.removePassenger(player);
                    carrier.remove();
                    ascendingPlayers.remove(uuid);
                    cancel();
                    return;
                }

                Location current = carrier.getLocation();
                player.spawnParticle(Particle.CLOUD, current.clone().add(0, 0.5, 0), 8, 0.4, 0.2, 0.4, 0.02);
                player.spawnParticle(Particle.SOUL, current.clone().add(0, 0.3, 0), 3, 0.3, 0.2, 0.3, 0.02);

                carrier.teleport(current.add(0, speed, 0), TeleportFlag.EntityState.RETAIN_PASSENGERS);

                ticks++;
                if (ticks >= totalAscentTicks) {
                    carrier.removePassenger(player);
                    carrier.remove();
                    ascendingPlayers.remove(uuid);
                    sendToAfterlifeWorld(player);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void sendToAfterlifeWorld(Player player) {
        showPlayerToOthers(player);

        String worldName = plugin.getConfig().getString("afterlife-world", "Gladiator");
        World afterlifeWorld = Bukkit.getWorld(worldName);
        if (afterlifeWorld == null) {
            plugin.getLogger().warning("World '" + worldName + "' tidak ditemukan! Pemain di-respawn ke world utama.");
            respawnPlayerFromAfterlife(player);
            return;
        }

        player.getActivePotionEffects().forEach(effect -> player.removePotionEffect(effect.getType()));
        player.setGameMode(GameMode.ADVENTURE);
        player.teleport(plugin.getAfterlifeSpawn(afterlifeWorld));
        player.playSound(player.getLocation(), Sound.AMBIENT_SOUL_SAND_VALLEY_MOOD, 1.0f, 1.0f);

        int waitSeconds = Math.max(1, plugin.getConfig().getInt("afterlife-wait-seconds", 30));
        afterlifeRemainingSeconds.put(player.getUniqueId(), waitSeconds);
        afterlifeTotalSeconds.put(player.getUniqueId(), waitSeconds);
        plugin.getPlayerDataManager().setSavedAfterlifeSeconds(player.getUniqueId(), waitSeconds, true);

        updateAfterlifeBossBar(player, waitSeconds);

        String msg = plugin.getConfig().getString("messages.sent-to-afterlife", "")
                .replace("{time}", String.valueOf(waitSeconds));
        if (!msg.isEmpty()) {
            player.sendMessage(plugin.getMiniMessage().deserialize(msg));
        }
    }

    private void respawnPlayerFromAfterlife(Player player) {
        UUID uuid = player.getUniqueId();
        afterlifeRemainingSeconds.remove(uuid);
        removeAfterlifeBossBar(player);
        plugin.getPlayerDataManager().setSavedAfterlifeSeconds(uuid, 0, true);
        testModePlayers.remove(uuid);
        showPlayerToOthers(player);
        player.clearTitle();
        player.getActivePotionEffects().forEach(effect -> player.removePotionEffect(effect.getType()));

        Location respawnLoc = player.getRespawnLocation();
        if (respawnLoc == null) {
            String mainWorldName = plugin.getConfig().getString("respawn-world", "world");
            World mainWorld = Bukkit.getWorld(mainWorldName);
            respawnLoc = (mainWorld != null) ? mainWorld.getSpawnLocation() : Bukkit.getWorlds().get(0).getSpawnLocation();
        }

        player.setGameMode(GameMode.SURVIVAL);
        double maxHealth = player.getAttribute(Attribute.MAX_HEALTH) != null
                ? player.getAttribute(Attribute.MAX_HEALTH).getValue() : 20.0;
        player.setHealth(maxHealth);
        player.setFoodLevel(20);
        player.teleport(respawnLoc);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.2f);

        String msg = plugin.getConfig().getString("messages.respawned", "");
        if (!msg.isEmpty()) {
            player.sendMessage(plugin.getMiniMessage().deserialize(msg));
        }
    }

    private void broadcastVanillaStyleDeathMessage(Player victim, EntityDamageEvent event) {
        String victimName = victim.getName();
        String text = victimName + " died";

        if (event instanceof EntityDamageByEntityEvent byEntity) {
            Entity damager = byEntity.getDamager();
            if (damager instanceof Player killer) {
                text = victimName + " was slain by " + killer.getName();
            } else if (damager instanceof Projectile proj) {
                ProjectileSource shooter = proj.getShooter();
                if (shooter instanceof Player killer) {
                    text = victimName + " was shot by " + killer.getName();
                } else if (shooter instanceof LivingEntity mob) {
                    text = victimName + " was shot by " + formatEntityName(mob);
                } else {
                    text = victimName + " was shot";
                }
            } else if (damager instanceof LivingEntity mob) {
                text = victimName + " was slain by " + formatEntityName(mob);
            } else {
                text = victimName + " was killed by " + formatEntityName(damager);
            }
        } else if (event != null) {
            text = switch (event.getCause()) {
                case FALL -> victimName + " fell from a high place";
                case DROWNING -> victimName + " drowned";
                case FIRE, FIRE_TICK -> victimName + " burned to death";
                case LAVA -> victimName + " tried to swim in lava";
                case SUFFOCATION -> victimName + " suffocated in a wall";
                case STARVATION -> victimName + " starved to death";
                case VOID -> victimName + " fell out of the world";
                case BLOCK_EXPLOSION, ENTITY_EXPLOSION -> victimName + " blew up";
                case LIGHTNING -> victimName + " was struck by lightning";
                case FREEZE -> victimName + " froze to death";
                case MAGIC, POISON, WITHER -> victimName + " was killed by magic";
                default -> victimName + " died";
            };
        }

        Bukkit.broadcast(Component.text(text, NamedTextColor.WHITE));
    }

    private String formatEntityName(Entity entity) {
        String raw = entity.getType().name().toLowerCase().replace('_', ' ');
        String[] words = raw.split(" ");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (!w.isEmpty()) {
                if (!sb.isEmpty()) sb.append(" ");
                sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
            }
        }
        return sb.toString();
    }

    private void startAfterlifeTimer() {
        new BukkitRunnable() {
            int saveCounter = 0;

            @Override
            public void run() {
                String worldName = plugin.getConfig().getString("afterlife-world", "Gladiator");
                int minY = plugin.getConfig().getInt("afterlife-min-y", 0);
                boolean pauseOffline = plugin.getConfig().getBoolean("pause-afterlife-timer-offline", true);
                boolean dirty = false;

                for (UUID uuid : new HashSet<>(afterlifeRemainingSeconds.keySet())) {
                    Player player = Bukkit.getPlayer(uuid);
                    boolean online = (player != null && player.isOnline());

                    if (!online && pauseOffline) {
                        continue;
                    }

                    if (online && player.getWorld().getName().equalsIgnoreCase(worldName) && player.getLocation().getY() < minY) {
                        player.teleport(plugin.getAfterlifeSpawn(player.getWorld()));
                    }

                    int remaining = afterlifeRemainingSeconds.getOrDefault(uuid, 0) - 1;
                    if (remaining <= 0) {
                        if (online) {
                            respawnPlayerFromAfterlife(player);
                        } else {
                            afterlifeRemainingSeconds.remove(uuid);
                            afterlifeTotalSeconds.remove(uuid);
                            afterlifeBossBars.remove(uuid);
                            plugin.getPlayerDataManager().setPendingRevive(uuid, "Sistem");
                        }
                    } else {
                        afterlifeRemainingSeconds.put(uuid, remaining);
                        plugin.getPlayerDataManager().setSavedAfterlifeSeconds(uuid, remaining, false);
                        dirty = true;
                        if (online) {
                            updateAfterlifeBossBar(player, remaining);
                            String bar = plugin.getConfig().getString("messages.afterlife-countdown", "<gray>Hidup kembali dalam: <yellow>{time}d");
                            if (!bar.isEmpty()) {
                                player.sendActionBar(plugin.getMiniMessage().deserialize(
                                        bar.replace("{time}", String.valueOf(remaining))
                                ));
                            }
                        }
                    }
                }

                saveCounter++;
                if (dirty && saveCounter >= 5) {
                    plugin.getPlayerDataManager().save();
                    saveCounter = 0;
                }
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    private Location resolveSafeCorpseLocation(Player player) {
        Location loc = player.getLocation().clone();
        World world = loc.getWorld();

        if (world != null && (loc.getY() < world.getMinHeight() || loc.getBlock().getType() == Material.LAVA)) {
            Location lastSafe = lastSafeLocations.get(player.getUniqueId());
            if (lastSafe != null && lastSafe.getWorld() != null) {
                return lastSafe.clone();
            }
            loc.setY(Math.max(world.getMinHeight() + 1, world.getHighestBlockYAt(loc) + 1));
            return loc;
        }

        if (world != null) {
            Block below = loc.clone().subtract(0, 0.2, 0).getBlock();
            while (loc.getY() > world.getMinHeight() && !below.getType().isSolid()) {
                loc.subtract(0, 1, 0);
                below = loc.clone().subtract(0, 0.2, 0).getBlock();
            }
        }
        return loc;
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        if (dyingPlayers.contains(uuid)) {
            if (event.getFrom().getX() != event.getTo().getX() || event.getFrom().getZ() != event.getTo().getZ()) {
                Location fixed = event.getFrom().clone();
                fixed.setYaw(event.getTo().getYaw());
                fixed.setPitch(event.getTo().getPitch());
                event.setTo(fixed);
            }
            return;
        }

        String afterlifeWorldName = plugin.getConfig().getString("afterlife-world", "Gladiator");
        if (!player.getWorld().getName().equalsIgnoreCase(afterlifeWorldName)) {
            Block under = player.getLocation().clone().subtract(0, 0.5, 0).getBlock();
            if (under.getType().isSolid() && player.getLocation().getBlock().getType() != Material.LAVA) {
                lastSafeLocations.put(uuid, player.getLocation().clone());
            }
        }
    }

    @EventHandler
    public void onMobTarget(EntityTargetEvent event) {
        if (event.getTarget() instanceof Player player && isInDeathSequence(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onCommandDuringAfterlife(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("crpdeath.admin")) return;

        UUID uuid = player.getUniqueId();
        String afterlifeWorldName = plugin.getConfig().getString("afterlife-world", "Gladiator");
        if (isInDeathSequence(uuid)
                || afterlifeRemainingSeconds.containsKey(uuid)
                || player.getWorld().getName().equalsIgnoreCase(afterlifeWorldName)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onCombatLogQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        testModePlayers.remove(uuid);
        pendingInventories.remove(uuid);
        spawnedCorpseIds.remove(uuid);

        BossBar oldBar = afterlifeBossBars.remove(uuid);
        if (oldBar != null) {
            player.hideBossBar(oldBar);
        }

        boolean wasDying = dyingPlayers.remove(uuid);
        boolean wasAscending = ascendingPlayers.remove(uuid);

        if (wasDying || wasAscending) {
            showPlayerToOthers(player);
            int waitSeconds = Math.max(1, plugin.getConfig().getInt("afterlife-wait-seconds", 30));
            afterlifeRemainingSeconds.put(uuid, waitSeconds);
            afterlifeTotalSeconds.put(uuid, waitSeconds);
            plugin.getPlayerDataManager().setSavedAfterlifeSeconds(uuid, waitSeconds, true);

            String worldName = plugin.getConfig().getString("afterlife-world", "Gladiator");
            World afterlifeWorld = Bukkit.getWorld(worldName);
            if (afterlifeWorld != null) {
                player.setGameMode(GameMode.ADVENTURE);
                player.teleport(plugin.getAfterlifeSpawn(afterlifeWorld));
            }
        } else if (afterlifeRemainingSeconds.containsKey(uuid)) {
            int rem = afterlifeRemainingSeconds.get(uuid);
            plugin.getPlayerDataManager().setSavedAfterlifeSeconds(uuid, rem, true);
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        for (UUID seqUuid : dyingPlayers) {
            Player seqPlayer = Bukkit.getPlayer(seqUuid);
            if (seqPlayer != null && seqPlayer.isOnline()) {
                player.hidePlayer(plugin, seqPlayer);
            }
        }
        for (UUID seqUuid : ascendingPlayers) {
            Player seqPlayer = Bukkit.getPlayer(seqUuid);
            if (seqPlayer != null && seqPlayer.isOnline()) {
                player.hidePlayer(plugin, seqPlayer);
            }
        }

        String pendingAdmin = plugin.getPlayerDataManager().consumePendingRevive(uuid);
        if (pendingAdmin != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline()) return;
                respawnPlayerFromAfterlife(player);
                if (!pendingAdmin.equals("Sistem")) {
                    String msg = plugin.getConfig().getString("messages.revived-by-admin", "<green>Kamu dihidupkan kembali oleh {admin}!")
                            .replace("{admin}", pendingAdmin);
                    if (!msg.isEmpty()) {
                        player.sendMessage(plugin.getMiniMessage().deserialize(msg));
                    }
                }
            }, 5L);
            return;
        }

        int savedRemaining = afterlifeRemainingSeconds.getOrDefault(uuid, plugin.getPlayerDataManager().getSavedAfterlifeSeconds(uuid));
        String worldName = plugin.getConfig().getString("afterlife-world", "Gladiator");
        boolean inAfterlifeWorld = player.getWorld().getName().equalsIgnoreCase(worldName);

        if (savedRemaining > 0 || inAfterlifeWorld) {
            int defaultWait = Math.max(1, plugin.getConfig().getInt("afterlife-wait-seconds", 30));
            int finalRemaining = savedRemaining > 0 ? savedRemaining : defaultWait;
            afterlifeRemainingSeconds.put(uuid, finalRemaining);
            afterlifeTotalSeconds.putIfAbsent(uuid, Math.max(defaultWait, finalRemaining));
            plugin.getPlayerDataManager().setSavedAfterlifeSeconds(uuid, finalRemaining, true);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline()) return;
                player.getActivePotionEffects().forEach(effect -> player.removePotionEffect(effect.getType()));
                player.setGameMode(GameMode.ADVENTURE);
                World afterlifeWorld = Bukkit.getWorld(worldName);
                if (afterlifeWorld != null && !player.getWorld().equals(afterlifeWorld)) {
                    player.teleport(plugin.getAfterlifeSpawn(afterlifeWorld));
                }
                updateAfterlifeBossBar(player, finalRemaining);
                String msg = plugin.getConfig().getString("messages.sent-to-afterlife", "")
                        .replace("{time}", String.valueOf(finalRemaining));
                if (!msg.isEmpty()) {
                    player.sendMessage(plugin.getMiniMessage().deserialize(msg));
                }
            }, 5L);
        }
    }

    public void shutdown() {
        for (UUID uuid : dyingPlayers) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) showPlayerToOthers(p);
        }
        for (UUID uuid : ascendingPlayers) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) showPlayerToOthers(p);
        }
        for (Map.Entry<UUID, BossBar> entry : afterlifeBossBars.entrySet()) {
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p != null && p.isOnline()) {
                p.hideBossBar(entry.getValue());
            }
        }
        for (Map.Entry<UUID, Integer> entry : afterlifeRemainingSeconds.entrySet()) {
            plugin.getPlayerDataManager().setSavedAfterlifeSeconds(entry.getKey(), entry.getValue(), false);
        }
        plugin.getPlayerDataManager().save();
        dyingPlayers.clear();
        ascendingPlayers.clear();
        testModePlayers.clear();
        afterlifeRemainingSeconds.clear();
        afterlifeTotalSeconds.clear();
        afterlifeBossBars.clear();
    }
}
