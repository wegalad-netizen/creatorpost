package com.creatorpost;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.Toast;
import android.widget.VideoView;

public class ComposerActivity extends Activity {

    private static final String[] QUICK_TAGS = {"#fyp", "#foryou", "#viral", "#trending", "#tiktok"};

    private EditText caption;
    private EditText tags;
    private String videoUri;
    private String videoName;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_composer);

        videoUri = getIntent().getStringExtra("uri");
        videoName = getIntent().getStringExtra("name");
        caption = findViewById(R.id.caption_input);
        tags = findViewById(R.id.tags_input);

        VideoView preview = findViewById(R.id.video_preview);
        if (videoUri != null) {
            preview.setVideoURI(Uri.parse(videoUri));
            MediaController mc = new MediaController(this);
            preview.setMediaController(mc);
            mc.setAnchorView(preview);
        }

        LinearLayout chips = findViewById(R.id.tag_chips);
        for (String tag : QUICK_TAGS) {
            Button b = new Button(this);
            b.setText(tag);
            b.setOnClickListener(v -> appendTag(tag));
            chips.addView(b);
        }

        findViewById(R.id.btn_send).setOnClickListener(v -> sendToTikTok());
        findViewById(R.id.btn_save_draft).setOnClickListener(v -> saveDraft());
    }

    private void appendTag(String tag) {
        String cur = tags.getText().toString();
        if (cur.contains(tag)) return;
        tags.setText((cur.isEmpty() ? "" : cur + " ") + tag);
    }

    private String fullText() {
        String c = caption.getText().toString().trim();
        String t = tags.getText().toString().trim();
        if (c.isEmpty()) return t;
        if (t.isEmpty()) return c;
        return c + "\n" + t;
    }

    private Store.Entry currentEntry() {
        Store.Entry e = new Store.Entry();
        e.caption = caption.getText().toString().trim();
        e.tags = tags.getText().toString().trim();
        e.videoName = videoName;
        e.uri = videoUri;
        e.time = System.currentTimeMillis();
        return e;
    }

    private void sendToTikTok() {
        if (videoUri == null) return;
        Uri uri = Uri.parse(videoUri);

        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("video/*");
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.putExtra(Intent.EXTRA_TEXT, fullText());
        send.setClipData(ClipData.newRawUri(null, uri));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        Intent target = new Intent(send);
        target.setPackage("com.zhiliaoapp.musically");
        if (target.resolveActivity(getPackageManager()) == null) {
            target = new Intent(send);
            target.setPackage("com.ss.android.ugc.trill");
        }
        if (target.resolveActivity(getPackageManager()) == null) {
            target = send;
        }

        new Store(this).addHistory(currentEntry());

        try {
            startActivity(Intent.createChooser(target, getString(R.string.send_title)));
        } catch (Exception ex) {
            Toast.makeText(this, R.string.no_tiktok, Toast.LENGTH_LONG).show();
        }
    }

    private void saveDraft() {
        new Store(this).addDraft(currentEntry());
        Toast.makeText(this, R.string.draft_saved, Toast.LENGTH_SHORT).show();
        finish();
    }
}
