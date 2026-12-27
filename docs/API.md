# Java API WorldGuard-MOT

[На главную](../README.md) · [Справочник флагов](../FLAGS.md) · [Пример RegionCheck](../examples/RegionCheck)

Публичная точка входа — [ru.mot.wg.WorldGuard](../src/ru/mot/wg/WorldGuard.java) версии 1.0.0-beta.1. Используйте экземпляр, который загрузило ядро. Все вызовы с объектами игрока, уровня и позиции выполняйте в главном потоке сервера.

## Подключение

В `plugin.yml` своего плагина добавьте зависимость по имени из [дескриптора](../resources/plugin.yml).

```yaml
name: RegionCheck
main: example.RegionCheck
version: 1.0.0
api: ["1.0.0"]
depend: [WorldGuard]
```

В Gradle Kotlin DSL подключите локальные JAR из каталога libs. Не упаковывайте копии ядра и WorldGuard в свой JAR.

```kotlin
plugins { java }
java { toolchain { languageVersion.set(JavaLanguageVersion.of(21)) } }
dependencies {
    compileOnly(files("libs/MOT-Performance.jar", "libs/WorldGuard-MOT-1.0.0-beta.1.jar"))
}
```

Сам WorldGuard требует PlaceholderAPI. Если ваш плагин напрямую вызывает `ru.mot.papi.PlaceholderAPI`, укажите также `PlaceholderAPI` в depend и подключите его JAR через compileOnly.

## Методы

`Player` — cn.nukkit.Player. Для `Position` используйте cn.nukkit.level.Position с загруженным Level. Проверяйте позицию изменяемого блока, даже если игрок стоит в соседнем регионе.

| Сигнатура | Что возвращает |
|---|---|
| `boolean canBuild(Player p, Position pos)` | Базовое решение для строительства по build, passthrough и членству |
| `boolean canBreak(Player p, Position pos)` | Решение для разрушения с учётом block-break |
| `boolean canPlace(Player p, Position pos)` | Решение для установки с учётом block-place |
| `List<String> regionsAt(Position pos)` | Неизменяемый список ID по убыванию приоритета. При равенстве сортировка по ID, созданный __global__ идёт последним. Вне всех зон возвращается пустой список |
| `String queryFlag(Player p, Position pos, String flag)` | Значение после выбора группы, родителя и приоритета. Возвращает null при отсутствии подходящего правила. Неизвестный ключ вызывает IllegalArgumentException |

Первые три метода возвращают false при блокировке хранилища и учитывают включённый обход. Передача null вместо игрока означает отсутствие членства. Для механизмов внутри плагина есть дополнительная проверка положения источника, недоступная в этих методах. Публичный API не предоставляет запись регионов, регистрацию флагов или подписку на отдельное событие смены региона.

## Проверка перед изменением блока

Пример метода внутри вашего класса PluginBase. Если действие заменяет существующий блок, проверьте отдельно право удалить старый блок и поставить новый.

```java
import cn.nukkit.Player;
import cn.nukkit.level.Position;
import ru.mot.wg.WorldGuard;
```

```java
private boolean mayReplace(Player player, Position target) {
    var plugin = getServer().getPluginManager().getPlugin("WorldGuard");
    if (!(plugin instanceof WorldGuard wg) || !wg.isEnabled()) return false;
    if (player == null || target == null || !target.isValid()) return false;
    return wg.canBreak(player, target) && wg.canPlace(player, target);
}
```

При обработке события отмените его при отказе. Не снимайте отмену другого плагина. При массовом изменении проверяйте каждую затронутую позицию. Учитывайте отдельно ограничения ядра, тип предмета, чёрный список и другие обработчики.

## Как читать флаги

```java
var ids = wg.regionsAt(target);
boolean insideSpawn = ids.contains("spawn");
String state = wg.queryFlag(player, target, "pvp");
boolean explicitlyDenied = "deny".equals(state);
```

Передавайте точный ключ в нижнем регистре с дефисами, например `chest-access`. Значения возвращаются строками даже для чисел и логических параметров. Текст сообщения не проходит подстановку PlaceholderAPI при таком чтении.

`queryFlag(..., "build") == null` означает отсутствие явного правила. Гость по-прежнему может получить отказ из-за членства. Для решения о блоке используйте canBreak или canPlace. Политика PvP проверяет и атакующего, и позицию жертвы. Один вызов queryFlag охватывает только одну точку.

## Запускаемый пример

[RegionCheck.java](../examples/RegionCheck/RegionCheck.java) реализует команду `/rgcheck`. Сборка из корня проекта под JDK 21

```bash
bash examples/RegionCheck/build.sh /path/MOT-Performance.jar
```

Скопируйте `examples/RegionCheck/build/RegionCheck.jar` в plugins тестового сервера с WorldGuard-MOT и PlaceholderAPI. После запуска выдайте право `regioncheck.use` или зайдите под OP. Выполните `/rgcheck` внутри и за пределами спавна. Сравните результат при выключенном обходе с `/rg info` и [плейсхолдерами](PLACEHOLDERS.md).
