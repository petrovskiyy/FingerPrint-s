package com.custom.glassfp;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.LocaleList;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class LocaleManager {

    public static final String PREFS_NAME = "glassfp_prefs";
    public static final String KEY_LANGUAGE = "app_language";

    public static final String LANG_SYSTEM = "system";
    public static final String LANG_EN = "en";
    public static final String LANG_RU = "ru";

    public static final List<String> SUPPORTED_LANGUAGES = Arrays.asList(
            LANG_SYSTEM,
            LANG_EN,
            LANG_RU
    );

    private LocaleManager() {
    }

    public static String getSavedLanguage(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String lang = prefs.getString(KEY_LANGUAGE, LANG_SYSTEM);
        return SUPPORTED_LANGUAGES.contains(lang) ? lang : LANG_SYSTEM;
    }

    public static void setLanguage(Context context, String languageCode) {
        String valid = SUPPORTED_LANGUAGES.contains(languageCode) ? languageCode : LANG_SYSTEM;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_LANGUAGE, valid).apply();
    }

    public static Locale resolveLocale(String languageCode) {
        if (LANG_EN.equals(languageCode)) {
            return new Locale("en");
        }
        if (LANG_RU.equals(languageCode)) {
            return new Locale("ru");
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            LocaleList systemList = Resources.getSystem().getConfiguration().getLocales();
            if (systemList.size() > 0) {
                return systemList.get(0);
            }
        }
        return Resources.getSystem().getConfiguration().locale;
    }

    public static Context applyLocale(Context baseContext) {
        String saved = getSavedLanguage(baseContext);
        Locale locale = resolveLocale(saved);
        Locale.setDefault(locale);

        Resources res = baseContext.getResources();
        Configuration config = new Configuration(res.getConfiguration());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            LocaleList localeList = new LocaleList(locale);
            config.setLocales(localeList);
            LocaleList.setDefault(localeList);
            return baseContext.createConfigurationContext(config);
        } else {
            config.locale = locale;
            res.updateConfiguration(config, res.getDisplayMetrics());
            return baseContext;
        }
    }

    public static String getNativeDisplayName(Context context, String languageCode) {
        switch (languageCode) {
            case LANG_EN:
                return "English";
            case LANG_RU:
                return "Русский";
            case LANG_SYSTEM:
            default:
                return context.getString(R.string.lang_system);
        }
    }
}