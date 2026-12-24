package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivityAboutTextBinding;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.Util;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * 「关于」里的正文页：只读展示隐私政策说明 / 免责声明 / 开源许可，内容来自 assets 文本文件。
 *
 * TV 遥控器：上下键连续滚动正文（一次滚半屏，长按连续滚），不再一按就跳走焦点；
 * 手机：手指滑动即可（NestedScrollView 自带）。
 */
public class AboutTextActivity extends BaseActivity {

    public static final int TYPE_PRIVACY = 0;
    public static final int TYPE_DISCLAIMER = 1;
    public static final int TYPE_LICENSE = 2;
    private static final String EXTRA_TYPE = "type";

    private ActivityAboutTextBinding mBinding;

    public static void start(Activity activity, int type) {
        activity.startActivity(new Intent(activity, AboutTextActivity.class).putExtra(EXTRA_TYPE, type));
    }

    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivityAboutTextBinding.inflate(getLayoutInflater());
    }

    @Override
    public void setSupportActionBar(@Nullable Toolbar toolbar) {
        super.setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        int type = getIntent().getIntExtra(EXTRA_TYPE, TYPE_PRIVACY);
        setSupportActionBar(mBinding.toolbar);
        mBinding.toolbar.setNavigationOnClickListener(view -> onBackInvoked());
        if (type == TYPE_LICENSE) mBinding.toolbar.setTitle(R.string.license_title);
        else mBinding.toolbar.setTitle(type == TYPE_DISCLAIMER ? R.string.about_disclaimer_title : R.string.about_privacy_title);
        mBinding.content.setText(readAsset(type == TYPE_LICENSE ? "license.md" : (type == TYPE_DISCLAIMER ? "about_disclaimer.txt" : "about_privacy.txt")));
        // TV：进来就把焦点给滚动容器，遥控器直接上下滚
        if (Util.isLeanback()) mBinding.scroll.post(() -> mBinding.scroll.requestFocus());
    }

    /** 遥控器上下键滚动正文：一次半屏，能滚到头就滚，滚不到底/顶时再交回系统。 */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();
        if (event.getAction() == KeyEvent.ACTION_DOWN && (keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_DPAD_UP)) {
            if (mBinding != null) {
                int step = Math.max(1, mBinding.scroll.getHeight() / 2);
                int direction = keyCode == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1;
                if (mBinding.scroll.canScrollVertically(direction)) {
                    mBinding.scroll.scrollBy(0, direction * step);
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    /** 读 assets 文本：Markdown 的 # / ## 标题转成【】行，其余原样。 */
    private String readAsset(String name) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(getAssets().open(name), "UTF-8"))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("## ")) line = "【" + line.substring(3) + "】";
                else if (line.startsWith("# ")) line = line.substring(2);
                sb.append(line).append('\n');
            }
            return sb.toString().trim();
        } catch (Exception e) {
            return "";
        }
    }
}
