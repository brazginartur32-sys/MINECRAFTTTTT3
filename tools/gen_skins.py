#!/usr/bin/env python3
"""Форма людей из суда и колонии: перекраска одежды жителя (resident.png) плюс детали. Запуск из корня: python3 tools/gen_skins.py"""
import os
import random

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
T = os.path.join(ROOT, "mod/src/main/resources/assets/domkredit/textures/entity/")
BASE = Image.open(T + "resident.png").convert("RGBA")
POLICE = Image.open(T + "police.png").convert("RGBA")
MEAN = 78.0


def cloth(p):
    r, g, b, a = p
    return a > 0 and g > r + 12 and g > b + 12


def lum(p):
    return 0.35 * p[0] + 0.5 * p[1] + 0.15 * p[2]


def tint(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c) + (255,)


def skin(name, color, camo=None, cap=None, eyes=None, seed=0):
    im = BASE.copy()
    px = im.load()
    rnd = random.Random(seed)
    spots = {}
    for y in range(64):
        for x in range(64):
            if y >= 18 and cloth(px[x, y]):
                k = lum(px[x, y]) / MEAN
                c = color
                if camo:
                    cell = (x // 3, (y + (x // 3) % 2) // 3)
                    c = spots.setdefault(cell, rnd.choice([color, color] + camo))
                px[x, y] = tint(c, k)
            elif y < 18 and cloth(px[x, y]) and eyes:
                px[x, y] = tint(eyes, 1.0)
    if cap:
        pc = POLICE.load()
        for y in range(0, 18):
            for x in range(32, 64):
                if pc[x, y][3] > 0:
                    px[x, y] = tint(cap, 0.75 + lum(pc[x, y]) / 160.0)
    return im, px


def rect(px, x0, y0, x1, y1, c):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            px[x, y] = c + (255,)


# грудь: тело (22..29, 26..37) и плащ (6..13, 44..63); середина — x=25,26 и x=9,10
def chest(px, dx, y0, y1, c, w=2):
    rect(px, 25 + dx, 26 + y0, 25 + dx + w - 1, 26 + y1, c)
    rect(px, 9 + dx, 44 + y0, 9 + dx + w - 1, 44 + y1, c)


def main():
    im, px = skin("judge", (34, 33, 38), eyes=(70, 90, 110))
    chest(px, -1, 0, 5, (244, 244, 240), 4)
    chest(px, 0, 6, 7, (232, 232, 226), 2)
    im.save(T + "judge.png")

    im, px = skin("prosecutor", (30, 48, 112), eyes=(60, 60, 60))
    chest(px, 0, 0, 5, (20, 22, 30), 2)
    chest(px, -3, 1, 2, (226, 184, 60), 1)
    chest(px, 4, 1, 2, (226, 184, 60), 1)
    im.save(T + "prosecutor.png")

    im, px = skin("lawyer", (104, 108, 118), eyes=(80, 60, 40))
    chest(px, -1, 0, 3, (246, 246, 246), 4)
    chest(px, 0, 0, 7, (170, 32, 40), 2)
    im.save(T + "lawyer.png")

    im, px = skin("investigator", (98, 72, 50), eyes=(50, 80, 60))
    chest(px, -1, 0, 3, (222, 226, 232), 4)
    chest(px, 0, 0, 6, (36, 42, 66), 2)
    chest(px, 3, 5, 6, (230, 190, 70), 1)
    im.save(T + "investigator.png")

    im, px = skin("inmate", (56, 60, 68), cap=(48, 52, 58), eyes=(70, 70, 60))
    for y in (30, 31, 48, 49, 58, 59):
        for x in range(64):
            if y >= 38 and x > 27 or px[x, y][3] == 0:
                continue
            if sum(px[x, y][:3]) < 330:
                px[x, y] = tint((186, 190, 196), 0.92 + (x % 3) * 0.04)
    chest(px, 2, 7, 8, (236, 236, 236), 2)
    im.save(T + "inmate.png")

    im, px = skin("convoy", (72, 88, 112), camo=[(48, 60, 82), (98, 112, 134)], cap=(56, 70, 94), eyes=(40, 40, 40), seed=4)
    chest(px, 2, 3, 3, (226, 226, 226), 2)
    im.save(T + "convoy.png")

    im, px = skin("cook", (232, 232, 230), cap=(244, 244, 242), eyes=(60, 90, 60))
    chest(px, -1, 5, 5, (120, 124, 130), 1)
    chest(px, 2, 5, 5, (120, 124, 130), 1)
    im.save(T + "cook.png")

    im, px = skin("medic", (210, 230, 238), eyes=(60, 110, 150))
    chest(px, 2, 4, 4, (208, 36, 40), 3)
    chest(px, 3, 3, 5, (208, 36, 40), 1)
    im.save(T + "medic.png")

    im, px = skin("clerk", (126, 66, 86), eyes=(70, 110, 60))
    chest(px, -1, 0, 1, (250, 240, 244), 4)
    im.save(T + "clerk.png")


if __name__ == "__main__":
    main()
