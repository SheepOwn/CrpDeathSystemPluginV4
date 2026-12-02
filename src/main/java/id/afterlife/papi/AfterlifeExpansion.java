package id.afterlife.papi;

import id.afterlife.AfterlifePlugin;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class AfterlifeExpansion extends PlaceholderExpansion {

    private final AfterlifePlugin plugin;
    private final String identifier;

    public AfterlifeExpansion(AfterlifePlugin plugin, String identifier) {
        this.plugin = plugin;
        this.identifier = identifier;
    }

    @Override
    public @NotNull String getIdentifier() {
        return identifier;
    }

    @Override
    public @NotNull String getAuthor() {
        return "AfterlifeDev";
    }

    @Override
    public @NotNull String getVersion() {
        return "1.2.0";
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) return "";

        return switch (params.toLowerCase()) {
            case "deaths", "jumlah_mati" -> String.valueOf(plugin.getPlayerDataManager().getDeaths(player.getUniqueId()));
            case "time", "waktu" -> String.valueOf(plugin.getDeathSequenceManager().getRemainingAfterlifeSeconds(player.getUniqueId()));
            case "corpse_loc", "lokasi_mayat" -> plugin.getPlayerDataManager().getLastCorpseLocation(player.getUniqueId());
            default -> null;
        };
    }
}
