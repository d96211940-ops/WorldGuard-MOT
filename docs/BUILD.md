# Сборка и проверка

[На главную](../README.md) · [Флаги](../FLAGS.md) · [Java API](API.md)

## Сборка

В Linux или WSL с JDK 21, Bash и coreutils выполните из корня проекта

```bash
bash build.sh /path/MOT-Performance.jar /path/PlaceholderAPI-2.0.0.jar
bash tests/server.sh /path/MOT-Performance.jar /path/PlaceholderAPI-2.0.0.jar
```

Второй скрипт запускает ядро дважды во временном каталоге с искусственными игроками. Нужен свободный UDP-порт 19147 на 127.0.0.1. Настройки tests предназначены только для одноразового стенда. Подробности и ограничения собраны в [TESTING.md](../TESTING.md). Форматы приведены в [FLAGS.md](../FLAGS.md).

## Контрольные суммы

Версии и SHA-256 зависимостей приведены в [протоколе проверки](../TESTING.md). Чтобы проверить скачанный JAR, выполните в корне проекта

```bash
(cd dist && sha256sum -c SHA256SUMS)
```

Сборка создаёт JAR в dist и обновляет SHA256SUMS. Сравнивайте полученный хеш с исходным файлом из Git до того, как перезапишете его. Каждая сборка запускает [EngineTest](../tests/EngineTest.java). Для проверки интеграции смотрите [Probe](../tests/Probe.java) и [результаты](../RESULTS.txt).
