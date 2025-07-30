package com.example.bookreader.fragments;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bookreader.DjVuConverter;
import com.example.bookreader.R;
import com.example.bookreader.activities.PdfReaderActivity;
import com.example.bookreader.adapters.BookAdapter;
import com.example.bookreader.api.ConvertApi;
import com.example.bookreader.model.Book;
import com.example.bookreader.fragments.TextBookFragment;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.InputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.scalars.ScalarsConverterFactory;
import com.example.bookreader.fragments.ParentActivityWithSaveMethod;


public class BooksFragment extends Fragment implements ParentActivityWithSaveMethod {



    private static final String TAG = "BooksFragment";
    private static final String BOOKS_FILE = "books.txt";

    private BookAdapter bookAdapter;
    private List<Book> savedBooks = new ArrayList<>();
    private ActivityResultLauncher<Intent> filePickerLauncher;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {

        View view = inflater.inflate(R.layout.books_fragment, container, false);

        RecyclerView recyclerView = view.findViewById(R.id.bookRecyclerView);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        bookAdapter = new BookAdapter(requireContext(), new BookAdapter.OnBookClickListener() {
            @Override
            public void onBookClick(Book book) {
                Uri fileUri = Uri.parse(book.getFilePath());
                String fileName = Uri.parse(book.getFilePath()).getLastPathSegment();

                if (fileName != null && fileName.startsWith("converted_")) {
                    Intent intent = new Intent(requireContext(), PdfReaderActivity.class);
                    intent.putExtra("book_object", book);
                    readerLauncher.launch(intent);
                } else {
                    FlipPdfFragment fragment = FlipPdfFragment.newInstance(fileUri, book, BooksFragment.this);
                    requireActivity().getSupportFragmentManager()
                            .beginTransaction()
                            .replace(R.id.main_container, fragment)
                            .addToBackStack(null)
                            .commit();
                }
            }

            @Override
            public void onBookDelete(Book book) {
                deleteBook(book);  // 🧹 вызов метода удаления
            }
        });


        recyclerView.setAdapter(bookAdapter);
        loadBooks();

        ImageView addButton = view.findViewById(R.id.addBookButton);
        addButton.setOnClickListener(v -> openFilePicker());

        registerFilePicker();

        return view;
    }
    private void deleteBook(Book book) {
        savedBooks.remove(book);
        bookAdapter.removeBook(book);

        // Удалить файл, если он сохранён внутри filesDir
        try {
            Uri fileUri = Uri.parse(book.getFilePath());
            File file = new File(fileUri.getPath());
            if (file.exists() && file.getAbsolutePath().contains(requireContext().getFilesDir().getAbsolutePath())) {
                file.delete();
            }
        } catch (Exception e) {
            Log.e(TAG, "Ошибка при удалении файла книги", e);
        }

        saveBooks(); // Обновить файл books.txt
    }

