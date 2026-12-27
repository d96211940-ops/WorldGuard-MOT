package ru.mot.wg;

import cn.nukkit.Player;
import cn.nukkit.command.*;
import cn.nukkit.command.data.*;
import cn.nukkit.event.*;
import cn.nukkit.event.player.*;
import cn.nukkit.level.Position;
import cn.nukkit.plugin.PluginBase;
import java.io.*;
import java.util.*;
import ru.mot.papi.PlaceholderAPI;

public final class WorldGuard extends PluginBase implements Listener {
  Regions regions = new Regions(List.of());
  Store store;
  boolean locked = true;
  final Set<UUID> bypass = new HashSet<>(), god = new HashSet<>();
  final Set<String> noFire = new HashSet<>();
  final Map<UUID, Long> notices = new HashMap<>();
  private Commands commands;
  private Protection protection;
  private PlaceholderAPI api;

  public void onEnable() {
    boolean fresh = !new File(getDataFolder(), "config.yml").exists();
    saveDefaultConfig();
    store = new Store(getDataFolder().toPath());
    try {
      regions = store.load(fresh);
      locked = false;
    } catch (Exception ex) {
      getLogger().error("Ошибка regions.json. Вход заблокирован до /wg reload. " + ex);
    }
    commands = new Commands(this);
    protection = new Protection(this, commands);
    var pm = getServer().getPluginManager();
    pm.registerEvents(this, this);
    pm.registerEvents(protection, this);
    pm.registerEvents(new Environment(this), this);
    getServer().getScheduler().scheduleRepeatingTask(this, protection::tick, 20);
    suggest(
        "region",
        "help bypass wand pos1 pos2 poly clear expand claim define redefine remove list info select"
            + " flags flag setparent setpriority addmember removemember addowner removeowner"
            + " teleport save load");
    suggest("worldguard", "help version status reload bypass report");
    api = PlaceholderAPI.getInstance();
    if (!api.register(this, "wg", this::placeholder))
      getLogger().error("Префикс wg занят. Подстановки недоступны.");
    getLogger().info("MOT • Регионов " + regions.data.size() + " • Флагов " + Flags.ALL.size());
  }

  private void suggest(String name, String choices) {
    if (getCommand(name) instanceof Command c) {
      var params = new LinkedHashMap<String, CommandParameter[]>();
      params.put(
          "default",
          new CommandParameter[] {
            CommandParameter.newEnum(name + "_action", true, choices.split(" ")),
            CommandParameter.newType("args", true, CommandParamType.RAWTEXT)
          });
      c.setCommandParameters(params);
    }
  }

  public void onDisable() {
    if (protection != null)
      for (var player : getServer().getOnlinePlayers().values())
        protection.effects.clear(player, true);
    if (api != null && api.isEnabled()) api.unregister(this, "wg");
    notices.clear();
    bypass.clear();
    god.clear();
    noFire.clear();
  }

  @EventHandler
  public void login(PlayerLoginEvent e) {
    if (locked) {
      e.setKickMessage("Ошибка загрузки регионов. Сообщите администрации.");
      e.setCancelled();
    }
  }

  @EventHandler
  public void quit(PlayerQuitEvent e) {
    var id = e.getPlayer().getUniqueId();
    god.remove(id);
    bypass.remove(id);
    notices.remove(id);
    commands.selections.remove(id);
    protection.forget(id);
    protection.effects.clear(e.getPlayer(), false);
  }

  @Override
  public boolean onCommand(CommandSender s, Command c, String label, String[] args) {
    try {
      String name = Commands.lower(c.getName());
      var input = new ArrayList<>(Arrays.asList(args));
      if (name.equals("worldguard") || name.equals("region"))
        commands.run(s, name.equals("worldguard"), input);
      else commands.admin(s, name, input);
    } catch (NumberFormatException e) {
      s.sendMessage("§7Проверьте числовые аргументы.");
    } catch (IllegalArgumentException e) {
      s.sendMessage("§7" + e.getMessage());
    } catch (Exception e) {
      getLogger().error("Ошибка команды " + e);
      s.sendMessage("§7Операция не выполнена. Проверьте консоль.");
    }
    return true;
  }

