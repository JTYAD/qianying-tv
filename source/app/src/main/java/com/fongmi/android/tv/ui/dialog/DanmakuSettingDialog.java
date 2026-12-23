package com.fongmi.android.tv.ui.dialog;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ViewDanmakuSettingPanelBinding;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * 弹幕设置面板：启用弹幕、弹幕颜色（默认/随机/固定/渐变色）、字号/行距/透明度/速度/显示区域/帧率/跟随倍速，
 * 以及弹幕接口（搜索接口 / 弹弹Play v2 / LogVar 兼容）和自定义名称。
 */
public final class DanmakuSettingDialog extends BaseBottomSheetDialog {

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

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return binding = ViewDanmakuSettingPanelBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        bindEnable();
        bindColors();
        bindSliders();
        bindFps();
        bindFollowSpeed();
        bindService();
        bindApi();
        bindName();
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
        for (int i = 0; i < DanmakuSetting.COLORS.length; i++) {
            int color = DanmakuSetting.COLORS[i];
            View dot = new View(requireContext());
            int size = dp(28);
            int margin = dp(4);
            ViewGroup.MarginLayoutParams params = new ViewGroup.MarginLayoutParams(size, size);
            params.setMarginEnd(margin);
            dot.setLayoutParams(params);
            GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.OVAL);
            shape.setColor(color);
            shape.setStroke(dp(2), isSelectedColor(color) ? Color.WHITE : Color.TRANSPARENT);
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
        if (mode == DanmakuSetting.COLOR_FIXED) mode = DanmakuSetting.COLOR_FIXED;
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
        binding.serviceRow.setOnClickListener(view -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.danmaku_service_title)
                .setSingleChoiceItems(new String[]{DanmakuSetting.serviceName(0), DanmakuSetting.serviceName(1), DanmakuSetting.serviceName(2), DanmakuSetting.serviceName(3)}, DanmakuSetting.getService(), (dialog, which) -> {
                    DanmakuSetting.putService(which);
                    binding.serviceRow.setText(DanmakuSetting.serviceName(which));
                    notifyChanged();
                    dialog.dismiss();
                })
                .show());
    }

    private void bindApi() {
        String api = DanmakuSetting.getApi();
        binding.apiRow.setText(api.isEmpty() ? getString(R.string.danmaku_api_hint) : api);
        binding.apiRow.setOnClickListener(view -> new InputDialog().title(R.string.danmaku_api).value(DanmakuSetting.getApi()).hint("https://example.com/danmaku/search?name={name}&episode={episode}").callback(value -> {
            DanmakuSetting.putApi(value);
            binding.apiRow.setText(value.isEmpty() ? getString(R.string.danmaku_api_hint) : value);
            notifyChanged();
        }).show(getChildFragmentManager(), null));
    }

    private void bindName() {
        String name = DanmakuSetting.getName();
        binding.nameRow.setText(name.isEmpty() ? getString(R.string.danmaku_name_hint) : name);
        binding.nameRow.setOnClickListener(view -> new InputDialog().title(R.string.danmaku_name).value(DanmakuSetting.getName()).hint(getString(R.string.danmaku_name_hint)).callback(value -> {
            DanmakuSetting.putName(value);
            binding.nameRow.setText(value.isEmpty() ? getString(R.string.danmaku_name_hint) : value);
            notifyChanged();
        }).show(getChildFragmentManager(), null));
    }

    private void notifyChanged() {
        if (listener != null) listener.onDanmakuSettingChanged();
        else if (getParentFragment() instanceof Listener parent) parent.onDanmakuSettingChanged();
        else if (getActivity() instanceof Listener activity) activity.onDanmakuSettingChanged();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
