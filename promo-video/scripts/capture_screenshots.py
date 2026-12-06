#!/usr/bin/env python3
"""Automated Android 15 emulator screenshot + live clip capture for Songshi v1.7.12."""

from __future__ import annotations

import json
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone
from pathlib import Path
from xml.sax.saxutils import escape

ADB = "/Users/jinsz/.local/share/focus-garden-dev/sdk/platform-tools/adb"
SERIAL = "emulator-5554"
PKG = "com.focusgarden.app"
ACTIVITY = "com.focusgarden.app/.MainActivity"
PREFS_PATH = "/data/data/com.focusgarden.app/shared_prefs/focus_garden.xml"
BACKUP_PATH = Path("/tmp/focus_garden_backup.xml")

ROOT_DIR = Path(__file__).resolve().parent.parent / "public"
OUT_DIR = ROOT_DIR / "screenshots"
CLIPS_DIR = ROOT_DIR / "clips"

MINUTE = 60_000
HOUR = 60 * MINUTE
DAY = 24 * HOUR

ALL_GUIDES = [
    "disclaimer",
    "perm_setup",
    "home",
    "redeem",
    "abstinence",
    "insights",
    "rules",
    "shop",
]

ALL_OWNED_SHOP_ITEMS = [
    "app_theme_sage",
    "app_theme_blue",
    "app_theme_sakura",
    "app_theme_journal",
    "app_theme_aurora",
    "app_theme_study",
    "default",
    "piggy_sakura",
    "piggy_jade",
    "piggy_crystal",
    "piggy_gold",
    "piggy_starry",
    "piggy_obsidian",
    "vault_mug",
    "vault_boba_cup",
    "vault_wish_jar",
    "vault_lucky_cat",
    "vault_bonsai",
    "vault_moon_phase",
    "fx_starlight",
    "fx_sakura",
    "fx_aurora",
]

BUILTIN_BLOCK_IDS = [
    "builtin_full_1",
    "builtin_full_2",
    "builtin_full_3",
    "builtin_full_4",
    "builtin_square_1",
    "builtin_square_2",
    "builtin_square_3",
    "builtin_square_4",
    "builtin_square_5",
]


def adb(*args: str, check: bool = True) -> str:
    cmd = [ADB, "-s", SERIAL, *args]
    res = subprocess.run(cmd, text=True, capture_output=True)
    if check and res.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)} failed: {res.stderr.strip()}")
    return res.stdout.strip()


def shell(cmd: str, check: bool = True) -> str:
    return adb("shell", cmd, check=check)


def get_app_uid_gid() -> tuple[str, str]:
    line = shell("stat -c '%U %G' /data/data/com.focusgarden.app/shared_prefs")
    parts = line.split()
    return parts[0], parts[1]


def get_emulator_now() -> tuple[int, datetime]:
    sec = int(shell("date +%s"))
    now_ms = sec * 1000
    tz = timezone(timedelta(hours=8))
    dt = datetime.fromtimestamp(sec, tz=tz)
    return now_ms, dt


def logic_date_of(dt: datetime) -> datetime.date:
    return (dt - timedelta(hours=4)).date()


def ts_at(day_date, hour: int, minute: int, tz) -> int:
    return int(datetime(day_date.year, day_date.month, day_date.day, hour, minute, tzinfo=tz).timestamp() * 1000)


