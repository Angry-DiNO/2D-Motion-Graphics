package com.angrydino.motiongraphics.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Persistent log of exports (newest first), capped at 100 entries. */
public final class ExportHistory {

    public static final class Entry {
        public final String projectName;
        public final String fileName;
        public final String kind;
        public final long time;
        public final boolean success;
        public final String detail;

        public Entry(String projectName, String fileName, String kind, long time, boolean success, String detail) {
            this.projectName = projectName;
            this.fileName = fileName;
            this.kind = kind;
            this.time = time;
            this.success = success;
            this.detail = detail;
        }
    }

    private static final String PREFS = "export_history";
    private static final String KEY = "entries";
    private static final int MAX = 100;

    private final SharedPreferences prefs;

    public ExportHistory(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public synchronized List<Entry> list() {
        List<Entry> out = new ArrayList<Entry>();
        try {
            JSONArray a = new JSONArray(prefs.getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Entry(o.optString("project"), o.optString("file"), o.optString("kind", "project"),
                        o.optLong("time"), o.optBoolean("ok", true), o.optString("detail", "")));
            }
        } catch (JSONException e) {
            prefs.edit().remove(KEY).apply();
        }
        return out;
    }

    public synchronized void add(Entry e) {
        List<Entry> all = list();
        all.add(0, e);
        while (all.size() > MAX) {
            all.remove(all.size() - 1);
        }
        JSONArray a = new JSONArray();
        try {
            for (Entry x : all) {
                JSONObject o = new JSONObject();
                o.put("project", x.projectName);
                o.put("file", x.fileName);
                o.put("kind", x.kind);
                o.put("time", x.time);
                o.put("ok", x.success);
                o.put("detail", x.detail);
                a.put(o);
            }
        } catch (JSONException ex) {
            throw new IllegalStateException(ex);
        }
        prefs.edit().putString(KEY, a.toString()).apply();
    }

    public synchronized void clear() {
        prefs.edit().remove(KEY).apply();
    }
}
