package com.stayawake.keepon;

import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/**
 * 控制中心 / 通知栏下拉的「常亮」磁贴（Android 7.0+）。
 * 点一下 = 开，长按 = 进入应用设置（系统行为）。
 */
public class KeepOnTileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        boolean enable = !Prefs.isEnabled(this);
        Prefs.setEnabled(this, enable);
        apply(enable);
        updateTile();
    }

    private void apply(boolean enable) {
        Intent svc = new Intent(this, KeepOnService.class);
        try {
            if (enable) {
                if (Build.VERSION.SDK_INT >= 26) {
                    startForegroundService(svc);
                } else {
                    startService(svc);
                }
            } else {
                stopService(svc);
            }
        } catch (Throwable ignored) {
            // 个别 ROM 限制后台启动前台服务时忽略，磁贴状态仍会更新
        }
    }

    private void updateTile() {
        Tile tile = getQsTile();
        if (tile == null) return;
        boolean on = Prefs.isEnabled(this);
        tile.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setLabel("常亮");
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                tile.setSubtitle(on ? "已开启" : "已关闭");
            } catch (Throwable ignored) {
            }
        }
        try {
            tile.setIcon(Icon.createWithResource(this, R.drawable.ic_launcher));
        } catch (Throwable ignored) {
        }
        tile.updateTile();
    }
}
