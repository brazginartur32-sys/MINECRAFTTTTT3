# MINECRAFTTTTT3: «Дом в кредит» на ПК и Android

Мод «Дом в кредит» (Fabric, Minecraft 1.21.11) с исходниками. Начиная с **1.21.0** в мод встроена
адаптация под телефоны (Battly Launcher / PojavLauncher): сенсорное управление и облегчённая
нагрузка на Android. Механики не менялись.

**1.22.0:** дороги, площадки, метро и электричка больше не конфликтуют с деревнями и другими
постройками мира. Плюс: выход метро всегда на земле, без воды, гравия и мусора на трассе, без
«чёрных вспышек» в тоннеле. Подробно — в инструкции, раздел «Что исправлено в 1.22.0».

**Как поставить на телефон (пошагово, Pixel 8 Pro):** [`android/ИНСТРУКЦИЯ_BATTLY.md`](android/ИНСТРУКЦИЯ_BATTLY.md)
**Как устроен мод и как добавлять новое:** [`mod/РАЗРАБОТКА.md`](mod/РАЗРАБОТКА.md)

## Что здесь

| Путь | Что это |
|---|---|
| `mod/` | **Исходники мода** (Gradle). Сборка: `cd mod && ./gradlew build` → `build/libs/dom-v-kredit-1.22.0.jar` |
| `android/dom-v-kredit-1.22.0.jar` | Собранный мод 1.22.0 (ПК и телефон) |
| `android/dom-v-kredit-controls.json` | Раскладка кнопок Battly с Ctrl (бег и «лечь в ванну») |
| `android/ИНСТРУКЦИЯ_BATTLY.md` | Установка и настройка на телефоне |
| `tools/build_android_pack.py` | Сборка модпака `.mrpack` для Battly |
| `dom-v-kredit-1.20.2.jar`, `dom-v-kredit-1.13.1.jar` | Прошлые релизы мода (1.21.0 — в истории git) |

Мебель (MrCrayfish's Refurbished Furniture и Framework) в репозиторий не кладётся: у неё свои
лицензии, ассеты защищены. Поэтому готовый `.mrpack` собирается скриптом из ваших копий:

```bash
cd mod && ./gradlew build && cd ..
python3 tools/build_android_pack.py \
  --domkredit mod/build/libs/dom-v-kredit-1.22.0.jar \
  --framework framework-fabric-1.21.11-0.13.11.jar \
  --furniture refurbished_furniture-fabric-1.21.11-1.0.23.jar \
  --out android/Dom-v-Kredit-Android-1.21.11.mrpack
```

«Дом в кредит» — наш мод (Mavmavcat).
