package ru.mot.wg;

import static cn.nukkit.event.EventPriority.HIGHEST;

import cn.nukkit.Player;
import cn.nukkit.block.*;
import cn.nukkit.entity.*;
import cn.nukkit.entity.item.*;
import cn.nukkit.entity.passive.EntityAnimal;
import cn.nukkit.entity.projectile.*;
import cn.nukkit.event.*;
import cn.nukkit.event.block.*;
import cn.nukkit.event.entity.*;
import cn.nukkit.event.inventory.*;
import cn.nukkit.event.player.*;
import cn.nukkit.event.potion.*;
import cn.nukkit.inventory.*;
import cn.nukkit.item.*;
import cn.nukkit.level.Position;
import cn.nukkit.math.BlockFace;
import java.util.*;

public final class Protection implements Listener {
  private final WorldGuard wg;
  private final Commands commands;
  private final Map<UUID, Position> spawns = new HashMap<>();
  private final Map<UUID, Long> heals = new HashMap<>(), feeds = new HashMap<>();
  private long seconds;
  final PlayerEffects effects = new PlayerEffects();

  Protection(WorldGuard wg, Commands commands) {
    this.wg = wg;
    this.commands = commands;
  }

  void forget(UUID id) {
    spawns.remove(id);
    heals.remove(id);
    feeds.remove(id);
  }

  private boolean guard(Cancellable e, Player p, Position pos, String flag) {
    if (!wg.locked && wg.bypass(p)) return false;
    var v = wg.view(pos, p);
    if (!wg.locked && v.can(flag)) return false;
    wg.deny(e, p, v, "deny-message");
    return true;
  }

  private boolean restrict(Cancellable e, Player p, Position pos, String key) {
    if (!wg.locked && wg.bypass(p)) return false;
    var v = wg.view(pos, p);
    if (!wg.locked && !v.denied(key)) return false;
    wg.deny(e, p, v, "deny-message");
    return true;
  }

