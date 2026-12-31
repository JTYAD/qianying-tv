package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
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

import java.util.List;

/**
 * 弹幕设置面板：启用弹幕、弹幕颜色、字号/行距/透明度/速度/显示区域（横线穿过小爱心的滑块）、帧率、跟随倍速、
 * 自动采集开关、可添加多条的自定义搜索接口。
 *
 * 背景为磨砂透明（半透明底 + 窗口模糊）。竖屏 → 贴底浮层；横屏/电视 → 右下角小面板。
 */
public final class DanmakuSettingDialog extends DialogFragment {

    public interface Listener {

        void onDanmakuSettingChanged();

        /** 2.3.6：时间偏移滑杆 / ±5 秒 / 归零改动时回调（默认空实现，旧调用方不用改）。 */
        default void onDanmakuOffsetChanged(long seconds) {
        }
    }

    private ViewDanmakuSettingPanelBinding binding;
    private Listener listener;
    private boolean testing;
    /** 2.3.6：从播放菜单「时间偏移微调」进来时，打开后直接把焦点/滚动定位到偏移滑杆。 */
    private boolean focusOffset;
    /** 2.3.6：当前色点（重建后按索引恢复 TV 焦点）。 */
    private final java.util.List<View> colorDots = new java.util.ArrayList<>();
    /** 手机网页推送了新接口时刷新列表（面板开着的时候也要看得到）。 */
    private final Runnable apiListener = () -> {
        if (binding != null) refreshApiList();
    };

    public static DanmakuSettingDialog create() {
        return new DanmakuSettingDialog();
    }

    public static DanmakuSettingDialog create(Listener listener) {
        DanmakuSettingDialog dialog = new DanmakuSettingDialog();
        dialog.listener = listener;
        return dialog;
    }

