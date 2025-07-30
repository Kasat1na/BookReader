package com.example.bookreader.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bookreader.R;
import com.example.bookreader.data.BookmarkStore;
import com.example.bookreader.model.Book;

import java.util.ArrayList;

public class BookmarksAdapter extends RecyclerView.Adapter<BookmarksAdapter.VH> {

    public interface OnClick { void onOpen(Book b); }

    private final Context ctx;
    private final ArrayList<Book> data;
    private final OnClick onClick;

    // поменяй на имя твоего item layout, где есть @id/deleteBookIcon
    private static final int ITEM_LAYOUT_RES = R.layout.item_book;

    public BookmarksAdapter(Context ctx, ArrayList<Book> data, OnClick onClick) {
        this.ctx = ctx.getApplicationContext();
        this.data = data;
        this.onClick = onClick;
        setHasStableIds(true);
    }

    @Override public long getItemId(int position) {
        String fp = data.get(position).getFilePath();
        return fp == null ? position : fp.hashCode();
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(ITEM_LAYOUT_RES, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int i) {
        Book b = data.get(i);

        h.title.setText(b.getTitle());
        h.chapter.setText("Стр. " + (b.getCurrentPage() + 1) + " из " + b.getTotalPages());
        h.progress.setProgress(b.getProgressPercent());
        h.percent.setText(String.valueOf(b.getProgressPercent()));
        h.cover.setImageResource(R.drawable.book1); // плейсхолдер обложки

        h.itemView.setOnClickListener(v -> { if (onClick != null) onClick.onOpen(b); });

        // МГНОВЕННОЕ удаление без вопросов
        h.delete.setOnClickListener(v -> {
            int pos = h.getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;

            Book toRemove = data.get(pos);

            // 1) удалить из постоянного хранилища (навсегда)
            BookmarkStore.remove(ctx, toRemove.getFilePath());

            // 2) удалить из списка и обновить UI
            data.remove(pos);
            notifyItemRemoved(pos);
            notifyItemRangeChanged(pos, getItemCount() - pos);
        });
    }

    @Override public int getItemCount() { return data.size(); }

    static class VH extends RecyclerView.ViewHolder {
        final ImageView cover, delete;
        final TextView title, chapter, percent;
        final ProgressBar progress;
        VH(@NonNull View v) {
            super(v);
            cover   = v.findViewById(R.id.bookCover);
            delete  = v.findViewById(R.id.deleteBookIcon);
            title   = v.findViewById(R.id.bookTitle);
            chapter = v.findViewById(R.id.bookChapter);
            progress= v.findViewById(R.id.bookProgress);
            percent = v.findViewById(R.id.bookPercentage);
        }
    }
}
