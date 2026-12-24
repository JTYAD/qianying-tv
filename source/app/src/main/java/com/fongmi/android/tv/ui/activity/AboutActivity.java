package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.BuildConfig;
import com.fongmi.android.tv.databinding.ActivityAboutBinding;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.Notify;

/**
 * 「关于」页：顶部应用名+版本，下面四个按钮——隐私政策说明、免责声明、开源许可（GPL-3.0）、进入仓库查看。
 * 点前两个各自跳到只读正文页（AboutTextActivity）展示内容；文案来自 assets（about_privacy.txt / about_disclaimer.txt）。
 */
public class AboutActivity extends BaseActivity {

    public static final String REPO_URL = "https://github.com/" + com.fongmi.android.tv.VersionUpdater.REPO;

    private ActivityAboutBinding mBinding;

    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, AboutActivity.class));
    }

    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivityAboutBinding.inflate(getLayoutInflater());
    }

    @Override
    public void setSupportActionBar(@Nullable Toolbar toolbar) {
        super.setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        setSupportActionBar(mBinding.toolbar);
        mBinding.toolbar.setNavigationOnClickListener(view -> onBackInvoked());
        mBinding.versionText.setText(BuildConfig.VERSION_NAME);
        mBinding.privacyRow.setOnClickListener(view -> AboutTextActivity.start(this, AboutTextActivity.TYPE_PRIVACY));
        mBinding.disclaimerRow.setOnClickListener(view -> AboutTextActivity.start(this, AboutTextActivity.TYPE_DISCLAIMER));
        mBinding.licenseRow.setOnClickListener(view -> AboutTextActivity.start(this, AboutTextActivity.TYPE_LICENSE));
        mBinding.repoRow.setOnClickListener(view -> openRepo());
        // TV：进页面就把焦点放到第一个按钮，遥控器一进来就有整块高亮
        mBinding.privacyRow.post(() -> {
            if (com.fongmi.android.tv.utils.Util.isLeanback()) mBinding.privacyRow.requestFocus();
        });
    }

    /** 打开 GitHub 仓库；没有浏览器就复制地址。 */
    private void openRepo() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL)));
        } catch (Exception e) {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("repo", REPO_URL));
            Notify.show(REPO_URL);
        }
    }
}
