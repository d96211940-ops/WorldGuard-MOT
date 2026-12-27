package check;

import cn.nukkit.Player;
import cn.nukkit.block.*;
import cn.nukkit.command.CommandSender;
import cn.nukkit.event.*;
import cn.nukkit.event.block.*;
import cn.nukkit.event.entity.*;
import cn.nukkit.event.player.*;
import cn.nukkit.item.Item;
import cn.nukkit.level.*;
import cn.nukkit.math.BlockFace;
import cn.nukkit.network.SourceInterface;
import cn.nukkit.plugin.PluginBase;
import java.net.*;
import java.util.*;
import ru.mot.papi.PlaceholderAPI;
import ru.mot.wg.WorldGuard;

public final class Probe extends PluginBase {
  static final class Actor extends Player {
    String last;

    Actor(String name, int x) {
      super(
          (SourceInterface)
              java.lang.reflect.Proxy.newProxyInstance(
                  Probe.class.getClassLoader(),
                  new Class<?>[] {SourceInterface.class},
                  (o, m, a) -> null),
          1L,
          new InetSocketAddress("127.0.0.1", 19134));
      username = name;
      uuid = UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      this.x = x;
      this.y = 20;
      this.z = 0;
    }

    public boolean isOp() {
      return false;
    }

    public boolean hasPermission(String name) {
      return Set.of("worldguard.use", "worldguard.claim", "worldguard.manage").contains(name);
    }

    public void sendMessage(String msg) {
      last = msg;
    }
  }

  public void onEnable() {
    if (!"127.0.0.1".equals(getServer().getIp()) || !Boolean.getBoolean("wg.disposable"))
      throw new IllegalStateException("Lab only");
    getServer()
        .getScheduler()
        .scheduleDelayedTask(
            this,
            () -> {
              try {
                runTests();
                getLogger().info("PROBE PASS " + count);
              } catch (Throwable ex) {
                getLogger().error("PROBE FAIL " + ex);
                ex.printStackTrace();
              } finally {
                getServer().shutdown();
              }
            },
            18);
  }

  int count;

  void check(boolean ok, String name) {
    if (!ok) throw new AssertionError(name);
    count++;
    getLogger().info("PASS " + name);
  }

  void cmd(CommandSender who, String line) {
    getServer().dispatchCommand(who, line);
  }

  void cmd(String line) {
    cmd(getServer().getConsoleSender(), line);
  }

  <T extends Event & Cancellable> boolean denied(T e) {
    getServer().getPluginManager().callEvent(e);
    return e.isCancelled();
  }

