package com.focusgarden.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lightweight runtime localization helper supporting Simplified Chinese, Traditional Chinese, and English. */
final class AppLanguage {
    static final int ZH_CN = FocusState.LANG_ZH_CN;
    static final int ZH_TW = FocusState.LANG_ZH_TW;
    static final int EN = FocusState.LANG_EN;

    private static final String PREFS = "app_language_prefs";
    private static final String KEY_LANG = "lang";

    private static volatile int current = ZH_CN;
    private static volatile Map<String, String> enDict;
    private static volatile Map<String, String> twPhrases;
    private static volatile Map<Character, Character> sc2tc;

    private static final Pattern EN_P_STREAK_WAKE = Pattern.compile("^连续早起 (\\d+) 天$");
    private static final Pattern EN_P_HARVEST = Pattern.compile("^已累计成功收获 (\\d+) 次果实，继续坚持$");
    private static final Pattern EN_P_ACTIVE_RATIO = Pattern.compile("^进行中 (\\d+)\\s*/\\s*(\\d+)$");
    private static final Pattern EN_P_PENDING_MIN = Pattern.compile("^(?:待领取|待兑换) (\\d+) 分钟$");
    private static final Pattern EN_P_CLAIM_PLUS = Pattern.compile("^(?:立即领取|立即兑换) \\+(\\d+) 分钟$");
    private static final Pattern EN_P_REWARD_PLUS = Pattern.compile("^奖励 \\+(\\d+) 分(?:钟)?$");
    private static final Pattern EN_P_TOMORROW_PLUS = Pattern.compile("^明日 \\+(\\d+)分$");
    private static final Pattern EN_P_CLAIMED_PLUS = Pattern.compile("^已领 \\+(\\d+)分$");
    private static final Pattern EN_P_READY_PLUS = Pattern.compile("^待领 \\+(\\d+)分$");
    private static final Pattern EN_P_GOAL_PLUS = Pattern.compile("^达标 \\+(\\d+)分$");
    private static final Pattern EN_P_RADIUS = Pattern.compile("^半径 (\\d+) 米$");
    private static final Pattern EN_P_DATE_MD = Pattern.compile("^(\\d{1,2})月(\\d{1,2})日$");
    private static final Pattern EN_P_WEEKDAY = Pattern.compile("^周([一二三四五六日])$");
    private static final Pattern EN_P_DAILY_TIME = Pattern.compile("^每日 (\\d{2}:\\d{2})$");
    private static final Pattern EN_P_TOMORROW_TIME = Pattern.compile("^明日 (\\d{2}:\\d{2})$");
    private static final Pattern EN_P_TODAY_TIME = Pattern.compile("^今日 (\\d{2}:\\d{2})$");
    private static final Pattern EN_P_CUR_VER = Pattern.compile("^当前版本 v?([\\d.]+)$");
    private static final Pattern EN_P_NEW_VER = Pattern.compile("^发现新版本 (v?[\\d.]+)$");
    private static final Pattern EN_P_DL_VER = Pattern.compile("^已下载(?:新版本)? (v?[\\d.]+)$");
    private static final Pattern EN_P_LATEST_VER = Pattern.compile("^当前版本 v?([\\d.]+) 已是最新正式版本。$");
    private static final Pattern EN_P_PENDING_TASKS = Pattern.compile("^(\\d+) 项待完成任务$");
    private static final Pattern EN_P_TODAY_REWARDED = Pattern.compile("^今日 (\\d+/\\d+)$");
    private static final Pattern EN_P_TODAY_GOT = Pattern.compile("^今日已获 (\\d+/\\d+)$");
    private static final Pattern EN_P_MORE_SPOTS = Pattern.compile("^还可领 (\\d+) 个地点$");
    private static final Pattern EN_P_AREA_RULE = Pattern.compile("^每点奖励 (\\d+) 分钟 · 每日最多 (\\d+) 个地点$");
    private static final Pattern EN_P_EFFECTIVE_OFF = Pattern.compile("^有效息屏 (.+)$");
    private static final Pattern EN_P_MORE_OFF = Pattern.compile("^再息屏 (.+) 可得 1 分钟$");
    private static final Pattern EN_P_CLAIMED_SLEEP = Pattern.compile("^今日早起奖励已领取 \\+(\\d+) 分 ✓$");
    private static final Pattern EN_P_REDEEMED = Pattern.compile("^已兑换 (.+)$");
    private static final Pattern EN_P_USED = Pattern.compile("^今日已使用 (.+)$");
    private static final Pattern EN_P_LEARNING_TODAY = Pattern.compile("^今日学习 (.+)$");
    private static final Pattern EN_P_STUDY_COUNT = Pattern.compile("^(\\d+)\\s*分钟$");
    private static final Pattern EN_P_SHORT_MIN = Pattern.compile("^(\\d+)\\s*分$");
    private static final Pattern EN_P_SHORT_SEC = Pattern.compile("^(\\d+)\\s*秒$");
    private static final Pattern EN_P_SHORT_DAY = Pattern.compile("^(\\d+)\\s*天$");
    private static final Pattern EN_P_SHORT_STEP = Pattern.compile("^(\\d+)\\s*步$");
    private static final Pattern EN_P_SLEEP_LOCK = Pattern.compile("^早睡锁机中 · 明早 (\\d{2}:\\d{2}) 解锁$");
    private static final Pattern EN_P_CHECKIN_UNTIL = Pattern.compile("^(\\d{2}:\\d{2}) 前打卡$");
    private static final Pattern EN_P_CHECKIN_OPEN = Pattern.compile("^(\\d{2}:\\d{2}) 开始打卡$");

