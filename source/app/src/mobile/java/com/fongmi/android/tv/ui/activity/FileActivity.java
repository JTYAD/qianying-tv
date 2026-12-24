package com.fongmi.android.tv.ui.activity;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivityFileBinding;
import com.fongmi.android.tv.ui.adapter.FileAdapter;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.PermissionUtil;
import com.github.catvod.utils.Path;

import java.io.File;

public class FileActivity extends BaseActivity implements FileAdapter.OnClickListener {

    private ActivityFileBinding mBinding;
    private FileAdapter mAdapter;
    private File dir;

    private boolean isRoot() {
        return Path.root().equals(dir);
    }

    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivityFileBinding.inflate(getLayoutInflater());
    }

    @Override
    public void setSupportActionBar(@Nullable Toolbar toolbar) {
        super.setSupportActionBar(toolbar);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        setTitle("");
    }

    private boolean multiple;

    @Override
    protected void initView(Bundle savedInstanceState) {
        multiple = getIntent().getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false);
        setSupportActionBar(mBinding.toolbar);
        setRecyclerView();
        checkPermission();
        if (multiple) {
            mBinding.toolbar.inflateMenu(R.menu.menu_file_multiple);
            mBinding.toolbar.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == R.id.confirm) {
                    confirmSelection();
                    return true;
                }
                return false;
            });
        }
    }

    /** 多选确认：把选中的文件用 ClipData 一起返回。 */
    private void confirmSelection() {
        java.util.List<File> selected = mAdapter.getSelected();
        if (selected.isEmpty()) {
            android.widget.Toast.makeText(this, R.string.py_source_select_none, android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        Intent data = new Intent();
        Uri first = com.fongmi.android.tv.utils.FileChooser.toShareUri(selected.get(0));
        if (first == null) {
            android.widget.Toast.makeText(this, R.string.error_file_open, android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        android.content.ClipData clip = android.content.ClipData.newRawUri("", first);
        for (int i = 1; i < selected.size(); i++) {
            Uri uri = com.fongmi.android.tv.utils.FileChooser.toShareUri(selected.get(i));
            if (uri != null) clip.addItem(new android.content.ClipData.Item(uri));
        }
        data.setClipData(clip);
        data.setData(first);
        data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        setResult(RESULT_OK, data);
        finish();
    }

    private void setRecyclerView() {
        mBinding.recycler.setHasFixedSize(true);
        mBinding.recycler.setAdapter(mAdapter = new FileAdapter(this));
        mAdapter.setMultiple(multiple);
    }

    private void checkPermission() {
        PermissionUtil.requestFile(this, allGranted -> update(Path.root()));
    }

    private void update(File dir) {
        mBinding.recycler.scrollToPosition(0);
        mAdapter.addAll(Path.list(this.dir = dir));
        mBinding.title.setText(dir.getAbsolutePath());
        mBinding.progressLayout.showContent(true, mAdapter.getItemCount());
    }

    @Override
    public void onItemClick(File file) {
        if (file.isDirectory()) {
            update(file);
        } else if (multiple) {
            mAdapter.toggle(file);
        } else {
            Uri uri = com.fongmi.android.tv.utils.FileChooser.toShareUri(file);
            if (uri == null) {
                android.widget.Toast.makeText(this, R.string.error_file_open, android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            Intent data = new Intent().setData(uri);
            data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            setResult(RESULT_OK, data);
            finish();
        }
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) onBackInvoked();
        return super.onOptionsItemSelected(item);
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
