package ru.mot.wg;

import static ru.mot.wg.Shape.require;

import java.util.*;

final class Regions {
  private static final Comparator<Region> ORDER =
      Comparator.comparingLong(Region::rank).reversed().thenComparing(r -> r.id);
  private final Map<String, Map<String, Region>> worlds = new TreeMap<>();
  private final Map<String, Node> roots = new HashMap<>();
  private final Map<Region, List<Region>> chains = new HashMap<>();
  final List<Region> data;

  Regions(Collection<Region> regions) {
    for (Region r : regions) {
      r.validate();
      require(
          worlds.computeIfAbsent(r.world, k -> new TreeMap<>()).put(r.id, r) == null,
          "Повтор ID " + r.id);
    }
    var sorted = new ArrayList<Region>();
    worlds.forEach(
        (world, table) -> {
          var shapes = new ArrayList<Region>();
          for (var r : table.values()) {
            sorted.add(r);
            if (r.shape != null) shapes.add(r);
            List<Region> chain = new ArrayList<>();
            for (Region item = r; item != null; item = table.get(item.parent)) {
              require(!chain.contains(item) && chain.size() < 64, "Цикл или глубина более 64");
              chain.add(item);
              if (item.parent == null) break;
              require(
                  !item.parent.equals(Region.GLOBAL) && table.containsKey(item.parent),
                  "Родитель не найден");
            }
            chains.put(r, List.copyOf(chain));
          }
          if (!shapes.isEmpty()) roots.put(world, new Node(shapes));
        });
    data = List.copyOf(sorted);
  }

  Region get(String world, String id) {
    return worlds.getOrDefault(world, Map.of()).get(id);
  }

  Collection<Region> all(String world) {
    return worlds.getOrDefault(world, Map.of()).values();
  }

  Regions update(Region r, boolean delete) {
    List<Region> next = new ArrayList<>(data);
    next.remove(get(r.world, r.id));
    if (!delete) next.add(r);
    return new Regions(next);
  }

  private static final class Node {
    int x1 = Integer.MAX_VALUE,
        z1 = Integer.MAX_VALUE,
        x2 = Integer.MIN_VALUE,
        z2 = Integer.MIN_VALUE;
    List<Region> leaf;
    Node left, right;

    Node(List<Region> list) {
      for (var r : list) {
        Shape s = r.shape;
        x1 = Math.min(x1, s.x1());
        x2 = Math.max(x2, s.x2());
        z1 = Math.min(z1, s.z1());
        z2 = Math.max(z2, s.z2());
      }
      if (list.size() <= 8) {
        leaf = List.copyOf(list);
        return;
      }
      boolean x = x2 - x1 >= z2 - z1;
      list.sort(
          Comparator.comparingInt(
              r -> x ? r.shape.x1() + r.shape.x2() : r.shape.z1() + r.shape.z2()));
      int mid = list.size() / 2;
      left = new Node(list.subList(0, mid));
      right = new Node(list.subList(mid, list.size()));
    }

    void find(int x, int y, int z, List<Region> hits) {
      if (x < x1 || x > x2 || z < z1 || z > z2) return;
      if (leaf != null) {
        for (Region r : leaf) if (r.shape.contains(x, y, z)) hits.add(r);
      } else {
        left.find(x, y, z, hits);
        right.find(x, y, z, hits);
      }
    }
  }

  int role(Region r, UUID user) {
    if (user == null) return 0;
    int role = 0;
    for (var item : chains.getOrDefault(r, List.of(r))) {
      if (item.owners.containsKey(user)) return 2;
      if (item.members.containsKey(user)) role = 1;
    }
    return role;
  }

  Flags.Rule rule(Region r, String key) {
    for (var item : chains.getOrDefault(r, List.of(r))) {
      var f = item.flags.get(key);
      if (f != null) return f;
    }
    return null;
  }

  View at(String world, int x, int y, int z, UUID user) {
    var hits = new ArrayList<Region>();
    var root = roots.get(world);
    if (root != null) root.find(x, y, z, hits);
    if (hits.size() > 1) hits.sort(ORDER);
    var g = get(world, Region.GLOBAL);
    if (g != null) hits.add(g);
    return new View(hits, user, null);
  }

  final class View {
    final List<Region> hits;
    final UUID user;
    final View source;

    View(List<Region> hits, UUID user, View source) {
      this.hits = hits;
      this.user = user;
      this.source = source;
    }

    View from(View origin) {
      return new View(hits, null, origin);
    }

    Region first() {
      return hits.isEmpty() ? null : hits.getFirst();
    }

    int association(Region r) {
      if (source == null) return role(r, user);
      if (source.hits.contains(r) && (!r.global() || source.hits.size() == 1)) return 1;
      var domains = rule(r, "nonplayer-protection-domains");
      if (domains != null)
        for (Region src : source.hits) {
          if (src.global() && !r.global()) continue;
          var other = rule(src, "nonplayer-protection-domains");
          if (other != null)
            for (String a : domains.value().split(","))
              for (String b : other.value().split(","))
                if (!a.isBlank() && a.trim().equalsIgnoreCase(b.trim())) return 1;
        }
      return 0;
    }

    String local(Region r, String key) {
      var f = rule(r, key);
      return f != null && (f.group().equals("all") || f.applies(association(r))) ? f.value() : null;
    }

    String value(String key) {
      long rank = 0;
      String answer = null;
      for (var r : hits) {
        if (answer != null && rank != r.rank()) break;
        String v = local(r, key);
        if (v == null) continue;
        if (Flags.STATE.contains(key) && v.equals("deny")) return v;
        if (answer == null) {
          rank = r.rank();
          answer = v;
        }
      }
      return answer;
    }

    boolean denied(String key) {
      return "deny".equals(value(key));
    }

    boolean allowed(String key) {
      return "allow".equals(value(key));
    }

    boolean protects(Region r) {
      String pass = local(r, "passthrough");
      if (pass != null) return pass.equals("deny");
      return !r.global() || !r.owners.isEmpty() || !r.members.isEmpty();
    }

    boolean build() {
      Long top = null;
      for (var r : hits) {
        if (top != null && top != r.rank()) break;
        String explicit = local(r, "build");
        if (r.global() && "allow".equals(explicit)) explicit = null;
        if (explicit == null && !protects(r)) continue;
        if (explicit == null ? association(r) == 0 : explicit.equals("deny")) return false;
        top = r.rank();
      }
      return true;
    }

    boolean can(String key) {
      String result = value(key);
      if (result == null
          && switch (key) {
            case "use",
                    "use-dripleaf",
                    "chest-access",
                    "sleep",
                    "ride",
                    "item-frame-rotation",
                    "use-anvil",
                    "respawn-anchors",
                    "block-trampling" ->
                true;
            default -> false;
          }) result = value("interact");
      if (result == null && key.equals("bucket-empty")) result = value("block-place");
      if (result == null && key.equals("bucket-fill")) result = value("block-break");
      return result == null ? build() : result.equals("allow");
    }

    boolean crosses(View destination, String key) {
      if (!denied(key)) return false;
      for (var r : hits)
        if (!destination.hits.contains(r) && "deny".equals(local(r, key))) return true;
      return !destination.denied(key);
    }

    double number(String key, double fallback) {
      var v = value(key);
      return v == null ? fallback : Double.parseDouble(v);
    }
  }
}
