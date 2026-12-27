#!/usr/bin/env python3
"""
Генератор машин «Дом в кредит»: модели (CarModels.java) и текстуры (car_*.png) из одного описания.

Почему так: у ванильной модели каждая деталь — кубик с развёрткой текстуры. Если рисовать руками,
развёртки и картинка расходятся. Здесь каждая деталь описана один раз: где стоит и какого цвета,
а скрипт сам раскладывает развёртки по текстуре, красит их и пишет Java-код.

Координаты — пиксели модели (16 = 1 блок), Y вниз, земля на y=24, перед машины — к -Z,
+X — левый борт (там руль: машины леворульные).

Запуск: python3 tools/gen_cars.py   (из корня репозитория; нужен Pillow)
"""
import math
import os
import random

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TEX_DIR = os.path.join(ROOT, "mod/src/main/resources/assets/domkredit/textures/entity")
JAVA = os.path.join(ROOT, "mod/src/client/java/com/mavmavcat/domkredit/client/CarModels.java")

TIRE = (30, 30, 33)
RIM = (196, 198, 204)
DARK = (38, 38, 42)
BLACK = (18, 18, 20)
CHROME = (205, 208, 214)
SEAT = (58, 56, 62)
SEAT2 = (78, 74, 82)
DASH = (34, 34, 38)
HEAD = (252, 248, 222)
TAIL = (205, 22, 26)
TURN = (255, 156, 20)
PLATE = (238, 238, 232)
GLASS_FRONT = (190, 225, 240, 40)   # лобовое почти прозрачное — ничего не мешает смотреть
GLASS_SIDE = (150, 196, 222, 95)
GLASS_REAR = (150, 196, 222, 110)
CABLE = (240, 240, 240)
PHONE = (22, 22, 26)
SCREEN = (120, 200, 255)


class Box:
    def __init__(self, x0, y0, z0, x1, y1, z1, color, kind="solid"):
        self.x0, self.y0, self.z0 = x0, y0, z0
        # Размеры могут быть дробными (тонкие детали в полпикселя); развёртка — с округлением вверх.
        self.w = round(x1 - x0, 4)
        self.h = round(y1 - y0, 4)
        self.d = round(z1 - z0, 4)
        assert self.w > 0 and self.h > 0 and self.d > 0, (x0, y0, z0, x1, y1, z1)
        self.color = color
        self.kind = kind
        self.u = self.v = 0

    def iw(self):
        return math.ceil(self.w), math.ceil(self.h), math.ceil(self.d)

    def uv_size(self):
        w, h, d = self.iw()
        return 2 * d + 2 * w + 1, d + h + 1


class Part:
    def __init__(self, name, pivot=(0, 0, 0), rot=(0.0, 0.0, 0.0), parent=None):
        self.name = name
        self.pivot = pivot
        self.rot = rot
        self.boxes = []
        self.children = []
        self.parent = parent


class Car:
    def __init__(self, cid):
        self.cid = cid
        self.parts = []
        self.root_count = 0

    def part(self, name, pivot=(0, 0, 0), rot=(0.0, 0.0, 0.0)):
        p = Part(name, pivot, rot)
        self.parts.append(p)
        return p

    def box(self, x0, y0, z0, x1, y1, z1, color, kind="solid", name=None):
        self.root_count += 1
        p = self.part(name or f"b{self.root_count}")
        p.boxes.append(Box(x0, y0, z0, x1, y1, z1, color, kind))
        return p

    def sym(self, x0, y0, z0, x1, y1, z1, color, kind="solid"):
        """Пара деталей по обоим бортам (x и -x)."""
        self.box(x0, y0, z0, x1, y1, z1, color, kind)
        self.box(-x1, y0, z0, -x0, y1, z1, color, kind)

    def plate(self, name, pivot, rot, x0, y0, z0, x1, y1, z1, color, kind="solid"):
        p = self.part(name, pivot, rot)
        p.boxes.append(Box(x0, y0, z0, x1, y1, z1, color, kind))
        return p