  private boolean black(Cancellable e, Player p, Position pos, String action, int id) {
    if (!wg.listed(p, action, id)) return false;
    wg.deny(e, p, wg.view(pos, p), "deny-message");
    return true;
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void destroy(BlockBreakEvent e) {
    Player p = e.getPlayer();
    Block b = e.getBlock();
    if (commands.wand(e.getItem())) {
      e.setCancelled();
      return;
    }
    if (black(e, p, b, "break", b.getId()) || guard(e, p, b, "block-break")) return;
    if (b instanceof BlockDoor d) guard(e, p, d.isTop() ? b.down() : b.up(), "block-break");
    if (b instanceof BlockDoublePlant)
      guard(e, p, (b.getDamage() & 8) != 0 ? b.down() : b.up(), "block-break");
    if (b instanceof BlockBed bed)
      guard(
          e,
          p,
          b.getSide(bed.isHeadPiece() ? bed.getBlockFace().getOpposite() : bed.getBlockFace()),
          "block-break");
    if (wg.view(b, p).denied("exp-drops")) e.setDropExp(0);
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void place(BlockPlaceEvent e) {
    Player p = e.getPlayer();
    Block b = e.getBlock();
    if (black(e, p, b, "place", b.getId()) || guard(e, p, e.getBlockReplace(), "block-place"))
      return;
    if (b instanceof BlockDoor || b instanceof BlockDoublePlant) guard(e, p, b.up(), "block-place");
    if (b instanceof BlockBed) guard(e, p, b.getSide(p.getHorizontalFacing()), "block-place");
    if (b instanceof BlockChest)
      for (var face :
          new BlockFace[] {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
        Block n = b.getSide(face);
        if (n instanceof BlockChest && guard(e, p, n, "chest-access")) return;
      }
  }

  private String activation(Block b) {
    if (b instanceof BlockBookshelfChiseled || b instanceof BlockShelf) return "chest-access";
    if (b instanceof BlockBed) return "sleep";
    if (b instanceof BlockDripleafBig) return "use-dripleaf";
    if (b instanceof BlockRespawnAnchor) return "respawn-anchors";
    if (b instanceof BlockAnvil) return "use-anvil";
    if (b instanceof BlockChest
        || b instanceof BlockEnderChest
        || b instanceof BlockBarrel
        || b instanceof BlockFurnaceBurning
        || b instanceof BlockShulkerBox
        || b instanceof BlockUndyedShulkerBox
        || b instanceof BlockHopper
        || b instanceof BlockDispenser
        || b instanceof BlockDropper
        || b instanceof BlockBrewingStand) return "chest-access";
    if (b instanceof BlockItemFrame) return "item-frame-rotation";
    return "use";
  }

  @EventHandler(priority = HIGHEST)
  public void interact(PlayerInteractEvent e) {
    var p = e.getPlayer();
    var b = e.getBlock();
    var item = e.getItem();
    var action = e.getAction();
    boolean left = action == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK;
    boolean right = action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK;
    if ((left || right)
        && commands.wand(item)
        && p.hasPermission("worldguard.use")
        && (p.hasPermission("worldguard.claim") || p.hasPermission("worldguard.admin"))) {
      e.setCancelled();
      commands.mark(p, left, Commands.xyz(b));
      return;
    }
    if (e.isCancelled()) return;
    if (action == PlayerInteractEvent.Action.PHYSICAL) {
      guard(
          e,
          p,
          b,
          b instanceof BlockFarmland || b.getClass().getSimpleName().contains("Egg")
              ? "block-trampling"
              : "use");
      return;
    }
    if (item != null && black(e, p, p, "use", item.getId())) return;
    if (left) {
      if (b instanceof BlockDragonEgg && guard(e, p, b, "block-break")) return;
      if (e.getFace() != null) {
        Block side = b.getSide(e.getFace());
        if (side.getId() == Block.FIRE || side.getId() == Block.SOUL_FIRE)
          guard(e, p, side, "block-break");
      }
    }
    if (!right) return;
    if (b instanceof BlockDragonEgg && guard(e, p, b, "block-break")) return;
    if ((b instanceof BlockBookshelfChiseled || b instanceof BlockShelf)
        && guard(e, p, b, "chest-access")) return;
    if (b.canBeActivated()
        && (!p.isSneaking() || item == null || item.isNull())
        && guard(e, p, b, activation(b))) return;
    if (item == null || item.isNull()) return;
    Position side = e.getFace() == null ? b : b.getSide(e.getFace());
    String type = item.getClass().getSimpleName();
    if (item instanceof ItemBoat
        || item instanceof ItemChestBoatBase
        || type.startsWith("ItemMinecart")) {
      if (!guard(e, p, b, "vehicle-place")) guard(e, p, side, "vehicle-place");
      return;
    }
    if (item instanceof ItemBucket) return;
    if (item.getId() == Item.FLINT_STEEL || item.getId() == Item.FIRE_CHARGE) {
      if (!guard(e, p, b, "lighter")) guard(e, p, side, "lighter");
      if (b instanceof BlockTNT) restrict(e, p, b, "tnt");
      return;
    }
    if (item.canBeActivated()) {
      if (item.placesBlockOnActivate()
          || item instanceof ItemSpawnEgg
          || type.contains("ArmorStand")
          || type.contains("Painting")
          || type.contains("EndCrystal")) {
        if (!guard(e, p, side, "block-place")) guard(e, p, b, "interact");
      } else if (!item.canBePlaced()) guard(e, p, b, "interact");
    }
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void fill(PlayerBucketFillEvent e) {
    if (!guard(e, e.getPlayer(), e.getBlockClicked(), "bucket-fill") && e.getBlockFace() != null)
      guard(
          e,
          e.getPlayer(),
          e.getBlockClicked().getSide(e.getBlockFace().getOpposite()),
          "bucket-fill");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void empty(PlayerBucketEmptyEvent e) {
    if (!guard(e, e.getPlayer(), e.getBlockClicked(), "bucket-empty") && e.getBlockFace() != null)
      guard(
          e,
          e.getPlayer(),
          e.getBlockClicked().getSide(e.getBlockFace().getOpposite()),
          "bucket-empty");
    if (wg.view(e.getBlockClicked(), e.getPlayer()).denied("mob-spawning"))
      e.setMobSpawningAllowed(false);
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void open(InventoryOpenEvent e) {
    inventory(e, e.getPlayer(), e.getInventory());
  }

  private boolean inventory(Cancellable e, Player p, Inventory inv) {
    if (inv == null) return false;
    if (inv.getHolder() instanceof Position pos
        && pos.isValid()
        && !(pos instanceof Player)
        && guard(e, p, pos, "chest-access")) return true;
    return inv instanceof DoubleChestInventory d
        && guard(e, p, d.getRightSide().getHolder(), "chest-access");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void transfer(PlayerTransferItemEvent e) {
    if (!inventory(e, e.getPlayer(), e.getSourceInventory()))
      inventory(e, e.getPlayer(), e.getDestinationInventory());
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void transaction(InventoryTransactionEvent e) {
    var t = e.getTransaction();
    for (var inv : t.getInventories()) if (inventory(e, t.getSource(), inv)) return;
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void color(SignColorChangeEvent e) {
    guard(e, e.getPlayer(), e.getBlock(), "interact");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void glow(SignGlowEvent e) {
    guard(e, e.getPlayer(), e.getBlock(), "interact");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void book(LecternDropBookEvent e) {
    guard(e, e.getPlayer(), e.getBlock(), "interact");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void door(DoorToggleEvent e) {
    if (e.getPlayer() != null) guard(e, e.getPlayer(), e.getBlock(), "use");
    else if (wg.view(e.getBlock(), null).denied("use")) e.setCancelled();
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void bed(PlayerBedEnterEvent e) {
    guard(e, e.getPlayer(), e.getBed(), "sleep");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void sign(SignChangeEvent e) {
    guard(e, e.getPlayer(), e.getBlock(), "block-place");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void frame(ItemFrameUseEvent e) {
    guard(
        e,
        e.getPlayer(),
        e.getBlock(),
        e.getAction() == ItemFrameUseEvent.Action.ROTATION ? "item-frame-rotation" : "interact");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void ride(EntityVehicleEnterEvent e) {
    if (e.getEntity() instanceof Player p) guard(e, p, e.getVehicle(), "ride");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void touch(PlayerInteractEntityEvent e) {
    guard(
        e,
        e.getPlayer(),
        e.getEntity(),
        e.getEntity() instanceof EntityVehicle ? "ride" : "interact");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void drop(PlayerDropItemEvent e) {
    var p = e.getPlayer();
    if (!black(e, p, p, "drop", e.getItem().getId())) restrict(e, p, p, "item-drop");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void pickup(InventoryPickupItemEvent e) {
    if (e.getInventory().getHolder() instanceof Player p
        && !black(e, p, p, "pickup", e.getItem().getItem().getId())
        && !restrict(e, p, p, "item-pickup")) restrict(e, p, e.getItem(), "item-pickup");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void pickupArrow(InventoryPickupArrowEvent e) {
    if (e.getInventory().getHolder() instanceof Player p && !restrict(e, p, p, "item-pickup"))
      restrict(e, p, e.getArrow(), "item-pickup");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void pickupTrident(InventoryPickupTridentEvent e) {
    if (e.getInventory().getHolder() instanceof Player p && !restrict(e, p, p, "item-pickup"))
      restrict(e, p, e.getTrident(), "item-pickup");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void shoot(ProjectileLaunchEvent e) {
    if (e.getShooter() instanceof Player p) {
      if (e.getEntity() instanceof EntityEnderPearl && restrict(e, p, p, "enderpearl")) return;
      restrict(e, p, p, "projectile-launch");
    }
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void potion(PotionApplyEvent e) {
    if (e.getPotion().isSplash()
        && wg.view(e.getEntity(), e.getEntity() instanceof Player p ? p : null)
            .denied("potion-splash")) e.setCancelled();
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void damage(EntityDamageEvent e) {
    Entity victim = e.getEntity();
    Entity cause = e instanceof EntityDamageByEntityEvent d ? d.getDamager() : null;
    if (cause instanceof EntityProjectile shot && shot.shootingEntity != null)
      cause = shot.shootingEntity;
    var at = wg.view(victim, victim instanceof Player v ? v : null);
    if ((cause instanceof EntityFirework
            || e instanceof EntityDamageByChildEntityEvent child
                && child.getChild() instanceof EntityFirework)
        && at.denied("firework-damage")) {
      e.setCancelled();
      return;
    }
    if (victim instanceof EntityPainting
        && !(cause instanceof Player)
        && at.denied("entity-painting-destroy")) {
      e.setCancelled();
      return;
    }
    if (wg.locked
        || e.getCause() == EntityDamageEvent.DamageCause.FALL && at.denied("fall-damage")) {
      e.setCancelled();
      return;
    }
    if (e.getCause() == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION
        || e.getCause() == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION) {
      if (at.denied(Environment.blast(cause))) {
        e.setCancelled();
        return;
      }
    }
    if (victim instanceof Player target) {
      if (wg.god.contains(target.getUniqueId()) || at.allowed("invincible")) {
        e.setCancelled();
        return;
      }
      switch (e.getCause()) {
        case FIRE, FIRE_TICK, LAVA, MAGMA -> {
          if (at.denied("fire-damage")) e.setCancelled();
        }
        default -> {}
      }
      if (cause instanceof Player p && p != target) {
        var source = wg.view(p, p);
        var dest = wg.view(target, p);
        if (source.denied("pvp") || dest.denied("pvp"))
          wg.deny(e, p, source.denied("pvp") ? source : dest, "deny-message");
      } else if (cause instanceof EntityLiving && cause != victim && at.denied("mob-damage"))
        e.setCancelled();
    } else if (cause instanceof Player p) {
      if (victim instanceof EntityAnimal) guard(e, p, victim, "damage-animals");
      else if (victim instanceof EntityVehicle) guard(e, p, victim, "vehicle-destroy");
      else if (victim instanceof EntityArmorStand
          || victim instanceof EntityPainting
          || victim instanceof EntityEndCrystal) guard(e, p, victim, "interact");
    }
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void chat(PlayerChatEvent e) {
    Player p = e.getPlayer();
    if (restrict(e, p, p, "send-chat")) return;
    var to = new HashSet<>(e.getRecipients());
    to.removeIf(
        s ->
            s instanceof Player receiver
                && !wg.bypass(receiver)
                && wg.view(receiver, receiver).denied("receive-chat"));
    e.setRecipients(to);
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void command(PlayerCommandPreprocessEvent e) {
    Player p = e.getPlayer();
    if (wg.bypass(p)) return;
    var v = wg.view(p, p);
    String blocked = v.value("blocked-cmds"), allowed = v.value("allowed-cmds");
    if (blocked == null && allowed == null) return;
    String raw =
        Flags.command(
            String.join(" ", cn.nukkit.command.SimpleCommandMap.parseArguments(e.getMessage())));
    int space = raw.indexOf(' ');
    String label = space < 0 ? raw : raw.substring(0, space);
    var command = wg.getServer().getCommandMap().getCommand(label);
    String normalized = command == null ? raw : command.getName() + raw.substring(label.length());
    if (Flags.matches(blocked, raw)
        || Flags.matches(blocked, normalized)
        || allowed != null && !Flags.matches(allowed, raw) && !Flags.matches(allowed, normalized))
      wg.deny(e, p, v, "deny-message");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void move(PlayerMoveEvent e) {
    Position a = e.getFrom(), b = e.getTo();
    if (a.getLevel() == b.getLevel()
        && a.getFloorX() == b.getFloorX()
        && a.getFloorY() == b.getFloorY()
        && a.getFloorZ() == b.getFloorZ()) return;
    travel(e, e.getPlayer(), a, b, null);
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void teleport(PlayerTeleportEvent e) {
    travel(
        e,
        e.getPlayer(),
        e.getFrom(),
        e.getTo(),
        e.getCause() == null ? PlayerTeleportEvent.TeleportCause.UNKNOWN : e.getCause());
  }

  private void travel(
      Cancellable event,
      Player p,
      Position a,
      Position b,
      PlayerTeleportEvent.TeleportCause cause) {
    if (a == null || b == null || !a.isValid() || !b.isValid()) return;
    var from = wg.view(a, p);
    var to = wg.view(b, p);
    if (!wg.bypass(p)) {
      if (cause != null) {
        String flag =
            switch (cause) {
              case ENDER_PEARL -> "enderpearl";
              case CHORUS_FRUIT -> "chorus-fruit-teleport";
              default -> null;
            };
        if (from.denied("teleport-out")
            || to.denied("teleport-in")
            || flag != null && (from.denied(flag) || to.denied(flag))) {
          wg.deny(event, p, to, "deny-message");
          return;
        }
      }
      if (from.crosses(to, "exit")
          && (cause == null || from.denied("exit-via-teleport"))
          && !"true".equals(to.value("exit-override"))) {
        wg.deny(event, p, from, "exit-deny-message");
        return;
      }
      if (to.crosses(from, "entry")) {
        wg.deny(event, p, to, "entry-deny-message");
        return;
      }
    }
    if (from.hits.equals(to.hits)) return;
    alert(p, from, to, "notify-leave", " покинул ");
    alert(p, to, from, "notify-enter", " вошёл в ");
    notify(p, from, to, "farewell");
    notify(p, to, from, "greeting");
  }

  private void alert(Player p, Regions.View view, Regions.View other, String flag, String action) {
    for (var r : view.hits)
      if (!other.hits.contains(r) && "true".equals(view.local(r, flag))) {
        for (var admin : wg.getServer().getOnlinePlayers().values())
          if (admin != p && admin.hasPermission("worldguard.notify"))
            admin.sendMessage("§7" + p.getName() + action + "§f" + r.world + " / " + r.id);
      }
  }

  private void notify(Player p, Regions.View view, Regions.View other, String key) {
    String text = view.value(key), title = view.value(key + "-title");
    if (text != null && !text.equals(other.value(key))) p.sendMessage(wg.render(p, text));
    if (title != null && !title.equals(other.value(key + "-title"))) {
      String[] lines = wg.render(p, title).split("\n", 2);
      p.sendTitle(lines[0], lines.length > 1 ? lines[1] : "");
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void death(PlayerDeathEvent e) {
    Player p = e.getEntity();
    var v = wg.view(p, p);
    String spawn = v.value("spawn");
    if (spawn != null) spawns.put(p.getUniqueId(), Commands.point(p.getLevel(), spawn));
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void deathExp(PlayerDeathEvent e) {
    if (wg.view(e.getEntity(), e.getEntity()).denied("exp-drops")) e.setExperience(0);
  }

  @EventHandler(priority = HIGHEST)
  public void respawn(PlayerRespawnEvent e) {
    if (e.isFirstSpawn()) return;
    var pos = spawns.remove(e.getPlayer().getUniqueId());
    if (pos != null
        && pos.isValid()
        && wg.getServer().getLevelByName(WorldGuard.world(pos)) == pos.getLevel())
      e.setRespawnPosition(pos);
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void regen(EntityRegainHealthEvent e) {
    if (e.getEntity() instanceof Player p
        && (e.getRegainReason() == EntityRegainHealthEvent.CAUSE_REGEN
            || e.getRegainReason() == EntityRegainHealthEvent.CAUSE_EATING)
        && wg.view(p, p).denied("natural-health-regen")) e.setCancelled();
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void hunger(PlayerFoodLevelChangeEvent e) {
    var p = e.getPlayer();
    if (e.getFoodLevel() < p.getFoodData().getLevel()
        && wg.view(p, p).denied("natural-hunger-drain")) e.setCancelled();
  }

  void tick() {
    seconds++;
    for (var p : wg.getServer().getOnlinePlayers().values()) {
      if (!p.spawned || !p.isAlive() || p.getLevel() == null) continue;
      var v = wg.view(p, p);
      UUID id = p.getUniqueId();
      effects.update(p, v);
      if (due(v, "heal", heals, id)) {
        double hp = p.getHealth(), amount = v.number("heal-amount", 0);
        double next =
            limit(
                hp,
                amount,
                Math.max(0, v.number("heal-min-health", 0)),
                Math.min(p.getMaxHealth(), v.number("heal-max-health", p.getMaxHealth())));
        if (next != hp) p.setHealth((float) next);
      }
      if (due(v, "feed", feeds, id)) {
        var food = p.getFoodData();
        int n = food.getLevel();
        int next =
            (int)
                limit(
                    n,
                    v.number("feed-amount", 0),
                    Math.max(0, v.number("feed-min-hunger", 0)),
                    Math.min(20, v.number("feed-max-hunger", 20)));
        if (n != next) food.setLevel(next);
      }
    }
  }

  private double limit(double n, double change, double min, double max) {
    return change > 0
        ? Math.max(n, Math.min(n + change, max))
        : Math.min(n, Math.max(n + change, min));
  }

  private boolean due(Regions.View v, String key, Map<UUID, Long> map, UUID uid) {
    long delay = (long) v.number(key + "-delay", 0);
    if (delay <= 0 || v.number(key + "-amount", 0) == 0) {
      map.remove(uid);
      return false;
    }
    if (seconds - map.computeIfAbsent(uid, k -> seconds - 1) < delay) return false;
    map.put(uid, seconds);
    return true;
  }
}
