#!/usr/bin/env python3
"""Текстуры людей с отдельными руками и ногами (PersonModel, 128×64).
Слева — прежняя форма жителя 64×64, справа — рукава, кисти, штаны и ботинки. Запуск из корня: python3 tools/gen_people.py"""
import os
import random

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
T = os.path.join(ROOT, "mod/src/main/resources/assets/domkredit/textures/entity/")
SKIN = [(189, 137, 112), (182, 130, 106), (196, 143, 118), (187, 135, 109)]


def rect(px, x0, y0, x1, y1, c):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            px[x, y] = tuple(c) + (255,)


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c[:3])


def body(name, trousers, boots, src=None, gloves=None, stripe=None, short=False):
    """Правая половина: плечо (64,0), предплечье (64,16), бедро (80,0), голень (80,16); каждая деталь 4×6×4."""
    old = Image.open(T + (src or name) + ".png").convert("RGBA")
    im = Image.new("RGBA", (128, 64))
    im.paste(old, (0, 0))
    px = im.load()
    q = old.load()
    rnd = random.Random(name)

    def hand():
        return gloves or SKIN[rnd.randrange(4)]

    # рукав: развёртка старой руки (44,22): верх (48,22), бока (44..59, 26..33)
    for x in range(16):
        k = 0.93 + 0.07 * (x // 4 % 2)
        for y in range(6):
            px[64 + x, 4 + y] = q[44 + x, 26 + y][:3] + (255,)
        for y in range(6):
            c = q[44 + x, 26 + (y + 5) % 8]
            if y < (0 if short else 3):
                px[64 + x, 20 + y] = c[:3] + (255,)
            elif y == 3 and not short:
                px[64 + x, 20 + y] = shade(c, 0.72) + (255,)
            else:
                px[64 + x, 20 + y] = shade(hand(), k) + (255,)
    for x in range(4):
        for y in range(4):
            px[68 + x, y] = q[48 + x, 22 + y][:3] + (255,)
            px[72 + x, y] = shade(q[48 + x, 26 + y], 0.8) + (255,)
            px[68 + x, 16 + y] = q[48 + x, 27 + y][:3] + (255,)
            px[72 + x, 16 + y] = shade(hand(), 0.92) + (255,)
    # штаны и ботинки
    for x in range(16):
        k = (0.9, 1.0, 0.94, 0.86)[x // 4]
        for y in range(6):
            n = 0.95 + rnd.random() * 0.1
            px[80 + x, 4 + y] = shade(trousers, k * n) + (255,)
            px[80 + x, 20 + y] = shade(trousers if y < 3 else boots, k * (0.95 + rnd.random() * 0.1)) + (255,)
        if stripe and x in (1, 2, 9, 10):
            for y in range(6):
                px[80 + x, 4 + y] = tuple(stripe) + (255,)
                if y < 3:
                    px[80 + x, 20 + y] = tuple(stripe) + (255,)
    rect(px, 84, 0, 91, 3, shade(trousers, 0.9))
    rect(px, 84, 16, 87, 19, shade(trousers, 0.9))
    rect(px, 88, 16, 91, 19, shade(boots, 0.6))
    return im, px


# лицо: голова (0,0), перед (8..15, 8..17), верх (8..15, 0..7), бока (0..7) и (16..31), строки 8..17
def hair(px, c, rows=2, top=True):
    if top:
        for y in range(8):
            for x in range(8, 16):
                px[x, y] = shade(c, 0.9 + (x * 7 + y * 3) % 5 * 0.05) + (255,)
    for x in range(32):
        n = rows if 8 <= x < 16 else rows + 3 if x >= 24 or x < 8 or 16 <= x < 24 else rows
        for y in range(8, 8 + n):
            px[x, y] = shade(c, 0.88 + (x * 5 + y) % 4 * 0.06) + (255,)


def beard(px, c, long=True):
    for x in range(8, 16):
        for y in range(15, 18):
            if not (y == 16 and 10 <= x <= 13) and not (y == 15 and 11 <= x <= 12):
                px[x, y] = shade(c, 0.9 + (x + y) % 3 * 0.07) + (255,)
    if long:
        for x in list(range(5, 8)) + list(range(16, 19)):
            for y in range(14, 18):
                px[x, y] = shade(c, 0.85) + (255,)


def stubble(px):
    for x in range(8, 16):
        for y in range(15, 18):
            if not (y == 16 and 10 <= x <= 13):
                px[x, y] = shade(px[x, y], 0.8) + (255,)


def brow(px, c):
    rect(px, 9, 13, 14, 13, c)


def eyes(px, c):
    px[10, 14] = tuple(c) + (255,)
    px[13, 14] = tuple(c) + (255,)


def glasses(px, c=(28, 28, 32)):
    for x in range(8, 16):
        px[x, 13] = c + (255,)
    for x in (8, 11, 12, 15):
        px[x, 14] = c + (255,)
    for x in list(range(0, 8)) + list(range(16, 20)):
        px[x, 13] = c + (255,)


def face(px, c=(70, 90, 70)):
    """Глаза, которые камуфляж закрасил под форму."""
    brow(px, (56, 38, 26))
    for x, k in ((9, (240, 240, 240)), (10, c), (11, SKIN[0]), (12, SKIN[1]), (13, c), (14, (240, 240, 240))):
        px[x, 14] = tuple(k) + (255,)


def nocap(px):
    for y in range(18):
        for x in range(32, 64):
            px[x, y] = (0, 0, 0, 0)


def mane(px, c, lips=(170, 70, 74)):
    """Длинные волосы: лоб, виски и вся спина головы; брови порознь, губы."""
    hair(px, c, 2)
    for x in range(32):
        for y in range(8, 18):
            side = x < 5 or 19 <= x < 24
            if x >= 24 or side or (x in (5, 6, 17, 18) and y < 14):
                px[x, y] = shade(c, 0.86 + (x * 5 + y * 2) % 5 * 0.06) + (255,)
    for x in range(9, 15):
        px[x, 13] = (shade(c, 0.75) if x not in (11, 12) else SKIN[x % 4]) + (255,)
    for x in range(10, 14):
        px[x, 16] = lips + (255,)


def recolor(px, c, light=(238, 232, 214)):
    """Пальто другого цвета: ткань — всё, что не лицо, — по яркости."""
    for (x0, y0, x1, y1) in ((16, 20, 43, 37), (0, 38, 27, 63), (44, 22, 59, 33), (64, 0, 79, 9), (64, 16, 79, 23)):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                r, g, b, a = px[x, y]
                if a and g > r and g > b:
                    k = g / 110.0
                    px[x, y] = shade(c, k) + (255,)


def main():
    out = T + "person/"
    os.makedirs(out, exist_ok=True)
    navy = (26, 34, 74)
    black = (24, 24, 28)
    brown = (74, 52, 36)
    plain = {
        "police": (navy, black, {}), "soldier_0": ((70, 78, 48), brown, {}), "soldier_1": ((84, 88, 96), black, {}), "worker": ((58, 70, 98), brown, {"gloves": (214, 160, 52)}),
        "judge": ((30, 30, 34), black, {}), "prosecutor": ((26, 40, 92), black, {}), "lawyer": ((92, 96, 106), black, {}), "investigator": ((58, 50, 44), brown, {}), "clerk": ((56, 42, 52), black, {}),
        "convoy": ((56, 68, 92), black, {"gloves": (30, 32, 38)}), "inmate": ((56, 60, 68), black, {"stripe": (176, 180, 186)}), "cook": ((210, 210, 206), black, {}), "medic": ((214, 226, 232), (236, 236, 236), {}),
        "city_3": ((60, 60, 72), brown, {}), "city_7": ((72, 58, 48), brown, {}), "resident": ((66, 58, 48), brown, {}), "guard": ((36, 38, 42), black, {"gloves": (28, 30, 34)}), "suspect": ((44, 48, 60), black, {})
    }
    for name, (tr, bo, kw) in plain.items():
        im, px = body(name, tr, bo, **kw)
        if name in ("soldier_0", "soldier_1", "worker", "suspect"):
            face(px)
        im.save(out + name + ".png")

    # заключённые — у каждого своё лицо: Дед Михалыч, Лёха Швырь, Профессор, Толик Кекс, Серый, Бухгалтер Аркадий
    faces = [
        lambda p: (hair(p, (214, 214, 212), 1, False), beard(p, (222, 222, 220)), brow(p, (206, 206, 204)), eyes(p, (92, 126, 150))),
        lambda p: (nocap(p), hair(p, (60, 40, 26), 1), stubble(p), brow(p, (44, 28, 18)), eyes(p, (60, 90, 60))),
        lambda p: (nocap(p), hair(p, (150, 146, 140), 1, False), glasses(p), beard(p, (160, 156, 150), False)),
        lambda p: (hair(p, (176, 92, 40), 2), brow(p, (150, 74, 30)), eyes(p, (70, 130, 170))),
        lambda p: (nocap(p), stubble(p), brow(p, (20, 18, 18)), eyes(p, (40, 40, 44)), rect(p, 14, 11, 14, 16, (150, 74, 70))),
        lambda p: (nocap(p), hair(p, (52, 44, 40), 1, False), glasses(p, (96, 70, 30)), eyes(p, (60, 60, 60)))
    ]
    for i, f in enumerate(faces):
        im, px = body("inmate_" + str(i), (56, 60, 68), black, src="inmate", stripe=(176, 180, 186))
        f(px)
        if i == 4:
            # наколки на кистях
            for x in (65, 69, 73, 77):
                px[x, 24] = (52, 66, 92, 255)
        im.save(out + "inmate_" + str(i) + ".png")

    # горожане Штайнбурга: 0–5 — мужчины в куртках, 6–11 — женщины в пальто; у каждого своя голова
    denim, stone, umber = (58, 70, 98), (78, 78, 84), (72, 58, 48)
    legs = [denim, umber, stone, (54, 66, 58), (52, 48, 60), denim]
    locks = [(60, 40, 26), (156, 116, 62), (36, 32, 32), (170, 92, 44), (128, 124, 118), (92, 64, 42)]
    long = [(172, 128, 66), (50, 34, 26), (150, 70, 36), (110, 76, 48), (40, 36, 40), (196, 190, 180)]
    for i in range(6):
        im, px = body("folk_" + str(i), legs[i], (brown, black)[i % 2], src="city_" + str(i))
        hair(px, locks[i], 1 + i % 2, i != 4)
        brow(px, shade(locks[i], 0.7))
        if i in (1, 4):
            beard(px, locks[i], i == 4)
        elif i == 2:
            stubble(px)
        elif i == 5:
            glasses(px, (60, 46, 34))
        im.save(out + "folk_" + str(i) + ".png")
        im, px = body("folk_" + str(i + 6), (50, 44, 48), (brown, black)[i % 2], src="city_" + str(i))
        mane(px, long[i])
        im.save(out + "folk_" + str(i + 6) + ".png")

    # соседи в нашем городе: прежнее зелёное пальто и ещё три цвета; 0–1 мужчины, 2–3 женщины
    coats = [None, (96, 74, 50), (134, 66, 74), None]
    for i, c in enumerate(coats):
        im, px = body("resident_" + str(i), (66, 58, 48), brown, src="resident")
        if c:
            recolor(px, c)
        if i < 2:
            hair(px, ((74, 52, 34), (140, 136, 130))[i], 1 + i % 2)
            brow(px, ((56, 38, 26), (120, 116, 110))[i])
        else:
            mane(px, ((92, 58, 34), (60, 44, 36))[i - 2])
        im.save(out + "resident_" + str(i) + ".png")

    # служащие города: костюмы; w — женщины. Пограничник и таможенник — в форме
    for i in range(6, 13):
        tr = {6: (26, 34, 56), 7: (44, 36, 28), 8: (32, 44, 40), 9: (40, 40, 44), 10: (70, 60, 30), 11: (34, 48, 38), 12: (28, 62, 46)}[i]
        im, px = body("city_" + str(i), tr, black)
        if i in (6, 9, 10):
            hair(px, ((52, 40, 32), (120, 116, 112), (150, 104, 56))[(6, 9, 10).index(i)], 1)
        im.save(out + "city_" + str(i) + ".png")
        if i < 11:
            im, px = body("city_" + str(i) + "w", shade(tr, 0.9), black, src="city_" + str(i))
            face(px, (70, 96, 120))
            mane(px, long[(i * 5 + 2) % 6])
            im.save(out + "city_" + str(i) + "w.png")

    # коллектор, инспектор, оценщик
    for name, tr in (("collector", (34, 32, 38)), ("inspector", (46, 52, 70)), ("appraiser", (58, 50, 44))):
        im, px = body(name, tr, black)
        im.save(out + name + ".png")

    # генерал: лампасы, погоны, ордена
    im, px = body("general", (52, 62, 42), black, src="soldier_0", stripe=(176, 30, 36))
    olive = (72, 84, 56)
    for (x0, y0, x1, y1) in ((16, 20, 43, 37), (0, 38, 27, 63), (44, 22, 59, 33)):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                if px[x, y][3] and not (x in range(23, 29) and y < 26 and y >= 20 and px[x, y][0] > 150):
                    px[x, y] = shade(olive, 0.9 + (x * 3 + y * 5) % 7 * 0.03) + (255,)
    for y in range(4, 10):
        for x in range(64, 80):
            px[x, y] = shade(olive, 0.92 + (x + y) % 4 * 0.03) + (255,)
    rect(px, 68, 0, 71, 3, (222, 180, 60))
    for x in range(64, 80):
        for y in range(20, 24):
            px[x, y] = shade(olive, 0.9) + (255,)
        px[x, 23] = (222, 180, 60, 255)
    for i, c in enumerate(((222, 180, 60), (190, 40, 44), (222, 180, 60), (60, 90, 170))):
        rect(px, 7 + i % 2 * 2, 46 + i // 2 * 2, 7 + i % 2 * 2, 46 + i // 2 * 2, c)
        rect(px, 11 + i % 2, 46 + i // 2 * 2, 11 + i % 2, 46 + i // 2 * 2, c)
    for y in range(18):
        for x in range(32, 64):
            if px[x, y][3]:
                px[x, y] = ((176, 30, 36) if y == 9 else shade(olive, 0.85)) + (255,)
    beard(px, (120, 116, 110), False)
    face(px, (60, 80, 110))
    im.save(out + "general.png")

    # спецотряд: чёрная форма, каска с забралом
    im, px = body("riot", (30, 32, 38), black, src="guard", gloves=(24, 24, 28))
    for y in range(18):
        for x in range(32, 64):
            front = 40 <= x < 48
            if y < 8:
                if 40 <= x < 48:
                    px[x, y] = (40, 44, 54, 255)
            elif y < 13 or not front:
                px[x, y] = (40, 44, 54, 255) if y < 12 else (58, 64, 78, 255)
            elif y < 16:
                px[x, y] = (120, 160, 190, 150)
            else:
                px[x, y] = (0, 0, 0, 0)
    rect(px, 4, 48, 15, 49, (214, 214, 220))
    rect(px, 20, 48, 27, 49, (214, 214, 220))
    im.save(out + "riot.png")

    # роба на игрока: обычная развёртка игрока 64×64, только одежда
    im = Image.new("RGBA", (64, 64))
    px = im.load()
    rnd = random.Random(7)
    cloth = (56, 60, 68)

    def box(u, v, w, h, d, y0, y1, c, line=()):
        for x in range(u, u + 2 * (w + d)):
            for y in range(y0, y1):
                k = 0.92 + rnd.random() * 0.1
                px[x, v + d + y] = shade((186, 190, 196) if y in line else c, k) + (255,)
        if y0 == 0:
            for x in range(u + d, u + d + w):
                for y in range(v, v + d):
                    px[x, y] = shade(c, 0.95) + (255,)

    box(16, 16, 8, 12, 4, 0, 12, cloth, (4, 9))
    box(40, 16, 4, 12, 4, 0, 9, cloth, (6,))
    box(32, 48, 4, 12, 4, 0, 9, cloth, (6,))
    box(0, 16, 4, 12, 4, 0, 11, cloth)
    box(16, 48, 4, 12, 4, 0, 11, cloth)
    rect(px, 21, 23, 23, 24, (236, 236, 236))
    im.save(out + "robe.png")


if __name__ == "__main__":
    main()