    /** 2.3.6：从播放菜单「时间偏移微调」打开的入口（打开后定位到时间偏移滑杆）。 */
    public static DanmakuSettingDialog createForOffset() {
        DanmakuSettingDialog dialog = new DanmakuSettingDialog();
        dialog.focusOffset = true;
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
        // 磨砂透明底：用 XML 的 shape（半透灰蓝 + 白边）；Android 12+ 再加窗口模糊
        binding.getRoot().setBackgroundResource(R.drawable.shape_danmaku_frost);
        com.fongmi.android.tv.ui.GlassUi.enhance(binding.getRoot());
        initView();
        // 手机（触摸）：卡片点一下即生效，不用先点一次拿焦点；「启用弹幕」那行保持原样
        if (com.fongmi.android.tv.utils.Util.isMobile()) com.fongmi.android.tv.utils.Util.oneTapClicks(binding.getRoot(), R.id.enableRow);
        Dialog dialog = new GlassAlertBuilder(requireActivity()).setView(binding.getRoot()).create();
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        DanmakuSetting.addListener(apiListener);
        dialog.setOnShowListener(d -> {
            applyWindow();
            if (binding != null) {
                if (focusOffset) {
                    // 从「时间偏移微调」进来：直接把焦点/滚动定位到偏移滑杆（TV 有焦点，手机上也会滚到该处）
                    binding.offsetSeek.post(() -> {
                        if (binding != null) binding.offsetSeek.requestFocus();
                    });
                } else if (com.fongmi.android.tv.utils.Util.isLeanback()) {
                    // TV：打开面板就把焦点放到第一项（启用弹幕行），遥控器一进来就能看到整块高亮
                    binding.enableRow.post(binding.enableRow::requestFocus);
                }
            }
        });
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

    /** 竖屏：贴底浮层（宽铺满、高 72%）；横屏/电视：右下角面板（宽 420dp / 42% 屏宽、高 86%）。 */
    private void applyWindow() {
        Dialog dialog = getDialog();
        if (dialog == null || binding == null) return;
        Window window = dialog.getWindow();
        if (window == null) return;
        int[] screen = screenSize();
        int width = screen[0], height = screen[1];
        boolean side = width > height || com.fongmi.android.tv.utils.Util.isLeanback();
        int margin = ResUtil.dp2px(side ? 12 : 8);
        // 2.3.8：整体缩一圈 —— 竖屏不再铺满整宽（约 84% 宽、62% 高），横屏/TV 由 420dp/86% 收到 380dp/80%
        int panelWidth = side ? Math.min(ResUtil.dp2px(380), (int) (width * 0.38f)) : Math.min((int) (width * 0.88f), ResUtil.dp2px(330));
        int panelHeight = (int) (height * (side ? 0.80f : 0.62f));
        WindowManager.LayoutParams params = window.getAttributes();
        params.width = panelWidth;
        params.height = panelHeight;
        params.gravity = side ? (Gravity.END | Gravity.BOTTOM) : Gravity.BOTTOM;
        params.x = side ? margin : 0;
        params.y = side ? margin : bottomInset();
        window.setAttributes(params);
        window.setLayout(panelWidth, panelHeight);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) window.setBackgroundBlurRadius(ResUtil.dp2px(24));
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
        bindTimeout();
        bindOffset();
        bindFollowSpeed();
        bindAuto();
        bindApiList();
        refreshAll();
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
        binding.textSizeSeek.setValue(DanmakuSetting.getTextSize());
        binding.textSizeValue.setText(String.valueOf(DanmakuSetting.getTextSize()));
        binding.lineSpacingSeek.setValue(DanmakuSetting.getLineSpacing());
        binding.lineSpacingValue.setText(String.format("%.1f", DanmakuSetting.getLineSpacing()));
        binding.alphaSeek.setValue(DanmakuSetting.getAlpha());
        binding.alphaValue.setText(DanmakuSetting.getAlpha() + "%");
        binding.speedSeek.setValue(DanmakuSetting.getSpeed());
        binding.speedValue.setText(String.format("%.1fx", DanmakuSetting.getSpeed()));
        binding.areaSeek.setValue(DanmakuSetting.getArea());
        binding.areaValue.setText(DanmakuSetting.getArea() + "%");
        binding.fpsBtn.setText(getString(R.string.danmaku_fps_title) + " " + DanmakuSetting.getFps() + " ▼");
        binding.timeoutBtn.setText(getString(R.string.danmaku_timeout_title) + " " + getString(R.string.danmaku_timeout_value, DanmakuSetting.getTimeoutMs() / 1000));
        refreshOffset();
        binding.followSwitch.setChecked(DanmakuSetting.isFollowSpeed());
        binding.autoSwitch.setChecked(DanmakuSetting.isAuto());
        binding.autoHint.setText(DanmakuSetting.isAuto() ? R.string.danmaku_auto_on_hint : R.string.danmaku_auto_off_hint);
        refreshApiList();
    }

