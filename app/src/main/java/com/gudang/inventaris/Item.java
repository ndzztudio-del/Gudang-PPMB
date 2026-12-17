package com.gudang.inventaris;

/** Satu barang di gudang. */
public class Item {
    public final long id;
    public final String name;
    public final long qty;
    public final String unit;
    public final long updatedAt;

    public Item(long id, String name, long qty, String unit, long updatedAt) {
        this.id = id;
        this.name = name;
        this.qty = qty;
        this.unit = unit;
        this.updatedAt = updatedAt;
    }
}
