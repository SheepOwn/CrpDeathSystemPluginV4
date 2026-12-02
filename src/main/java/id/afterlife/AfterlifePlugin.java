package id.afterlife;

import id.afterlife.command.CrpDeathCommand;
import id.afterlife.corpse.CorpseManager;
import id.afterlife.data.PlayerDataManager;
import id.afterlife.death.DeathSequenceManager;
import id.afterlife.papi.AfterlifeExpansion;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class AfterlifePlugin extends JavaPlugin {

    private static AfterlifePlugin instance;
    private PlayerDataManager playerDataManager;
    private CorpseManager corpseManager;
    private DeathSequenceManager deathSequenceManager;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        this.playerDataManager = new PlayerDataManager(this);
        this.corpseManager = new CorpseManager(this);
        this.deathSequenceManager = new DeathSequenceManager(this);

        Bukkit.getPluginManager().registerEvents(corpseManager, this);
        Bukkit.getPluginManager().registerEvents(deathSequenceManager, this);

        PluginCommand mainCmd = getCommand("crpdeath");
        if (mainCmd != null) {
            CrpDeathCommand executor = new CrpDeathCommand(this);
            mainCmd.setExecutor(executor);
            mainCmd.setTabCompleter(executor);
        }

        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new AfterlifeExpansion(this, "afterlife").register();
            new AfterlifeExpansion(this, "crpdeath").register();
            getLogger().info("PlaceholderAPI terhubung! Placeholder aktif: %crpdeath_deaths%, %crpdeath_time%, %crpdeath_corpse_loc%");
        }

        getLogger().info("AfterlifeCorpse v1.2.0 (Native Paper API) berhasil diaktifkan!");
    }

    @Override
    public void onDisable() {
        if (deathSequenceManager != null) {
            deathSequenceManager.shutdown();
        }
        if (corpseManager != null) {
            corpseManager.cleanupAll();
        }
        if (playerDataManager != null) {
            playerDataManager.save();
        }
    }

    public void setAfterlifeSpawn(Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        getConfig().set("afterlife-world", loc.getWorld().getName());
        getConfig().set("afterlife-spawn.world", loc.getWorld().getName());
        getConfig().set("afterlife-spawn.x", loc.getX());
        getConfig().set("afterlife-spawn.y", loc.getY());
        getConfig().set("afterlife-spawn.z", loc.getZ());
        getConfig().set("afterlife-spawn.yaw", (double) loc.getYaw());
        getConfig().set("afterlife-spawn.pitch", (double) loc.getPitch());
        saveConfig();
        loc.getWorld().setSpawnLocation(loc);
    }

    public Location getAfterlifeSpawn(World fallbackWorld) {
        String worldName = getConfig().getString("afterlife-spawn.world", fallbackWorld.getName());
        World world = Bukkit.getWorld(worldName);
        if (world != null && getConfig().contains("afterlife-spawn.x")) {
            double x = getConfig().getDouble("afterlife-spawn.x");
            double y = getConfig().getDouble("afterlife-spawn.y");
            double z = getConfig().getDouble("afterlife-spawn.z");
            float yaw = (float) getConfig().getDouble("afterlife-spawn.yaw", 0.0);
            float pitch = (float) getConfig().getDouble("afterlife-spawn.pitch", 0.0);
            return new Location(world, x, y, z, yaw, pitch);
        }
        return fallbackWorld.getSpawnLocation();
    }

    public static AfterlifePlugin getInstance() {
        return instance;
    }

    public PlayerDataManager getPlayerDataManager() {
        return playerDataManager;
    }

    public CorpseManager getCorpseManager() {
        return corpseManager;
    }

    public DeathSequenceManager getDeathSequenceManager() {
        return deathSequenceManager;
    }

    public MiniMessage getMiniMessage() {
        return miniMessage;
    }
}
