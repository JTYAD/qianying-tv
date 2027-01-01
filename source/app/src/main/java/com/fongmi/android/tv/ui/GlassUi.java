package com.fongmi.android.tv.ui;

import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

import com.fongmi.android.tv.utils.ResUtil;

/**
 * 透明玻璃弹窗的公共样式（按《PY资源管理弹窗·透明玻璃版设计说明》V4）：
 *
 *  - 整块弹窗根容器做同一组通透变换：对比 1.14、饱和 1.32（ColorMatrix 作用在根视图上，
 *    子控件（文件行、按钮、文字）会一起被处理，避免「底板透了按钮没透」的色差）；
 *  - 外框极淡高光：2dp 白色 28% 描边 + 半透深色底板（#99262632、圆角 24dp）。
 */
public final class GlassUi {

    /** 对比度：P1 = (P - 118) * 1.14 + 118 */
    private static final float CONTRAST = 1.14f;
    private static final float CONTRAST_OFFSET = 118f * (1f - CONTRAST);
    /** 饱和度 */
    private static final float SATURATION = 1.32f;

    /** 玻璃底板：半透深灰蓝（比原来的 #B23A3A45 更透，让壁纸透出来；留 70% 底保证文字可读） */
    private static final int GLASS_FILL = 0xB3262632;
    /** 外框高光：白色 28% */
    private static final int GLASS_STROKE = 0x47FFFFFF;
    /** 浅色模式玻璃底（配浅色主题的深色文字）：浅灰白 85% + 淡白边 */
    private static final int GLASS_FILL_DAY = 0xD9EEF0F4;
    private static final int GLASS_STROKE_DAY = 0x33FFFFFF;

    private GlassUi() {
    }

    /** 对根容器做通透变换（对比 + 饱和），连同所有子控件一起生效。 */
    public static void enhance(View root) {
        if (root == null) return;
        try {
            ColorMatrix contrast = new ColorMatrix(new float[]{
                    CONTRAST, 0, 0, 0, CONTRAST_OFFSET,
                    0, CONTRAST, 0, 0, CONTRAST_OFFSET,
                    0, 0, CONTRAST, 0, CONTRAST_OFFSET,
                    0, 0, 0, 1, 0
            });
            ColorMatrix saturation = new ColorMatrix();
            saturation.setSaturation(SATURATION);
            contrast.postConcat(saturation);
            Paint paint = new Paint();
            paint.setColorFilter(new ColorMatrixColorFilter(contrast));
            root.setLayerType(View.LAYER_TYPE_HARDWARE, paint);
        } catch (Exception ignored) {
        }
    }

    /** 是否用深色玻璃底（手机版跟系统深浅走；TV 版恒为深色 —— TV 主题固定深色、文字是白的）。 */
    private static boolean isNight() {
        try {
            // TV 版（leanback）的 Theme.Base 继承 Theme.Material3.Dark.NoActionBar，弹窗文字一直是白色；
            // 但电视系统的 uiMode 多半是「非夜间」→ 以前按系统走会选成浅色玻璃底（GLASS_FILL_DAY），白字看不清。
            // 所以 TV 一律用深色玻璃底。
            if (com.fongmi.android.tv.utils.Util.isLeanback()) return true;
            return (com.fongmi.android.tv.App.get().getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                    == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        } catch (Exception e) {
            return true;
        }
    }

    /** 玻璃底板 drawable：半透底 + 2dp 高光描边 + 圆角（深色模式深底白边，浅色模式浅底淡边）。 */
    public static GradientDrawable glassDrawable(int cornerDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(ResUtil.dp2px(cornerDp));
        bg.setColor(isNight() ? GLASS_FILL : GLASS_FILL_DAY);
        bg.setStroke(ResUtil.dp2px(2), isNight() ? GLASS_STROKE : GLASS_STROKE_DAY);
        return bg;
    }

    /** 底部弹层用的玻璃底板：只有上面两个角圆角（贴屏幕底部）。 */
    public static GradientDrawable glassTopDrawable(int cornerDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        float r = ResUtil.dp2px(cornerDp);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        bg.setColor(isNight() ? GLASS_FILL : GLASS_FILL_DAY);
        bg.setStroke(ResUtil.dp2px(2), isNight() ? GLASS_STROKE : GLASS_STROKE_DAY);
        return bg;
    }

    /** 底部弹层 / 侧边弹层：窗口透明 + 模糊（S+）+ 面板玻璃底 + 通透变换。 */
    public static void applySheet(android.app.Dialog dialog, android.view.View sheet, boolean topOnly) {
        if (dialog == null || sheet == null) return;
        try {
            android.view.Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    window.setBackgroundBlurRadius(ResUtil.dp2px(24));
                }
            }
            sheet.setBackground(topOnly ? glassTopDrawable(24) : glassDrawable(24));
            enhance(sheet);
        } catch (Exception ignored) {
        }
    }
}
