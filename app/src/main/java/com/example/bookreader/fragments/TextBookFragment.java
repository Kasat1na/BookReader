package com.example.bookreader.fragments;

import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.bookreader.R;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;

import java.io.InputStream;
import java.util.concurrent.Executors;

public class TextBookFragment extends Fragment {

    private TextView textView;

    public static TextBookFragment newInstance(Uri pdfUri) {
        TextBookFragment fragment = new TextBookFragment();
        Bundle args = new Bundle();
        args.putParcelable("pdf_uri", pdfUri);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_text_reader, container, false);

        textView = view.findViewById(R.id.pdfTextView);
        ImageView close = view.findViewById(R.id.btnClose);
        close.setOnClickListener(v -> requireActivity().onBackPressed());

        Uri uri = getArguments() != null ? getArguments().getParcelable("pdf_uri") : null;
        if (uri != null) {
            readPdfText(uri);
        }

        return view;
    }

    private void readPdfText(Uri uri) {
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                InputStream input = requireContext().getContentResolver().openInputStream(uri);
                PDDocument document = PDDocument.load(input);
                PDFTextStripper stripper = new PDFTextStripper();
                final String text = stripper.getText(document);
                document.close();

                requireActivity().runOnUiThread(() -> textView.setText(text));

            } catch (Exception e) {
                Log.e("PDF", "Ошибка чтения PDF", e);
                requireActivity().runOnUiThread(() -> textView.setText("Не удалось загрузить PDF"));
            }
        });
    }
}