"""
يشغّل ZON Drive على جهاز أندرويد افتراضي ويصوّر شاشاته الحقيقية،
ويسجّل فيديو لسيارة تمشي على مسار في الرياض.
الناتج في مجلد out/
"""
import json, math, os, subprocess, sys, time, urllib.request

PKG = "com.zon.drive"
ACT = f"{PKG}/.MainActivity"
OUT = "out"
os.makedirs(OUT, exist_ok=True)

START = (24.7114, 46.6744)   # برج المملكة
DEST = (24.6478, 46.7104)    # المربع
DEST_NAME = "مركز الملك عبدالعزيز التاريخي"


def sh(cmd, check=False):
    print("$", cmd, flush=True)
    r = subprocess.run(cmd, shell=True, capture_output=True, text=True)
    if r.stdout.strip():
        print(r.stdout.strip()[:400])
    if r.returncode and r.stderr.strip():
        print("!", r.stderr.strip()[:400])
    if check and r.returncode:
        sys.exit(r.returncode)
    return r.stdout


def adb(cmd):
    return sh(f"adb {cmd}")


def geo(lat, lon):
    adb(f"emu geo fix {lon:.6f} {lat:.6f}")


def shot(name):
    adb(f"exec-out screencap -p > {OUT}/{name}.png")


def start(extra=""):
    # الأمر كله نص واحد لـ adb shell عشان الكلمات اللي فيها مسافات (بين '...') توصل سليمة
    cmd = f"am start -n {ACT} {extra}"
    print("$ adb shell", cmd, flush=True)
    r = subprocess.run(["adb", "shell", cmd], capture_output=True, text=True)
    print((r.stdout + r.stderr).strip()[:400])


# ── تجهيز الجهاز ──
adb("wait-for-device")
for _ in range(60):
    if adb("shell getprop sys.boot_completed").strip() == "1":
        break
    time.sleep(2)
adb("shell settings put system accelerometer_rotation 0")
adb("shell settings put system user_rotation 0")
adb("shell wm size 1920x1080")
adb("shell wm density 240")
adb("shell settings put secure location_mode 3")
adb("shell cmd location set-location-enabled true")
adb("shell settings put global window_animation_scale 0.5")
adb("shell service call alarm 3 s16 Asia/Riyadh")
adb("shell setprop persist.sys.timezone Asia/Riyadh")
adb("shell settings put global transition_animation_scale 0.5")
adb("install -r -g app/build/outputs/apk/debug/app-debug.apk")
adb(f"shell pm grant {PKG} android.permission.ACCESS_FINE_LOCATION")
adb(f"shell pm grant {PKG} android.permission.ACCESS_COARSE_LOCATION")
adb(f"shell cmd notification allow_listener {PKG}/{PKG}.ZonNotificationListener")
adb(f"shell cmd package set-home-activity {ACT}")
adb("shell wm size")

# موقع البداية (نرسله كم مرة عشان الـ GPS يثبت)
for _ in range(4):
    geo(*START)
    time.sleep(1)

# ── الشاشات ──
adb(f"shell am force-stop {PKG}")
time.sleep(1)
start()
time.sleep(1.4)
shot("01_welcome")
time.sleep(5)
shot("02a_home")

start("--es zon_screen CLOCK")
time.sleep(2.5)
shot("03_clock")

start("--es zon_screen AZKAR")
time.sleep(2.5)
shot("04_azkar")

start("--es zon_screen APPS")
time.sleep(4)
shot("05_apps")

start("--es zon_screen THEMES")
time.sleep(2.5)
shot("06_themes")

start("--es zon_screen TRAVEL")
time.sleep(35)  # ننتظر الخريطة والمساجد والمحطات
shot("07_map")
start("--es zon_screen HOME")
time.sleep(4)
shot("02_home")

start("--es zon_screen TRAVEL --es zon_search 'مطار الملك خالد' --ez zon_search_go true")
time.sleep(15)
shot("08_search")

start(f"--es zon_screen TRAVEL --es zon_dest_lat {DEST[0]} --es zon_dest_lon {DEST[1]} --es zon_dest_name '{DEST_NAME}'")
time.sleep(15)
shot("09_route")

# ── الملاحة: نجيب نفس المسار ونمشي عليه ──
url = (f"https://router.project-osrm.org/route/v1/driving/{START[1]},{START[0]};{DEST[1]},{DEST[0]}"
       "?overview=full&geometries=geojson")
req = urllib.request.Request(url, headers={"User-Agent": "ZONDrive-capture"})
coords = json.load(urllib.request.urlopen(req, timeout=30))["routes"][0]["geometry"]["coordinates"]
pts = [(c[1], c[0]) for c in coords]


def dist(a, b):
    x = math.radians(b[1] - a[1]) * math.cos(math.radians((a[0] + b[0]) / 2))
    y = math.radians(b[0] - a[0])
    return math.hypot(x, y) * 6371000


# نقطة كل ثانية بسرعة ~٧٠ كم/س
STEP = 19.5
path = [pts[0]]
carry = 0.0
for a, b in zip(pts, pts[1:]):
    d = dist(a, b)
    pos = STEP - carry
    while pos <= d:
        f = pos / d
        path.append((a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f))
        pos += STEP
    carry = (carry + d) % STEP
print("drive points:", len(path))

start(f"--es zon_screen TRAVEL --es zon_dest_lat {DEST[0]} --es zon_dest_lon {DEST[1]} --es zon_dest_name '{DEST_NAME}' --ez zon_start true")
time.sleep(10)

REC = min(170, len(path))
rec = subprocess.Popen(
    f"adb shell screenrecord --size 1920x1080 --bit-rate 10000000 --time-limit {REC + 5} /sdcard/nav.mp4",
    shell=True,
)
time.sleep(1.5)
t0 = time.time()
for i, p in enumerate(path[:REC]):
    geo(*p)
    if i in (25, 70, 120):
        shot(f"1{0 + (25, 70, 120).index(i)}_nav")
    wait = t0 + i + 1 - time.time()
    if wait > 0:
        time.sleep(wait)
time.sleep(3)
rec.wait()
time.sleep(2)
adb(f"pull /sdcard/nav.mp4 {OUT}/nav.mp4")
sh(f"ls -la {OUT}")
