# WorldGuard-MOT

**Защита регионов для Minecraft Bedrock** на [MOT-Performance](https://github.com/d96211940-ops/MOT-Performance). Плагин использует события Nukkit и [PlaceholderAPI для MOT](https://github.com/d96211940-ops/PlaceholderAPI). Выделение территории встроено.

[Скачать JAR](https://github.com/d96211940-ops/WorldGuard-MOT/raw/refs/heads/main/dist/WorldGuard-MOT-1.0.0-beta.1.jar) · [Скачать проект в ZIP](https://github.com/d96211940-ops/WorldGuard-MOT/archive/refs/heads/main.zip) · [SHA-256](dist/SHA256SUMS)

| Версия плагина | Ядро | Java | Nukkit API | Зависимость |
|---|---|---|---|---|
| 1.0.0-beta.1 | [1.0.0-rc.3](https://github.com/d96211940-ops/MOT-Performance/releases/tag/v1.0.0-rc.3) | 21 | 1.0.0 | [PlaceholderAPI 2.0.0](https://github.com/d96211940-ops/PlaceholderAPI/raw/e103df6d4f62437b1a49c104b088738384bfc354/dist/PlaceholderAPI-2.0.0.jar) |

## Документация

| Раздел | Содержание |
|---|---|
| [Установка и конфигурация](docs/SETUP.md) | Первый запуск, лимиты, чёрные списки, резервная копия и восстановление |
| [Команды и права](docs/COMMANDS.md) | Выделение топором или координатами, приваты, участники, команды администратора |
| [Справочник 99 флагов и параметров](FLAGS.md) | Значения, группы, приоритеты, наследование и примеры |
| [Готовые сценарии](docs/RECIPES.md) | Спавн, сундук с кейсом, арена, шаблон регионов и лечение |
| [PlaceholderAPI](docs/PLACEHOLDERS.md) | Регион, роль игрока, права, сообщения и динамические ключи |
| [Java API](docs/API.md) | Подключение зависимости, пять методов и [пример плагина](examples/RegionCheck) |
| [Сборка](docs/BUILD.md) | Получение JAR из исходников, проверка и запуск тестов |
| [Тесты и ограничения](TESTING.md) | Версии зависимостей, [результаты стенда](RESULTS.txt), отличия от EngineHub |

## Быстрый старт

1. Установите WorldGuard-MOT и PlaceholderAPI 2.0.0 в каталог `plugins/` остановленного сервера. Запустите сервер и проверьте `wg status` в консоли.
2. Защитите служебные зоны до открытия сервера. По умолчанию игрокам разрешены три личных привата на мир. Настройки находятся в [config.yml](resources/config.yml).
3. В игре с правами администратора встаньте в двух противоположных углах участка и выполните `/rg pos1` и `/rg pos2` соответственно. Затем выполните команды ниже.

```text
/rg expand vert
/rg define spawn
/rg flag spawn pvp deny
/rg flag spawn tnt deny
/rg flag spawn greeting &7Добро пожаловать, &f%player_name%!
/rg info spawn
```

Команда `/rg expand vert` охватывает всю высоту мира. Пропустите её, если защищаете только один этаж. Проверьте участок вторым аккаунтом без OP. Для личного участка вместо `/rg define spawn` используйте `/rg claim dom`.

> Это независимая бета-версия для MOT. Формат регионов и Java API отличаются от EngineHub WorldGuard. Прежде чем ставить плагин в рабочий мир, проверьте [ограничения и сценарии на двух устройствах](TESTING.md).

## Состав проекта

- [Исходники](src/ru/mot/wg) и [ресурсы](resources) плагина.
- [Серверные и модульные тесты](tests) и [скрипт сборки](build.sh).
- [Промпт разработки](WorldGuard-Prompt-RU.txt) описывает исходную задачу. Реальные возможности версии приведены в документации выше.
- [Архив первоначальной сборки](dist/WorldGuard-MOT-1.0.0-beta.1.zip) сохранён для воспроизводимости. Для актуальных страниц документации и примера Java скачайте проект целиком.
