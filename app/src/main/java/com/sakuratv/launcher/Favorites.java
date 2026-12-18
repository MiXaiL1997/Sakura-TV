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
    static final int MAX_APPS = 5;
    private static final String KEY = "ordered_favorites";
    private final SharedPreferences preferences;
    private final Set<String> orderedIds = new LinkedHashSet<>();

    Favorites(SharedPreferences preferences) {
        this.preferences = preferences;
        try {
            JSONArray saved = new JSONArray(preferences.getString(KEY, "[]"));
            for (int i = 0; i < saved.length() && orderedIds.size() < MAX_APPS; i++) {
                orderedIds.add(saved.getString(i));
            }
        } catch (JSONException | ClassCastException ignored) {
            orderedIds.clear();
        }
    }

    boolean contains(AppCatalog.App app) {
        return orderedIds.contains(app.id());
    }

    boolean isFull(Map<String, AppCatalog.App> installed) {
        return orderedIds.size() == MAX_APPS && orderedIds.stream().allMatch(installed::containsKey);
    }

    boolean add(AppCatalog.App app, Map<String, AppCatalog.App> installed) {
        if (contains(app)) return true;
        if (isFull(installed)) return false;
        if (orderedIds.size() == MAX_APPS) {
            // Replace one unavailable favorite only when its saved slot is needed.
            orderedIds.stream().filter(id -> !installed.containsKey(id)).findFirst().ifPresent(orderedIds::remove);
        }
        orderedIds.add(app.id());
        save();
        return true;
    }

    void remove(AppCatalog.App app) {
        if (orderedIds.remove(app.id())) save();
    }

    boolean replace(AppCatalog.App previous, AppCatalog.App replacement,
            Map<String, AppCatalog.App> installed) {
        if (!contains(previous) || !installed.containsKey(previous.id())
                || contains(replacement) || !installed.containsKey(replacement.id())) return false;
        List<String> order = new ArrayList<>(orderedIds);
        order.set(order.indexOf(previous.id()), replacement.id());
        orderedIds.clear();
        orderedIds.addAll(order);
        save();
        return true;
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
