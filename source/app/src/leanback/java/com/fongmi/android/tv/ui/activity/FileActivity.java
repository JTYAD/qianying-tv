package com.fongmi.android.tv.ui.activity;

import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import android.view.View;

import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivityFileBinding;
import com.fongmi.android.tv.ui.adapter.FileAdapter;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.FileChooser;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PermissionUtil;
import com.fongmi.android.tv.utils.ResUtil;
import com.github.catvod.utils.Path;

import java.io.File;
import java.util.List;

public class FileActivity extends BaseActivity implements FileAdapter.OnClickListener {

    private ActivityFileBinding mBinding;
    private FileAdapter mAdapter;
    private File dir;
    private boolean multiple;

    private boolean isRoot() {
        return Path.root().equals(dir);
    }

    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivityFileBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        multiple = getIntent().getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false);
        setRecyclerView();
        checkPermission();
        if (multiple) {
            mBinding.header.setVisibility(android.view.View.VISIBLE);
            mBinding.confirm.setOnClickListener(view -> confirmSelection());
            // TV 遥控器：列表顶端按 ↑ 能走出列表到「确定」；在「确定」上按 ↓ 回到列表（见 dispatchKeyEvent）
            mBinding.confirm.setNextFocusDownId(R.id.recycler);
            mBinding.confirm.setOnKeyListener((view, keyCode, event) -> {
                if (event.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
                if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN) {
                    mBinding.recycler.requestFocus();
                    return true;
                }
                return false;
            });
        }
    }

    /** 列表第一项上按 ↑：焦点走到「确定」按钮（VerticalGridView 默认不会把焦点交出去）。 */
    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (multiple && event.getAction() == android.view.KeyEvent.ACTION_DOWN && event.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_UP) {
            if (mBinding != null && mBinding.recycler.hasFocus() && isFocusedAtTop()) {
                mBinding.confirm.requestFocus();
                return true;
            }
        }
        if (multiple && event.getAction() == android.view.KeyEvent.ACTION_DOWN && event.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_DOWN) {
            if (mBinding != null && mBinding.confirm.hasFocus()) {
                mBinding.recycler.requestFocus();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    /** 当前聚焦的行是不是列表里的第一项。 */
    private boolean isFocusedAtTop() {
        View child = mBinding.recycler.getFocusedChild();
        if (child == null) return false;
        int index = mBinding.recycler.getChildAdapterPosition(child);
        return index == 0 || mBinding.recycler.getSelectedPosition() == 0;
    }

    private void setRecyclerView() {
        mBinding.recycler.setHasFixedSize(true);
        mBinding.recycler.setVerticalSpacing(ResUtil.dp2px(16));
        mBinding.recycler.setAdapter(mAdapter = new FileAdapter(this));
        mAdapter.setMultiple(multiple);
    }

    private void checkPermission() {
        PermissionUtil.requestFile(this, allGranted -> update(Path.root()));
    }

    private void update(File dir) {
        mBinding.recycler.setSelectedPosition(0);
        mAdapter.addAll(Path.list(this.dir = dir));
        mBinding.progressLayout.showContent(true, mAdapter.getItemCount());
    }

    /** 多选确认：把选中的文件用 ClipData 一起返回。 */
    private void confirmSelection() {
        List<File> selected = mAdapter.getSelected();
        if (selected.isEmpty()) {
            Notify.show(R.string.py_source_select_none);
            return;
        }
        Intent data = new Intent();
        Uri first = FileChooser.toShareUri(selected.get(0));
        if (first == null) {
            Notify.show(R.string.error_file_open);
            return;
        }
        ClipData clip = ClipData.newRawUri("", first);
        for (int i = 1; i < selected.size(); i++) {
            Uri uri = FileChooser.toShareUri(selected.get(i));
            if (uri != null) clip.addItem(new ClipData.Item(uri));
        }
        data.setClipData(clip);
        data.setData(first);
        data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        setResult(RESULT_OK, data);
        finish();
    }

    @Override
    public void onItemClick(File file) {
        if (file.isDirectory()) {
            update(file);
        } else if (multiple) {
            mAdapter.toggle(file);
        } else {
            Uri uri = FileChooser.toShareUri(file);
            if (uri == null) {
                Notify.show(R.string.error_file_open);
                return;
            }
            Intent data = new Intent().setData(uri);
            data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            setResult(RESULT_OK, data);
            finish();
        }
    }

    @Override
    protected void onBackInvoked() {
        if (isRoot()) {
            super.onBackInvoked();
        } else {
            update(dir.getParentFile());
        }
    }
}
