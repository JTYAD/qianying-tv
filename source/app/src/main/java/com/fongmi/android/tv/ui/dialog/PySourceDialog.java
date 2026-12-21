package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.loader.BaseLoader;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.databinding.DialogPySourceBinding;
import com.fongmi.android.tv.databinding.ItemPySourceBinding;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PySourceManager;
import com.github.catvod.crawler.Spider;
import com.github.catvod.utils.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * PY 资源管理：列出已导入的 .py、移除、导入、以及「检测解析」全部 PY 源。
 * 文件选择交给宿主（SettingFragment / SettingActivity）的 ActivityResultLauncher——
 * 对话框本身可能因点击而重建，放在这里会丢结果。
 */
public class PySourceDialog extends DialogFragment {

    private static final String TAG = "py_source";

    public interface Listener {
        void onImportRequest();
    }

    private Listener listener;
    private DialogPySourceBinding binding;
    private FileAdapter adapter;
    private List<File> files = new ArrayList<>();
    private final Map<String, Result> results = new LinkedHashMap<>();
    private boolean testing;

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
        binding = DialogPySourceBinding.inflate(LayoutInflater.from(requireActivity()));
        adapter = new FileAdapter();
        binding.list.setAdapter(adapter);
        binding.importPy.setOnClickListener(view -> {
            if (listener != null) listener.onImportRequest();
        });
        binding.testPy.setOnClickListener(view -> testAll());
        refresh();
        return new MaterialAlertDialogBuilder(requireActivity())
                .setTitle(R.string.py_source_title)
                .setView(binding.getRoot())
                .setNegativeButton(R.string.dialog_negative, null)
                .create();
    }

    /** 宿主导入/移除后调用，刷新列表内容。 */
    public void refresh() {
        files = PySourceManager.list();
        results.keySet().retainAll(names(files));
        if (binding == null) return;
        adapter.notifyDataSetChanged();
        resizeList();
        updateSummary();
    }

    private static List<String> names(List<File> items) {
        List<String> list = new ArrayList<>();
        for (File file : items) list.add(file.getName());
        return list;
    }

    /** ListView 放在 setView 里默认高度 0，按条数给它一个可见高度。 */
    private void resizeList() {
        int row = (int) (getResources().getDisplayMetrics().density * 56);
        int height = Math.min(files.size(), 5) * row;
        ViewGroup.LayoutParams params = binding.list.getLayoutParams();
        if (params != null && params.height != height) {
            params.height = height;
            binding.list.setLayoutParams(params);
        }
        binding.list.setVisibility(files.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void updateSummary() {
        if (binding == null) return;
        if (files.isEmpty()) {
            binding.summary.setVisibility(View.VISIBLE);
            binding.summary.setText(R.string.py_source_empty);
            return;
        }
        if (results.isEmpty()) {
            binding.summary.setVisibility(View.GONE);
            return;
        }
        int ok = 0;
        for (Result result : results.values()) if (result.ok) ok++;
        int fail = results.size() - ok;
        binding.summary.setVisibility(View.VISIBLE);
        binding.summary.setText(getString(R.string.py_source_test_summary, ok, fail));
    }

    private void setButtonsEnabled(boolean enabled) {
        if (binding == null) return;
        binding.importPy.setEnabled(enabled);
        binding.testPy.setEnabled(enabled);
        binding.importPy.setAlpha(enabled ? 1f : 0.5f);
        binding.testPy.setAlpha(enabled ? 1f : 0.5f);
    }

    /** 检测解析：逐个跑一遍所有 PY 源的 homeContent，把成功/失败与原因列出来。 */
    private void testAll() {
        if (files.isEmpty()) {
            Notify.show(R.string.py_source_empty);
            return;
        }
        if (testing) return;
        testing = true;
        setButtonsEnabled(false);
        Notify.progress(requireActivity());
        List<File> targets = new ArrayList<>(files);
        Task.execute(() -> {
            List<Result> list = new ArrayList<>();
            for (File file : targets) list.add(testOne(file));
            App.post(() -> {
                testing = false;
                Notify.dismiss();
                if (binding == null) return;
                setButtonsEnabled(true);
                for (Result result : list) results.put(result.name, result);
                adapter.notifyDataSetChanged();
                updateSummary();
                showReport(list);
            });
        });
    }

    private Result testOne(File file) {
        try {
            Site site = PySourceManager.site(file);
            Spider spider = BaseLoader.get().getSpider(site.getKey(), site.getApi(), "", "");
            String home = spider.homeContent(true);
            return parseResult(file.getName(), home);
        } catch (Throwable e) {
            return new Result(file.getName(), false, App.get().getString(R.string.py_source_test_fail_detail, reason(e)));
        }
    }

    private Result parseResult(String name, String home) {
        String text = home == null ? "" : home.trim();
        try {
            JSONObject object = new JSONObject(text);
            JSONArray classes = object.optJSONArray("class");
            JSONArray videos = object.optJSONArray("list");
            int c = classes == null ? 0 : classes.length();
            int v = videos == null ? 0 : videos.length();
            return new Result(name, true, App.get().getString(R.string.py_source_test_ok_detail, c, v));
        } catch (Exception e) {
            return new Result(name, true, App.get().getString(R.string.py_source_test_ok_raw, summarize(text)));
        }
    }

    /** 把异常翻译成人能看懂的原因：优先 Python 侧报错，其次根因 message。 */
    private static String reason(Throwable e) {
        String message = Notify.getError(e);
        if (TextUtils.isEmpty(message)) {
            Throwable root = e;
            while (root.getCause() != null && root.getCause() != root) root = root.getCause();
            message = TextUtils.isEmpty(root.getMessage()) ? root.toString() : root.getMessage();
        }
        message = message.replace('\n', ' ').replace('\r', ' ').trim();
        return message.length() > 300 ? message.substring(0, 300) + "…" : message;
    }

    private static String summarize(String text) {
        String value = text.replace('\n', ' ').replace('\r', ' ').trim();
        if (value.isEmpty()) return "null";
        return value.length() > 120 ? value.substring(0, 120) + "…" : value;
    }

    private void showReport(List<Result> list) {
        StringBuilder builder = new StringBuilder();
        for (Result result : list) {
            if (builder.length() > 0) builder.append('\n');
            builder.append(result.name).append(" — ").append(result.detail);
        }
        new MaterialAlertDialogBuilder(requireActivity())
                .setTitle(R.string.py_source_test_report_title)
                .setMessage(builder.toString())
                .setPositiveButton(R.string.dialog_positive, null)
                .create()
                .show();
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

    private static final class Result {

        private final String name;
        private final boolean ok;
        private final String detail;

        private Result(String name, boolean ok, String detail) {
            this.name = name;
            this.ok = ok;
            this.detail = detail;
        }
    }

    private class FileAdapter extends BaseAdapter {

        @Override
        public int getCount() {
            return files.size();
        }

        @Override
        public Object getItem(int position) {
            return files.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            ItemPySourceBinding item = convertView != null ? (ItemPySourceBinding) convertView.getTag(R.id.name) : null;
            if (item == null) {
                item = ItemPySourceBinding.inflate(LayoutInflater.from(requireActivity()), parent, false);
                item.getRoot().setTag(R.id.name, item);
            }
            File file = files.get(position);
            item.name.setText(file.getName());
            Result result = results.get(file.getName());
            if (result == null) {
                item.status.setVisibility(View.GONE);
            } else {
                item.status.setVisibility(View.VISIBLE);
                item.status.setText(result.ok ? R.string.py_source_status_ok : R.string.py_source_status_fail);
                item.status.setTextColor(getResources().getColor(result.ok ? R.color.py_status_ok : R.color.py_status_fail, requireActivity().getTheme()));
            }
            item.remove.setOnClickListener(view -> confirmRemove(file));
            return item.getRoot();
        }
    }
}
