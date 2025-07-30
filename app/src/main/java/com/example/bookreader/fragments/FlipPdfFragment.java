// FlipPdfFragment.java
package com.example.bookreader.fragments;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.aphidmobile.flip.FlipViewController;
import com.example.bookreader.R;
import com.example.bookreader.adapters.FlipAdapter;
import com.example.bookreader.model.Book;
import com.tom_roush.pdfbox.pdmodel.PDDocument;

import java.io.InputStream;

public class FlipPdfFragment extends Fragment {
    private boolean isUserSeeking = false;
    private FlipViewController flipViewController;
    private int totalPages = 0;
    private PDDocument document;
    private Book currentBook;
    private static final String ARG_BOOK = "book_object";
    private ParentActivityWithSaveMethod saveCallback;
    private FlipAdapter adapter;

    private static final String ARG_URI  = "pdf_uri";

    // ★ ADDED: prefs для связи с настройками шрифта
    private static final String PREFS = "reader_prefs";               // тот же, что и в SettingsFragment
    private static final String KEY_FONT_SIZE_SP = "font_size_sp";    // ключ из SettingsFragment
    private SharedPreferences sp;                                     // ★ ADDED
    private SharedPreferences.OnSharedPreferenceChangeListener prefListener; // ★ ADDED

    public static FlipPdfFragment newInstance(Uri uri, Book book, ParentActivityWithSaveMethod callback) {
        FlipPdfFragment fragment = new FlipPdfFragment();
        Bundle args = new Bundle();
        args.putParcelable(ARG_URI, uri);
        args.putSerializable(ARG_BOOK, book);
        fragment.setArguments(args);
        fragment.saveCallback = callback;
        return fragment;
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        flipViewController = new FlipViewController(context, FlipViewController.HORIZONTAL);
    }

