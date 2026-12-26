package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.bean.Collect;
import com.fongmi.android.tv.databinding.AdapterTypeBinding;

import java.util.ArrayList;
import java.util.List;

/** TV 搜索结果页左侧的站点列（竖排）。选中项由 selected 状态高亮。 */
public class CollectSiteAdapter extends RecyclerView.Adapter<CollectSiteAdapter.ViewHolder> {

    private final List<Collect> mItems = new ArrayList<>();

    public void add(Collect item) {
        item.setSelected(mItems.size() == selectedIndex);
        mItems.add(item);
        notifyItemInserted(mItems.size() - 1);
    }

    public void clear() {
        mItems.clear();
        selectedIndex = -1;
        notifyDataSetChanged();
    }

    public Collect get(int position) {
        return mItems.get(position);
    }

    private int selectedIndex = -1;

    public void setSelected(int position) {
        if (selectedIndex == position) return;
        int old = selectedIndex;
        selectedIndex = position;
        if (old >= 0 && old < mItems.size()) {
            mItems.get(old).setSelected(false);
            notifyItemChanged(old);
        }
        if (position >= 0 && position < mItems.size()) {
            mItems.get(position).setSelected(true);
            notifyItemChanged(position);
        }
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(AdapterTypeBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Collect item = mItems.get(position);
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
