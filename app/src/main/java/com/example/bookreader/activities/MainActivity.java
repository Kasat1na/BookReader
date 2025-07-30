package com.example.bookreader.activities;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.example.bookreader.R;
import com.example.bookreader.fragments.BooksFragment;
import com.example.bookreader.fragments.HomeFragment;
import com.example.bookreader.fragments.ParentActivityWithSaveMethod;
import com.example.bookreader.fragments.SettingsFragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.navigation.NavigationBarView;

public class MainActivity extends AppCompatActivity implements ParentActivityWithSaveMethod {

    private Fragment fragment;
    private FragmentManager fragmentManager;
    private BottomNavigationView bottomNavigationView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        bottomNavigationView = findViewById(R.id.bottom_navigation_view);
        bottomNavigationView.setItemIconTintList(null); // Оставить оригинальный цвет иконок

        bottomNavigationView.setOnItemSelectedListener(new NavigationBarView.OnItemSelectedListener() {
            @Override
            public boolean onNavigationItemSelected(@NonNull MenuItem item) {
                int id = item.getItemId();

                if (id == R.id.nav_home) {
                    //  fragment = new HomeFragment();
                } else if (id == R.id.nav_books) {
                    fragment = new BooksFragment();
                } else if (id == R.id.nav_settings) {
                   // fragment = new SettingsFragment();
                }

                if (fragment != null) {
                    fragmentManager = getSupportFragmentManager();
                    fragmentManager.beginTransaction()
                            .replace(R.id.main_container, fragment)
                            .commit();
                    return true;
                }
                return false;
            }
        });

        // Загрузка стартового фрагмента
        if (savedInstanceState == null) {
            fragment = new BooksFragment();
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.main_container, fragment)
                    .commit();
        }
    }
    @Override
    public void saveBooks() {
        Fragment fragment = getSupportFragmentManager().findFragmentById(R.id.main_container);
        if (fragment instanceof BooksFragment) {
            ((BooksFragment) fragment).saveBooks();
        }
    }
    public void showBottomNavigation(boolean show) {
        if (bottomNavigationView != null) {
            bottomNavigationView.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }
}
