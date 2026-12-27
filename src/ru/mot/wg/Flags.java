package ru.mot.wg;

import static ru.mot.wg.Shape.require;

import java.util.*;

final class Flags {
  static final Set<String> STATE =
      words(
          """
passthrough build interact block-break block-place use damage-animals chest-access ride pvp sleep
respawn-anchors tnt vehicle-place vehicle-destroy lighter block-trampling frosted-ice-form
item-frame-rotation use-anvil creeper-explosion ghast-fireball other-explosion fire-spread lava-fire lightning coral-fade copper-fade rock-growth firework-damage entity-painting-destroy use-dripleaf
mob-damage mob-spawning wither-damage water-flow lava-flow snow-melt ice-form ice-melt
leaf-decay grass-growth mycelium-spread vine-growth crop-growth mushroom-growth tree-growth
entry exit enderpearl chorus-fruit-teleport exit-via-teleport item-pickup item-drop exp-drops invincible fall-damage
natural-health-regen natural-hunger-drain pistons send-chat receive-chat potion-splash
teleport-in teleport-out bucket-fill bucket-empty hopper dispense fire-damage projectile-launch
""");
  static final Set<String> SPECIAL =
      words("exit-override notify-enter notify-leave game-mode time-lock weather-lock");
  static final Set<String> TEXT =
      words(
          """
greeting farewell greeting-title farewell-title deny-message entry-deny-message exit-deny-message
teleport-message allowed-cmds blocked-cmds deny-spawn nonplayer-protection-domains
""");
  static final Set<String> NUMBER =
      words(
          """
heal-delay heal-amount heal-min-health heal-max-health feed-delay feed-amount feed-min-hunger feed-max-hunger
""");
  static final Set<String> POINT = Set.of("teleport", "spawn");
  static final Set<String> GROUP = words("all members nonmembers owners nonowners");
  static final SortedSet<String> ALL = new TreeSet<>();

  static {
    for (var s : List.of(STATE, TEXT, NUMBER, POINT, SPECIAL)) ALL.addAll(s);
  }

  static Set<String> words(String s) {
    return Set.of(s.strip().split("\\s+"));
  }

  static String group(String key) {
    return switch (key) {
      case "entry", "exit" -> "nonmembers";
      case "spawn" -> "members";
      default -> "all";
    };
  }

  record Rule(String group, String value) {
    Rule {
      require(GROUP.contains(group), "Группы " + GROUP);
      require(!value.isBlank() && value.length() <= 512, "Длина значения 1–512");
    }

    boolean applies(int role) {
      return switch (group) {
        case "members" -> role > 0;
        case "nonmembers" -> role == 0;
        case "owners" -> role == 2;
        case "nonowners" -> role != 2;
        default -> true;
      };
    }
  }

  static void check(String key, Rule r) {
    require(ALL.contains(key), "Неизвестный флаг " + key);
    String v = r.value;
    if (STATE.contains(key))
      require(v.equals("allow") || v.equals("deny"), "Укажите allow или deny");
    if (NUMBER.contains(key)) {
      double d = Double.parseDouble(v);
      require(Double.isFinite(d) && d >= -1000000 && d <= 1000000, "Число вне диапазона");
      if (!key.endsWith("health")) Integer.parseInt(v);
      if (!key.endsWith("amount")) require(d >= 0, "Требуется неотрицательное число");
    }
    if (SPECIAL.contains(key))
      switch (key) {
        case "time-lock" ->
            require(Math.abs((long) Integer.parseInt(v)) <= 24000, "Время от -24000 до 24000");
        case "weather-lock" ->
            require(Set.of("rain", "clear").contains(v), "Укажите rain либо clear");
        case "game-mode" ->
            require(
                Set.of("creative", "survival", "adventure").contains(v),
                "Укажите creative, survival либо adventure");
        default -> require(Set.of("true", "false").contains(v), "Укажите true либо false");
      }
    if (POINT.contains(key)) {
      String[] parts = v.split(" ");
      require(parts.length == 3, "Укажите here или x y z");
      Shape.check(
          Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }
    if (key.equals("deny-spawn"))
      for (String id : v.split(",", -1))
        require(Integer.parseInt(id.trim()) >= 0, "Нужны числовые ID мобов");
    if (key.endsWith("-cmds"))
      for (String cmd : v.split(",", -1)) require(!command(cmd).isEmpty(), "Пустая команда");
  }

  static String command(String input) {
    String c =
        input
            .strip()
            .toLowerCase(Locale.ROOT)
            .replaceFirst("^/+", "")
            .strip()
            .replaceAll("\\s+", " ");
    return c.replaceFirst("^[^ ]+:", "");
  }

  static boolean matches(String list, String input) {
    if (list == null) return false;
    String raw = command(input);
    for (String s : list.split(",")) {
      String k = command(s);
      if (k.equals("*") || raw.equals(k) || raw.startsWith(k + " ")) return true;
    }
    return false;
  }
}