    private AppLanguage() {}

    static String[] labels() {
        return new String[]{"简体中文", "繁體中文", "English"};
    }

    static int get() {
        return current;
    }

    static int readSaved(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int val = prefs.getInt(KEY_LANG, ZH_CN);
        return clamp(val);
    }

    static void save(Context context, int lang) {
        int clamped = clamp(lang);
        current = clamped;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_LANG, clamped).apply();
        ensureLoaded(context.getApplicationContext(), clamped);
    }

    static void init(Context context, int lang) {
        int clamped = clamp(lang);
        current = clamped;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_LANG, clamped).apply();
        ensureLoaded(context.getApplicationContext(), clamped);
    }

    static Locale localeFor(int lang) {
        return switch (clamp(lang)) {
            case ZH_TW -> Locale.TRADITIONAL_CHINESE;
            case EN -> Locale.ENGLISH;
            default -> Locale.SIMPLIFIED_CHINESE;
        };
    }

    static Context wrap(Context base) {
        int lang = readSaved(base);
        current = lang;
        ensureLoaded(base.getApplicationContext() != null ? base.getApplicationContext() : base, lang);
        Locale locale = localeFor(lang);
        Locale.setDefault(locale);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        return base.createConfigurationContext(config);
    }

    static int clamp(int lang) {
        if (lang == ZH_TW) return ZH_TW;
        if (lang == EN) return EN;
        return ZH_CN;
    }

    private static void ensureLoaded(Context context, int lang) {
        if (context == null || lang == ZH_CN) return;
        if (lang == EN && enDict == null) {
            enDict = loadStringMap(context, "i18n/en.json");
        } else if (lang == ZH_TW) {
            if (twPhrases == null) twPhrases = loadStringMap(context, "i18n/zh_tw_phrases.json");
            if (sc2tc == null) sc2tc = loadCharMap(context, "i18n/sc2tc_map.json");
        }
    }

    static String t(String raw) {
        int lang = current;
        if (lang == ZH_CN || raw == null || raw.isEmpty() || !hasCjk(raw)) return raw;
        if (lang == ZH_TW) return toTraditional(raw);
        return toEnglish(raw);
    }

    static CharSequence t(CharSequence raw) {
        if (raw == null || current == ZH_CN) return raw;
        return t(raw.toString());
    }

    private static boolean hasCjk(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x4e00 && c <= 0x9fff) return true;
        }
        return false;
    }

    private static String toTraditional(String raw) {
        Map<String, String> phrases = twPhrases;
        if (phrases != null) {
            String exact = phrases.get(raw);
            if (exact != null) return exact;
        }
        String text = raw;
        if (phrases != null) {
            for (Map.Entry<String, String> entry : phrases.entrySet()) {
                String k = entry.getKey();
                if (k.length() >= 2 && text.contains(k)) {
                    text = text.replace(k, entry.getValue());
                }
            }
        }
        Map<Character, Character> map = sc2tc;
        if (map == null || map.isEmpty()) return text;
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            Character mapped = map.get(c);
            sb.append(mapped != null ? mapped : c);
        }
        return sb.toString();
    }

    private static String toEnglish(String raw) {
        Map<String, String> dict = enDict;
        if (dict != null) {
            String exact = dict.get(raw);
            if (exact != null) return exact;
            String trimmed = raw.trim();
            if (!trimmed.equals(raw)) {
                String tm = dict.get(trimmed);
                if (tm != null) return raw.replace(trimmed, tm);
            }
        }
        String matched = matchEnglishPattern(raw);
        if (matched != null) return matched;

        if (raw.contains("\n")) {
            String[] lines = raw.split("\n", -1);
            boolean changed = false;
            for (int i = 0; i < lines.length; i++) {
                String translated = toEnglish(lines[i]);
                if (!translated.equals(lines[i])) changed = true;
                lines[i] = translated;
            }
            if (changed) return String.join("\n", lines);
        }
        if (raw.contains(" · ")) {
            String[] parts = raw.split(" · ");
            boolean changed = false;
            for (int i = 0; i < parts.length; i++) {
                String translated = toEnglish(parts[i]);
                if (!translated.equals(parts[i])) changed = true;
                parts[i] = translated;
            }
            if (changed) return String.join(" · ", parts);
        }
        return raw;
    }

    private static String matchEnglishPattern(String s) {
        Matcher m;
        if ((m = EN_P_STREAK_WAKE.matcher(s)).matches()) return m.group(1) + "-day early wake streak";
        if ((m = EN_P_HARVEST.matcher(s)).matches()) return "Harvested " + m.group(1) + " times so far, keep going";
        if ((m = EN_P_ACTIVE_RATIO.matcher(s)).matches()) return "Active " + m.group(1) + " / " + m.group(2);
        if ((m = EN_P_PENDING_MIN.matcher(s)).matches()) return m.group(1) + " min to claim";
        if ((m = EN_P_CLAIM_PLUS.matcher(s)).matches()) return "Claim +" + m.group(1) + " min";
        if ((m = EN_P_REWARD_PLUS.matcher(s)).matches()) return "Reward +" + m.group(1) + " min";
        if ((m = EN_P_TOMORROW_PLUS.matcher(s)).matches()) return "Tmr +" + m.group(1) + "m";
        if ((m = EN_P_CLAIMED_PLUS.matcher(s)).matches()) return "Claimed +" + m.group(1) + "m";
        if ((m = EN_P_READY_PLUS.matcher(s)).matches()) return "Ready +" + m.group(1) + "m";
        if ((m = EN_P_GOAL_PLUS.matcher(s)).matches()) return "Goal +" + m.group(1) + "m";
        if ((m = EN_P_RADIUS.matcher(s)).matches()) return "Radius " + m.group(1) + " m";
        if ((m = EN_P_DATE_MD.matcher(s)).matches()) return m.group(1) + "/" + m.group(2);
        if ((m = EN_P_WEEKDAY.matcher(s)).matches()) return switch (m.group(1)) {
            case "一" -> "Mon";
            case "二" -> "Tue";
            case "三" -> "Wed";
            case "四" -> "Thu";
            case "五" -> "Fri";
            case "六" -> "Sat";
            default -> "Sun";
        };
        if ((m = EN_P_DAILY_TIME.matcher(s)).matches()) return "Daily " + m.group(1);
        if ((m = EN_P_TOMORROW_TIME.matcher(s)).matches()) return "Tmr " + m.group(1);
        if ((m = EN_P_TODAY_TIME.matcher(s)).matches()) return "Today " + m.group(1);
        if ((m = EN_P_CUR_VER.matcher(s)).matches()) return "Current version v" + m.group(1);
        if ((m = EN_P_NEW_VER.matcher(s)).matches()) return "New version " + m.group(1);
        if ((m = EN_P_DL_VER.matcher(s)).matches()) return "Downloaded " + m.group(1);
        if ((m = EN_P_LATEST_VER.matcher(s)).matches()) return "v" + m.group(1) + " is already the latest version.";
        if ((m = EN_P_PENDING_TASKS.matcher(s)).matches()) return m.group(1) + " pending task(s)";
        if ((m = EN_P_TODAY_REWARDED.matcher(s)).matches()) return "Today " + m.group(1);
        if ((m = EN_P_TODAY_GOT.matcher(s)).matches()) return "Today " + m.group(1);
        if ((m = EN_P_MORE_SPOTS.matcher(s)).matches()) return m.group(1) + " spot(s) left";
        if ((m = EN_P_AREA_RULE.matcher(s)).matches()) return m.group(1) + " min/spot · max " + m.group(2) + " spots/day";
        if ((m = EN_P_EFFECTIVE_OFF.matcher(s)).matches()) return "Screen off " + toEnglish(m.group(1));
        if ((m = EN_P_MORE_OFF.matcher(s)).matches()) return toEnglish(m.group(1)) + " more for 1 min";
        if ((m = EN_P_CLAIMED_SLEEP.matcher(s)).matches()) return "Today's reward claimed +" + m.group(1) + "m ✓";
        if ((m = EN_P_REDEEMED.matcher(s)).matches()) return "Redeemed " + toEnglish(m.group(1));
        if ((m = EN_P_USED.matcher(s)).matches()) return "Used today " + toEnglish(m.group(1));
        if ((m = EN_P_LEARNING_TODAY.matcher(s)).matches()) return "Study today " + toEnglish(m.group(1));
        if ((m = EN_P_STUDY_COUNT.matcher(s)).matches()) return m.group(1) + " min";
        if ((m = EN_P_SHORT_MIN.matcher(s)).matches()) return m.group(1) + "m";
        if ((m = EN_P_SHORT_SEC.matcher(s)).matches()) return m.group(1) + "s";
        if ((m = EN_P_SHORT_DAY.matcher(s)).matches()) return m.group(1) + "d";
        if ((m = EN_P_SHORT_STEP.matcher(s)).matches()) return m.group(1) + " steps";
        if ((m = EN_P_SLEEP_LOCK.matcher(s)).matches()) return "Sleep lock active · Unlocks at " + m.group(1);
        if ((m = EN_P_CHECKIN_UNTIL.matcher(s)).matches()) return "Check in by " + m.group(1);
        if ((m = EN_P_CHECKIN_OPEN.matcher(s)).matches()) return "Opens at " + m.group(1);
        return null;
    }

    private static Map<String, String> loadStringMap(Context context, String assetPath) {
        Map<String, String> result = new HashMap<>();
        try (InputStream is = context.getAssets().open(assetPath)) {
            JSONObject obj = new JSONObject(readUtf8(is));
            for (Iterator<String> it = obj.keys(); it.hasNext();) {
                String k = it.next();
                result.put(k, obj.optString(k, k));
            }
        } catch (Exception ignored) {}
        return result;
    }

    private static Map<Character, Character> loadCharMap(Context context, String assetPath) {
        Map<Character, Character> result = new HashMap<>();
        try (InputStream is = context.getAssets().open(assetPath)) {
            JSONObject obj = new JSONObject(readUtf8(is));
            for (Iterator<String> it = obj.keys(); it.hasNext();) {
                String k = it.next();
                String v = obj.optString(k, "");
                if (k.length() == 1 && v.length() == 1) result.put(k.charAt(0), v.charAt(0));
            }
        } catch (Exception ignored) {}
        return result;
    }

    private static String readUtf8(InputStream is) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
