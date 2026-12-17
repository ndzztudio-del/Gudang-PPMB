package com.gudang.inventaris;

/** Ringkasan satu event (barang yang diambil dari gudang untuk sebuah acara/kegiatan). */
public class EventRec {
    public final long id;
    public final String name;
    public final long date;
    public final String note;
    public final int lineCount;
    public final long totalTaken;
    public final long totalReturned;

    public EventRec(long id, String name, long date, String note, int lineCount,
                    long totalTaken, long totalReturned) {
        this.id = id;
        this.name = name;
        this.date = date;
        this.note = note;
        this.lineCount = lineCount;
        this.totalTaken = totalTaken;
        this.totalReturned = totalReturned;
    }

    /** Jumlah unit yang belum kembali ke gudang. */
    public long outstanding() {
        return totalTaken - totalReturned;
    }
}
