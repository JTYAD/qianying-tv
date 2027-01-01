package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogPySourceBinding;
import com.fongmi.android.tv.databinding.ItemPySourceBinding;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PySourceManager;
import com.fongmi.android.tv.utils.ResUtil;
import com.github.catvod.utils.Path;
import com.github.catvod.utils.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * PY 资源管理：列出已导入的 .py、移除、导入、以及「检测解析」全部 PY 源。
 * 列表支持长按拖动排序（ItemTouchHelper），顺序存 Prefers。
 * 文件选择交给宿主（SettingFragment / SettingActivity）的 ActivityResultLauncher——
 * 对话框本身可能因点击而重建，放在这里会丢结果。
 *
 * 隐私分组：privateGroup=true 时只列隐私目录的源，并多一个「启用隐私分组」开关；
 * 启用后隐私组源才进入首页站点列表。
 */
public class PySourceDialog extends DialogFragment {

    private static final String TAG = "py_source";
    private static final String TAG_PRIVATE = "py_source_private";

    public interface Listener {
        void onImportRequest();
    }

    private Listener listener;
    private boolean privateGroup;
    private DialogPySourceBinding binding;
    private FileAdapter adapter;
    private List<File> files = new ArrayList<>();
    private final Map<String, Result> results = new LinkedHashMap<>();
    private boolean testing;
    /** 遥控器移动模式：按 OK 选中某条后，上下键把它和相邻项换位，再按 OK 结束。 */
    private int movingIndex = -1;

    public static PySourceDialog create(Listener listener) {
        return create(listener, false);
    }

    public static PySourceDialog create(Listener listener, boolean privateGroup) {
        PySourceDialog dialog = new PySourceDialog();
        dialog.listener = listener;
        dialog.privateGroup = privateGroup;
        return dialog;
    }

    public boolean isPrivateGroup() {
        return privateGroup;
    }

    public void show(Fragment fragment) {
        show(fragment.getChildFragmentManager(), privateGroup ? TAG_PRIVATE : TAG);
    }

    public void show(FragmentActivity activity) {
        show(activity.getSupportFragmentManager(), privateGroup ? TAG_PRIVATE : TAG);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        binding = DialogPySourceBinding.inflate(LayoutInflater.from(requireActivity()));
        binding.title.setText(privateGroup ? R.string.py_private_title : R.string.py_source_title);
        binding.list.setLayoutManager(new LinearLayoutManager(requireActivity()));
        binding.list.setAdapter(adapter = new FileAdapter());
        binding.list.setHasFixedSize(false);
        new ItemTouchHelper(new DragCallback()).attachToRecyclerView(binding.list);
        binding.importPy.setOnClickListener(view -> {
            if (listener != null) listener.onImportRequest();
        });
        binding.testPy.setOnClickListener(view -> testAll());
        setupPrivateSwitch();
        // 手机（触摸）：按钮点一下即生效；「移除」按钮保持原样
        if (com.fongmi.android.tv.utils.Util.isMobile()) com.fongmi.android.tv.utils.Util.oneTapClicks(binding.getRoot(), R.id.remove, R.id.list);
        refresh();
        return new GlassAlertBuilder(requireActivity())
                .setView(binding.getRoot())
                .create();
    }

    /** 隐私分组才有「启用隐私分组」开关：启用后隐私源进入首页站点，关闭则不进。 */
    private void setupPrivateSwitch() {
        if (!privateGroup) {
            binding.privateRow.setVisibility(View.GONE);
            return;
        }
        binding.privateRow.setVisibility(View.VISIBLE);
        binding.privateSwitch.setChecked(PySourceManager.isPrivateEnabled());
        binding.privateRow.setOnClickListener(view -> {
            boolean next = !PySourceManager.isPrivateEnabled();
            PySourceManager.setPrivateEnabled(next);
            binding.privateSwitch.setChecked(next);
            PySourceManager.apply();
            Notify.show(next ? R.string.py_private_enabled : R.string.py_private_disabled);
        });
    }

