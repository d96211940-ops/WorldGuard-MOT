package ru.mot.wg;

import java.util.*;

record Shape(int x1, int y1, int z1, int x2, int y2, int z2, List<Point> polygon) {
  record Point(int x, int z) {}

  static void require(boolean ok, String message) {
    if (!ok) throw new IllegalArgumentException(message);
  }

  static void check(int x, int y, int z) {
    require(
        Math.abs((long) x) <= 30000000
            && Math.abs((long) z) <= 30000000
            && Math.abs((long) y) <= 4096,
        "Координаты вне диапазона");
  }

  static Shape box(int x, int y, int z, int a, int b, int c) {
    return new Shape(
        Math.min(x, a),
        Math.min(y, b),
        Math.min(z, c),
        Math.max(x, a),
        Math.max(y, b),
        Math.max(z, c),
        List.of());
  }

  static Shape prism(int low, int high, List<Point> points) {
    require(points.size() >= 3, "Укажите хотя бы 3 вершины");
    var xs = points.stream().mapToInt(Point::x).summaryStatistics();
    var zs = points.stream().mapToInt(Point::z).summaryStatistics();
    return new Shape(
        xs.getMin(),
        Math.min(low, high),
        zs.getMin(),
        xs.getMax(),
        Math.max(low, high),
        zs.getMax(),
        points);
  }

  Shape {
    check(x1, y1, z1);
    check(x2, y2, z2);
    require(x1 <= x2 && y1 <= y2 && z1 <= z2, "Некорректные границы");
    polygon = List.copyOf(polygon);
    if (!polygon.isEmpty()) {
      int n = polygon.size();
      require(
          n >= 3 && n <= 128 && new HashSet<>(polygon).size() == n, "Нужны 3–128 различных вершин");
      for (Point p : polygon)
        require(p.x >= x1 && p.x <= x2 && p.z >= z1 && p.z <= z2, "Вершина за границей");
      for (int i = 0; i < n; i++) {
        Point a = polygon.get(i), b = polygon.get((i + 1) % n);
        require(cross(a, b, polygon.get((i + 2) % n)) != 0, "Уберите вершину на прямой");
        for (int j = i + 2; j < n; j++) {
          if (i == 0 && j == n - 1) continue;
          require(!hit(a, b, polygon.get(j), polygon.get((j + 1) % n)), "Стороны пересекаются");
        }
      }
    }
  }

  private static long cross(Point a, Point b, Point c) {
    return (long) (b.x - a.x) * (c.z - a.z) - (long) (b.z - a.z) * (c.x - a.x);
  }

  private static boolean between(int a, int b, int p) {
    return Math.min(a, b) <= p && p <= Math.max(a, b);
  }

  private static boolean on(Point a, Point b, Point p) {
    return between(a.x, b.x, p.x) && between(a.z, b.z, p.z) && cross(a, b, p) == 0;
  }

  private static boolean hit(Point a, Point b, Point c, Point d) {
    return on(a, b, c)
        || on(a, b, d)
        || on(c, d, a)
        || on(c, d, b)
        || Long.signum(cross(a, b, c)) * Long.signum(cross(a, b, d)) < 0
            && Long.signum(cross(c, d, a)) * Long.signum(cross(c, d, b)) < 0;
  }

  boolean contains(int x, int y, int z) {
    if (x < x1 || x > x2 || z < z1 || z > z2 || y < y1 || y > y2) return false;
    if (polygon.isEmpty()) return true;
    boolean inside = false;
    Point p = new Point(x, z), a = polygon.getLast();
    for (Point b : polygon) {
      if (on(a, b, p)) return true;
      if ((a.z > z) != (b.z > z) && (cross(a, b, p) > 0) == (b.z > a.z)) inside = !inside;
      a = b;
    }
    return inside;
  }

  private List<Point> corners() {
    return polygon.isEmpty()
        ? List.of(new Point(x1, z1), new Point(x2, z1), new Point(x2, z2), new Point(x1, z2))
        : polygon;
  }

  boolean intersects(Shape other) {
    if (x1 > other.x2
        || x2 < other.x1
        || y1 > other.y2
        || y2 < other.y1
        || z1 > other.z2
        || z2 < other.z1) return false;
    if (polygon.isEmpty() && other.polygon.isEmpty()) return true;
    var left = corners();
    var right = other.corners();
    Point a = left.getLast(), c = right.getLast();
    if (contains(c.x, y1, c.z) || other.contains(a.x, other.y1, a.z)) return true;
    for (Point b : left) {
      for (Point d : right) {
        if (hit(a, b, c, d)) return true;
        c = d;
      }
      a = b;
    }
    return false;
  }

  long boundVolume() {
    try {
      return Math.multiplyExact((long) (x2 - x1 + 1) * (z2 - z1 + 1), y2 - y1 + 1);
    } catch (ArithmeticException e) {
      return Long.MAX_VALUE;
    }
  }

  String describe() {
    return (polygon.isEmpty() ? "Кубоид" : "Полигон (" + polygon.size() + ")")
        + " ["
        + x1
        + " "
        + y1
        + " "
        + z1
        + "] — ["
        + x2
        + " "
        + y2
        + " "
        + z2
        + "]";
  }
}
