# Сценарии для сервера

[На главную](../README.md) · [Флаги](../FLAGS.md) · [Java API](API.md)

## Пример спавна из консоли

Подставьте папку мира и фактические границы. Координаты включены с обеих сторон. Регион без владельца уже защищает блоки от игроков.

```text
rg define -w world spawn -50 -64 -50 50 319 50
rg flag -w world spawn pvp deny
rg flag -w world spawn tnt deny
rg flag -w world spawn creeper-explosion deny
rg flag -w world spawn other-explosion deny
rg flag -w world spawn mob-spawning deny
rg flag -w world spawn greeting &7Добро пожаловать, &f%player_name%!
rg flag -w world spawn fall-damage deny
rg info -w world spawn
```

Если нужно разрешить сундук с кейсом на спавне, создайте отдельный регион точно по координатам сундука. Пример для точки 5 65 8.

```text
rg define case1 5 65 8 5 65 8
rg setpriority case1 10
rg flag case1 chest-access allow
```

Флаг chest-access разрешает доступ к содержимому. Не включайте его на всём спавне при наличии складов. Проверьте также spawn-protection ядра. Плагин оставляет в силе отмены ядра и других обработчиков.

## Арена внутри спавна

```text
/rg define arena -20 60 -20 20 95 20
/rg setpriority arena 20
/rg flag arena pvp allow
/rg flag arena enderpearl deny
/rg flag arena blocked-cmds /home,/spawn,/rtp
/rg flag arena greeting-title &fАрена\n&7Побед %skills_kills%
```

Для закрытого раунда добавьте `/rg flag arena -g all exit deny` и `/rg flag arena exit-via-teleport deny`. Первое правило блокирует выход пешком, второе распространяет запрет на телепорты. Заранее предусмотрите способ завершения раунда. Снятие обоих правил выполняется командами без значения. Проверяются позиции до и после перемещения, движение через стену между двумя точками одного региона отдельно не отслеживается.

## Общие настройки нескольких участков

```text
/rg define -g shared
/rg flag shared tnt deny
/rg flag shared fire-spread deny
/rg setparent spawn shared
/rg setparent arena shared
/rg flag arena tnt allow
```

Шаблон не занимает место в мире. В этом примере arena переопределяет правило TNT. Сброс через `/rg flag arena tnt` снова включает наследование. Команда `/rg setparent arena` удаляет всю связь с родителем.

## Лечение в регионе

```text
/rg flag spawn heal-amount 2
/rg flag spawn heal-delay 3
/rg flag spawn heal-max-health 16
```

Каждые три секунды игрок получает одно сердце до восьми сердец. Большее исходное здоровье не уменьшается. Чтобы приостановить лечение, поставьте heal-delay в 0.
