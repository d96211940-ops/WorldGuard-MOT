package example;

import cn.nukkit.Player;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.level.Position;
import cn.nukkit.plugin.PluginBase;
import ru.mot.wg.WorldGuard;

public final class RegionCheck extends PluginBase {
  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player p)) {
      sender.sendMessage("Команда доступна в игре.");
      return true;
    }
    var plugin = getServer().getPluginManager().getPlugin("WorldGuard");
    if (!(plugin instanceof WorldGuard wg) || !wg.isEnabled()) {
      sender.sendMessage("WorldGuard недоступен.");
      return true;
    }
    Position pos = p.getPosition();
    var names = wg.regionsAt(pos);
    String pvp = wg.queryFlag(p, pos, "pvp");
    p.sendMessage("§7Регионы §f" + (names.isEmpty() ? "—" : String.join(", ", names)));
    p.sendMessage("§7Ломать §f" + answer(wg.canBreak(p, pos)) + " §7Ставить §f" + answer(wg.canPlace(p, pos)));
    p.sendMessage("§7Флаг PvP §f" + (pvp == null ? "не задан" : pvp));
    return true;
  }

  private static String answer(boolean value) {
    return value ? "можно" : "нельзя";
  }
}
