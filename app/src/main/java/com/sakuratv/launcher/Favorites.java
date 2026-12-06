package com.sakuratv.launcher;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;

final class Favorites {
    private static final String KEY = "ordered_favorites";
    private final SharedPreferences preferences;
    private final Set<String> orderedIds = new LinkedHashSet<>();

    Favorites(SharedPreferences preferences) {
        this.preferences = preferences;
        try {
            JSONArray saved = new JSONArray(preferences.getString(KEY, "[]"));
            for (int i = 0; i < saved.length(); i++) {
                orderedIds.add(saved.getString(i));
            }
        } catch (JSONException | ClassCastException ignored) {
            orderedIds.clear();
        }
    }

    boolean contains(AppCatalog.App app) {
        return orderedIds.contains(app.id());
    }

    boolean toggle(AppCatalog.App app) {
        boolean added = !orderedIds.remove(app.id());
        if (added) orderedIds.add(app.id());
        save();
        return added;
    }

    void reorder(List<AppCatalog.App> visibleOrder) {
        Set<String> reordered = new LinkedHashSet<>();
        for (AppCatalog.App app : visibleOrder) reordered.add(app.id());
        Iterator<String> visible = reordered.iterator();
        List<String> merged = new ArrayList<>();
        for (String id : orderedIds) {
            merged.add(reordered.contains(id) ? visible.next() : id);
        }
        if (merged.equals(new ArrayList<>(orderedIds))) return;
        orderedIds.clear();
        orderedIds.addAll(merged);
        save();
    }

    private void save() {
        preferences.edit().putString(KEY, new JSONArray(orderedIds).toString()).apply();
    }

    List<AppCatalog.App> available(Map<String, AppCatalog.App> installed) {
        List<AppCatalog.App> apps = new ArrayList<>();
        for (String id : orderedIds) {
            AppCatalog.App app = installed.get(id);
            if (app != null) apps.add(app);
        }
        return apps;
    }
}
