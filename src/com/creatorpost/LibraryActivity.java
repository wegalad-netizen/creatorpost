package com.creatorpost;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class LibraryActivity extends Activity {

    private Store store;
    private ListView list;
    private TextView empty;
    private Button draftsBtn;
    private Button historyBtn;
    private boolean showingDrafts = true;

    private final List<Store.Entry> entries = new ArrayList<>();
    private ArrayAdapter<Store.Entry> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_library);

        store = new Store(this);
        list = findViewById(R.id.entry_list);
        empty = findViewById(R.id.empty_view);
        draftsBtn = findViewById(R.id.btn_tab_drafts);
        historyBtn = findViewById(R.id.btn_tab_history);

        adapter = new ArrayAdapter<Store.Entry>(
                this, android.R.layout.simple_list_item_2, android.R.id.text1, entries) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                Store.Entry e = getItem(position);
                TextView t1 = v.findViewById(android.R.id.text1);
                TextView t2 = v.findViewById(android.R.id.text2);
                String text = e.fullText();
                t1.setText(text.isEmpty() ? e.videoName : text);
                String when = DateFormat.getDateTimeInstance(
                        DateFormat.SHORT, DateFormat.SHORT).format(new Date(e.time));
                String sub = e.videoName + "  \u00b7  " + when;
                if (e.views > 0) {
                    sub += String.format(Locale.US, "  \u00b7  %,d views", e.views);
                }
                t2.setText(sub);
                return v;
            }
        };
        list.setAdapter(adapter);

        draftsBtn.setOnClickListener(v -> {
            showingDrafts = true;
            reload();
        });
        historyBtn.setOnClickListener(v -> {
            showingDrafts = false;
            reload();
        });

        list.setOnItemClickListener((parent, view, position, id) -> showActions(position));
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            confirmDelete(position);
            return true;
        });

        reload();
    }

    private void showActions(int position) {
        Store.Entry e = entries.get(position);
        String[] actions = getResources().getStringArray(R.array.entry_actions);
        new AlertDialog.Builder(this)
                .setTitle(e.fullText().isEmpty() ? e.videoName : e.fullText())
                .setItems(actions, (d, which) -> {
                    if (which == 0) copyCaption(e);
                    else if (which == 1) logViews(position, e);
                    else confirmDelete(position);
                })
                .show();
    }

    private void copyCaption(Store.Entry e) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("caption", e.fullText()));
        Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
    }

    private void logViews(int position, Store.Entry e) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint(R.string.views_hint);
        if (e.views > 0) input.setText(String.valueOf(e.views));
        LinearLayout box = new LinearLayout(this);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);

        new AlertDialog.Builder(this)
                .setTitle(R.string.log_views)
                .setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        int views = Integer.parseInt(input.getText().toString().trim());
                        store.updateViews(
                                showingDrafts ? Store.KEY_DRAFTS : Store.KEY_HISTORY,
                                position, views);
                        reload();
                        Toast.makeText(this, R.string.views_saved, Toast.LENGTH_SHORT).show();
                    } catch (NumberFormatException ex) {
                        Toast.makeText(this, R.string.invalid_number, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void confirmDelete(int position) {
        final int pos = position;
        new AlertDialog.Builder(this)
                .setMessage(R.string.delete_confirm)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    store.remove(showingDrafts ? Store.KEY_DRAFTS : Store.KEY_HISTORY, pos);
                    reload();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void reload() {
        entries.clear();
        entries.addAll(showingDrafts ? store.getDrafts() : store.getHistory());
        adapter.notifyDataSetChanged();
        empty.setText(showingDrafts ? R.string.no_drafts : R.string.no_history);
        empty.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);
        draftsBtn.setEnabled(!showingDrafts);
        historyBtn.setEnabled(showingDrafts);
    }
}