    private final ActivityResultLauncher<Intent> readerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    Book updatedBook = (Book) result.getData().getSerializableExtra("updated_book");
                    if (updatedBook != null) {
                        for (Book book : savedBooks) {
                            if (book.getFilePath().equals(updatedBook.getFilePath())) {
                                book.setCurrentPage(updatedBook.getCurrentPage());
                                book.setTotalPages(updatedBook.getTotalPages());
                                break;
                            }
                        }
                        bookAdapter.notifyDataSetChanged();
                        saveBooks();
                    }
                }
            });


    private void openFilePicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/pdf",
                "application/x-djvu",
                "image/vnd.djvu"
        });
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        filePickerLauncher.launch(intent);
    }

    private void registerFilePicker() {
        filePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null) {
                            String name = getFileName(uri);
                            if (name.endsWith(".djvu")) {
                                uploadAndConvertDjvu(uri);
                            } else if (name.endsWith(".pdf")) {
                                try {
                                    File savedFile = copyFileToInternalStorage(uri, name);
                                    addBookToList(new Book(name, Uri.fromFile(savedFile).toString()));
                                } catch (IOException e) {
                                    Log.e(TAG, "Ошибка сохранения PDF", e);
                                }
                            } else {
                                Log.d(TAG, "Неподдерживаемый формат файла: " + name);
                            }
                        }
                    }
                }
        );
    }

    private void uploadAndConvertDjvu(Uri uri) {
        String originalName = getFileName(uri);
        String tempTitle = originalName + " (Конвертация...)";

        // Добавляем заглушку-книгу во время фоновой конвертации
        Book pendingBook = new Book(tempTitle, "");
        savedBooks.add(pendingBook);
        bookAdapter.addBook(pendingBook);

        new Thread(() -> {
            try {
                File djvuFile = createTempFileFromUri(uri);
                File outputDir = new File(requireContext().getCacheDir(), "pages");
                outputDir.mkdirs();

                DjVuConverter converter = new DjVuConverter();
                String[] imagePaths = converter.nativeRenderPages(djvuFile.getAbsolutePath(), outputDir.getAbsolutePath());

                if (imagePaths == null || imagePaths.length == 0) {
                    Log.e(TAG, "Не удалось рендерить страницы DjVu");
                    return;
                }

                File pdfFile = new File(requireContext().getFilesDir(), "converted_" + System.currentTimeMillis() + ".pdf");
                PdfDocument pdfDocument = new PdfDocument();

                for (String imagePath : imagePaths) {
                    Bitmap bitmap = BitmapFactory.decodeFile(imagePath);
                    if (bitmap == null) continue;

                    PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(
                            bitmap.getWidth(), bitmap.getHeight(), 1).create();
                    PdfDocument.Page page = pdfDocument.startPage(pageInfo);
                    page.getCanvas().drawBitmap(bitmap, 0, 0, null);
                    pdfDocument.finishPage(page);
                }

                try (FileOutputStream fos = new FileOutputStream(pdfFile)) {
                    pdfDocument.writeTo(fos);
                }
                pdfDocument.close();

                Uri pdfUri = FileProvider.getUriForFile(
                        requireContext(),
                        requireContext().getPackageName() + ".provider",
                        pdfFile
                );

                String finalTitle = originalName.replace(".djvu", ".pdf");

                // Обновляем заглушку-книгу
                for (Book book : savedBooks) {
                    if (book.getTitle().equals(tempTitle)) {
                        book.setTitle(finalTitle);
                        book.setFilePath(pdfUri.toString());
                        break;
                    }
                }

                requireActivity().runOnUiThread(() -> {
                    bookAdapter.notifyDataSetChanged();
                    saveBooks();
                });

            } catch (IOException e) {
                Log.e(TAG, "Ошибка обработки DjVu", e);
            }
        }).start();
    }


    private File createTempFileFromUri(Uri uri) throws IOException {
        InputStream inputStream = requireContext().getContentResolver().openInputStream(uri);
        File tempFile = File.createTempFile("upload", ".djvu", requireContext().getCacheDir());
        FileOutputStream outputStream = new FileOutputStream(tempFile);
        byte[] buffer = new byte[4096];
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            outputStream.write(buffer, 0, read);
        }
        outputStream.flush();
        inputStream.close();
        outputStream.close();
        return tempFile;
    }
    private File copyFileToInternalStorage(Uri uri, String fileName) throws IOException {
        InputStream inputStream = requireContext().getContentResolver().openInputStream(uri);
        File outFile = new File(requireContext().getFilesDir(), fileName);
        FileOutputStream outputStream = new FileOutputStream(outFile);
        byte[] buffer = new byte[4096];
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            outputStream.write(buffer, 0, read);
        }
        outputStream.flush();
        inputStream.close();
        outputStream.close();
        return outFile;
    }

    private void addBookToList(Book newBook) {
        // Проверка по filePath (можно также по title, если хочешь)
        for (Book book : savedBooks) {
            if (book.getFilePath().equals(newBook.getFilePath())) {
                Log.d(TAG, "Книга уже есть в списке, не добавляем: " + newBook.getTitle());
                return; // Уже есть — выходим
            }
        }

        // Добавляем только если не дубликат
        savedBooks.add(newBook);
        bookAdapter.addBook(newBook);
        saveBooks();
    }
    private void removeDuplicates() {
        Set<String> paths = new HashSet<>();
        List<Book> unique = new ArrayList<>();
        for (Book book : savedBooks) {
            if (!paths.contains(book.getFilePath())) {
                paths.add(book.getFilePath());
                unique.add(book);
            }
        }
        savedBooks = unique;
    }

    public void saveBooks() {
        removeDuplicates();
        android.util.Log.d("BooksFragment", "saveBooks() called. Saving " + savedBooks.size() + " books.");

        File file = new File(requireContext().getFilesDir(), BOOKS_FILE);
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
            for (Book book : savedBooks) {
                String line = book.getTitle() + "|" + book.getFilePath() + "|" + book.getCurrentPage() + "|" + book.getTotalPages();
                writer.write(line);
                writer.newLine();

                android.util.Log.d("BooksFragment", "Saved: " + line);
            }
        } catch (IOException e) {
            android.util.Log.e("BooksFragment", "Ошибка сохранения списка книг", e);
        }
    }



    private void loadBooks() {
        File file = new File(requireContext().getFilesDir(), BOOKS_FILE);
        if (!file.exists()) return;

        // ❗ ОЧИЩАЕМ старый список
        savedBooks.clear();
        bookAdapter.clearBooks(); // Предполагается, что ты добавишь этот метод в адаптер

        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split("\\|");
                if (parts.length >= 4) {
                    Book book = new Book(parts[0], parts[1]);
                    book.setCurrentPage(Integer.parseInt(parts[2]));
                    book.setTotalPages(Integer.parseInt(parts[3]));
                    savedBooks.add(book);
                    bookAdapter.addBook(book);
                }
            }
        } catch (IOException e) {
            Log.e(TAG, "Ошибка загрузки списка книг", e);
        }
    }




    private String getFileName(Uri uri) {
        String name = "file";
        Cursor cursor = requireContext().getContentResolver().query(uri, null, null, null, null);
        if (cursor != null) {
            int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
            if (cursor.moveToFirst() && nameIndex >= 0) {
                name = cursor.getString(nameIndex);
            }
            cursor.close();
        }
        return name;
    }
}
