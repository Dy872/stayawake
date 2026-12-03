package com.stayawake.keepon;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {

    private CheckBox cbEnable;
    private CheckBox cbCharging;
    private CheckBox cbBoot;
    private CheckBox cbAlways;
    private CheckBox cbCompat;
    private TextView tvStatus;
    private TextView tvCount;
    private EditText etSearch;
    private ListView lvApps;
    private Spinner spLists;
    private AppAdapter adapter;
    private ArrayAdapter<String> listAdapter;
    private boolean suppressSpinner = false;

    private List<Prefs.AppList> lists = new ArrayList<Prefs.AppList>();
    private final List<Item> allItems = new ArrayList<Item>();
    private final List<Item> visible = new ArrayList<Item>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        lists = Prefs.lists(this);
        buildUi();
        loadPrefs();
        askNotificationPermission();
        reloadApps();
    }

    @Override
    protected void onResume() {
        super.onResume();
        repairOrphanTimeout();
        updateStatus();
    }

    /** 服务被 ROM 杀掉后可能残留被改写的屏幕超时，这里兜底恢复 */
    private void repairOrphanTimeout() {
        int orig = Prefs.origTimeout(this);
        if (orig > 0 && !Prefs.isEnabled(this)) {
            restoreTimeoutNow();
        }
    }

    /* ---------------- 基础 ---------------- */

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    private Set<String> currentApps() {
        int idx = Prefs.getActiveIndex(this);
        if (idx < 0 || idx >= lists.size()) idx = 0;
        return lists.get(idx).apps;
    }

    private String currentName() {
        int idx = Prefs.getActiveIndex(this);
        if (idx < 0 || idx >= lists.size()) idx = 0;
        return lists.get(idx).name;
    }

    /* ---------------- UI ---------------- */

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        root.setPadding(dp(14), dp(12), dp(14), dp(4));

        TextView title = new TextView(this);
        title.setText("常亮守护");
        title.setTextSize(20);
        title.setTextColor(Color.parseColor("#212121"));
        root.addView(title);

        tvStatus = new TextView(this);
        tvStatus.setTextSize(12);
        tvStatus.setTextColor(Color.parseColor("#616161"));
        tvStatus.setPadding(0, dp(4), 0, dp(6));
        root.addView(tvStatus);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);

        Button grant = new Button(this);
        grant.setText("授予使用情况访问");
        grant.setAllCaps(false);
        grant.setTextSize(12);
        grant.setPadding(dp(6), 0, dp(6), 0);
        grant.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openUsageAccessSettings();
            }
        });
        topRow.addView(grant, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        cbEnable = new CheckBox(this);
        cbEnable.setText("启用常亮");
        cbEnable.setTextSize(13);
        cbEnable.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean isChecked) {
                Prefs.setEnabled(MainActivity.this, isChecked);
                syncService();
                updateStatus();
            }
        });
        topRow.addView(cbEnable);
        root.addView(topRow);

        LinearLayout optRow = new LinearLayout(this);
        optRow.setOrientation(LinearLayout.HORIZONTAL);

        cbCharging = new CheckBox(this);
        cbCharging.setText("仅充电时");
        cbCharging.setTextSize(12);
        cbCharging.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean isChecked) {
                Prefs.setOnlyCharging(MainActivity.this, isChecked);
            }
        });
        optRow.addView(cbCharging, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        cbBoot = new CheckBox(this);
        cbBoot.setText("开机自启");
        cbBoot.setTextSize(12);
        cbBoot.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean isChecked) {
                Prefs.setBootStart(MainActivity.this, isChecked);
            }
        });
        optRow.addView(cbBoot, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(optRow);

        LinearLayout optRow2 = new LinearLayout(this);
        optRow2.setOrientation(LinearLayout.HORIZONTAL);

        cbAlways = new CheckBox(this);
        cbAlways.setText("始终常亮");
        cbAlways.setTextSize(12);
        cbAlways.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean isChecked) {
                Prefs.setAlwaysOn(MainActivity.this, isChecked);
                updateStatus();
            }
        });
        optRow2.addView(cbAlways, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        cbCompat = new CheckBox(this);
        cbCompat.setText("兼容模式");
        cbCompat.setTextSize(12);
        cbCompat.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean isChecked) {
                if (isChecked && !Settings.System.canWrite(MainActivity.this)) {
                    b.setChecked(false);
                    Prefs.setCompat(MainActivity.this, false);
                    Toast.makeText(MainActivity.this,
                            "需先授予「修改系统设置」权限", Toast.LENGTH_LONG).show();
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Throwable ignored) {
                    }
                    return;
                }
                Prefs.setCompat(MainActivity.this, isChecked);
                updateStatus();
            }
        });
        optRow2.addView(cbCompat, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f));
        root.addView(optRow2);

        LinearLayout listRow = new LinearLayout(this);
        listRow.setOrientation(LinearLayout.HORIZONTAL);
        listRow.setPadding(0, dp(8), 0, dp(2));

        TextView lab = new TextView(this);
        lab.setText("名单");
        lab.setTextSize(13);
        lab.setTextColor(Color.parseColor("#212121"));
        listRow.addView(lab);

        spLists = new Spinner(this);
        listAdapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, new ArrayList<String>());
        listAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spLists.setAdapter(listAdapter);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.leftMargin = dp(6);
        listRow.addView(spLists, slp);

        spLists.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (suppressSpinner) return;
                Prefs.setActiveIndex(MainActivity.this, position);
                refreshChecks();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        Button add = new Button(this);
        add.setText("新建");
        add.setAllCaps(false);
        add.setTextSize(12);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                newListDialog();
            }
        });
        listRow.addView(add);

        Button del = new Button(this);
        del.setText("删除");
        del.setAllCaps(false);
        del.setTextSize(12);
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                deleteListDialog();
            }
        });
        listRow.addView(del);
        root.addView(listRow);

        etSearch = new EditText(this);
        etSearch.setSingleLine(true);
        etSearch.setHint("搜索应用名称");
        etSearch.setTextSize(13);
        etSearch.setPadding(dp(8), dp(4), dp(8), dp(4));
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                applyFilter();
            }
        });
        root.addView(etSearch);

        LinearLayout selRow = new LinearLayout(this);
        selRow.setOrientation(LinearLayout.HORIZONTAL);
        selRow.setPadding(0, dp(4), 0, dp(2));

        Button all = new Button(this);
        all.setText("全选");
        all.setAllCaps(false);
        all.setTextSize(12);
        all.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectVisible(true);
            }
        });
        selRow.addView(all);

        Button none = new Button(this);
        none.setText("全取消");
        none.setAllCaps(false);
        none.setTextSize(12);
        none.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectVisible(false);
            }
        });
        selRow.addView(none);

        tvCount = new TextView(this);
        tvCount.setTextSize(12);
        tvCount.setTextColor(Color.parseColor("#757575"));
        tvCount.setPadding(dp(8), 0, 0, 0);
        tvCount.setGravity(android.view.Gravity.CENTER_VERTICAL);
        selRow.addView(tvCount, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button diag = new Button(this);
        diag.setText("诊断");
        diag.setAllCaps(false);
        diag.setTextSize(12);
        diag.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDiag();
            }
        });
        selRow.addView(diag);
        root.addView(selRow);

        lvApps = new ListView(this);
        lvApps.setDividerHeight(0);
        adapter = new AppAdapter(this);
        lvApps.setAdapter(adapter);
        root.addView(lvApps, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView hint = new TextView(this);
        hint.setTextSize(11);
        hint.setTextColor(Color.parseColor("#FF6D00"));
        hint.setPadding(0, dp(6), 0, dp(2));
        hint.setText("下拉控制中心 → 编辑 → 添加「常亮」磁贴可一键开关；"
                + "「全选/全取消」只作用于当前搜索结果。");
        root.addView(hint);

        TextView footer = new TextView(this);
        footer.setTextSize(11);
        footer.setTextColor(Color.parseColor("#9E9E9E"));
        footer.setText("不联网、不读设备标识、不改系统设置；配置仅存于应用内部。");
        root.addView(footer);

        setContentView(root);
    }

    private void openUsageAccessSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            } catch (Throwable t2) {
                Toast.makeText(this, "请手动前往 设置 → 应用 → 特殊权限 → 使用情况访问",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    private void loadPrefs() {
        cbEnable.setChecked(Prefs.isEnabled(this));
        cbCharging.setChecked(Prefs.onlyCharging(this));
        cbBoot.setChecked(Prefs.bootStart(this));
        cbAlways.setChecked(Prefs.alwaysOn(this));
        cbCompat.setChecked(Prefs.compat(this));
    }

    private void updateStatus() {
        String svc = Prefs.isEnabled(this) ? "已启用" : "未启用";
        String perm = Foreground.hasUsageAccess(this) ? "已授权" : "未授权";
        tvStatus.setText("服务：" + svc + "　｜　使用情况访问：" + perm
                + "　｜　名单：" + currentName() + "（" + currentApps().size() + " 个）"
                + (Prefs.compat(this) ? "　｜　兼容模式" : ""));
        if (tvCount != null) {
            tvCount.setText("已选 " + currentApps().size() + " 个｜显示 " + visible.size() + " 个");
        }
    }

    /* ---------------- 名单 ---------------- */

    private void rebuildSpinner(int selectIndex) {
        suppressSpinner = true;
        listAdapter.clear();
        for (Prefs.AppList l : lists) listAdapter.add(l.name);
        listAdapter.notifyDataSetChanged();
        int idx = Math.max(0, Math.min(selectIndex, lists.size() - 1));
        spLists.setSelection(idx);
        suppressSpinner = false;
        Prefs.setActiveIndex(this, idx);
        refreshChecks();
    }

    private void refreshChecks() {
        adapter.notifyDataSetChanged();
        updateStatus();
    }

    private void newListDialog() {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText("名单" + (lists.size() + 1));
        input.setSelection(input.getText().length());
        new AlertDialog.Builder(this)
                .setTitle("新建名单")
                .setView(input)
                .setPositiveButton("创建", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String name = input.getText().toString().trim();
                        if (TextUtils.isEmpty(name)) {
                            Toast.makeText(MainActivity.this, "名称不能为空",
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        for (Prefs.AppList l : lists) {
                            if (l.name.equals(name)) {
                                Toast.makeText(MainActivity.this, "已有同名名单",
                                        Toast.LENGTH_SHORT).show();
                                return;
                            }
                        }
                        lists.add(new Prefs.AppList(name));
                        Prefs.saveLists(MainActivity.this, lists);
                        rebuildSpinner(lists.size() - 1);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void deleteListDialog() {
        if (lists.size() <= 1) {
            Toast.makeText(this, "至少保留一个名单", Toast.LENGTH_SHORT).show();
            return;
        }
        final int idx = Prefs.getActiveIndex(this);
        final String name = lists.get(Math.min(idx, lists.size() - 1)).name;
        new AlertDialog.Builder(this)
                .setTitle("删除名单")
                .setMessage("确定删除「" + name + "」？该名单内的选择会一并清除。")
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        int i = Prefs.getActiveIndex(MainActivity.this);
                        if (i >= 0 && i < lists.size()) lists.remove(i);
                        Prefs.saveLists(MainActivity.this, lists);
                        rebuildSpinner(Math.max(0, i - 1));
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /* ---------------- 应用列表 ---------------- */

    private void reloadApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN, null);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ris;
        try {
            ris = pm.queryIntentActivities(main, 0);
        } catch (Throwable t) {
            ris = new ArrayList<ResolveInfo>();
        }

        final Collator collator = Collator.getInstance(Locale.CHINA);
        List<Item> items = new ArrayList<Item>();
        for (ResolveInfo ri : ris) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (TextUtils.equals(pkg, getPackageName())) continue;
            String label;
            try {
                label = ri.loadLabel(pm).toString();
            } catch (Throwable t) {
                label = pkg;
            }
            if (TextUtils.isEmpty(label)) label = pkg;
            items.add(new Item(pkg, label));
        }
        Collections.sort(items, new Comparator<Item>() {
            @Override
            public int compare(Item a, Item b) {
                return collator.compare(a.label, b.label);
            }
        });

        allItems.clear();
        allItems.addAll(items);
        applyFilter();
        rebuildSpinner(Prefs.getActiveIndex(this));
    }

    private void applyFilter() {
        String q = etSearch == null ? "" : etSearch.getText().toString().trim().toLowerCase(Locale.getDefault());
        visible.clear();
        for (Item it : allItems) {
            if (q.length() == 0
                    || it.label.toLowerCase(Locale.getDefault()).contains(q)
                    || it.pkg.toLowerCase(Locale.getDefault()).contains(q)) {
                visible.add(it);
            }
        }
        adapter.notifyDataSetChanged();
        updateStatus();
    }

    private void toggle(String pkg) {
        Set<String> apps = currentApps();
        if (!apps.remove(pkg)) apps.add(pkg);
        Prefs.saveLists(this, lists);
        adapter.notifyDataSetChanged();
        updateStatus();
    }

    private void selectVisible(boolean select) {
        Set<String> apps = currentApps();
        for (Item it : visible) {
            if (select) {
                apps.add(it.pkg);
            } else {
                apps.remove(it.pkg);
            }
        }
        Prefs.saveLists(this, lists);
        adapter.notifyDataSetChanged();
        updateStatus();
        Toast.makeText(this, (select ? "已全选 " : "已取消 ") + visible.size() + " 个",
                Toast.LENGTH_SHORT).show();
    }

    /* ---------------- 诊断 ---------------- */

    private String labelOf(String pkg) {
        try {
            return getPackageManager()
                    .getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0))
                    .toString() + "（" + pkg + "）";
        } catch (Throwable t) {
            return pkg;
        }
    }

    private void showDiag() {
        boolean usage = Foreground.hasUsageAccess(this);
        boolean write = Settings.System.canWrite(this);
        boolean ignoring = true;
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null) ignoring = pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Throwable ignored) {
        }
        int timeout;
        try {
            timeout = Settings.System.getInt(getContentResolver(),
                    Settings.System.SCREEN_OFF_TIMEOUT, 30000);
        } catch (Throwable t) {
            timeout = -1;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("使用情况访问：").append(usage ? "已授权 ✓" : "未授权 ✗（未授权时不会常亮）").append("\n");
        sb.append("修改系统设置：").append(write ? "已授权 ✓" : "未授权（兼容模式需要）").append("\n");
        sb.append("唤醒锁：").append(Diag.need ? "持有中 ✓" : "未持有").append("\n");
        sb.append("最近前台：").append(Diag.fg == null ? "未取到" : labelOf(Diag.fg)).append("\n");
        sb.append("始终常亮：").append(Prefs.alwaysOn(this) ? "开" : "关").append("\n");
        sb.append("兼容模式：").append(Prefs.compat(this) ? "开" : "关").append("\n");
        sb.append("当前屏幕超时：").append(timeout <= 0 ? "未知"
                : (timeout == Integer.MAX_VALUE ? "无限" : (timeout / 1000) + " 秒")).append("\n");
        sb.append("电池优化：").append(ignoring ? "已豁免 ✓" : "仍受限（可能被清理）").append("\n");
        sb.append("\n若「唤醒锁：持有中」但屏幕仍熄灭，说明 ROM 忽略唤醒锁，请打开「兼容模式」。");

        new AlertDialog.Builder(this)
                .setTitle("运行诊断")
                .setMessage(sb.toString())
                .setPositiveButton("去关闭电池优化", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        requestIgnoreBattery();
                    }
                })
                .setNeutralButton("恢复屏幕超时", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        restoreTimeoutNow();
                        Toast.makeText(MainActivity.this, "已恢复原始屏幕超时",
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void restoreTimeoutNow() {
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

    private void requestIgnoreBattery() {
        try {
            startActivity(new Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Throwable t2) {
                Toast.makeText(this, "请在 设置 → 应用 → 常亮守护 → 省电策略 里选「无限制」",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    /* ---------------- 服务 ---------------- */

    private void syncService() {
        Intent svc = new Intent(this, KeepOnService.class);
        try {
            if (Prefs.isEnabled(this)) {
                if (Build.VERSION.SDK_INT >= 26) {
                    startForegroundService(svc);
                } else {
                    startService(svc);
                }
            } else {
                stopService(svc);
            }
        } catch (Throwable t) {
            Toast.makeText(this, "启动失败：" + t.getClass().getSimpleName(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    /* ---------------- 适配器 ---------------- */

    private static final class Item {
        final String pkg;
        final String label;

        Item(String pkg, String label) {
            this.pkg = pkg;
            this.label = label;
        }
    }

    private final class AppAdapter extends BaseAdapter {

        private final Context ctx;

        AppAdapter(Context c) {
            this.ctx = c;
        }

        @Override
        public int getCount() {
            return visible.size();
        }

        @Override
        public Object getItem(int position) {
            return visible.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            final Item it = visible.get(position);
            LinearLayout row;
            TextView tv;
            CheckBox cb;
            if (convertView instanceof LinearLayout) {
                row = (LinearLayout) convertView;
                tv = (TextView) row.getChildAt(0);
                cb = (CheckBox) row.getChildAt(1);
            } else {
                row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(dp(6), dp(10), dp(6), dp(10));
                row.setMinimumHeight(dp(44));
                row.setBackgroundColor(Color.WHITE);

                tv = new TextView(ctx);
                tv.setTextSize(14);
                tv.setTextColor(Color.parseColor("#212121"));
                row.addView(tv, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                cb = new CheckBox(ctx);
                cb.setClickable(false);
                cb.setFocusable(false);
                row.addView(cb);
            }
            tv.setText(it.label);
            cb.setChecked(currentApps().contains(it.pkg));

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggle(it.pkg);
                }
            });
            return row;
        }
    }
}