def tilt(dz, dy):
    """Угол наклона пластины, чтобы её верх ушёл на dz назад при высоте dy (в модели Y вниз)."""
    return -math.atan2(dz, dy)


def build(spec):
    c = Car(spec["id"])
    W, L, R = spec["W"], spec["L"], spec["R"]
    bottom = spec["bottom"]          # низ кузова
    belt = spec["belt"]              # линия окон (верх дверей)
    hood = spec["hood"]              # верх капота
    trunk = spec.get("trunk", belt)  # верх багажника
    ws = spec["ws"]                  # z основания лобового стекла
    rf = spec["roof_front"]          # z начала крыши
    rb = spec["roof_back"]           # z конца крыши
    rear = spec["rear"]              # z основания заднего стекла
    roof = spec.get("roof")          # y верха крыши (None — кабриолет)
    body = spec["body"]
    accent = spec.get("accent", body)
    roofc = spec.get("roofc", body)
    lower = spec.get("lower", DARK)
    wz = spec["wheel_z"]

    # --- кузов: моторный отсек, багажник, пороги и двери (салон открыт сверху — его видно изнутри)
    c.box(-W, hood, -L, W, bottom, ws, body)                         # нос с капотом
    c.box(-W, trunk, rear, W, bottom, L, body)                       # корма
    c.sym(W - 1, belt, ws, W, bottom, rear, body)                    # двери
    c.box(-W + 1, bottom - 1, ws, W - 1, bottom, rear, (46, 46, 50))  # пол
    c.sym(W - 1, bottom - 2, -L + 2, W + 0.5, bottom, L - 2, lower)  # пороги/молдинги
    if spec.get("stripe"):
        c.sym(W, belt + 1, ws + 1, W + 1, belt + 2, rear - 1, accent)   # хромированный молдинг

    # --- нос: бампер, решётка, фары, номер
    c.box(-W, bottom - 4, -L - 1, W, bottom, -L, lower)
    c.box(-W + 5, hood + 2, -L - 0.5, W - 5, hood + 5, -L, BLACK, "grille")
    c.sym(W - 5, hood + 1, -L - 0.75, W - 1, hood + 4, -L, HEAD, "light")
    c.sym(W - 2, hood + 4, -L - 0.5, W - 1, hood + 5, -L, TURN, "light")
    c.box(-3, bottom - 3.5, -L - 1.5, 3, bottom - 1.5, -L - 1, PLATE, "plate")
    # --- корма: бампер, фонари, номер
    c.box(-W, bottom - 4, L, W, bottom, L + 1, lower)
    c.sym(W - 5, trunk + 1, L, W - 1, trunk + 4, L + 0.75, TAIL, "light")
    c.box(-3, bottom - 3.5, L + 1, 3, bottom - 1.5, L + 1.5, PLATE, "plate")

    # --- колёса (крутятся): шина + диск
    for name, sx, sz in (("wheel_fl", 1, -1), ("wheel_fr", -1, -1), ("wheel_bl", 1, 1), ("wheel_br", -1, 1)):
        p = c.part(name, (sx * (W - 1.5), 24 - R, sz * wz))
        p.boxes.append(Box(-1.5, -R, -R, 1.5, R, R, TIRE, "tire"))
        # диск снаружи колеса (с внешней стороны шины)
        p.boxes.append(Box(1.0, -R + 2, -R + 2, 2.0, R - 2, R - 2, RIM, "rim") if sx > 0
                       else Box(-2.0, -R + 2, -R + 2, -1.0, R - 2, R - 2, RIM, "rim"))

    # --- кабина
    if roof is not None:
        rbot = roof + 1
        hh = belt - rbot
        a = tilt(rf - ws, hh)
        hl = math.hypot(rf - ws, hh)
        c.plate("windshield", (0, belt, ws), (a, 0, 0), -W + 1, -round(hl), 0, W - 1, 0, 1, GLASS_FRONT, "glass")
        for sx in (1, -1):
            x0 = W - 1 if sx > 0 else -W
            c.plate(f"a_pillar_{'l' if sx > 0 else 'r'}", (0, belt, ws), (a, 0, 0), x0, -round(hl), -0.5, x0 + 1, 0, 1.5, roofc)
        c.box(-W + 1, roof, rf, W - 1, rbot, rb, roofc, name="roof")          # крыша
        c.sym(W - 1.5, roof + 0.5, rf, W - 0.5, rbot + 0.5, rb, roofc)        # водостоки по краям крыши
        # стойки B и боковые стёкла
        bz = spec.get("b_pillar", (rf + rb) // 2)
        c.sym(W - 1, rbot, bz, W, belt, bz + 2, roofc)
        c.sym(W - 1, rbot, rf + 1, W, belt, bz, GLASS_SIDE, "glass")
        if spec.get("hatch"):
            c.sym(W - 1, rbot, bz + 2, W, belt, rb - 1, GLASS_SIDE, "glass")
            c.sym(W - 1, rbot, rb - 1, W, belt, rb + 1, roofc)                # стойки C
            c.box(-W + 1, rbot, rb, W - 1, belt, rb + 1, GLASS_REAR, "glass", name="rear_glass")
        else:
            c.sym(W - 1, rbot, bz + 2, W, belt, rb, GLASS_SIDE, "glass")
            ra = tilt(rb - rear, belt - rbot)
            rh = math.hypot(rb - rear, belt - rbot)
            c.plate("rear_glass", (0, belt, rear), (-ra, 0, 0), -W + 1, -round(rh), -1, W - 1, 0, 0, GLASS_REAR, "glass")
            for sx in (1, -1):
                x0 = W - 1 if sx > 0 else -W
                c.plate(f"c_pillar_{'l' if sx > 0 else 'r'}", (0, belt, rear), (-ra, 0, 0), x0, -round(rh), -1.5, x0 + 1, 0, 0.5, roofc)
    else:
        # кабриолет: низкая рамка лобового и дуга безопасности
        top = spec["frame_top"]
        hh = belt - top
        a = tilt(5, hh)
        hl = math.hypot(5, hh)
        c.plate("windshield", (0, belt, ws), (a, 0, 0), -W + 1, -round(hl), 0, W - 1, 0, 1, GLASS_FRONT, "glass")
        c.plate("ws_frame", (0, belt, ws), (a, 0, 0), -W + 1, -round(hl) - 1, -0.5, W - 1, -round(hl), 1.5, BLACK)
        for sx in (1, -1):
            x0 = W - 1 if sx > 0 else -W
            c.plate(f"a_pillar_{'l' if sx > 0 else 'r'}", (0, belt, ws), (a, 0, 0), x0, -round(hl) - 1, -0.5, x0 + 1, 0, 1.5, BLACK)
        rz = spec["rollbar_z"]
        c.sym(W - 3, top, rz, W - 1, belt, rz + 2, CHROME)
        c.box(-W + 1, top, rz, W - 1, top + 2, rz + 2, CHROME, name="rollbar")

    # --- салон: панель, руль, сиденья, держатель телефона с проводом
    d = spec["driver_x"]
    c.box(-W + 1, belt - 1, ws, W - 1, belt + 3, ws + 5, DASH, name="dash")
    c.box(-W + 2, belt - 1.5, ws, W - 2, belt - 1, ws + 3, (24, 24, 28), name="dash_top")
    c.box(d - 3, belt - 0.5, ws + 4, d + 3, belt + 2, ws + 5.5, (16, 40, 60), "screen", name="gauges")
    c.box(-2, belt, ws + 5, 2, bottom - 1, ws + 13, DASH, name="console")
    steer = c.part("steer", (d, belt - 1.5, ws + 7), (-1.0, 0, 0))
    steer.boxes.append(Box(-3.5, -3.5, -0.5, 3.5, -2.5, 0.5, BLACK))
    steer.boxes.append(Box(-3.5, 2.5, -0.5, 3.5, 3.5, 0.5, BLACK))
    steer.boxes.append(Box(-3.5, -2.5, -0.5, -2.5, 2.5, 0.5, BLACK))
    steer.boxes.append(Box(2.5, -2.5, -0.5, 3.5, 2.5, 0.5, BLACK))
    steer.boxes.append(Box(-1, -1, -0.5, 1, 1, 0.5, CHROME))
    steer.boxes.append(Box(-0.5, -0.5, 0.5, 0.5, 0.5, 4.5, DARK))
    # держатель телефона на панели (ближе к пассажиру, невысокий — не мешает смотреть вперёд),
    # телефон стоит экраном к водителю (+Z), провод уходит вниз к консоли
    hx = spec.get("holder_x", -2.5)
    c.box(hx - 2, belt - 3.5, ws + 2, hx + 2, belt - 0.5, ws + 2.5, BLACK, name="holder")
    c.box(hx - 0.5, belt - 0.5, ws + 2, hx + 0.5, belt + 0.5, ws + 3, BLACK, name="holder_leg")
    ph = c.part("phone", (0, 0, 0))
    ph.boxes.append(Box(hx - 1.5, belt - 4.5, ws + 2.5, hx + 1.5, belt - 0.5, ws + 3, PHONE))
    ph.boxes.append(Box(hx - 1.25, belt - 4.25, ws + 3, hx + 1.25, belt - 0.75, ws + 3.25, SCREEN, "screen"))
    c.box(hx - 0.5, belt - 0.5, ws + 3.25, hx + 0.5, belt + 3.5, ws + 4, CABLE, name="cable")
    c.box(hx - 0.5, belt + 3.5, ws + 4, hx + 0.5, belt + 4.5, ws + 7, CABLE, name="cable2")
    # сиденья
    sz = spec["seat_z"]
    for x in (d, -d):
        st = spec["seat_top"]
        c.box(x - 3.5, st, sz - 2, x + 3.5, bottom - 1, sz + 5, SEAT)                    # подушка
        c.box(x - 3.5, st - 11, sz + 5, x + 3.5, bottom - 1, sz + 7, SEAT2)              # спинка
        c.box(x - 2, st - 14, sz + 5.5, x + 2, st - 11, sz + 6.5, SEAT)                  # подголовник
    if spec.get("rear_seat", True):
        rz = spec["rear_seat_z"]
        st = spec["seat_top"]
        c.box(-W + 2, st, rz, W - 2, bottom - 1, rz + 6, SEAT)
        c.box(-W + 2, st - 10, rz + 6, W - 2, bottom - 1, rz + 8, SEAT2)
    # зеркала
    c.sym(W, belt - 2, ws + 1, W + 2, belt, ws + 3, roofc if roof is not None else body)

    for extra in spec.get("extra", []):
        extra(c, spec)
    return c


def suv_extra(c, s):
    W, roof, rf, rb, L = s["W"], s["roof"], s["roof_front"], s["roof_back"], s["L"]
    c.sym(W - 3, roof - 2, rf + 2, W - 2, roof, rb - 2, BLACK)                    # рейлинги
    c.box(-W + 3, roof - 2, rf + 6, W - 3, roof - 1, rf + 7, BLACK, name="rack_bar1")
    c.box(-W + 3, roof - 2, rb - 8, W - 3, roof - 1, rb - 7, BLACK, name="rack_bar2")
    sp = c.part("spare", (0, s["trunk"] + 6, L + 1))
    sp.boxes.append(Box(-5, -5, 0, 5, 5, 3, TIRE, "tire"))
    sp.boxes.append(Box(-3, -3, 3, 3, 3, 4, RIM, "rim"))
    c.box(-W, s["bottom"] - 6, -s["L"] - 2, W, s["bottom"] - 4, -s["L"], BLACK, name="bullbar")


def sport_extra(c, s):
    W, L = s["W"], s["L"]
    c.box(-W + 1, s["trunk"] - 4, L - 4, W - 1, s["trunk"] - 3, L, BLACK, name="spoiler")
    c.sym(4, s["trunk"] - 3, L - 3, 6, s["trunk"], L - 1, BLACK)
    c.box(-4, s["hood"] - 1, -L + 6, 4, s["hood"], -L + 14, BLACK, name="scoop")
    c.sym(1, s["hood"] - 0.5, -L + 1, 3, s["hood"], s["ws"] - 1, (250, 250, 250))   # белые полосы по капоту


def taxi_extra(c, s):
    W, roof, rf, rb = s["W"], s["roof"], s["roof_front"], s["roof_back"]
    mid = (rf + rb) // 2
    c.box(-6, roof - 4, mid - 2, 6, roof, mid + 2, (250, 214, 40), "light", name="taxi_sign")
    c.box(-5, roof - 3.5, mid - 2.25, 5, roof - 0.5, mid - 2, BLACK, name="taxi_text")
    # шашки по борту
    z = s["ws"] + 2
    k = 0
    while z + 2 <= s["rear"] - 1:
        col = BLACK if k % 2 == 0 else (250, 250, 250)
        c.sym(W, s["belt"] + 1, z, W + 1, s["belt"] + 3, z + 2, col)
        z += 2
        k += 1


def police_extra(c, s):
    W, roof, rf, rb = s["W"], s["roof"], s["roof_front"], s["roof_back"]
    mid = (rf + rb) // 2
    blue = (28, 62, 150)
    # синяя полоса по бортам, капоту и багажнику
    c.sym(W, s["belt"] + 2, -s["L"] + 1, W + 0.5, s["belt"] + 6, s["L"] - 1, blue)
    c.sym(W + 0.5, s["belt"] + 3, s["ws"] + 4, W + 1, s["belt"] + 5, s["rear"] - 4, (250, 250, 250))
    c.box(-4, s["hood"] - 0.5, -s["L"] + 3, 4, s["hood"], s["ws"] - 1, blue, name="hood_stripe")
    # мигалка: половины загораются по очереди (CarRenderer)
    c.box(-9, roof - 1, mid - 2, 9, roof, mid + 2, BLACK, name="bar")
    c.box(-8.5, roof - 4, mid - 1.5, -1.5, roof - 1, mid + 1.5, (225, 28, 34), "light", name="flash_r")
    c.box(1.5, roof - 4, mid - 1.5, 8.5, roof - 1, mid + 1.5, (40, 90, 255), "light", name="flash_b")
    c.box(-8.5, roof - 4, mid - 1.5, -1.5, roof - 1, mid + 1.5, (96, 14, 18), name="dim_r")
    c.box(1.5, roof - 4, mid - 1.5, 8.5, roof - 1, mid + 1.5, (16, 30, 96), name="dim_b")
    c.box(-1.5, roof - 3, mid - 1, 1.5, roof - 1, mid + 1, (230, 230, 230), "light", name="bar_mid")
    # решётка между передними и задними сиденьями
    for x in range(-10, 11, 4):
        c.box(x, roof + 2, 4.5, x + 1, s["belt"] + 6, 5, DARK)
    c.box(-11, s["belt"] + 1, 4.5, 11, s["belt"] + 2, 5, DARK, name="cage")


def mini_extra(c, s):
    W, L = s["W"], s["L"]
    c.box(-W + 1, s["roof"] - 1, s["roof_front"] + 1, W - 1, s["roof"], s["roof_back"] - 1, (250, 250, 250), name="roof_white")


# Высоты подобраны от глаз сидящего игрока: в Minecraft глаза сидящего на 1,02 блока выше сиденья
# (точка посадки игрока — на 0,6 ниже сиденья, глаза — на 1,62 выше неё). Сиденье седана — 0,45 блока
# (7,2 px от земли), глаза — 1,47 блока (23,5 px, y≈0,5). Линия окон (belt) ниже глаз, крыша выше.
SPECS = [
    dict(id="mini", W=13, L=22, R=5, wheel_z=14, bottom=20, belt=8, hood=11, ws=-9, roof_front=-4, roof_back=19, rear=15,
         roof=-4, hatch=True, b_pillar=6, driver_x=5.5, seat_z=1, seat_top=16.5, rear_seat=True, rear_seat_z=10,
         body=(88, 170, 232), roofc=(240, 240, 240), extra=[mini_extra]),
    dict(id="sedan", W=14, L=29, R=5, wheel_z=19, bottom=20, belt=8, hood=10, trunk=9, ws=-11, roof_front=-5, roof_back=11,
         rear=17, roof=-4, b_pillar=2, driver_x=5.5, seat_z=0, seat_top=16.5, rear_seat_z=9,
         body=(40, 78, 158), roofc=(40, 78, 158), stripe=True, accent=(200, 205, 215)),
    dict(id="suv", W=15, L=30, R=7, wheel_z=19, bottom=17, belt=5, hood=6, trunk=5, ws=-13, roof_front=-8, roof_back=27, rear=26,
         roof=-7, hatch=True, b_pillar=4, driver_x=6, seat_z=-2, seat_top=13.5, rear_seat_z=10,
         body=(64, 104, 58), roofc=(52, 86, 48), lower=(30, 30, 30), extra=[suv_extra]),
    dict(id="sport", W=15, L=30, R=5, wheel_z=20, bottom=20, belt=11, hood=13, trunk=12, ws=-7, roof_front=0, roof_back=0, rear=13,
         roof=None, frame_top=8, rollbar_z=12, driver_x=6, seat_z=2, seat_top=18, rear_seat=False,
         body=(208, 28, 28), extra=[sport_extra]),
    dict(id="taxi", W=14, L=29, R=5, wheel_z=19, bottom=20, belt=8, hood=10, trunk=9, ws=-11, roof_front=-5, roof_back=11,
         rear=17, roof=-4, b_pillar=2, driver_x=5.5, seat_z=0, seat_top=16.5, rear_seat_z=9, holder_x=2.5,
         body=(244, 196, 30), roofc=(244, 196, 30), extra=[taxi_extra]),
    dict(id="police", W=14, L=29, R=5, wheel_z=19, bottom=20, belt=8, hood=10, trunk=9, ws=-11, roof_front=-5, roof_back=11,
         rear=17, roof=-4, b_pillar=2, driver_x=5.5, seat_z=0, seat_top=16.5, rear_seat_z=9,
         body=(238, 240, 244), roofc=(238, 240, 244), extra=[police_extra]),
]


def pack(car, width):
    boxes = [b for p in car.parts for b in p.boxes]
    boxes.sort(key=lambda b: -b.uv_size()[1])
    x = y = row = 0
    for b in boxes:
        w, h = b.uv_size()
        if x + w > width:
            x = 0
            y += row
            row = 0
        b.u, b.v = x, y
        x += w
        row = max(row, h)
    return y + row


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c[:3])


