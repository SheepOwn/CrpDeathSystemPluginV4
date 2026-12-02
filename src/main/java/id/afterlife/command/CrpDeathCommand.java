package id.afterlife.command;

import id.afterlife.AfterlifePlugin;
import id.afterlife.corpse.CorpseData;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class CrpDeathCommand implements CommandExecutor, TabCompleter {

    private final AfterlifePlugin plugin;
    private final MiniMessage mm;

    public CrpDeathCommand(AfterlifePlugin plugin) {
        this.plugin = plugin;
        this.mm = plugin.getMiniMessage();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase();

        switch (sub) {
            case "locate", "corpse" -> {
                if (!sender.hasPermission("crpdeath.locate")) {
                    sendNoPerm(sender);
                    return true;
                }
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(mm.deserialize("<red>Perintah ini hanya bisa digunakan oleh pemain."));
                    return true;
                }
                List<CorpseData> owned = plugin.getCorpseManager().getCorpsesByOwner(player.getUniqueId());
                if (owned.isEmpty()) {
                    String last = plugin.getPlayerDataManager().getLastCorpseLocation(player.getUniqueId());
                    if (last.equals("-")) {
                        player.sendMessage(mm.deserialize("<gray>Kamu tidak memiliki mayat aktif saat ini."));
                    } else {
                        player.sendMessage(mm.deserialize("<gray>Lokasi mayat terakhirmu: <white>" + last));
                    }
                    return true;
                }
                player.sendMessage(mm.deserialize("<gold><bold>Lokasi Mayat Aktifmu:"));
                for (CorpseData corpse : owned) {
                    String world = corpse.getLocation().getWorld() != null ? corpse.getLocation().getWorld().getName() : "unknown";
                    int x = corpse.getLocation().getBlockX();
                    int y = corpse.getLocation().getBlockY();
                    int z = corpse.getLocation().getBlockZ();
                    String lockStatus = corpse.isLocked()
                            ? "<yellow>Terkunci (" + corpse.getRemainingLockSeconds() + "d)"
                            : "<green>Terbuka";
                    player.sendMessage(mm.deserialize("<gray>- <white>" + world + " (" + x + ", " + y + ", " + z + ") <gray>| " + lockStatus));
                }
                return true;
            }

            case "revive" -> {
                if (!sender.hasPermission("crpdeath.admin")) {
                    sendNoPerm(sender);
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(mm.deserialize("<yellow>Gunakan: /crpdeath revive <player>"));
                    return true;
                }
                Player onlineTarget = Bukkit.getPlayer(args[1]);
                OfflinePlayer target = onlineTarget != null ? onlineTarget : Bukkit.getOfflinePlayer(args[1]);
                String targetName = target.getName() != null ? target.getName() : args[1];

                boolean revived = plugin.getDeathSequenceManager().forceRevive(target, sender.getName());
                if (revived) {
                    if (onlineTarget != null && onlineTarget.isOnline()) {
                        sender.sendMessage(mm.deserialize("<green>Berhasil menghidupkan kembali <yellow>" + targetName + "<green>!"));
                    } else {
                        sender.sendMessage(mm.deserialize("<green>Pemain <yellow>" + targetName + " <green>sedang offline — akan langsung dihidupkan kembali saat login!"));
                    }
                } else {
                    sender.sendMessage(mm.deserialize("<red>Pemain <white>" + targetName + " <red>sedang tidak dalam kondisi mati atau di alam baka."));
                }
                return true;
            }

            case "test" -> {
                if (!sender.hasPermission("crpdeath.admin")) {
                    sendNoPerm(sender);
                    return true;
                }
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(mm.deserialize("<red>Perintah ini hanya bisa digunakan di dalam game."));
                    return true;
                }
                String mode = args.length >= 2 ? args[1].toLowerCase() : "full";
                if (mode.equals("corpse")) {
                    plugin.getCorpseManager().createTestCorpse(player);
                    player.sendMessage(mm.deserialize("<green>Mayat uji coba dengan kepalamu telah dimunculkan di posisimu!"));
                } else {
                    if (plugin.getDeathSequenceManager().isInDeathSequence(player.getUniqueId())) {
                        player.sendMessage(mm.deserialize("<red>Kamu sedang dalam animasi kematian."));
                        return true;
                    }
                    player.sendMessage(mm.deserialize("<aqua>Memulai simulasi kematian (Mode Test - item & statistik aman)..."));
                    plugin.getDeathSequenceManager().startTestDeathSequence(player);
                }
                return true;
            }

            case "tp" -> {
                if (!sender.hasPermission("crpdeath.admin")) {
                    sendNoPerm(sender);
                    return true;
                }
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(mm.deserialize("<red>Perintah ini hanya bisa digunakan di dalam game."));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(mm.deserialize("<yellow>Gunakan: /crpdeath tp <player>"));
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
                List<CorpseData> owned = plugin.getCorpseManager().getCorpsesByOwner(target.getUniqueId());
                if (owned.isEmpty()) {
                    sender.sendMessage(mm.deserialize("<red>Tidak ditemukan mayat aktif milik <white>" + args[1] + "<red>."));
                    return true;
                }
                CorpseData latest = owned.get(owned.size() - 1);
                player.teleport(latest.getLocation());
                player.sendMessage(mm.deserialize("<green>Berhasil teleport ke mayat milik <yellow>" + latest.getOwnerName() + "<green>."));
                return true;
            }

            case "unlock" -> {
                if (!sender.hasPermission("crpdeath.admin")) {
                    sendNoPerm(sender);
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(mm.deserialize("<yellow>Gunakan: /crpdeath unlock <player>"));
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
                int count = plugin.getCorpseManager().unlockCorpsesByOwner(target.getUniqueId());
                if (count > 0) {
                    sender.sendMessage(mm.deserialize("<green>Berhasil membuka kunci <yellow>" + count + " <green>mayat milik <white>" + args[1] + "<green>."));
                } else {
                    sender.sendMessage(mm.deserialize("<red>Tidak ada mayat aktif milik <white>" + args[1] + "<red>."));
                }
                return true;
            }

            case "clearcorpse" -> {
                if (!sender.hasPermission("crpdeath.admin")) {
                    sendNoPerm(sender);
                    return true;
                }
                if (args.length < 2 || args[1].equalsIgnoreCase("all")) {
                    int removed = plugin.getCorpseManager().clearAllCorpses();
                    sender.sendMessage(mm.deserialize("<green>Berhasil menghapus semua mayat aktif (<yellow>" + removed + "<green> mayat)."));
                } else {
                    OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
                    int removed = plugin.getCorpseManager().clearCorpsesByOwner(target.getUniqueId());
                    sender.sendMessage(mm.deserialize("<green>Berhasil menghapus <yellow>" + removed + " <green>mayat milik <white>" + args[1] + "<green>."));
                }
                return true;
            }

            case "deaths" -> {
                if (!sender.hasPermission("crpdeath.admin")) {
                    sendNoPerm(sender);
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(mm.deserialize("<yellow>Gunakan: /crpdeath deaths <player> [set <jumlah>|reset]"));
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
                String targetName = target.getName() != null ? target.getName() : args[1];

                if (args.length == 2) {
                    int current = plugin.getPlayerDataManager().getDeaths(target.getUniqueId());
                    sender.sendMessage(mm.deserialize("<gray>Jumlah mati <white>" + targetName + "<gray>: <yellow>" + current));
                    return true;
                }

                String action = args[2].toLowerCase();
                if (action.equals("reset")) {
                    plugin.getPlayerDataManager().setDeaths(target.getUniqueId(), 0);
                    sender.sendMessage(mm.deserialize("<green>Jumlah mati <white>" + targetName + " <green>telah di-reset menjadi <yellow>0<green>."));
                } else if (action.equals("set") && args.length >= 4) {
                    try {
                        int val = Math.max(0, Integer.parseInt(args[3]));
                        plugin.getPlayerDataManager().setDeaths(target.getUniqueId(), val);
                        sender.sendMessage(mm.deserialize("<green>Jumlah mati <white>" + targetName + " <green>diatur menjadi <yellow>" + val + "<green>."));
                    } catch (NumberFormatException e) {
                        sender.sendMessage(mm.deserialize("<red>Angka tidak valid!"));
                    }
                } else {
                    sender.sendMessage(mm.deserialize("<yellow>Gunakan: /crpdeath deaths <player> [set <jumlah>|reset]"));
                }
                return true;
            }

            case "setspawn" -> {
                if (!sender.hasPermission("crpdeath.admin")) {
                    sendNoPerm(sender);
                    return true;
                }
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(mm.deserialize("<red>Perintah ini hanya bisa digunakan di dalam game."));
                    return true;
                }
                plugin.setAfterlifeSpawn(player.getLocation());
                player.sendMessage(mm.deserialize("<green>Titik spawn alam baka diatur ke world <yellow>" +
                        player.getWorld().getName() + " <green>(" +
                        player.getLocation().getBlockX() + ", " +
                        player.getLocation().getBlockY() + ", " +
                        player.getLocation().getBlockZ() + ")!"));
                return true;
            }

            case "reload" -> {
                if (!sender.hasPermission("crpdeath.admin")) {
                    sendNoPerm(sender);
                    return true;
                }
                plugin.reloadConfig();
                sender.sendMessage(mm.deserialize(plugin.getConfig().getString("messages.reloaded", "<green>Konfigurasi dimuat ulang!")));
                return true;
            }

            default -> {
                sendHelp(sender);
                return true;
            }
        }
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(mm.deserialize("<gold><bold>=== Daftar Perintah /crpdeath ==="));
        if (sender.hasPermission("crpdeath.locate")) {
            sender.sendMessage(mm.deserialize("<yellow>/crpdeath locate <gray>- Cek koordinat & status kunci mayatmu"));
        }
        if (sender.hasPermission("crpdeath.admin")) {
            sender.sendMessage(mm.deserialize("<yellow>/crpdeath revive <player> <gray>- Hidupkan pemain secara instan"));
            sender.sendMessage(mm.deserialize("<yellow>/crpdeath test [full|corpse] <gray>- Uji coba animasi mati atau mayat"));
            sender.sendMessage(mm.deserialize("<yellow>/crpdeath tp <player> <gray>- Teleport ke lokasi mayat pemain"));
            sender.sendMessage(mm.deserialize("<yellow>/crpdeath unlock <player> <gray>- Buka kunci peti mayat lebih awal"));
            sender.sendMessage(mm.deserialize("<yellow>/crpdeath clearcorpse [all|<player>] <gray>- Hapus mayat aktif"));
            sender.sendMessage(mm.deserialize("<yellow>/crpdeath deaths <player> [set|reset] <gray>- Kelola data jumlah mati"));
            sender.sendMessage(mm.deserialize("<yellow>/crpdeath setspawn <gray>- Atur titik spawn world Gladiator"));
            sender.sendMessage(mm.deserialize("<yellow>/crpdeath reload <gray>- Muat ulang file config.yml"));
        }
    }

    private void sendNoPerm(CommandSender sender) {
        sender.sendMessage(mm.deserialize(plugin.getConfig().getString("messages.no-permission", "<red>Tidak ada izin.")));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("help"));
            if (sender.hasPermission("crpdeath.locate")) {
                subs.add("locate");
            }
            if (sender.hasPermission("crpdeath.admin")) {
                subs.addAll(Arrays.asList("revive", "test", "tp", "unlock", "clearcorpse", "deaths", "setspawn", "reload"));
            }
            for (String s : subs) {
                if (s.startsWith(args[0].toLowerCase())) {
                    completions.add(s);
                }
            }
            return completions;
        }

        if (!sender.hasPermission("crpdeath.admin")) {
            return completions;
        }

        String sub = args[0].toLowerCase();
        if (args.length == 2) {
            switch (sub) {
                case "test" -> {
                    for (String opt : List.of("full", "corpse")) {
                        if (opt.startsWith(args[1].toLowerCase())) completions.add(opt);
                    }
                }
                case "clearcorpse" -> {
                    if ("all".startsWith(args[1].toLowerCase())) completions.add("all");
                    addOnlinePlayers(completions, args[1]);
                }
                case "revive" -> {
                    addOnlinePlayers(completions, args[1]);
                    for (java.util.UUID trackedId : plugin.getDeathSequenceManager().getTrackedAfterlifePlayers()) {
                        OfflinePlayer off = Bukkit.getOfflinePlayer(trackedId);
                        if (off.getName() != null && off.getName().toLowerCase().startsWith(args[1].toLowerCase()) && !completions.contains(off.getName())) {
                            completions.add(off.getName());
                        }
                    }
                }
                case "tp", "unlock", "deaths" -> addOnlinePlayers(completions, args[1]);
            }
        } else if (args.length == 3 && sub.equals("deaths")) {
            for (String opt : List.of("set", "reset")) {
                if (opt.startsWith(args[2].toLowerCase())) completions.add(opt);
            }
        } else if (args.length == 4 && sub.equals("deaths") && args[2].equalsIgnoreCase("set")) {
            completions.add("0");
        }

        return completions;
    }

    private void addOnlinePlayers(List<String> list, String prefix) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getName().toLowerCase().startsWith(prefix.toLowerCase())) {
                list.add(p.getName());
            }
        }
    }
}
