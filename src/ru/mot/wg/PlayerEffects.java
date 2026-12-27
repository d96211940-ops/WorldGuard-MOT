package ru.mot.wg;

import cn.nukkit.Player;
import cn.nukkit.network.protocol.*;
import cn.nukkit.network.protocol.types.clock.*;
import java.util.*;

final class PlayerEffects {
  private static final long OVERWORLD_CLOCK_ID = 7194480507151251734L;
  private static final String ORIGINAL_MODE = "WorldGuardMotOriginalMode";
  private final Set<UUID> clocks = new HashSet<>(), weather = new HashSet<>();

  void update(Player p, Regions.View view) {
    var id = p.getUniqueId();
    String mode = view.value("game-mode");
    if (mode != null) {
      int target =
          switch (mode) {
            case "creative" -> 1;
            case "adventure" -> 2;
            default -> 0;
          };
      int old = p.getGamemode();
      if (old != target && p.setGamemode(target) && !p.namedTag.contains(ORIGINAL_MODE))
        p.namedTag.putInt(ORIGINAL_MODE, old);
    } else restoreMode(p);
    String time = view.value("time-lock");
    if (time != null) {
      int tick = Integer.parseInt(time);
      boolean relative = time.startsWith("+") || time.startsWith("-");
      if (relative) tick = Math.floorMod(p.getLevel().getTime() + tick, 24000);
      if (p.protocol < ProtocolInfo.v1_26_30) {
        var packet = new SetTimePacket();
        packet.time = tick;
        p.dataPacket(packet);
      } else if (p.worldClockSynced) {
        var packet = new SyncWorldClocksPacket();
        packet.data =
            new SyncStateData(
                List.of(new SyncWorldClockStateData(OVERWORLD_CLOCK_ID, tick, !relative)));
        p.dataPacket(packet);
      }
      clocks.add(id);
    } else if (clocks.remove(id)) p.getLevel().sendTime(p);
    String sky = view.value("weather-lock");
    if (sky != null) {
      var packet = new LevelEventPacket();
      packet.evid =
          sky.equals("rain") ? LevelEventPacket.EVENT_START_RAIN : LevelEventPacket.EVENT_STOP_RAIN;
      packet.data = sky.equals("rain") ? 50000 : 0;
      p.dataPacket(packet);
      var thunder = new LevelEventPacket();
      thunder.evid = LevelEventPacket.EVENT_STOP_THUNDER;
      p.dataPacket(thunder);
      weather.add(id);
    } else if (weather.remove(id)) p.getLevel().sendWeather(p);
  }

  void restoreMode(Player p) {
    if (p.namedTag == null || !p.namedTag.contains(ORIGINAL_MODE)) return;
    int target = p.namedTag.getInt(ORIGINAL_MODE);
    if (p.getGamemode() == target || p.setGamemode(target)) p.namedTag.remove(ORIGINAL_MODE);
  }

  void clear(Player p, boolean online) {
    if (clocks.remove(p.getUniqueId()) && online) p.getLevel().sendTime(p);
    if (weather.remove(p.getUniqueId()) && online) p.getLevel().sendWeather(p);
    if (online) restoreMode(p);
  }
}
