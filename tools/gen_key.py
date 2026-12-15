#!/usr/bin/env python3
"""Текстура ключа от машины (16×16): брелок с кнопками и выкидное лезвие. Запуск из корня репозитория."""
import os
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "mod/src/main/resources/assets/domkredit/textures/item/car_keys.png")

# . — прозрачно; символы — цвета
ART = [
    "................",
    "..........ooo...",
    ".........o...o..",
    ".........o...o..",
    "..........ooo...",
    ".......KKKKK....",
    "......KkkkkkK...",
    "......KkRRRkK...",
    "......KkkkkkK...",
    "......KkGGGkK...",
    "......KkkkkkK...",
    "......KLLLLLK...",
    "....ssSSSSSK....",
    "...sSSS.SS......",
    "..sSS.S.........",
    ".sSS............",
]
COL = {
    "o": (210, 212, 218, 255),   # кольцо
    "K": (22, 22, 26, 255),      # корпус брелока, контур
    "k": (48, 48, 56, 255),      # корпус
    "R": (226, 54, 48, 255),     # кнопка «закрыть»
    "G": (70, 196, 96, 255),     # кнопка «открыть»
    "L": (90, 160, 255, 255),    # светодиод/логотип
    "S": (196, 200, 208, 255),   # лезвие
    "s": (140, 144, 152, 255),   # тень лезвия
}

img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for y, row in enumerate(ART):
    for x, ch in enumerate(row):
        if ch in COL:
            img.putpixel((x, y), COL[ch])
img.save(OUT)
print("ok", OUT)
