package ru.mot.wg;

import static ru.mot.wg.Shape.require;
import static ru.mot.wg.WorldGuard.world;

import cn.nukkit.Player;
import cn.nukkit.command.CommandSender;
import cn.nukkit.item.Item;
import cn.nukkit.level.*;
import cn.nukkit.nbt.tag.CompoundTag;
import java.io.IOException;
import java.util.*;

final class Commands {
  final WorldGuard wg;
  final Map<UUID, Selection> selections = new HashMap<>();

  Commands(WorldGuard plugin) {
    wg = plugin;
  }

  static final class Selection {
    String world;
    int[] a, b;
    List<Shape.Point> polygon = new ArrayList<>();

    Selection(String w) {
      world = w;
    }

    Shape shape() {
      require(a != null && b != null, "Сначала /rg pos1 и /rg pos2 либо /rg poly");
      return polygon.isEmpty()
          ? Shape.box(a[0], a[1], a[2], b[0], b[1], b[2])
          : Shape.prism(a[1], b[1], polygon);
    }

    void set(Shape s) {
      a = new int[] {s.x1(), s.y1(), s.z1()};
      b = new int[] {s.x2(), s.y2(), s.z2()};
      polygon = new ArrayList<>(s.polygon());
    }
  }

  static String lower(String s) {
    return s.toLowerCase(Locale.ROOT);
  }

  static String pop(List<String> a) {
    require(!a.isEmpty(), "Не хватает аргументов. Введите /rg help");
    return a.removeFirst();
  }

  static void say(CommandSender s, String msg) {
    s.sendMessage("§8[§fWG§8] §7" + msg);
  }

  static void permission(boolean ok) {
    require(ok, "Недостаточно прав.");
  }

  static void player(Player p) {
    require(p != null, "Команда доступна в игре.");
  }

  static int[] xyz(List<String> a) {
    int x = Integer.parseInt(pop(a)), y = Integer.parseInt(pop(a)), z = Integer.parseInt(pop(a));
    Shape.check(x, y, z);
    return new int[] {x, y, z};
  }

  static int[] xyz(Position p) {
    return new int[] {p.getFloorX(), p.getFloorY(), p.getFloorZ()};
  }

  static Position point(Level l, String value) {
    int[] v = xyz(new ArrayList<>(List.of(value.split(" "))));
    require(v[1] >= l.getMinBlockY() && v[1] <= l.getMaxBlockY(), "Высота за пределами мира");
    return new Position(v[0] + 0.5, v[1], v[2] + 0.5, l);
  }

  Selection selection(Player p) {
    player(p);
    return selections.compute(
        p.getUniqueId(),
        (id, s) -> s != null && s.world.equals(world(p)) ? s : new Selection(world(p)));
  }

  void mark(Player p, boolean first, int[] pos) {
    Selection s = selection(p);
    s.polygon.clear();
    if (first) s.a = pos;
    else s.b = pos;
    say(p, "Точка " + (first ? 1 : 2) + " §f" + Arrays.toString(pos));
  }

  boolean wand(Item item) {
    return item != null
        && item.getId() == Item.WOODEN_AXE
        && item.getNamedTagEntry("mot_wg") != null;
  }

  void select(Player p, String cmd, List<String> args) {
    player(p);
    Selection s = selection(p);
    switch (cmd) {
      case "wand" -> {
        Item tool =
            Item.get(Item.WOODEN_AXE)
                .setNamedTag(new CompoundTag().putBoolean("mot_wg", true))
                .setCustomName("§7Выделение §fWG");
        require(p.getInventory().addItem(tool).length == 0, "Нет места в инвентаре");
        say(p, "Удар — точка 1, использование — точка 2. Можно также /rg pos1 и /rg pos2.");
      }
      case "clear" -> {
        selections.remove(p.getUniqueId());
        say(p, "Выделение снято.");
      }
      case "expand" -> {
        require(args.isEmpty() || pop(args).equalsIgnoreCase("vert"), "/rg expand vert");
        var shape = s.shape();
        s.set(
            new Shape(
                shape.x1(),
                p.getLevel().getMinBlockY(),
                shape.z1(),
                shape.x2(),
                p.getLevel().getMaxBlockY(),
                shape.z2(),
                shape.polygon()));
        say(p, s.shape().describe());
      }
      case "poly" -> {
        int[] q = args.isEmpty() ? xyz(p) : xyz(args);
        require(s.polygon.size() < 128, "Уже 128 вершин.");
        if (s.polygon.isEmpty()) {
          s.a = q.clone();
          s.b = q.clone();
        }
        s.a[1] = Math.min(s.a[1], q[1]);
        s.b[1] = Math.max(s.b[1], q[1]);
        s.polygon.add(new Shape.Point(q[0], q[2]));
        say(p, "Вершин " + s.polygon.size() + " §f" + Arrays.toString(q));
      }
      default -> mark(p, cmd.equals("pos1"), args.isEmpty() ? xyz(p) : xyz(args));
    }
  }