    /** 启用弹幕：开关自己带监听（之前只给整行设了点击，点开关本身不落盘，导致关闭没反应）。 */
    private void bindEnable() {
        binding.enableSwitch.setChecked(DanmakuSetting.isEnabled());
        binding.enableSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (DanmakuSetting.isEnabled() == checked) return;
            DanmakuSetting.putEnabled(checked);
            notifyChanged();
        });
        binding.enableRow.setOnClickListener(view -> binding.enableSwitch.toggle());
    }

    private void bindColors() {
        binding.colorGroup.removeAllViews();
        colorDots.clear();
        int size = ResUtil.dp2px(28);
        boolean mobile = com.fongmi.android.tv.utils.Util.isMobile();
        java.util.List<View> dots = colorDots;
        int firstDotId = 0;
        int selectedDotId = 0;
        int colorIndex = 0;
        for (final int color : DanmakuSetting.COLORS) {
            final int index = colorIndex++;
            // 2.3.6：9 个色点改用等分槽位（weight=1）均匀铺满整行，圆点 28dp，间距随面板宽度自动拉开
            android.widget.FrameLayout slot = new android.widget.FrameLayout(requireActivity());
            // 注意：colorGroup 是 LinearLayoutCompat，params 必须用它自己的 LayoutParams —— 传 android.widget.LinearLayout.LayoutParams 会被转成无 weight 的 0 宽（色点整排看不见）
            androidx.appcompat.widget.LinearLayoutCompat.LayoutParams slotParams = new androidx.appcompat.widget.LinearLayoutCompat.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            slot.setLayoutParams(slotParams);
            slot.setClickable(false);
            slot.setFocusable(false);
            View dot = new View(requireActivity());
            android.widget.FrameLayout.LayoutParams dotParams = new android.widget.FrameLayout.LayoutParams(size, size, Gravity.CENTER);
            dot.setLayoutParams(dotParams);
            android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
            states.addState(new int[]{android.R.attr.state_focused}, colorDot(color, true));
            states.addState(new int[]{android.R.attr.state_pressed}, colorDot(color, true));
            states.addState(new int[]{}, colorDot(color, isSelectedColor(color)));
            dot.setBackground(states);
            dot.setId(android.view.View.generateViewId());
            dot.setFocusable(true);
            dot.setFocusableInTouchMode(!mobile);
            dot.setClickable(true);
            dot.setOnFocusChangeListener((view, hasFocus) -> {
                float scale = hasFocus ? 1.15f : 1f;
                view.setScaleX(scale);
                view.setScaleY(scale);
            });
            dot.setOnClickListener(view -> {
                DanmakuSetting.putColorMode(DanmakuSetting.COLOR_FIXED);
                DanmakuSetting.putColor(color);
                binding.colorModeText.setText(DanmakuSetting.colorModeName());
                bindColors();
                // 色点整排重建后把 TV 焦点放回刚选中的那颗（不然就掉回标题行）
                if (index < colorDots.size() && !mobile) colorDots.get(index).post(colorDots.get(index)::requestFocus);
                notifyChanged();
            });
            slot.addView(dot);
            binding.colorGroup.addView(slot);
            if (firstDotId == 0) firstDotId = dot.getId();
            if (isSelectedColor(color) && selectedDotId == 0) selectedDotId = dot.getId();
            colorDots.add(dot);
        }
        // TV 焦点链：颜色模式 ↓ 进色点（选中那点，没有就第一个）；色点左右逐点走；色点 ↑ 回模式、↓ 进字号滑杆
        for (int i = 0; i < dots.size(); i++) {
            View dot = dots.get(i);
            dot.setNextFocusUpId(R.id.colorModeText);
            dot.setNextFocusDownId(R.id.textSizeSeek);
            if (i > 0) dot.setNextFocusLeftId(dots.get(i - 1).getId());
            if (i + 1 < dots.size()) dot.setNextFocusRightId(dots.get(i + 1).getId());
        }
        if (binding.colorModeText != null) binding.colorModeText.setNextFocusDownId(selectedDotId != 0 ? selectedDotId : firstDotId);
        binding.colorModeText.setText(DanmakuSetting.colorModeName());
        binding.colorModeText.setOnClickListener(view -> cycleColorMode());
    }

    /** 色点背景：焦点态白粗描边，选中态白细描边，其它淡描边。 */
    private android.graphics.drawable.GradientDrawable colorDot(int color, boolean ring) {
        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
        shape.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        shape.setColor(color);
        shape.setStroke(ResUtil.dp2px(ring ? 3 : 2), ring ? Color.WHITE : 0x33FFFFFF);
        return shape;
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
        bindSeek(binding.textSizeSeek, 10, 40, 1, DanmakuSetting.getTextSize(), value -> {
            DanmakuSetting.putTextSize(Math.round(value));
            binding.textSizeValue.setText(String.valueOf(Math.round(value)));
            notifyChanged();
        });
        bindSeek(binding.lineSpacingSeek, 0.8f, 2.0f, 0.1f, DanmakuSetting.getLineSpacing(), value -> {
            DanmakuSetting.putLineSpacing(value);
            binding.lineSpacingValue.setText(String.format("%.1f", value));
            notifyChanged();
        });
        bindSeek(binding.alphaSeek, 10, 100, 5, DanmakuSetting.getAlpha(), value -> {
            DanmakuSetting.putAlpha(Math.round(value));
            binding.alphaValue.setText(Math.round(value) + "%");
            notifyChanged();
        });
        bindSeek(binding.speedSeek, 0.3f, 2.0f, 0.1f, DanmakuSetting.getSpeed(), value -> {
            DanmakuSetting.putSpeed(value);
            binding.speedValue.setText(String.format("%.1fx", value));
            notifyChanged();
        });
        bindSeek(binding.areaSeek, 10, 100, 5, DanmakuSetting.getArea(), value -> {
            DanmakuSetting.putArea(Math.round(value));
            binding.areaValue.setText(Math.round(value) + "%");
            notifyChanged();
        });
    }

    private void bindSeek(com.fongmi.android.tv.ui.custom.HeartSeekBar seek, float min, float max, float step, float value, com.fongmi.android.tv.ui.custom.HeartSeekBar.OnValueChanged callback) {
        seek.setRange(min, max, step);
        seek.setValue(value);
        seek.setOnValueChanged(callback);
    }

    private void bindFps() {
        binding.fpsBtn.setText(getString(R.string.danmaku_fps_title) + " " + DanmakuSetting.getFps() + " ▼");
        binding.fpsBtn.setOnClickListener(view -> pickFps());
    }

    /** 2.3.6：帧率不再是点一下切下一档，改为浅色数值选择弹窗（30 / 60 / 90 / 120）。 */
    private void pickFps() {
        int[] values = DanmakuSetting.FPS;
        String[] labels = new String[values.length];
        int checked = 0;
        for (int i = 0; i < values.length; i++) {
            labels[i] = values[i] + " FPS";
            if (values[i] == DanmakuSetting.getFps()) checked = i;
        }
        DanmakuValuePicker.show(getChildFragmentManager(), labels, checked, index -> {
            if (index < 0 || index >= values.length) return;
            DanmakuSetting.putFps(values[index]);
            if (binding != null) binding.fpsBtn.setText(getString(R.string.danmaku_fps_title) + " " + values[index] + " ▼");
            notifyChanged();
        });
    }

    /** 2.2.0（TASK-03）：加载超时档位 15 / 25 / 40 / 60 秒（默认 25 秒），2.3.6 起改为弹窗选择。 */
    private void bindTimeout() {
        binding.timeoutBtn.setText(getString(R.string.danmaku_timeout_title) + " " + getString(R.string.danmaku_timeout_value, DanmakuSetting.getTimeoutMs() / 1000));
        binding.timeoutBtn.setOnClickListener(view -> pickTimeout());
    }

    private void pickTimeout() {
        int[] values = DanmakuSetting.TIMEOUTS;
        String[] labels = new String[values.length];
        int checked = 0;
        for (int i = 0; i < values.length; i++) {
            labels[i] = getString(R.string.danmaku_timeout_value, values[i] / 1000).replace(" ▼", "");
            if (values[i] == DanmakuSetting.getTimeoutMs()) checked = i;
        }
        DanmakuValuePicker.show(getChildFragmentManager(), labels, checked, index -> {
            if (index < 0 || index >= values.length) return;
            DanmakuSetting.putTimeoutMs(values[index]);
            if (binding != null) binding.timeoutBtn.setText(getString(R.string.danmaku_timeout_title) + " " + getString(R.string.danmaku_timeout_value, values[index] / 1000));
            notifyChanged();
        });
    }

    // ---------------------------------------------------------------- 2.3.6 时间偏移

    /** 时间偏移滑杆（±180 秒 / 步进 1 秒 / 遥控器左右键短按 1 秒）+ -5 秒 / 偏移归零 / +5 秒 三个按钮。 */
    private void bindOffset() {
        binding.offsetSeek.setKeyStep(1f);
        binding.offsetSeek.setRange(-com.fongmi.android.tv.danmaku.DanmakuOffset.LIMIT, com.fongmi.android.tv.danmaku.DanmakuOffset.LIMIT, 1f);
        binding.offsetSeek.setOnValueChanged(value -> {
            long seconds = Math.round(value);
            com.fongmi.android.tv.danmaku.DanmakuOffset.put(currentTitle(), seconds);
            binding.offsetValue.setText(com.fongmi.android.tv.danmaku.DanmakuOffset.label(seconds));
            notifyOffset(seconds);
        });
        binding.offsetMinus.setOnClickListener(view -> nudgeOffset(-5));
        binding.offsetReset.setOnClickListener(view -> nudgeOffsetTo(0));
        binding.offsetPlus.setOnClickListener(view -> nudgeOffset(5));
    }

    /** 偏移按片名记忆：当前播放的片名（自动加载弹幕时写入的最近查询）。 */
    private String currentTitle() {
        return DanmakuSetting.getLastName();
    }

    private void refreshOffset() {
        long seconds = com.fongmi.android.tv.danmaku.DanmakuOffset.get(requireContext(), currentTitle());
        binding.offsetSeek.setValue(seconds);
        binding.offsetValue.setText(com.fongmi.android.tv.danmaku.DanmakuOffset.label(seconds));
    }

    private void nudgeOffset(long delta) {
        nudgeOffsetTo(com.fongmi.android.tv.danmaku.DanmakuOffset.get(currentTitle()) + delta);
    }

    private void nudgeOffsetTo(long seconds) {
        long limit = com.fongmi.android.tv.danmaku.DanmakuOffset.LIMIT;
        long clamped = Math.max(-limit, Math.min(limit, seconds));
        com.fongmi.android.tv.danmaku.DanmakuOffset.put(currentTitle(), clamped);
        binding.offsetSeek.setValue(clamped);
        binding.offsetValue.setText(com.fongmi.android.tv.danmaku.DanmakuOffset.label(clamped));
        notifyOffset(clamped);
    }

    private void notifyOffset(long seconds) {
        if (listener != null) listener.onDanmakuOffsetChanged(seconds);
        else if (getParentFragment() instanceof Listener parent) parent.onDanmakuOffsetChanged(seconds);
        else if (getActivity() instanceof Listener activity) activity.onDanmakuOffsetChanged(seconds);
    }

    private void bindFollowSpeed() {
        binding.followSwitch.setChecked(DanmakuSetting.isFollowSpeed());
        binding.followSwitch.setOnCheckedChangeListener((button, checked) -> {
            DanmakuSetting.putFollowSpeed(checked);
            notifyChanged();
        });
        binding.followRow.setOnClickListener(view -> binding.followSwitch.toggle());
    }

    /** 自动采集弹幕：开 = 自动采集（搜索接口 + 弹弹Play）；关 = 只用下面填的搜索接口。 */
    private void bindAuto() {
        binding.autoSwitch.setChecked(DanmakuSetting.isAuto());
        binding.autoHint.setText(DanmakuSetting.isAuto() ? R.string.danmaku_auto_on_hint : R.string.danmaku_auto_off_hint);
        binding.autoSwitch.setOnCheckedChangeListener((button, checked) -> {
            DanmakuSetting.putAuto(checked);
            binding.autoHint.setText(checked ? R.string.danmaku_auto_on_hint : R.string.danmaku_auto_off_hint);
            notifyChanged();
        });
        binding.autoRow.setOnClickListener(view -> binding.autoSwitch.toggle());
    }

    /** 多条搜索接口：一行一个（名称 + 地址），可增删；「检测」联网验证接口与内置源是否可用。 */
    private void bindApiList() {
        binding.apiAdd.setOnClickListener(view -> openInput(R.string.danmaku_api, "", "例如 https://example.com/dm?name={name}&episode={episode} 或 danmu_api 部署地址 http://192.168.1.7:9321/87654321", value -> {
            if (value.isEmpty()) return;
            DanmakuSetting.addApi("", value);
            refreshApiList();
            notifyChanged();
        }));
        binding.apiTest.setOnClickListener(view -> testApis());
    }

    /**
     * 检测：并发试用户填写的搜索接口，再并行走一遍自动采集，结果写进 apiStatus。
     * 2.2.0（TASK-09）：各接口并发执行（Future 按索引取、保留原始顺序）、总时限 60 秒（超时标「未完成」）、
     * 关闭面板/重开时取消在途检测；文案与诊断项不变。
     */
    private void testApis() {
        if (testing) return;
        testing = true;
        binding.apiStatus.setVisibility(View.VISIBLE);
        binding.apiStatus.setText(R.string.danmaku_api_testing);
        List<DanmakuSetting.ApiItem> list = DanmakuSetting.getApiList();
        // 优先用最近一次自动加载弹幕时的真实片名/集数，没播过才退回样例
        String last = DanmakuSetting.getLastName();
        final String sampleName = last == null || last.trim().isEmpty() ? "庆余年" : last.trim();
        final String lastEp = DanmakuSetting.getLastEpisode();
        final String sampleEpisode = lastEp == null ? "" : lastEp.trim();
        final long deadline = System.currentTimeMillis() + com.fongmi.android.tv.danmaku.DanmakuApi.DETECT_TIMEOUT_MS;
        final List<java.util.concurrent.Future<String>> futures = new java.util.ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            final DanmakuSetting.ApiItem item = list.get(i);
            final String label = item.name == null || item.name.isEmpty() ? "接口 " + (i + 1) : item.name;
            futures.add(com.fongmi.android.tv.danmaku.DanmakuApi.submit(() -> testOneApi(label, item.url, sampleName, sampleEpisode)));
        }
        final java.util.concurrent.Future<String> autoFuture = com.fongmi.android.tv.danmaku.DanmakuApi.submit(() -> testAuto(sampleName, sampleEpisode));
        final String timeoutText = getString(R.string.danmaku_api_test_timeout);
        final String autoTimeoutText = getString(R.string.danmaku_api_test_auto_timeout);
        new Thread(() -> {
            StringBuilder sb = new StringBuilder();
            try {
                sb.append(getString(R.string.danmaku_api_test_sample, sampleEpisode.isEmpty() ? sampleName : sampleName + " " + sampleEpisode)).append('\n');
                if (list.isEmpty()) {
                    sb.append(getString(R.string.danmaku_api_test_none));
                } else {
                    for (java.util.concurrent.Future<String> future : futures) {
                        sb.append(awaitFuture(future, deadline, timeoutText)).append('\n');
                    }
                }
                sb.append(awaitFuture(autoFuture, deadline, autoTimeoutText));
            } catch (Exception e) {
                sb.append(e.getMessage() == null ? e.toString() : e.getMessage());
            }
            final String result = sb.toString().trim();
            com.fongmi.android.tv.App.post(() -> {
                testing = false;
                if (binding == null) return;
                binding.apiStatus.setVisibility(View.VISIBLE);
                binding.apiStatus.setText(result);
            });
        }).start();
    }

    /** 等一个检测任务；到总时限还没回来就取消并返回「未完成」文案（TASK-09）。 */
    private String awaitFuture(java.util.concurrent.Future<String> future, long deadline, String timeoutText) {
        try {
            long remain = deadline - System.currentTimeMillis();
            if (remain <= 0) {
                future.cancel(true);
                return timeoutText;
            }
            return future.get(remain, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            future.cancel(true);
            return timeoutText;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return timeoutText;
        } catch (Exception e) {
            return e.getMessage() == null ? e.toString() : e.getMessage();
        }
    }

    /** 单个接口检测：searchApi（60s、检测 Call 集合）→ pickAndLoadWithDetail（并发试最多 10 个候选）。 */
    private String testOneApi(String label, String url, String sampleName, String sampleEpisode) {
        try {
            List<com.fongmi.android.tv.bean.Danmaku> found = com.fongmi.android.tv.danmaku.DanmakuApi.searchApi(url, sampleName, sampleEpisode);
            if (found.isEmpty()) return getString(R.string.danmaku_api_test_empty, label);
            // 2.1.8：和播放时同一套 pickAndLoad（并发试最多 10 个候选），并显示没下到时的原因
            com.fongmi.android.tv.danmaku.DanmakuApi.PickResult pick = com.fongmi.android.tv.danmaku.DanmakuApi.pickAndLoadWithDetail(found, true, 0L, true);
            if (pick.items.isEmpty()) return getString(R.string.danmaku_api_test_nodl, label, found.size(), pick.error);
            return getString(R.string.danmaku_api_test_ok, label, found.size(), pick.items.size());
        } catch (Exception e) {
            return getString(R.string.danmaku_api_test_fail, label, e.getMessage() == null ? e.toString() : e.getMessage());
        }
    }

    /** 自动采集检测（和播放时真正走的路径一样，强制联网、60s 超时）。 */
    private String testAuto(String sampleName, String sampleEpisode) {
        try {
            List<com.fongmi.android.tv.bean.Danmaku> auto = com.fongmi.android.tv.danmaku.DanmakuApi.search(sampleName, sampleEpisode, true, 0L, true);
            if (auto.isEmpty()) return getString(R.string.danmaku_api_test_auto_empty);
            com.fongmi.android.tv.danmaku.DanmakuApi.PickResult pick = com.fongmi.android.tv.danmaku.DanmakuApi.pickAndLoadWithDetail(auto, true, 0L, true);
            if (pick.items.isEmpty()) return getString(R.string.danmaku_api_test_auto_nodl, auto.size(), pick.error);
            return getString(R.string.danmaku_api_test_auto, auto.size(), pick.items.size());
        } catch (Exception e) {
            return getString(R.string.danmaku_api_test_auto_fail, e.getMessage() == null ? e.toString() : e.getMessage());
        }
    }

    private void refreshApiList() {
        binding.apiList.removeAllViews();
        List<DanmakuSetting.ApiItem> list = DanmakuSetting.getApiList();
        binding.apiEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        for (int i = 0; i < list.size(); i++) {
            final int index = i;
            DanmakuSetting.ApiItem item = list.get(i);
            binding.apiList.addView(buildApiRow(item, index));
        }
    }

    private View buildApiRow(DanmakuSetting.ApiItem item, int index) {
        com.google.android.material.textview.MaterialTextView row = new com.google.android.material.textview.MaterialTextView(requireActivity());
        row.setLayoutParams(new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setBackgroundResource(R.drawable.selector_danmaku_card);
        row.setClickable(true);
        row.setFocusable(true);
        row.setFocusableInTouchMode(!com.fongmi.android.tv.utils.Util.isMobile());
        row.setTextColor(Color.WHITE);
        row.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
        row.setMaxLines(1);
        row.setEllipsize(android.text.TextUtils.TruncateAt.END);
        int pad = ResUtil.dp2px(12), padV = ResUtil.dp2px(9);
        row.setPadding(pad, padV, pad, padV);
        row.setText((item.name == null || item.name.isEmpty() ? "接口 " + (index + 1) : item.name) + "  ·  " + item.url);
        row.setOnClickListener(view -> openInput(R.string.danmaku_api, item.url, getString(R.string.danmaku_api_hint), value -> {
            List<DanmakuSetting.ApiItem> all = DanmakuSetting.getApiList();
            if (index < 0 || index >= all.size()) return;
            if (value.isEmpty()) all.remove(index);
            else all.get(index).url = value;
            DanmakuSetting.saveApiList(all);
            refreshApiList();
            notifyChanged();
        }));
        row.setOnLongClickListener(view -> {
            new GlassAlertBuilder(requireActivity())
                    .setMessage(R.string.danmaku_api_delete_confirm)
                    .setNegativeButton(R.string.dialog_negative, null)
                    .setPositiveButton(R.string.dialog_positive, (d, w) -> {
                        DanmakuSetting.removeApi(index);
                        refreshApiList();
                        notifyChanged();
                    })
                    .show();
            return true;
        });
        return row;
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
        DanmakuSetting.removeListener(apiListener);
        // 2.2.0（TASK-09）：关闭面板时取消在途检测请求（只取消检测的 Call，不误伤播放加载）
        com.fongmi.android.tv.danmaku.DanmakuApi.cancelDetection();
        binding = null;
        testing = false;
        super.onDestroyView();
    }
}
