package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ViewDanmakuSettingPanelBinding;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * 弹幕设置面板：启用弹幕、弹幕颜色（原色/随机/固定/渐变色）、字号/行距/透明度/速度/显示区域/帧率/跟随倍速，
 * 以及弹幕接口（搜索接口 / 弹弹Play v2 / LogVar 兼容）和自定义名称。
 *
 * 竖屏 → 底部浮层，宽度铺满、高度 60%；横屏/电视 → 右下角小面板，宽 300dp、高度 78%。内容可上下滑动。
 */
public final class DanmakuSettingDialog extends DialogFragment {

    public interface Listener {

        void onDanmakuSettingChanged();
    }

    private ViewDanmakuSettingPanelBinding binding;
    private Listener listener;

    public static DanmakuSettingDialog create() {
        return new DanmakuSettingDialog();
    }

    public static DanmakuSettingDialog create(Listener listener) {
        DanmakuSettingDialog dialog = new DanmakuSettingDialog();
        dialog.listener = listener;
        return dialog;
    }

    public DanmakuSettingDialog setListener(Listener listener) {
        this.listener = listener;
        return this;
    }

    public void show(Fragment fragment) {
        show(fragment.getChildFragmentManager(), "danmaku_setting");
    }

    public void show(FragmentActivity activity) {
        show(activity.getSupportFragmentManager(), "danmaku_setting");
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        binding = ViewDanmakuSettingPanelBinding.inflate(LayoutInflater.from(requireActivity()));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(ResUtil.dp2px(20));
        bg.setColor(0xF21C1C22);
        binding.getRoot().setBackground(bg);
        initView();
        Dialog dialog = new MaterialAlertDialogBuilder(requireActivity()).setView(binding.getRoot()).create();
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.setOnShowListener(d -> applyWindow());
        return dialog;
    }

    @Override
    public void onStart() {
        super.onStart();
        applyWindow();
        if (binding != null) binding.getRoot().post(this::applyWindow);
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (binding != null) binding.getRoot().post(this::applyWindow);
    }

    /** 竖屏：贴底浮层（宽铺满、高 60%）；横屏/电视：右下角小面板（宽 300dp、高 78%）。尺寸取 Configuration，旋转后能跟随。 */
    private void applyWindow() {
        Dialog dialog = getDialog();
        if (dialog == null || binding == null) return;
        Window window = dialog.getWindow();
        if (window == null) return;
        int[] screen = screenSize();
        int width = screen[0], height = screen[1];
        boolean side = width > height || com.fongmi.android.tv.utils.Util.isLeanback();
        int margin = ResUtil.dp2px(side ? 12 : 8);
        int panelWidth = side ? Math.min(ResUtil.dp2px(300), (int) (width * 0.30f)) : width;
        int panelHeight = (int) (height * (side ? 0.78f : 0.60f));
        WindowManager.LayoutParams params = window.getAttributes();
        params.width = panelWidth;
        params.height = panelHeight;
        params.gravity = side ? (Gravity.END | Gravity.BOTTOM) : Gravity.BOTTOM;
        params.x = side ? margin : 0;
        params.y = side ? margin : bottomInset();
        window.setAttributes(params);
        window.setLayout(panelWidth, panelHeight);
    }

    /** 竖屏贴底时给导航栏让出位置，避免被系统导航条盖住。 */
    private int bottomInset() {
        Window window = getDialog() == null ? null : getDialog().getWindow();
        View decor = window == null ? null : window.getDecorView();
        if (decor == null) return ResUtil.dp2px(8);
        WindowInsets insets = decor.getRootWindowInsets();
        int nav = 0;
        if (insets != null) nav = insets.getSystemWindowInsetBottom();
        return Math.max(nav, ResUtil.dp2px(8));
    }

    /** 当前屏幕可用宽高（px）：优先 Configuration（旋转后会更新），异常时退回 DisplayMetrics。 */
    private int[] screenSize() {
        Configuration cfg = getResources().getConfiguration();
        float density = getResources().getDisplayMetrics().density;
        int width = (int) (cfg.screenWidthDp * density);
        int height = (int) (cfg.screenHeightDp * density);
        if (width <= 0 || height <= 0) {
            width = getResources().getDisplayMetrics().widthPixels;
            height = getResources().getDisplayMetrics().heightPixels;
        }
        return new int[]{width, height};
    }

    private void initView() {
        bindReset();
        bindEnable();
        bindColors();
        bindSliders();
        bindFps();
        bindFollowSpeed();
        bindService();
        bindApi();
        bindName();
    }

    private void bindReset() {
        binding.reset.setOnClickListener(view -> {
            DanmakuSetting.reset();
            refreshAll();
            notifyChanged();
        });
    }

