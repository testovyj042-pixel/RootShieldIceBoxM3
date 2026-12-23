# RootShield & IceBox M3

Android-приложение на Kotlin и Jetpack Compose (Material 3, Dynamic Color).

## Возможности

1. **Файрвол без VPN.** Цепочка `ROOTSHIELD_OUTPUT` в `iptables` и `ip6tables`, блокировка по UID отдельно для Wi-Fi и мобильной сети. Правила хранятся в DataStore и переприменяются после возврата root.
2. **Живой сниффер.** Опрос `/proc/net/tcp`, `tcp6`, `udp`, `udp6` раз в 1,5 с, сопоставление сокетов с приложениями, обратный DNS.
3. **IceBox.** Заморозка через `pm disable-user` или `pm suspend`, разморозка и запуск, автозаморозка при выключении экрана, ярлык на рабочий стол.
4. **Wakelock.** Разбор `dumpsys alarm` и `dumpsys batterystats`, кнопки «Остановить» (`am force-stop`) и «Заморозить».

## Права доступа

- **Root (su).** Нужен для файрвола и сниффера. Работает с KernelSU, Magisk и Temp Root.
- **Shizuku.** Используется для `pm` и `dumpsys` без root (заморозка, анализ батареи).

## Сборка

Workflow `build.yml` собирает `app-debug.apk` при каждом пуше в `main` и публикует его в GitHub Releases с тегом `v1.0.<run_number>`.

Локально:

```bash
./gradlew assembleDebug
```

Нужны JDK 17 и Android SDK (compileSdk 35).

## Автораспаковка

Если в корень репозитория загружен `.zip`, workflow `unpack.yml` распаковывает его в корень, удаляет архив, коммитит и запускает сборку.
