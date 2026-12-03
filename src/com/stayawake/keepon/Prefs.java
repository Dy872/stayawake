package com.stayawake.keepon;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 配置全部存储在应用内部 SharedPreferences。
 * 白名单支持多个名单（名单一/名单二/…），同一时刻只有一个名单生效。
 */
public final class Prefs {

    private static final String FILE = "settings";
    private static final String K_LISTS = "lists_v2";
    private static final String K_ACTIVE = "active_index";
    private static final String K_LEGACY = "apps";
    public static final String DEFAULT_NAME = "名单一";

    private Prefs() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /* ---------------- 开关项 ---------------- */

    public static boolean isEnabled(Context c) {
        return sp(c).getBoolean("enabled", false);
    }

    public static void setEnabled(Context c, boolean v) {
        sp(c).edit().putBoolean("enabled", v).apply();
    }

    public static boolean onlyCharging(Context c) {
        return sp(c).getBoolean("only_charging", false);
    }

    public static void setOnlyCharging(Context c, boolean v) {
        sp(c).edit().putBoolean("only_charging", v).apply();
    }

    public static boolean bootStart(Context c) {
        return sp(c).getBoolean("boot_start", true);
    }

    public static void setBootStart(Context c, boolean v) {
        sp(c).edit().putBoolean("boot_start", v).apply();
    }

    /** 忽略名单，始终常亮（便于验证唤醒链是否正常） */
    public static boolean alwaysOn(Context c) {
        return sp(c).getBoolean("always_on", false);
    }

    public static void setAlwaysOn(Context c, boolean v) {
        sp(c).edit().putBoolean("always_on", v).apply();
    }

    /** 兼容模式：唤醒锁无效时改写屏幕超时 */
    public static boolean compat(Context c) {
        return sp(c).getBoolean("compat_timeout", false);
    }

    public static void setCompat(Context c, boolean v) {
        sp(c).edit().putBoolean("compat_timeout", v).apply();
    }

    /** 兼容模式下保存的原始屏幕超时；-1 表示未保存 */
    public static int origTimeout(Context c) {
        return sp(c).getInt("orig_timeout", -1);
    }

    public static void setOrigTimeout(Context c, int v) {
        sp(c).edit().putInt("orig_timeout", v).apply();
    }

    /* ---------------- 多名单 ---------------- */

    public static class AppList {
        public String name;
        public final Set<String> apps = new HashSet<String>();

        AppList(String name) {
            this.name = name;
        }
    }

    /** 读取全部名单；首次调用时把 1.0 的单名单迁移为「名单一」 */
    public static synchronized List<AppList> lists(Context c) {
        SharedPreferences p = sp(c);
        List<AppList> out = new ArrayList<AppList>();
        String raw = p.getString(K_LISTS, null);
        if (raw != null) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    AppList l = new AppList(o.optString("name", DEFAULT_NAME));
                    JSONArray a = o.optJSONArray("apps");
                    if (a != null) {
                        for (int j = 0; j < a.length(); j++) l.apps.add(a.getString(j));
                    }
                    out.add(l);
                }
            } catch (Throwable ignored) {
            }
        }
        if (out.isEmpty()) {
            AppList l = new AppList(DEFAULT_NAME);
            try {
                l.apps.addAll(new HashSet<String>(p.getStringSet(K_LEGACY, new HashSet<String>())));
            } catch (Throwable ignored) {
            }
            out.add(l);
            saveLists(c, out);
        }
        return out;
    }

    public static synchronized void saveLists(Context c, List<AppList> lists) {
        JSONArray arr = new JSONArray();
        try {
            for (AppList l : lists) {
                JSONObject o = new JSONObject();
                o.put("name", l.name);
                JSONArray a = new JSONArray();
                for (String pkg : l.apps) a.put(pkg);
                o.put("apps", a);
                arr.put(o);
            }
        } catch (Throwable ignored) {
        }
        sp(c).edit().putString(K_LISTS, arr.toString()).apply();
        if (getActiveIndex(c) >= lists.size()) {
            setActiveIndex(c, Math.max(0, lists.size() - 1));
        }
    }

    public static int getActiveIndex(Context c) {
        return sp(c).getInt(K_ACTIVE, 0);
    }

    public static void setActiveIndex(Context c, int index) {
        sp(c).edit().putInt(K_ACTIVE, Math.max(0, index)).apply();
    }

    /** 当前生效名单里的应用包名 */
    public static Set<String> activeApps(Context c) {
        List<AppList> lists = lists(c);
        int idx = getActiveIndex(c);
        if (idx < 0 || idx >= lists.size()) idx = 0;
        return new HashSet<String>(lists.get(idx).apps);
    }
}
