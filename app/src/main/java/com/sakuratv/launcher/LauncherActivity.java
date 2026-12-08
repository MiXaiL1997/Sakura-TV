package com.sakuratv.launcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LauncherActivity extends Activity {
    private static final int COLUMNS = 5;
    private static final String SHOW_MOBILE_APPS = "show_mobile_apps";
    private static final String HOME_NOTIFICATIONS = "notifications";
    private static final String HOME_SETTINGS = "settings";
    private static final String HOME_NETWORK = "network";
    private static final int TOOLBAR_ICON_SIZE = 44;
    private static final int TEXT_COLOR = 0xfffcf5f8;
    private static final int MUTED_COLOR = 0xffd0c8d3;
    private static final int ACCENT = 0xffffc8d9;
    private static final float FOCUSED_SCALE = 1.045f;
    private static final float PULSE_SCALE = 1.068f;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final Map<String, AppCatalog.App> installed = new HashMap<>();
    private final Map<String, Tile> favoriteTiles = new HashMap<>();
    private final LruCache<String, Drawable.ConstantState> icons = new LruCache<>(64);
    private final Runnable held = this::performHeldAction;
    private final Runnable refreshNetwork = this::updateNetworkIndicator;
    private final ConnectivityManager.NetworkCallback networkCallback =
            new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network network) {
                    handler.post(refreshNetwork);
                }

                @Override public void onCapabilitiesChanged(Network network,
                        NetworkCapabilities capabilities) {
                    handler.post(refreshNetwork);
                }

                @Override public void onLost(Network network) {
                    handler.post(refreshNetwork);
                }
            };
    private final BroadcastReceiver packageChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_PACKAGE_REMOVED.equals(intent.getAction())
                    && intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return;
            if (intent.getData() != null) icons.remove(intent.getData().getSchemeSpecificPart());
            loadApps(true);
        }
    };

    private FrameLayout content;
    private View shade;
    private FrameLayout catalogPanel;
    private CatalogGrid grid;
    private ScrollView favoriteScroll;
    private ImageButton appsButton;
    private ImageButton notificationsButton;
    private ImageButton settingsButton;
    private ImageButton networkButton;
    private ConnectivityManager connectivity;
    private TextView favoriteHint;
    private Dialog activeDialog;
    private SharedPreferences preferences;
    private Favorites favorites;
    private List<AppCatalog.App> apps = Collections.emptyList();
    private boolean appsLoaded;
    private boolean gridOpen;
    private boolean closingCatalog;
    private boolean showMobileApps;
    private String homeFocusId;
    private String gridFocusId;
    private int loadGeneration;
    private int inset;
    private int gap;
    private int cardWidth;
    private int cardHeight;
    private int homeRows;
    private int pressedKey = KeyEvent.KEYCODE_UNKNOWN;
    private AppCatalog.App pressedApp;
    private boolean longPressHandled;
    private FavoriteMove moving;
    private boolean moveConfirmPressed;
    private Toast message;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences("launcher", MODE_PRIVATE);
        favorites = new Favorites(preferences);
        showMobileApps = preferences.getBoolean(SHOW_MOBILE_APPS, false);
        if (state != null) {
            gridOpen = state.getBoolean("grid");
            homeFocusId = state.getString("homeFocus");
            gridFocusId = state.getString("gridFocus");
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xff101622);
        root.addView(createWallpaper(), fillFrame());
        shade = new View(this);
        root.addView(shade, fillFrame());
        content = new FrameLayout(this);
        content.setClipChildren(false);
        root.addView(content, fillFrame());
        setContentView(root);
        hideSystemBars();

        content.addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right <= left || bottom <= top) return;
            if (cardWidth == 0 || right - left != oldRight - oldLeft
                    || bottom - top != oldBottom - oldTop) {
                measureCards(right - left, bottom - top);
                renderScreen();
            }
        });

        IntentFilter filter = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(packageChanges, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(packageChanges, filter);
        }
    }

    @Override protected void onStart() {
        super.onStart();
        connectivity = getSystemService(ConnectivityManager.class);
        if (connectivity != null) connectivity.registerDefaultNetworkCallback(networkCallback);
        updateNetworkIndicator();
    }

    @Override protected void onResume() {
        super.onResume();
        hideSystemBars();
        loadApps(false);
    }

    @Override protected void onPause() {
        clearPress();
        moveConfirmPressed = false;
        if (message != null) message.cancel();
        super.onPause();
    }

    @Override protected void onStop() {
        if (connectivity != null) {
            connectivity.unregisterNetworkCallback(networkCallback);
            connectivity = null;
        }
        handler.removeCallbacks(refreshNetwork);
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (activeDialog != null) activeDialog.dismiss();
        if (catalogPanel != null) catalogPanel.animate().cancel();
        unregisterReceiver(packageChanges);
        loader.shutdownNow();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
        else clearPress();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("grid", gridOpen);
        state.putString("homeFocus", homeFocusId);
        state.putString("gridFocus", gridFocusId);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            if (activeDialog != null) activeDialog.dismiss();
            if (gridOpen) closeCatalog();
            else if (moving != null) finishMove(false);
        }
    }

    @Override public void onBackPressed() {
        if (moving != null) {
            finishMove(false);
        } else if (gridOpen) {
            homeFocusId = null;
            closeCatalog();
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if (closingCatalog && (isOkKey(key)
                || (key >= KeyEvent.KEYCODE_DPAD_UP && key <= KeyEvent.KEYCODE_DPAD_RIGHT))) {
            return true;
        }
        if (moving != null) {
            if (isOkKey(key)) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    moveConfirmPressed = true;
                } else if (event.getAction() == KeyEvent.ACTION_UP) {
                    clearPress();
                    if (moveConfirmPressed && !event.isCanceled()) finishMove(true);
                    moveConfirmPressed = false;
                }
                return true;
            }
            if (key >= KeyEvent.KEYCODE_DPAD_UP && key <= KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) stepMove(key);
                return true;
            }
        }
        if (!isOkKey(key)) return super.dispatchKeyEvent(event);
        if (grid != null && grid.hasFocus() && grid.selectionScroll != null) return true;

        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            AppCatalog.App selected = focusedApp();
            if (selected == null) return super.dispatchKeyEvent(event);
            clearPress();
            pressedApp = selected;
            pressedKey = key;
            handler.postDelayed(held, ViewConfiguration.getLongPressTimeout());
            return true;
        }
        if (pressedKey != key) return super.dispatchKeyEvent(event);

        if (event.getAction() == KeyEvent.ACTION_DOWN && event.isLongPress()) {
            performHeldAction();
        } else if (event.getAction() == KeyEvent.ACTION_UP) {
            AppCatalog.App app = pressedApp;
            boolean launch = !longPressHandled && !event.isCanceled() && app.equals(focusedApp());
            clearPress();
            if (launch) launchApp(app);
        }
        return true;
    }

    private boolean isOkKey(int key) {
        return key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER
                || key == KeyEvent.KEYCODE_NUMPAD_ENTER || key == KeyEvent.KEYCODE_BUTTON_A;
    }

    private AppCatalog.App focusedApp() {
        if (grid != null && grid.hasFocus()) return (AppCatalog.App) grid.getSelectedItem();
        View focus = getCurrentFocus();
        return focus instanceof Tile ? (AppCatalog.App) focus.getTag() : null;
    }

    private void performHeldAction() {
        if (!longPressHandled && pressedApp != null && pressedApp.equals(focusedApp())) {
            longPressHandled = true;
            if (gridOpen) showAppMenu(pressedApp, pressedKey);
            else startMove(pressedApp);
        }
    }

    private void startMove(AppCatalog.App app) {
        if (moving != null) return;
        List<AppCatalog.App> pinned = favorites.available(installed);
        if (pinned.size() < 2) {
            notifyUser(getString(R.string.one_favorite));
            return;
        }
        Tile tile = favoriteTiles.get(app.id());
        int position = pinned.indexOf(app);
        if (tile == null || position < 0) return;
        homeFocusId = app.id();
        moving = new FavoriteMove(pinned, position, tile.getScaleX());
        moveConfirmPressed = false;
        setHomeActionsEnabled(false);
        favoriteHint.setText(R.string.moving_favorite_hint);
        tile.requestFocus();
        tile.showMoveGuides(moving);
    }

    private void stepMove(int key) {
        int nextPosition = moving.destination(key);
        if (nextPosition == moving.position) return;
        Map<String, int[]> previousPositions = new HashMap<>();
        int previousScroll = favoriteScroll.getScrollY();
        if (animationsEnabled()) {
            for (Map.Entry<String, Tile> entry : favoriteTiles.entrySet()) {
                if (!entry.getValue().isLaidOut()) continue;
                int[] location = new int[2];
                entry.getValue().getLocationOnScreen(location);
                previousPositions.put(entry.getKey(), location);
            }
        }
        AppCatalog.App app = moving.order.remove(moving.position);
        moving.order.add(nextPosition, app);
        moving.position = nextPosition;
        homeFocusId = app.id();
        renderScreen();
        animateMovedTiles(app.id(), previousScroll, previousPositions);
    }

    private void animateMovedTiles(String appId, int scrollY, Map<String, int[]> previousPositions) {
        ScrollView viewport = favoriteScroll;
        ViewTreeObserver observer = viewport.getViewTreeObserver();
        observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                ViewTreeObserver liveObserver = observer.isAlive() ? observer : viewport.getViewTreeObserver();
                liveObserver.removeOnPreDrawListener(this);
                if (favoriteScroll != viewport) return true;
                viewport.scrollTo(0, scrollY);
                Tile selected = favoriteTiles.get(appId);
                selected.requestRectangleOnScreen(new Rect(0, 0,
                        selected.getWidth(), selected.getHeight()), true);
                for (Map.Entry<String, int[]> entry : previousPositions.entrySet()) {
                    Tile tile = favoriteTiles.get(entry.getKey());
                    if (tile != null) tile.animateFrom(entry.getValue());
                }
                return true;
            }
        });
    }

    private void finishMove(boolean save) {
        if (save) favorites.reorder(moving.order);
        moving = null;
        moveConfirmPressed = false;
        clearPress();
        renderScreen();
    }

    private void clearPress() {
        handler.removeCallbacks(held);
        pressedKey = KeyEvent.KEYCODE_UNKNOWN;
        pressedApp = null;
        longPressHandled = false;
    }

    private void loadApps(boolean refreshIcons) {
        int generation = ++loadGeneration;
        loader.execute(() -> {
            List<AppCatalog.App> found = AppCatalog.load(getPackageManager(), getPackageName());
            handler.post(() -> {
                if (isDestroyed() || generation != loadGeneration) return;
                boolean changed = !appsLoaded || !apps.equals(found);
                appsLoaded = true;
                if (!changed && !refreshIcons) return;
                if (changed) {
                    moving = null;
                    moveConfirmPressed = false;
                }
                apps = found;
                installed.clear();
                for (AppCatalog.App app : apps) installed.put(app.id(), app);
                renderScreen();
            });
        });
    }

    private void hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    private void measureCards(int width, int height) {
        inset = Math.round(width * 0.06f);
        gap = Math.min(dp(16), Math.round(width * 0.017f));
        cardWidth = (width - 2 * inset - (COLUMNS - 1) * gap) / COLUMNS;
        cardHeight = Math.min(Math.round(cardWidth * 0.59f), Math.round(height * 0.22f));
        homeRows = Math.max(1, Math.min(3, (Math.round(height * 0.60f) + gap) / (cardHeight + gap)));
    }

    private void renderScreen() {
        if (cardWidth <= 0) return;
        if (catalogPanel != null) catalogPanel.animate().cancel();
        catalogPanel = null;
        closingCatalog = false;
        content.removeAllViews();
        grid = null;
        clearHomeViews();
        if (gridOpen) showGrid();
        else showHome();
    }

    private void clearHomeViews() {
        favoriteScroll = null;
        appsButton = null;
        notificationsButton = null;
        settingsButton = null;
        networkButton = null;
        favoriteHint = null;
        favoriteTiles.clear();
    }

    private boolean animationsEnabled() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
    }

    private void openCatalog() {
        if (gridOpen || closingCatalog) return;
        gridOpen = true;
        View home = content.getChildAt(0);
        if (home == null || content.getHeight() == 0 || !animationsEnabled()) {
            renderScreen();
            return;
        }
        home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        if (home instanceof ViewGroup) {
            ((ViewGroup) home).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }
        clearHomeViews();
        showGrid();
        View panel = catalogPanel;
        panel.setTranslationY(-content.getHeight());
        slideCatalog(panel, true, () -> content.removeView(home));
    }

    private void closeCatalog() {
        gridOpen = false;
        FrameLayout panel = catalogPanel;
        if (panel == null || !animationsEnabled()) {
            renderScreen();
            return;
        }
        closingCatalog = true;
        panel.animate().cancel();
        panel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        panel.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        if (grid != null) grid.cancelSelectionScroll();
        for (int i = content.getChildCount() - 1; i >= 0; i--) {
            if (content.getChildAt(i) != panel) content.removeViewAt(i);
        }
        grid = null;
        showHome();
        panel.bringToFront();
        slideCatalog(panel, false, () -> {
            if (catalogPanel != panel) return;
            content.removeView(panel);
            catalogPanel = null;
            closingCatalog = false;
        });
    }

    private void slideCatalog(View panel, boolean opening, Runnable onFinished) {
        ViewTreeObserver observer = panel.getViewTreeObserver();
        observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                if (observer.isAlive()) observer.removeOnPreDrawListener(this);
                else panel.getViewTreeObserver().removeOnPreDrawListener(this);
                panel.postOnAnimation(() -> {
                    if (gridOpen != opening || catalogPanel != panel) return;
                    float destination = opening ? 0f : -content.getHeight();
                    panel.animate().translationY(destination).setDuration(560)
                            .setInterpolator(new AccelerateDecelerateInterpolator())
                            .withEndAction(onFinished).start();
                });
                return true;
            }
        });
    }

    private ImageView createWallpaper() {
        ImageView wallpaper = new ImageView(this);
        wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);
        wallpaper.setImageResource(R.drawable.sakura_wallpaper);
        wallpaper.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return wallpaper;
    }

    private void showHome() {
        String previousFocusId = homeFocusId;
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x220a1220, 0x080a1220, 0x980b101b}));
        FrameLayout home = new FrameLayout(this);
        home.setClipChildren(false);
        content.addView(home, fillFrame());
        addHomeToolbar(home);

        LinearLayout dock = new LinearLayout(this);
        dock.setOrientation(LinearLayout.VERTICAL);
        dock.setClipChildren(false);
        FrameLayout.LayoutParams dockPosition = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        dockPosition.setMarginStart(inset);
        dockPosition.setMarginEnd(inset);
        dockPosition.bottomMargin = dp(27);
        home.addView(dock, dockPosition);

        List<AppCatalog.App> pinned = moving == null ? favorites.available(installed) : moving.order;
        int rows = Math.max(1, Math.min(homeRows, (pinned.size() + COLUMNS - 1) / COLUMNS));
        int gridHeight = rows * cardHeight + (rows - 1) * gap;
        LinearLayout.LayoutParams rowPosition = new LinearLayout.LayoutParams(-1, gridHeight);
        if (pinned.isEmpty()) {
            TextView empty = label(getString(appsLoaded ? R.string.favorite_empty : R.string.loading),
                    17, MUTED_COLOR);
            empty.setGravity(Gravity.CENTER_VERTICAL);
            empty.setPadding(dp(20), 0, dp(20), 0);
            empty.setBackground(surface(0x97141c2b, 0x37b8c5e0, 14));
            dock.addView(empty, rowPosition);
            focusHomeToolbar(previousFocusId);
            return;
        }

        rowPosition.height += dp(4) * 2;
        addFavoriteRows(dock, rowPosition, pinned, previousFocusId);
        favoriteHint = addHint(dock,
                moving == null ? R.string.move_favorite_hint : R.string.moving_favorite_hint);
    }

    private void addHomeToolbar(FrameLayout home) {
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(-2, -2,
                Gravity.TOP | Gravity.RIGHT);
        position.rightMargin = inset;
        position.topMargin = dp(24);
        home.addView(toolbar, position);

        networkButton = addIconButton(toolbar, R.drawable.toolbar_offline, R.string.network_settings,
                0, v -> openNetworkSettings());
        updateNetworkIndicator();

        notificationsButton = addIconButton(toolbar, R.drawable.toolbar_bell, R.string.notifications,
                8, v -> showNotifications());
        settingsButton = addIconButton(toolbar, R.drawable.toolbar_settings, R.string.system_settings,
                8, v -> openSystemSettings());
        appsButton = addIconButton(toolbar, R.drawable.toolbar_apps, R.string.all_apps,
                8, v -> openCatalog());
        networkButton.setNextFocusRightId(notificationsButton.getId());
        notificationsButton.setNextFocusLeftId(networkButton.getId());
        notificationsButton.setNextFocusRightId(settingsButton.getId());
        settingsButton.setNextFocusLeftId(notificationsButton.getId());
        settingsButton.setNextFocusRightId(appsButton.getId());
        appsButton.setNextFocusLeftId(settingsButton.getId());
        networkButton.setOnFocusChangeListener((view, focused) -> {
            if (focused) homeFocusId = HOME_NETWORK;
        });
        notificationsButton.setOnFocusChangeListener((view, focused) -> {
            if (focused) homeFocusId = HOME_NOTIFICATIONS;
        });
        settingsButton.setOnFocusChangeListener((view, focused) -> {
            if (focused) homeFocusId = HOME_SETTINGS;
        });
        appsButton.setOnFocusChangeListener((view, focused) -> {
            if (focused) homeFocusId = null;
        });
        setHomeActionsEnabled(moving == null);
    }

    private void setHomeActionsEnabled(boolean enabled) {
        networkButton.setEnabled(enabled);
        notificationsButton.setEnabled(enabled);
        settingsButton.setEnabled(enabled);
        appsButton.setEnabled(enabled);
    }

    private void openSystemSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        } catch (ActivityNotFoundException | SecurityException error) {
            notifyUser(getString(R.string.system_settings_unavailable));
        }
    }

    private void openNetworkSettings() {
        for (String action : new String[] {Settings.ACTION_WIFI_SETTINGS,
                Settings.ACTION_WIRELESS_SETTINGS}) {
            try {
                startActivity(new Intent(action));
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) {
                // Firmware can expose its network settings through either action.
            }
        }
        notifyUser(getString(R.string.network_settings_unavailable));
    }

    private void updateNetworkIndicator() {
        if (networkButton == null) return;
        Network active = connectivity == null ? null : connectivity.getActiveNetwork();
        NetworkCapabilities capabilities = active == null ? null
                : connectivity.getNetworkCapabilities(active);
        int icon;
        int description;
        if (capabilities == null
                || !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
            icon = R.drawable.toolbar_offline;
            description = R.string.network_offline;
        } else if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
            icon = R.drawable.toolbar_ethernet;
            description = R.string.network_ethernet;
        } else if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            icon = R.drawable.toolbar_wifi;
            description = R.string.network_wifi;
        } else {
            icon = R.drawable.toolbar_network;
            description = R.string.network_connected;
        }
        networkButton.setImageResource(icon);
        networkButton.setContentDescription(
                getString(R.string.network_settings_status, getString(description)));
    }

    private void focusHomeToolbar(String previousFocusId) {
        if (HOME_NETWORK.equals(previousFocusId)) networkButton.requestFocus();
        else if (HOME_NOTIFICATIONS.equals(previousFocusId)) notificationsButton.requestFocus();
        else if (HOME_SETTINGS.equals(previousFocusId)) settingsButton.requestFocus();
        else appsButton.requestFocus();
    }

    private void addFavoriteRows(LinearLayout dock, LinearLayout.LayoutParams layout,
            List<AppCatalog.App> pinned, String previousFocusId) {
        ScrollView scroll = new ScrollView(this);
        favoriteScroll = scroll;
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setFocusable(false);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        addScrollingTiles(dock, layout, scroll);

        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setClipChildren(false);
        scroll.addView(rows, new ScrollView.LayoutParams(-1, -2));

        List<Tile> tiles = new ArrayList<>();
        Tile previousFocus = null;
        for (int first = 0; first < pinned.size(); first += COLUMNS) {
            LinearLayout row = new LinearLayout(this);
            row.setClipChildren(false);
            LinearLayout.LayoutParams rowLayout = new LinearLayout.LayoutParams(-1, cardHeight);
            if (first > 0) rowLayout.topMargin = gap;
            rows.addView(row, rowLayout);

            for (int index = first; index < Math.min(first + COLUMNS, pinned.size()); index++) {
                AppCatalog.App app = pinned.get(index);
                Tile tile = new Tile();
                tile.bind(app, false);
                tile.setId(View.generateViewId());
                tile.setFocusable(true);
                if (moving == null) {
                    tile.setOnClickListener(v -> {
                        if (moving == null) launchApp(app);
                    });
                    tile.setOnLongClickListener(v -> {
                        startMove(app);
                        return true;
                    });
                } else if (index == moving.position) {
                    tile.showMoveGuides(moving);
                }
                tile.setOnFocusChangeListener((v, focused) -> {
                    if (focused) homeFocusId = app.id();
                });
                LinearLayout.LayoutParams tileLayout = new LinearLayout.LayoutParams(cardWidth, -1);
                if (index > first) tileLayout.setMarginStart(gap);
                row.addView(tile, tileLayout);
                tiles.add(tile);
                favoriteTiles.put(app.id(), tile);
                if (app.id().equals(previousFocusId)) previousFocus = tile;
            }
        }

        int firstRowSize = Math.min(COLUMNS, tiles.size());
        appsButton.setNextFocusDownId(tiles.get(firstRowSize - 1).getId());
        settingsButton.setNextFocusDownId(tiles.get(Math.max(0, firstRowSize - 2)).getId());
        notificationsButton.setNextFocusDownId(tiles.get(Math.max(0, firstRowSize - 3)).getId());
        networkButton.setNextFocusDownId(tiles.get(Math.max(0, firstRowSize - 4)).getId());
        for (int index = 0; index < tiles.size(); index++) {
            Tile tile = tiles.get(index);
            if (index >= COLUMNS) tile.setNextFocusUpId(tiles.get(index - COLUMNS).getId());
            else if (index == firstRowSize - 1) tile.setNextFocusUpId(appsButton.getId());
            else if (index == firstRowSize - 2) tile.setNextFocusUpId(settingsButton.getId());
            else if (index == firstRowSize - 3) tile.setNextFocusUpId(notificationsButton.getId());
            else tile.setNextFocusUpId(networkButton.getId());
            int nextRow = (index / COLUMNS + 1) * COLUMNS;
            if (nextRow < tiles.size()) {
                int nextTile = Math.min(index + COLUMNS, tiles.size() - 1);
                tile.setNextFocusDownId(tiles.get(nextTile).getId());
            }
        }

        if (previousFocus == null) focusHomeToolbar(previousFocusId);
        else previousFocus.requestFocus();
    }

    private void showGrid() {
        FrameLayout layer = new FrameLayout(this);
        catalogPanel = layer;
        layer.setBackgroundColor(0xff101622);
        layer.addView(createWallpaper(), fillFrame());
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(0xcc0f1422);
        panel.setClipChildren(false);
        panel.setClipToPadding(false);
        panel.setPadding(inset, dp(24), inset, dp(21));
        layer.addView(panel, fillFrame());
        content.addView(layer, fillFrame());

        LinearLayout toolbar = addToolbar(panel, R.string.all_apps, 29);
        Button filter = new Button(this);
        filter.setId(View.generateViewId());
        filter.setText(R.string.app_filter);
        filter.setTextSize(13);
        filter.setAllCaps(false);
        filter.setTextColor(MUTED_COLOR);
        filter.setMinHeight(0);
        filter.setPadding(dp(14), 0, dp(14), 0);
        filter.setStateListAnimator(null);
        filter.setBackground(interactiveBackground(20));
        filter.setOnClickListener(v -> showFilter());
        toolbar.addView(filter, new LinearLayout.LayoutParams(-2, dp(34)));
        List<AppCatalog.App> listed = apps;
        if (!showMobileApps) {
            listed = new ArrayList<>();
            for (AppCatalog.App app : apps) {
                if (app.supportsTv()) listed.add(app);
            }
        }

        LinearLayout.LayoutParams gridPosition = new LinearLayout.LayoutParams(-1, 0, 1);
        gridPosition.topMargin = dp(12);
        if (listed.isEmpty()) {
            TextView empty = label(getString(appsLoaded ? R.string.no_apps : R.string.loading),
                    17, MUTED_COLOR);
            panel.addView(empty, gridPosition);
            addHint(panel, R.string.back_hint);
            filter.requestFocus();
            return;
        }

        addGrid(panel, gridPosition, listed, filter);
        addHint(panel, R.string.app_menu_hint);
    }

    private LinearLayout addToolbar(LinearLayout panel, int titleId, int titleSize) {
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(header, new LinearLayout.LayoutParams(-1, -2));
        TextView title = label(getString(titleId), titleSize, TEXT_COLOR);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));

        return header;
    }

    private ImageButton addIconButton(LinearLayout parent, int icon, int description,
            int marginStart, View.OnClickListener onClick) {
        ImageButton button = new ImageButton(this);
        button.setId(View.generateViewId());
        button.setImageResource(icon);
        button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        button.setContentDescription(getString(description));
        button.setImageTintList(new ColorStateList(
                new int[][] {{android.R.attr.state_focused}, {}},
                new int[] {ACCENT, TEXT_COLOR}));
        button.setPadding(0, 0, 0, 0);
        button.setStateListAnimator(null);
        button.setBackground(interactiveBackground(12));
        button.setOnClickListener(onClick);
        parent.addView(button, toolbarIconPosition(marginStart));
        return button;
    }

    private LinearLayout.LayoutParams toolbarIconPosition(int marginStart) {
        int size = dp(TOOLBAR_ICON_SIZE);
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(size, size);
        position.setMarginStart(dp(marginStart));
        return position;
    }

    private void addGrid(LinearLayout panel, LinearLayout.LayoutParams layout,
            List<AppCatalog.App> listed, Button toolbarButton) {
        CatalogGrid items = new CatalogGrid();
        grid = items;
        items.setId(View.generateViewId());
        items.setNextFocusUpId(toolbarButton.getId());
        toolbarButton.setNextFocusDownId(items.getId());
        items.setNumColumns(COLUMNS);
        items.setColumnWidth(cardWidth);
        items.setHorizontalSpacing(gap);
        items.setVerticalSpacing(gap);
        items.setStretchMode(GridView.NO_STRETCH);
        items.setGravity(Gravity.START);
        items.setSelector(new ColorDrawable(Color.TRANSPARENT));
        items.setVerticalScrollBarEnabled(false);
        items.setOverScrollMode(View.OVER_SCROLL_NEVER);
        items.setAdapter(new GridAdapter(listed));
        items.setOnItemClickListener((parent, view, position, id) -> {
            if (gridOpen) launchApp(listed.get(position));
        });
        items.setOnItemLongClickListener((parent, view, position, id) -> {
            showAppMenu(listed.get(position), KeyEvent.KEYCODE_UNKNOWN);
            return true;
        });
        items.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                gridFocusId = listed.get(position).id();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        addScrollingTiles(panel, layout, items);

        int position = 0;
        for (int i = 0; i < listed.size(); i++) {
            if (listed.get(i).id().equals(gridFocusId)) {
                position = i;
                break;
            }
        }
        items.requestFocus();
        items.setSelection(position);
    }

    private void showFilter() {
        if (!gridOpen) return;
        List<PanelOption> choices = new ArrayList<>();
        choices.add(new PanelOption(getString(R.string.tv_only), () -> setMobileFilter(false)));
        choices.add(new PanelOption(getString(R.string.tv_and_mobile), () -> setMobileFilter(true)));
        showPanel(getString(R.string.app_filter), choices, showMobileApps ? 1 : 0,
                KeyEvent.KEYCODE_UNKNOWN);
    }

    private void setMobileFilter(boolean showMobile) {
        if (showMobile == showMobileApps) return;
        showMobileApps = showMobile;
        preferences.edit().putBoolean(SHOW_MOBILE_APPS, showMobileApps).apply();
        renderScreen();
    }

    private void showAppMenu(AppCatalog.App app, int openingKey) {
        if (!gridOpen) return;
        int favoriteAction = favorites.contains(app) ? R.string.remove_favorite : R.string.add_favorite;
        List<PanelOption> actions = new ArrayList<>();
        actions.add(new PanelOption(getString(R.string.open_app), () -> launchApp(app)));
        actions.add(new PanelOption(getString(favoriteAction), () -> toggleFavorite(app)));
        actions.add(new PanelOption(getString(R.string.app_info),
                () -> showPackageScreen(app, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)));
        if (!app.builtIn) {
            actions.add(new PanelOption(getString(R.string.uninstall_app),
                    () -> showPackageScreen(app, Intent.ACTION_DELETE)));
        }
        showPanel(app.label, actions, -1, openingKey);
    }

    private void showPanel(String title, List<PanelOption> options, int checked, int openingKey) {
        Dialog dialog = createSideDialog(openingKey, null);
        if (dialog == null) return;
        LinearLayout body = setSideContent(dialog, title, Gravity.CENTER_VERTICAL);
        Button initialFocus = null;
        for (int i = 0; i < options.size(); i++) {
            PanelOption option = options.get(i);
            Button button = new Button(this);
            button.setText(i == checked ? "\u2713  " + option.label : option.label);
            button.setTextColor(i == checked ? ACCENT : TEXT_COLOR);
            button.setTextSize(16);
            button.setAllCaps(false);
            button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            button.setPadding(dp(15), dp(8), dp(15), dp(8));
            button.setMinHeight(dp(47));
            button.setStateListAnimator(null);
            button.setBackground(interactiveBackground(12));
            button.setOnClickListener(v -> {
                dialog.dismiss();
                option.action.run();
            });
            LinearLayout.LayoutParams buttonPosition = new LinearLayout.LayoutParams(-1, -2);
            if (i > 0) buttonPosition.topMargin = dp(8);
            body.addView(button, buttonPosition);
            if (i == Math.max(0, checked)) initialFocus = button;
        }
        displaySideDialog(dialog);
        if (initialFocus != null) initialFocus.requestFocus();
    }

    private void showNotifications() {
        Dialog dialog = createSideDialog(KeyEvent.KEYCODE_UNKNOWN,
                () -> LauncherNotifications.observe(null));
        if (dialog == null) return;
        LinearLayout body = setSideContent(dialog, getString(R.string.notifications), Gravity.TOP);
        LinearLayout entries = new LinearLayout(this);
        entries.setOrientation(LinearLayout.VERTICAL);
        body.addView(entries, new LinearLayout.LayoutParams(-1, -2));
        Runnable refresh = () -> {
            if (activeDialog == dialog && dialog.isShowing()) updateNotifications(dialog, entries);
        };
        LauncherNotifications.observe(refresh);
        displaySideDialog(dialog);
        refresh.run();
        LauncherNotifications.reconnect(this);
    }

    private void updateNotifications(Dialog dialog, LinearLayout entries) {
        View focus = dialog.getCurrentFocus();
        Object selectedKey = focus == null ? null : focus.getTag();
        entries.removeAllViews();
        if (!LauncherNotifications.hasAccess(this)) {
            addNotificationStatus(entries, R.string.notification_access_message);
            ImageButton access = addIconButton(entries, R.drawable.toolbar_bell,
                    R.string.notification_access, 0, v -> {
                        try {
                            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                            dialog.dismiss();
                        } catch (ActivityNotFoundException | SecurityException error) {
                            notifyUser(getString(R.string.notification_access_unavailable));
                        }
                    });
            access.requestFocus();
            return;
        }
        StatusBarNotification[] notifications = LauncherNotifications.active();
        if (notifications == null || notifications.length == 0) {
            addNotificationStatus(entries, notifications == null
                    ? R.string.notifications_connecting : R.string.notifications_empty);
            return;
        }
        View initialFocus = null;
        for (StatusBarNotification notification : notifications) {
            View card = notificationCard(dialog, notification);
            LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(-1, -2);
            if (entries.getChildCount() != 0) position.topMargin = dp(8);
            entries.addView(card, position);
            if (initialFocus == null || notification.getKey().equals(selectedKey)) initialFocus = card;
        }
        if (initialFocus != null) initialFocus.requestFocus();
    }

    private void addNotificationStatus(LinearLayout entries, int textId) {
        TextView status = label(getString(textId), 16, MUTED_COLOR);
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(-1, -2);
        position.bottomMargin = dp(14);
        entries.addView(status, position);
    }

    private View notificationCard(Dialog dialog, StatusBarNotification item) {
        String appName = item.getPackageName();
        try {
            PackageManager packages = getPackageManager();
            appName = packages.getApplicationLabel(packages.getApplicationInfo(appName, 0)).toString();
        } catch (PackageManager.NameNotFoundException ignored) {
            // Some packages that post notifications aren't visible in the launcher catalog.
        }
        Notification notification = item.getNotification();
        Bundle extras = notification.extras;
        CharSequence title = extras == null ? null : extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = extras == null ? null : extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (TextUtils.isEmpty(text) && extras != null) {
            text = extras.getCharSequence(Notification.EXTRA_TEXT);
        }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(10), dp(15), dp(10));
        card.setBackground(interactiveBackground(12));
        card.setTag(item.getKey());
        card.setFocusable(true);
        card.addView(notificationLine(appName, 13, MUTED_COLOR, 1));
        if (!TextUtils.isEmpty(title)) {
            TextView heading = notificationLine(title, 16, TEXT_COLOR, 2);
            heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            card.addView(heading);
        }
        if (!TextUtils.isEmpty(text)) card.addView(notificationLine(text, 14, MUTED_COLOR, 4));
        PendingIntent action = notification.contentIntent;
        if (action != null) {
            card.setOnClickListener(v -> {
                try {
                    action.send();
                    dialog.dismiss();
                } catch (PendingIntent.CanceledException | SecurityException error) {
                    notifyUser(getString(R.string.notification_open_error));
                }
            });
        }
        return card;
    }

    private TextView notificationLine(CharSequence text, int size, int color, int maxLines) {
        TextView line = label(text.toString(), size, color);
        line.setMaxLines(maxLines);
        line.setEllipsize(TextUtils.TruncateAt.END);
        return line;
    }

    private Dialog createSideDialog(int openingKey, Runnable onDismiss) {
        if (activeDialog != null) return null;
        Dialog dialog = new SideDialog(openingKey);
        activeDialog = dialog;
        dialog.setOnDismissListener(ignored -> {
            if (activeDialog == dialog) activeDialog = null;
            if (onDismiss != null) onDismiss.run();
        });
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        if (!animationsEnabled()) window.setWindowAnimations(0);
        return dialog;
    }

    private LinearLayout setSideContent(Dialog dialog, String title, int gravity) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFocusable(false);
        scroll.setVerticalScrollBarEnabled(false);
        GradientDrawable rail = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xff272437, 0xff151b2a});
        int radius = dp(26);
        rail.setCornerRadii(new float[] {radius, radius, 0, 0, 0, 0, radius, radius});
        rail.setStroke(dp(1), 0x77917f9d);
        scroll.setBackground(rail);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(gravity);
        body.setPadding(dp(26), dp(24), dp(26), dp(24));
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        TextView heading = label(title, 28, TEXT_COLOR);
        heading.setMaxLines(2);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams headingPosition = new LinearLayout.LayoutParams(-1, -2);
        headingPosition.bottomMargin = dp(22);
        body.addView(heading, headingPosition);
        dialog.setContentView(scroll);
        return body;
    }

    private void displaySideDialog(Dialog dialog) {
        dialog.show();
        dialog.getWindow().setLayout(Math.min(dp(410), Math.round(content.getWidth() * 0.43f)), -1);
    }

    private void showPackageScreen(AppCatalog.App app, String action) {
        try {
            startActivity(new Intent(action, Uri.fromParts("package", app.id(), null)));
        } catch (ActivityNotFoundException | SecurityException error) {
            notifyUser(getString(R.string.app_action_error, app.label));
        }
    }

    private void toggleFavorite(AppCatalog.App app) {
        List<AppCatalog.App> pinned = gridOpen ? Collections.emptyList() : favorites.available(installed);
        boolean added = favorites.toggle(app);
        if (gridOpen && grid != null) {
            for (int i = 0; i < grid.getChildCount(); i++) {
                Tile tile = (Tile) grid.getChildAt(i);
                if (app.equals(tile.getTag())) tile.bind(app, added);
            }
        } else {
            int position = pinned.indexOf(app);
            if (position >= 0) {
                int neighbor = position + 1 < pinned.size() ? position + 1 : position - 1;
                homeFocusId = neighbor >= 0 ? pinned.get(neighbor).id() : null;
            }
            renderScreen();
        }
        notifyUser(getString(added ? R.string.added : R.string.removed, app.label));
    }

    private void launchApp(AppCatalog.App app) {
        try {
            startActivity(app.launchIntent());
        } catch (ActivityNotFoundException | SecurityException error) {
            notifyUser(getString(R.string.launch_error, app.label));
            loadApps(false);
        }
    }

    private void notifyUser(String text) {
        if (message != null) message.cancel();
        message = Toast.makeText(this, text, Toast.LENGTH_SHORT);
        message.show();
    }

    private void addScrollingTiles(LinearLayout parent, LinearLayout.LayoutParams layout,
            ViewGroup viewport) {
        int side = dp(8);
        layout.setMarginStart(-side);
        layout.setMarginEnd(-side);
        viewport.setPaddingRelative(side, dp(4), side, dp(4));
        viewport.setClipToPadding(false);
        viewport.setClipChildren(false);
        viewport.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) {
                v.setClipBounds(new Rect(0, 0, r - l, b - t));
            }
        });

        FrameLayout frame = new FrameLayout(this);
        frame.setClipChildren(false);
        frame.addView(viewport, fillFrame());
        TileScrollbar bar = new TileScrollbar();
        FrameLayout.LayoutParams barLayout = new FrameLayout.LayoutParams(dp(3), -1, Gravity.END);
        barLayout.topMargin = dp(4);
        barLayout.bottomMargin = dp(4);
        barLayout.setMarginEnd(-dp(4));
        frame.addView(bar, barLayout);
        parent.addView(frame, layout);

        Runnable update = () -> updateScrollbar(viewport, bar);
        viewport.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> v.post(update));
        if (viewport instanceof GridView) {
            ((GridView) viewport).setOnScrollListener(new AbsListView.OnScrollListener() {
                @Override public void onScrollStateChanged(AbsListView view, int state) {}

                @Override public void onScroll(AbsListView view, int first, int visible, int total) {
                    update.run();
                }
            });
        } else {
            viewport.setOnScrollChangeListener((v, x, y, oldX, oldY) -> update.run());
        }
    }

    private void updateScrollbar(ViewGroup viewport, TileScrollbar bar) {
        int visibleHeight = viewport.getHeight() - viewport.getPaddingTop() - viewport.getPaddingBottom();
        if (viewport.getChildCount() == 0 || visibleHeight <= 0) {
            bar.setScroll(0, 0, 0);
        } else if (viewport instanceof CatalogGrid) {
            CatalogGrid items = (CatalogGrid) viewport;
            bar.setScroll(items.contentHeight(), visibleHeight, items.scrollOffset());
        } else {
            bar.setScroll(viewport.getChildAt(0).getHeight(), visibleHeight, viewport.getScrollY());
        }
    }

    private TextView addHint(LinearLayout parent, int textId) {
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(-1, -2);
        position.topMargin = dp(9);
        TextView hint = label(getString(textId), 13, MUTED_COLOR);
        parent.addView(hint, position);
        return hint;
    }

    private TextView label(String text, int size, int color) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setIncludeFontPadding(false);
        return label;
    }

    private Drawable appIcon(AppCatalog.App app) {
        Drawable.ConstantState cached = icons.get(app.id());
        if (cached != null) return cached.newDrawable(getResources());
        try {
            Drawable icon = getPackageManager().getActivityIcon(app.component);
            Drawable.ConstantState state = icon.getConstantState();
            if (state != null) icons.put(app.id(), state);
            return icon;
        } catch (PackageManager.NameNotFoundException missing) {
            return getPackageManager().getDefaultActivityIcon();
        }
    }

    private GradientDrawable surface(int fill, int edge, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(2), edge);
        return shape;
    }

    private Drawable interactiveBackground(int radius) {
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[] {android.R.attr.state_focused},
                surface(0xff323045, ACCENT, radius));
        background.addState(new int[] {android.R.attr.state_selected},
                surface(0xff323045, ACCENT, radius));
        background.addState(new int[0], surface(0xe31b2335, 0x5074809a, radius));
        return background;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private FrameLayout.LayoutParams fillFrame() {
        return new FrameLayout.LayoutParams(-1, -1);
    }

    private static final class FavoriteMove {
        final List<AppCatalog.App> order;
        final float tileScale;
        int position;

        FavoriteMove(List<AppCatalog.App> order, int position, float tileScale) {
            this.order = order;
            this.position = position;
            this.tileScale = tileScale;
        }

        int destination(int key) {
            int column = position % COLUMNS;
            switch (key) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    return column == 0 ? position : position - 1;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    return column == COLUMNS - 1 || position == order.size() - 1
                            ? position : position + 1;
                case KeyEvent.KEYCODE_DPAD_UP:
                    return position < COLUMNS ? position : position - COLUMNS;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    int nextRow = position - column + COLUMNS;
                    return nextRow >= order.size() ? position : Math.min(position + COLUMNS, order.size() - 1);
                default:
                    return position;
            }
        }
    }

    private static final class PanelOption {
        final String label;
        final Runnable action;

        PanelOption(String label, Runnable action) {
            this.label = label;
            this.action = action;
        }
    }

    private final class SideDialog extends Dialog {
        private final int openingKey;
        private boolean heldKeyPending;

        SideDialog(int openingKey) {
            super(LauncherActivity.this, R.style.SidePanelDialog);
            this.openingKey = openingKey;
            heldKeyPending = openingKey != KeyEvent.KEYCODE_UNKNOWN;
        }

        @Override public boolean dispatchKeyEvent(KeyEvent event) {
            if (heldKeyPending && event.getKeyCode() == openingKey) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    heldKeyPending = false;
                } else {
                    if (event.getAction() == KeyEvent.ACTION_UP) heldKeyPending = false;
                    return true;
                }
            }
            return super.dispatchKeyEvent(event);
        }
    }

    private final class CatalogGrid extends GridView {
        private static final int ROW_SCROLL_MS = 220;
        private static final int MAX_SCROLL_MS = 640;
        private ValueAnimator selectionScroll;
        private int pendingPosition = INVALID_POSITION;

        CatalogGrid() {
            super(LauncherActivity.this);
        }

        @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
            boolean vertical = keyCode == KeyEvent.KEYCODE_DPAD_UP
                    || keyCode == KeyEvent.KEYCODE_DPAD_DOWN;
            boolean horizontal = keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                    || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT;
            if (getChildCount() == 0 || !animationsEnabled()
                    || (!vertical && !(horizontal && selectionScroll != null))) {
                return super.onKeyDown(keyCode, event);
            }

            int position = selectionScroll == null ? getSelectedItemPosition() : pendingPosition;
            if (position == INVALID_POSITION) return super.onKeyDown(keyCode, event);
            int next = nextPosition(position, keyCode);
            if (next == position) {
                return selectionScroll != null || super.onKeyDown(keyCode, event);
            }

            int offset = scrollOffset();
            int extent = getHeight() - getPaddingTop() - getPaddingBottom();
            int rowTop = next / COLUMNS * (cardHeight + gap);
            int destination = Math.min(offset, rowTop);
            destination = Math.max(destination, rowTop + cardHeight - extent);
            destination = Math.max(0, Math.min(destination, contentHeight() - extent));
            if (destination == offset && selectionScroll == null) {
                return super.onKeyDown(keyCode, event);
            }

            boolean retargeting = selectionScroll != null;
            clearPress();
            cancelSelectionScroll();
            if (destination == offset) {
                setSelection(next);
                return true;
            }
            pendingPosition = next;
            ValueAnimator scroll = ValueAnimator.ofInt(offset, destination);
            selectionScroll = scroll;
            float distanceInRows = Math.abs(destination - offset) / (float) (cardHeight + gap);
            int duration = Math.round(distanceInRows * ROW_SCROLL_MS);
            scroll.setDuration(Math.max(ROW_SCROLL_MS, Math.min(MAX_SCROLL_MS, duration)));
            scroll.setInterpolator(retargeting ? new DecelerateInterpolator(0.75f)
                    : new AccelerateDecelerateInterpolator());
            scroll.addUpdateListener(animation -> {
                if (getChildCount() == 0) return;
                int delta = (Integer) animation.getAnimatedValue() - scrollOffset();
                if (delta != 0) scrollListBy(delta);
            });
            scroll.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    if (selectionScroll != animation) return;
                    selectionScroll = null;
                    pendingPosition = INVALID_POSITION;
                    // The row is visible here, so changing selection preserves its position.
                    setSelection(next);
                }
            });
            scroll.start();
            return true;
        }

        private int nextPosition(int position, int keyCode) {
            int row = position / COLUMNS;
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                return row > 0 ? position - COLUMNS : position;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                return row < (getCount() - 1) / COLUMNS
                        ? Math.min(position + COLUMNS, getCount() - 1) : position;
            }
            int direction = keyCode == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
            if (getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) direction = -direction;
            int candidate = position + direction;
            return candidate >= 0 && candidate < getCount() && candidate / COLUMNS == row
                    ? candidate : position;
        }

        private int contentHeight() {
            int rows = (getCount() + COLUMNS - 1) / COLUMNS;
            return rows * (cardHeight + gap) - gap;
        }

        private int scrollOffset() {
            return getFirstVisiblePosition() / COLUMNS * (cardHeight + gap)
                    + getPaddingTop() - getChildAt(0).getTop();
        }

        private void cancelSelectionScroll() {
            ValueAnimator scroll = selectionScroll;
            selectionScroll = null;
            pendingPosition = INVALID_POSITION;
            if (scroll != null) scroll.cancel();
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) cancelSelectionScroll();
            return super.onTouchEvent(event);
        }

        @Override protected void onDetachedFromWindow() {
            cancelSelectionScroll();
            super.onDetachedFromWindow();
        }
    }

    private final class GridAdapter extends BaseAdapter {
        private final List<AppCatalog.App> entries;

        GridAdapter(List<AppCatalog.App> entries) {
            this.entries = entries;
        }

        @Override public int getCount() { return entries.size(); }
        @Override public AppCatalog.App getItem(int position) { return entries.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View recycled, ViewGroup parent) {
            Tile tile = recycled == null ? new Tile() : (Tile) recycled;
            if (recycled == null) tile.setLayoutParams(new AbsListView.LayoutParams(cardWidth, cardHeight));
            AppCatalog.App app = getItem(position);
            tile.bind(app, favorites.contains(app));
            return tile;
        }
    }

    private final class TileScrollbar extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float fraction;
        private float visiblePortion;

        TileScrollbar() {
            super(LauncherActivity.this);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setVisibility(INVISIBLE);
        }

        void setScroll(int total, int extent, int offset) {
            int range = total - extent;
            if (range <= 0) {
                setVisibility(INVISIBLE);
                return;
            }
            visiblePortion = (float) extent / total;
            fraction = Math.max(0f, Math.min(1f, (float) offset / range));
            setVisibility(VISIBLE);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float radius = getWidth() / 2f;
            float length = Math.min(getHeight(), Math.max(dp(20), getHeight() * visiblePortion));
            float top = (getHeight() - length) * fraction;
            paint.setColor(0x50677897);
            canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, paint);
            paint.setColor(0xd9ffc8d9);
            canvas.drawRoundRect(0, top, getWidth(), top + length, radius, radius, paint);
        }
    }

    private final class Tile extends FrameLayout {
        private final ImageView icon;
        private final TextView name;
        private final TextView star;
        private ObjectAnimator pulse;
        private ObjectAnimator slide;
        private boolean scaled;

        Tile() {
            super(LauncherActivity.this);
            setBackground(interactiveBackground(14));
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);

            LinearLayout stack = new LinearLayout(LauncherActivity.this);
            stack.setOrientation(LinearLayout.VERTICAL);
            stack.setGravity(Gravity.CENTER);
            stack.setPadding(dp(7), dp(3), dp(7), dp(3));
            stack.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            addView(stack, fillFrame());

            icon = new ImageView(LauncherActivity.this);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int iconSize = Math.min(dp(45), Math.round(cardHeight * 0.45f));
            stack.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));
            name = label("", 14, TEXT_COLOR);
            name.setGravity(Gravity.CENTER);
            name.setSingleLine();
            name.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams namePosition = new LinearLayout.LayoutParams(-1, -2);
            namePosition.topMargin = dp(5);
            stack.addView(name, namePosition);

            star = label("★", 13, ACCENT);
            star.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            FrameLayout.LayoutParams starPosition = new FrameLayout.LayoutParams(-2, -2,
                    Gravity.END | Gravity.TOP);
            starPosition.topMargin = dp(7);
            starPosition.setMarginEnd(dp(8));
            addView(star, starPosition);
        }

        void bind(AppCatalog.App app, boolean pinned) {
            if (!app.equals(getTag())) {
                setTag(app);
                icon.setImageDrawable(appIcon(app));
                name.setText(app.label);
            }
            star.setVisibility(pinned ? View.VISIBLE : View.GONE);
            setContentDescription(pinned
                    ? getString(R.string.favorite_accessibility, app.label) : app.label);
        }

        void showMoveGuides(FavoriteMove move) {
            animate().cancel();
            if (pulse != null) pulse.cancel();
            addMoveGuide(move, KeyEvent.KEYCODE_DPAD_LEFT, "←", Gravity.LEFT | Gravity.CENTER_VERTICAL);
            addMoveGuide(move, KeyEvent.KEYCODE_DPAD_RIGHT, "→", Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            addMoveGuide(move, KeyEvent.KEYCODE_DPAD_UP, "↑", Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            addMoveGuide(move, KeyEvent.KEYCODE_DPAD_DOWN, "↓", Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        }

        private void addMoveGuide(FavoriteMove move, int key, String glyph, int gravity) {
            if (move.destination(key) == move.position) return;
            TextView arrow = label(glyph, 10, 0xff241a2c);
            arrow.setGravity(Gravity.CENTER);
            arrow.setBackground(surface(ACCENT, ACCENT, 11));
            arrow.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(dp(14), dp(14), gravity);
            position.setMargins(dp(4), dp(2), dp(4), dp(2));
            addView(arrow, position);
        }

        @Override public void setSelected(boolean selected) {
            super.setSelected(selected);
            updateFocusMotion();
        }

        @Override protected void onFocusChanged(boolean focused, int direction, Rect previouslyFocusedRect) {
            super.onFocusChanged(focused, direction, previouslyFocusedRect);
            updateFocusMotion();
        }

        @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
            super.onWindowFocusChanged(hasWindowFocus);
            updateFocusMotion();
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            updateFocusMotion();
        }

        @Override protected void onDetachedFromWindow() {
            animate().cancel();
            if (pulse != null) pulse.cancel();
            if (slide != null) slide.cancel();
            scaled = false;
            setScaleX(1f);
            setScaleY(1f);
            setTranslationX(0);
            setTranslationY(0);
            setTranslationZ(0);
            super.onDetachedFromWindow();
        }

        private void updateFocusMotion() {
            boolean focused = isAttachedToWindow() && hasWindowFocus() && (isFocused() || isSelected());
            if (focused == scaled) return;
            scaled = focused;
            animate().cancel();
            if (pulse != null) pulse.cancel();
            setTranslationZ(focused ? dp(5) : 0);

            float scale = focused && animationsEnabled() ? FOCUSED_SCALE : 1f;
            if (moving != null || !animationsEnabled()) {
                if (focused && moving != null) scale = moving.tileScale;
                setScaleX(scale);
                setScaleY(scale);
                return;
            }
            animate().scaleX(scale).scaleY(scale).setDuration(155)
                    .setInterpolator(new DecelerateInterpolator()).start();
            if (!focused) return;

            pulse = ObjectAnimator.ofPropertyValuesHolder(this,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, FOCUSED_SCALE, PULSE_SCALE, FOCUSED_SCALE),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, FOCUSED_SCALE, PULSE_SCALE, FOCUSED_SCALE));
            pulse.setDuration(2400);
            pulse.setStartDelay(180);
            pulse.setRepeatCount(ValueAnimator.INFINITE);
            pulse.setInterpolator(new AccelerateDecelerateInterpolator());
            pulse.start();
        }

        void animateFrom(int[] previousLocation) {
            int[] currentLocation = new int[2];
            getLocationOnScreen(currentLocation);
            int dx = previousLocation[0] - currentLocation[0];
            int dy = previousLocation[1] - currentLocation[1];
            if (dx == 0 && dy == 0) return;
            setTranslationX(dx);
            setTranslationY(dy);
            slide = ObjectAnimator.ofPropertyValuesHolder(this,
                    PropertyValuesHolder.ofFloat(View.TRANSLATION_X, dx, 0),
                    PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, dy, 0));
            slide.setDuration(230);
            slide.setInterpolator(new DecelerateInterpolator());
            slide.start();
        }
    }
}