def paint(car, size):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    rnd = random.Random(car.cid)
    for p in car.parts:
        for b in p.boxes:
            col = b.color
            alpha = col[3] if len(col) > 3 else 255
            u, v = b.u, b.v
            w, h, d = b.iw()
            faces = [(u + d, v, w, d), (u + d + w, v, w, d), (u, v + d, d, h), (u + d, v + d, w, h),
                     (u + d + w, v + d, d, h), (u + 2 * d + w, v + d, w, h)]
            for (fx, fy, fw, fh) in faces:
                for yy in range(fy, fy + fh):
                    for xx in range(fx, fx + fw):
                        if not (0 <= xx < size and 0 <= yy < size):
                            continue
                        edge = xx in (fx, fx + fw - 1) or yy in (fy, fy + fh - 1)
                        if b.kind == "glass":
                            c = shade(col, 0.75) if edge else col[:3]
                            a = min(255, alpha + 70) if edge else alpha
                        elif b.kind == "tire":
                            c = shade(col, 1.25 if (xx + yy) % 3 == 0 else 1.0)
                            a = 255
                        elif b.kind == "rim":
                            cx, cy = fx + fw / 2 - 0.5, fy + fh / 2 - 0.5
                            r = max(abs(xx - cx), abs(yy - cy))
                            c = shade(col, 0.55 if r < 0.8 else (0.8 if edge else 1.0))
                            a = 255
                        elif b.kind in ("light", "screen"):
                            c = shade(col, 0.85) if edge else col[:3]
                            a = 255
                        elif b.kind == "plate":
                            c = (20, 20, 20) if edge else col[:3]
                            a = 255
                        elif b.kind == "grille":
                            c = shade(col, 2.2) if (yy - fy) % 2 == 1 and not edge else col[:3]
                            a = 255
                        else:
                            n = rnd.uniform(0.96, 1.04)
                            c = shade(col, (0.82 if edge else 1.0) * n)
                            a = 255
                        px[xx, yy] = (c[0], c[1], c[2], a)
    return img


