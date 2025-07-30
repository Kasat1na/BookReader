// FlipPdfFragment.java
package com.example.bookreader.fragments;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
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

    private FlipViewController flipViewController;
    private int totalPages = 0;
    private PDDocument document;
    private Book currentBook;
    private static final String ARG_BOOK = "book_object";
    private ParentActivityWithSaveMethod saveCallback;


    private static final String ARG_URI = "pdf_uri";

    public static FlipPdfFragment newInstance(Uri uri, Book book, ParentActivityWithSaveMethod callback)
    {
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

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {

        new Thread(() -> {
            try {
                Uri pdfUri = requireArguments().getParcelable(ARG_URI);
                InputStream inputStream = requireContext().getContentResolver().openInputStream(pdfUri);

                document = PDDocument.load(inputStream);
                inputStream.close();

                totalPages = document.getNumberOfPages();

                requireActivity().runOnUiThread(() -> {
                    FlipAdapter adapter =
                            new FlipAdapter(requireContext(), document, 1.2f /*renderScale*/, flipViewController);

                    flipViewController.setAdapter(adapter);
                    if (currentBook != null) {
                        int startPage = currentBook.getCurrentPage();
                        flipViewController.setSelection(startPage); // Переход на сохранённую страницу
                    }

                    flipViewController.setOnPageChangeListener((page, ignored) -> {
                        updateProgress(page - 1);
                    });

                    int startPage = currentBook.getCurrentPage();
                    flipViewController.setSelection(startPage);
                    updateProgress(startPage); // ← это нужно добавить вместо updateProgress(0)
// Показать прогресс на первой странице сразу
                });

            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();

        return flipViewController;
    }

    private void updateProgress(int currentPageIndex) {
        View currentView = flipViewController.getSelectedView();
        if (currentView == null) {
            android.util.Log.d("FlipPdfFragment", "currentView == null");
            return;
        }

        int currentPage = currentPageIndex + 1;

        android.util.Log.d("FlipPdfFragment", "updateProgress: currentPage = " + currentPage + ", totalPages = " + totalPages);

        if (currentBook != null) {
            currentBook.setCurrentPage(currentPageIndex);
            currentBook.setTotalPages(totalPages);

            android.util.Log.d("FlipPdfFragment", "Book updated: title = " + currentBook.getTitle() +
                    ", currentPage = " + currentBook.getCurrentPage() +
                    ", totalPages = " + currentBook.getTotalPages());

            if (saveCallback != null) {
                Log.d("FlipPdfFragment", "Calling saveBooks() via direct callback...");
                saveCallback.saveBooks();
            }
            else {
                android.util.Log.d("FlipPdfFragment", "getActivity() is NOT instance of ParentActivityWithSaveMethod");
            }
        } else {
            android.util.Log.d("FlipPdfFragment", "currentBook is null");
        }

        // UI обновление (оставляем как есть)
        TextView pageText = currentView.findViewById(R.id.pageIndicator);
        TextView rightPage = currentView.findViewById(R.id.pageRightNumber);
        ProgressBar progressBar = currentView.findViewById(R.id.pageProgressBar);

        if (pageText != null) {
            pageText.setText("Страница " + currentPage + " из " + totalPages);
        }

        if (rightPage != null) {
            rightPage.setText(String.valueOf(currentPage));
        }

        if (progressBar != null) {
            int progressPercent = (int) ((currentPage / (float) totalPages) * 100);
            progressBar.setProgress(progressPercent);
        }
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            currentBook = (Book) getArguments().getSerializable(ARG_BOOK);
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
}
