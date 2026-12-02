package id.afterlife.data;

import id.afterlife.AfterlifePlugin;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class PlayerDataManager {

    private final AfterlifePlugin plugin;
    private final File file;
    private YamlConfiguration config;
    private final Map<UUID, Integer> deathCounts = new HashMap<>();
    private final Map<UUID, String> lastCorpseLocations = new HashMap<>();
    private final Map<UUID, Integer> savedAfterlifeSeconds = new HashMap<>();
    private final Map<UUID, String> pendingRevives = new HashMap<>();

    public PlayerDataManager(AfterlifePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
        load();
    }

    public void load() {
        if (!file.exists()) {
            try {
                file.getParentFile().mkdirs();
                file.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().severe("Gagal membuat file data.yml: " + e.getMessage());
            }
        }
        config = YamlConfiguration.loadConfiguration(file);
        deathCounts.clear();
        savedAfterlifeSeconds.clear();
        pendingRevives.clear();

        if (config.isConfigurationSection("deaths")) {
            for (String key : config.getConfigurationSection("deaths").getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(key);
                    deathCounts.put(uuid, config.getInt("deaths." + key, 0));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }

        if (config.isConfigurationSection("afterlife-remaining")) {
            for (String key : config.getConfigurationSection("afterlife-remaining").getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(key);
                    int sec = config.getInt("afterlife-remaining." + key, 0);
                    if (sec > 0) {
                        savedAfterlifeSeconds.put(uuid, sec);
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
        }

        if (config.isConfigurationSection("pending-revive")) {
            for (String key : config.getConfigurationSection("pending-revive").getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(key);
                    String admin = config.getString("pending-revive." + key, "Admin");
                    pendingRevives.put(uuid, admin);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }

    public void save() {
        config.set("deaths", null);
        for (Map.Entry<UUID, Integer> entry : deathCounts.entrySet()) {
            config.set("deaths." + entry.getKey().toString(), entry.getValue());
        }

        config.set("afterlife-remaining", null);
        for (Map.Entry<UUID, Integer> entry : savedAfterlifeSeconds.entrySet()) {
            if (entry.getValue() > 0) {
                config.set("afterlife-remaining." + entry.getKey().toString(), entry.getValue());
            }
        }

        config.set("pending-revive", null);
        for (Map.Entry<UUID, String> entry : pendingRevives.entrySet()) {
            config.set("pending-revive." + entry.getKey().toString(), entry.getValue());
        }

        try {
            config.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Gagal menyimpan data.yml: " + e.getMessage());
        }
    }

    public int getDeaths(UUID uuid) {
        return deathCounts.getOrDefault(uuid, 0);
    }

    public void setDeaths(UUID uuid, int amount) {
        int safeAmount = Math.max(0, amount);
        deathCounts.put(uuid, safeAmount);
        config.set("deaths." + uuid.toString(), safeAmount);
        save();
    }

    public void incrementDeaths(UUID uuid) {
        setDeaths(uuid, getDeaths(uuid) + 1);
    }

    public void setLastCorpseLocation(UUID uuid, Location loc) {
        if (loc == null || loc.getWorld() == null) {
            lastCorpseLocations.remove(uuid);
            return;
        }
        String formatted = loc.getWorld().getName() + " (" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + ")";
        lastCorpseLocations.put(uuid, formatted);
    }

    public String getLastCorpseLocation(UUID uuid) {
        return lastCorpseLocations.getOrDefault(uuid, "-");
    }

    public int getSavedAfterlifeSeconds(UUID uuid) {
        return savedAfterlifeSeconds.getOrDefault(uuid, 0);
    }

    public void setSavedAfterlifeSeconds(UUID uuid, int seconds, boolean saveNow) {
        if (seconds <= 0) {
            savedAfterlifeSeconds.remove(uuid);
            config.set("afterlife-remaining." + uuid.toString(), null);
        } else {
            savedAfterlifeSeconds.put(uuid, seconds);
            config.set("afterlife-remaining." + uuid.toString(), seconds);
        }
        if (saveNow) {
            save();
        }
    }

    public Set<UUID> getAllSavedAfterlifeUuids() {
        return new HashSet<>(savedAfterlifeSeconds.keySet());
    }

    public void setPendingRevive(UUID uuid, String adminName) {
        pendingRevives.put(uuid, adminName);
        savedAfterlifeSeconds.remove(uuid);
        config.set("pending-revive." + uuid.toString(), adminName);
        config.set("afterlife-remaining." + uuid.toString(), null);
        save();
    }

    public String consumePendingRevive(UUID uuid) {
        String admin = pendingRevives.remove(uuid);
        if (admin != null) {
            config.set("pending-revive." + uuid.toString(), null);
            save();
        }
        return admin;
    }
}
