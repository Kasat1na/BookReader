package com.example.bookreader.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.bookreader.R;
import com.example.bookreader.widgets.ThicknessSliderView;

public class StylusFragment extends Fragment {

    private ThicknessSliderView thicknessScale;
    private TextView strokeValue;
    private Button btnSave;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {

        // Подключаем твой xml макет (замени на реальное имя файла)
        return inflater.inflate(R.layout.activity_stylus_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view,
                              @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        thicknessScale = view.findViewById(R.id.thicknessScale);
        strokeValue = view.findViewById(R.id.strokeValue);
        btnSave = view.findViewById(R.id.btnSave);

        // Настраиваем диапазон
        thicknessScale.setRange(1, 20);
        thicknessScale.setValue(10);
        strokeValue.setText(String.valueOf(thicknessScale.getValue()));

        // Слушаем изменения
        thicknessScale.setOnValueChangeListener(v -> {
            strokeValue.setText(String.valueOf(v));
            // тут можно ещё предпросмотр кисти менять
        });

        // Обработка кнопки "Сохранить"
        btnSave.setOnClickListener(v -> {
            int thickness = thicknessScale.getValue();
            // Здесь сохрани толщину в настройки или верни в активити
            // Например:
            // StylusSettings.saveThickness(getContext(), thickness);
            requireActivity().onBackPressed();
        });
    }
}
