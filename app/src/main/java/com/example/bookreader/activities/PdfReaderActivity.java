package com.example.bookreader.activities;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

import androidx.appcompat.app.AppCompatActivity;

import com.example.bookreader.R;
import com.example.bookreader.model.Book;
import com.github.barteksc.pdfviewer.PDFView;
import com.github.barteksc.pdfviewer.listener.OnPageChangeListener;

public class PdfReaderActivity extends AppCompatActivity {

    private static final String TAG = "PdfReaderActivity";

    private Book currentBook;
    private PDFView pdfView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.book_fragment);

        pdfView = findViewById(R.id.pdfView);

        currentBook = (Book) getIntent().getSerializableExtra("book_object");
        if (currentBook == null) {
            Log.e(TAG, "Book object is missing");
            finish();
            return;
        }

        Uri uri = Uri.parse(currentBook.getFilePath());

        pdfView.fromUri(uri)
                .defaultPage(currentBook.getCurrentPage())
                .spacing(10)
                .enableSwipe(true)
                .swipeHorizontal(false)
                .pageSnap(true)
                .pageFling(true)
                .fitEachPage(true)
                .onPageChange(new OnPageChangeListener() {
                    @Override
                    public void onPageChanged(int page, int pageCount) {
                        currentBook.setCurrentPage(page);
                        currentBook.setTotalPages(pageCount);
                    }
                })
                .load();

        findViewById(R.id.btnClose).setOnClickListener(v -> returnResultAndFinish());
    }

    @Override
    public void onBackPressed() {
        returnResultAndFinish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        returnResultAndFinish();
    }

    private void returnResultAndFinish() {
        Intent resultIntent = new Intent();
        resultIntent.putExtra("updated_book", currentBook);
        setResult(RESULT_OK, resultIntent);
        finish();
    }
}
