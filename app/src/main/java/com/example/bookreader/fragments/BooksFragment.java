package com.example.bookreader.fragments;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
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
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bookreader.R;
import com.example.bookreader.activities.PdfReaderActivity;
import com.example.bookreader.adapters.BookAdapter;
import com.example.bookreader.model.Book;

import com.example.bookreader.fragments.TextBookFragment;
import com.example.bookreader.api.ConvertApi;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.IOException;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Retrofit;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.converter.scalars.ScalarsConverterFactory;

import androidx.core.content.FileProvider;



public class BooksFragment extends Fragment {

    private static final String TAG = "BooksFragment";
    private BookAdapter bookAdapter;
    private ActivityResultLauncher<Intent> filePickerLauncher;
    private static final int PICK_DJVU_FILE = 1001;
    public BooksFragment() {}

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {

        View view = inflater.inflate(R.layout.books_fragment, container, false);

        RecyclerView recyclerView = view.findViewById(R.id.bookRecyclerView);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        bookAdapter = new BookAdapter(requireContext(), book -> {
            TextBookFragment fragment = TextBookFragment.newInstance(Uri.parse(book.getFilePath()));
            requireActivity().getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.main_container, fragment) // замени на ID твоего контейнера
                    .addToBackStack(null)
                    .commit();
        });


        recyclerView.setAdapter(bookAdapter);

        ImageView addButton = view.findViewById(R.id.addBookButton);
        addButton.setOnClickListener(v -> {
            Log.d(TAG, "Нажата кнопка добавления книги");
            openFilePicker();
        });

        registerFilePicker();

        return view;
    }

    private void openFilePicker() {
        Log.d(TAG, "Открытие выбора файла");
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
                            Log.d(TAG, "Выбран файл: " + name);
                            if (name.endsWith(".djvu")) {
                                uploadAndConvertDjvu(uri);
                            } else if (name.endsWith(".pdf")) {
                                bookAdapter.addBook(new Book(name, uri.toString()));
                            } else {
                                Log.d(TAG, "Неподдерживаемый формат");
                            }
                        }
                    }
                }
        );
    }

    private void uploadAndConvertDjvu(Uri uri) {
        try {
            File file = createTempFileFromUri(uri);

            RequestBody requestFile = RequestBody.create(MediaType.parse("application/octet-stream"), file);
            MultipartBody.Part body = MultipartBody.Part.createFormData("file", file.getName(), requestFile);

            // ✅ Увеличенные таймауты
            OkHttpClient client = new OkHttpClient.Builder()
                    .connectTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                    .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                    .writeTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                    .build();

            Retrofit retrofit = new Retrofit.Builder()
                    .baseUrl("http://192.168.0.92:5184/") // обнови IP, если нужно
                    .client(client) // ← вот сюда передаётся кастомный клиент
                    .addConverterFactory(ScalarsConverterFactory.create())
                    .build();

            ConvertApi api = retrofit.create(ConvertApi.class);

            api.convertDjvuToPdf(body).enqueue(new Callback<ResponseBody>() {
                @Override
                public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                    if (response.isSuccessful() && response.body() != null) {
                        try {
                            File pdfFile = new File(requireContext().getCacheDir(), "converted.pdf");
                            FileOutputStream fos = new FileOutputStream(pdfFile);
                            InputStream inputStream = response.body().byteStream();
                            byte[] buffer = new byte[8192];
                            int bytesRead;
                            while ((bytesRead = inputStream.read(buffer)) != -1) {
                                fos.write(buffer, 0, bytesRead);
                            }
                            inputStream.close();
                            fos.close();

                            Uri pdfUri = FileProvider.getUriForFile(
                                    requireContext(),
                                    requireContext().getPackageName() + ".provider",
                                    pdfFile
                            );

                            // ✅ вместо фрагмента запускаем PdfReaderActivity
                            Intent intent = new Intent(requireContext(), PdfReaderActivity.class);
                            intent.putExtra("pdf_uri", pdfUri.toString());
                            intent.putExtra("pdf_title", file.getName());
                            startActivity(intent);

                        } catch (IOException e) {
                            e.printStackTrace();
                            Log.e(TAG, "Ошибка сохранения PDF", e);
                        }
                    } else {
                        Log.e(TAG, "Код ответа сервера: " + response.code());
                    }
                }


                @Override
                public void onFailure(Call<ResponseBody> call, Throwable t) {
                    Log.e(TAG, "Ошибка запроса", t);
                }
            });

        } catch (IOException e) {
            Log.e(TAG, "Ошибка создания файла", e);
        }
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


    private String getFileName(Uri uri) {
        String name = "Неизвестно";
        Cursor cursor = requireContext().getContentResolver().query(uri, null, null, null, null);
        if (cursor != null) {
            Log.d(TAG, "Чтение имени файла через ContentResolver");
            int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
            if (cursor.moveToFirst() && nameIndex >= 0) {
                name = cursor.getString(nameIndex);
            }
            cursor.close();
        } else {
            Log.d(TAG, "Cursor == null при получении имени файла");
        }
        return name;
    }
}


