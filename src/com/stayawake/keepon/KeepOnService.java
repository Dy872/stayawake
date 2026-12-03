package com.stayawake.keepon;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;

/**
 * 前台服务：按白名单属性持有屏幕唤醒锁。
 * 只用 WAKE_LOCK，不修改系统设置、不申请外联权限。
 */
public class KeepOnService extends Service {

    public static final String ACTION_STOP = "com.stayawake.keepon.action.STOP";
    public static final String ACTION_PAUSE = "com.stayawake.keepon.action.PAUSE";
    public static final String ACTION_RESUME = "com.stayawake.keepon.action.RESUME";

    private static final int NOTIF_ID = 1001;
    private static final String CHANNEL_ID = "keepon";

    private Handler handler;
    private PowerManager.WakeLock wakeLock;
    private boolean keeping = false;
    private boolean paused = false;
    private String noticeText = "";

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                evaluate();
            } catch (Throwable ignored) {
            }
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());
        createChannel();
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "StayAwake:keepon");
            wakeLock.setReferenceCounted(false);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // 先进入前台状态，避免 startForegroundService 超时导致的崩溃
        startForeground(NOTIF_ID, buildNotification("正在启动…"));

        String action = intent == null ? null : intent.getAction();
        boolean stop = ACTION_STOP.equals(action);

        if (ACTION_PAUSE.equals(action)) {
            paused = true;
            releaseLock();
            noticeText = "";
        } else if (ACTION_RESUME.equals(action)) {
            paused = false;
            noticeText = "";
        } else if (stop) {
            Prefs.setEnabled(this, false);
        }

        if (stop || !Prefs.isEnabled(this)) {
            releaseLock();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        handler.removeCallbacks(tick);
        handler.post(tick);
        evaluate();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (handler != null) handler.removeCallbacks(tick);
        releaseLock();
        restoreTimeout();
        Diag.need = false;
        Diag.update();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    /* ---------------- 核心逻辑 ---------------- */

    private void evaluate() {
        boolean want = Prefs.isEnabled(this) && !paused;
        if (want && Prefs.onlyCharging(this) && !isCharging()) {
            want = false;
        }

        String pkg = want ? Foreground.currentPackage(this) : null;
        boolean need = want && (Prefs.alwaysOn(this)
                || (pkg != null && Prefs.activeApps(this).contains(pkg)));

        setKeeping(need);

        Diag.fg = pkg;
        Diag.need = need;
        Diag.update();
        updateNotification(want, need, pkg);
    }

    private boolean isCharging() {
        BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
        return bm != null && bm.isCharging();
    }

    private void setKeeping(boolean need) {
        if (need == keeping) {
            // 状态未变，但兼容模式可能刚被打开，补写一次
            applyTimeout(need);
            return;
        }
        keeping = need;
        if (wakeLock != null) {
            try {
                if (need) {
                    if (!wakeLock.isHeld()) wakeLock.acquire();
                } else {
                    releaseLock();
                }
            } catch (Throwable ignored) {
            }
        }
        applyTimeout(need);
    }

    /** 兼容模式：唤醒锁被 ROM 忽略时，改写屏幕超时（退出即恢复原值） */
    private void applyTimeout(boolean keep) {
        if (!Prefs.compat(this)) {
            restoreTimeout();
            return;
        }
        if (!Settings.System.canWrite(this)) return;
        try {
            if (keep) {
                if (Prefs.origTimeout(this) < 0) {
                    int cur = Settings.System.getInt(getContentResolver(),
                            Settings.System.SCREEN_OFF_TIMEOUT, 30000);
                    Prefs.setOrigTimeout(this, cur);
                }
                boolean ok = Settings.System.putInt(getContentResolver(),
                        Settings.System.SCREEN_OFF_TIMEOUT, Integer.MAX_VALUE);
                if (!ok) {
                    Settings.System.putInt(getContentResolver(),
                            Settings.System.SCREEN_OFF_TIMEOUT, 1800000);
                }
            } else {
                restoreTimeout();
            }
        } catch (Throwable ignored) {
        }
    }

    private void restoreTimeout() {
        int orig = Prefs.origTimeout(this);
        if (orig < 0) return;
        try {
            if (Settings.System.canWrite(this)) {
                Settings.System.putInt(getContentResolver(),
                        Settings.System.SCREEN_OFF_TIMEOUT, orig);
            }
            Prefs.setOrigTimeout(this, -1);
        } catch (Throwable ignored) {
        }
    }

    private void releaseLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Throwable ignored) {
        }
        keeping = false;
    }

    /* ---------------- 通知 ---------------- */

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "常亮守护",
                NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("保持屏幕常亮的运行状态");
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private void updateNotification(boolean want, boolean keepingNow, String pkg) {
        String text;
        if (paused) {
            text = "已在通知栏暂停，点「恢复」继续";
        } else if (!want) {
            text = Prefs.isEnabled(this) ? "已暂停（当前未充电）" : "守护已关闭";
        } else if (keepingNow) {
            text = "保持常亮中：" + labelOf(pkg);
        } else if (!Foreground.hasUsageAccess(this)) {
            text = "需要授予「使用情况访问权限」";
        } else {
            text = "等待白名单应用进入前台";
        }
        if (text.equals(noticeText)) return;
        noticeText = text;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(NOTIF_ID, buildNotification(text));
    }

    private String labelOf(String pkg) {
        if (pkg == null) return "";
        try {
            return getPackageManager()
                    .getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0))
                    .toString();
        } catch (Throwable t) {
            return pkg;
        }
    }

    private Notification buildNotification(String text) {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            b = new Notification.Builder(this, CHANNEL_ID);
        } else {
            b = new Notification.Builder(this);
        }
        b.setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("常亮守护")
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setContentIntent(pi);

        if (paused) {
            b.addAction(action("恢复", ACTION_RESUME, 2));
        } else {
            b.addAction(action("暂停", ACTION_PAUSE, 2));
        }
        b.addAction(action("关闭", ACTION_STOP, 3));
        return b.build();
    }

    private Notification.Action action(String title, String act, int requestCode) {
        Intent i = new Intent(this, KeepOnService.class);
        i.setAction(act);
        PendingIntent pi = PendingIntent.getService(this, requestCode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(0, title, pi).build();
    }
}
