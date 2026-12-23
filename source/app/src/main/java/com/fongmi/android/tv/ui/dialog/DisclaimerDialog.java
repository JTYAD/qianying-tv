package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.R;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class DisclaimerDialog extends DialogFragment {

    public static void show(Fragment fragment) {
        new DisclaimerDialog().show(fragment.getChildFragmentManager(), "disclaimer");
    }

    public static void show(FragmentActivity activity) {
        new DisclaimerDialog().show(activity.getSupportFragmentManager(), "disclaimer");
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        return new MaterialAlertDialogBuilder(requireActivity())
                .setTitle(R.string.disclaimer_title)
                .setMessage(readDisclaimer())
                .setPositiveButton(R.string.dialog_positive, null)
                .create();
    }

    private String readDisclaimer() {
        StringBuilder text = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(requireContext().getAssets().open("disclaimer.md"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("#")) line = line.replaceFirst("^#+\\s*", "");
                text.append(line.replace("**", "").replace("`", "")).append('\n');
            }
        } catch (IOException e) {
            throw new IllegalStateException("Unable to read the bundled disclaimer", e);
        }
        return text.toString().trim();
    }
}
