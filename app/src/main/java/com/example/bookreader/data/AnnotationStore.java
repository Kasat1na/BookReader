package com.example.bookreader.data;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;

public class AnnotationStore {

    // Путь файла: /files/notes/<hash_книги>/<page>.png
    private static File dirForBook(Context ctx, String bookPath) {
        String safe = String.valueOf(bookPath.hashCode());
        File dir = new File(ctx.getFilesDir(), "notes/" + safe);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static File fileForPage(Context ctx, String bookPath, int pageIndex) {
        return new File(dirForBook(ctx, bookPath), pageIndex + ".png");
    }

    public static Bitmap load(Context ctx, String bookPath, int pageIndex) {
        File f = fileForPage(ctx, bookPath, pageIndex);
        if (f.exists()) return BitmapFactory.decodeFile(f.getAbsolutePath());
        return null;
    }

    public static void save(Context ctx, String bookPath, int pageIndex, Bitmap bmp) {
        if (bmp == null) return;
        try (FileOutputStream fos = new FileOutputStream(fileForPage(ctx, bookPath, pageIndex))) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        } catch (Exception ignored) {}
    }

    public static void delete(Context ctx, String bookPath) {
        File d = dirForBook(ctx, bookPath);
        if (d.exists()) {
            for (File f : d.listFiles()) { if (f != null) f.delete(); }
            d.delete();
        }
    }
}
