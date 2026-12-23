package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;

import com.fongmi.android.tv.R;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** 通用单行文本输入弹窗（弹幕接口地址、接口名称等用）。 */
public class InputDialog extends DialogFragment {

    public interface Callback {

        void onText(String text);
    }

    private int titleRes;
    private String title;
    private String value;
    private String hint;
    private Callback callback;

    public InputDialog title(int titleRes) {
        this.titleRes = titleRes;
        return this;
    }

    public InputDialog title(String title) {
        this.title = title;
        return this;
    }

    public InputDialog value(String value) {
        this.value = value;
        return this;
    }

    public InputDialog hint(String hint) {
        this.hint = hint;
        return this;
    }

    public InputDialog callback(Callback callback) {
        this.callback = callback;
        return this;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        EditText input = new EditText(requireActivity());
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint(hint == null ? "" : hint);
        input.setText(TextUtils.isEmpty(value) ? "" : value);
        input.setSelection(input.getText().length());
        LinearLayout wrapper = new LinearLayout(requireActivity());
        wrapper.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        wrapper.setPadding(pad, pad / 2, pad, 0);
        wrapper.addView(input, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        String text = title != null ? title : (titleRes == 0 ? "" : getString(titleRes));
        return new MaterialAlertDialogBuilder(requireActivity())
                .setTitle(text)
                .setView(wrapper)
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) -> {
                    if (callback != null) callback.onText(input.getText().toString().trim());
                })
                .create();
    }
}
