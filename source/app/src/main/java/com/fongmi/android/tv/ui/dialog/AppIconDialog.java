package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.utils.AppIconSwitcher;
import com.fongmi.android.tv.utils.Notify;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** 桌面图标：只能从内置的 6 个图标库里选，点选立即生效（桌面可能需等几秒刷新）。 */
public class AppIconDialog extends DialogFragment {

    private static final int[] ICONS = {R.mipmap.ic_launcher_holo, R.mipmap.ic_launcher_white, R.mipmap.ic_launcher_sky, R.mipmap.ic_launcher_mint, R.mipmap.ic_launcher_aurora};

    public interface Listener {

        void onIconChanged(int style);
    }

    public static void show(Fragment fragment) {
        new AppIconDialog().show(fragment.getChildFragmentManager(), "app_icon");
    }

    public static void show(FragmentActivity activity) {
        new AppIconDialog().show(activity.getSupportFragmentManager(), "app_icon");
    }

    public static String name(Context context, int style) {
        String[] names = context.getResources().getStringArray(R.array.icon_style);
        return names[Math.max(0, Math.min(style, names.length - 1))];
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        ListView list = new ListView(requireActivity());
        list.setAdapter(new IconAdapter());
        list.setOnItemClickListener((parent, view, position, id) -> {
            Setting.putIconStyle(position);
            AppIconSwitcher.apply(position);
            Notify.show(getString(R.string.icon_style_applied, name(requireContext(), position)));
            notifyChanged(position);
            dismiss();
        });
        return new MaterialAlertDialogBuilder(requireActivity())
                .setTitle(R.string.setting_app_icon)
                .setView(list)
                .setNegativeButton(R.string.dialog_negative, null)
                .create();
    }

    /** 通知宿主（Fragment 或 Activity）图标已切换。 */
    private void notifyChanged(int style) {
        if (getParentFragment() instanceof Listener listener) listener.onIconChanged(style);
        else if (requireActivity() instanceof Listener listener) listener.onIconChanged(style);
    }

    private class IconAdapter extends BaseAdapter {

        @Override
        public int getCount() {
            return ICONS.length;
        }

        @Override
        public Object getItem(int position) {
            return position;
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View view = convertView != null ? convertView : LayoutInflater.from(requireActivity()).inflate(R.layout.item_app_icon, parent, false);
            ((ImageView) view.findViewById(R.id.icon)).setImageResource(ICONS[position]);
            ((TextView) view.findViewById(R.id.name)).setText(name(requireContext(), position));
            view.findViewById(R.id.selected).setVisibility(position == Setting.getIconStyle() ? View.VISIBLE : View.INVISIBLE);
            return view;
        }
    }
}
