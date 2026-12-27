package ru.mot.wg;

import static cn.nukkit.event.EventPriority.HIGHEST;

import cn.nukkit.Player;
import cn.nukkit.block.*;
import cn.nukkit.entity.Entity;
import cn.nukkit.entity.item.*;
import cn.nukkit.entity.mob.*;
import cn.nukkit.entity.projectile.*;
import cn.nukkit.event.*;
import cn.nukkit.event.block.*;
import cn.nukkit.event.entity.*;
import cn.nukkit.event.inventory.InventoryMoveItemEvent;
import cn.nukkit.event.level.StructureGrowEvent;
import cn.nukkit.inventory.*;
import cn.nukkit.level.Position;
import java.util.*;

public final class Environment implements Listener {
  private final WorldGuard wg;

  Environment(WorldGuard wg) {
    this.wg = wg;
  }

  private Regions.View at(Position b) {
    return wg.view(b, null);
  }

  private boolean denied(Position b, String flag) {
    return wg.locked
        || b != null
            && b.isValid()
            && ((flag.equals("fire-spread") && wg.noFire.contains(WorldGuard.world(b)))
                || at(b).denied(flag));
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void dragonEgg(BlockFromToEvent e) {
    if (e.getFrom() instanceof BlockDragonEgg
        && blocked(at(e.getFrom()), e.getTo(), "block-place", "block-place")) e.setCancelled();
  }

  private boolean blocked(Regions.View origin, Position target, String key, String action) {
    if (wg.locked) return true;
    if (target == null || !target.isValid()) return false;
    var dest = at(target).from(origin);
    return dest.denied(key) || !dest.can(action);
  }

  static String blast(Entity e) {
    if (e instanceof EntityPrimedTNT || e instanceof EntityMinecartTNT) return "tnt";
    if (e instanceof EntityCreeper) return "creeper-explosion";
    if (e instanceof EntityWither) return "wither-damage";
    if (e instanceof EntityGhastFireBall || e instanceof EntityWitherSkull) return "ghast-fireball";
    return "other-explosion";
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void prime(EntityExplosionPrimeEvent e) {
    if (denied(e.getEntity(), blast(e.getEntity()))) e.setCancelled();
  }

  private Set<Block> filter(
      Regions.View origin, Collection<Block> blocks, String key, boolean fire) {
    var result = new LinkedHashSet<Block>();
    if (blocks != null)
      for (var b : blocks) {
        if (!blocked(origin, b, key, fire ? "block-place" : "block-break")
            && (!fire || !denied(b, "fire-spread"))) result.add(b);
      }
    return result;
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void explosion(EntityExplodeEvent e) {
    String key = blast(e.getEntity());
    if (denied(e.getPosition(), key)) {
      e.setCancelled();
      return;
    }
    var source = at(e.getPosition());
    e.setBlockList(new ArrayList<>(filter(source, e.getBlockList(), key, false)));
    e.setIgnitions(filter(source, e.getIgnitions(), key, true));
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void blockExplosion(BlockExplodeEvent e) {
    String key = e.getBlock() instanceof BlockTNT ? "tnt" : "other-explosion";
    if (denied(e.getPosition(), key)) {
      e.setCancelled();
      return;
    }
    var source = at(e.getPosition());
    e.setAffectedBlocks(filter(source, e.getAffectedBlocks(), key, false));
    e.setIgnitions(filter(source, e.getIgnitions(), key, true));
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void piston(BlockPistonEvent e) {
    var source = at(e.getBlock());
    var face = e.isExtending() ? e.getDirection() : e.getDirection().getOpposite();
    if (source.denied("pistons")
        || blocked(
            source,
            e.getBlock().getSide(e.getDirection()),
            "pistons",
            e.isExtending() ? "block-place" : "block-break")) {
      e.setCancelled();
      return;
    }
    for (Block b : e.getDestroyedBlocks())
      if (blocked(source, b, "pistons", "block-break")) {
        e.setCancelled();
        return;
      }
    for (Block b : e.getBlocks())
      if (blocked(source, b, "pistons", "block-break")
          || blocked(source, b.getSide(face), "pistons", "block-place")) {
        e.setCancelled();
        return;
      }
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void dispense(BlockDispenseEvent e) {
    if (denied(e.getBlock(), "dispense")
        || blocked(at(e.getBlock()), e.getTarget(), "dispense", "block-place")) e.setCancelled();
  }

  private boolean sealed(Regions.View origin, Inventory inv) {
    if (inv == null) return false;
    if (inv.getHolder() instanceof Position pos && blocked(origin, pos, "hopper", "chest-access"))
      return true;
    return inv instanceof DoubleChestInventory d
        && blocked(origin, d.getRightSide().getHolder(), "hopper", "chest-access");
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void hopper(InventoryMoveItemEvent e) {
    if (!(e.getSource() instanceof Position p) || !p.isValid()) return;
    var origin = at(p);
    if (origin.denied("hopper")
        || sealed(origin, e.getInventory())
        || sealed(origin, e.getTargetInventory())
        || e.getPickedEntity() != null
            && blocked(origin, e.getPickedEntity(), "item-pickup", "chest-access"))
      e.setCancelled();
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void flow(LiquidFlowEvent e) {
    var key = e.getSource() instanceof BlockLava ? "lava-flow" : "water-flow";
    if (denied(e.getSource(), key) || blocked(at(e.getSource()), e.getTo(), key, "block-place"))
      e.setCancelled();
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void ignite(BlockIgniteEvent e) {
    Block b = e.getBlock();
    if (e.getEntity() instanceof Player p) {
      if (!wg.bypass(p) && !wg.view(b, p).can("lighter")) e.setCancelled();
      return;
    }
    if (denied(b, "fire-spread")
        || e.getCause() == BlockIgniteEvent.BlockIgniteCause.LAVA && denied(b, "lava-fire")
        || e.getSource() != null
            && e.getSource().isValid()
            && blocked(at(e.getSource()), b, "fire-spread", "block-place")) e.setCancelled();
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void burn(BlockBurnEvent e) {
    if (denied(e.getBlock(), "fire-spread") || denied(e.getBlock(), "block-break"))
      e.setCancelled();
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void spawn(CreatureSpawnEvent e) {
    if (e.getPosition() == null || !e.getPosition().isValid()) return;
    var v = wg.view(e.getPosition(), e.getCreator() instanceof Player p ? p : null);
    String ids = v.value("deny-spawn");
    if (wg.locked
        || v.denied("mob-spawning")
        || ids != null
            && Arrays.stream(ids.split(","))
                .anyMatch(s -> Integer.parseInt(s.trim()) == e.getEntityNetworkId()))
      e.setCancelled();
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void physical(EntityInteractEvent e) {
    if (denied(e.getBlock(), e.getBlock() instanceof BlockFarmland ? "block-trampling" : "use"))
      e.setCancelled();
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void landing(EntityBlockChangeEvent e) {
    if (denied(e.getFrom(), "block-place") || denied(e.getFrom(), "build")) e.setCancelled();
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void frost(WaterFrostEvent e) {
    if (denied(e.getBlock(), "ice-form") || denied(e.getBlock(), "frosted-ice-form"))
      e.setCancelled();
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void fade(BlockFadeEvent e) {
    Block b = e.getBlock();
    if (b instanceof Oxidizable && denied(b, "copper-fade")
        || b.getClass().getSimpleName().startsWith("BlockCoral") && denied(b, "coral-fade"))
      e.setCancelled();
    if ((b instanceof BlockIce || b instanceof BlockIceFrosted) && denied(b, "ice-melt")
        || b instanceof BlockSnowLayer && denied(b, "snow-melt")) e.setCancelled();
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void decay(LeavesDecayEvent e) {
    if (denied(e.getBlock(), "leaf-decay")) e.setCancelled();
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void lightning(cn.nukkit.event.weather.LightningStrikeEvent e) {
    if (e.getLightning() instanceof Position pos && denied(pos, "lightning")) e.setCancelled();
  }

  private void growth(BlockGrowEvent e) {
    Block b = e.getBlock(), next = e.getNewState(), src = e.getSource();
    String key =
        next instanceof BlockGrass || b instanceof BlockGrass
            ? "grass-growth"
            : next instanceof BlockMycelium
                ? "mycelium-spread"
                : next instanceof BlockVine || next instanceof BlockKelp
                    ? "vine-growth"
                    : b instanceof BlockSpeleothem || next instanceof BlockSpeleothem
                        ? "rock-growth"
                        : next instanceof BlockMushroom || next instanceof BlockShelfMushroom
                            ? "mushroom-growth"
                            : b instanceof BlockSapling
                                    || b.getClass().getSimpleName().contains("Sapling")
                                ? "tree-growth"
                                : "crop-growth";
    if (denied(b, key) || src != null && src.isValid() && blocked(at(src), b, key, "block-place"))
      e.setCancelled();
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void grow(BlockGrowEvent e) {
    growth(e);
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void spread(BlockSpreadEvent e) {
    growth(e);
  }

  @EventHandler(priority = HIGHEST, ignoreCancelled = true)
  public void structure(StructureGrowEvent e) {
    var source = at(e.getBlock());
    if (source.denied("tree-growth")
        || e.getBlockList().stream()
            .anyMatch(b -> blocked(source, b, "tree-growth", "block-place"))) e.setCancelled();
  }
}
