#!/usr/bin/env python3
"""
Собирает модпак .mrpack «Дом в кредит» для Battly Mobile (и любого лаунчера с импортом Modrinth-паков).

Что внутри пака:
  - Fabric API, Lithium, FerriteCore — скачиваются лаунчером с Modrinth (ссылки + хэши в индексе);
  - «Дом в кредит» (с версии 1.21.0 мобильная адаптация встроена в мод), Framework и Refurbished
    Furniture — лежат в overrides/mods (их нет на Modrinth, поэтому они кладутся в сам пак);
  - стартовые настройки: options.txt с лёгкой графикой для телефона и русским языком,
    config/domkredit-mobile.json.

Мебель (MrCrayfish) в публичный репозиторий не коммитится, путь к ней передаётся аргументами.
Сам «Дом в кредит» лежит в корне репозитория.

Пример:
  python3 tools/build_android_pack.py \
      --domkredit mod/build/libs/dom-v-kredit-1.23.0.jar \
      --framework /путь/framework-fabric-1.21.11-0.13.11.jar \
      --furniture /путь/refurbished_furniture-fabric-1.21.11-1.0.23.jar \
      --out android/Dom-v-Kredit-Android-1.21.11.mrpack
"""
import argparse
import hashlib
import json
import os
import sys
import urllib.request
import zipfile

MINECRAFT = "1.21.11"
FABRIC_LOADER = "0.19.5"
DATA_VERSION = 4671  # world_version клиента 1.21.11

# Моды с Modrinth: (путь в паке, ссылка, sha1, sha512, размер). Хэши проверяются при сборке.
MODRINTH_FILES = [
    ("mods/fabric-api-0.141.6+1.21.11.jar",
     "https://cdn.modrinth.com/data/P7dR8mSH/versions/6qAuTtLR/fabric-api-0.141.6%2B1.21.11.jar"),
    ("mods/lithium-fabric-0.21.4+mc1.21.11.jar",
     "https://cdn.modrinth.com/data/gvQqBUqZ/versions/Ow7wA0kG/lithium-fabric-0.21.4%2Bmc1.21.11.jar"),
    ("mods/ferritecore-8.2.0-fabric.jar",
     "https://cdn.modrinth.com/data/uXXizFIs/versions/Ii0gP3D8/ferritecore-8.2.0-fabric.jar"),
]

# Лёгкие стартовые настройки для телефона. Игрок может поменять их в игре как обычно.
OPTIONS_TXT = f"""version:{DATA_VERSION}
lang:ru_ru
renderDistance:6
simulationDistance:5
entityDistanceScaling:0.75
particles:1
renderClouds:"false"
entityShadows:false
biomeBlendRadius:1
mipmapLevels:2
ao:false
improvedTransparency:false
maxFps:60
syncChunkWrites:false
menuBackgroundBlurriness:0
onboardAccessibility:false
skipMultiplayerWarning:true
"""

MOBILE_CONFIG = {
    "_readme": "mode: auto|on|off. Механики мода не меняются: только ввод и нагрузка.",
    "mode": "auto",
    "touchScroll": True,
    "flingScroll": True,
    "touchSlop": 5,
    "dragThreshold": 3,
    "sideButtons": "auto",
    "swipeBack": True,
    "statusMessages": True,
    "backNavigates": "auto",
    "terrainThreads": 2,
    "roadBudgetMs": 4,
    "metroBudgetMs": 5,
    "railBudgetMs": 6,
    "signViewRange": 1.0,
    "metroTrackDistance": 64,
    "railTrackDistance": 100,
    "fastIcons": True,
    "photoTextures": True,
    "fastGpsLines": True,
}


def hashes(data: bytes):
    return hashlib.sha1(data).hexdigest(), hashlib.sha512(data).hexdigest()


def fetch(url: str, cache_dir: str) -> bytes:
    os.makedirs(cache_dir, exist_ok=True)
    name = os.path.join(cache_dir, url.rsplit("/", 1)[-1].replace("%2B", "+"))
    if os.path.isfile(name):
        with open(name, "rb") as f:
            return f.read()
    req = urllib.request.Request(url, headers={"User-Agent": "domkredit-android-pack-builder"})
    with urllib.request.urlopen(req, timeout=120) as r:
        data = r.read()
    with open(name, "wb") as f:
        f.write(data)
    return data


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--domkredit", required=True)
    ap.add_argument("--addon", default=None, help="устарело: аддон domkredit-mobile встроен в мод с 1.21.0")
    ap.add_argument("--framework", required=True)
    ap.add_argument("--furniture", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--version", default="1.23.0")
    ap.add_argument("--cache", default=os.path.join(os.path.dirname(os.path.abspath(__file__)), ".cache"))
    a = ap.parse_args()

    files = []
    for path, url in MODRINTH_FILES:
        data = fetch(url, a.cache)
        sha1, sha512 = hashes(data)
        files.append({
            "path": path,
            "hashes": {"sha1": sha1, "sha512": sha512},
            "env": {"client": "required", "server": "required"},
            "downloads": [url],
            "fileSize": len(data),
        })
        print(f"  [modrinth] {path}  {len(data)} байт  sha1={sha1}")

    index = {
        "formatVersion": 1,
        "game": "minecraft",
        "versionId": a.version,
        "name": "Дом в кредит — Android (Battly)",
        "summary": "«Дом в кредит» 1.23.0 + мебель для телефона: Fabric 1.21.11, сенсорное управление "
                   "и оптимизация под Android встроены в мод. Все механики сохранены.",
        "files": files,
        "dependencies": {"minecraft": MINECRAFT, "fabric-loader": FABRIC_LOADER},
    }

    local = [a.domkredit, a.framework, a.furniture] + ([a.addon] if a.addon else [])
    for p in local:
        if not os.path.isfile(p):
            sys.exit(f"Нет файла: {p}")

    os.makedirs(os.path.dirname(os.path.abspath(a.out)), exist_ok=True)
    with zipfile.ZipFile(a.out, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        z.writestr("modrinth.index.json", json.dumps(index, ensure_ascii=False, indent=2))
        for p in local:
            z.write(p, "overrides/mods/" + os.path.basename(p))
            print(f"  [в паке]   mods/{os.path.basename(p)}")
        z.writestr("overrides/options.txt", OPTIONS_TXT)
        z.writestr("overrides/config/domkredit-mobile.json", json.dumps(MOBILE_CONFIG, ensure_ascii=False, indent=2))
    print(f"Готово: {a.out} ({os.path.getsize(a.out)} байт)")


if __name__ == "__main__":
    main()