    /** 遥控器上下键 / OK 键：没有选中项时上下键走正常焦点，选中后上下键换位、OK 结束。 */
    private boolean handleMoveKey(int keyCode) {
        if (movingIndex < 0 || movingIndex >= files.size()) return false;
        if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP) return moveBy(-1);
        if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN) return moveBy(1);
        if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER || keyCode == android.view.KeyEvent.KEYCODE_ENTER || keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER) {
            finishMove();
            return true;
        }
        return false;
    }

    private boolean moveBy(int delta) {
        int target = movingIndex + delta;
        if (target < 0 || target >= files.size()) return true;
        files.add(target, files.remove(movingIndex));
        adapter.notifyItemMoved(movingIndex, target);
        movingIndex = target;
        adapter.setMoving(movingIndex);
        binding.list.scrollToPosition(target);
        return true;
    }

    /** 结束遥控器移动模式：保存顺序并刷新站点。 */
    private void finishMove() {
        int index = movingIndex;
        movingIndex = -1;
        adapter.setMoving(-1);
        PySourceManager.saveOrder(files, PySourceManager.orderKey(privateGroup));
        PySourceManager.apply();
        binding.hint.setText(R.string.py_source_drag_hint);
        if (index >= 0 && index < adapter.getItemCount()) adapter.notifyItemChanged(index);
        Notify.show(R.string.py_source_move_done);
    }

    /** 按 OK 选中某条进入移动模式（再按 OK 取消）。 */
    private void toggleMove(int position) {
        if (position < 0 || position >= files.size()) return;
        if (movingIndex == position) {
            finishMove();
            return;
        }
        movingIndex = position;
        adapter.setMoving(position);
        binding.hint.setText(R.string.py_source_move_tip);
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        if (dialog == null) return;
        Window window = dialog.getWindow();
        if (window == null) return;
        // 背景透明 + 去掉默认内边距，对话框本体由 shape_py_dialog_bg 的透明玻璃底负责
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        // 手机版弹窗略缩一点（原来铺满屏宽太大）；TV 仍铺满
        int width = com.fongmi.android.tv.utils.Util.isLeanback()
                ? WindowManager.LayoutParams.MATCH_PARENT
                : Math.min((int) (getResources().getDisplayMetrics().widthPixels * 0.86f), ResUtil.dp2px(400));
        window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) window.setBackgroundBlurRadius(ResUtil.dp2px(24));
        // 透明玻璃：整块根容器统一做一次通透变换（对比 1.14 / 饱和 1.32），子控件一起生效不产生色差
        com.fongmi.android.tv.ui.GlassUi.enhance(binding == null ? null : binding.getRoot());
        // 2.4.0：TV 上把 PY 弹窗底板也换成 GlassUi 的深色玻璃（原来的 shape_py_dialog_bg 只有 60% 不透明，
        // 亮壁纸透上来会发白、白字看不清）；手机版保持原样
        if (binding != null && com.fongmi.android.tv.utils.Util.isLeanback()) {
            binding.getRoot().setBackground(com.fongmi.android.tv.ui.GlassUi.glassDrawable(24));
        }
        dialog.setOnKeyListener((d, keyCode, event) -> event.getAction() == android.view.KeyEvent.ACTION_DOWN && handleMoveKey(keyCode));
    }

    /** 对话框关闭时释放视图引用：后台检测的回调回来时不能再去碰已经销毁的界面。 */
    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
        adapter = null;
        movingIndex = -1;
        testing = false;
    }

    /** 宿主导入/移除后调用，刷新列表内容。 */
    public void refresh() {
        files = new ArrayList<>(privateGroup ? PySourceManager.listPrivate() : PySourceManager.list());
        results.keySet().retainAll(names(files));
        if (binding == null) return;
        adapter.notifyDataSetChanged();
        resizeList();
        updateSummary();
        if (privateGroup) binding.privateSwitch.setChecked(PySourceManager.isPrivateEnabled());
    }

    private static List<String> names(List<File> items) {
        List<String> list = new ArrayList<>();
        for (File file : items) list.add(file.getName());
        return list;
    }

    /** RecyclerView 在对话框里的高度上限：最多显示 5 行，多了内部滚动。 */
    private void resizeList() {
        int row = ResUtil.dp2px(64);
        int height = Math.min(files.size(), 5) * row;
        ViewGroup.LayoutParams params = binding.list.getLayoutParams();
        if (params != null && params.height != height) {
            params.height = height;
            binding.list.setLayoutParams(params);
        }
        binding.list.setVisibility(files.isEmpty() ? View.GONE : View.VISIBLE);
        binding.hint.setVisibility(files.size() > 1 ? View.VISIBLE : View.GONE);
    }

    private void updateSummary() {
        if (binding == null) return;
        if (files.isEmpty()) {
            binding.summary.setVisibility(View.VISIBLE);
            binding.summary.setText(privateGroup ? R.string.py_private_empty : R.string.py_source_empty);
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
        // 用 App 的 resources 取字符串：对话框可能已经关闭（后台检测回调时），不能用 Fragment.getContext()
        binding.summary.setText(ResUtil.getString(R.string.py_source_test_summary, ok, fail));
        binding.summary.setTextColor(ResUtil.getColor(fail > 0 ? R.color.py_status_fail : R.color.py_status_ok));
    }

    private void setButtonsEnabled(boolean enabled) {
        if (binding == null) return;
        binding.importPy.setEnabled(enabled);
        binding.testPy.setEnabled(enabled);
        binding.importPy.setAlpha(enabled ? 1f : 0.5f);
        binding.testPy.setAlpha(enabled ? 1f : 0.5f);
    }

    /**
     * 检测解析（已简化）：只做本地静态检查，不启动 Python、不发网络请求、不弹进度框/报告框。
     * 检查项：文件可读、非空、是否含 class Spider、是否含 homeContent。
     * 结果直接标在列表每一行，下面汇总「正常 N 个，有问题 M 个」。
     */
    private void testAll() {
        if (files.isEmpty()) {
            Notify.show(privateGroup ? R.string.py_private_empty : R.string.py_source_empty);
            return;
        }
        if (testing) return;
        testing = true;
        setButtonsEnabled(false);
        List<File> targets = new ArrayList<>(files);
        Task.execute(() -> {
            List<Result> list = new ArrayList<>();
            for (File file : targets) list.add(check(file));
            App.post(() -> {
                testing = false;
                if (binding == null || !isAdded()) return;
                for (Result result : list) results.put(result.name, result);
                adapter.notifyDataSetChanged();
                updateSummary();
                setButtonsEnabled(true);
            });
        });
    }

    /** 静态检查单个 py 文件：只读文本，不执行、不联网。 */
    private static Result check(File file) {
        String name = file.getName();
        if (!file.isFile()) return new Result(name, false, App.get().getString(R.string.py_check_missing));
        if (file.length() == 0) return new Result(name, false, App.get().getString(R.string.py_check_empty));
        String source;
        try {
            source = Path.read(file);
        } catch (Throwable e) {
            return new Result(name, false, App.get().getString(R.string.py_check_unreadable, e.getMessage() == null ? e.toString() : e.getMessage()));
        }
        if (TextUtils.isEmpty(source) || source.trim().isEmpty()) return new Result(name, false, App.get().getString(R.string.py_check_empty));
        boolean spider = source.contains("class Spider");
        boolean home = source.contains("homeContent");
        if (!spider) return new Result(name, false, App.get().getString(R.string.py_check_no_spider));
        if (!home) return new Result(name, false, App.get().getString(R.string.py_check_no_home));
        int lines = source.split("\n").length;
        return new Result(name, true, App.get().getString(R.string.py_check_ok, lines));
    }

    private void confirmRemove(File file) {
        if (!isAdded()) return;
        new GlassAlertBuilder(requireActivity())
                .setTitle(privateGroup ? R.string.py_private_title : R.string.py_source_title)
                .setMessage(file.getName())
                .setPositiveButton(R.string.py_source_remove, (d, which) -> {
                    if (PySourceManager.remove(file)) {
                        PySourceManager.apply();
                        Notify.show(ResUtil.getString(R.string.py_source_removed, file.getName()));
                    }
                    refresh();
                })
                .setNegativeButton(R.string.dialog_negative, null)
                .create()
                .show();
    }

    /** 长按拖动排序：只交换列表位置，松手时把新顺序写进 Prefers。 */
    private class DragCallback extends ItemTouchHelper.Callback {

        @Override
        public boolean isLongPressDragEnabled() {
            return true;
        }

        @Override
        public boolean isItemViewSwipeEnabled() {
            return false;
        }

        @Override
        public int getMovementFlags(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
            return makeMovementFlags(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0);
        }

        @Override
        public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder source, @NonNull RecyclerView.ViewHolder target) {
            int from = source.getBindingAdapterPosition();
            int to = target.getBindingAdapterPosition();
            if (from < 0 || to < 0 || from >= files.size() || to >= files.size()) return false;
            files.add(to, files.remove(from));
            adapter.notifyItemMoved(from, to);
            return true;
        }

        @Override
        public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
        }

        @Override
        public void onSelectedChanged(@Nullable RecyclerView.ViewHolder viewHolder, int actionState) {
            super.onSelectedChanged(viewHolder, actionState);
            if (viewHolder != null) viewHolder.itemView.setSelected(true);
        }

        @Override
        public void clearView(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
            super.clearView(recyclerView, viewHolder);
            viewHolder.itemView.setSelected(false);
            PySourceManager.saveOrder(files, PySourceManager.orderKey(privateGroup));
            PySourceManager.apply();
        }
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

    private class FileAdapter extends RecyclerView.Adapter<FileAdapter.ViewHolder> {

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new ViewHolder(ItemPySourceBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public int getItemCount() {
            return files.size();
        }

        /** 标记当前正在用遥控器移动的那一项（高亮）。只刷新受影响的两项，避免焦点丢失。 */
        void setMoving(int index) {
            int old = movingIndex;
            movingIndex = index;
            if (old >= 0 && old < files.size()) notifyItemChanged(old);
            if (index >= 0 && index < files.size() && index != old) notifyItemChanged(index);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            File file = files.get(position);
            holder.binding.name.setText(file.getName());
            Result result = results.get(file.getName());
            if (result == null) {
                holder.binding.status.setVisibility(View.GONE);
            } else {
                holder.binding.status.setVisibility(View.VISIBLE);
                holder.binding.status.setText(result.ok ? R.string.py_source_status_ok : R.string.py_source_status_fail);
                holder.binding.status.setTextColor(ResUtil.getColor(result.ok ? R.color.py_status_ok : R.color.py_status_fail));
            }
            holder.binding.getRoot().setSelected(position == movingIndex);
            // 触摸模式下点条目什么都不做（长按拖动即可排序）；遥控器模式下点（OK 键）进入/退出移动模式
            holder.binding.getRoot().setOnClickListener(view -> {
                if (view.isInTouchMode()) return;
                toggleMove(holder.getBindingAdapterPosition());
            });
            holder.binding.getRoot().setOnKeyListener((view, keyCode, event) -> {
                if (event.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
                // 条目根容器是整行宽的可聚焦视图，「移除」按钮在它范围之内：
                // 系统的焦点搜索认为按钮不在条目的右侧，遥控右键会卡在条目上选不中按钮，这里显式转交。
                if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) {
                    holder.binding.remove.requestFocus();
                    return true;
                }
                if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER || keyCode == android.view.KeyEvent.KEYCODE_ENTER || keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER) {
                    // 移动模式下 OK 结束移动；否则选中这条进入移动模式
                    if (movingIndex >= 0) {
                        finishMove();
                    } else {
                        toggleMove(holder.getBindingAdapterPosition());
                    }
                    return true;
                }
                return handleMoveKey(keyCode);
            });
            holder.binding.remove.setOnKeyListener((view, keyCode, event) -> {
                if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) {
                    holder.binding.getRoot().requestFocus();
                    return true;
                }
                return false;
            });
            holder.binding.remove.setOnClickListener(view -> confirmRemove(file));
        }

        class ViewHolder extends RecyclerView.ViewHolder {

            private final ItemPySourceBinding binding;

            ViewHolder(@NonNull ItemPySourceBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
            }
        }
    }
}