  UUID resolve(String name, Player self) {
    if (self != null && self.getName().equalsIgnoreCase(name)) return self.getUniqueId();
    if (name.matches("(?i)[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")) return UUID.fromString(name);
    Player target = wg.getServer().getPlayerExact(name);
    if (target != null) return target.getUniqueId();
    return wg.getServer()
        .lookupName(name)
        .orElseThrow(
            () -> new IllegalArgumentException("Игрок " + name + " ещё не заходил. Укажите UUID."));
  }

  void claim(Player p, Region r, boolean create) {
    player(p);
    permission(p.hasPermission("worldguard.claim"));
    var config = wg.getConfig();
    var worlds = config.getStringList("claim-worlds");
    require(worlds.isEmpty() || worlds.contains(r.world), "В этом мире приват отключён.");
    require(
        r.shape.boundVolume() <= config.getInt("max-volume", 1000000), "Превышен объём привата");
    int count = 0;
    for (var other : wg.regions.all(r.world)) {
      if (other.id.equals(r.id)) continue;
      if (other.claim && other.owners.containsKey(p.getUniqueId())) count++;
      require(other.shape == null || !r.shape.intersects(other.shape), "Пересечение с " + other.id);
    }
    require(!create || count < config.getInt("max-claims", 3), "Исчерпан лимит приватов.");
    r.claim = true;
    r.owners.put(p.getUniqueId(), p.getName());
  }

  private void guide(CommandSender s, boolean admin) {
    say(s, "/rg wand | pos1 [x y z] | pos2 [x y z] | poly [x y z] | clear | expand vert");
    say(s, "/rg claim <id> | info [id] | select <id> | list [страница] | flags [id]");
    say(s, "/rg addmember|removemember <id> <ник> · /rg remove|redefine <id>");
    say(s, "/rg flag <id> [-g группа] <флаг> [значение] · Без значения — сброс");
    if (admin) {
      say(s, "/rg define <id> [x1 y1 z1 x2 y2 z2] [владелец] | define -g <шаблон>");
      say(
          s,
          "/rg addowner|removeowner <id> <ник> | setparent <id> [родитель] | setpriority <id>"
              + " <число>");
      say(s, "/rg teleport <id> | save | load · Мир задаётся через -w <мир>");
    }
  }

  void admin(CommandSender sender, String cmd, List<String> args) {
    permission(sender.hasPermission("worldguard.admin"));
    Player self = sender instanceof Player p ? p : null;
    if (cmd.equals("stopfire") || cmd.equals("allowfire")) {
      var level =
          args.isEmpty()
              ? (self == null ? wg.getServer().getDefaultLevel() : self.getLevel())
              : wg.getServer().getLevelByName(pop(args));
      require(level != null && args.isEmpty(), "Укажите загруженный мир.");
      boolean stop = cmd.equals("stopfire");
      if (stop) wg.noFire.add(level.getFolderName());
      else wg.noFire.remove(level.getFolderName());
      say(
          sender,
          level.getFolderName()
              + " · "
              + (stop
                  ? "распространение огня приостановлено"
                  : "действуют региональные настройки огня"));
      return;
    }
    boolean silent = args.remove("-s");
    var target = args.isEmpty() ? self : wg.getServer().getPlayerExact(String.join(" ", args));
    require(target != null, "Укажите точное имя игрока онлайн.");
    String msg =
        switch (cmd) {
          case "god" -> {
            wg.god.add(target.getUniqueId());
            yield "Неуязвимость включена";
          }
          case "ungod" -> {
            wg.god.remove(target.getUniqueId());
            yield "Неуязвимость выключена";
          }
          case "heal" -> {
            target.setHealth(target.getMaxHealth());
            target.getFoodData().setLevel(20);
            target.extinguish();
            yield "Здоровье восстановлено";
          }
          case "slay" -> {
            target.kill();
            yield "Команда slay выполнена";
          }
          default -> throw new IllegalArgumentException("Неизвестная команда");
        };
    if (!silent && target != sender) say(target, msg);
    say(sender, msg + " · " + target.getName());
  }

