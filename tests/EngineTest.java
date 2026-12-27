package ru.mot.wg;

import static ru.mot.wg.Shape.*;

import java.nio.file.*;
import java.util.*;

public final class EngineTest {
  static int checks;

  static void test(boolean ok, String name) {
    if (!ok) throw new AssertionError(name);
    checks++;
  }

  static void invalid(Runnable job) {
    try {
      job.run();
      throw new AssertionError("Invalid input accepted");
    } catch (IllegalArgumentException ex) {
      checks++;
    }
  }

  static Region region(String id) {
    return new Region("earth", id, box(-8, 0, -8, 8, 12, 8));
  }

  static void flag(Region r, String key, String value) {
    r.flags.put(key, new Flags.Rule(Flags.group(key), value));
  }

  public static void main(String[] args) throws Exception {
    var polygon =
        prism(
            -5,
            5,
            List.of(
                new Point(0, 0),
                new Point(5, 0),
                new Point(5, 2),
                new Point(2, 2),
                new Point(2, 5),
                new Point(0, 5)));
    test(polygon.contains(2, 5, 4), "inclusive polygon edge");
    test(!polygon.contains(3, 0, 3), "concavity");
    test(polygon.intersects(box(0, -10, 5, 0, -5, 5)), "touch");
    test(!polygon.intersects(box(3, 0, 3, 4, 0, 4)), "concavity overlap");
    test(polygon.intersects(box(-1, 0, 1, 7, 0, 1)), "edge intersection");
    invalid(
        () ->
            prism(
                0, 1, List.of(new Point(0, 0), new Point(4, 4), new Point(4, 0), new Point(0, 4))));
    invalid(() -> box(Integer.MIN_VALUE, 0, 0, 0, 0, 0));
    test(
        box(-30000000, -4096, -30000000, 30000000, 4096, 30000000).boundVolume() == Long.MAX_VALUE,
        "volume overflow");
    test(box(0, 0, 0, 0, 0, 0).boundVolume() == 1, "single cell");
    var user = UUID.randomUUID();
    var other = UUID.randomUUID();
    Region a = region("a"), b = region("b"), g = new Region("earth", Region.GLOBAL, null);
    a.owners.put(user, "Owner");
    b.members.put(other, "Guest");
    flag(a, "pvp", "allow");
    flag(b, "pvp", "deny");
    flag(g, "pvp", "deny");
    var db = new Regions(List.of(a, b, g));
    var v = db.at("earth", 0, 0, 0, user);
    test(!v.build() && v.denied("pvp"), "tie deny");
    test(db.at("earth", 20, 0, 0, user).build(), "global open");
    test(db.at("mars", 0, 0, 0, user).hits.isEmpty(), "world");
    a.priority = 10;
    db = new Regions(List.of(a, b, g));
    v = db.at("earth", 0, 0, 0, user);
    test(v.build() && v.allowed("pvp"), "priority");
    flag(a, "passthrough", "allow");
    test(!v.build(), "passthrough");
    a.flags.clear();
    flag(a, "build", "deny");
    flag(a, "chest-access", "allow");
    test(!v.build() && v.can("chest-access"), "override");
    a.flags.clear();
    a.parent = b.id;
    db = new Regions(List.of(a, b, g));
    v = db.at("earth", 0, 0, 0, other);
    test(v.build() && v.denied("pvp"), "parent");
    flag(a, "entry", "deny");
    test(!v.denied("entry"), "entry group");
    test(db.at("earth", 0, 0, 0, null).denied("entry"), "guest");
    b.parent = a.id;
    invalid(() -> new Regions(List.of(a, b)));
    b.parent = null;
    invalid(() -> new Regions(List.of(a)));
    invalid(() -> new Regions(List.of(b, b)));
    flag(g, "passthrough", "deny");
    test(!db.at("earth", 99, 0, 99, user).build(), "global deny");
    var outside = db.at("earth", 99, 0, 99, null);
    var inside = db.at("earth", 1, 1, 1, null);
    test(
        !inside.from(outside).can("block-place") && inside.from(inside).can("block-place"),
        "machine origin");
    test(!outside.from(inside).build(), "global origin");
    flag(a, "nonplayer-protection-domains", "pool");
    flag(g, "nonplayer-protection-domains", "pool");
    test(outside.from(inside).build() && !inside.from(outside).build(), "domains");
    test(
        Flags.matches("/home,/rg tp", "/Plugin:HOME 123") && !Flags.matches("/home", "/home2"),
        "commands");
    invalid(() -> Flags.check("pvp", new Flags.Rule("all", "no")));
    invalid(() -> Flags.check("heal-min-health", new Flags.Rule("all", "NaN")));
    invalid(() -> Flags.check("time-lock", new Flags.Rule("all", "24001")));
    invalid(() -> Flags.check("missing", new Flags.Rule("all", "x")));
    var dir = Path.of(args[0]);
    var store = new Store(dir);
    store.load(true);
    var c = region("polygon");
    c.shape = polygon;
    db = db.update(c, false);
    store.save(db);
    var restored = store.load(false);
    test(
        restored.data.size() == 4 && restored.get("earth", "polygon").shape.equals(polygon),
        "round trip");
    test(restored.at("earth", -1, 0, -1, user).build(), "UUID");
    store.save(restored);
    test(Files.size(dir.resolve("regions.json.bak")) > 100, "backup");
    Files.writeString(dir.resolve("regions.json"), "{}");
    try {
      store.load(false);
      throw new AssertionError("broken storage");
    } catch (java.io.IOException e) {
      checks++;
    }
    test(restored.data.size() == 4, "previous snapshot");
    System.out.println("Engine PASS " + checks + " checks, " + Flags.ALL.size() + " flags");
    var random = new Random(1227);
    var boxes = new ArrayList<Region>();
    for (int i = 0; i < 1000; i++) {
      int x = random.nextInt(1024) - 512, z = random.nextInt(1024) - 512;
      boxes.add(
          new Region(
              "w", "r" + i, box(x, -64, z, x + random.nextInt(64), 100, z + random.nextInt(64))));
    }
    var tree = new Regions(boxes);
    for (int i = 0; i < 5000; i++) {
      int x = random.nextInt(1024) - 512,
          z = random.nextInt(1024) - 512,
          y = random.nextInt(200) - 80;
      var expected =
          boxes.stream().filter(r -> r.shape.contains(x, y, z)).map(r -> r.id).sorted().toList();
      var actual = tree.at("w", x, y, z, null).hits.stream().map(r -> r.id).toList();
      test(actual.equals(expected), "spatial index " + i);
    }
    System.out.println("Spatial PASS 5000 comparisons for 1000 regions");
  }
}
