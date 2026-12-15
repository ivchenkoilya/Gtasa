"""Smoke test for a new, disposable English Android emulator only."""
from pathlib import Path
import re, subprocess as sp, sys, time, xml.etree.ElementTree as ET

def adb(*args, binary=False):
    data = sp.check_output(["adb", *map(str, args)], timeout=40)
    return data if binary else data.decode("utf8", errors="replace")

def sh(*args):
    return adb("shell", *args).strip()

if not sh("getprop","ro.kernel.qemu") == "1" or "--disposable" not in sys.argv:
    raise SystemExit("Only run on a disposable Android emulator")
out = Path("screens")
out.mkdir(exist_ok=True)
def capture(name):
    data = adb("exec-out", "screencap","-p",binary=True)
    assert data.startswith(b"\x89PNG")
    (out / (name+".png")).write_bytes(data)
    print("screenshot",name,len(data),flush=True)

def find(label,timeout=24):
    start=time.monotonic()
    views=[]
    while time.monotonic()-start < timeout:
        time.sleep(.65)
        if "dumped" not in sh("uiautomator","dump","/sdcard/grove.xml").lower(): continue
        tree=ET.fromstring(sh("cat","/sdcard/grove.xml"))
        views=[]
        for node in tree.iter("node"):
            labels=(node.get("text"),node.get("content-desc"))
            views.extend(t for t in labels if t)
            if any(label in (t or "").splitlines() for t in labels):
                print("found",label,flush=True)
                x,y,r,b=map(int,re.findall(r"\d+",node.get("bounds")))
                return (x+r)//2,(y+b)//2
    raise AssertionError((label,views[:60]))

def hit(label):
    sh("input","tap",*find(label))
    time.sleep(.7)

pkg="life.grovestreet.home"
activity=pkg+"/life.grove.HomeActivity"
print("API",sh("getprop","ro.build.version.sdk"),flush=True)
sh("wm","size","1080x2340")
sh("wm","density","420")
sh("wm","dismiss-keyguard")
sh("settings","put","system","screen_off_timeout","1200000")
sh("dumpsys","battery","unplug")
sh("dumpsys","battery","set","level","71")
print(adb("install","-r",sys.argv[1]),flush=True)
try:
    sh("am","start","-W","-n",activity)
    find("Explore the street")
    time.sleep(1)
    capture("01-welcome")
    hit("Explore the street")
    find("Edit")
    capture("02-street")
    hit("Edit")
    find("Remove shortcut Settings")
    capture("02-edit")
    hit("Remove shortcut Settings")
    hit("Edit")
    hit("Quick tools")
    find("Volume")
    capture("02-tools")
    sh("input","keyevent","BACK")
    time.sleep(.65)
    hit("All apps")
    find("Search apps")
    capture("03-apps")
    sh("input","keyevent","BACK")
    hit("Launcher settings")
    hit("Russian")
    find("Настройки")
    capture("04-settings-ru")
    sh("input","keyevent","BACK")
    find("Правка")
    sh("dumpsys","battery","set","ac","1")
    time.sleep(.7)
    capture("05-street-ru")
    sh("dumpsys","battery","set","ac","0")
    time.sleep(.5)
    capture("05-off")
    print(sh("cmd","package","set-home-activity",activity),flush=True)
    sh("input","keyevent","HOME")
    find("Правка")
    hit("Приложения")
    find("Поиск приложений")
    capture("06-apps-ru")
    hit("Поиск приложений")
    sh("input","text","Setti")
    find("Settings")
    capture("07-search")
    hit("Settings")
    time.sleep(1)
    assert "com.android.settings" in sh("dumpsys","activity","top"),"launch failed"
    sh("input","keyevent","HOME")
    find("Правка")
    sh("am","force-stop",pkg)
    sh("am","start","-W","-n",activity)
    find("Правка")
    capture("08-restart")
    print("PASS: launcher role, drawer, language, search, launch, HOME and persisted options",flush=True)
except Exception:
    capture("failure")
    print(adb("logcat","-d","-s","AndroidRuntime:E")[-3000:])
    raise
finally:
    sh("dumpsys","battery","reset")
