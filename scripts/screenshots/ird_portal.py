#!/usr/bin/env python3
"""Temporary CI check for the IRD Bill Prize portal screen (emulator only, never a phone).

Adds one cash bill to the database, fills the portal profile, taps Enroll and captures the
in-app portal (prize.ird.gov.np) so the form fill, the bill date and the Turnstile widget can be
checked in a real Android WebView. Nothing is submitted.

    python3 scripts/screenshots/ird_portal.py <apk> <out_dir>
"""
import os
import sys
import time
from datetime import datetime, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import capture as c  # noqa: E402  (reads <apk> <out_dir> from sys.argv)

DB = f"/data/data/{c.PKG}/databases/hisabsathi_database"


def scroll_to(pattern, tries=8):
    for _ in range(tries):
        if c.find(pattern) is not None:
            return c.tap(pattern, wait=2)
        c.sh("input swipe 540 1700 540 900 300")
        time.sleep(1)
    c.log(f"never found {pattern!r}")
    return False


def type_into(label, text):
    n = c.find(label)
    if n is None:
        c.log(f"no field {label!r}")
        return
    c.tap_node(n)
    c.sh("input text " + text.replace(" ", "%s"))
    time.sleep(0.5)


def main():
    c.adb("wait-for-device")
    c.log(c.adb("root"))
    time.sleep(3)
    c.adb("wait-for-device")
    try:
        c.seed_sms()  # not needed here; onboarding falls back to a manual account
    except Exception as e:  # noqa: BLE001
        c.log(f"seed_sms skipped: {e}")
    c.log(c.adb("install", "-r", "-g", c.APK, check=True, timeout=300))
    for p in ["READ_SMS", "RECEIVE_SMS", "POST_NOTIFICATIONS"]:
        c.sh(f"pm grant {c.PKG} android.permission.{p}")
    c.demo_status_bar()  # also hides "isn't responding" dialogs on slow CI emulators
    c.sh(f"monkey -p {c.PKG} -c android.intent.category.LAUNCHER 1")
    time.sleep(8)
    c.tap(r"^Wait$", wait=2)
    if not c.onboarding():
        raise RuntimeError("onboarding did not reach the home screen")

    # One cash bill, bought ten days ago, so the portal's default date (today) is wrong.
    day = (datetime.now() - timedelta(days=10)).strftime("%Y-%m-%d")
    now = datetime.now().strftime("%Y-%m-%dT%H:%M:%S")
    c.sh(f"am force-stop {c.PKG}")
    sql = ("insert into ird_bills (seller_name, seller_pan, bill_number, amount, purchase_date, payment_mode, "
           f"status, created_at, updated_at) values ('Bhatbhateni Supermarket', '601234567', 'HJ-2083/1245', "
           f"'632.8', '{day}T00:00:00', 'CASH', 'PENDING', '{now}', '{now}');")
    c.log("insert: " + c.sh(f'sqlite3 {DB} "{sql}" 2>&1'))
    c.log("bills: " + c.sh(f'sqlite3 {DB} "select * from ird_bills;" 2>&1'))
    c.log(f"bill date {day}")
    c.sh(f"monkey -p {c.PKG} -c android.intent.category.LAUNCHER 1")
    time.sleep(6)

    c.back_home()
    if not (c.tap(r"^More$|More options") and c.tap(r"^Settings$")):
        raise RuntimeError("could not open Settings")
    if not scroll_to(r"^Bill Prize$"):
        raise RuntimeError("no Bill Prize entry")
    time.sleep(2)
    c.final("ird_01_bill_prize")

    if c.tap(r"Your details for the portal"):
        type_into(r"^Full name$", "Test Person")
        type_into(r"^Mobile number$", "9800000000")
        type_into(r"^Address$", "Kathmandu-10")
        c.sh("input keyevent 4")
        time.sleep(1)
        c.tap(r"^Save$")
        time.sleep(1.5)
    c.final("ird_02_profile_saved")

    if not scroll_to(r"^Enroll$"):
        raise RuntimeError("no Enroll button")
    for i, wait in enumerate([12, 10, 15]):
        time.sleep(wait)
        c.final(f"ird_03_portal_{i}")
        c.log(f"screen[{i}]: " + c.screen_text()[:2500])
    # Scroll the portal down to the bill date and the Cloudflare check.
    for i in range(4):
        c.sh("input swipe 540 1800 540 900 400")
        time.sleep(2)
        c.final(f"ird_04_scrolled_{i}")
        c.log(f"scrolled[{i}]: " + c.screen_text()[:2500])
    time.sleep(10)
    c.final("ird_05_after_wait")
    c.log("final: " + c.screen_text()[:2500])
    with open(os.path.join(c.DEBUG, "logcat_ird.txt"), "w") as f:
        f.write(c.adb("logcat", "-d", "-v", "time", timeout=60))
    c.log("done")


if __name__ == "__main__":
    main()
