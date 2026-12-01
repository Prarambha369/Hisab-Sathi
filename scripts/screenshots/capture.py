#!/usr/bin/env python3
"""Drive Hisab Sathi on an emulator with fake demo SMS and capture screenshots.

Runs in CI (.github/workflows/screenshots.yml) on a google_apis emulator, never on a
real phone: it writes demo SMS into the emulator's inbox. Usage:

    python3 scripts/screenshots/capture.py <apk> <out_dir>

Outputs <out_dir>/debug/ (every step, with UI dumps) and <out_dir>/final/.
"""
import os
import re
import shlex
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from demo_sms import DEMO_SMS  # noqa: E402

PKG = "com.prarambha.hisabsathi"
APK, OUT = sys.argv[1], sys.argv[2]
DEBUG, FINAL = os.path.join(OUT, "debug"), os.path.join(OUT, "final")
os.makedirs(DEBUG, exist_ok=True)
os.makedirs(FINAL, exist_ok=True)
step_no = 0


def adb(*args, check=False, capture=True, timeout=120):
    r = subprocess.run(["adb", *args], capture_output=capture, text=True, timeout=timeout)
    if check and r.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)} failed: {r.stderr}")
    return (r.stdout or "").strip()


def sh(cmd, **kw):
    return adb("shell", cmd, **kw)


def log(msg):
    print(f"[capture] {msg}", flush=True)


