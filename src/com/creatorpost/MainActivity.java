package com.creatorpost;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final int REQ_PERM = 10;
    private static final String SNAPVAULT_PACKAGE = "com.vidgrab.app";

    private final List<VideoItem> videos = new ArrayList<>();
    private ArrayAdapter<VideoItem> adapter;
    private TextView emptyView;

    private final android.database.ContentObserver observer =
            new android.database.ContentObserver(new android.os.Handler(android.os.Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    onChange(selfChange, null);
                }

                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    if (hasPermission()) loadVideos();
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        ListView list = findViewById(R.id.video_list);
        emptyView = findViewById(R.id.empty_view);

        adapter = new ArrayAdapter<VideoItem>(this, 0, videos) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                if (convertView == null) {
                    convertView = LayoutInflater.from(MainActivity.this)
                            .inflate(R.layout.item_video, parent, false);
                }
                VideoItem v = getItem(position);
                TextView title = convertView.findViewById(R.id.video_name);
                TextView meta = convertView.findViewById(R.id.video_meta);
                title.setText(v.name);
                String metaText = v.durationLabel();
                if (!v.sizeLabel().isEmpty()) metaText += "  \u00b7  " + v.sizeLabel();
                meta.setText(metaText);
                return convertView;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> openComposer(videos.get(position)));

        findViewById(R.id.btn_import).setOnClickListener(v -> importFromUrl());
        findViewById(R.id.btn_best_time).setOnClickListener(
                v -> startActivity(new Intent(this, TimingActivity.class)));
        findViewById(R.id.btn_library).setOnClickListener(
                v -> startActivity(new Intent(this, LibraryActivity.class)));

        if (hasPermission()) loadVideos();
        else requestPermission();

        Updater.check(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hasPermission()) {
            loadVideos();
            registerObserver();
        }
    }

    @Override
    protected void onPause() {
        getContentResolver().unregisterContentObserver(observer);
        super.onPause();
    }

    private void registerObserver() {
        getContentResolver().unregisterContentObserver(observer);
        getContentResolver().registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer);
    }

    // ---------- video library ----------

    private String permission() {
        return Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_VIDEO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private boolean hasPermission() {
        return checkSelfPermission(permission()) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestPermission() {
        requestPermissions(new String[]{permission()}, REQ_PERM);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_PERM) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            loadVideos();
            registerObserver();
        } else {
            Toast.makeText(this, R.string.permission_needed, Toast.LENGTH_LONG).show();
            emptyView.setText(R.string.permission_needed);
            emptyView.setVisibility(View.VISIBLE);
        }
    }

    private void loadVideos() {
        videos.clear();
        String[] projection = {
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DATE_MODIFIED
        };
        List<Uri> collections = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 29) {
            for (String volume : MediaStore.getExternalVolumeNames(this)) {
                collections.add(MediaStore.Video.Media.getContentUri(volume));
            }
        } else {
            collections.add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
        }
        for (Uri collection : collections) {
            try (Cursor c = getContentResolver().query(
                    collection, projection, null, null,
                    MediaStore.Video.Media.DATE_MODIFIED + " DESC")) {
                if (c == null) continue;
                int idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID);
                int nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME);
                int durCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION);
                int sizeCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE);
                int dateCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED);
                while (c.moveToNext()) {
                    Uri uri = ContentUris.withAppendedId(collection, c.getLong(idCol));
                    videos.add(new VideoItem(uri, c.getString(nameCol),
                            c.getLong(durCol), c.getLong(sizeCol), c.getLong(dateCol)));
                }
            } catch (Exception e) {
                Toast.makeText(this, String.valueOf(e.getMessage()), Toast.LENGTH_LONG).show();
            }
        }
        videos.sort((a, b) -> Long.compare(b.dateModified, a.dateModified));
        adapter.notifyDataSetChanged();
        emptyView.setVisibility(videos.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void openComposer(VideoItem v) {
        Intent i = new Intent(this, ComposerActivity.class);
        i.putExtra("uri", v.uri.toString());
        i.putExtra("name", v.name);
        startActivity(i);
    }

    // ---------- import from the net via SnapVault ----------

    private void importFromUrl() {
        EditText input = new EditText(this);
        input.setHint(R.string.url_hint);
        input.setInputType(InputType.TYPE_TEXT_VARIATION_URI);

        TextView note = new TextView(this);
        note.setText(R.string.import_note);
        note.setTextSize(12);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);
        box.addView(note);

        new AlertDialog.Builder(this)
                .setTitle(R.string.import_url)
                .setView(box)
                .setPositiveButton(R.string.open_snapvault,
                        (d, w) -> sendToSnapVault(input.getText().toString().trim()))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void sendToSnapVault(String url) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            Toast.makeText(this, R.string.url_invalid, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, url);
        send.setPackage(SNAPVAULT_PACKAGE);
        if (send.resolveActivity(getPackageManager()) == null) {
            Toast.makeText(this, R.string.snapvault_missing, Toast.LENGTH_LONG).show();
            return;
        }
        startActivity(send);
        Toast.makeText(this, R.string.downloading_started, Toast.LENGTH_SHORT).show();
    }
}
