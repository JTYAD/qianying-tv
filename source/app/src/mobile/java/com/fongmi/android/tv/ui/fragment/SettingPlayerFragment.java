package com.fongmi.android.tv.ui.fragment;

import com.fongmi.android.tv.ui.dialog.GlassAlertBuilder;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.FragmentSettingPlayerBinding;
import com.fongmi.android.tv.impl.BufferListener;
import com.fongmi.android.tv.impl.UaListener;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.ui.activity.HomeActivity;
import com.fongmi.android.tv.ui.base.BaseFragment;
import com.fongmi.android.tv.ui.dialog.BufferDialog;
import com.fongmi.android.tv.ui.dialog.DanmakuSettingDialog;
import com.fongmi.android.tv.ui.dialog.UaDialog;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class SettingPlayerFragment extends BaseFragment implements UaListener, BufferListener, DanmakuSettingDialog.Listener {

    @Override
    public void onDanmakuSettingChanged() {
        if (mBinding != null) mBinding.danmakuText.setText(DanmakuSetting.isEnabled() ? R.string.danmaku_toggle_on : R.string.danmaku_toggle_off);
    }

    private FragmentSettingPlayerBinding mBinding;
    private String[] background;
    private String[] engine;

    public static SettingPlayerFragment newInstance() {
        return new SettingPlayerFragment();
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return mBinding = FragmentSettingPlayerBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        setVisible();
        updateEngine();
        mBinding.adblockText.setText(Setting.getSwitch(Setting.isAdblock()));
        mBinding.danmakuText.setText(DanmakuSetting.isEnabled() ? R.string.danmaku_toggle_on : R.string.danmaku_toggle_off);
        mBinding.bufferText.setText(String.valueOf(PlayerSetting.getBuffer()));
        mBinding.backgroundText.setText((background = ResUtil.getStringArray(R.array.select_background))[PlayerSetting.getBackground()]);
    }

    @Override
    protected void initEvent() {
        mBinding.engine.setOnClickListener(this::setEngine);
        mBinding.output.setOnClickListener(this::onOutput);
        mBinding.adblock.setOnClickListener(this::setAdblock);
        mBinding.background.setOnClickListener(this::onBackground);
        mBinding.buffer.setOnClickListener(this::onBuffer);
        mBinding.preload.setOnClickListener(this::onPreload);
        mBinding.danmaku.setOnClickListener(this::onDanmaku);
        mBinding.ua.setOnClickListener(this::onUa);
    }

    private void setEngine(View view) {
        int index = (PlayerSetting.getEngine() + 1) % PlayerSetting.getEngineCount();
        PlayerSetting.putEngine(index);
        updateEngine();
        setVisible();
    }

    private void updateEngine() {
        engine = ResUtil.getStringArray(R.array.select_engine);
        mBinding.engine.setVisibility(PlayerSetting.getEngineCount() > 1 ? View.VISIBLE : View.GONE);
        mBinding.engineText.setText(engine[PlayerSetting.getEngine()]);
    }

    private void setVisible() {
        boolean exo = PlayerSetting.isExo();
        mBinding.buffer.setVisibility(exo ? View.VISIBLE : View.GONE);
    }

    private void onBuffer(View view) {
        BufferDialog.show(this);
    }

    private void onDanmaku(View view) {
        DanmakuSettingDialog.create().setListener(this).show(this);
    }

    @Override
    public void setBuffer(int times) {
        mBinding.bufferText.setText(String.valueOf(times));
        PlayerSetting.putBuffer(times);
    }

    private void onBackground(View view) {
        new GlassAlertBuilder(requireActivity()).setTitle(R.string.player_background).setNegativeButton(R.string.dialog_negative, null).setSingleChoiceItems(background, PlayerSetting.getBackground(), (dialog, which) -> {
            mBinding.backgroundText.setText(background[which]);
            PlayerSetting.putBackground(which);
            dialog.dismiss();
        }).show();
    }

    private void setAdblock(View view) {
        Setting.putAdblock(!Setting.isAdblock());
        mBinding.adblockText.setText(Setting.getSwitch(Setting.isAdblock()));
    }

    private void onPreload(View view) {
        ((HomeActivity) requireActivity()).change(4);
    }

    private void onOutput(View view) {
        ((HomeActivity) requireActivity()).change(5);
    }

    private void onUa(View view) {
        UaDialog.show(this);
    }

    @Override
    public void setUa(String ua) {
        Setting.putUa(ua);
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        if (!hidden) initView();
    }
}