def shot(path):
    with open(path, "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, check=True)


def dump():
    for _ in range(5):
        out = sh("uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; cat /sdcard/ui.xml")
        if out.startswith("<?xml"):
            try:
                return ET.fromstring(out[out.index("<hierarchy"):]), out
            except (ET.ParseError, ValueError):
                pass
        time.sleep(1.5)
    return None, ""


def debug_step(label):
    global step_no
    step_no += 1
    name = f"{step_no:02d}_{re.sub(r'[^A-Za-z0-9]+', '_', label)[:40]}"
    shot(os.path.join(DEBUG, name + ".png"))
    _, xml = dump()
    with open(os.path.join(DEBUG, name + ".xml"), "w") as f:
        f.write(xml)
    return name


def nodes(root):
    return [] if root is None else list(root.iter("node"))


def center(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    return (x1 + x2) // 2, (y1 + y2) // 2


def find(pattern, root=None, clickable_only=False):
    if root is None:
        root, _ = dump()
    rx = re.compile(pattern, re.I)
    for n in nodes(root):
        labels = [n.get("text") or "", n.get("content-desc") or ""]
        if any(l and rx.search(l) for l in labels) and (not clickable_only or n.get("clickable") == "true"):
            return n
    return None


def tap_node(n):
    x, y = center(n)
    sh(f"input tap {x} {y}")
    time.sleep(1.5)


def tap(pattern, wait=10.0):
    end = time.time() + wait
    while time.time() < end:
        n = find(pattern)
        if n is not None:
            log(f"tap {pattern!r} -> {n.get('text') or n.get('content-desc')}")
            tap_node(n)
            return True
        time.sleep(1)
    log(f"not found: {pattern!r}")
    return False


def screen_text():
    root, _ = dump()
    return " | ".join(filter(None, ((n.get("text") or n.get("content-desc") or "") for n in nodes(root))))


def seed_sms():
    """Write the demo SMS into the emulator inbox through an on-device shell script."""
    # The SMS provider silently ignores writes from apps that may not write SMS.
    for target in ["com.android.shell", "--uid 0 com.android.shell", "--uid 2000 com.android.shell"]:
        log(f"appops {target}: " + sh(f"appops set {target} WRITE_SMS allow 2>&1"))
    now = datetime.now()
    lines = ["set -x"]
    for sender, days_ago, hour, body in DEMO_SMS:
        when = (now - timedelta(days=days_ago)).replace(hour=hour, minute=(days_ago * 7) % 60, second=12)
        text = body.format(date=when.strftime("%d/%m/%Y"), dt=when.strftime("%d/%m/%Y %H:%M:%S"))
        ms = int(when.timestamp() * 1000)
        # `content` splits bindings on unescaped colons, so escape them in the value.
        text = text.replace("\\", "\\\\").replace(":", "\\:")
        lines.append(
            "content insert --uri content://sms/inbox"
            f" --bind {shlex.quote('address:s:' + sender)}"
            f" --bind {shlex.quote('body:s:' + text)}"
            f" --bind date:l:{ms} --bind read:i:1")
    local = os.path.join(DEBUG, "seed_sms.sh")
    with open(local, "w") as f:
        f.write("\n".join(lines) + "\n")
    adb("push", local, "/data/local/tmp/seed_sms.sh")
    out = sh("sh /data/local/tmp/seed_sms.sh 2>&1")
    with open(os.path.join(DEBUG, "seed_sms.log"), "w") as f:
        f.write(out)
    log("seed output (head): " + out[:1500].replace("\n", " / "))
    count = sh("content query --uri content://sms/inbox --projection address:date | head -3; content query --uri content://sms/inbox --projection address | grep -c Row")
    log(f"SMS in inbox: {count}")


def demo_status_bar():
    sh("settings put global sysui_demo_allowed 1")
    for c in ["enter", "clock -e hhmm 1015", "battery -e level 100 -e plugged false",
              "network -e wifi show -e level 4", "network -e mobile show -e level 4 -e datatype none",
              "notifications -e visible false"]:
        parts = c.split(" ", 1)
        extra = f" {parts[1]}" if len(parts) > 1 else ""
        sh(f"am broadcast -a com.android.systemui.demo -e command {parts[0]}{extra}")


def onboarding():
    state = {}
    for _ in range(25):
        txt = screen_text()
        name = debug_step("onboarding")
        log(f"{name}: {txt[:300]}")
        if re.search(r"\bHome\b", txt) and re.search(r"\bAnalytics\b", txt) and "Finish Setup" not in txt:
            log("reached home")
            return True
        root, _ = dump()
        # Name step
        field = find(r"What should we call you", root)
        if field is not None:
            tap_node(field)
            sh("input text Demo")
            sh("input keyevent 111")  # escape, hide keyboard
            time.sleep(1)
            tap(r"^Finish Setup$")
            continue
        # Manual account fallback (only if the scan found nothing)
        if find(r"Add Your Main Account", root) is not None and not state.get("manual"):
            state["manual"] = True
            with open(os.path.join(DEBUG, "logcat_scan.txt"), "w") as f:
                f.write(adb("logcat", "-d", "-v", "time", timeout=60))
            for label, value in [(r"^Bank Name", "Nabil"), (r"^Balance$", "64210"), (r"Last 4 Digits", "0001")]:
                n = find(label, root)
                if n is not None:
                    tap_node(n)
                    sh(f"input text {value}")
            sh("input keyevent 4")  # back hides the keyboard
            time.sleep(1)
            tap(r"^Continue$")
            continue
        # Account selection after the scan: pick the first account as Main
        if re.search(r"Verify Accounts", txt) and find(r"^Continue$", root) is not None and "Main" not in txt:
            acct = find(r"Laxmi|Nabil|Siddhartha|Himalayan|eSewa|Khalti", root)
            if acct is not None:
                tap_node(acct)
                continue
        for label in [r"^Get Started$", r"^Enable Tracking$", r"^Stay Informed$", r"^Allow$",
                      r"^Continue$", r"^Finish Setup$", r"^Done$", r"^OK$", r"^Got it$"]:
            n = find(label, root)
            if n is not None and n.get("enabled") != "false":
                log(f"tap {label}")
                tap_node(n)
                break
        else:
            time.sleep(3)
        time.sleep(2)
    return False


def back_home():
    for _ in range(4):
        if find(r"^Home$") is not None and find(r"^Analytics$") is not None:
            return
        sh("input keyevent 4")
        time.sleep(1.5)
    sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1")
    time.sleep(3)


def crawl():
    """Tap every clickable thing on the home screen once, capturing what opens."""
    root, _ = dump()
    seen, targets = set(), []
    for n in nodes(root):
        label = (n.get("text") or n.get("content-desc") or "").strip()
        if not label:
            # use first labelled descendant
            for c in n.iter("node"):
                label = (c.get("text") or c.get("content-desc") or "").strip()
                if label:
                    break
        if n.get("clickable") == "true" and label and label not in seen:
            seen.add(label)
            targets.append(label)
    log(f"home targets: {targets}")
    for label in targets[:30]:
        back_home()
        n = find("^" + re.escape(label) + "$")
        if n is None:
            continue
        tap_node(n)
        time.sleep(2)
        debug_step("from_home_" + label)
    back_home()


def main():
    adb("wait-for-device")
    log(adb("root"))
    time.sleep(3)
    adb("wait-for-device")
    seed_sms()
    log(adb("install", "-r", "-g", APK, timeout=300))
    for p in ["READ_SMS", "RECEIVE_SMS", "POST_NOTIFICATIONS"]:
        sh(f"pm grant {PKG} android.permission.{p}")
    demo_status_bar()
    sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1")
    time.sleep(8)
    ok = onboarding()
    log(f"onboarding ok={ok}")
    time.sleep(4)
    shot(os.path.join(FINAL, "home.png"))
    debug_step("home")
    sh("input swipe 540 1800 540 700 600")
    time.sleep(2)
    debug_step("home_scrolled")
    sh("input swipe 540 700 540 1800 600")
    time.sleep(1)
    crawl()
    if tap(r"^Analytics$"):
        time.sleep(3)
        shot(os.path.join(FINAL, "analytics.png"))
        sh("input swipe 540 1800 540 700 600")
        time.sleep(2)
        debug_step("analytics_scrolled")
    with open(os.path.join(DEBUG, "logcat_end.txt"), "w") as f:
        f.write(adb("logcat", "-d", "-v", "time", timeout=60))
    log("done")


if __name__ == "__main__":
    main()
