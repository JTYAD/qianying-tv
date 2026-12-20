package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.loader.BaseLoader;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PySourceManager;
import com.github.catvod.utils.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 本地 PY 源列表对话框：显示已导入的 .py、移除、并通知宿主去选文件。
 * 文件选择交给宿主（SettingFragment / SettingActivity）的 ActivityResultLauncher——
 * 对话框本身可能因点击而重建，放在这里会丢结果。
 */
public class PySourceDialog extends DialogFragment {

    private static final String TAG = "py_source";

    public interface Listener {
        void onImportRequest();
    }

    private Listener listener;
    private ArrayAdapter<String> adapter;
    private List<File> files = new ArrayList<>();

    public static PySourceDialog create(Listener listener) {
        PySourceDialog dialog = new PySourceDialog();
        dialog.listener = listener;
        return dialog;
    }

    public void show(Fragment fragment) {
        show(fragment.getChildFragmentManager(), TAG);
    }

    public void show(FragmentActivity activity) {
        show(activity.getSupportFragmentManager(), TAG);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        ListView list = new ListView(requireActivity());
        adapter = new ArrayAdapter<>(requireActivity(), android.R.layout.simple_list_item_1, new ArrayList<>());
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> onItem(position));
        refresh();
        return new MaterialAlertDialogBuilder(requireActivity())
                .setTitle(R.string.py_source_title)
                .setView(list)
                .setNegativeButton(R.string.dialog_negative, null)
                .create();
    }

    /** 宿主导入/移除后调用，刷新列表内容。 */
    public void refresh() {
        files = PySourceManager.list();
        if (adapter == null) return;
        adapter.clear();
        for (File file : files) adapter.add(file.getName());
        adapter.add(getString(R.string.py_source_import));
        if (!files.isEmpty()) adapter.add(getString(R.string.py_source_test));
        if (files.isEmpty()) adapter.add(getString(R.string.py_source_empty));
        adapter.notifyDataSetChanged();
        resizeList();
    }

    /** ListView 放在 setView 里默认高度 0，给一个可见高度。 */
    private void resizeList() {
        if (getDialog() == null) return;
        android.view.View content = getDialog().findViewById(android.R.id.content);
        if (!(content instanceof ViewGroup group) || group.getChildCount() == 0) return;
        android.view.View list = group.getChildAt(0);
        int height = (int) (getResources().getDisplayMetrics().density * 56 * Math.max(1, Math.min(adapter.getCount(), 6)));
        ViewGroup.LayoutParams params = list.getLayoutParams();
        if (params != null && params.height != height) {
            params.height = height;
            list.setLayoutParams(params);
        }
    }

    private void onItem(int which) {
        if (which < files.size()) confirmRemove(files.get(which));
        else if (which == files.size() && listener != null) listener.onImportRequest();
        else if (which == files.size() + 1 && !files.isEmpty()) test(files.get(0));
    }

    /** 用内置 Python 真跑一次 homeContent，把结果或异常直接显示出来。 */
    private void test(File file) {
        Notify.progress(requireActivity());
        Task.execute(() -> {
            try {
                Site site = PySourceManager.site(file);
                String home = BaseLoader.get().getSpider(site.getKey(), site.getApi(), "", "").homeContent(true);
                App.post(() -> {
                    Notify.dismiss();
                    Notify.show(getString(R.string.py_source_test_ok, file.getName(), summarize(home)));
                });
            } catch (Throwable e) {
                String message = e.getMessage() == null ? e.toString() : e.getMessage();
                App.post(() -> {
                    Notify.dismiss();
                    Notify.show(getString(R.string.py_source_test_fail, file.getName(), message));
                });
            }
        });
    }

    private static String summarize(String text) {
        if (text == null) return "null";
        String value = text.trim();
        return value.length() > 200 ? value.substring(0, 200) + "…" : value;
    }

    private void confirmRemove(File file) {
        new MaterialAlertDialogBuilder(requireActivity())
                .setTitle(R.string.py_source_title)
                .setMessage(file.getName())
                .setPositiveButton(R.string.py_source_remove, (d, which) -> {
                    if (PySourceManager.remove(file)) {
                        PySourceManager.apply();
                        Notify.show(getString(R.string.py_source_removed, file.getName()));
                    }
                    refresh();
                })
                .setNegativeButton(R.string.dialog_negative, null)
                .create()
                .show();
    }
}