  void runTests() {
    var wg = (WorldGuard) getServer().getPluginManager().getPlugin("WorldGuard");
    var api = PlaceholderAPI.getInstance();
    var l = getServer().getDefaultLevel();
    var guest = new Actor("Guest", 2);
    var owner = new Actor("Owner", 0);
    var member = new Actor("Builder", 1);
    Block inside = Block.get(Block.STONE, 0, l, 2, 20, 0),
        outside = Block.get(Block.STONE, 0, l, 3, 20, 0);
    Item pick = Item.get(Item.IRON_PICKAXE);
    if (Boolean.getBoolean("wg.restart")) {
      check(!wg.canBuild(guest, inside) && wg.canBuild(owner, inside), "restart roles");
      check("deny".equals(wg.queryFlag(guest, inside, "pvp")), "restart flags");
      return;
    }
    cmd("rg define spawn -2 0 -2 2 50 2 " + owner.getUniqueId());
    cmd("rg addmember spawn " + member.getUniqueId());
    cmd("rg flag spawn pvp deny");
    check(wg.regionsAt(inside).equals(List.of("spawn")), "inclusive edge");
    check(wg.canBuild(guest, outside), "wilderness");
    check(denied(new BlockBreakEvent(guest, inside, pick, new Item[0])), "guest break");
    check(!denied(new BlockBreakEvent(owner, inside, pick, new Item[0])), "owner break");
    check(!denied(new BlockBreakEvent(member, inside, pick, new Item[0])), "member break");
    check(denied(new BlockPlaceEvent(guest, inside, inside, outside, pick)), "guest place");
    check(
        denied(
            new PlayerInteractEvent(
                guest,
                Item.get(0),
                Block.get(Block.CHEST, 0, l, 2, 20, 0),
                BlockFace.UP,
                PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK)),
        "chest private");
    cmd("rg flag spawn chest-access allow");
    check(
        !denied(
            new PlayerInteractEvent(
                guest,
                Item.get(0),
                Block.get(Block.CHEST, 0, l, 2, 20, 0),
                BlockFace.UP,
                PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK)),
        "chest public");
    cmd("rg flag spawn chest-access");
    check(
        denied(
            new EntityDamageByEntityEvent(
                guest, owner, EntityDamageEvent.DamageCause.ENTITY_ATTACK, 1f)),
        "pvp");
    guest.x = 4;
    check(
        denied(
            new EntityDamageByChildEntityEvent(
                guest, guest, owner, EntityDamageEvent.DamageCause.PROJECTILE, 1f)),
        "projectile from outside");
    check(
        denied(
            new EntityDamageByEntityEvent(
                owner, guest, EntityDamageEvent.DamageCause.ENTITY_ATTACK, 1f)),
        "pvp to outside");
    cmd("rg flag spawn entry deny");
    var a = outside.getLocation();
    var b = inside.getLocation();
    check(denied(new PlayerMoveEvent(guest, a, b)), "entry guest");
    check(!denied(new PlayerMoveEvent(member, a, b)), "entry member");
    check(
        denied(new PlayerTeleportEvent(guest, a, b, PlayerTeleportEvent.TeleportCause.ENDER_PEARL)),
        "pearl to private");
    check(!denied(new PlayerMoveEvent(guest, b, a)), "exit");
    check(
        denied(
            new LiquidFlowEvent(inside, (BlockLiquid) Block.get(Block.WATER, 0, l, 3, 20, 0), 1)),
        "water across edge");
    check(
        denied(
            new BlockPistonEvent(
                (BlockPistonBase) Block.get(Block.PISTON, 0, l, 3, 20, 0),
                BlockFace.WEST,
                List.of(),
                List.of(),
                true)),
        "piston head across edge");
    check(
        denied(new BlockDispenseEvent(outside, BlockFace.WEST, inside, Item.get(Item.BUCKET))),
        "dispenser across edge");
    check(
        denied(
            new PlayerBucketEmptyEvent(
                guest, inside, BlockFace.WEST, Item.get(Item.BUCKET), Item.get(0), true)),
        "bucket");
    var blast =
        new BlockExplodeEvent(
            outside, outside, new LinkedHashSet<>(List.of(inside, outside)), Set.of(inside), 1, 0);
    check(
        !denied(blast)
            && blast.getAffectedBlocks().equals(Set.of(outside))
            && blast.getIgnitions().isEmpty(),
        "explosion filters only private");
    cmd("rg flag spawn blocked-cmds /home,/spawn");
    guest.x = 2;
    check(denied(new PlayerCommandPreprocessEvent(guest, "/Test:HOME test ")), "blocked command");
    check(denied(new PlayerCommandPreprocessEvent(guest, "/\"home\" main")), "quoted command");
    check(!denied(new PlayerCommandPreprocessEvent(guest, "/home2")), "command prefix");
    cmd("rg flag spawn deny-spawn cow,pig");
    check(
        denied(new CreatureSpawnEvent(11, inside, CreatureSpawnEvent.SpawnReason.NATURAL, null)),
        "cow by name");
    check(
        !denied(new CreatureSpawnEvent(10, inside, CreatureSpawnEvent.SpawnReason.NATURAL, null)),
        "chicken unaffected");
    cmd("rg flag spawn mob-spawning deny");
    check(
        denied(new CreatureSpawnEvent(10, inside, CreatureSpawnEvent.SpawnReason.NATURAL, null)),
        "mob spawn");
    cmd("rg flag spawn -g nonmembers item-drop deny");
    check(
        denied(new PlayerDropItemEvent(guest, pick))
            && !denied(new PlayerDropItemEvent(owner, pick)),
        "group flag");
    check(
        "spawn/guest/false/deny"
            .equals(api.setPlaceholders(guest, "%wg_region%/%wg_role%/%wg_can_build%/%wg_pvp%")),
        "placeholder guest");
    check(
        "owner/true".equals(api.setPlaceholders(owner, "%wg_role%/%wg_can_build%")),
        "placeholder owner");
    cmd(guest, "rg pos1 2 10 0");
    cmd(guest, "rg pos2 10 20 1");
    cmd(guest, "rg claim bad");
    check(!wg.regionsAt(outside).contains("bad"), "claim collision");
    cmd(guest, "rg pos1 3 10 0");
    cmd(guest, "rg claim home");
    check(
        wg.regionsAt(outside).contains("home")
            && wg.canBuild(guest, outside)
            && !wg.canBuild(owner, outside),
        "claim");
    cmd(guest, "rg flag home build allow");
    check(!wg.canBuild(owner, outside), "owner cannot elevate");
    cmd(guest, "rg flag home pvp deny");
    check("deny".equals(wg.queryFlag(owner, outside, "pvp")), "owner can deny pvp");
    cmd("rg define -w nether other -2 0 -2 2 50 2");
    check(wg.regionsAt(inside).equals(List.of("spawn")), "world isolation");
    cmd("rg flag spawn exit deny");
    check(denied(new PlayerMoveEvent(guest, b, a)), "walk exit");
    check(
        !denied(new PlayerTeleportEvent(guest, b, a, PlayerTeleportEvent.TeleportCause.COMMAND)),
        "default teleport exit");
    cmd("rg flag spawn exit-via-teleport deny");
    check(
        denied(new PlayerTeleportEvent(guest, b, a, PlayerTeleportEvent.TeleportCause.ENDER_PEARL)),
        "pearl exit blocked");
    cmd("rg flag spawn greeting Hello %player_name%");
    member.last = "";
    check(
        !denied(new PlayerMoveEvent(member, a, b)) && "Hello Builder".equals(member.last),
        "greeting expands PAPI");
    cmd("stopfire world");
    check(denied(new BlockBurnEvent(outside)), "stopfire");
    cmd("allowfire world");
    check(!denied(new BlockBurnEvent(outside)), "allowfire");
    cmd("wg report");
    cmd("wg reload");
    check(!wg.canBuild(guest, inside) && wg.canBuild(member, inside), "reload");
    cmd("rg remove home");
    l.getChunk(0, 0, true);
    l.setBlock(inside, Block.get(Block.GLASS), false, false);
    l.setBlock(outside, Block.get(Block.GLASS), false, false);
    check(
        l.getBlock(inside).getId() == Block.GLASS && l.getBlock(outside).getId() == Block.GLASS,
        "real blocks created");
    var explosion = new Explosion(new Position(3.2, 20.5, 0.5, l), 3.0, outside);
    check(explosion.explode(), "core explosion executed");
    check(
        l.getBlock(inside).getId() == Block.GLASS && l.getBlock(outside).isAir(),
        "real explosion boundary");
    cmd("rg flag spawn tnt deny");
    var tnt =
        new cn.nukkit.entity.item.EntityPrimedTNT(
            l.getChunk(0, 0, true),
            cn.nukkit.entity.Entity.getDefaultNBT(inside).putShort("Fuse", 40));
    tnt.explode();
    check(l.getBlock(inside).getId() == Block.GLASS, "real tnt cancelled");
    tnt.close();
  }
}
