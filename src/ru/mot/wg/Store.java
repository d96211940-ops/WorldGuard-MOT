package ru.mot.wg;

import static java.nio.file.StandardCopyOption.*;

import com.google.gson.*;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

final class Store {
  private record FileData(int version, List<Region> regions) {}

  private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
  private final Path dir, db, bak;

  Store(Path dir) {
    this.dir = dir;
    db = dir.resolve("regions.json");
    bak = dir.resolve("regions.json.bak");
  }

  Regions load(boolean first) throws IOException {
    Files.createDirectories(dir);
    if (first && Files.notExists(db) && Files.notExists(bak)) {
      Regions r = new Regions(List.of());
      save(r);
      return r;
    }
    var file = gson.fromJson(Files.readString(db), FileData.class);
    if (file == null || file.version() != 1 || file.regions() == null)
      throw new IOException("Повреждение или неизвестная версия regions.json");
    return new Regions(file.regions());
  }

  void save(Regions snapshot) throws IOException {
    Path tmp = Files.createTempFile(dir, "wg-", ".tmp");
    try {
      Files.writeString(tmp, gson.toJson(new FileData(1, snapshot.data)));
      try (var channel = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
        channel.force(true);
      }
      if (Files.exists(db)) {
        Path previous = Files.createTempFile(dir, "wg-backup-", ".tmp");
        try {
          Files.copy(db, previous, REPLACE_EXISTING);
          Files.move(previous, bak, ATOMIC_MOVE, REPLACE_EXISTING);
        } finally {
          Files.deleteIfExists(previous);
        }
      }
      Files.move(tmp, db, ATOMIC_MOVE, REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(tmp);
    }
  }
}