  void run(CommandSender s, boolean main, List<String> args) throws IOException {
    Player p = s instanceof Player who ? who : null;
    boolean admin = s.hasPermission("worldguard.admin");
    String cmd = args.isEmpty() ? "help" : lower(pop(args));
    if (!main && (cmd.equals("bypass") || cmd.equals("toggle-bypass"))) {
      cmd = "bypass";
      main = true;
    }
    if (main) {
      switch (cmd) {
        case "version", "status" ->
            say(
                s,
                wg.getFullName()
                    + " · регионов "
                    + wg.regions.data.size()
                    + " · флагов "
                    + Flags.ALL.size()
                    + (wg.locked ? " · БЛОКИРОВКА" : " · активен"));
        case "report" -> {
          permission(admin);
          var out = new ArrayList<String>();
          out.add(wg.getFullName());
          out.add("Java " + Runtime.version());
          out.add("Regions " + wg.regions.data.size() + " / locked " + wg.locked);
          out.add("Flags " + String.join(" ", Flags.ALL));
          for (var level : wg.getServer().getLevels().values())
            out.add(level.getFolderName() + " " + wg.regions.all(level.getFolderName()).size());
          for (var plugin : wg.getServer().getPluginManager().getPlugins().values())
            out.add(plugin.getDescription().getFullName() + " " + plugin.isEnabled());
          java.nio.file.Files.write(wg.getDataFolder().toPath().resolve("report.txt"), out);
          say(s, "Отчёт записан в plugins/WorldGuard/report.txt");
        }
        case "reload" -> {
          permission(admin);
          wg.reloadData();
          say(s, "Настройки и регионы перечитаны.");
        }
        case "bypass" -> {
          player(p);
          permission(p.hasPermission("worldguard.bypass"));
          boolean on = !wg.bypass(p);
          if (!args.isEmpty()) {
            String arg = lower(pop(args));
            require(Set.of("on", "off").contains(arg), "/wg bypass [on|off]");
            on = arg.equals("on");
          }
          if (on) wg.bypass.add(p.getUniqueId());
          else wg.bypass.remove(p.getUniqueId());
          say(s, "Обход " + (on ? "включён" : "выключен"));
        }
        default -> say(s, "/wg status | reload | report | bypass [on|off] · /rg help");
      }
      return;
    }
    require(!wg.locked, "Ошибка хранилища. Проверьте regions.json и выполните /wg reload.");
    cmd =
        switch (cmd) {
          case "d", "def" -> "define";
          case "del", "delete", "rem" -> "remove";
          case "redef" -> "redefine";
          case "i" -> "info";
          case "am" -> "addmember";
          case "rm" -> "removemember";
          case "ao" -> "addowner";
          case "ro" -> "removeowner";
          case "tp" -> "teleport";
          case "f" -> "flag";
          case "pri", "priority" -> "setpriority";
          case "parent" -> "setparent";
          default -> cmd;
        };
    if (cmd.equals("help")) {
      guide(s, admin);
      return;
    }
    if (cmd.equals("save") || cmd.equals("load")) {
      permission(admin);
      if (cmd.equals("load")) wg.reloadData();
      else wg.commit(wg.regions);
      say(s, "Регионов " + wg.regions.data.size());
      return;
    }
    if (Set.of("pos1", "pos2", "clear", "poly", "wand", "expand").contains(cmd)) {
      permission(admin || s.hasPermission("worldguard.claim"));
      select(p, cmd, args);
      return;
    }
    Level level = p == null ? wg.getServer().getDefaultLevel() : p.getLevel();
    int w = args.indexOf("-w");
    if (w >= 0) {
      permission(admin);
      require(w + 1 < args.size(), "После -w укажите мир");
      args.remove(w);
      level = wg.getServer().getLevelByName(args.remove(w));
      require(level != null, "Мир не загружен.");
    }
    String world = level.getFolderName();
    Regions db = wg.regions;
    if (cmd.equals("list")) {
      int page = args.isEmpty() ? 1 : Integer.parseInt(pop(args));
      var ids =
          db.all(world).stream()
              .filter(r -> admin || p != null && db.role(r, p.getUniqueId()) > 0)
              .map(r -> r.id)
              .toList();
      int pages = Math.max(1, (ids.size() + 9) / 10);
      require(page >= 1 && page <= pages, "Страницы 1–" + pages);
      say(
          s,
          world
              + " · "
              + page
              + "/"
              + pages
              + " · "
              + String.join(", ", ids.subList((page - 1) * 10, Math.min(ids.size(), page * 10))));
      return;
    }
    if (cmd.equals("flags") && args.isEmpty()) {
      say(s, String.join(", ", Flags.ALL));
      return;
    }
    if (cmd.equals("info") && args.isEmpty()) {
      player(p);
      require(level == p.getLevel(), "Укажите ID");
      var list = wg.regionsAt(p);
      require(!list.isEmpty(), "Здесь нет регионов.");
      say(s, String.join(", ", list));
      args.add(list.getFirst());
    }
    boolean template = cmd.equals("define") && args.remove("-g");
    String id = lower(pop(args));
    Region old = db.get(world, id);
    boolean global = id.equals(Region.GLOBAL);
    if (global && old == null) old = new Region(world, id, null);
    if (cmd.equals("define") || cmd.equals("claim") || cmd.equals("redefine")) {
      boolean change = cmd.equals("redefine"), priv = cmd.equals("claim");
      require(
          !global && (change ? old != null : old == null),
          change ? "Регион не найден" : "ID занят");
      if (!priv && !admin)
        permission(
            change
                && old.claim
                && p != null
                && old.owners.containsKey(p.getUniqueId())
                && s.hasPermission("worldguard.manage"));
      Shape shape = null;
      if (!template) {
        if (admin && !priv && args.size() >= 6 && args.getFirst().matches("-?[0-9]+")) {
          int[] a = xyz(args), b = xyz(args);
          shape = Shape.box(a[0], a[1], a[2], b[0], b[1], b[2]);
        } else {
          player(p);
          require(p.getLevel() == level, "Выделение находится в другом мире");
          shape = selection(p).shape();
        }
        require(
            shape.y1() >= level.getMinBlockY() && shape.y2() <= level.getMaxBlockY(),
            "Высота вне мира");
      }
      Region r = change ? old.copy() : new Region(world, id, shape);
      r.shape = shape;
      if (priv || change && !admin) claim(p, r, !change);
      else if (!change) {
        for (String name : args) r.owners.put(resolve(name, p), name);
        args.clear();
      }
      require(args.isEmpty(), "Лишние аргументы.");
      wg.commit(db.update(r, false));
      say(s, id + " · " + r.type());
      return;
    }
    require(old != null, "Регион не найден.");
    Region r = old.copy();
    boolean own =
        p != null
            && r.claim
            && r.owners.containsKey(p.getUniqueId())
            && s.hasPermission("worldguard.manage");
    switch (cmd) {
      case "select" -> {
        player(p);
        require(
            r.shape != null && p.getLevel() == level,
            "Нужно находиться в мире региона с границами.");
        selection(p).set(r.shape);
        say(s, r.type());
        return;
      }
      case "info", "flags" -> {
        if (cmd.equals("info")) {
          say(
              s,
              id
                  + " · "
                  + world
                  + " · "
                  + r.type()
                  + " · приоритет "
                  + (global ? "min" : r.priority)
                  + " · родитель "
                  + Objects.toString(r.parent, "—"));
          say(s, "Владельцы " + r.owners.values() + " · участники " + r.members.values());
        }
        if (r.flags.isEmpty()) say(s, "Явных флагов нет.");
        r.flags.forEach((key, f) -> say(s, key + " [" + f.group() + "] §f" + f.value()));
        return;
      }
      case "teleport" -> {
        player(p);
        permission(admin || s.hasPermission("worldguard.teleport"));
        var f = db.rule(old, "teleport");
        require(
            f != null && f.applies(db.role(old, p.getUniqueId())), "Нет доступной точки teleport.");
        require(p.teleport(point(level, f.value())), "Телепортация отменена.");
        var msg = db.rule(old, "teleport-message");
        if (msg != null && msg.applies(db.role(old, p.getUniqueId())))
          p.sendMessage(wg.render(p, msg.value()));
        return;
      }
      case "remove" -> {
        permission(admin || own);
        require(args.isEmpty(), "Укажите только ID.");
        require(
            db.all(world).stream().noneMatch(child -> id.equals(child.parent)),
            "Сначала отвяжите дочерние регионы.");
        wg.commit(db.update(r, true));
        say(s, "Удалён " + id);
        return;
      }
      case "setpriority" -> {
        permission(admin && !global && !r.claim);
        r.priority = Integer.parseInt(pop(args));
      }
      case "setparent" -> {
        permission(admin && !global && !r.claim);
        r.parent = args.isEmpty() ? null : lower(pop(args));
      }
      case "addowner", "removeowner", "addmember", "removemember" -> {
        boolean owner = cmd.endsWith("owner");
        permission(admin || own && !owner);
        var target = owner ? r.owners : r.members;
        require(!args.isEmpty(), "Укажите имя игрока либо UUID.");
        for (String name : args) {
          UUID uuid = resolve(name, p);
          if (cmd.startsWith("add")) target.put(uuid, name);
          else require(target.remove(uuid) != null, "Игрок не указан в списке");
        }
        require(admin || target.size() <= 64, "Не более 64 участников.");
        args.clear();
      }
      case "flag" -> {
        permission(admin || own);
        String group = null;
        if (!args.isEmpty() && args.getFirst().equals("-g")) {
          pop(args);
          group = lower(pop(args));
        }
        String key = lower(pop(args));
        if (!args.isEmpty() && args.getFirst().equals("-g")) {
          pop(args);
          group = lower(pop(args));
        }
        require(Flags.ALL.contains(key), "Неизвестный флаг. Список /rg flags");
        if (!admin) {
          permission(
              group == null
                  && wg.getConfig().getStringList("owner-deny-flags").contains(key)
                  && Flags.STATE.contains(key));
          permission(args.isEmpty() || String.join(" ", args).equalsIgnoreCase("deny"));
          var prev = r.flags.get(key);
          permission(
              prev == null
                  || prev.value().equals("deny")
                      && prev.group().equals(Flags.group(key))
                      && r.ownerFlags.contains(key));
          if (args.isEmpty()) r.ownerFlags.remove(key);
          else r.ownerFlags.add(key);
        } else r.ownerFlags.remove(key);
        if (args.isEmpty()) r.flags.remove(key);
        else {
          String value = String.join(" ", args);
          if (Flags.STATE.contains(key) || Flags.SPECIAL.contains(key)) value = lower(value);
          if (key.equals("deny-spawn")) {
            var ids = new TreeSet<String>();
            for (String input : value.split(",", -1)) {
              var name = lower(input.trim());
              if (name.matches("[0-9]+")) ids.add(name);
              else {
                String full = name.contains(":") ? name : "minecraft:" + name;
                ids.add(
                    cn.nukkit.entity.Entity.getEntityRuntimeMapping().entrySet().stream()
                        .filter(entry -> full.equalsIgnoreCase(entry.getValue()))
                        .map(entry -> entry.getKey().toString())
                        .findFirst()
                        .orElseThrow(
                            () -> new IllegalArgumentException("Неизвестный моб " + name)));
              }
            }
            value = String.join(",", ids);
          }
          if (Flags.POINT.contains(key)) {
            if (value.equalsIgnoreCase("here")) {
              player(p);
              require(level == p.getLevel(), "Другой мир.");
              value = p.getFloorX() + " " + p.getFloorY() + " " + p.getFloorZ();
            }
            point(level, value);
          }
          var f = new Flags.Rule(group == null ? Flags.group(key) : group, value);
          Flags.check(key, f);
          r.flags.put(key, f);
          args.clear();
        }
      }
      default -> throw new IllegalArgumentException("Справка /rg help");
    }
    require(args.isEmpty(), "Лишние аргументы.");
    wg.commit(db.update(r, false));
    say(s, "Сохранено §f" + world + " / " + id + " §7· " + cmd);
  }
}
