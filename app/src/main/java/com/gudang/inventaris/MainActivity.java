package com.gudang.inventaris;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.OutputStream;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private static final int REQ_EXPORT = 1001;
    private static final int REQ_EVENT = 1002;
    private static final int REQ_RESTOCK = 1003;
    private static final int TAB_STOCK = 0, TAB_EVENT = 1, TAB_LOG = 2;
    private static final int LOG_LIMIT = 500;
    private static final String XLSX_MIME =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private DbHelper db;
    private final List<Item> items = new ArrayList<>();
    private final List<EventRec> events = new ArrayList<>();
    private final List<LogEntry> logs = new ArrayList<>();
    private BaseAdapter stockAdapter, eventAdapter, logAdapter;

    private int tab = TAB_STOCK;
    private TextView[] tabViews;
    private ListView listItems, listEvents, listLogs;
    private EditText editSearch;
    private TextView txtSummary, txtEmpty;
    private Button btnAdd, btnRestock;

    private final NumberFormat nf = Ui.num();
    private final SimpleDateFormat dateTimeFmt = Ui.date("dd MMM yyyy, HH:mm");
    private final SimpleDateFormat eventDateFmt = Ui.date("EEE, dd MMM yyyy");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        Ui.edgeToEdge(this, findViewById(R.id.root), findViewById(R.id.header),
                findViewById(R.id.bottomBar));

        db = new DbHelper(this);
        editSearch = findViewById(R.id.editSearch);
        txtSummary = findViewById(R.id.txtSummary);
        txtEmpty = findViewById(R.id.txtEmpty);
        btnAdd = findViewById(R.id.btnAdd);
        btnRestock = findViewById(R.id.btnRestock);
        listItems = findViewById(R.id.listItems);
        listEvents = findViewById(R.id.listEvents);
        listLogs = findViewById(R.id.listLogs);

        stockAdapter = new StockAdapter();
        eventAdapter = new EventAdapter();
        logAdapter = new LogAdapter();
        listItems.setAdapter(stockAdapter);
        listEvents.setAdapter(eventAdapter);
        listLogs.setAdapter(logAdapter);

        listItems.setOnItemClickListener((p, v, pos, id) -> showItemDialog(items.get(pos)));
        listItems.setOnItemLongClickListener((p, v, pos, id) -> {
            confirmDelete(items.get(pos));
            return true;
        });
        listEvents.setOnItemClickListener((p, v, pos, id) -> showEventDetail(events.get(pos)));
        listEvents.setOnItemLongClickListener((p, v, pos, id) -> {
            confirmDeleteEvent(events.get(pos));
            return true;
        });

        tabViews = new TextView[]{findViewById(R.id.tabStock), findViewById(R.id.tabEvent),
                findViewById(R.id.tabLog)};
        for (int i = 0; i < tabViews.length; i++) {
            final int t = i;
            tabViews[i].setOnClickListener(v -> setTab(t));
        }

        btnAdd.setOnClickListener(v -> {
            if (tab == TAB_EVENT) openNewEvent();
            else showItemDialog(null);
        });
        btnRestock.setOnClickListener(v -> openRestock());
        findViewById(R.id.btnExport).setOnClickListener(v -> startExport());
        editSearch.addTextChangedListener(new EventActivity.SimpleWatcher(this::refresh));

        if (savedInstanceState != null) tab = savedInstanceState.getInt("tab", TAB_STOCK);
        setTab(tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override
    protected void onDestroy() {
        db.close();
        super.onDestroy();
    }

    // ------------------------------------------------------------------- tab

    private void setTab(int t) {
        tab = t;
        for (int i = 0; i < tabViews.length; i++) {
            boolean sel = i == t;
            tabViews[i].setBackgroundResource(sel ? R.drawable.bg_tab_selected : 0);
            tabViews[i].setTextColor(getColor(sel ? R.color.primary : R.color.header_muted));
        }
        listItems.setVisibility(t == TAB_STOCK ? View.VISIBLE : View.GONE);
        listEvents.setVisibility(t == TAB_EVENT ? View.VISIBLE : View.GONE);
        listLogs.setVisibility(t == TAB_LOG ? View.VISIBLE : View.GONE);
        editSearch.setVisibility(t == TAB_STOCK ? View.VISIBLE : View.GONE);

        btnRestock.setVisibility(t == TAB_STOCK ? View.VISIBLE : View.GONE);
        if (t == TAB_LOG) {
            btnAdd.setVisibility(View.GONE);
        } else {
            btnAdd.setVisibility(View.VISIBLE);
            btnAdd.setText(t == TAB_EVENT ? "+ Event Baru" : "+ Barang");
        }
        refresh();
    }

    private void refresh() {
        String q = editSearch.getText().toString();
        items.clear();
        items.addAll(db.getAll(q));
        events.clear();
        events.addAll(db.getEvents());
        logs.clear();
        logs.addAll(db.getLogs(LOG_LIMIT));
        stockAdapter.notifyDataSetChanged();
        eventAdapter.notifyDataSetChanged();
        logAdapter.notifyDataSetChanged();

        String empty = null;
        if (tab == TAB_STOCK) {
            long[] s = db.summary();
            txtSummary.setText(nf.format(s[0]) + " jenis barang  •  total stok " + nf.format(s[1]));
            if (items.isEmpty()) {
                empty = s[0] == 0
                        ? "Belum ada barang.\nKetuk \"+ Barang\" untuk menambah satu per satu, "
                        + "atau \"Restock\" untuk memasukkan banyak barang sekaligus."
                        : "Tidak ada barang yang cocok dengan \"" + q.trim() + "\".";
            }
        } else if (tab == TAB_EVENT) {
            long[] s = db.eventSummary();
            txtSummary.setText(nf.format(s[0]) + " event  •  " + nf.format(s[1])
                    + " unit belum kembali / terpakai");
            if (events.isEmpty()) {
                empty = "Belum ada event.\nKetuk \"+ Event Baru\" untuk mencatat barang yang dibawa "
                        + "ke sebuah acara. Stok gudang akan berkurang otomatis.";
            }
        } else {
            long n = db.logCount();
            txtSummary.setText(nf.format(n) + " catatan pergerakan stok"
                    + (n > LOG_LIMIT ? "  •  " + LOG_LIMIT + " terbaru ditampilkan" : ""));
            if (logs.isEmpty()) {
                empty = "Belum ada riwayat.\nSetiap barang masuk, keluar, atau diambil untuk event "
                        + "akan tercatat di sini.";
            }
        }
        txtEmpty.setVisibility(empty == null ? View.GONE : View.VISIBLE);
        if (empty != null) txtEmpty.setText(empty);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    // ============================================================ BARANG

    private void showItemDialog(final Item existing) {
        View form = getLayoutInflater().inflate(R.layout.dialog_item, null);
        final EditText eName = form.findViewById(R.id.editName);
        final EditText eQty = form.findViewById(R.id.editQty);
        final EditText eUnit = form.findViewById(R.id.editUnit);
        if (existing != null) {
            eName.setText(existing.name);
            eQty.setText(String.valueOf(existing.qty));
            eUnit.setText(existing.unit);
            eName.setSelection(eName.getText().length());
        }

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(existing == null ? "Tambah Barang" : "Edit Barang")
                .setView(form)
                .setPositiveButton("Simpan", null)
                .setNegativeButton("Batal", null);
        if (existing != null) b.setNeutralButton("Hapus", null);
        final AlertDialog dialog = b.create();

        dialog.setOnShowListener(di -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String name = eName.getText().toString().trim();
                if (name.isEmpty()) {
                    eName.setError("Nama barang wajib diisi");
                    eName.requestFocus();
                    return;
                }
                long qty;
                String qs = eQty.getText().toString().trim();
                try {
                    qty = qs.isEmpty() ? 0 : Long.parseLong(qs);
                } catch (NumberFormatException e) {
                    eQty.setError("Jumlah tidak valid");
                    eQty.requestFocus();
                    return;
                }
                String unit = eUnit.getText().toString().trim();
                if (unit.isEmpty()) unit = "pcs";

                Item same = db.findByName(name);
                if (existing == null) {
                    if (same != null) {
                        dialog.dismiss();
                        confirmMerge(same, qty);
                        return;
                    }
                    db.insert(name, qty, unit);
                    toast("\"" + name + "\" ditambahkan");
                } else {
                    if (same != null && same.id != existing.id) {
                        eName.setError("Nama ini sudah dipakai barang lain");
                        eName.requestFocus();
                        return;
                    }
                    db.update(existing.id, name, qty, unit);
                    toast("Perubahan disimpan");
                }
                dialog.dismiss();
                refresh();
            });
            if (existing != null) {
                Button del = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
                del.setTextColor(getColor(R.color.danger));
                del.setOnClickListener(v -> {
                    dialog.dismiss();
                    confirmDelete(existing);
                });
            }
        });
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        dialog.show();
        (existing == null ? eName : eQty).requestFocus();
    }

    private void confirmMerge(final Item same, final long addQty) {
        new AlertDialog.Builder(this)
                .setTitle("Barang sudah ada")
                .setMessage("\"" + same.name + "\" sudah tercatat dengan stok "
                        + nf.format(same.qty) + " " + same.unit + ".\n\n"
                        + "Tambahkan " + nf.format(addQty) + " ke stok tersebut?")
                .setPositiveButton("Tambahkan", (d, w) -> {
                    db.addQty(same.id, addQty, "Stok masuk (tambah ke barang yang ada)");
                    toast("Stok \"" + same.name + "\" sekarang " + nf.format(same.qty + addQty));
                    refresh();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void confirmDelete(final Item item) {
        new AlertDialog.Builder(this)
                .setTitle("Hapus barang?")
                .setMessage("\"" + item.name + "\" akan dihapus dari daftar stok. "
                        + "Riwayat dan data event yang memakai barang ini tetap tersimpan.")
                .setPositiveButton("Hapus", (d, w) -> {
                    db.delete(item.id);
                    toast("\"" + item.name + "\" dihapus");
                    refresh();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // =========================================================== RESTOCK

    @SuppressWarnings("deprecation")
    private void openRestock() {
        startActivityForResult(new Intent(this, RestockActivity.class), REQ_RESTOCK);
    }

    // ============================================================= EVENT

    @SuppressWarnings("deprecation")
    private void openNewEvent() {
        if (db.summary()[0] == 0) {
            new AlertDialog.Builder(this)
                    .setTitle("Gudang masih kosong")
                    .setMessage("Tambahkan barang di tab Stok terlebih dahulu, lalu buat event "
                            + "untuk mengambil barang dari gudang.")
                    .setPositiveButton("Ke tab Stok", (d, w) -> setTab(TAB_STOCK))
                    .setNegativeButton("Tutup", null)
                    .show();
            return;
        }
        startActivityForResult(new Intent(this, EventActivity.class), REQ_EVENT);
    }

    private String eventStatus(EventRec e) {
        if (e.totalTaken > 0 && e.outstanding() == 0) return "Semua sudah kembali";
        if (e.totalReturned > 0) return "Kembali sebagian (" + nf.format(e.totalReturned) + ")";
        return "Keluar dari gudang";
    }

    private void showEventDetail(final EventRec e) {
        final List<EventLine> lines = db.getEventLines(e.id);
        StringBuilder m = new StringBuilder();
        m.append("Tanggal: ").append(eventDateFmt.format(new Date(e.date))).append('\n');
        if (e.note != null && !e.note.isEmpty()) m.append("Catatan: ").append(e.note).append('\n');
        m.append("\nBarang yang diambil dari gudang:\n");
        for (EventLine l : lines) {
            m.append("• ").append(l.itemName).append(": ").append(nf.format(l.qty)).append(' ')
                    .append(l.unit);
            if (l.returned > 0) m.append("  (kembali ").append(nf.format(l.returned)).append(')');
            m.append('\n');
        }
        m.append("\nTotal keluar: ").append(nf.format(e.totalTaken))
                .append("\nSudah kembali: ").append(nf.format(e.totalReturned))
                .append("\nTerpakai / belum kembali: ").append(nf.format(e.outstanding()));

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(e.name)
                .setMessage(m.toString())
                .setNegativeButton("Tutup", null)
                .setNeutralButton("Hapus", (d, w) -> confirmDeleteEvent(e));
        if (e.outstanding() > 0) {
            b.setPositiveButton("Kembalikan Barang", (d, w) -> showReturnDialog(e, lines));
        }
        b.show();
    }

    /** Mencatat barang yang kembali dari event: stok gudang bertambah otomatis. */
    private void showReturnDialog(final EventRec e, List<EventLine> lines) {
        int pad = Ui.dp(this, 24);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, Ui.dp(this, 8), pad, 0);

        TextView hint = new TextView(this);
        hint.setText("Isi jumlah yang kembali ke gudang. Sisanya dianggap terpakai atau belum kembali.");
        hint.setTextColor(getColor(R.color.text_muted));
        hint.setTextSize(13);
        hint.setPadding(0, 0, 0, Ui.dp(this, 8));
        box.addView(hint);

        final Map<EventLine, EditText> inputs = new LinkedHashMap<>();
        for (EventLine l : lines) {
            if (l.outstanding() <= 0) continue;
            View row = getLayoutInflater().inflate(R.layout.row_return, box, false);
            ((TextView) row.findViewById(R.id.txtRetName)).setText(l.itemName);
            ((TextView) row.findViewById(R.id.txtRetInfo)).setText("Keluar " + nf.format(l.qty)
                    + (l.returned > 0 ? ", sudah kembali " + nf.format(l.returned) : "")
                    + "  •  maks " + nf.format(l.outstanding()) + " " + l.unit);
            EditText in = row.findViewById(R.id.editRetQty);
            in.setText(String.valueOf(l.outstanding()));
            box.addView(row);
            inputs.put(l, in);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Kembalikan ke gudang")
                .setView(scroll)
                .setPositiveButton("Kembalikan", null)
                .setNegativeButton("Batal", null)
                .create();
        dialog.setOnShowListener(di -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Map<Long, Long> back = new LinkedHashMap<>();
            for (Map.Entry<EventLine, EditText> en : inputs.entrySet()) {
                EventLine l = en.getKey();
                EditText in = en.getValue();
                String s = in.getText().toString().trim();
                if (s.isEmpty()) continue;
                long q;
                try {
                    q = Long.parseLong(s);
                } catch (NumberFormatException ex) {
                    in.setError("Tidak valid");
                    in.requestFocus();
                    return;
                }
                if (q > l.outstanding()) {
                    in.setError("Maksimal " + nf.format(l.outstanding()));
                    in.requestFocus();
                    return;
                }
                if (q > 0) back.put(l.id, q);
            }
            if (back.isEmpty()) {
                toast("Tidak ada jumlah yang dikembalikan");
                return;
            }
            long total = db.returnItems(e.id, back);
            dialog.dismiss();
            toast(nf.format(total) + " unit dikembalikan ke gudang");
            refresh();
        }));
        dialog.show();
    }

    private void confirmDeleteEvent(final EventRec e) {
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("Hapus event?");
        if (e.outstanding() > 0) {
            b.setMessage("\"" + e.name + "\" masih punya " + nf.format(e.outstanding())
                            + " unit yang belum kembali ke gudang.\n\n"
                            + "Pilih \"Hapus & kembalikan\" jika event dibatalkan dan barang "
                            + "masuk lagi ke stok. Pilih \"Hapus saja\" jika barang memang sudah terpakai.")
                    .setPositiveButton("Hapus & kembalikan", (d, w) -> {
                        db.deleteEvent(e.id, true);
                        toast("Event dihapus, " + nf.format(e.outstanding()) + " unit kembali ke stok");
                        refresh();
                    })
                    .setNeutralButton("Hapus saja", (d, w) -> {
                        db.deleteEvent(e.id, false);
                        toast("Event dihapus");
                        refresh();
                    });
        } else {
            b.setMessage("\"" + e.name + "\" akan dihapus dari rekap event. "
                            + "Riwayat pergerakan stok tetap tersimpan.")
                    .setPositiveButton("Hapus", (d, w) -> {
                        db.deleteEvent(e.id, false);
                        toast("Event dihapus");
                        refresh();
                    });
        }
        b.setNegativeButton("Batal", null).show();
    }

    // ======================================================= EKSPOR EXCEL

    @SuppressWarnings("deprecation")
    private void startExport() {
        if (db.summary()[0] == 0 && db.eventSummary()[0] == 0 && db.logCount() == 0) {
            toast("Belum ada data untuk diekspor");
            return;
        }
        String fileName = "Inventaris_Gudang_"
                + new SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(new Date()) + ".xlsx";
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(XLSX_MIME);
        i.putExtra(Intent.EXTRA_TITLE, fileName);
        try {
            startActivityForResult(i, REQ_EXPORT);
        } catch (ActivityNotFoundException e) {
            toast("Tidak bisa membuka pemilih lokasi file di perangkat ini");
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EXPORT && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            exportTo(data.getData());
        } else if (requestCode == REQ_EVENT && resultCode == RESULT_OK) {
            setTab(TAB_EVENT);
        } else if (requestCode == REQ_RESTOCK && resultCode == RESULT_OK) {
            editSearch.setText("");
            setTab(TAB_STOCK);
        }
    }

    private void exportTo(final Uri uri) {
        final List<Item> allItems = db.getAll(null);
        final List<RestockLine> allRestock = db.getRestockLines();
        final List<EventRec> allEvents = db.getEvents();
        final List<EventLine> allLines = db.getEventLines(-1);
        final List<LogEntry> allLogs = db.getLogs(0);
        new Thread(() -> {
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os == null) throw new IOException("lokasi file tidak dapat ditulis");
                XlsxWriter.writeReport(os, allItems, allRestock, allEvents, allLines, allLogs, new Date());
                runOnUiThread(() -> showExportDone(uri, allItems.size(), allEvents.size(), allLogs.size()));
            } catch (Exception e) {
                runOnUiThread(() -> toast("Gagal mengekspor: " + e.getMessage()));
            }
        }).start();
    }

    private void showExportDone(final Uri uri, int nItems, int nEvents, int nLogs) {
        if (isFinishing()) return;
        new AlertDialog.Builder(this)
                .setTitle("Ekspor berhasil")
                .setMessage("File Excel berisi 5 sheet:\n"
                        + "• Stok: " + nItems + " barang\n"
                        + "• Restock: barang masuk\n"
                        + "• Rekap Event: " + nEvents + " event\n"
                        + "• Detail Event: barang per event\n"
                        + "• Riwayat Stok: " + nLogs + " catatan")
                .setPositiveButton("Buka", (d, w) -> {
                    Intent v = new Intent(Intent.ACTION_VIEW);
                    v.setDataAndType(uri, XLSX_MIME);
                    v.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try {
                        startActivity(v);
                    } catch (ActivityNotFoundException e) {
                        toast("Tidak ada aplikasi untuk membuka file Excel. Pasang Excel, Google Sheets, atau WPS Office.");
                    }
                })
                .setNeutralButton("Bagikan", (d, w) -> {
                    Intent s = new Intent(Intent.ACTION_SEND);
                    s.setType(XLSX_MIME);
                    s.putExtra(Intent.EXTRA_STREAM, uri);
                    s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try {
                        startActivity(Intent.createChooser(s, "Bagikan file Excel"));
                    } catch (ActivityNotFoundException e) {
                        toast("Tidak ada aplikasi untuk berbagi file");
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    // ========================================================== ADAPTER

    private class StockAdapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Item getItem(int position) { return items.get(position); }
        @Override public long getItemId(int position) { return items.get(position).id; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView != null ? convertView
                    : getLayoutInflater().inflate(R.layout.item_row, parent, false);
            final Item it = items.get(position);
            ((TextView) row.findViewById(R.id.txtName)).setText(it.name);
            ((TextView) row.findViewById(R.id.txtInfo)).setText(
                    it.unit + "  •  diubah " + dateTimeFmt.format(new Date(it.updatedAt)));
            TextView qty = row.findViewById(R.id.txtQty);
            qty.setText(nf.format(it.qty));
            qty.setTextColor(getColor(it.qty == 0 ? R.color.danger : R.color.text));

            Button minus = row.findViewById(R.id.btnMinus);
            minus.setEnabled(it.qty > 0);
            minus.setAlpha(it.qty > 0 ? 1f : 0.35f);
            minus.setOnClickListener(v -> {
                db.addQty(it.id, -1, "Penyesuaian cepat (−1)");
                refresh();
            });
            row.findViewById(R.id.btnPlus).setOnClickListener(v -> {
                db.addQty(it.id, 1, "Penyesuaian cepat (+1)");
                refresh();
            });
            return row;
        }
    }

    private class EventAdapter extends BaseAdapter {
        @Override public int getCount() { return events.size(); }
        @Override public EventRec getItem(int position) { return events.get(position); }
        @Override public long getItemId(int position) { return events.get(position).id; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView != null ? convertView
                    : getLayoutInflater().inflate(R.layout.item_event, parent, false);
            EventRec e = events.get(position);
            ((TextView) row.findViewById(R.id.txtEventName)).setText(e.name);
            ((TextView) row.findViewById(R.id.txtEventInfo)).setText(
                    eventDateFmt.format(new Date(e.date)) + "  •  " + e.lineCount + " jenis barang");
            ((TextView) row.findViewById(R.id.txtEventTotal)).setText(nf.format(e.totalTaken));

            TextView st = row.findViewById(R.id.txtEventStatus);
            st.setText(eventStatus(e));
            int fg, bg;
            if (e.totalTaken > 0 && e.outstanding() == 0) {
                fg = R.color.success;
                bg = R.color.ok_bg;
            } else if (e.totalReturned > 0) {
                fg = R.color.warn;
                bg = R.color.warn_bg;
            } else {
                fg = R.color.primary;
                bg = R.color.chip;
            }
            GradientDrawable chip = new GradientDrawable();
            chip.setColor(getColor(bg));
            chip.setCornerRadius(Ui.dp(MainActivity.this, 20));
            st.setBackground(chip);
            st.setTextColor(getColor(fg));
            return row;
        }
    }

    private class LogAdapter extends BaseAdapter {
        @Override public int getCount() { return logs.size(); }
        @Override public LogEntry getItem(int position) { return logs.get(position); }
        @Override public long getItemId(int position) { return logs.get(position).id; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView != null ? convertView
                    : getLayoutInflater().inflate(R.layout.item_log, parent, false);
            LogEntry g = logs.get(position);
            ((TextView) row.findViewById(R.id.txtLogItem)).setText(g.itemName);
            ((TextView) row.findViewById(R.id.txtLogNote)).setText(g.note);
            ((TextView) row.findViewById(R.id.txtLogTime)).setText(dateTimeFmt.format(new Date(g.time)));
            TextView d = row.findViewById(R.id.txtLogDelta);
            if (g.delta > 0) {
                d.setText("+" + nf.format(g.delta));
                d.setTextColor(getColor(R.color.success));
            } else if (g.delta < 0) {
                d.setText("−" + nf.format(-g.delta));
                d.setTextColor(getColor(R.color.danger));
            } else {
                d.setText("0");
                d.setTextColor(getColor(R.color.text_muted));
            }
            ((TextView) row.findViewById(R.id.txtLogAfter)).setText("stok: " + nf.format(g.stockAfter));
            return row;
        }
    }
}