def java_box(b):
    def f(x):
        x = round(x, 4)
        return (str(int(x)) if x == int(x) else repr(x)) + "F"
    return f".texOffs({b.u}, {b.v}).addBox({f(b.x0)}, {f(b.y0)}, {f(b.z0)}, {f(b.w)}, {f(b.h)}, {f(b.d)})"


def java_pose(p):
    def f(x):
        x = round(x, 5)
        return (str(int(x)) if x == int(x) else repr(x)) + "F"
    if any(abs(r) > 1e-9 for r in p.rot):
        return f"PartPose.offsetAndRotation({f(p.pivot[0])}, {f(p.pivot[1])}, {f(p.pivot[2])}, {f(p.rot[0])}, {f(p.rot[1])}, {f(p.rot[2])})"
    if any(abs(v) > 1e-9 for v in p.pivot):
        return f"PartPose.offset({f(p.pivot[0])}, {f(p.pivot[1])}, {f(p.pivot[2])})"
    return "PartPose.ZERO"


def main():
    methods = []
    for spec in SPECS:
        car = build(spec)
        size = 256
        while pack(car, size) > size:
            size *= 2
        img = paint(car, size)
        img.save(os.path.join(TEX_DIR, f"car_{spec['id']}.png"))
        lines = [f"    public static LayerDefinition {spec['id']}() {{",
                 "        MeshDefinition mesh = new MeshDefinition();",
                 "        PartDefinition root = mesh.getRoot();"]
        for p in car.parts:
            cubes = "".join(java_box(b) for b in p.boxes)
            lines.append(f"        root.addOrReplaceChild(\"{p.name}\", CubeListBuilder.create(){cubes}, {java_pose(p)});")
        lines.append(f"        return LayerDefinition.create(mesh, {size}, {size});")
        lines.append("    }")
        methods.append("\n".join(lines))
        print(spec["id"], "деталей", len(car.parts), "кубиков", sum(len(p.boxes) for p in car.parts), "текстура", size)
    src = """package com.mavmavcat.domkredit.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Модели машин. СГЕНЕРИРОВАНО tools/gen_cars.py вместе с текстурами car_*.png — правьте описание там,
 * а не этот файл. Y вниз, земля на y=24, перед к -Z, руль на левом борту (+X).
 */
@Environment(EnvType.CLIENT)
public final class CarModels {
    private CarModels() {
    }

""" + "\n\n".join(methods) + "\n}\n"
    with open(JAVA, "w") as fh:
        fh.write(src)


if __name__ == "__main__":
    main()
