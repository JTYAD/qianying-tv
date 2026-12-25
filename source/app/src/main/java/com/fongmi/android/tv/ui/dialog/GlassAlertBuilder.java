package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import androidx.appcompat.app.AlertDialog;

import com.fongmi.android.tv.ui.GlassUi;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * 统一玻璃样式的 MaterialAlertDialogBuilder（透明玻璃弹窗）：用法与 MaterialAlertDialogBuilder 完全一致，
 * 只是 create() 出来的弹窗自动套上玻璃样式：
 *  - 窗口背景透明，面板换成铜鼓（半透深色底 + 2dp 白色 28% 外框高光 + 24dp 圆角）；
 *  - Android 12+ 加背景模糊（磨砂玻璃感）；
 *  - 内容根容器做通透变换（对比 1.14 / 饱和 1.32，子控件一起处理，不会有色差）。
 */
public class GlassAlertBuilder extends MaterialAlertDialogBuilder {

    public GlassAlertBuilder(android.content.Context context) {
        super(context);
    }

    public GlassAlertBuilder(android.content.Context context, int themeResId) {
        super(context, themeResId);
    }

    @Override
    public AlertDialog create() {
        AlertDialog dialog = super.create();
        applyGlass(dialog);
        return dialog;
    }

    /** 把玻璃样式套到 dialog 上（窗口底 + 面板 + 模糊 + 通透变换）。 */
    static void applyGlass(Dialog dialog) {
        if (dialog == null) return;
        try {
            Window window = dialog.getWindow();
            if (window == null) return;
            // 面板就是窗口背景：换成玻璃 drawable（半透底 + 白描边 + 24dp 圆角）
            window.setBackgroundDrawable(GlassUi.glassDrawable(24));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                window.setBackgroundBlurRadius(ResUtil.dp2px(24));
            }
            // 圆角外边多余阴影/留白：不加 insets，靠 window 自己尺寸
            // 弹窗背后压暗一点，玻璃底透出来的内容不至于抢文字
            WindowManager.LayoutParams params = window.getAttributes();
            params.dimAmount = 0.45f;
            window.setAttributes(params);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            // 内容根容器做通透变换（等首次布局时再找，确保 content 子视图已存在）
            View decor = window.getDecorView();
            if (decor != null) {
                decor.post(() -> {
                    View content = decor.findViewById(android.R.id.content);
                    if (content instanceof android.view.ViewGroup group && group.getChildCount() > 0) {
                        GlassUi.enhance(group.getChildAt(0));
                    } else {
                        GlassUi.enhance(decor);
                    }
                });
            }
        } catch (Exception ignored) {
        }
    }
}