  void commit(Regions next) throws IOException {
    if (locked) throw new IOException("Хранилище закрыто");
    store.save(next);
    regions = next;
  }

  void reloadData() throws IOException {
    Regions next = store.load(false);
    reloadConfig();
    regions = next;
    locked = false;
  }

  static String world(Position p) {
    return p.getLevel().getFolderName();
  }

  Regions.View view(Position pos, Player p) {
    return regions.at(
        world(pos),
        pos.getFloorX(),
        pos.getFloorY(),
        pos.getFloorZ(),
        p == null ? null : p.getUniqueId());
  }

  boolean bypass(Player player) {
    return player != null
        && bypass.contains(player.getUniqueId())
        && player.hasPermission("worldguard.bypass");
  }

  public boolean canBuild(Player p, Position pos) {
    return !locked && (bypass(p) || view(pos, p).build());
  }

  public boolean canBreak(Player p, Position pos) {
    return !locked && (bypass(p) || view(pos, p).can("block-break"));
  }

  public boolean canPlace(Player p, Position pos) {
    return !locked && (bypass(p) || view(pos, p).can("block-place"));
  }

  public List<String> regionsAt(Position pos) {
    return view(pos, null).hits.stream().map(r -> r.id).toList();
  }

  public String queryFlag(Player player, Position pos, String flag) {
    Shape.require(Flags.ALL.contains(flag), "Неизвестный флаг");
    return view(pos, player).value(flag);
  }

  String placeholder(Player p, String key) {
    if (key.equals("total")) return "" + regions.data.size();
    if (p == null || p.getLevel() == null) return null;
    var v = view(p, p);
    var r = v.first();
    return switch (key) {
      case "region", "name" -> r == null ? "-" : r.id;
      case "regions" -> String.join(", ", regionsAt(p));
      case "priority" -> r == null || r.global() ? "-" : "" + r.priority;
      case "owners" -> r == null ? "" : String.join(", ", r.owners.values());
      case "members" -> r == null ? "" : String.join(", ", r.members.values());
      case "role" ->
          r == null
              ? "none"
              : switch (v.association(r)) {
                case 2 -> "owner";
                case 1 -> "member";
                default -> "guest";
              };
      case "can_build" -> "" + canBuild(p, p);
      case "can_break" -> "" + canBreak(p, p);
      case "can_place" -> "" + canPlace(p, p);
      case "pvp" -> v.denied("pvp") ? "deny" : "allow";
      case "bypass" -> "" + bypass(p);
      default ->
          key.startsWith("flag_") && Flags.ALL.contains(key.substring(5).replace('_', '-'))
              ? Objects.toString(v.value(key.substring(5).replace('_', '-')), "unset")
              : null;
    };
  }

  String render(Player p, String value) {
    String text =
        value
            .replace("\\n", "\n")
            .replace("%name%", p.getName())
            .replace("%world%", world(p))
            .replace("%id%", p.getUniqueId().toString())
            .replace("%online%", "" + getServer().getOnlinePlayers().size())
            .replace("%health%", "" + p.getHealth())
            .replaceAll("(?i)&([0-9a-fklmnor])", "§$1");
    return api != null && api.isEnabled() ? api.setPlaceholders(p, text) : text;
  }

  void deny(Cancellable e, Player p, Regions.View v, String key) {
    e.setCancelled();
    if (p == null) return;
    long now = System.currentTimeMillis();
    if (now - notices.getOrDefault(p.getUniqueId(), 0L) < 700) return;
    notices.put(p.getUniqueId(), now);
    String msg = v.value(key);
    if (msg == null) msg = getConfig().getString(key, "&7Действие запрещено.");
    if (!msg.isBlank()) p.sendMessage(render(p, msg));
  }

  boolean listed(Player p, String action, int id) {
    return !p.hasPermission("worldguard.blacklist.exempt")
        && getConfig().getIntegerList("blacklist-" + action).contains(id);
  }
}
