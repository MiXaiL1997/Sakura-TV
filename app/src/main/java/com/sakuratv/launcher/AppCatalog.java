package com.sakuratv.launcher;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

final class AppCatalog {
    static List<App> load(PackageManager packages, String ownPackage) {
        Map<String, App> apps = new HashMap<>();
        collect(packages, ownPackage, Intent.CATEGORY_LEANBACK_LAUNCHER, apps);
        collect(packages, ownPackage, Intent.CATEGORY_LAUNCHER, apps);

        Collator collator = Collator.getInstance();
        List<App> sorted = new ArrayList<>(apps.values());
        sorted.sort((first, second) -> {
            int order = collator.compare(first.label, second.label);
            return order != 0 ? order : first.id().compareTo(second.id());
        });
        return sorted;
    }

    private static void collect(
            PackageManager packages, String ownPackage, String category, Map<String, App> apps) {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
        for (ResolveInfo resolved : packages.queryIntentActivities(query, 0)) {
            ActivityInfo activity = resolved.activityInfo;
            if (activity == null || !activity.exported || ownPackage.equals(activity.packageName)
                    || apps.containsKey(activity.packageName)) {
                continue;
            }
            int systemFlags = ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP;
            boolean builtIn = (activity.applicationInfo.flags & systemFlags) != 0;
            if (builtIn && !isPublicTvApp(activity.packageName)) continue;
            CharSequence label = resolved.loadLabel(packages);
            apps.put(activity.packageName, new App(
                    new ComponentName(activity.packageName, activity.name),
                    label == null ? activity.packageName : label.toString(),
                    category, builtIn));
        }
    }

    private static boolean isPublicTvApp(String packageName) {
        switch (packageName) {
            case "com.android.vending":
            case "com.google.android.youtube.tv":
            case "com.google.android.youtube.tvmusic":
            case "com.google.android.play.games":
            case "com.netflix.ninja":
            case "com.amazon.amazonvideo.livingroom":
                return true;
            default:
                return false;
        }
    }

    static final class App {
        final ComponentName component;
        final String label;
        final boolean builtIn;
        private final String category;

        App(ComponentName component, String label, String category, boolean builtIn) {
            this.component = component;
            this.label = label;
            this.category = category;
            this.builtIn = builtIn;
        }

        String id() {
            return component.getPackageName();
        }

        boolean supportsTv() {
            return Intent.CATEGORY_LEANBACK_LAUNCHER.equals(category);
        }

        Intent launchIntent() {
            return new Intent(Intent.ACTION_MAIN)
                    .addCategory(category)
                    .setComponent(component)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        }

        @Override public boolean equals(Object other) {
            if (!(other instanceof App)) return false;
            App app = (App) other;
            return component.equals(app.component) && label.equals(app.label)
                    && category.equals(app.category) && builtIn == app.builtIn;
        }

        @Override public int hashCode() {
            return Objects.hash(component, label, category, builtIn);
        }
    }

    private AppCatalog() {}
}