    // ★ ADDED: onCreate — оставляем твою логику и добавляем подписку на префы
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            currentBook = (Book) getArguments().getSerializable(ARG_BOOK);
        }

        // подписка на изменения размера шрифта
        sp = requireContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        prefListener = (prefs, key) -> {
            if (KEY_FONT_SIZE_SP.equals(key)) {
                // пришёл новый размер — просто пересоберём адаптер
                if (flipViewController != null) {
                    requireActivity().runOnUiThread(this::rebuildAdapter); // ★ ADDED
                }
            }
        };
        sp.registerOnSharedPreferenceChangeListener(prefListener);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {

        android.util.Log.d("FlipPdfFragment", "onCreateView() start");

        new Thread(() -> {
            try {
                Uri pdfUri = requireArguments() != null
                        ? requireArguments().getParcelable(ARG_URI)
                        : null;
                android.util.Log.d("FlipPdfFragment", "Background load thread: ARG_URI = " + pdfUri);

                if (pdfUri == null) {
                    android.util.Log.e("FlipPdfFragment", "pdfUri is null (no ARG_URI in arguments)");
                    return;
                }

                long tOpen0 = System.currentTimeMillis();
                InputStream inputStream = requireContext().getContentResolver().openInputStream(pdfUri);
                if (inputStream == null) {
                    android.util.Log.e("FlipPdfFragment", "openInputStream returned null for uri=" + pdfUri);
                    return;
                }
                long tOpen1 = System.currentTimeMillis();
                android.util.Log.d("FlipPdfFragment", "openInputStream ok in " + (tOpen1 - tOpen0) + "ms");

                long tLoad0 = System.currentTimeMillis();
                document = com.tom_roush.pdfbox.pdmodel.PDDocument.load(inputStream);
                long tLoad1 = System.currentTimeMillis();
                try { inputStream.close(); } catch (Exception closeEx) {
                    android.util.Log.w("FlipPdfFragment", "inputStream.close() threw", closeEx);
                }

                totalPages = (document != null) ? document.getNumberOfPages() : 0;

                android.util.Log.d("FlipPdfFragment",
                        "PDDocument.load() done in " + (tLoad1 - tLoad0) + "ms, totalPages=" + totalPages +
                                ", currentBook=" + (currentBook != null ? currentBook.getTitle() : "null"));

                requireActivity().runOnUiThread(() -> {
                    try {
                        // ★ CHANGED: вместо прямого создания адаптера — вызываем метод,
                        // который создаёт адаптер с учётом текущего font_size_sp
                        android.util.Log.d("FlipPdfFragment", "UI thread: calling rebuildAdapter()");
                        rebuildAdapter(); // ★ ADDED

                        if (currentBook != null) {
                            int startPage = currentBook.getCurrentPage();
                            android.util.Log.d("FlipPdfFragment", "UI thread: setSelection(currentBook.startPage)=" + startPage);
                            flipViewController.setSelection(startPage); // Переход на сохранённую страницу
                        } else {
                            android.util.Log.d("FlipPdfFragment", "UI thread: currentBook is null, skip first setSelection()");
                        }

                        android.util.Log.d("FlipPdfFragment", "UI thread: installing onPageChangeListener");
                        flipViewController.setOnPageChangeListener((page, ignored) -> {
                            android.util.Log.d("FlipPdfFragment", "onPageChange page=" + page + " -> updateProgress(" + (page - 1) + ")");
                            updateProgress(page - 1);
                        });

                        int startPage = currentBook != null ? currentBook.getCurrentPage() : 0;
                        android.util.Log.d("FlipPdfFragment", "UI thread: final setSelection(startPage)=" + startPage);
                        flipViewController.setSelection(startPage);
                        android.util.Log.d("FlipPdfFragment", "UI thread: calling updateProgress(" + startPage + ")");
                        updateProgress(startPage); // Показать прогресс на первой странице сразу
                    } catch (Throwable uiT) {
                        android.util.Log.e("FlipPdfFragment", "runOnUiThread block failed", uiT);
                    }
                });

            } catch (Throwable t) {
                android.util.Log.e("FlipPdfFragment", "onCreateView render thread failed", t);
            }
        }).start();

        return flipViewController;
    }


    // ★ ADDED: отдельный метод, который пересоздаёт адаптер под текущие настройки шрифта
    private void rebuildAdapter() {
        if (document == null || flipViewController == null) return;

        adapter = new FlipAdapter(
                requireContext(),
                document,
                flipViewController,
                currentBook
        );
        flipViewController.setAdapter(adapter);


        // возвращаемся на текущую страницу книги (ничего не теряем)
        int keepPage = currentBook != null ? currentBook.getCurrentPage() : 0;
        flipViewController.setSelection(keepPage);
        updateProgress(keepPage);
    }

    private void updateProgress(int currentPageIndex) {
        View currentView = flipViewController.getSelectedView();
        if (currentView == null) return;

        int currentPage = currentPageIndex + 1;

        // сохраняем прогресс книги как раньше
        if (currentBook != null) {
            currentBook.setCurrentPage(currentPageIndex);
            currentBook.setTotalPages(totalPages);
            com.example.bookreader.data.BookmarkStore.upsertProgress(requireContext(), currentBook);
            if (saveCallback != null) saveCallback.saveBooks();
        }

        // UI
        TextView pageText   = currentView.findViewById(R.id.pageIndicator);
        TextView rightPage  = currentView.findViewById(R.id.pageRightNumber);
        SeekBar seekBar    = currentView.findViewById(R.id.pageSeekBar);

        if (pageText != null)  pageText.setText(currentPage + " / " + totalPages);
        if (rightPage != null) rightPage.setText(String.valueOf(currentPage));

        if (seekBar != null) {
            // сбрасываем старый слушатель, чтобы не дергался от программных setProgress()
            seekBar.setOnSeekBarChangeListener(null);
            seekBar.setMax(Math.max(0, totalPages - 1));

            // во время живого перетаскивания не трогаем положение бегунка
            if (!isUserSeeking) seekBar.setProgress(currentPageIndex);

            seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onStartTrackingTouch(SeekBar sb) {
                    isUserSeeking = true;
                }

                @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                    if (fromUser) {
                        // подсказка целевой страницы во время перетаскивания
                        if (pageText != null)  pageText.setText((progress + 1) + " / " + totalPages);
                        if (rightPage != null) rightPage.setText(String.valueOf(progress + 1));
                    }
                }

                @Override public void onStopTrackingTouch(SeekBar sb) {
                    isUserSeeking = false;
                    int target = Math.max(0, Math.min(sb.getProgress(), totalPages - 1));
                    // прыгаем на выбранную страницу
                    if (flipViewController != null) {
                        flipViewController.setSelection(target);
                    }
                    // updateProgress вызовется из onPageChange,
                    // но можно продублировать для мгновенного UI:
                    // updateProgress(target);
                }
            });
        }
    }


    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (document != null) {
            try {
                document.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    // ★ ADDED: отписка от слушателя — ничего из твоего кода не убирает
    @Override
    public void onDestroy() {
        super.onDestroy();
        if (sp != null && prefListener != null) {
            sp.unregisterOnSharedPreferenceChangeListener(prefListener);
        }
    }
}
