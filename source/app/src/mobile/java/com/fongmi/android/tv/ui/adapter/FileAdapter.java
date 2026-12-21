package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.AdapterFileBinding;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class FileAdapter extends RecyclerView.Adapter<FileAdapter.ViewHolder> {

    private final OnClickListener listener;
    private final List<File> mItems;
    private final Set<File> selected = new LinkedHashSet<>();
    private boolean multiple;

    public FileAdapter(OnClickListener listener) {
        this.mItems = new ArrayList<>();
        this.listener = listener;
    }

    public interface OnClickListener {

        void onItemClick(File file);
    }

    public void addAll(List<File> items) {
        mItems.clear();
        mItems.addAll(items);
        notifyDataSetChanged();
    }

    /** 多选模式（导入 PY 时可一次选多个文件）。 */
    public void setMultiple(boolean multiple) {
        this.multiple = multiple;
        if (!multiple) selected.clear();
        notifyDataSetChanged();
    }

    public boolean isMultiple() {
        return multiple;
    }

    public List<File> getSelected() {
        return new ArrayList<>(selected);
    }

    public void toggle(File file) {
        if (!selected.remove(file)) selected.add(file);
        int index = mItems.indexOf(file);
        if (index >= 0) notifyItemChanged(index);
    }

    public void clearSelected() {
        selected.clear();
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(AdapterFileBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        File file = mItems.get(position);
        holder.binding.name.setText(file.getName());
        holder.binding.getRoot().setOnClickListener(v -> listener.onItemClick(file));
        holder.binding.image.setImageResource(file.isDirectory() ? R.drawable.ic_folder : R.drawable.ic_file);
        boolean checked = multiple && !file.isDirectory() && selected.contains(file);
        holder.binding.check.setVisibility(multiple && !file.isDirectory() ? View.VISIBLE : View.GONE);
        holder.binding.check.setSelected(checked);
        holder.binding.check.setAlpha(checked ? 1f : 0.25f);
        holder.binding.getRoot().setSelected(checked);
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterFileBinding binding;

        ViewHolder(@NonNull AdapterFileBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
