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
    }

    private ViewDanmakuSettingPanelBinding binding;
    private Listener listener;
    private boolean testing;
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
            // TV：打开面板就把焦点放到第一项（启用弹幕行），遥控器一进来就能看到整块高亮
            if (com.fongmi.android.tv.utils.Util.isLeanback() && binding != null) binding.enableRow.post(binding.enableRow::requestFocus);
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
        int panelWidth = side ? Math.min(ResUtil.dp2px(420), (int) (width * 0.42f)) : width;
        int panelHeight = (int) (height * (side ? 0.86f : 0.72f));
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
        binding.fpsValue.setText(DanmakuSetting.getFps() + " ▼");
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
        int size = ResUtil.dp2px(19);
        int margin = ResUtil.dp2px(3);
        for (int color : DanmakuSetting.COLORS) {
            View dot = new View(requireActivity());
            ViewGroup.MarginLayoutParams params = new ViewGroup.MarginLayoutParams(size, size);
            params.setMarginEnd(margin);
            dot.setLayoutParams(params);
            android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
            states.addState(new int[]{android.R.attr.state_focused}, colorDot(color, true));
            states.addState(new int[]{android.R.attr.state_pressed}, colorDot(color, true));
            states.addState(new int[]{}, colorDot(color, isSelectedColor(color)));
            dot.setBackground(states);
            dot.setFocusable(true);
            dot.setFocusableInTouchMode(!com.fongmi.android.tv.utils.Util.isMobile());
            dot.setClickable(true);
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
        binding.fpsValue.setText(DanmakuSetting.getFps() + " ▼");
        binding.fpsRow.setOnClickListener(view -> cycleFps());
    }

    private void cycleFps() {
        int current = DanmakuSetting.getFps();
        int index = 0;
        for (int i = 0; i < DanmakuSetting.FPS.length; i++) if (DanmakuSetting.FPS[i] == current) index = i;
        int next = DanmakuSetting.FPS[(index + 1) % DanmakuSetting.FPS.length];
        DanmakuSetting.putFps(next);
        binding.fpsValue.setText(next + " ▼");
        notifyChanged();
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
        binding.apiAdd.setOnClickListener(view -> openInput(R.string.danmaku_api, "", "https://example.com/danmaku/search?name={name}&episode={episode}", value -> {
            if (value.isEmpty()) return;
            DanmakuSetting.addApi("", value);
            refreshApiList();
            notifyChanged();
        }));
        binding.apiTest.setOnClickListener(view -> testApis());
    }

    /** 检测：逐个试用户填写的搜索接口，再走一遍自动采集，结果写进 apiStatus。 */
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
        new Thread(() -> {
            StringBuilder sb = new StringBuilder();
            try {
                if (list.isEmpty()) {
                    sb.append(getString(R.string.danmaku_api_test_none));
                } else {
                    for (int i = 0; i < list.size(); i++) {
                        DanmakuSetting.ApiItem item = list.get(i);
                        String label = item.name == null || item.name.isEmpty() ? "接口 " + (i + 1) : item.name;
                        try {
                            List<com.fongmi.android.tv.bean.Danmaku> found = com.fongmi.android.tv.danmaku.DanmakuApi.searchApi(item.url, sampleName, sampleEpisode);
                            if (found.isEmpty()) {
                                sb.append(getString(R.string.danmaku_api_test_empty, label)).append('\n');
                                continue;
                            }
                            int count = 0;
                            try {
                                count = com.fongmi.android.tv.danmaku.DanmakuApi.load(found.get(0).getUrl()).size();
                            } catch (Exception ignored) {
                            }
                            sb.append(getString(R.string.danmaku_api_test_ok, label, found.size(), count)).append('\n');
                        } catch (Exception e) {
                            sb.append(getString(R.string.danmaku_api_test_fail, label, e.getMessage() == null ? e.toString() : e.getMessage())).append('\n');
                        }
                    }
                }
                // 再走一遍自动采集（和播放时真正走的路径一样），看当前设置能不能搜到弹幕
                try {
                    List<com.fongmi.android.tv.bean.Danmaku> auto = com.fongmi.android.tv.danmaku.DanmakuApi.search(sampleName, sampleEpisode);
                    if (auto.isEmpty()) {
                        sb.append(getString(R.string.danmaku_api_test_auto_empty)).append('\n');
                    } else {
                        int count = 0;
                        try {
                            count = com.fongmi.android.tv.danmaku.DanmakuApi.load(auto.get(0).getUrl()).size();
                        } catch (Exception ignored) {
                        }
                        sb.append(getString(R.string.danmaku_api_test_auto, auto.size(), count)).append('\n');
                    }
                } catch (Exception e) {
                    sb.append(getString(R.string.danmaku_api_test_auto_fail, e.getMessage() == null ? e.toString() : e.getMessage())).append('\n');
                }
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
        binding = null;
        testing = false;
        super.onDestroyView();
    }
}
