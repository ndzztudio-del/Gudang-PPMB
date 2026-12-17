package com.gudang.inventaris;

/** Satu barang yang diambil untuk sebuah event. */
public class EventLine {
    public final long id;
    public final long eventId;
    public final String eventName;
    public final long eventDate;
    public final long itemId;
    public final String itemName;
    public final String unit;
    public final long qty;
    public final long returned;

    public EventLine(long id, long eventId, String eventName, long eventDate, long itemId,
                     String itemName, String unit, long qty, long returned) {
        this.id = id;
        this.eventId = eventId;
        this.eventName = eventName;
        this.eventDate = eventDate;
        this.itemId = itemId;
        this.itemName = itemName;
        this.unit = unit;
        this.qty = qty;
        this.returned = returned;
    }

    public long outstanding() {
        return qty - returned;
    }
}
