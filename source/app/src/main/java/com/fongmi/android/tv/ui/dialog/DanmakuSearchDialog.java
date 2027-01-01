package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Danmaku;
import com.fongmi.android.tv.danmaku.DanmakuApi;
import com.fongmi.android.tv.databinding.DialogDanmakuSearchBinding;
import com.fongmi.android.tv.player.PlayerManager;
import com.fongmi.android.tv.ui.adapter.DanmakuAdapter;
import com.fongmi.android.tv.ui.custom.SpaceItemDecoration;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/** 搜索弹幕：按片名/集数查弹幕来源，点一条就加载。 */
public class DanmakuSearchDialog extends DialogFragment implements DanmakuAdapter.OnClickListener {

    public interface Listener {

        /** 2.2.0（TASK-15）：传「从选中项到末尾」的候选列表，调用方逐个尝试、失败回退下一条。 */
        void onDanmakuPicked(List<Danmaku> candidates);
    }

    private DialogDanmakuSearchBinding binding;
    private DanmakuAdapter adapter;
    private Listener listener;
    private PlayerManager player;

    public static DanmakuSearchDialog create(PlayerManager player, Listener listener) {
        DanmakuSearchDialog dialog = new DanmakuSearchDialog();
        dialog.player = player;
        dialog.listener = listener;
        return dialog;
    }

    public void show(Fragment fragment) {
        show(fragment.getChildFragmentManager(), "danmaku_search");
    }

    public void show(FragmentActivity activity) {
        show(activity.getSupportFragmentManager(), "danmaku_search");
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        binding = DialogDanmakuSearchBinding.inflate(LayoutInflater.from(requireActivity()));
        adapter = new DanmakuAdapter(this);
        binding.recycler.setAdapter(adapter);
        binding.recycler.addItemDecoration(new SpaceItemDecoration(1, 8));
        binding.search.setOnClickListener(view -> search());
        binding.keyword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                search();
                return true;
            }
            return false;
        });
        prefill();
        // 2.4.2：这个弹窗里的文字全是白色，但 GlassUi 的玻璃底在手机白天会取浅色（GLASS_FILL_DAY）→ 白字看不清；
        // 和其它弹幕弹窗（DanmakuSettingDialog / DanmakuMenuDialog）一样直接把根容器换成深色磨砂底。
        binding.getRoot().setBackgroundResource(R.drawable.shape_danmaku_frost);
        return new GlassAlertBuilder(requireActivity())
                .setView(binding.getRoot())
                .create();
    }

    private void prefill() {
        if (player == null) return;
        String title = player.getMediaTitle();
        String subtitle = "";
        if (player.getMetadata() != null && player.getMetadata().subtitle != null) subtitle = player.getMetadata().subtitle.toString();
        if (!TextUtils.isEmpty(title)) binding.keyword.setText(title);
        if (!TextUtils.isEmpty(subtitle)) binding.episode.setText(subtitle);
    }

    private void search() {
        String name = binding.keyword.getText() == null ? "" : binding.keyword.getText().toString().trim();
        String episode = binding.episode.getText() == null ? "" : binding.episode.getText().toString().trim();
        if (TextUtils.isEmpty(name)) return;
        hideKeyboard();
        binding.progress.setVisibility(View.VISIBLE);
        binding.recycler.setVisibility(View.GONE);
        new Thread(() -> {
            try {
                List<Danmaku> items = DanmakuApi.search(name, episode);
                // 用 App.post 而不是 requireActivity()：搜索期间对话框/Activity 可能已经关闭（切剧集、
                // 退出页面），后台线程里调 requireActivity 会抛 IllegalStateException 直接崩进程。
                com.fongmi.android.tv.App.post(() -> {
                    if (binding == null || adapter == null) return;
                    binding.progress.setVisibility(View.GONE);
                    adapter.clear();
                    adapter.addAll(items);
                    binding.recycler.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
                    if (items.isEmpty()) com.fongmi.android.tv.utils.Notify.show(R.string.danmaku_search_empty);
                });
            } catch (Exception e) {
                com.fongmi.android.tv.App.post(() -> {
                    if (binding == null) return;
                    binding.progress.setVisibility(View.GONE);
                    com.fongmi.android.tv.utils.Notify.show(e.getMessage() == null ? e.toString() : e.getMessage());
                });
            }
        }).start();
    }

    private void hideKeyboard() {
        InputMethodManager manager = (InputMethodManager) requireActivity().getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (manager != null && getView() != null) manager.hideSoftInputFromWindow(getView().getWindowToken(), 0);
    }

    @Override
    public void onItemClick(Danmaku item) {
        if (listener != null) {
            // 2.2.0（TASK-15）：从选中项起把剩余候选一起交过去，第一条失败会自动试下一条
            List<Danmaku> all = adapter.snapshot();
            int index = all.indexOf(item);
            if (index < 0) index = 0;
            listener.onDanmakuPicked(new java.util.ArrayList<>(all.subList(index, all.size())));
        }
        dismiss();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
