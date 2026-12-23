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

public class LicenseDialog extends DialogFragment {

    public static void show(Fragment fragment) {
        new LicenseDialog().show(fragment.getChildFragmentManager(), "license");
    }

    public static void show(FragmentActivity activity) {
        new LicenseDialog().show(activity.getSupportFragmentManager(), "license");
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        return new MaterialAlertDialogBuilder(requireActivity())
                .setTitle(R.string.license_title)
                .setMessage(readLicense())
                .setPositiveButton(R.string.dialog_positive, null)
                .create();
    }

    private String readLicense() {
        StringBuilder text = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(requireContext().getAssets().open("license.md"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) text.append(line).append('\n');
        } catch (IOException e) {
            throw new IllegalStateException("Unable to read the bundled GPL-3.0 license", e);
        }
        return text.toString().trim();
    }
}
