package com.creatorpost;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class Store {

    public static final String KEY_DRAFTS = "drafts";
    public static final String KEY_HISTORY = "history";

    public static class Entry {
        public String caption;
        public String tags;
        public String videoName;
        public String uri;
        public long time;
        public int views;

        public String fullText() {
            StringBuilder sb = new StringBuilder();
            boolean hasCaption = caption != null && !caption.trim().isEmpty();
            boolean hasTags = tags != null && !tags.trim().isEmpty();
            if (hasCaption) sb.append(caption.trim());
            if (hasTags) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(tags.trim());
            }
            return sb.toString();
        }
    }

    private final SharedPreferences prefs;

    public Store(Context ctx) {
        prefs = ctx.getSharedPreferences("creatorpost", Context.MODE_PRIVATE);
    }

    public void addDraft(Entry e) {
        add(KEY_DRAFTS, e);
    }

    public void addHistory(Entry e) {
        add(KEY_HISTORY, e);
    }

    public List<Entry> getDrafts() {
        return get(KEY_DRAFTS);
    }

    public List<Entry> getHistory() {
        return get(KEY_HISTORY);
    }

    public void remove(String key, int index) {
        try {
            JSONArray old = load(key);
            JSONArray next = new JSONArray();
            for (int i = 0; i < old.length(); i++) {
                if (i != index) next.put(old.get(i));
            }
            prefs.edit().putString(key, next.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public void updateViews(String key, int index, int views) {
        try {
            JSONArray arr = load(key);
            JSONObject o = arr.getJSONObject(index);
            o.put("views", views);
            arr.put(index, o);
            prefs.edit().putString(key, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void add(String key, Entry e) {
        try {
            JSONObject o = new JSONObject();
            o.put("caption", e.caption == null ? "" : e.caption);
            o.put("tags", e.tags == null ? "" : e.tags);
            o.put("videoName", e.videoName == null ? "" : e.videoName);
            o.put("uri", e.uri == null ? "" : e.uri);
            o.put("time", e.time > 0 ? e.time : System.currentTimeMillis());
            o.put("views", e.views);

            JSONArray old = load(key);
            JSONArray arr = new JSONArray();
            arr.put(o);
            for (int i = 0; i < old.length(); i++) arr.put(old.get(i));
            prefs.edit().putString(key, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private List<Entry> get(String key) {
        List<Entry> out = new ArrayList<>();
        try {
            JSONArray arr = load(key);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Entry e = new Entry();
                e.caption = o.optString("caption");
                e.tags = o.optString("tags");
                e.videoName = o.optString("videoName");
                e.uri = o.optString("uri");
                e.time = o.optLong("time");
                e.views = o.optInt("views");
                out.add(e);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private JSONArray load(String key) {
        try {
            return new JSONArray(prefs.getString(key, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }
}