def build_base_state(
    now_ms: int,
    dt: datetime,
    *,
    color_theme: int = 1,
    theme_mode: int = 1,
    piggy_skin: str = "default",
    redeem_effect: str = "fx_aurora",
    rate_mode: str = "MODERATE",
    previous_mode: str = "MODERATE",
    bedtime: bool = False,
    sleep_start: int = 22 * 60,
    sleep_end: int = 7 * 60,
    lay_flat_aura: bool = True,
    credit_min: int = 45,
    vault_min: int = 85,
    enabled_blocks: list[str] | None = None,
    phase_end_ms: int = 0,
    phase_duration_ms: int = 0,
    sober_until_ms: int = 0,
    sober_started_ms: int = 0,
) -> dict:
    today = logic_date_of(dt)
    today_str = today.isoformat()
    cal_today = dt.date()
    tz = dt.tzinfo

    days = {}
    sample_series = [
        (6, 55, 25, 35, 22, 38, 22, 5400),
        (5, 75, 30, 20, 28, 42, 28, 7200),
        (4, 40, 20, 15, 18, 25, 18, 4600),
        (3, 90, 35, 30, 34, 52, 34, 8300),
        (2, 65, 25, 25, 26, 40, 26, 6100),
        (1, 80, 45, 35, 30, 55, 30, 7900),
        (0, 60, 45, 25, 20, 48, 20, 6420),
    ]
    for offset, f_min, o_min, l_min, lim_min, earn_min, sp_min, steps in sample_series:
        d = (today - timedelta(days=offset)).isoformat()
        events = []
        if offset == 0:
            events = [
                {
                    "time": now_ms - 180 * MINUTE,
                    "type": "SIGN_IN",
                    "title": "每日签到",
                    "detail": "领取 5 分钟可用时长",
                    "delta": 5 * MINUTE,
                },
                {
                    "time": now_ms - 120 * MINUTE,
                    "type": "FOCUS",
                    "title": "专注完成",
                    "detail": "倒计时 60 分钟 · 学习",
                    "delta": 20 * MINUTE,
                },
                {
                    "time": now_ms - 75 * MINUTE,
                    "type": "STEPS",
                    "title": "步数兑换",
                    "detail": "2000 步兑换自由时间",
                    "delta": 5 * MINUTE,
                },
                {
                    "time": now_ms - 30 * MINUTE,
                    "type": "LIMIT",
                    "title": "使用受限应用",
                    "detail": "浏览图库消耗 20 分钟",
                    "delta": -20 * MINUTE,
                },
            ]
        days[d] = {
            "learning": l_min * MINUTE,
            "limited": lim_min * MINUTE,
            "focus": f_min * MINUTE,
            "offline": o_min * MINUTE,
            "signedIn": True,
            "disciplineCategoryMs": {
                "STUDY": int((f_min * 0.55 + o_min * 0.4) * MINUTE),
                "WORK": int((f_min * 0.30 + o_min * 0.35) * MINUTE),
                "VOCABULARY": int((f_min * 0.15 + o_min * 0.25) * MINUTE),
            },
            "earned": earn_min * MINUTE,
            "spent": sp_min * MINUTE,
            "checkIns": 1,
            "learningEarned": (l_min // 3) * MINUTE,
            "focusEarned": (f_min // 3) * MINUTE,
            "offlineEarned": (o_min // 3) * MINUTE if offset > 0 else 0,
            "todoEarned": 5 * MINUTE if offset in (1, 3, 5) else 0,
            "habitEarned": 10 * MINUTE if offset in (2, 5) else 0,
            "wakeEarned": 20 * MINUTE if offset > 0 else 0,
            "areaEarned": 15 * MINUTE if offset in (1, 3) else 0,
            "steps": steps,
            "stepsClaimed": 2000 if offset == 0 else (steps // 2000) * 2000,
            "stepsEarned": (5 if offset == 0 else (steps // 2000) * 5) * MINUTE,
            "rewardSpent": 0,
            "configSpent": 0,
            "usage": {"com.android.gallery3d": lim_min * MINUTE},
            "events": events,
        }

    early_wake = []
    for offset in range(5, 0, -1):
        d = cal_today - timedelta(days=offset)
        t_ms = ts_at(d, 7, 0, tz)
        early_wake.append({
            "day": d.isoformat(),
            "zone": "Asia/Shanghai",
            "target": 7 * 60,
            "margin": 15,
            "task": "WALK",
            "qrDigest": "",
            "checkedInAt": t_ms + 2 * MINUTE,
            "completedAt": t_ms + 7 * MINUTE,
            "frozen": False,
            "claimed": True,
            "openingReminderSent": True,
            "reminderSent": True,
            "steps": 40,
            "stepBoot": -1,
            "stepTimestamp": 0,
            "stepCounter": -1.0,
        })

    today_t_ms = ts_at(cal_today, 7, 0, tz)
    early_wake.append({
        "day": cal_today.isoformat(),
        "zone": "Asia/Shanghai",
        "target": 7 * 60,
        "margin": 15,
        "task": "WALK",
        "qrDigest": "",
        "checkedInAt": today_t_ms + 3 * MINUTE,
        "completedAt": today_t_ms + 8 * MINUTE,
        "frozen": False,
        "claimed": False,
        "openingReminderSent": True,
        "reminderSent": True,
        "steps": 40,
        "stepBoot": -1,
        "stepTimestamp": 0,
        "stepCounter": -1.0,
    })
    tomorrow = cal_today + timedelta(days=1)
    early_wake.append({
        "day": tomorrow.isoformat(),
        "zone": "Asia/Shanghai",
        "target": 7 * 60,
        "margin": 15,
        "task": "WALK",
        "qrDigest": "",
        "checkedInAt": 0,
        "completedAt": 0,
        "frozen": False,
        "claimed": False,
        "openingReminderSent": False,
        "reminderSent": False,
        "steps": 0,
        "stepBoot": -1,
        "stepTimestamp": 0,
        "stepCounter": -1.0,
    })

    # Natural daytime timestamps for Area Check-In
    area_check_in = {
        "points": [
            {
                "id": "pt_library",
                "name": "图书馆三楼自习区",
                "lat": 31.2304,
                "lon": 121.4737,
                "accuracy": 8.0,
                "radius": 80,
            },
            {
                "id": "pt_studio",
                "name": "校园体育馆",
                "lat": 31.2354,
                "lon": 121.4810,
                "accuracy": 10.0,
                "radius": 100,
            },
        ],
        "arrivals": [
            {"point": "pt_studio", "name": "校园体育馆", "at": ts_at(cal_today - timedelta(days=2), 18, 30, tz)},
            {"point": "pt_library", "name": "图书馆三楼自习区", "at": ts_at(cal_today - timedelta(days=1), 14, 20, tz)},
            {"point": "pt_library", "name": "图书馆三楼自习区", "at": ts_at(cal_today, 9, 15, tz)},
        ],
        "rewards": {
            (today - timedelta(days=2)).isoformat(): "CLAIMED",
            (today - timedelta(days=1)).isoformat(): "CLAIMED",
            today_str: "PENDING",
        },
    }

    abs1_start = now_ms - (14 * DAY + 6 * HOUR + 28 * MINUTE)
    abs2_start = now_ms - (9 * DAY + 3 * HOUR + 12 * MINUTE)
    relapse_day = (cal_today - timedelta(days=16)).isoformat()
    abstinences = {
        "abs_short_video": {
            "name": "告别深夜刷短视频",
            "startedMs": abs1_start,
            "targetHours": 360,
            "extraTargetMinutes": 0,
            "customReward": "",
            "rewardMinutes": 20,
            "completedCount": 3,
            "relapseCount": 1,
            "longestMs": 14 * DAY + 6 * HOUR + 28 * MINUTE,
            "rewardClaimed": False,
            "reason": "把深夜的无意识滑动，留给好梦和清晨。",
            "dailySavingYuan": 0.0,
            "iconIndex": 1,
            "createdMs": now_ms - 32 * DAY,
            "rewardGuardUntilMs": 0,
            "totalEarnedMinutes": 45,
            "previousStartedMs": 0,
            "previousStartedForDate": "",
            "previouslyClaimedTargetHours": 168,
            "relapseDates": [relapse_day],
            "diaryNotes": {
                relapse_day: "睡前太累没忍住打开了短视频，下次 22 点直接进早睡锁机。",
                (cal_today - timedelta(days=4)).isoformat(): "晚自习回来有点焦虑，打开冷静呼吸引导后顺利克制。",
            },
            "diaryTriggers": {relapse_day: "疲惫放空"},
            "linkedPackages": ["com.android.gallery3d"],
            "runs": [
                {
                    "startedMs": now_ms - 32 * DAY,
                    "endedMs": now_ms - 25 * DAY,
                    "relapsed": False,
                    "triggerTag": "",
                    "note": "顺利完成首周阶段目标",
                },
                {
                    "startedMs": now_ms - 25 * DAY,
                    "endedMs": now_ms - 16 * DAY,
                    "relapsed": True,
                    "triggerTag": "疲惫放空",
                    "note": "熬夜赶完事后报复性刷手机",
                },
                {
                    "startedMs": now_ms - 16 * DAY,
                    "endedMs": abs1_start,
                    "relapsed": True,
                    "triggerTag": "睡前无聊",
                    "note": "把手机放到书桌充电改善很多",
                },
            ],
        },
        "abs_milktea": {
            "name": "戒晚间含糖奶茶",
            "startedMs": abs2_start,
            "targetHours": 240,
            "extraTargetMinutes": 0,
            "customReward": "",
            "rewardMinutes": 15,
            "completedCount": 2,
            "relapseCount": 0,
            "longestMs": 9 * DAY + 3 * HOUR,
            "rewardClaimed": False,
            "reason": "用白水和热茶换更轻盈的睡眠。",
            "dailySavingYuan": 18.0,
            "iconIndex": 0,
            "createdMs": now_ms - 12 * DAY,
            "rewardGuardUntilMs": 0,
            "totalEarnedMinutes": 25,
            "previousStartedMs": 0,
            "previousStartedForDate": "",
            "previouslyClaimedTargetHours": 168,
            "relapseDates": [],
            "diaryNotes": {},
            "diaryTriggers": {},
            "linkedPackages": [],
            "runs": [],
        },
    }

    todos = {
        "todo_1": {
            "title": "整理本周专业课笔记",
            "reward": 10,
            "done": True,
            "claimed": False,
            "createdDate": today_str,
            "scheduledDate": today_str,
            "doneDate": today_str,
            "createdMs": now_ms - 2 * HOUR,
        },
        "todo_2": {
            "title": "完成 30 分钟英语听力精听",
            "reward": 10,
            "done": False,
            "claimed": False,
            "createdDate": today_str,
            "scheduledDate": today_str,
            "doneDate": "",
            "createdMs": now_ms - 1 * HOUR,
        },
    }

    rewards = {
        "rw_coffee": {
            "title": "来一杯冰燕麦拿铁",
            "subtitle": "奖励今天高强度专注的自己",
            "costMinutes": 30,
            "iconIndex": 4,
            "colorIndex": 0,
            "repeatable": True,
            "redeemedCount": 2,
            "lastRedeemedMs": now_ms - 2 * DAY,
        },
        "rw_anime": {
            "title": "无负担看一集喜欢的番剧",
            "subtitle": "配一碟小零食安心放松",
            "costMinutes": 45,
            "iconIndex": 1,
            "colorIndex": 1,
            "repeatable": True,
            "redeemedCount": 1,
            "lastRedeemedMs": now_ms - 4 * DAY,
        },
        "rw_walk": {
            "title": "去江边散步晒晒晚风",
            "subtitle": "放下屏幕，看半小时日落",
            "costMinutes": 25,
            "iconIndex": 6,
            "colorIndex": 2,
            "repeatable": True,
            "redeemedCount": 0,
            "lastRedeemedMs": 0,
        },
        "rw_hotpot": {
            "title": "周末约朋友吃一顿热火锅",
            "subtitle": "本周累计达标的特别庆功",
            "costMinutes": 90,
            "iconIndex": 2,
            "colorIndex": 4,
            "repeatable": False,
            "redeemedCount": 0,
            "lastRedeemedMs": 0,
        },
    }

    heartbeats = [now_ms - i * 15 * MINUTE for i in range(36, 0, -1)]
    disciplined_days = [
        (today - timedelta(days=3)).isoformat(),
        (today - timedelta(days=2)).isoformat(),
        (today - timedelta(days=1)).isoformat(),
    ]
    early_sleep_days = [
        (today - timedelta(days=4)).isoformat(),
        (today - timedelta(days=3)).isoformat(),
        (today - timedelta(days=2)).isoformat(),
        (today - timedelta(days=1)).isoformat(),
    ]

    # Sleep target end at tomorrow 07:00
    sleep_target_end = ts_at(cal_today + timedelta(days=1), sleep_end // 60, sleep_end % 60, tz) if bedtime else 0

    return {
        "credit": credit_min * MINUTE,
        "creditRemainder": 0,
        "vaultMs": vault_min * MINUTE,
        "vaultStepMinutes": 15,
        "vaultExpansionCount": 7,
        "streakProtectCards": 2,
        "vaultExpandCards": 0,
        "indulgentPaidMinutes": 720,
        "ownedShopItems": ALL_OWNED_SHOP_ITEMS,
        "shopItemPaidMinutes": {},
        "equippedPiggySkin": piggy_skin,
        "equippedRedeemEffect": redeem_effect,
        "rateMode": rate_mode,
        "previousMode": previous_mode,
        "modeSwitchDate": "",
        "indulgentActiveDate": today_str if rate_mode == "INDULGENT" else "",
        "layFlatActiveDate": today_str if rate_mode == "LAY_FLAT" else "",
        "indulgentPasses": 2,
        "pendingIndulgentRewards": 1,
        "layFlatCards": 1,
        "disciplinedProgress": 3,
        "totalDisciplineSessions": 46,
        "disciplinedDays": disciplined_days,
        "lastResetDate": today_str,
        "learningPercent": 33,
        "focusPercent": 33,
        "offlinePercent": 33,
        "bedtime": bedtime,
        "earlyWake": early_wake,
        "areaCheckIn": area_check_in,
        "earlySleepWakeDates": early_sleep_days,
        "sleepStart": sleep_start,
        "pendingLearningMs": 0,
        "sleepEnd": sleep_end,
        "acknowledgedSleepProtectionEnd": now_ms + 12 * HOUR,
        "sleepTargetEndMs": sleep_target_end,
        "sleepLockBypassEndMs": 0,
        "bedtimeSuspendedOn": "",
        "globalAllowlist": [],
        "earlySleepPendingClaimDate": today_str,
        "earlySleepRewardMinutes": 15,
        "todoDailyCapMinutes": 30,
        "habitDailyCapMinutes": 25,
        "stepDailyCapMinutes": 30,
        "themeMode": theme_mode,
        "colorTheme": color_theme,
        "freeConfigUsedKeys": [],
        "presetWork": 25,
        "pomodoroWork": 25,
        "pomodoroRest": 5,
        "pomodoroRounds": 4,
        "phaseEnd": phase_end_ms,
        "phaseRewardCursor": 0,
        "phaseDuration": phase_duration_ms,
        "phaseEligibleMs": 0,
        "pausedRemaining": 0,
        "workMinutes": 25 if phase_end_ms else 0,
        "restMinutes": 5 if phase_end_ms else 0,
        "roundsLeft": 1 if phase_end_ms else 0,
        "inBreak": False,
        "countdownCategory": "STUDY",
        "offlineStartMs": 0,
        "offlineSessionStarted": 0,
        "offlineAccumulatedMs": 0,
        "offlineEligibleAccumulatedMs": 0,
        "offlineUnredeemedMs": 45 * MINUTE,
        "stopwatchCategory": "STUDY",
        "customDisciplineCategories": {},
        "archivedDisciplineCategories": [],
        "soberUntil": sober_until_ms,
        "soberStarted": sober_started_ms,
        "soberSessionStarted": sober_started_ms,
        "soberPausedMs": 0,
        "soberVaultPaid": 0,
        "soberPaidOn": "",
        "soberPackage": "com.android.calendar",
        "soberApp": "日历、时钟",
        "soberApps": {"com.android.calendar": "日历", "com.android.deskclock": "时钟"},
        "soberWindows": [],
        "stepsPerReward": 2000,
        "stepRewardMinutes": 5,
        "stepBaselineDate": today_str,
        "stepLastCounter": -1.0,
        "firstSeenMs": now_ms - 32 * DAY,
        "floatingBall": False,
        "excludeFromRecents": False,
        "guardSettingsDuringFocus": False,
        "hapticFeedback": True,
        "vaultCardCollapsed": False,
        "rewardsSeeded": True,
        "freeLearningSlotUsed": True,
        "freeHabitSlotUsed": True,
        "timeAwarenessBar": False,
        "layFlatAuraEffect": lay_flat_aura,
        "themeAtmosphereMotion": True,
        "builtInBlockCatalogVersion": 1,
        "blockAppearances": [],
        "enabledBlockAppearances": enabled_blocks if enabled_blocks is not None else BUILTIN_BLOCK_IDS,
        "lastBlockAppearance": "",
        "lastBedtimeBlockAppearance": "",
        "focusTimerBackgroundId": "builtin_full_1",
        "purposeTimerBackgroundId": "builtin_full_1",
        "sleepLockBackgroundId": "sleep_bg_aurora",
        "earlySleepDays": early_sleep_days,
        "earlySleepFailed": [],
        "heartbeats": heartbeats,
        "hiddenCards": [],
        "expandedRedeemCards": ["apps", "discipline"],
        "completedGuides": ALL_GUIDES,
        "rules": {
            "com.android.gallery3d": {"label": "图库", "category": "LIMITED"},
            "com.android.messaging": {"label": "信息", "category": "LIMITED"},
            "com.android.deskclock": {"label": "时钟", "category": "LEARNING"},
        },
        "habits": {},
        "abstinences": abstinences,
        "todos": todos,
        "rewards": rewards,
        "wishVouchers": [
            {
                "id": "v_1",
                "rewardId": "rw_coffee",
                "title": "来一杯冰燕麦拿铁",
                "subtitle": "奖励今天高强度专注的自己",
                "costMinutes": 30,
                "iconIndex": 4,
                "colorIndex": 0,
                "issuedMs": now_ms - 2 * DAY,
                "used": False,
                "usedMs": 0,
            }
        ],
        "days": days,
    }


def push_state_and_launch(state: dict, uid: str, gid: str, now_ms: int, wait_sec: float = 2.0) -> None:
    shell(f"am force-stop {PKG}")
    time.sleep(0.3)
    state_json = json.dumps(state, ensure_ascii=False, separators=(",", ":"))
    xml_text = (
        "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n"
        "<map>\n"
        f'    <long name="state_saved_at" value="{now_ms}" />\n'
        f'    <string name="state">{escape(state_json)}</string>\n'
        "</map>\n"
    )
    local_tmp = Path("/tmp/fg_promo_prefs.xml")
    local_tmp.write_text(xml_text, encoding="utf-8")
    adb("push", str(local_tmp), PREFS_PATH)
    shell(f"chown {uid}:{gid} {PREFS_PATH} && chmod 660 {PREFS_PATH}")
    # Note: am force-stop clears enabled_accessibility_services on Android; re-enable right before launch
    shell(f"settings put secure enabled_accessibility_services {PKG}/com.focusgarden.app.FocusService")
    shell("settings put secure accessibility_enabled 1")
    time.sleep(0.4)
    shell(f"am start -W -n {ACTIVITY}")
    time.sleep(wait_sec)


def dump_ui() -> list[ET.Element]:
    shell("uiautomator dump /sdcard/promo-ui.xml")
    xml_data = adb("exec-out", "cat", "/sdcard/promo-ui.xml")
    root = ET.fromstring(xml_data)
    return list(root.iter("node"))


def find_node(nodes: list[ET.Element], query: str, *, by: str = "text", partial: bool = False) -> ET.Element | None:
    for node in nodes:
        val = node.get(by, "") or ""
        if (query in val) if partial else (val == query):
            return node
    return None


def node_center(node: ET.Element) -> tuple[int, int]:
    nums = [int(x) for x in re.findall(r"\d+", node.get("bounds", ""))]
    if len(nums) != 4:
        raise RuntimeError(f"Invalid bounds: {node.get('bounds')}")
    return (nums[0] + nums[2]) // 2, (nums[1] + nums[3]) // 2


def tap_node(node: ET.Element, delay: float = 0.8) -> None:
    x, y = node_center(node)
    shell(f"input tap {x} {y}")
    time.sleep(delay)


def tap_text(query: str, *, by: str = "text", partial: bool = False, delay: float = 0.9, required: bool = True) -> bool:
    nodes = dump_ui()
    node = find_node(nodes, query, by=by, partial=partial)
    if node is None:
        if required:
            avail = [(n.get("text", ""), n.get("content-desc", "")) for n in nodes if n.get("text") or n.get("content-desc")]
            raise RuntimeError(f"Could not find {by}={query!r}. Available: {avail[:40]}")
        return False
    tap_node(node, delay=delay)
    return True


def scroll_and_tap(query: str, *, by: str = "text", partial: bool = False, delay: float = 1.0, max_swipes: int = 5) -> None:
    for _ in range(max_swipes + 1):
        if tap_text(query, by=by, partial=partial, delay=delay, required=False):
            return
        shell("input swipe 540 1800 540 850 400")
        time.sleep(0.6)
    tap_text(query, by=by, partial=partial, delay=delay, required=True)


def screencap(filename: str) -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    out_file = OUT_DIR / filename
    with out_file.open("wb") as f:
        subprocess.run([ADB, "-s", SERIAL, "exec-out", "screencap", "-p"], stdout=f, check=True)
    print(f"Captured {out_file.name} ({out_file.stat().st_size} bytes)")


def record_clip(filename: str, duration_sec: int, pre_tap: tuple[int, int] | None = None, tap_delay: float = 0.7) -> None:
    CLIPS_DIR.mkdir(parents=True, exist_ok=True)
    remote = "/sdcard/promo_clip.mp4"
    raw_local = Path(f"/tmp/{filename}")
    final_local = CLIPS_DIR / filename
    shell(f"rm -f {remote}", check=False)

    proc = subprocess.Popen(
        [ADB, "-s", SERIAL, "shell", "screenrecord", "--bit-rate", "12000000", "--time-limit", str(duration_sec), remote],
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
    )
    if pre_tap is not None:
        time.sleep(tap_delay)
        shell(f"input tap {pre_tap[0]} {pre_tap[1]}")
    proc.wait(timeout=duration_sec + 15)
    adb("pull", remote, str(raw_local))
    shell(f"rm -f {remote}", check=False)

    subprocess.run(
        [
            "ffmpeg", "-y", "-v", "error",
            "-i", str(raw_local),
            "-vf", "fps=30,scale=1080:2340:flags=lanczos",
            "-an", "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "16",
            str(final_local),
        ],
        check=True,
    )
    raw_local.unlink(missing_ok=True)
    print(f"Recorded clip {final_local.name} ({final_local.stat().st_size} bytes)")


def enter_demo_mode() -> None:
    shell("settings put global sysui_demo_allowed 1")
    shell("am broadcast -a com.android.systemui.demo -e command enter")
    shell("am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0941")
    shell("am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false")
    shell("am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 -e mobile show -e datatype none -e level 4")
    shell("am broadcast -a com.android.systemui.demo -e command notifications -e visible false")
    time.sleep(0.5)


def exit_demo_mode() -> None:
    shell("am broadcast -a com.android.systemui.demo -e command exit", check=False)


def enable_accessibility_temp() -> tuple[str, str]:
    prev_services = shell("settings get secure enabled_accessibility_services", check=False)
    prev_enabled = shell("settings get secure accessibility_enabled", check=False)
    shell(f"settings put secure enabled_accessibility_services {PKG}/com.focusgarden.app.FocusService")
    shell("settings put secure accessibility_enabled 1")
    time.sleep(1.0)
    return prev_services, prev_enabled


def restore_accessibility(prev_services: str, prev_enabled: str) -> None:
    if prev_services in ("", "null"):
        shell("settings delete secure enabled_accessibility_services", check=False)
    else:
        shell(f"settings put secure enabled_accessibility_services {prev_services}", check=False)
    if prev_enabled in ("", "null"):
        shell("settings put secure accessibility_enabled 0", check=False)
    else:
        shell(f"settings put secure accessibility_enabled {prev_enabled}", check=False)


def restore_backup(uid: str, gid: str) -> None:
    shell(f"am force-stop {PKG}", check=False)
    if BACKUP_PATH.exists():
        adb("push", str(BACKUP_PATH), PREFS_PATH)
        shell(f"chown {uid}:{gid} {PREFS_PATH} && chmod 660 {PREFS_PATH}")
        shell(f"am start -W -n {ACTIVITY}", check=False)
        print("Restored original focus_garden.xml backup.")


def main() -> int:
    only = set(sys.argv[1:])
    def want(name: str) -> bool:
        return not only or name in only

    adb("root")
    adb("wait-for-device")
    uid, gid = get_app_uid_gid()
    now_ms, dt = get_emulator_now()
    print(f"Emulator time: {dt.isoformat()}, app uid={uid}, gid={gid}")

    enter_demo_mode()
    prev_svc, prev_acc = enable_accessibility_temp()
    try:
        # 1. Sage Home (no yellow perm card!) + TimeShop
        if want("01_home_sage.png") or want("06_shop_shelf.png") or want("07_shop_craft.png"):
            st = build_base_state(now_ms, dt, color_theme=1, theme_mode=1, piggy_skin="default")
            push_state_and_launch(st, uid, gid, now_ms, wait_sec=2.3)
            if want("01_home_sage.png"):
                screencap("01_home_sage.png")
            if want("06_shop_shelf.png") or want("07_shop_craft.png"):
                tap_text("时间商店", by="content-desc", delay=1.8)
                if want("06_shop_shelf.png"):
                    screencap("06_shop_shelf.png")
                if want("07_shop_craft.png"):
                    shell("input swipe 540 1850 540 520 500")
                    time.sleep(0.8)
                    shell("input swipe 540 1650 540 650 500")
                    time.sleep(0.9)
                    screencap("07_shop_craft.png")

        # 2. Blue Home + Redeem + Live Redeem Claim Clip + Todos/Steps + EarlyWake + Area + Abstain + Insights
        if any(want(n) for n in [
            "02_home_blue.png", "03_redeem_light.png", "redeem_claim.mp4",
            "21_redeem_todos_steps.png", "04_early_wake.png", "05_area_checkin.png",
            "10_abstain_home.png", "11_abstain_detail.png", "13_insights.png"
        ]):
            st = build_base_state(now_ms, dt, color_theme=0, theme_mode=1, piggy_skin="piggy_crystal")
            push_state_and_launch(st, uid, gid, now_ms, wait_sec=2.3)
            if want("02_home_blue.png"):
                screencap("02_home_blue.png")

            if any(want(n) for n in ["03_redeem_light.png", "04_early_wake.png", "05_area_checkin.png", "21_redeem_todos_steps.png"]):
                tap_text("兑换", delay=1.2)
                if want("03_redeem_light.png"):
                    screencap("03_redeem_light.png")

                if want("04_early_wake.png") or want("05_area_checkin.png") or want("21_redeem_todos_steps.png"):
                    tap_text("全部展开", delay=1.0, required=False)
                    if want("04_early_wake.png"):
                        scroll_and_tap("明日 ", partial=True, delay=1.2)
                        screencap("04_early_wake.png")
                        shell("input keyevent KEYCODE_BACK")
                        time.sleep(0.8)
                    if want("05_area_checkin.png"):
                        scroll_and_tap("管理点位和打卡", delay=1.2)
                        screencap("05_area_checkin.png")
                        shell("input keyevent KEYCODE_BACK")
                        time.sleep(0.8)
                    if want("21_redeem_todos_steps.png"):
                        # Scroll down until 步数兑换 / 步数奖励 is cleanly framed alongside 待办清单
                        for _ in range(5):
                            nodes = dump_ui()
                            if find_node(nodes, "步数兑换", partial=True) and find_node(nodes, "步", partial=True):
                                break
                            shell("input swipe 540 1850 540 800 450")
                            time.sleep(0.7)
                        shell("input swipe 540 1550 540 1100 350")
                        time.sleep(0.6)
                        screencap("21_redeem_todos_steps.png")

            if want("10_abstain_home.png") or want("11_abstain_detail.png"):
                tap_text("戒断", delay=1.3)
                if want("10_abstain_home.png"):
                    screencap("10_abstain_home.png")
                if want("11_abstain_detail.png"):
                    tap_text("日记与趋势", delay=1.3)
                    screencap("11_abstain_detail.png")
                    shell("input keyevent KEYCODE_BACK")
                    time.sleep(0.8)

            if want("13_insights.png"):
                tap_text("洞察", delay=1.3)
                screencap("13_insights.png")

            # Record live redeem claim clip LAST in this batch (since claiming consumes pending rewards!)
            if want("redeem_claim.mp4"):
                push_state_and_launch(st, uid, gid, now_ms, wait_sec=2.0)
                tap_text("兑换", delay=1.2)
                nodes = dump_ui()
                btn = find_node(nodes, "一键兑换", partial=True)
                if btn is None:
                    raise RuntimeError("Could not find 一键兑换 button for live clip")
                bx, by = node_center(btn)
                record_clip("redeem_claim.mp4", duration_sec=5, pre_tap=(bx, by), tap_delay=0.8)

        # 3. Fullscreen Focus Timer (19_focus_timer.png)
        if want("19_focus_timer.png"):
            st = build_base_state(
                now_ms, dt, color_theme=0, theme_mode=1, piggy_skin="piggy_crystal",
                phase_end_ms=now_ms + 24 * MINUTE + 38_000, phase_duration_ms=25 * MINUTE
            )
            push_state_and_launch(st, uid, gid, now_ms, wait_sec=2.2)
            tap_text("进入全屏", partial=True, delay=1.3)
            screencap("19_focus_timer.png")

        # 4. Purpose Mode Fullscreen Lock (20_purpose_mode.png)
        if want("20_purpose_mode.png"):
            st = build_base_state(
                now_ms, dt, color_theme=0, theme_mode=1, piggy_skin="piggy_crystal",
                sober_until_ms=now_ms + 18 * MINUTE + 42_000, sober_started_ms=now_ms - 6 * MINUTE
            )
            push_state_and_launch(st, uid, gid, now_ms, wait_sec=2.4)
            screencap("20_purpose_mode.png")

        # 5. Real FocusService Block Screen (18_block_screen.png) - NO preview controls!
        if want("18_block_screen.png"):
            st = build_base_state(
                now_ms, dt, color_theme=0, theme_mode=1, piggy_skin="default",
                credit_min=0, vault_min=0, enabled_blocks=["builtin_full_2"]
            )
            push_state_and_launch(st, uid, gid, now_ms, wait_sec=2.2)
            shell("am start -W -n com.android.gallery3d/.app.GalleryActivity")
            blocked = False
            for _ in range(6):
                time.sleep(0.8)
                dump = shell("dumpsys window windows", check=False)
                if "松时提醒" in dump:
                    blocked = True
                    break
            if not blocked:
                raise RuntimeError("FocusService did not trigger real block overlay on GalleryActivity")
            time.sleep(0.5)
            screencap("18_block_screen.png")
            shell("am force-stop com.android.gallery3d", check=False)

        # 6. Indulgent Orange Home (08_home_indulgent.png)
        if want("08_home_indulgent.png"):
            st = build_base_state(
                now_ms, dt, color_theme=0, theme_mode=1,
                piggy_skin="vault_lucky_cat", rate_mode="INDULGENT", previous_mode="MODERATE"
            )
            push_state_and_launch(st, uid, gid, now_ms, wait_sec=2.3)
            screencap("08_home_indulgent.png")

        # 7. Lay-Flat Purple Home (09_home_layflat.png) + Live Clip (layflat_live.mp4)
        if want("09_home_layflat.png") or want("layflat_live.mp4"):
            st = build_base_state(
                now_ms, dt, color_theme=0, theme_mode=1,
                piggy_skin="piggy_starry", rate_mode="LAY_FLAT", previous_mode="MODERATE",
                lay_flat_aura=True
            )
            push_state_and_launch(st, uid, gid, now_ms, wait_sec=2.4)
            if want("09_home_layflat.png"):
                screencap("09_home_layflat.png")
            if want("layflat_live.mp4"):
                record_clip("layflat_live.mp4", duration_sec=5)

        # 8. Sleep Lock Screen (12_sleep_lock.png): real 22:00 - 07:00, +15m reward
        if want("12_sleep_lock.png"):
            st = build_base_state(
                now_ms, dt, color_theme=0, theme_mode=2,
                piggy_skin="vault_moon_phase", bedtime=True,
                sleep_start=22 * 60, sleep_end=7 * 60
            )
            push_state_and_launch(st, uid, gid, now_ms, wait_sec=2.3)
            screencap("12_sleep_lock.png")

        # 9. Extra Theme Showcase Homes
        extra_themes = [
            ("14_theme_sakura_boba.png", 2, 1, "vault_boba_cup"),
            ("15_theme_journal_mug.png", 5, 1, "vault_mug"),
            ("16_theme_aurora_moon.png", 6, 2, "vault_moon_phase"),
            ("17_theme_study_bonsai.png", 7, 2, "vault_bonsai"),
        ]
        for fname, c_theme, t_mode, skin in extra_themes:
            if want(fname):
                st = build_base_state(now_ms, dt, color_theme=c_theme, theme_mode=t_mode, piggy_skin=skin)
                push_state_and_launch(st, uid, gid, now_ms, wait_sec=2.3)
                screencap(fname)

    finally:
        restore_accessibility(prev_svc, prev_acc)
        exit_demo_mode()
        restore_backup(uid, gid)

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
