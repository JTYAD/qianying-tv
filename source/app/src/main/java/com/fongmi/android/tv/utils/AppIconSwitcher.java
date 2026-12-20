package com.fongmi.android.tv.utils;

import android.content.ComponentName;
import android.content.pm.PackageManager;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.setting.Setting;

/** 切换桌面图标：用 activity-alias 实现，只启用当前选中的那个别名。 */
public final class AppIconSwitcher {

    private static final String PACKAGE = "com.fongmi.android.tv";
    private static final String PREFIX = PACKAGE + ".ui.activity.";

    private AppIconSwitcher() {
    }

    /** 按当前设置同步图标（App 启动时调用，保证系统状态与设置一致）。 */
    public static void apply() {
        apply(Setting.getIconStyle());
    }

    public static void apply(int style) {
        int builtin = Math.max(0, Math.min(style, Setting.IconStyles.length - 1));
        PackageManager manager = App.get().getPackageManager();
        for (int i = 0; i < Setting.IconStyles.length; i++) {
            ComponentName name = new ComponentName(PACKAGE, PREFIX + Setting.IconStyles[i]);
            int state = i == builtin ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
            try {
                manager.setComponentEnabledSetting(name, state, PackageManager.DONT_KILL_APP);
            } catch (Exception e) {
                Notify.show(e.getMessage() == null ? e.toString() : e.getMessage());
            }
        }
        Setting.putIconStyle(builtin);
    }
}
