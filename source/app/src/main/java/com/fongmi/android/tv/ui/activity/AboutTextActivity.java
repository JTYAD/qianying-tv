package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivityAboutTextBinding;
import com.fongmi.android.tv.ui.base.BaseActivity;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * 「关于」里的正文页：只读展示隐私政策说明 / 免责声明，内容来自 assets 文本文件。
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
