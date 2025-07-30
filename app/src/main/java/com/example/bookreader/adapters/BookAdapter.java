package com.example.bookreader.adapters;

import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bookreader.R;
import com.example.bookreader.model.Book;

import java.util.ArrayList;
import java.util.List;

public class BookAdapter extends RecyclerView.Adapter<BookAdapter.BookViewHolder> {

    private final Context context;
    private final OnBookClickListener listener;
    private final List<Book> books = new ArrayList<>();

    public interface OnBookClickListener {
        void onBookClick(Book book);
        void onBookDelete(Book book);
    }

    public BookAdapter(Context context, OnBookClickListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void addBook(Book book) {
        books.add(book);
        notifyItemInserted(books.size() - 1);
    }

    public void removeBook(Book book) {
        int idx = books.indexOf(book);
        if (idx >= 0) {
            books.remove(idx);
            notifyItemRemoved(idx);
        }
    }

    public void clearBooks() {
        books.clear();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public BookViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_book, parent, false);
        return new BookViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull BookViewHolder holder, int position) {
        Book book = books.get(position);
        holder.title.setText(book.getTitle());

        boolean isPending = TextUtils.isEmpty(book.getFilePath()); // ← заглушка во время конвертации

        if (isPending) {
            // Серый, некликабельный элемент
            holder.title.setTextColor(Color.GRAY);
            holder.chapterText.setText("Конвертация…");
            holder.progressBar.setIndeterminate(true);
            holder.progressText.setText("");
            holder.itemView.setEnabled(false);
            holder.itemView.setOnClickListener(null);
        } else {
            // Нормальная книга
            holder.title.setTextColor(Color.WHITE);
            holder.itemView.setEnabled(true);

            int percent = book.getProgressPercent();
            holder.progressBar.setIndeterminate(false);
            holder.progressBar.setProgress(percent);
            holder.progressText.setText(percent + "%");
            holder.chapterText.setText("Страница " + (book.getCurrentPage() + 1));

            holder.itemView.setOnClickListener(v -> {
                if (listener != null) listener.onBookClick(book);
            });
        }

        // Корзина всегда активна (можно удалить и заглушку)
        holder.deleteIcon.setClickable(true);
        holder.deleteIcon.setOnClickListener(v -> {
            if (listener != null) listener.onBookDelete(book);
        });
    }

    @Override
    public int getItemCount() {
        return books.size();
    }

    static class BookViewHolder extends RecyclerView.ViewHolder {
        TextView title, chapterText, progressText;
        ProgressBar progressBar;
        ImageView deleteIcon;

        BookViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.bookTitle);
            chapterText = itemView.findViewById(R.id.bookChapter);
            progressBar = itemView.findViewById(R.id.bookProgress);
            progressText = itemView.findViewById(R.id.bookPercentage);
            deleteIcon = itemView.findViewById(R.id.deleteBookIcon);
        }
    }
}
