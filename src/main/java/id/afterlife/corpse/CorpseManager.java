package id.afterlife.corpse;

import id.afterlife.AfterlifePlugin;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.EulerAngle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class CorpseManager implements Listener {

    private final AfterlifePlugin plugin;
    private final Map<UUID, CorpseData> corpses = new HashMap<>();
    private final Map<UUID, UUID> interactionToCorpse = new HashMap<>();

    public CorpseManager(AfterlifePlugin plugin) {
        this.plugin = plugin;
        startTicker();
    }

    public void createTestCorpse(Player player) {
        ItemStack[] sampleItems = new ItemStack[]{
                new ItemStack(Material.GOLDEN_APPLE, 3),
                new ItemStack(Material.COOKED_BEEF, 16)
        };
        createCorpse(player, player.getLocation(), sampleItems);
    }

    public CorpseData createCorpse(Player player, Location safeLocation, ItemStack[] allItems) {
        World world = safeLocation.getWorld();
        if (world == null) return null;

        List<ItemStack> validItems = new ArrayList<>();
        for (ItemStack item : allItems) {
            if (item != null && item.getType() != Material.AIR) {
                validItems.add(item.clone());
            }
        }

        UUID corpseId = UUID.randomUUID();

        // Buat GUI Peti (54 slot)
        Inventory gui = Bukkit.createInventory(null, 54, Component.text("Mayat: " + player.getName()));
        for (ItemStack item : validItems) {
            gui.addItem(item);
        }

        long lockMillis = plugin.getConfig().getLong("corpse-lock-seconds", 180) * 1000L;
        long despawnMillis = plugin.getConfig().getLong("corpse-despawn-seconds", 900) * 1000L;
        long now = System.currentTimeMillis();

        Location groundLoc = safeLocation.clone();
        groundLoc.setPitch(0f);

        CorpseData corpse = new CorpseData(
                corpseId,
                player.getUniqueId(),
                player.getName(),
                groundLoc,
                gui,
                now + lockMillis,
                now + despawnMillis
        );

        // 1. Spawn ArmorStand dengan pose terbaring + kepala skin pemain
        Location bodyLoc = groundLoc.clone().subtract(0, 0.65, 0);
        ArmorStand body = world.spawn(bodyLoc, ArmorStand.class, stand -> {
            stand.setVisible(true);
            stand.setArms(true);
            stand.setBasePlate(false);
            stand.setGravity(false);
            stand.setInvulnerable(true);
            stand.setPersistent(false);
            stand.setCanPickupItems(false);
            stand.setMarker(true);

            // Pose terbaring telentang (-90 derajat pada sumbu X)
            double flat = -Math.PI / 2.0;
            stand.setBodyPose(new EulerAngle(flat, 0.0, 0.0));
            stand.setHeadPose(new EulerAngle(flat + 0.15, 0.0, 0.12));
            stand.setLeftArmPose(new EulerAngle(flat, 0.0, -0.22));
            stand.setRightArmPose(new EulerAngle(flat, 0.0, 0.22));
            stand.setLeftLegPose(new EulerAngle(flat, -0.14, 0.0));
            stand.setRightLegPose(new EulerAngle(flat, 0.14, 0.0));

            // Pasang kepala skin pemain & pakaian pada tubuh mayat
            EntityEquipment equip = stand.getEquipment();
            if (equip != null) {
                ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
                if (skull.getItemMeta() instanceof SkullMeta skullMeta) {
                    skullMeta.setPlayerProfile(player.getPlayerProfile());
                    skull.setItemMeta(skullMeta);
                }
                equip.setHelmet(skull);

                EntityEquipment playerEquip = player.getEquipment();
                equip.setChestplate(resolveBodyPiece(playerEquip != null ? playerEquip.getChestplate() : null, Material.LEATHER_CHESTPLATE, Color.fromRGB(55, 71, 79)));
                equip.setLeggings(resolveBodyPiece(playerEquip != null ? playerEquip.getLeggings() : null, Material.LEATHER_LEGGINGS, Color.fromRGB(38, 50, 56)));
                equip.setBoots(resolveBodyPiece(playerEquip != null ? playerEquip.getBoots() : null, Material.LEATHER_BOOTS, Color.fromRGB(33, 33, 33)));
            }

            for (EquipmentSlot slot : EquipmentSlot.values()) {
                stand.addEquipmentLock(slot, ArmorStand.LockType.REMOVING_OR_CHANGING);
                stand.addEquipmentLock(slot, ArmorStand.LockType.ADDING);
            }
        });
        corpse.setBodyEntityUuid(body.getUniqueId());

        // 2. Spawn entitas Interaction (hitbox klik kanan)
        Interaction interaction = world.spawn(groundLoc, Interaction.class, entity -> {
            entity.setInteractionWidth(1.6f);
            entity.setInteractionHeight(0.65f);
            entity.setResponsive(true);
            entity.setPersistent(false);
        });
        corpse.setInteractionEntityUuid(interaction.getUniqueId());
        interactionToCorpse.put(interaction.getUniqueId(), corpseId);

        // 3. Spawn TextDisplay melayang di atas mayat
        Location holoLoc = groundLoc.clone().add(0, 0.85, 0);
        TextDisplay hologram = world.spawn(holoLoc, TextDisplay.class, display -> {
            display.setBillboard(Display.Billboard.CENTER);
            display.setSeeThrough(false);
            display.setPersistent(false);
            display.text(buildHologramText(corpse));
        });
        corpse.setHologramEntityUuid(hologram.getUniqueId());

        corpses.put(corpseId, corpse);
        plugin.getPlayerDataManager().setLastCorpseLocation(player.getUniqueId(), groundLoc);

        String msg = plugin.getConfig().getString("messages.corpse-spawned", "")
                .replace("{x}", String.valueOf(groundLoc.getBlockX()))
                .replace("{y}", String.valueOf(groundLoc.getBlockY()))
                .replace("{z}", String.valueOf(groundLoc.getBlockZ()))
                .replace("{lock}", String.valueOf(plugin.getConfig().getLong("corpse-lock-seconds", 180)));
        if (!msg.isEmpty()) {
            player.sendMessage(plugin.getMiniMessage().deserialize(msg));
        }
        return corpse;
    }

    public void removeCorpseById(UUID corpseId) {
        if (corpseId == null) return;
        CorpseData corpse = corpses.get(corpseId);
        if (corpse != null) {
            removeCorpse(corpse);
        }
    }

    private ItemStack resolveBodyPiece(ItemStack equipped, Material fallbackMat, Color color) {
        if (equipped != null && equipped.getType() != Material.AIR) {
            return equipped.clone();
        }
        ItemStack leather = new ItemStack(fallbackMat);
        if (leather.getItemMeta() instanceof LeatherArmorMeta meta) {
            meta.setColor(color);
            leather.setItemMeta(meta);
        }
        return leather;
    }

    public List<CorpseData> getCorpsesByOwner(UUID ownerUuid) {
        List<CorpseData> result = new ArrayList<>();
        for (CorpseData corpse : corpses.values()) {
            if (corpse.getOwnerUuid().equals(ownerUuid)) {
                result.add(corpse);
            }
        }
        return result;
    }

    public int unlockCorpsesByOwner(UUID ownerUuid) {
        int count = 0;
        for (CorpseData corpse : corpses.values()) {
            if (corpse.getOwnerUuid().equals(ownerUuid) && corpse.isLocked()) {
                corpse.unlockNow();
                if (corpse.getHologramEntityUuid() != null) {
                    Entity holo = Bukkit.getEntity(corpse.getHologramEntityUuid());
                    if (holo instanceof TextDisplay display) {
                        display.text(buildHologramText(corpse));
                    }
                }
                count++;
            }
        }
        return count;
    }

    public int clearCorpsesByOwner(UUID ownerUuid) {
        List<CorpseData> owned = getCorpsesByOwner(ownerUuid);
        for (CorpseData corpse : owned) {
            removeCorpse(corpse);
        }
        return owned.size();
    }

    public int clearAllCorpses() {
        int count = corpses.size();
        cleanupAll();
        return count;
    }

    private Component buildHologramText(CorpseData corpse) {
        if (corpse.isLocked()) {
            return plugin.getMiniMessage().deserialize(
                    "<red>☠ Mayat " + corpse.getOwnerName() + "\n" +
                    "<yellow>🔒 Terkunci: <white>" + corpse.getRemainingLockSeconds() + "d"
            );
        } else {
            return plugin.getMiniMessage().deserialize(
                    "<gray>☠ Mayat " + corpse.getOwnerName() + "\n" +
                    "<green>🔓 Terbuka (Klik Kanan)"
            );
        }
    }

    public void removeCorpse(CorpseData corpse) {
        corpses.remove(corpse.getCorpseId());
        if (corpse.getBodyEntityUuid() != null) {
            Entity body = Bukkit.getEntity(corpse.getBodyEntityUuid());
            if (body != null) body.remove();
        }
        if (corpse.getInteractionEntityUuid() != null) {
            interactionToCorpse.remove(corpse.getInteractionEntityUuid());
            Entity interaction = Bukkit.getEntity(corpse.getInteractionEntityUuid());
            if (interaction != null) interaction.remove();
        }
        if (corpse.getHologramEntityUuid() != null) {
            Entity holo = Bukkit.getEntity(corpse.getHologramEntityUuid());
            if (holo != null) holo.remove();
        }
    }

    private void startTicker() {
        new BukkitRunnable() {
            @Override
            public void run() {
                Iterator<CorpseData> iterator = corpses.values().iterator();
                while (iterator.hasNext()) {
                    CorpseData corpse = iterator.next();
                    if (corpse.isExpired()) {
                        iterator.remove();
                        if (corpse.getBodyEntityUuid() != null) {
                            Entity body = Bukkit.getEntity(corpse.getBodyEntityUuid());
                            if (body != null) body.remove();
                        }
                        if (corpse.getInteractionEntityUuid() != null) {
                            interactionToCorpse.remove(corpse.getInteractionEntityUuid());
                            Entity interaction = Bukkit.getEntity(corpse.getInteractionEntityUuid());
                            if (interaction != null) interaction.remove();
                        }
                        if (corpse.getHologramEntityUuid() != null) {
                            Entity holo = Bukkit.getEntity(corpse.getHologramEntityUuid());
                            if (holo != null) holo.remove();
                        }
                        continue;
                    }

                    if (corpse.getHologramEntityUuid() != null) {
                        Entity holo = Bukkit.getEntity(corpse.getHologramEntityUuid());
                        if (holo instanceof TextDisplay display) {
                            display.text(buildHologramText(corpse));
                        }
                    }
                }
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    @EventHandler
    public void onInteractCorpse(PlayerInteractEntityEvent event) {
        Entity clicked = event.getRightClicked();
        UUID corpseId = interactionToCorpse.get(clicked.getUniqueId());
        if (corpseId == null) return;

        CorpseData corpse = corpses.get(corpseId);
        if (corpse == null) return;

        event.setCancelled(true);
        Player player = event.getPlayer();

        if (corpse.isLocked() && !corpse.getOwnerUuid().equals(player.getUniqueId()) && !player.hasPermission("crpdeath.bypasslock")) {
            String msg = plugin.getConfig().getString("messages.corpse-locked", "<red>Mayat masih terkunci!")
                    .replace("{time}", String.valueOf(corpse.getRemainingLockSeconds()));
            player.sendMessage(plugin.getMiniMessage().deserialize(msg));
            player.playSound(player.getLocation(), Sound.BLOCK_CHEST_LOCKED, 1.0f, 1.0f);
            return;
        }

        player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.8f, 1.0f);
        player.openInventory(corpse.getInventory());
    }

    @EventHandler
    public void onCloseCorpseInventory(InventoryCloseEvent event) {
        Inventory closed = event.getInventory();
        CorpseData target = null;
        for (CorpseData corpse : corpses.values()) {
            if (corpse.getInventory().equals(closed)) {
                target = corpse;
                break;
            }
        }
        if (target == null) return;

        boolean isEmpty = true;
        for (ItemStack item : closed.getContents()) {
            if (item != null && item.getType() != Material.AIR) {
                isEmpty = false;
                break;
            }
        }
        if (isEmpty) {
            removeCorpse(target);
        }
    }

    public void cleanupAll() {
        for (CorpseData corpse : new ArrayList<>(corpses.values())) {
            removeCorpse(corpse);
        }
    }
}