    private void refreshAll() {
        binding.enableSwitch.setChecked(DanmakuSetting.isEnabled());
        binding.colorModeText.setText(DanmakuSetting.colorModeName());
        bindColors();
        binding.textSizeSlider.setValue(DanmakuSetting.getTextSize());
        binding.textSizeValue.setText(String.valueOf(DanmakuSetting.getTextSize()));
        binding.lineSpacingSlider.setValue(DanmakuSetting.getLineSpacing());
        binding.lineSpacingValue.setText(String.format("%.1f", DanmakuSetting.getLineSpacing()));
        binding.alphaSlider.setValue(DanmakuSetting.getAlpha());
        binding.alphaValue.setText(DanmakuSetting.getAlpha() + "%");
        binding.speedSlider.setValue(DanmakuSetting.getSpeed());
        binding.speedValue.setText(String.format("%.1fx", DanmakuSetting.getSpeed()));
        binding.areaSlider.setValue(DanmakuSetting.getArea());
        binding.areaValue.setText(DanmakuSetting.getArea() + "%");
        binding.fpsValue.setText(DanmakuSetting.getFps() + " ▼");
        binding.followSwitch.setChecked(DanmakuSetting.isFollowSpeed());
        binding.serviceRow.setText(DanmakuSetting.serviceName(DanmakuSetting.getService()));
        binding.apiRow.setText(DanmakuSetting.getApi().isEmpty() ? getString(R.string.danmaku_api_hint) : DanmakuSetting.getApi());
        binding.nameRow.setText(DanmakuSetting.getName().isEmpty() ? getString(R.string.danmaku_name_hint) : DanmakuSetting.getName());
    }

    private void bindEnable() {
        binding.enableSwitch.setChecked(DanmakuSetting.isEnabled());
        binding.enableRow.setOnClickListener(view -> {
            boolean next = !DanmakuSetting.isEnabled();
            DanmakuSetting.putEnabled(next);
            binding.enableSwitch.setChecked(next);
            notifyChanged();
        });
    }

