package com.gudang.inventaris;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Penyimpanan data di SQLite lokal.
 * Tabel: items (stok), events, event_items (barang yang diambil per event),
 * restocks, restock_items (barang masuk), stock_log (riwayat).
 */
public class DbHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "inventaris.db";
    private static final int DB_VERSION = 3;

    public DbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE items ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "name TEXT NOT NULL, "
                + "qty INTEGER NOT NULL DEFAULT 0, "
                + "unit TEXT NOT NULL DEFAULT 'pcs', "
                + "updated_at INTEGER NOT NULL)");
        createV2Tables(db);
        createV3Tables(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Data stok versi 1.0 tetap aman; hanya menambah tabel baru.
        if (oldVersion < 2) createV2Tables(db);
        if (oldVersion < 3) createV3Tables(db);
    }

    private static void createV3Tables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE restocks ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "restock_date INTEGER NOT NULL, "
                + "note TEXT NOT NULL DEFAULT '', "
                + "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE restock_items ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "restock_id INTEGER NOT NULL, "
                + "item_id INTEGER NOT NULL, "
                + "item_name TEXT NOT NULL, "
                + "unit TEXT NOT NULL, "
                + "qty INTEGER NOT NULL, "
                + "new_item INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX idx_restock_items_restock ON restock_items(restock_id)");
    }

    private static void createV2Tables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE events ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "name TEXT NOT NULL, "
                + "event_date INTEGER NOT NULL, "
                + "note TEXT NOT NULL DEFAULT '', "
                + "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE event_items ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "event_id INTEGER NOT NULL, "
                + "item_id INTEGER NOT NULL, "
                + "item_name TEXT NOT NULL, "
                + "unit TEXT NOT NULL, "
                + "qty INTEGER NOT NULL, "
                + "returned INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX idx_event_items_event ON event_items(event_id)");
        db.execSQL("CREATE TABLE stock_log ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "created_at INTEGER NOT NULL, "
                + "item_id INTEGER NOT NULL, "
                + "item_name TEXT NOT NULL, "
                + "delta INTEGER NOT NULL, "
                + "stock_after INTEGER NOT NULL, "
                + "note TEXT NOT NULL DEFAULT '')");
    }

    // ================================================================ STOK

    public List<Item> getAll(String filter) {
        List<Item> out = new ArrayList<>();
        String sel = null;
        String[] args = null;
        if (filter != null && !filter.trim().isEmpty()) {
            sel = "name LIKE ?";
            args = new String[]{"%" + filter.trim() + "%"};
        }
        try (Cursor c = getReadableDatabase().query("items", null, sel, args, null, null,
                "name COLLATE NOCASE ASC")) {
            while (c.moveToNext()) out.add(itemFrom(c));
        }
        return out;
    }

    public Item getItem(long id) {
        return getItem(getReadableDatabase(), id);
    }

    private static Item getItem(SQLiteDatabase db, long id) {
        try (Cursor c = db.query("items", null, "id = ?", new String[]{String.valueOf(id)},
                null, null, null, "1")) {
            return c.moveToFirst() ? itemFrom(c) : null;
        }
    }

    public Item findByName(String name) {
        return findByName(getReadableDatabase(), name);
    }

    private static Item findByName(SQLiteDatabase db, String name) {
        try (Cursor c = db.query("items", null, "name = ? COLLATE NOCASE",
                new String[]{name.trim()}, null, null, null, "1")) {
            return c.moveToFirst() ? itemFrom(c) : null;
        }
    }

    public void insert(String name, long qty, String unit) {
        SQLiteDatabase w = getWritableDatabase();
        w.beginTransaction();
        try {
            long id = insertItem(w, name, qty, unit);
            log(w, id, name, qty, qty, "Barang baru ditambahkan");
            w.setTransactionSuccessful();
        } finally {
            w.endTransaction();
        }
    }

    private static long insertItem(SQLiteDatabase w, String name, long qty, String unit) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("qty", qty);
        v.put("unit", unit);
        v.put("updated_at", System.currentTimeMillis());
        return w.insert("items", null, v);
    }

    public void update(long id, String name, long qty, String unit) {
        SQLiteDatabase w = getWritableDatabase();
        w.beginTransaction();
        try {
            Item old = getItem(w, id);
            if (old == null) return;
            ContentValues v = new ContentValues();
            v.put("name", name);
            v.put("qty", qty);
            v.put("unit", unit);
            v.put("updated_at", System.currentTimeMillis());
            w.update("items", v, "id = ?", new String[]{String.valueOf(id)});
            if (qty != old.qty) log(w, id, name, qty - old.qty, qty, "Jumlah diubah manual");
            w.setTransactionSuccessful();
        } finally {
            w.endTransaction();
        }
    }

    /** Menambah/mengurangi stok (tidak bisa di bawah 0) dan mencatat ke riwayat. */
    public void addQty(long id, long delta, String note) {
        SQLiteDatabase w = getWritableDatabase();
        w.beginTransaction();
        try {
            addQty(w, id, delta, note);
            w.setTransactionSuccessful();
        } finally {
            w.endTransaction();
        }
    }

    private static void addQty(SQLiteDatabase w, long id, long delta, String note) {
        Item it = getItem(w, id);
        if (it == null) return;
        long after = Math.max(0, it.qty + delta);
        if (after == it.qty) return;
        ContentValues v = new ContentValues();
        v.put("qty", after);
        v.put("updated_at", System.currentTimeMillis());
        w.update("items", v, "id = ?", new String[]{String.valueOf(id)});
        log(w, id, it.name, after - it.qty, after, note);
    }

    public void delete(long id) {
        SQLiteDatabase w = getWritableDatabase();
        w.beginTransaction();
        try {
            Item it = getItem(w, id);
            if (it == null) return;
            w.delete("items", "id = ?", new String[]{String.valueOf(id)});
            log(w, id, it.name, -it.qty, 0, "Barang dihapus dari daftar");
            w.setTransactionSuccessful();
        } finally {
            w.endTransaction();
        }
    }

    /** @return {jumlah jenis barang, total stok} */
    public long[] summary() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*), COALESCE(SUM(qty), 0) FROM items", null)) {
            c.moveToFirst();
            return new long[]{c.getLong(0), c.getLong(1)};
        }
    }

    // =============================================================== EVENT

    public List<EventRec> getEvents() {
        List<EventRec> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT e.id, e.name, e.event_date, e.note, COUNT(ei.id), "
                        + "COALESCE(SUM(ei.qty), 0), COALESCE(SUM(ei.returned), 0) "
                        + "FROM events e LEFT JOIN event_items ei ON ei.event_id = e.id "
                        + "GROUP BY e.id ORDER BY e.event_date DESC, e.id DESC", null)) {
            while (c.moveToNext()) {
                out.add(new EventRec(c.getLong(0), c.getString(1), c.getLong(2), c.getString(3),
                        c.getInt(4), c.getLong(5), c.getLong(6)));
            }
        }
        return out;
    }

    /** @param eventId id event, atau -1 untuk semua event (dipakai saat ekspor). */
    public List<EventLine> getEventLines(long eventId) {
        List<EventLine> out = new ArrayList<>();
        String sql = "SELECT ei.id, ei.event_id, e.name, e.event_date, ei.item_id, ei.item_name, "
                + "ei.unit, ei.qty, ei.returned FROM event_items ei "
                + "JOIN events e ON e.id = ei.event_id";
        String[] args = null;
        if (eventId >= 0) {
            sql += " WHERE ei.event_id = ?";
            args = new String[]{String.valueOf(eventId)};
        }
        sql += " ORDER BY e.event_date DESC, e.id DESC, ei.item_name COLLATE NOCASE";
        try (Cursor c = getReadableDatabase().rawQuery(sql, args)) {
            while (c.moveToNext()) {
                out.add(new EventLine(c.getLong(0), c.getLong(1), c.getString(2), c.getLong(3),
                        c.getLong(4), c.getString(5), c.getString(6), c.getLong(7), c.getLong(8)));
            }
        }
        return out;
    }

    public long[] eventSummary() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT (SELECT COUNT(*) FROM events), "
                        + "COALESCE((SELECT SUM(qty - returned) FROM event_items), 0)", null)) {
            c.moveToFirst();
            return new long[]{c.getLong(0), c.getLong(1)};
        }
    }

    /**
     * Membuat event dan OTOMATIS mengurangi stok gudang untuk setiap barang yang diambil.
     *
     * @param take peta id barang → jumlah yang diambil
     * @return null jika berhasil, atau pesan kesalahan (tidak ada perubahan yang disimpan)
     */
    public String createEvent(String name, long date, String note, Map<Long, Long> take) {
        SQLiteDatabase w = getWritableDatabase();
        w.beginTransaction();
        try {
            // Periksa dulu semua stok cukup.
            for (Map.Entry<Long, Long> e : take.entrySet()) {
                Item it = getItem(w, e.getKey());
                if (it == null) return "Ada barang yang sudah dihapus. Muat ulang daftar.";
                if (e.getValue() > it.qty) {
                    return "Stok \"" + it.name + "\" tidak cukup (tersisa " + it.qty + " " + it.unit + ").";
                }
            }
            ContentValues ev = new ContentValues();
            ev.put("name", name);
            ev.put("event_date", date);
            ev.put("note", note);
            ev.put("created_at", System.currentTimeMillis());
            long eventId = w.insert("events", null, ev);

            for (Map.Entry<Long, Long> e : take.entrySet()) {
                long qty = e.getValue();
                if (qty <= 0) continue;
                Item it = getItem(w, e.getKey());
                ContentValues line = new ContentValues();
                line.put("event_id", eventId);
                line.put("item_id", it.id);
                line.put("item_name", it.name);
                line.put("unit", it.unit);
                line.put("qty", qty);
                line.put("returned", 0L);
                w.insert("event_items", null, line);
                addQty(w, it.id, -qty, "Diambil untuk event: " + name);
            }
            w.setTransactionSuccessful();
            return null;
        } finally {
            w.endTransaction();
        }
    }

    /**
     * Mengembalikan barang dari event ke gudang (stok bertambah otomatis).
     *
     * @param back peta id baris event_items → jumlah yang dikembalikan
     * @return total unit yang dikembalikan
     */
    public long returnItems(long eventId, Map<Long, Long> back) {
        SQLiteDatabase w = getWritableDatabase();
        w.beginTransaction();
        try {
            long total = returnItems(w, eventId, back);
            w.setTransactionSuccessful();
            return total;
        } finally {
            w.endTransaction();
        }
    }

    private long returnItems(SQLiteDatabase w, long eventId, Map<Long, Long> back) {
        long total = 0;
        String eventName = eventName(w, eventId);
        for (EventLine l : getEventLines(eventId)) {
            Long want = back.get(l.id);
            if (want == null) continue;
            long r = Math.min(want, l.outstanding());
            if (r <= 0) continue;

            ContentValues v = new ContentValues();
            v.put("returned", l.returned + r);
            w.update("event_items", v, "id = ?", new String[]{String.valueOf(l.id)});

            String note = "Dikembalikan dari event: " + eventName;
            Item it = getItem(w, l.itemId);
            if (it == null) it = findByName(w, l.itemName);
            if (it != null) {
                addQty(w, it.id, r, note);
            } else {
                // Barang sudah dihapus dari daftar: buat lagi.
                long newId = insertItem(w, l.itemName, r, l.unit);
                log(w, newId, l.itemName, r, r, note + " (barang dibuat ulang)");
            }
            total += r;
        }
        return total;
    }

    /** Menghapus event. Jika returnRemaining, sisa barang yang belum kembali dimasukkan lagi ke stok. */
    public void deleteEvent(long eventId, boolean returnRemaining) {
        SQLiteDatabase w = getWritableDatabase();
        w.beginTransaction();
        try {
            if (returnRemaining) {
                Map<Long, Long> all = new java.util.HashMap<>();
                for (EventLine l : getEventLines(eventId)) all.put(l.id, l.outstanding());
                returnItems(w, eventId, all);
            }
            w.delete("event_items", "event_id = ?", new String[]{String.valueOf(eventId)});
            w.delete("events", "id = ?", new String[]{String.valueOf(eventId)});
            w.setTransactionSuccessful();
        } finally {
            w.endTransaction();
        }
    }

    private static String eventName(SQLiteDatabase db, long eventId) {
        try (Cursor c = db.rawQuery("SELECT name FROM events WHERE id = ?",
                new String[]{String.valueOf(eventId)})) {
            return c.moveToFirst() ? c.getString(0) : "?";
        }
    }

    // ============================================================= RESTOCK

    /** Barang baru yang dibuat langsung saat restock. */
    public static final class NewItem {
        public final String name;
        public final String unit;
        public final long qty;

        public NewItem(String name, String unit, long qty) {
            this.name = name;
            this.unit = unit;
            this.qty = qty;
        }
    }

    /**
     * Restock: menambah stok banyak barang sekaligus dalam satu transaksi.
     *
     * @param add      peta id barang → jumlah yang masuk
     * @param newItems barang baru yang langsung dibuat dengan jumlahnya
     * @return total unit yang masuk
     */
    public long createRestock(long date, String note, Map<Long, Long> add, List<NewItem> newItems) {
        SQLiteDatabase w = getWritableDatabase();
        w.beginTransaction();
        try {
            ContentValues r = new ContentValues();
            r.put("restock_date", date);
            r.put("note", note);
            r.put("created_at", System.currentTimeMillis());
            long restockId = w.insert("restocks", null, r);
            String logNote = "Restock" + (note.isEmpty() ? "" : ": " + note);
            long total = 0;

            for (Map.Entry<Long, Long> e : add.entrySet()) {
                long qty = e.getValue();
                if (qty <= 0) continue;
                Item it = getItem(w, e.getKey());
                if (it == null) continue;
                addQty(w, it.id, qty, logNote);
                restockLine(w, restockId, it.id, it.name, it.unit, qty, false);
                total += qty;
            }
            for (NewItem n : newItems) {
                if (n.qty < 0) continue;
                Item same = findByName(w, n.name);
                if (same != null) {
                    // Nama ternyata sudah ada: tambahkan ke barang tersebut.
                    addQty(w, same.id, n.qty, logNote);
                    restockLine(w, restockId, same.id, same.name, same.unit, n.qty, false);
                } else {
                    long id = insertItem(w, n.name, n.qty, n.unit);
                    log(w, id, n.name, n.qty, n.qty, logNote + " (barang baru)");
                    restockLine(w, restockId, id, n.name, n.unit, n.qty, true);
                }
                total += n.qty;
            }
            w.setTransactionSuccessful();
            return total;
        } finally {
            w.endTransaction();
        }
    }

    private static void restockLine(SQLiteDatabase w, long restockId, long itemId, String name,
                                    String unit, long qty, boolean isNew) {
        ContentValues v = new ContentValues();
        v.put("restock_id", restockId);
        v.put("item_id", itemId);
        v.put("item_name", name);
        v.put("unit", unit);
        v.put("qty", qty);
        v.put("new_item", isNew ? 1 : 0);
        w.insert("restock_items", null, v);
    }

    public List<RestockLine> getRestockLines() {
        List<RestockLine> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT r.id, r.restock_date, r.note, ri.item_name, ri.unit, ri.qty, ri.new_item "
                        + "FROM restock_items ri JOIN restocks r ON r.id = ri.restock_id "
                        + "ORDER BY r.restock_date DESC, r.id DESC, ri.item_name COLLATE NOCASE", null)) {
            while (c.moveToNext()) {
                out.add(new RestockLine(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3),
                        c.getString(4), c.getLong(5), c.getInt(6) == 1));
            }
        }
        return out;
    }

    // ============================================================= RIWAYAT

    /** @param limit jumlah maksimum, atau 0 untuk semua */
    public List<LogEntry> getLogs(int limit) {
        List<LogEntry> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("stock_log", null, null, null, null, null,
                "created_at DESC, id DESC", limit > 0 ? String.valueOf(limit) : null)) {
            while (c.moveToNext()) {
                out.add(new LogEntry(
                        c.getLong(c.getColumnIndexOrThrow("id")),
                        c.getLong(c.getColumnIndexOrThrow("created_at")),
                        c.getString(c.getColumnIndexOrThrow("item_name")),
                        c.getLong(c.getColumnIndexOrThrow("delta")),
                        c.getLong(c.getColumnIndexOrThrow("stock_after")),
                        c.getString(c.getColumnIndexOrThrow("note"))));
            }
        }
        return out;
    }

    public long logCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM stock_log", null)) {
            c.moveToFirst();
            return c.getLong(0);
        }
    }

    private static void log(SQLiteDatabase w, long itemId, String name, long delta, long after, String note) {
        ContentValues v = new ContentValues();
        v.put("created_at", System.currentTimeMillis());
        v.put("item_id", itemId);
        v.put("item_name", name);
        v.put("delta", delta);
        v.put("stock_after", after);
        v.put("note", note);
        w.insert("stock_log", null, v);
    }

    private static Item itemFrom(Cursor c) {
        return new Item(
                c.getLong(c.getColumnIndexOrThrow("id")),
                c.getString(c.getColumnIndexOrThrow("name")),
                c.getLong(c.getColumnIndexOrThrow("qty")),
                c.getString(c.getColumnIndexOrThrow("unit")),
                c.getLong(c.getColumnIndexOrThrow("updated_at")));
    }
}
