package com.example.mediacatalog.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * Lưu phim đang xem dở (Continue Watching)
 * - Giới hạn 20 bản ghi
 * - Tự xóa sau 30 ngày không xem
 */
public class ContinueWatchingHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "continue_watching.db";
    private static final int DB_VERSION = 1;
    private static final String TABLE = "continue_watching";
    private static final String COL_ID = "id";
    private static final String COL_TITLE = "title";
    private static final String COL_LINK = "link";
    private static final String COL_EPISODE = "episode";
    private static final String COL_TIME = "last_watched";
    private static final int MAX_RECORDS = 20;
    private static final long MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000; // 30 ngày

    public ContinueWatchingHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " (" +
                COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COL_TITLE + " TEXT, " +
                COL_LINK + " TEXT UNIQUE, " +
                COL_EPISODE + " TEXT, " +
                COL_TIME + " INTEGER)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE);
        onCreate(db);
    }

    /**
     * Lưu/cập nhật phim đang xem
     * @param title Tên phim
     * @param link URL phim
     * @param episode Tập (có thể null)
     */
    public void save(String title, String link, String episode) {
        if (link == null || link.isEmpty()) return;

        SQLiteDatabase db = getWritableDatabase();

        // Xóa bản ghi cũ cùng link hoặc cùng tên phim để chuyển tập chỉ cập nhật 1 mục
        db.delete(TABLE, COL_LINK + "=?", new String[]{link});
        if (title != null && !title.trim().isEmpty() && !title.equals(link)) {
            db.delete(TABLE, COL_TITLE + "=?", new String[]{title.trim()});
        }

        ContentValues values = new ContentValues();
        values.put(COL_TITLE, title != null && !title.trim().isEmpty() ? title.trim() : link);
        values.put(COL_LINK, link);
        values.put(COL_EPISODE, episode != null ? episode : "");
        values.put(COL_TIME, System.currentTimeMillis());

        db.insert(TABLE, null, values);

        // Giới hạn 20 bản ghi
        db.execSQL("DELETE FROM " + TABLE + " WHERE " + COL_ID + " NOT IN " +
                "(SELECT " + COL_ID + " FROM " + TABLE +
                " ORDER BY " + COL_TIME + " DESC LIMIT " + MAX_RECORDS + ")");

        // Xóa bản ghi > 30 ngày
        long cutoff = System.currentTimeMillis() - MAX_AGE_MS;
        db.delete(TABLE, COL_TIME + " < ?", new String[]{String.valueOf(cutoff)});
    }

    /** Lấy danh sách đang xem dở, mới nhất trước */
    public List<Item> getAll() {
        List<Item> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();

        // Xóa bản ghi > 30 ngày trước khi query
        long cutoff = System.currentTimeMillis() - MAX_AGE_MS;
        db.delete(TABLE, COL_TIME + " < ?", new String[]{String.valueOf(cutoff)});

        Cursor c = db.query(TABLE, null, null, null, null, null,
                COL_TIME + " DESC");
        if (c.moveToFirst()) {
            do {
                list.add(new Item(
                        c.getInt(c.getColumnIndexOrThrow(COL_ID)),
                        c.getString(c.getColumnIndexOrThrow(COL_TITLE)),
                        c.getString(c.getColumnIndexOrThrow(COL_LINK)),
                        c.getString(c.getColumnIndexOrThrow(COL_EPISODE)),
                        c.getLong(c.getColumnIndexOrThrow(COL_TIME))
                ));
            } while (c.moveToNext());
        }
        c.close();
        return list;
    }

    public void delete(int id) {
        getWritableDatabase().delete(TABLE, COL_ID + "=?",
                new String[]{String.valueOf(id)});
    }

    public void clearAll() {
        getWritableDatabase().delete(TABLE, null, null);
    }

    public static class Item {
        public int id;
        public String title;
        public String link;
        public String episode;
        public long lastWatched;

        public Item(int id, String title, String link, String episode, long lastWatched) {
            this.id = id;
            this.title = title;
            this.link = link;
            this.episode = episode;
            this.lastWatched = lastWatched;
        }
    }
}