    private void bindColors() {
        binding.colorGroup.removeAllViews();
        int size = ResUtil.dp2px(19);
        int margin = ResUtil.dp2px(3);
        for (int color : DanmakuSetting.COLORS) {
            View dot = new View(requireActivity());
            ViewGroup.MarginLayoutParams params = new ViewGroup.MarginLayoutParams(size, size);
            params.setMarginEnd(margin);
            dot.setLayoutParams(params);
            GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.OVAL);
            shape.setColor(color);
            shape.setStroke(ResUtil.dp2px(2), isSelectedColor(color) ? Color.WHITE : 0x33FFFFFF);
            dot.setBackground(shape);
            dot.setOnClickListener(view -> {
                DanmakuSetting.putColorMode(DanmakuSetting.COLOR_FIXED);
                DanmakuSetting.putColor(color);
                binding.colorModeText.setText(DanmakuSetting.colorModeName());
                bindColors();
                notifyChanged();
            });
            binding.colorGroup.addView(dot);
        }
        binding.colorModeText.setText(DanmakuSetting.colorModeName());
        binding.colorModeText.setOnClickListener(view -> cycleColorMode());
    }

    private boolean isSelectedColor(int color) {
        return DanmakuSetting.getColorMode() == DanmakuSetting.COLOR_FIXED && DanmakuSetting.getColor() == color;
    }

    private void cycleColorMode() {
        int mode = (DanmakuSetting.getColorMode() + 1) % 4;
        DanmakuSetting.putColorMode(mode);
        binding.colorModeText.setText(DanmakuSetting.colorModeName());
        bindColors();
        notifyChanged();
    }

    private void bindSliders() {
        binding.textSizeSlider.setValue(DanmakuSetting.getTextSize());
        binding.textSizeValue.setText(String.valueOf(DanmakuSetting.getTextSize()));
        binding.textSizeSlider.addOnChangeListener((slider, value, fromUser) -> {
            DanmakuSetting.putTextSize(Math.round(value));
            binding.textSizeValue.setText(String.valueOf(Math.round(value)));
            notifyChanged();
        });
        binding.lineSpacingSlider.setValue(DanmakuSetting.getLineSpacing());
        binding.lineSpacingValue.setText(String.format("%.1f", DanmakuSetting.getLineSpacing()));
        binding.lineSpacingSlider.addOnChangeListener((slider, value, fromUser) -> {
            DanmakuSetting.putLineSpacing(value);
            binding.lineSpacingValue.setText(String.format("%.1f", value));
            notifyChanged();
        });
        binding.alphaSlider.setValue(DanmakuSetting.getAlpha());
        binding.alphaValue.setText(DanmakuSetting.getAlpha() + "%");
        binding.alphaSlider.addOnChangeListener((slider, value, fromUser) -> {
            DanmakuSetting.putAlpha(Math.round(value));
            binding.alphaValue.setText(Math.round(value) + "%");
            notifyChanged();
        });
        binding.speedSlider.setValue(DanmakuSetting.getSpeed());
        binding.speedValue.setText(String.format("%.1fx", DanmakuSetting.getSpeed()));
        binding.speedSlider.addOnChangeListener((slider, value, fromUser) -> {
            DanmakuSetting.putSpeed(value);
            binding.speedValue.setText(String.format("%.1fx", value));
            notifyChanged();
        });
        binding.areaSlider.setValue(DanmakuSetting.getArea());
        binding.areaValue.setText(DanmakuSetting.getArea() + "%");
        binding.areaSlider.addOnChangeListener((slider, value, fromUser) -> {
            DanmakuSetting.putArea(Math.round(value));
            binding.areaValue.setText(Math.round(value) + "%");
            notifyChanged();
        });
    }

    private void bindFps() {
        binding.fpsValue.setText(DanmakuSetting.getFps() + " ▼");
        binding.fpsValue.setOnClickListener(view -> {
            int current = DanmakuSetting.getFps();
            int index = 0;
            for (int i = 0; i < DanmakuSetting.FPS.length; i++) if (DanmakuSetting.FPS[i] == current) index = i;
            int next = DanmakuSetting.FPS[(index + 1) % DanmakuSetting.FPS.length];
            DanmakuSetting.putFps(next);
            binding.fpsValue.setText(next + " ▼");
            notifyChanged();
        });
    }

    private void bindFollowSpeed() {
        binding.followSwitch.setChecked(DanmakuSetting.isFollowSpeed());
        binding.followSwitch.setOnCheckedChangeListener((button, checked) -> {
            DanmakuSetting.putFollowSpeed(checked);
            notifyChanged();
        });
    }

    private void bindService() {
        binding.serviceRow.setText(DanmakuSetting.serviceName(DanmakuSetting.getService()));
        View.OnClickListener click = view -> new MaterialAlertDialogBuilder(requireActivity())
                .setTitle(R.string.danmaku_service_title)
                .setSingleChoiceItems(new String[]{DanmakuSetting.serviceName(0), DanmakuSetting.serviceName(1), DanmakuSetting.serviceName(2), DanmakuSetting.serviceName(3)}, DanmakuSetting.getService(), (dialog, which) -> {
                    DanmakuSetting.putService(which);
                    if (binding != null) binding.serviceRow.setText(DanmakuSetting.serviceName(which));
                    notifyChanged();
                    dialog.dismiss();
                })
                .show();
        binding.serviceRow.setOnClickListener(click);
        binding.serviceLabel.setOnClickListener(click);
    }

    private void bindApi() {
        String api = DanmakuSetting.getApi();
        binding.apiRow.setText(api.isEmpty() ? getString(R.string.danmaku_api_hint) : api);
        binding.apiRow.setOnClickListener(view -> openInput(R.string.danmaku_api, DanmakuSetting.getApi(), "https://example.com/danmaku/search?name={name}&episode={episode}", value -> {
            DanmakuSetting.putApi(value);
            if (binding != null) binding.apiRow.setText(value.isEmpty() ? getString(R.string.danmaku_api_hint) : value);
            notifyChanged();
        }));
    }

    private void bindName() {
        String name = DanmakuSetting.getName();
        binding.nameRow.setText(name.isEmpty() ? getString(R.string.danmaku_name_hint) : name);
        binding.nameRow.setOnClickListener(view -> openInput(R.string.danmaku_name, DanmakuSetting.getName(), getString(R.string.danmaku_name_hint), value -> {
            DanmakuSetting.putName(value);
            if (binding != null) binding.nameRow.setText(value.isEmpty() ? getString(R.string.danmaku_name_hint) : value);
            notifyChanged();
        }));
    }

    private void openInput(int titleRes, String value, String hint, InputDialog.Callback callback) {
        // 用资源 id 传标题（不能在这里 getString —— InputDialog 还没 attach 会崩）
        new InputDialog().title(titleRes).value(value).hint(hint).callback(callback).show(getChildFragmentManager(), null);
    }

    private void notifyChanged() {
        if (listener != null) listener.onDanmakuSettingChanged();
        else if (getParentFragment() instanceof Listener parent) parent.onDanmakuSettingChanged();
        else if (getActivity() instanceof Listener activity) activity.onDanmakuSettingChanged();
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
