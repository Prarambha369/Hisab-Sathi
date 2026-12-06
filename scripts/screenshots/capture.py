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
    r = subprocess.run(["adb", *args], capture_output=capture, text=True, timeout=timeout,
                       encoding="utf-8", errors="replace")
    if check and r.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)} failed: {r.stderr}")
    return (r.stdout or "").strip()


def sh(cmd, **kw):
    return adb("shell", cmd, **kw)


def log(msg):
    print(f"[capture] {msg}", flush=True)


def shot(path):
    for _ in range(3):
        with open(path, "wb") as f:
            if subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f).returncode == 0:
                return
        time.sleep(3)
        adb("wait-for-device", timeout=60)


def db_report(tag):
    db = f"/data/data/{PKG}/databases/hisabsathi_database"
    sql = ("select 'transactions', count(*) from transactions; "
           "select 'balances', count(*) from account_balances; "
           "select 'unrecognized', count(*) from unrecognized_sms; "
           "select * from transactions limit 3; select * from account_balances limit 3;")
    out = sh(f'sqlite3 -header {db} "{sql}" 2>&1')
    log(f"db[{tag}]: " + out.replace("\n", " // ")[:3000])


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
    """Write the demo SMS straight into the emulator's telephony database (needs root).

    The SMS content provider silently drops inserts from anything but the default SMS
    app, so `content insert` cannot be used.
    """
    sh("setenforce 0")  # let the root sqlite3 CLI share the provider's WAL index
    candidates = ["/data/user_de/0/com.android.providers.telephony/databases/mmssms.db",
                  "/data/data/com.android.providers.telephony/databases/mmssms.db"]
    # Deliver one SMS through the emulator modem: the database it lands in is the live one,
    # and its row shows the column values the provider expects (sub_id: rows for other
    # subscriptions are hidden).
    adb("emu", "sms", "send", "5550100", "Hisab Sathi demo setup message")
    db, sub_id = candidates[0], "1"
    for _ in range(60):
        time.sleep(1)
        found = False
        for c in candidates:
            probe = sh(f"sqlite3 {c} \"select sub_id from sms where address like '%5550100' limit 1\" 2>&1")
            if probe.strip().lstrip("-").isdigit():
                db, sub_id, found = c, probe.strip(), True
                break
        if found:
            break
    else:
        raise RuntimeError("probe SMS never reached the telephony database")
    log(f"live db: {db}")
    log(f"probe row: {sh(f'sqlite3 -header {db} ' + chr(34) + 'select * from sms limit 1' + chr(34) + ' 2>&1')}")
    log(f"using sub_id={sub_id}")
    # Google Messages (the default SMS app) reconciles the inbox with its own database
    # and drops rows it did not write, so switch it off before seeding.
    log("disable messaging: " + sh("pm disable-user --user 0 com.google.android.apps.messaging 2>&1; am force-stop com.google.android.apps.messaging"))
    sh(f"sqlite3 {db} \"delete from sms where address like '%5550100'\"")
    # Give every sender a real conversation thread: the provider purges SMS rows whose
    # thread_id points nowhere.
    threads = {}
    for sender in sorted({m[0] for m in DEMO_SMS}):
        out = sh(f"content query --uri 'content://mms-sms/threadID?recipient={sender}' 2>&1")
        m = re.search(r"_id=(\d+)", out)
        threads[sender] = m.group(1) if m else "NULL"
    log(f"threads: {threads}")
    now = datetime.now()
    rows = []
    for sender, days_ago, hour, body in DEMO_SMS:
        when = (now - timedelta(days=days_ago)).replace(hour=hour, minute=(days_ago * 7) % 60, second=12)
        text = body.format(date=when.strftime("%d/%m/%Y"), dt=when.strftime("%d/%m/%Y %H:%M:%S"))
        ms = int(when.timestamp() * 1000)
        q = lambda v: "'" + v.replace("'", "''") + "'"
        rows.append("INSERT INTO sms (thread_id, address, date, date_sent, read, seen, status, type, sub_id, body) "
                    f"VALUES ({threads[sender]}, {q(sender)}, {ms}, {ms}, 1, 1, -1, 1, {sub_id}, {q(text)});")
    local = os.path.join(DEBUG, "seed_sms.sql")
    with open(local, "w") as f:
        f.write("BEGIN;\n" + "\n".join(rows) + "\nCOMMIT;\n")
    log(f"sqlite3: {sh('which sqlite3')}  db: {db}")
    adb("push", local, "/data/local/tmp/seed_sms.sql")
    # Stop the phone process (which hosts the SMS provider) while writing, so it cannot
    # overwrite the new rows from its own WAL state; it restarts on its own.
    sh("kill $(pidof com.android.phone) 2>/dev/null")
    time.sleep(1)
    log("seed: " + sh(f"sqlite3 {db} < /data/local/tmp/seed_sms.sql 2>&1; "
                      f"sqlite3 {db} 'pragma wal_checkpoint(TRUNCATE); select count(*) from sms' 2>&1"))
    time.sleep(8)
    count = sh("content query --uri content://sms/inbox --projection address:sub_id 2>&1 | head -3")
    log(f"SMS in inbox via provider: {count}")


