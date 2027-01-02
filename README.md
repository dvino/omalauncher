# Бэкап виджетов и раскладки omalauncher

Снимок с телефона на 2027-01-02.

## Содержимое

- `widgets/` — все активные `.owl`-файлы из `~/.config/omalauncher/widgets/`:
  - `bluetooth-battery.owl` — заряд L / кейс / R наушников Soundcore Liberty 5 Pro (источник `android.earbuds`, крупный кейс в центре, развёрнутые наушники по краям, проценты снизу; при отключении — тускло-серые иконки по центру без процентов).
  - `bluetooth-battery-stock-original.owl` — оригинальный системный виджет Bluetooth Battery на случай отката.
  - `yandex-weather.owl`, `month-calendar.owl` и остальные используемые панели/полосы.
- `home/layout.toml` — раскладка домашнего экрана (`bluetooth-battery.owl` стоит `x=0, y=3, w=3, h=1`).
- `style/style.toml` — стиль лаунчера (тема `tokyo-night`, жесты, углы).

## Важно для bluetooth-battery.owl

Источник `android.earbuds` и язык `owl 38` есть в сборке из ветки `test/private-space-updates`
этого же репозитория (`dvino/omalauncher`), коммит `c6689b01` и новее
(релиз для Obtainium `2.5.0-private-space.100107` и выше).

## Как восстановить

1. Убедиться, что установлена сборка лаунчера с `android.earbuds` (ветка `test/private-space-updates`).
2. Скопировать `widgets/*.owl` в `~/.config/omalauncher/widgets/`.
3. При необходимости скопировать `home/layout.toml` и `style/style.toml` в соответствующие папки `~/.config/omalauncher/`.
   Изменения подхватываются лаунчером в течение секунды.
4. Проверить виджет: `cd ~/.config/omalauncher/widgets && owl-check bluetooth-battery.owl`.
