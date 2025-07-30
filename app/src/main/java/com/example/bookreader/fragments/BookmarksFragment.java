package com.example.bookreader.fragments;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.bookreader.R;
import com.example.bookreader.activities.PdfReaderActivity;
import com.example.bookreader.adapters.BookmarksAdapter;
import com.example.bookreader.data.BookmarkStore;
import com.example.bookreader.model.Book;

import java.io.File;
import java.util.ArrayList;

public class BookmarksFragment extends Fragment {

    private static final String TAG = "BookmarksFragment";

    private ArrayList<Book> data = new ArrayList<>();
    private BookmarksAdapter adapter;

    // Принимаем результат от PdfReaderActivity
    private final ActivityResultLauncher<Intent> readerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                Log.d(TAG, "readerLauncher resultCode = " + result.getResultCode());
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    Book updated = (Book) result.getData().getSerializableExtra("updated_book");
                    Log.d(TAG, "Updated book from reader: " + updated);
                    if (updated != null) {
                        BookmarkStore.upsertProgress(requireContext(), updated);
                        for (int i = 0; i < data.size(); i++) {
                            Book b = data.get(i);
                            if (b.getFilePath().equals(updated.getFilePath())) {
                                b.setCurrentPage(updated.getCurrentPage());
                                b.setTotalPages(updated.getTotalPages());
                                adapter.notifyItemChanged(i);
                                Log.d(TAG, "Book progress updated in adapter: " + b.getTitle());
                                break;
                            }
                        }
                    }
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_bookmarks, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);

        RecyclerView rv = v.findViewById(R.id.rvBookmarks);
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));

        data.clear();
        data.addAll(BookmarkStore.getAll(requireContext()));
        Log.d(TAG, "Loaded " + data.size() + " bookmarks");

        adapter = new BookmarksAdapter(requireContext(), data, book -> {
            Log.d(TAG, "Book clicked: " + book.getTitle() + " | path=" + book.getFilePath());

            String path = book.getFilePath();
            if (path == null || path.isEmpty()) {
                Log.w(TAG, "Book path is null or empty, skipping");
                return;
            }

            Uri uri = Uri.parse(path);

            String fileName = uri.getLastPathSegment();
            Log.d(TAG, "Resolved URI: " + uri + " | fileName=" + fileName);

            // Если это конвертированный DJVU
            if (fileName != null && fileName.startsWith("converted_")) {
                Log.d(TAG, "Opening PdfReaderActivity for converted file...");
                Intent intent = new Intent(requireContext(), PdfReaderActivity.class);
                intent.putExtra("book_object", book);
                readerLauncher.launch(intent);
                return;
            }

            // Обычный PDF
            Log.d(TAG, "Opening FlipPdfFragment for normal PDF...");
            requireActivity().getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.main_container,
                            com.example.bookreader.fragments.FlipPdfFragment.newInstance(uri, book, null))
                    .addToBackStack(null)
                    .commit();
        });

        rv.setAdapter(adapter);
    }
}
