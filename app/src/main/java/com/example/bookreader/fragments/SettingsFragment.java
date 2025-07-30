package com.example.bookreader.fragments;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.Fragment;

import com.example.bookreader.R;
import com.example.bookreader.widgets.ThicknessSliderView;

public class SettingsFragment extends Fragment {

    private static final String PREFS = "reader_prefs";
    private static final String KEY_DARK_MODE = "dark_mode_interface";
    private static final String KEY_TEXT_THEME_DARK = "text_theme_dark";
    private static final String KEY_FONT_SIZE_SP = "font_size_sp";
    private static final String KEY_APPLY_ALL = "apply_font_to_all_docs";

    private SharedPreferences sp;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        sp = requireContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        // закрыть
        v.findViewById(R.id.btnClose).setOnClickListener(view ->
                requireActivity().getSupportFragmentManager().popBackStack());

        // --- Тёмный режим интерфейса ---
        SwitchCompat switchDark = v.findViewById(R.id.switchDarkMode);
        boolean dark = sp.getBoolean(KEY_DARK_MODE, true);
        switchDark.setChecked(dark);
        applyNightMode(dark);
        switchDark.setOnCheckedChangeListener((b, isChecked) -> {
            sp.edit().putBoolean(KEY_DARK_MODE, isChecked).apply();
            applyNightMode(isChecked);
        });

        // --- Тема текста (светлая/тёмная) ---
        RadioGroup rg = v.findViewById(R.id.rgTextTheme);
        boolean textDark = sp.getBoolean(KEY_TEXT_THEME_DARK, true);
        ((RadioButton) v.findViewById(textDark ? R.id.rbTextDark : R.id.rbTextLight)).setChecked(true);
        rg.setOnCheckedChangeListener((group, checkedId) ->
                sp.edit().putBoolean(KEY_TEXT_THEME_DARK, checkedId == R.id.rbTextDark).apply());

        // --- Размер шрифта (буквы “Аа” + клиновидный слайдер) ---
        TextView tvPreview = v.findViewById(R.id.tvFontPreview);
        ThicknessSliderView fontSlider = v.findViewById(R.id.fontSlider);

        float minSp = 14f;
        float maxSp = computeMaxSp(requireContext());
        fontSlider.setRange(1, 20);

        int savedSp = sp.getInt(KEY_FONT_SIZE_SP, Math.round((minSp + maxSp) / 2f));
        int startStep = spToStep(savedSp, minSp, maxSp);
        fontSlider.setValue(startStep);
        applyPreviewSize(tvPreview, savedSp);

        fontSlider.setOnValueChangeListener(step -> {
            int spSize = stepToSp(step, minSp, maxSp);
            applyPreviewSize(tvPreview, spSize);
            sp.edit().putInt(KEY_FONT_SIZE_SP, spSize).apply();
        });

        // --- Применять ко всем документам ---
        SwitchCompat switchApplyAll = v.findViewById(R.id.switchApplyAll);
        switchApplyAll.setChecked(sp.getBoolean(KEY_APPLY_ALL, true));
        switchApplyAll.setOnCheckedChangeListener((b, isChecked) ->
                sp.edit().putBoolean(KEY_APPLY_ALL, isChecked).apply());

        // --- Инструкция ---
        v.findViewById(R.id.rowManual).setOnClickListener(view ->
                Toast.makeText(requireContext(), R.string.user_manual, Toast.LENGTH_SHORT).show());
    }

    private void applyNightMode(boolean enabled) {
        AppCompatDelegate.setDefaultNightMode(
                enabled ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO
        );
    }

    private void applyPreviewSize(TextView tv, int spSize) {
        tv.setText("Аа");
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, spSize);
    }

    /** map: шаг 1..20 -> sp в [minSp..maxSp] */
    private int stepToSp(int step, float minSp, float maxSp) {
        float t = (step - 1) / 19f;
        return Math.round(minSp + (maxSp - minSp) * t);
    }

    /** map: sp -> шаг 1..20 */
    private int spToStep(int spSize, float minSp, float maxSp) {
        float t = (spSize - minSp) / (maxSp - minSp);
        return Math.round(1 + t * 19f);
    }

    /** максимально крупный читабельный размер по экрану */
    private float computeMaxSp(Context ctx) {
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        float minPx = Math.min(dm.widthPixels, dm.heightPixels);
        if (minPx <= 720) return 22f;
        if (minPx <= 1080) return 26f;
        if (minPx <= 1440) return 30f;
        return 32f;
    }
}
