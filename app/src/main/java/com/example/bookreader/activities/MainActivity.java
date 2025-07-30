package com.example.bookreader.activities;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.bookreader.R;
import com.example.bookreader.fragments.BookmarksFragment;
import com.example.bookreader.fragments.BooksFragment;
import com.example.bookreader.fragments.ParentActivityWithSaveMethod;
import com.example.bookreader.fragments.SettingsFragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;

public class MainActivity extends AppCompatActivity implements ParentActivityWithSaveMethod {

    private BottomNavigationView bottomNavigationView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        bottomNavigationView = findViewById(R.id.bottom_navigation_view);

        // Подсветка иконок/текста: активный — белый, неактивный — #CCA88F
        bottomNavigationView.setItemIconTintList(
                ContextCompat.getColorStateList(this, R.color.bottom_nav_selector));
        bottomNavigationView.setItemTextColor(
                ContextCompat.getColorStateList(this, R.color.bottom_nav_selector));

        bottomNavigationView.setOnItemSelectedListener(this::onBottomItemSelected);

        // Стартуем с вкладки «Книги»
        if (savedInstanceState == null) {
            bottomNavigationView.setSelectedItemId(R.id.nav_books); // вызовет onBottomItemSelected
        }
    }

    private boolean onBottomItemSelected(@NonNull MenuItem item) {
        Fragment fragment = null;

        int id = item.getItemId();
        if (id == R.id.nav_home) {
            fragment = new BookmarksFragment();          // Главная
        } else if (id == R.id.nav_books) {
            fragment = new BooksFragment();         // Книги (стартовая)
        } else if (id == R.id.nav_settings) {
            fragment = new SettingsFragment();      // Настройки
        }

        if (fragment != null) {
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.main_container, fragment)
                    .commit();
            return true;
        }
        return false;
    }

    // Колбэк для сохранения списка книг (дергается из ридера/адаптера)
    @Override
    public void saveBooks() {
        Fragment current = getSupportFragmentManager().findFragmentById(R.id.main_container);
        if (current instanceof BooksFragment) {
            ((BooksFragment) current).saveBooks();
        }
    }

    // Показ/скрытие нижней навигации (когда открываем полноэкранный ридер и т.п.)
    public void showBottomNavigation(boolean show) {
        if (bottomNavigationView != null) {
            bottomNavigationView.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }
}
