package com.example.bookreader.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.bookreader.model.Book;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;

public class BookmarkStore {

    private static final String PREFS = "reader_prefs";
    private static final String KEY_BOOKMARKS = "bookmarks_list";

    private static JSONObject bookToJson(Book b) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("filePath", b.getFilePath());            // ключ-идентификатор
        o.put("title", b.getTitle());
        o.put("currentPage", b.getCurrentPage());
        o.put("totalPages", b.getTotalPages());
        return o;
    }
    // BookmarkStore.java
    public static void upsertProgress(Context ctx, Book b) {
        JSONArray arr = readArray(ctx);
        boolean found = false;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && b.getFilePath().equals(o.optString("filePath"))) {
                o.remove("title"); o.remove("currentPage"); o.remove("totalPages");
                try {
                    o.put("title", b.getTitle());
                    o.put("currentPage", b.getCurrentPage());
                    o.put("totalPages", b.getTotalPages());
                } catch (JSONException ignored) {}
                found = true;
                break;
            }
        }
        if (found) writeArray(ctx, arr);  // сохранить только если закладка есть
    }

    private static Book jsonToBook(JSONObject o) {
        String title = o.optString("title", "");
        String filePath = o.optString("filePath", "");
        Book b = new Book(title, filePath);
        b.setCurrentPage(o.optInt("currentPage", 0));
        b.setTotalPages(o.optInt("totalPages", 0));
        return b;
    }

    private static JSONArray readArray(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_BOOKMARKS, "[]");
        try { return new JSONArray(raw); } catch (JSONException e) { return new JSONArray(); }
    }

    private static void writeArray(Context ctx, JSONArray arr) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_BOOKMARKS, arr.toString()).apply();
    }

    public static boolean isBookmarked(Context ctx, String filePath) {
        JSONArray arr = readArray(ctx);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && filePath.equals(o.optString("filePath"))) return true;
        }
        return false;
    }

    public static void add(Context ctx, Book b) {
        if (isBookmarked(ctx, b.getFilePath())) return;
        JSONArray arr = readArray(ctx);
        try { arr.put(bookToJson(b)); } catch (JSONException ignored) {}
        writeArray(ctx, arr);
    }

    public static void remove(Context ctx, String filePath) {
        JSONArray arr = readArray(ctx);
        JSONArray out = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && !filePath.equals(o.optString("filePath"))) out.put(o);
        }
        writeArray(ctx, out);
    }

    public static ArrayList<Book> getAll(Context ctx) {
        JSONArray arr = readArray(ctx);
        ArrayList<Book> list = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) list.add(jsonToBook(o));
        }
        return list;
    }
}
