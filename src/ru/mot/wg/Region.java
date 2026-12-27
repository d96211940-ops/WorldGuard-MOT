package ru.mot.wg;

import static ru.mot.wg.Shape.require;

import java.util.*;

final class Region {
  static final String GLOBAL = "__global__";
  String id, world, parent;
  Shape shape;
  int priority;
  Map<UUID, String> owners = new TreeMap<>(), members = new TreeMap<>();
  Map<String, Flags.Rule> flags = new TreeMap<>();
  boolean claim;
  Set<String> ownerFlags = new TreeSet<>();

  Region(String world, String id, Shape shape) {
    this.world = world;
    this.id = id;
    this.shape = shape;
  }

  Region copy() {
    Region r = new Region(world, id, shape);
    r.parent = parent;
    r.priority = priority;
    r.claim = claim;
    r.ownerFlags.addAll(ownerFlags);
    r.members.putAll(members);
    r.owners.putAll(owners);
    r.flags.putAll(flags);
    return r;
  }

  boolean global() {
    return GLOBAL.equals(id);
  }

  long rank() {
    return global() ? Long.MIN_VALUE : priority;
  }

  void validate() {
    require(
        world != null && !world.isBlank() && id.matches("[a-z0-9_][a-z0-9_.-]{0,63}"),
        "Укажите ID из 1–64 символов a-z, 0-9, _, . или -");
    if (shape != null) require(shape.y1() >= -4096 && shape.y2() <= 4096, "Высота вне диапазона");
    if (global())
      require(shape == null && parent == null && priority == 0 && !claim, "Ошибка __global__");
    if (claim)
      require(
          shape != null && !owners.isEmpty() && priority == 0 && parent == null,
          "Нарушены ограничения привата");
    require(
        ownerFlags != null && flags.keySet().containsAll(ownerFlags), "Повреждены метки владельца");
    require(!members.containsValue(null) && !owners.containsValue(null), "Пустое имя");
    flags.forEach(Flags::check);
  }

  String type() {
    return global() ? "Глобальный" : shape == null ? "Шаблон" : shape.describe();
  }
}