def demo_status_bar():
    # Slow CI emulators often show "Pixel Launcher isn't responding"; hide such dialogs.
    sh("settings put global hide_error_dialogs 1")
    sh("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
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
            sh("input keyevent 123")  # move to end, then clear the prefilled name
            for _ in range(12):
                sh("input keyevent 67")
            sh("input text Aarati")  # made-up demo name
            sh("input keyevent 4")  # back hides the keyboard
            time.sleep(1)
            tap(r"^Finish Setup$")
            continue
        if find(r"Ready to Sync", root) is not None and not state.get("counted"):
            state["counted"] = True
            log("provider rows before scan: " + sh("content query --uri content://sms/inbox --projection address:thread_id | head -30 | tr '\\n' ' '"))
        # Manual account fallback (only if the scan found nothing)
        if find(r"Add Your Main Account", root) is not None and not state.get("manual"):
            state["manual"] = True
            db_report("no-accounts")
            log("provider rows now: " + sh("content query --uri content://sms/inbox --projection address | grep -c Row"))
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
    for _ in range(6):
        root, _ = dump()
        if find(r"Good (morning|afternoon|evening|night)", root) is not None:
            return
        tab = find(r"^Home$", root)
        if tab is not None:
            tap_node(tab)
            time.sleep(1.5)
            continue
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


def final(name):
    time.sleep(2.5)
    shot(os.path.join(FINAL, name + ".png"))
    debug_step(name)
    log(f"final {name}: {screen_text()[:200]}")


def sync_sms():
    """Run the app's own SMS sync (More > Sync SMS) so demo transactions are imported."""
    back_home()
    if tap(r"^More$|More options"):
        if tap(r"^Sync SMS$"):
            for _ in range(30):
                time.sleep(3)
                if find(r"^Sync SMS$") is None and find(r"Syncing|Scanning") is None:
                    break
    back_home()
    time.sleep(5)
    db_report("after-sync")


def main():
    adb("wait-for-device")
    log(adb("root"))
    time.sleep(3)
    adb("wait-for-device")
    seed_sms()
    log(adb("install", "-r", "-g", APK, check=True, timeout=300))
    for p in ["READ_SMS", "RECEIVE_SMS", "POST_NOTIFICATIONS"]:
        sh(f"pm grant {PKG} android.permission.{p}")
    demo_status_bar()
    sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1")
    time.sleep(8)
    ok = onboarding()
    if not ok:
        raise RuntimeError("onboarding did not reach the home screen; see out/debug")
    log(f"onboarding ok={ok}")
    db_report("after-onboarding")
    sync_sms()

    # GIF source: home, analytics (current fiscal year), categories, transactions.
    # Tap-driven: swipes on the home screen land on cards and open them.
    back_home()
    sh("screenrecord --size 720x1600 --bit-rate 6000000 --time-limit 30 /sdcard/demo.mp4 >/dev/null 2>&1 &")
    time.sleep(2.5)
    tap(r"^Analytics$", wait=4)
    tap(r"^Current FY$", wait=4); time.sleep(2.5)
    sh("input swipe 540 1950 540 600 300"); time.sleep(1)
    sh("input swipe 540 1950 540 1100 300"); time.sleep(2.5)
    tap(r"^Home$", wait=4); time.sleep(1.5)
    tap(r"^View All$", wait=4)
    tap(r"^All Time$", wait=4); time.sleep(3)
    sh("pkill -INT screenrecord"); time.sleep(3)  # finish the file before pulling it
    adb("pull", "/sdcard/demo.mp4", os.path.join(FINAL, "demo.mp4"), timeout=120)

    back_home()
    final("01_home")
    sh("input swipe 540 1950 540 750 350")
    final("02_home_recent")
    back_home()
    if tap(r"^View All$"):
        tap(r"^All Time$", wait=4)
        final("03_transactions")
    back_home()
    if tap(r"^Analytics$"):
        tap(r"^Current FY$", wait=4)
        final("04_analytics")
        sh("input swipe 540 1950 540 600 300"); time.sleep(1)
        sh("input swipe 540 1950 540 1100 300")
        final("05_analytics_categories")
    back_home()
    if tap(r"^More$|More options") and tap(r"^Settings$"):
        final("06_settings")
        if tap(r"^Accounts$"):
            final("07_accounts")
            sh("input keyevent 4"); time.sleep(1.5)
        if tap(r"^Data Privacy$"):
            final("08_data_privacy")
            sh("input keyevent 4"); time.sleep(1.5)
    back_home()
    if tap(r"View details"):
        final("09_account_detail")
    with open(os.path.join(DEBUG, "logcat_end.txt"), "w") as f:
        f.write(adb("logcat", "-d", "-v", "time", timeout=60))
    log("done")


if __name__ == "__main__":
    main()
