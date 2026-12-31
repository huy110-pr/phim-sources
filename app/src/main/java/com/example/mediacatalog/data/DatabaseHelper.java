package com.example.mediacatalog.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

public class DatabaseHelper extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "bookmarks.db";
    private static final int DATABASE_VERSION = 2;
    private static final String TABLE_NAME = "bookmarks";
    private static final String COLUMN_ID = "id";
    private static final String COLUMN_TITLE = "title";
    private static final String COLUMN_LINK = "link";
    private static final String COLUMN_TIMESTAMP = "timestamp";

    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String createTable = "CREATE TABLE " + TABLE_NAME + " (" +
                COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COLUMN_TITLE + " TEXT, " +
                COLUMN_LINK + " TEXT UNIQUE, " +
                COLUMN_TIMESTAMP + " DATETIME DEFAULT CURRENT_TIMESTAMP)";
        db.execSQL(createTable);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            // Giữ nguyên bookmark cũ, chỉ xóa bản trùng link trước khi tạo unique index
            db.execSQL("DELETE FROM " + TABLE_NAME + " WHERE " + COLUMN_ID + " NOT IN (" +
                    "SELECT MIN(" + COLUMN_ID + ") FROM " + TABLE_NAME +
                    " GROUP BY " + COLUMN_LINK + ")");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_bookmarks_link ON " +
                    TABLE_NAME + "(" + COLUMN_LINK + ")");
        }
    }

    public boolean addBookmark(String title, String link) {
        if (link == null || link.trim().isEmpty()) return false;
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_TITLE, title != null && !title.trim().isEmpty() ? title.trim() : link.trim());
        values.put(COLUMN_LINK, link.trim());
        long result = db.insertWithOnConflict(TABLE_NAME, null, values, SQLiteDatabase.CONFLICT_IGNORE);
        return result != -1;
    }

    public boolean addBookmarkIfNotExists(String title, String link) {
        if (link == null || link.trim().isEmpty()) return false;
        if (isBookmarked(link.trim())) return false;
        return addBookmark(title != null && !title.trim().isEmpty() ? title.trim() : link.trim(),
                link.trim());
    }

    public List<BookmarkItem> getAllBookmarks() {
        List<BookmarkItem> bookmarks = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        try (Cursor cursor = db.query(TABLE_NAME, null, null, null, null, null,
                COLUMN_TIMESTAMP + " DESC")) {
            if (cursor.moveToFirst()) {
                do {
                    int id = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_ID));
                    String title = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_TITLE));
                    String link = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_LINK));
                    String timestamp = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_TIMESTAMP));
                    bookmarks.add(new BookmarkItem(id, title, link, timestamp));
                } while (cursor.moveToNext());
            }
        }
        return bookmarks;
    }

    public boolean deleteBookmark(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        int result = db.delete(TABLE_NAME, COLUMN_ID + "=?", new String[]{String.valueOf(id)});
        return result > 0;
    }

    public boolean isBookmarked(String link) {
        SQLiteDatabase db = this.getReadableDatabase();
        try (Cursor cursor = db.query(TABLE_NAME, new String[]{COLUMN_ID},
                COLUMN_LINK + "=?", new String[]{link}, null, null, null)) {
            return cursor.getCount() > 0;
        }
    }

    // Xóa bookmark theo link
    public boolean deleteBookmarkByLink(String link) {
        SQLiteDatabase db = this.getWritableDatabase();
        int result = db.delete(TABLE_NAME, COLUMN_LINK + "=?", new String[]{link});
        return result > 0;
    }

    public static class BookmarkItem {
        public int id;
        public String title;
        public String link;
        public String timestamp;

        public BookmarkItem(int id, String title, String link, String timestamp) {
            this.id = id;
            this.title = title;
            this.link = link;
            this.timestamp = timestamp;
        }
    }
}