package com.custom.glassfp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;

import java.util.List;

public final class LanguagePickerHelper {

    private LanguagePickerHelper() {
    }

    public static void showLanguageDialog(Activity activity, Runnable onLanguageChanged) {
        List<String> codes = LocaleManager.SUPPORTED_LANGUAGES;
        String[] labels = new String[codes.size()];
        int currentIndex = 0;

        String saved = LocaleManager.getSavedLanguage(activity);
        for (int i = 0; i < codes.size(); i++) {
            String code = codes.get(i);
            if (code.equals(saved)) {
                currentIndex = i;
            }
            labels[i] = LocaleManager.getNativeDisplayName(activity, code);
        }

        new AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.language_title))
                .setSingleChoiceItems(labels, currentIndex, (dialog, which) -> {
                    String chosen = codes.get(which);
                    LocaleManager.setLanguage(activity, chosen);
                    dialog.dismiss();
                    if (onLanguageChanged != null) {
                        onLanguageChanged.run();
                    } else {
                        activity.recreate();
                    }
                })
                .show();
    }

    public static Context wrapContext(Context base) {
        return LocaleManager.applyLocale(base);
    }
}