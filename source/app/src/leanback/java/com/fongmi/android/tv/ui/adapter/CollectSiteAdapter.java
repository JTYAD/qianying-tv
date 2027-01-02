package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.bean.Collect;
import com.fongmi.android.tv.databinding.AdapterTypeBinding;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** TV 搜索结果页左侧的站点列（竖排）。选中项由 selected 状态高亮；2.5.1 起按 hiddenKeys 过滤空站点的页签（真实页全保留）。 */
public class CollectSiteAdapter extends RecyclerView.Adapter<CollectSiteAdapter.ViewHolder> {

    private final List<Collect> mItems = new ArrayList<>();
    /** 2.5.1（TASK-08）：要隐藏的站点 key（空结果/失败/超时的站）；"all" 永不隐藏。 */
    private final Set<String> hiddenKeys = new HashSet<>();

    public void add(Collect item) {
        item.setSelected(mItems.size() == selectedIndex);
        mItems.add(item);
        if (isHidden(item)) notifyDataSetChanged();
        else notifyItemInserted(Math.max(0, getVisibleCount() - 1));
    }

    public void clear() {
        mItems.clear();
        hiddenKeys.clear();
        selectedIndex = -1;
        notifyDataSetChanged();
    }

    public Collect get(int position) {
        return mItems.get(position);
    }

    /** 真实页数（= ViewPager 的页数，mItems 与页一一对应）。 */
    public int getRealCount() {
        return mItems.size();
    }

    /** 2.5.1：当前可见（未隐藏）的站点数。 */
    public int getVisibleCount() {
        int count = 0;
        for (Collect item : mItems) if (!isHidden(item)) count++;
        return count;
    }

    /** 2.5.1：设置要隐藏的站点 key；与当前相同则不动，避免无意义刷新。 */
    public void setHidden(Set<String> keys) {
        Set<String> next = new HashSet<>();
        if (keys != null) next.addAll(keys);
        if (hiddenKeys.equals(next)) return;
        hiddenKeys.clear();
        hiddenKeys.addAll(next);
        notifyDataSetChanged();
    }

    private boolean isHidden(Collect item) {
        return item != null && !"all".equals(item.getSite().getKey()) && hiddenKeys.contains(item.getSite().getKey());
    }

    /** 真实页下标 → 可见行下标（被隐藏或越界返回 -1）。 */
    public int toVisible(int real) {
        if (real < 0 || real >= mItems.size() || isHidden(mItems.get(real))) return -1;
        int visible = 0;
        for (int i = 0; i < real; i++) if (!isHidden(mItems.get(i))) visible++;
        return visible;
    }

    /** 可见行下标 → 真实页下标（越界回落 0）。 */
    public int toReal(int visible) {
        if (visible < 0) return 0;
        int seen = 0;
        for (int i = 0; i < mItems.size(); i++) {
            if (isHidden(mItems.get(i))) continue;
            if (seen == visible) return i;
            seen++;
        }
        return 0;
    }

    private int selectedIndex = -1;

    public int getSelectedIndex() {
        return selectedIndex;
    }

    public void setSelected(int position) {
        if (selectedIndex == position) return;
        int old = selectedIndex;
        selectedIndex = position;
        if (old >= 0 && old < mItems.size()) {
            mItems.get(old).setSelected(false);
            int visible = toVisible(old);
            if (visible >= 0) notifyItemChanged(visible);
        }
        if (position >= 0 && position < mItems.size()) {
            mItems.get(position).setSelected(true);
            int visible = toVisible(position);
            if (visible >= 0) notifyItemChanged(visible);
        }
    }

    @Override
    public int getItemCount() {
        return getVisibleCount();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(AdapterTypeBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Collect item = mItems.get(toReal(position));
        holder.binding.text.setText(item.getSite().getName());
        holder.binding.text.setSelected(item.isSelected());
        holder.binding.text.setSingleLine(true);
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterTypeBinding binding;

        ViewHolder(@NonNull AdapterTypeBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
