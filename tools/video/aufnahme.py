#!/usr/bin/env python3
"""Nimmt im Emulator das Video für die VPN-Erklärung in der Play Console auf (höchstens 90 Sekunden).

Ablauf: Chrome lädt eine Seite, FunkStille sperrt Chrome (mit Hinweis und Android-Dialog), die Seite lädt nicht mehr,
das Sperrlog zeigt den Versuch, nach dem Freigeben lädt die Seite wieder. Getippt wird echt über adb.
"""
import json
import re
import subprocess
import sys
import time
import urllib.request

import websocket

APP, WEB, OUT = "app.funkstille", "com.android.chrome", "out"
cues, start = [], 0.0


def adb(*a, ok=False):
    r = subprocess.run(["adb", *a], capture_output=True, text=True, timeout=60)
    if r.returncode and not ok:
        raise RuntimeError(f"adb {a}: {r.stderr}{r.stdout}")
    return r.stdout.strip()


def sh(cmd, ok=False):
    return adb("shell", cmd, ok=ok)


def shot(name):
    with open(f"{OUT}/{name}.png", "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, timeout=60)


def js(code):
    """JavaScript in der WebView auswerten (nur zum Finden von Knöpfen und zum Prüfen)."""
    pid = sh(f"pidof {APP}").split()[0]
    adb("forward", "tcp:9333", f"localabstract:webview_devtools_remote_{pid}")
    pages = json.load(urllib.request.urlopen("http://127.0.0.1:9333/json", timeout=20))
    ws = websocket.create_connection([p for p in pages if p["type"] == "page"][0]["webSocketDebuggerUrl"],
                                     suppress_origin=True, timeout=30)
    ws.send(json.dumps({"id": 1, "method": "Runtime.evaluate", "params": {"expression": code, "returnByValue": True}}))
    while True:
        m = json.loads(ws.recv())
        if m.get("id") == 1:
            ws.close()
            if "exceptionDetails" in m["result"]:
                raise RuntimeError(m["result"]["exceptionDetails"])
            return m["result"]["result"].get("value")


def until(what, f, secs=30):
    end = time.time() + secs
    while time.time() < end:
        try:
            v = f()
            if v:
                return v
        except Exception as e:
            print("warte:", what, repr(e)[:200])
        time.sleep(0.5)
    raise RuntimeError("Zeit abgelaufen: " + what)


def tap(selector):
    x, y = until(selector, lambda: js(
        f"(()=>{{const e=document.querySelector({json.dumps(selector)});if(!e)return null;const r=e.getBoundingClientRect();"
        "return r.width?[(r.x+r.width/2)*devicePixelRatio,(r.y+r.height/2)*devicePixelRatio]:null})()"))
    sh(f"input tap {int(x)} {int(y)}")


def system_ok():
    """Bestätigt den Android-Dialog zur VPN-Erlaubnis."""
    def find():
        sh("uiautomator dump /sdcard/ui.xml", ok=True)
        x = sh("cat /sdcard/ui.xml", ok=True)
        return re.search(r'resource-id="android:id/button1"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
    m = until("Android-Dialog", find)
    a, b, c, d = map(int, m.groups())
    return (a + c) // 2, (b + d) // 2


def url(u):
    sh(f"am start -a android.intent.action.VIEW -d '{u}' {WEB}")


def app():
    sh(f"am start -n {APP}/.MainActivity")


def cue(text):
    cues.append((time.time() - start, text))
    print(f"{cues[-1][0]:5.1f}s {text}")


def prepare():
    sh("echo '_ --disable-fre --no-default-browser-check --no-first-run' > /data/local/tmp/chrome-command-line")
    sh(f"am set-debug-app --persistent {WEB}")
    for p in (WEB, APP):
        sh(f"pm grant {p} android.permission.POST_NOTIFICATIONS", ok=True)
    url("https://en.m.wikipedia.org/wiki/Main_Page")
    time.sleep(25)
    shot("vorbereitung-chrome")
    app()
    until("App-Liste", lambda: js("document.querySelectorAll('.app').length") or None, 60)
    js("closeNews(); $('#search').value='chrome'; query='chrome'; renderList(); 1")
    until("Chrome in der Liste", lambda: js(f"!!document.querySelector('.app[data-p=\"{WEB}\"]')"))
    shot("vorbereitung-app")
    # Ab Android 15 füllt die WebView den ganzen Bildschirm, darum passen Seiten- und Bildschirmkoordinaten zusammen
    hoehe = js("innerHeight*devicePixelRatio")
    if abs(hoehe - 2400) > 6:
        raise RuntimeError(f"WebView ist nicht bildschirmfüllend: {hoehe}")
    sh("input keyevent HOME")
    time.sleep(2)


def film():
    global start
    rec = subprocess.Popen(["adb", "shell", "screenrecord --time-limit 110 --bit-rate 6000000 --size 720x1600 /sdcard/v.mp4"])
    time.sleep(1.5)
    start = time.time() - 1.0
    cue("Chrome is online: the page loads.")
    url("https://en.m.wikipedia.org/wiki/Radio")
    time.sleep(6)
    cue("FunkStille is a local firewall.\\NThe user picks which apps lose internet access.")
    app()
    time.sleep(5)
    cue("The user blocks Chrome.")
    tap(f'.app[data-p="{WEB}"] .sw')
    until("Hinweis", lambda: js("!document.querySelector('#sheet').hidden"))
    cue("In-app disclosure before the VPN permission:\\Nlocal VPN, no server, only blocks the chosen apps.")
    time.sleep(8)
    shot("hinweis")
    tap("#vpnOk")
    x, y = system_ok()
    cue("Android asks for the VPN permission.")
    shot("dialog")
    time.sleep(3)
    sh(f"input tap {x} {y}")
    time.sleep(3)
    cue("VPN is active. Chrome's packets are dropped on the device,\\Nso the page can no longer load.")
    if "10.77.0.2" not in sh("ip addr", ok=True):
        raise RuntimeError("VPN läuft nicht")
    url("https://en.m.wikipedia.org/wiki/Silence")
    time.sleep(14)
    shot("gesperrt")
    cue("The block log stays on the device.")
    app()
    time.sleep(2)
    tap('#nav [data-v="log"]')
    time.sleep(5)
    shot("log")
    eintraege = js("log.length")
    cue("The user allows Chrome again: the page loads.")
    tap('#nav [data-v="apps"]')
    time.sleep(2)
    tap(f'.app[data-p="{WEB}"] .sw')
    until("VPN beendet", lambda: "10.77.0.2" not in sh("ip addr"), 8)
    url("https://en.m.wikipedia.org/wiki/Quiet")
    time.sleep(8)
    shot("frei")
    ende = time.time() - start
    sh("pkill -INT screenrecord", ok=True)
    rec.wait(timeout=30)
    time.sleep(2)
    adb("pull", "/sdcard/v.mp4", f"{OUT}/roh.mp4")
    print("Sperrlog-Einträge:", eintraege, "Länge:", round(ende, 1))
    if not eintraege:
        raise RuntimeError("Das Sperrlog ist leer")
    if ende > 88:
        raise RuntimeError("Das Video ist länger als 90 Sekunden")
    return ende


def ass(ende):
    t = lambda s: f"0:{int(s // 60):02d}:{s % 60:05.2f}"
    lines = [f"Dialogue: 0,{t(a)},{t(b)},S,,0,0,0,,{x}" for (a, x), b in zip(cues, [c[0] for c in cues[1:]] + [ende])]
    open(f"{OUT}/text.ass", "w").write(
        "[Script Info]\nPlayResX: 720\nPlayResY: 1760\n\n[V4+ Styles]\nFormat: Name, Fontname, Fontsize, PrimaryColour, "
        "Alignment, MarginL, MarginR, MarginV, BorderStyle, Outline, Shadow\nStyle: S,DejaVu Sans,23,&H00FFFFFF,8,10,10,1640,1,0,0\n\n"
        "[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n" + "\n".join(lines) + "\n")


try:
    prepare()
    dauer = film()
    ass(dauer)
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", f"{OUT}/roh.mp4", "-vf",
                    f"fps=24,pad=720:1760:0:0:black,ass={OUT}/text.ass", "-t", str(dauer), "-c:v", "libx264", "-crf", "26",
                    "-pix_fmt", "yuv420p", "-movflags", "+faststart", f"{OUT}/funkstille-vpn.mp4"], check=True)
except Exception as e:
    print("FEHLER", repr(e))
    shot("fehler")
    open(f"{OUT}/logcat.txt", "w").write(adb("logcat", "-d", "-t", "400", ok=True))
    sys.exit(1)
