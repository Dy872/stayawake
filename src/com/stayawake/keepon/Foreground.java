package com.stayawake.keepon;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Process;

/**
 * 前台应用检测：只使用官方 UsageStatsManager（事件流），
 * 不再申请 GET_TASKS，也不再读取运行进程列表。
 */
public final class Foreground {

    private Foreground() {
    }

    /** 是否已授予「使用情况访问权限」 */
    public static boolean hasUsageAccess(Context c) {
        try {
            AppOpsManager am = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            if (am == null) return false;
            int mode = am.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(), c.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 返回最近一次处于前台（ACTIVITY_RESUMED / MOVE_TO_FOREGROUND）的包名。
     * 取不到时返回 null。
     */
    public static String currentPackage(Context c) {
        try {
            UsageStatsManager usm =
                    (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm == null) return null;
            long now = System.currentTimeMillis();
            UsageEvents events = usm.queryEvents(now - 60000L, now);
            if (events == null) return null;
            UsageEvents.Event e = new UsageEvents.Event();
            String last = null;
            while (events.hasNextEvent()) {
                events.getNextEvent(e);
                // ACTIVITY_RESUMED == 1（旧名为 MOVE_TO_FOREGROUND）
                if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                    last = e.getPackageName();
                }
            }
            return last;
        } catch (Throwable t) {
            return null;
        }
    }
}
