package com.example.bookreader.activities;

import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

import androidx.appcompat.app.AppCompatActivity;

import com.example.bookreader.R;
import com.github.barteksc.pdfviewer.PDFView;

public class PdfReaderActivity extends AppCompatActivity {

    private static final String TAG = "PdfReaderActivity";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.book_fragment);

        PDFView pdfView = findViewById(R.id.pdfView);

        String uriString = getIntent().getStringExtra("pdf_uri");
        String fileName = getIntent().getStringExtra("pdf_title");

        if (uriString == null) {
            Log.e(TAG, "PDF URI is missing");
            finish();
            return;
        }

        Uri uri = Uri.parse(uriString);
        Log.d(TAG, "Opening PDF: " + uri);

        pdfView.fromUri(uri)
                .defaultPage(0)
                .spacing(10)
                .enableSwipe(true)
                .swipeHorizontal(false)
                .pageSnap(true)
                .pageFling(true)
                .fitEachPage(true)
                .load();

        findViewById(R.id.btnClose).setOnClickListener(v -> finish());
    }
}
