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
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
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
import android.view.WindowManager;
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
import android.widget.Switch;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

public final class LauncherActivity extends Activity {
    private static final int COLUMNS = 5;
    private static final String SHOW_MOBILE_APPS = "show_mobile_apps";
    private static final String HOME_NOTIFICATIONS = "notifications";
    private static final String HOME_SETTINGS = "settings";
    private static final String HOME_NETWORK = "network";
    private static final String HOME_ADD_FAVORITE = "add-favorite";
    private static final String SHOW_NETWORK = "toolbar_show_network";
    private static final String SHOW_NOTIFICATIONS = "toolbar_show_notifications";
    private static final String SHOW_VPN = "toolbar_show_vpn";
    private static final int TOOLBAR_ICON_SIZE = 44;
    private static final int HOME_CONTROL_HEIGHT = 48;
    private static final int CATALOG_TRANSITION_MS = 260;
    private static final int FAVORITE_FLIGHT_MS = 280;
    private static final long VPN_STATUS_CHECK_MS = 1000;
    private static final int TEXT_COLOR = 0xfffcf5f8;
    private static final int MUTED_COLOR = 0xffd0c8d3;
    private static final float FOCUSED_SCALE = 1.045f;
    private static final int TILE_CORNER_RADIUS_DP = 14;
    private static final float SIDE_PANEL_WIDTH = 0.32f;
    private static final float SIDE_PANEL_RIGHT_MARGIN = 0.03f;
    private static final float SIDE_PANEL_VERTICAL_MARGIN = 0.032f;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final Map<String, AppCatalog.App> installed = new HashMap<>();
    private final Map<String, Tile> favoriteTiles = new HashMap<>();
    private View favoritePickerTile;
    private final LruCache<String, Drawable.ConstantState> icons = new LruCache<>(64);
    private final LruCache<String, Integer> favoriteColors = new LruCache<>(64);
    private final LruCache<Integer, Bitmap> wallpaperThumbnails = new LruCache<>(4);
    private final Runnable held = this::performHeldAction;
    private final Runnable refreshNetwork = this::updateNetworkIndicator;
    private final Runnable refreshVpn = this::refreshVpnIndicator;
    private final ConnectivityManager.NetworkCallback networkCallback = statusCallback();
    private final ConnectivityManager.NetworkCallback vpnCallback = statusCallback();

    private ConnectivityManager.NetworkCallback statusCallback() {
        return new ConnectivityManager.NetworkCallback() {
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
    }
    private final BroadcastReceiver packageChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_PACKAGE_REMOVED.equals(intent.getAction())
                    && intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return;
            if (intent.getData() != null) {
                String packageName = intent.getData().getSchemeSpecificPart();
                icons.remove(packageName);
                favoriteColors.remove(packageName);
            }
            loadApps(true);
        }
    };

    private FrameLayout content;
    private ImageView wallpaperView;
    private View wallpaperShade;
    private LauncherAppearance.Wallpaper shownWallpaper;
    private LinearLayout homeDock;
    private FrameLayout catalogPanel;
    private View catalogBackdrop;
    private LinearLayout catalogHeader;
    private LinearLayout catalogBody;
    private LinearLayout catalogTray;
    private ValueAnimator catalogTransition;
    private float catalogProgress;
    private Tile flyingFavorite;
    private Tile favoriteLanding;
    private boolean changingFavorite;
    private CatalogGrid grid;
    private ImageButton notificationsButton;
    private ImageButton settingsButton;
    private ImageButton networkButton;
    private ImageView vpnIndicator;
    private ConnectivityManager connectivity;
    private Dialog activeDialog;
    private SettingsMenu settingsMenu;
    private SharedPreferences preferences;
    private Favorites favorites;
    private LauncherAppearance appearance;
    private List<AppCatalog.App> apps = Collections.emptyList();
    private boolean appsLoaded;
    private boolean gridOpen;
    private boolean openingCatalog;
    private boolean closingCatalog;
    private boolean selectingFavorite;
    private boolean returnHomeAfterFavoriteSelection;
    private boolean showMobileApps;
    private String homeFocusId;
    private String gridFocusId;
    private int loadGeneration;
    private int inset;
    private int gap;
    private int cardWidth;
    private int cardHeight;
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
        appearance = new LauncherAppearance(preferences);
        showMobileApps = preferences.getBoolean(SHOW_MOBILE_APPS, false);
        if (state != null) {
            gridOpen = state.getBoolean("grid");
            selectingFavorite = gridOpen && state.getBoolean("selectingFavorite");
            returnHomeAfterFavoriteSelection = state.getBoolean("returnHomeAfterFavoriteSelection");
            homeFocusId = state.getString("homeFocus");
            gridFocusId = state.getString("gridFocus");
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(LauncherAppearance.SOLID_BACKGROUND);
        wallpaperView = new ImageView(this);
        wallpaperView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        wallpaperView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(wallpaperView, fillFrame());
        wallpaperShade = new View(this);
        root.addView(wallpaperShade, fillFrame());
        renderWallpaper();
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
        if (connectivity != null) {
            connectivity.registerDefaultNetworkCallback(networkCallback);
            NetworkRequest vpnRequest = new NetworkRequest.Builder()
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                    .build();
            connectivity.registerNetworkCallback(vpnRequest, vpnCallback);
        }
        updateNetworkIndicator();
    }

    @Override protected void onResume() {
        super.onResume();
        hideSystemBars();
        loadApps(false);
        if (settingsMenu != null) settingsMenu.refresh();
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
            connectivity.unregisterNetworkCallback(vpnCallback);
            connectivity = null;
        }
        handler.removeCallbacks(refreshNetwork);
        handler.removeCallbacks(refreshVpn);
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (activeDialog != null) activeDialog.dismiss();
        clearFavoriteFlight();
        cancelCatalogTransition();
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
        state.putBoolean("selectingFavorite", selectingFavorite);
        state.putBoolean("returnHomeAfterFavoriteSelection", returnHomeAfterFavoriteSelection);
        state.putString("homeFocus", homeFocusId);
        state.putString("gridFocus", gridFocusId);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            if (activeDialog != null) activeDialog.dismiss();
            if (moving != null) finishMove(false, null);
            if (gridOpen) closeCatalog();
        }
    }

    @Override public void onBackPressed() {
        if (moving != null) {
            finishMove(false);
        } else if (selectingFavorite && !returnHomeAfterFavoriteSelection) {
            selectingFavorite = false;
            gridFocusId = HOME_ADD_FAVORITE;
            renderScreen();
        } else if (gridOpen) {
            closeCatalog();
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if ((openingCatalog || closingCatalog || changingFavorite)
                && (isOkKey(key)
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
            if (!selectingFavorite) handler.postDelayed(held, ViewConfiguration.getLongPressTimeout());
            return true;
        }
        if (pressedKey != key) return super.dispatchKeyEvent(event);

        if (event.getAction() == KeyEvent.ACTION_DOWN && event.isLongPress() && !selectingFavorite) {
            performHeldAction();
        } else if (event.getAction() == KeyEvent.ACTION_UP) {
            AppCatalog.App app = pressedApp;
            boolean launch = !longPressHandled && !event.isCanceled() && app.equals(focusedApp());
            clearPress();
            if (launch) activateApp(app);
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
            boolean inFavorites = getCurrentFocus() == favoriteTiles.get(pressedApp.id());
            showAppMenu(pressedApp, inFavorites, pressedKey);
        }
    }

    private void startMove(AppCatalog.App app, SettingsMenu settingsOrigin) {
        if (moving != null) return;
        List<AppCatalog.App> pinned = favorites.available(installed);
        if (pinned.size() < 2) {
            notifyUser(getString(R.string.one_favorite));
            return;
        }
        Tile tile = favoriteTiles.get(app.id());
        int position = pinned.indexOf(app);
        if (tile == null || position < 0) return;
        rememberFavoriteFocus(app.id());
        moving = new FavoriteMove(pinned, position, animationsEnabled() ? FOCUSED_SCALE : 1f,
                settingsOrigin);
        moveConfirmPressed = false;
        if (!gridOpen) setHomeActionsEnabled(false);
        if (settingsOrigin != null) settingsOrigin.dialog.hide();
        tile.requestFocus();
        tile.showMoveGuides(moving);
    }

    private void stepMove(int key) {
        int nextPosition = moving.destination(key);
        if (nextPosition == moving.position) return;
        Map<String, int[]> previousPositions = animationsEnabled()
                ? tilePositions(favoriteTiles) : Collections.emptyMap();
        AppCatalog.App app = moving.order.remove(moving.position);
        moving.order.add(nextPosition, app);
        moving.position = nextPosition;
        rememberFavoriteFocus(app.id());
        renderScreen();
        if (!previousPositions.isEmpty()) animateMovedTiles(app.id(), previousPositions);
    }

    private void animateMovedTiles(String appId, Map<String, int[]> previousPositions) {
        Tile selected = favoriteTiles.get(appId);
        ViewTreeObserver observer = content.getViewTreeObserver();
        observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                ViewTreeObserver liveObserver = observer.isAlive() ? observer : content.getViewTreeObserver();
                liveObserver.removeOnPreDrawListener(this);
                if (favoriteTiles.get(appId) != selected) return true;
                for (Map.Entry<String, int[]> entry : previousPositions.entrySet()) {
                    Tile tile = favoriteTiles.get(entry.getKey());
                    if (tile != null) tile.animateFrom(entry.getValue());
                }
                return true;
            }
        });
    }

    private void finishMove(boolean save) {
        finishMove(save, moving.settingsOrigin);
    }

    private void finishMove(boolean save, SettingsMenu settingsOrigin) {
        if (save) favorites.reorder(moving.order);
        moving = null;
        moveConfirmPressed = false;
        clearPress();
        if (settingsOrigin != null) homeFocusId = HOME_SETTINGS;
        renderScreen();
        if (settingsOrigin != null) settingsOrigin.returnFromMove();
    }

    private void rememberFavoriteFocus(String appId) {
        if (gridOpen) gridFocusId = appId;
        else homeFocusId = appId;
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
                apps = found;
                installed.clear();
                for (AppCatalog.App app : apps) installed.put(app.id(), app);
                if (changed && moving != null) {
                    finishMove(false);
                } else {
                    renderScreen();
                    if (settingsMenu != null) settingsMenu.refresh();
                }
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
    }

    private void renderScreen() {
        renderScreen(-1);
    }

    private void renderScreen(int catalogColumn) {
        if (cardWidth <= 0) return;
        clearFavoriteFlight();
        cancelCatalogTransition();
        clearCatalogViews();
        openingCatalog = false;
        closingCatalog = false;
        content.removeAllViews();
        homeDock = null;
        clearHomeViews();
        if (gridOpen) {
            catalogProgress = 1f;
            showGrid(catalogColumn);
        } else {
            showHome();
        }
    }

    private void clearHomeViews() {
        notificationsButton = null;
        settingsButton = null;
        networkButton = null;
        vpnIndicator = null;
        handler.removeCallbacks(refreshVpn);
        favoriteTiles.clear();
        favoritePickerTile = null;
    }

    private void clearCatalogViews() {
        catalogPanel = null;
        catalogBackdrop = null;
        catalogHeader = null;
        catalogBody = null;
        catalogTray = null;
        grid = null;
    }

    private boolean animationsEnabled() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
    }

    private void openCatalog(int column, boolean selectFavorite) {
        openCatalog(column, selectFavorite, null);
    }

    private void openCatalog(int column, boolean selectFavorite, Runnable afterOpening) {
        if (gridOpen || closingCatalog) return;
        gridOpen = true;
        selectingFavorite = selectFavorite;
        returnHomeAfterFavoriteSelection = selectFavorite;
        clearPress();
        View home = content.getChildAt(0);
        if (home == null || homeDock == null || !animationsEnabled()) {
            renderScreen(column);
            return;
        }
        openingCatalog = true;
        catalogProgress = 0f;
        home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        if (home instanceof ViewGroup) {
            ((ViewGroup) home).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }
        clearHomeViews();
        showGrid(column);
        catalogBackdrop.setAlpha(0f);
        catalogHeader.setAlpha(0f);
        catalogBody.setTranslationY(content.getHeight());
        moveCatalog(home, true, () -> {
            content.removeView(home);
            homeDock = null;
            openingCatalog = false;
            if (afterOpening != null) afterOpening.run();
        });
    }

    private void closeCatalog() {
        clearFavoriteFlight();
        gridOpen = false;
        selectingFavorite = false;
        returnHomeAfterFavoriteSelection = false;
        openingCatalog = false;
        clearPress();
        FrameLayout panel = catalogPanel;
        if (panel == null || !animationsEnabled()) {
            renderScreen();
            return;
        }
        closingCatalog = true;
        cancelCatalogTransition();
        panel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        panel.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        if (grid != null) grid.cancelSelectionScroll();
        for (int i = content.getChildCount() - 1; i >= 0; i--) {
            if (content.getChildAt(i) != panel) content.removeViewAt(i);
        }
        grid = null;
        clearHomeViews();
        View home = showHome();
        home.setAlpha(1f - catalogProgress);
        homeDock.setAlpha(0f);
        panel.bringToFront();
        moveCatalog(home, false, () -> {
            content.removeView(panel);
            homeDock.setAlpha(1f);
            clearCatalogViews();
            closingCatalog = false;
        });
    }

    private void moveCatalog(View home, boolean opening, Runnable onFinished) {
        View panel = catalogPanel;
        LinearLayout dock = homeDock;
        ViewTreeObserver observer = panel.getViewTreeObserver();
        observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                if (observer.isAlive()) observer.removeOnPreDrawListener(this);
                else panel.getViewTreeObserver().removeOnPreDrawListener(this);
                if (gridOpen != opening || catalogPanel != panel) return true;

                int[] dockPosition = new int[2];
                int[] favoritesPosition = new int[2];
                View homeRow = dock.getChildAt(0);
                homeRow.getLocationOnScreen(dockPosition);
                catalogTray.getLocationOnScreen(favoritesPosition);
                float distance = dockPosition[1] + homeRow.getPaddingTop()
                        - favoritesPosition[1] - catalogTray.getPaddingTop() + catalogBody.getTranslationY();
                dock.setAlpha(0f);
                float destination = opening ? 1f : 0f;
                boolean trayVisibleAtHome = homeRow.getBackground() != null;
                applyCatalogProgress(catalogProgress, distance, home, trayVisibleAtHome);
                ValueAnimator transition = ValueAnimator.ofFloat(catalogProgress, destination);
                catalogTransition = transition;
                transition.setDuration(Math.round(CATALOG_TRANSITION_MS * Math.abs(destination - catalogProgress)));
                transition.setInterpolator(new AccelerateDecelerateInterpolator());
                transition.addUpdateListener(animation ->
                        applyCatalogProgress((float) animation.getAnimatedValue(), distance, home, trayVisibleAtHome));
                transition.addListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) {
                        if (catalogTransition != animation) return;
                        catalogTransition = null;
                        onFinished.run();
                    }
                });
                transition.start();
                return true;
            }
        });
    }

    private void applyCatalogProgress(float progress, float distance, View home, boolean trayVisibleAtHome) {
        catalogProgress = progress;
        catalogBody.setTranslationY((1f - progress) * distance);
        catalogBackdrop.setAlpha(progress);
        catalogHeader.setAlpha(progress);
        catalogTray.getBackground().setAlpha(trayVisibleAtHome ? 255 : Math.round(progress * 255f));
        home.setAlpha(1f - progress);
    }

    private void cancelCatalogTransition() {
        ValueAnimator transition = catalogTransition;
        catalogTransition = null;
        if (transition != null) transition.cancel();
    }

    private void renderWallpaper() {
        LauncherAppearance.Wallpaper wallpaper = appearance.wallpaper();
        if (shownWallpaper != wallpaper) {
            wallpaperView.setImageResource(wallpaper.drawable);
            shownWallpaper = wallpaper;
        }
        int visibility = wallpaper.drawable == 0 ? View.GONE : View.VISIBLE;
        wallpaperView.setVisibility(visibility);
        wallpaperShade.setVisibility(visibility);
        wallpaperShade.setBackground(paletteGradient(GradientDrawable.Orientation.TOP_BOTTOM,
                appearance.dimming().colors));
    }

    private int accentColor() {
        return appearance.accent().color;
    }

    private int paletteColor(int original) {
        return appearance.accent().tint(original);
    }

    private int textColor() {
        return paletteColor(TEXT_COLOR);
    }

    private int mutedColor() {
        return paletteColor(MUTED_COLOR);
    }

    private GradientDrawable paletteGradient(GradientDrawable.Orientation orientation, int... originals) {
        int[] colors = new int[originals.length];
        for (int i = 0; i < originals.length; i++) colors[i] = paletteColor(originals[i]);
        return new GradientDrawable(orientation, colors);
    }

    private View showHome() {
        String previousFocusId = homeFocusId;
        FrameLayout home = new FrameLayout(this);
        home.setClipChildren(false);
        content.addView(home, fillFrame());
        addHomeClock(home);
        addHomeToolbar(home);

        LinearLayout dock = new LinearLayout(this);
        homeDock = dock;
        dock.setOrientation(LinearLayout.VERTICAL);
        dock.setClipChildren(false);
        FrameLayout.LayoutParams dockPosition = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        dockPosition.setMarginStart(inset);
        dockPosition.setMarginEnd(inset);
        dockPosition.bottomMargin = dp(16);
        home.addView(dock, dockPosition);

        List<AppCatalog.App> pinned = moving == null ? favorites.available(installed) : moving.order;
        List<View> row = addFavoriteRow(dock, pinned);
        addCatalogArrow(dock);
        List<View> actions = homeActions();
        for (int i = 0; i < actions.size(); i++) {
            View next = row.get(favoriteIndex(COLUMNS - actions.size() + i, row.size()));
            actions.get(i).setNextFocusDownId(next.getId());
        }
        for (int i = 0; i < row.size(); i++) {
            int action = Math.max(0, gridColumn(i, row.size()) - COLUMNS + actions.size());
            row.get(i).setNextFocusUpId(actions.get(action).getId());
        }

        View focus = favoriteTiles.get(previousFocusId);
        if (HOME_NETWORK.equals(previousFocusId)) focus = networkButton;
        else if (HOME_NOTIFICATIONS.equals(previousFocusId)) focus = notificationsButton;
        else if (HOME_SETTINGS.equals(previousFocusId)) focus = settingsButton;
        else if (HOME_ADD_FAVORITE.equals(previousFocusId) && pinned.size() < Favorites.MAX_APPS) {
            focus = row.get(row.size() - 1);
        }
        if (focus == null || focus.getVisibility() != View.VISIBLE) focus = row.get(0);
        focus.requestFocus();
        return home;
    }

    private void addCatalogArrow(LinearLayout dock) {
        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.catalog_chevron);
        arrow.setImageTintList(ColorStateList.valueOf(accentColor()));
        arrow.setScaleType(ImageView.ScaleType.CENTER);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(dp(54), dp(28));
        position.gravity = Gravity.CENTER_HORIZONTAL;
        position.topMargin = dp(8);
        dock.addView(arrow, position);
        TextView hint = label(getString(R.string.all_apps), 13, textColor());
        hint.setGravity(Gravity.CENTER);
        hint.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        dock.addView(hint, new LinearLayout.LayoutParams(-1, -2));
    }

    private View addFavoritePickerTile(LinearLayout tray, int column) {
        boolean atHome = !gridOpen;
        ImageButton tile = new ImageButton(this);
        favoritePickerTile = tile;
        tile.setId(View.generateViewId());
        tile.setImageResource(R.drawable.favorite_add_tile);
        tile.setImageTintList(new ColorStateList(
                new int[][] {{android.R.attr.state_focused}, {}},
                new int[] {accentColor(), textColor()}));
        tile.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int iconSize = Math.min(dp(56), Math.round(cardHeight * 0.65f));
        int sidePadding = (cardWidth - iconSize) / 2;
        int verticalPadding = (cardHeight - iconSize) / 2;
        tile.setPadding(sidePadding, verticalPadding, sidePadding, verticalPadding);
        tile.setContentDescription(getString(R.string.add_favorite));
        tile.setStateListAnimator(null);
        tile.setBackground(atHome ? interactiveBackground(TILE_CORNER_RADIUS_DP)
                : interactiveBackground(TILE_CORNER_RADIUS_DP, 0xef282538, 0x799c87a6));
        tile.setFocusable(moving == null && !selectingFavorite);
        tile.setEnabled(moving == null && !selectingFavorite);
        tile.setOnClickListener(v -> beginFavoriteSelection());
        tile.setOnKeyListener((v, key, event) -> onFavoriteDown(v, event,
                gridColumn(column, tray.getChildCount())));
        tile.setOnFocusChangeListener((v, focused) -> {
            if (focused) {
                if (atHome) homeFocusId = HOME_ADD_FAVORITE;
                else gridFocusId = HOME_ADD_FAVORITE;
            }
        });
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(cardWidth, cardHeight);
        if (column > 0) position.setMarginStart(gap);
        tray.addView(tile, position);
        return tile;
    }

    private void beginFavoriteSelection() {
        if (!gridOpen) {
            openCatalog(0, true);
        } else if (!selectingFavorite) {
            selectingFavorite = true;
            returnHomeAfterFavoriteSelection = false;
            renderScreen(0);
        } else if (grid != null) {
            grid.focusFirstRowColumn(0);
        }
    }

    private void addHomeClock(FrameLayout home) {
        TextClock clock = new TextClock(this);
        clock.setTextColor(textColor());
        clock.setTextSize(26);
        clock.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        clock.setFontFeatureSettings("tnum");
        clock.setIncludeFontPadding(false);
        clock.setSingleLine(true);
        clock.setGravity(Gravity.CENTER);
        clock.setMinWidth(dp(106));
        clock.setPadding(dp(16), 0, dp(16), 0);
        clock.setFocusable(false);
        clock.setBackground(homeControlBackground());

        FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(-2, dp(HOME_CONTROL_HEIGHT),
                Gravity.TOP | Gravity.LEFT);
        position.leftMargin = inset;
        position.topMargin = dp(24);
        home.addView(clock, position);
    }

    private GradientDrawable homeControlBackground() {
        GradientDrawable background = paletteGradient(GradientDrawable.Orientation.TL_BR,
                0xed24273a, 0xeb111522);
        background.setCornerRadius(dp(15));
        background.setStroke(dp(1), paletteColor(0x45d4bcd8));
        return background;
    }

    private void addHomeToolbar(FrameLayout home) {
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(4), 0, dp(4), 0);
        toolbar.setBackground(homeControlBackground());
        FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(-2, dp(HOME_CONTROL_HEIGHT),
                Gravity.TOP | Gravity.RIGHT);
        position.rightMargin = inset;
        position.topMargin = dp(24);
        home.addView(toolbar, position);

        networkButton = addIconButton(toolbar, R.drawable.toolbar_offline, R.string.network_settings,
                0, v -> openNetworkSettings());

        vpnIndicator = new ImageView(this);
        vpnIndicator.setImageResource(R.drawable.toolbar_vpn);
        vpnIndicator.setImageTintList(ColorStateList.valueOf(textColor()));
        vpnIndicator.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        vpnIndicator.setContentDescription(getString(R.string.vpn_connected));
        vpnIndicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        vpnIndicator.setFocusable(false);
        vpnIndicator.setClickable(false);
        toolbar.addView(vpnIndicator, toolbarIconPosition(2));

        notificationsButton = addIconButton(toolbar, R.drawable.toolbar_bell, R.string.notifications,
                2, v -> showNotifications());
        settingsButton = addIconButton(toolbar, R.drawable.toolbar_settings, R.string.launcher_settings,
                2, v -> showLauncherSettings());
        for (View button : new View[] {networkButton, notificationsButton, settingsButton}) {
            button.setBackground(interactiveBackground(10, Color.TRANSPARENT, Color.TRANSPARENT));
        }
        networkButton.setVisibility(toolbarVisible(SHOW_NETWORK) ? View.VISIBLE : View.GONE);
        notificationsButton.setVisibility(toolbarVisible(SHOW_NOTIFICATIONS) ? View.VISIBLE : View.GONE);
        networkButton.setFocusable(networkButton.getVisibility() == View.VISIBLE);
        notificationsButton.setFocusable(notificationsButton.getVisibility() == View.VISIBLE);
        updateNetworkIndicator();
        List<View> actions = homeActions();
        for (int i = 0; i < actions.size(); i++) {
            View action = actions.get(i);
            action.setNextFocusLeftId(actions.get(Math.max(0, i - 1)).getId());
            action.setNextFocusRightId(actions.get(Math.min(actions.size() - 1, i + 1)).getId());
        }
        networkButton.setOnFocusChangeListener((view, focused) -> {
            if (focused) homeFocusId = HOME_NETWORK;
        });
        notificationsButton.setOnFocusChangeListener((view, focused) -> {
            if (focused) homeFocusId = HOME_NOTIFICATIONS;
        });
        settingsButton.setOnFocusChangeListener((view, focused) -> {
            if (focused) homeFocusId = HOME_SETTINGS;
        });
        setHomeActionsEnabled(moving == null);
    }

    private void setHomeActionsEnabled(boolean enabled) {
        networkButton.setEnabled(enabled);
        notificationsButton.setEnabled(enabled);
        settingsButton.setEnabled(enabled);
    }

    private List<View> homeActions() {
        List<View> actions = new ArrayList<>();
        for (View action : new View[] {networkButton, notificationsButton, settingsButton}) {
            if (action.getVisibility() == View.VISIBLE) actions.add(action);
        }
        return actions;
    }

    private boolean toolbarVisible(String key) {
        return preferences.getBoolean(key, true);
    }

    private void openSystemSettings() {
        if (!openSettingsScreen(Settings.ACTION_SETTINGS)) {
            notifyUser(getString(R.string.system_settings_unavailable));
        }
    }

    private boolean openSettingsScreen(String action) {
        try {
            startActivity(new Intent(action));
            return true;
        } catch (ActivityNotFoundException | SecurityException ignored) {
            return false;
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

    private NetworkStatus networkStatus() {
        Network active = connectivity == null ? null : connectivity.getActiveNetwork();
        NetworkCapabilities capabilities = active == null ? null
                : connectivity.getNetworkCapabilities(active);
        if (capabilities == null
                || !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
            return new NetworkStatus(R.drawable.toolbar_offline, R.string.network_offline);
        }
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
            return new NetworkStatus(R.drawable.toolbar_ethernet, R.string.network_ethernet);
        }
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            return new NetworkStatus(R.drawable.toolbar_wifi, R.string.network_wifi);
        }
        return new NetworkStatus(R.drawable.toolbar_network, R.string.network_connected);
    }

    private void updateNetworkIndicator() {
        NetworkStatus status = networkStatus();
        if (networkButton != null) {
            networkButton.setImageResource(status.icon);
            networkButton.setContentDescription(
                    getString(R.string.network_settings_status, getString(status.description)));
        }
        refreshVpnIndicator();
        if (settingsMenu != null) settingsMenu.updateNetwork(status);
    }

    private void refreshVpnIndicator() {
        handler.removeCallbacks(refreshVpn);
        if (vpnIndicator == null) return;
        boolean enabled = toolbarVisible(SHOW_VPN);
        int visibility = enabled && vpnActive() ? View.VISIBLE : View.GONE;
        if (vpnIndicator.getVisibility() != visibility) vpnIndicator.setVisibility(visibility);
        // Some firmware does not notify us when a VPN network disappears.
        if (enabled && connectivity != null) handler.postDelayed(refreshVpn, VPN_STATUS_CHECK_MS);
    }

    private boolean vpnActive() {
        if (connectivity == null) return false;
        for (Network network : connectivity.getAllNetworks()) {
            NetworkCapabilities capabilities = connectivity.getNetworkCapabilities(network);
            if (capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                return true;
            }
        }
        return false;
    }

    private List<View> addFavoriteRow(LinearLayout parent, List<AppCatalog.App> pinned) {
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setGravity(Gravity.CENTER_HORIZONTAL);
        parent.addView(row, new LinearLayout.LayoutParams(-1, cardHeight));
        List<View> tiles = new ArrayList<>();
        boolean inCatalog = gridOpen;
        for (int index = 0; index < pinned.size(); index++) {
            AppCatalog.App app = pinned.get(index);
            Tile tile = new Tile();
            tile.bind(app, false);
            if (inCatalog) {
                tile.setBackground(interactiveBackground(TILE_CORNER_RADIUS_DP, 0xef282538, 0x799c87a6));
            } else {
                tile.setBackground(favoriteTileBackground(app));
            }
            tile.setId(View.generateViewId());
            tile.setFocusable(!selectingFavorite);
            if (selectingFavorite) {
                tile.setEnabled(false);
            } else if (moving == null) {
                int column = index;
                tile.setOnClickListener(v -> activateApp(app));
                tile.setOnLongClickListener(v -> {
                    showAppMenu(app, true, KeyEvent.KEYCODE_UNKNOWN);
                    return true;
                });
                tile.setOnKeyListener((v, key, event) -> onFavoriteDown(v, event,
                        gridColumn(column, row.getChildCount())));
            } else if (index == moving.position) {
                tile.showMoveGuides(moving);
            }
            tile.setOnFocusChangeListener((v, focused) -> {
                if (!focused) return;
                if (inCatalog) gridFocusId = app.id();
                else homeFocusId = app.id();
            });
            LinearLayout.LayoutParams tileLayout = new LinearLayout.LayoutParams(cardWidth, -1);
            if (index > 0) tileLayout.setMarginStart(gap);
            row.addView(tile, tileLayout);
            tiles.add(tile);
            favoriteTiles.put(app.id(), tile);
        }
        if (pinned.size() < Favorites.MAX_APPS) {
            tiles.add(addFavoritePickerTile(row, pinned.size()));
        }
        return tiles;
    }

    private boolean onFavoriteDown(View origin, KeyEvent event, int column) {
        if (event.getKeyCode() != KeyEvent.KEYCODE_DPAD_DOWN) return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            if (!gridOpen) openCatalog(column, false);
            else if (grid != null) grid.focusFirstRowColumn(column, origin);
        }
        return true;
    }

    private int gridColumn(int favoriteIndex, int rowSize) {
        return Math.round(favoriteIndex + (COLUMNS - rowSize) / 2f);
    }

    private int favoriteIndex(int column, int rowSize) {
        return Math.max(0, Math.min(rowSize - 1, column - gridColumn(0, rowSize)));
    }

    private void showGrid(int openingColumn) {
        String selectionId = gridFocusId;
        FrameLayout layer = new FrameLayout(this);
        catalogPanel = layer;
        catalogBackdrop = new View(this);
        catalogBackdrop.setBackgroundColor(paletteColor(0xcc0f1422));
        catalogBackdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        layer.addView(catalogBackdrop, fillFrame());
        layer.setClipChildren(false);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClipChildren(false);
        panel.setClipToPadding(false);
        panel.setPadding(inset, dp(24), inset, dp(21));
        layer.addView(panel, fillFrame());
        content.addView(layer, fillFrame());

        LinearLayout toolbar = addToolbar(panel, selectingFavorite ? R.string.add_favorite : R.string.all_apps, 29);
        catalogHeader = toolbar;
        Button filter = new Button(this);
        filter.setId(View.generateViewId());
        filter.setText(R.string.app_filter);
        filter.setTextSize(13);
        filter.setAllCaps(false);
        filter.setTextColor(mutedColor());
        filter.setMinHeight(0);
        filter.setPadding(dp(14), 0, dp(14), 0);
        filter.setStateListAnimator(null);
        filter.setBackground(interactiveBackground(20));
        filter.setOnClickListener(v -> showFilter());
        toolbar.addView(filter, new LinearLayout.LayoutParams(-2, dp(34)));

        catalogBody = new LinearLayout(this);
        catalogBody.setOrientation(LinearLayout.VERTICAL);
        catalogBody.setClipChildren(false);
        catalogBody.setClipToPadding(false);
        panel.addView(catalogBody, new LinearLayout.LayoutParams(-1, 0, 1));

        List<AppCatalog.App> pinned = moving == null ? favorites.available(installed) : moving.order;
        catalogTray = addFavoriteTray(catalogBody, dp(9));
        List<View> topRow = addFavoriteRow(catalogTray, pinned);
        if (!selectingFavorite) {
            for (View tile : topRow) tile.setNextFocusUpId(filter.getId());
            filter.setNextFocusDownId(topRow.get(topRow.size() - 1).getId());
        }

        List<AppCatalog.App> listed = new ArrayList<>();
        for (AppCatalog.App app : apps) {
            if (!favorites.contains(app)) listed.add(app);
        }
        if (!showMobileApps) listed.removeIf(app -> !app.supportsTv());

        LinearLayout.LayoutParams gridPosition = new LinearLayout.LayoutParams(-1, 0, 1);
        gridPosition.topMargin = dp(8);
        if (listed.isEmpty()) {
            if (pinned.isEmpty() || selectingFavorite) {
                catalogBody.addView(label(getString(appsLoaded ? R.string.no_apps : R.string.loading),
                        17, mutedColor()), gridPosition);
            }
            if (selectingFavorite) {
                filter.requestFocus();
                return;
            }
            Tile favorite = favoriteTiles.get(selectionId);
            int column = favoriteIndex(openingColumn, topRow.size());
            View focus = favorite != null && openingColumn < 0 ? favorite : topRow.get(column);
            if (HOME_ADD_FAVORITE.equals(selectionId) && pinned.size() < Favorites.MAX_APPS) {
                focus = topRow.get(topRow.size() - 1);
            }
            focus.requestFocus();
            return;
        }

        addGrid(catalogBody, gridPosition, listed, topRow, filter, selectionId, openingColumn);
    }

    private LinearLayout addFavoriteTray(LinearLayout parent, int topMargin) {
        LinearLayout tray = new LinearLayout(this);
        tray.setOrientation(LinearLayout.VERTICAL);
        tray.setClipChildren(false);
        tray.setClipToPadding(false);
        int padding = dp(10);
        tray.setPadding(padding, padding, padding, padding);
        tray.setBackground(surface(paletteColor(0x35716083), paletteColor(0x57dfb4d2), 18));
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(-1, cardHeight + padding * 2);
        position.setMarginStart(-padding);
        position.setMarginEnd(-padding);
        position.topMargin = topMargin;
        parent.addView(tray, position);
        return tray;
    }

    private LinearLayout addToolbar(LinearLayout panel, int titleId, int titleSize) {
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(header, new LinearLayout.LayoutParams(-1, -2));
        TextView title = label(getString(titleId), titleSize, textColor());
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
                new int[] {accentColor(), textColor()}));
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
            List<AppCatalog.App> listed, List<View> topRow, View filter, String selectionId, int openingColumn) {
        CatalogGrid items = new CatalogGrid(topRow, filter);
        grid = items;
        items.setId(View.generateViewId());
        if (selectingFavorite) {
            filter.setNextFocusDownId(items.getId());
            items.setNextFocusUpId(filter.getId());
        }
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
            if (gridOpen && !openingCatalog && moving == null) activateApp(listed.get(position));
        });
        items.setOnItemLongClickListener((parent, view, position, id) -> {
            if (openingCatalog || selectingFavorite || moving != null || changingFavorite) return false;
            showAppMenu(listed.get(position), false, KeyEvent.KEYCODE_UNKNOWN);
            return true;
        });
        items.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (items.hasFocus()) gridFocusId = listed.get(position).id();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        addScrollingTiles(panel, layout, items);

        if (openingColumn >= 0) {
            items.focusFirstRowColumn(openingColumn);
            return;
        }
        if (!selectingFavorite && HOME_ADD_FAVORITE.equals(selectionId)
                && !favorites.isFull(installed)) {
            topRow.get(topRow.size() - 1).requestFocus();
            return;
        }
        Tile favorite = favoriteTiles.get(selectionId);
        if (!selectingFavorite && favorite != null) {
            favorite.requestFocus();
            return;
        }

        items.requestFocus();
        int position = 0;
        for (int i = 0; i < listed.size(); i++) {
            if (listed.get(i).id().equals(selectionId)) {
                position = i;
                break;
            }
        }
        items.setSelection(position);
    }

    private void showFilter() {
        if (!gridOpen || moving != null || changingFavorite) return;
        List<PanelOption> choices = new ArrayList<>();
        choices.add(new PanelOption(getString(R.string.tv_only), R.drawable.menu_tv,
                () -> setMobileFilter(false)));
        choices.add(new PanelOption(getString(R.string.tv_and_mobile), R.drawable.menu_tv_mobile,
                () -> setMobileFilter(true)));
        showPanel(getString(R.string.app_filter), choices, showMobileApps ? 1 : 0,
                KeyEvent.KEYCODE_UNKNOWN);
    }

    private void setMobileFilter(boolean showMobile) {
        if (showMobile == showMobileApps) return;
        showMobileApps = showMobile;
        preferences.edit().putBoolean(SHOW_MOBILE_APPS, showMobileApps).apply();
        renderScreen();
    }

    private void showAppMenu(AppCatalog.App app, boolean inFavorites, int openingKey) {
        if (openingCatalog || closingCatalog || changingFavorite || selectingFavorite) return;
        List<PanelOption> actions = new ArrayList<>();
        actions.add(new PanelOption(getString(R.string.open_app), R.drawable.menu_play, () -> launchApp(app)));
        if (favorites.contains(app)) {
            actions.add(new PanelOption(getString(R.string.remove_favorite), R.drawable.menu_favorite_remove,
                    () -> toggleFavorite(app)));
        } else if (favorites.isFull(installed)) {
            actions.add(new PanelOption(favoritesFullMessage(), R.drawable.menu_favorite, null));
        } else {
            actions.add(new PanelOption(getString(R.string.add_favorite), R.drawable.menu_favorite_add,
                    () -> toggleFavorite(app)));
        }
        if (inFavorites) {
            actions.add(new PanelOption(getString(R.string.reorder_favorites), R.drawable.menu_reorder,
                    () -> startMove(app, null)));
        }
        actions.add(new PanelOption(getString(R.string.app_info), R.drawable.menu_info,
                () -> showPackageScreen(app, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)));
        if (!app.builtIn) {
            actions.add(new PanelOption(getString(R.string.uninstall_app), R.drawable.menu_delete,
                    () -> showPackageScreen(app, Intent.ACTION_DELETE)));
        }
        showPanel(app.label, actions, -1, openingKey);
    }

    private void showPanel(String title, List<PanelOption> options, int checked, int openingKey) {
        Dialog dialog = createSideDialog(openingKey, null);
        if (dialog == null) return;
        LinearLayout body = setSideContent(dialog, title);
        Button initialFocus = null;
        for (int i = 0; i < options.size(); i++) {
            PanelOption option = options.get(i);
            boolean selected = i == checked;
            int accent = accentColor();
            Drawable icon = panelIcon(option.icon, 22, selected ? accent : mutedColor());
            Drawable check = selected ? panelIcon(R.drawable.menu_check, 18, accent) : null;
            Button button = stylePanelRow(new Button(this), option.label, icon, check, selected ? accent : textColor(),
                    checked >= 0 ? 56 : 48);
            if (selected) button.setContentDescription(getString(R.string.filter_selected, option.label));
            if (option.action == null) {
                button.setTextColor(mutedColor());
                button.setEnabled(false);
            } else {
                button.setOnClickListener(v -> {
                    dialog.dismiss();
                    option.action.run();
                });
            }
            LinearLayout.LayoutParams buttonPosition = new LinearLayout.LayoutParams(-1, -2);
            if (i > 0) buttonPosition.topMargin = dp(8);
            body.addView(button, buttonPosition);
            if (i == Math.max(0, checked)) initialFocus = button;
        }
        displaySideDialog(dialog);
        if (initialFocus != null) initialFocus.requestFocus();
    }

    private Button stylePanelRow(Button button, CharSequence title, Drawable icon, Drawable endIcon,
            int color, int minHeight) {
        button.setText(title);
        button.setTextColor(color);
        button.setTextSize(16);
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        button.setPaddingRelative(dp(15), dp(8), dp(15), dp(8));
        button.setMinHeight(dp(minHeight));
        button.setCompoundDrawablePadding(dp(12));
        button.setCompoundDrawablesRelative(icon, null, endIcon, null);
        button.setStateListAnimator(null);
        button.setBackground(interactiveBackground(12));
        return button;
    }

    private Drawable panelIcon(int resource, int size, int tint) {
        Drawable icon = getDrawable(resource).mutate();
        icon.setBounds(0, 0, dp(size), dp(size));
        icon.setTint(tint);
        return icon;
    }

    private void showNotifications() {
        Dialog dialog = createSideDialog(KeyEvent.KEYCODE_UNKNOWN,
                () -> LauncherNotifications.observe(null));
        if (dialog == null) return;
        LinearLayout body = setSideContent(dialog, getString(R.string.notifications));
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
        showNotificationCards(dialog, entries, notifications, selectedKey);
    }

    private void showNotificationCards(Dialog dialog, LinearLayout entries,
            StatusBarNotification[] notifications, Object selectedKey) {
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
        TextView status = label(getString(textId), 16, mutedColor());
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(-1, -2);
        position.bottomMargin = dp(14);
        entries.addView(status, position);
    }

    private View notificationCard(Dialog dialog, StatusBarNotification item) {
        String appName = item.getPackageName();
        Drawable sourceIcon;
        try {
            PackageManager packages = getPackageManager();
            ApplicationInfo source = packages.getApplicationInfo(appName, 0);
            appName = packages.getApplicationLabel(source).toString();
            sourceIcon = packages.getApplicationIcon(source);
        } catch (PackageManager.NameNotFoundException ignored) {
            sourceIcon = getDrawable(R.drawable.toolbar_bell).mutate();
            sourceIcon.setTint(mutedColor());
        }
        Notification notification = item.getNotification();
        Bundle extras = notification.extras;
        CharSequence title = extras == null ? null : extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = extras == null ? null : extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (TextUtils.isEmpty(text) && extras != null) {
            text = extras.getCharSequence(Notification.EXTRA_TEXT);
        }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setPadding(dp(15), dp(10), dp(15), dp(10));
        card.setBackground(interactiveBackground(12));
        card.setTag(item.getKey());
        card.setFocusable(true);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(sourceIcon);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iconPosition = new LinearLayout.LayoutParams(dp(24), dp(24));
        iconPosition.topMargin = dp(2);
        iconPosition.setMarginEnd(dp(12));
        card.addView(icon, iconPosition);

        LinearLayout message = new LinearLayout(this);
        message.setOrientation(LinearLayout.VERTICAL);
        card.addView(message, new LinearLayout.LayoutParams(0, -2, 1));
        message.addView(notificationLine(appName, 13, mutedColor(), 1));
        if (!TextUtils.isEmpty(title)) {
            TextView heading = notificationLine(title, 16, textColor(), 2);
            heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            message.addView(heading);
        }
        if (!TextUtils.isEmpty(text)) message.addView(notificationLine(text, 14, mutedColor(), 4));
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

    private SideDialog createSideDialog(int openingKey, Runnable onDismiss) {
        if (activeDialog != null) return null;
        SideDialog dialog = new SideDialog(openingKey);
        activeDialog = dialog;
        dialog.setOnDismissListener(ignored -> {
            if (activeDialog == dialog) activeDialog = null;
            if (onDismiss != null) onDismiss.run();
        });
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        WindowManager.LayoutParams position = window.getAttributes();
        position.x = Math.round(content.getWidth() * SIDE_PANEL_RIGHT_MARGIN);
        window.setAttributes(position);
        if (!animationsEnabled()) window.setWindowAnimations(0);
        return dialog;
    }

    private LinearLayout setSideContent(Dialog dialog, String title) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFocusable(false);
        scroll.setVerticalScrollBarEnabled(false);
        GradientDrawable rail = paletteGradient(GradientDrawable.Orientation.TL_BR,
                0xff272437, 0xff151b2a);
        rail.setCornerRadius(dp(22));
        rail.setStroke(dp(1), paletteColor(0x77917f9d));
        scroll.setBackground(rail);
        scroll.setClipToOutline(true);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(26), dp(24), dp(26));
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        TextView heading = label(title, 24, textColor());
        heading.setMaxLines(2);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        body.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        View divider = new View(this);
        divider.setBackgroundColor(paletteColor(0x73917f9d));
        divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams dividerPosition = new LinearLayout.LayoutParams(-1, dp(1));
        dividerPosition.topMargin = dp(10);
        dividerPosition.bottomMargin = dp(12);
        body.addView(divider, dividerPosition);
        FrameLayout frame = new FrameLayout(this);
        frame.addView(scroll, fillFrame());
        TileScrollbar bar = new TileScrollbar();
        FrameLayout.LayoutParams barPosition = new FrameLayout.LayoutParams(dp(3), -1, Gravity.END);
        barPosition.topMargin = dp(18);
        barPosition.bottomMargin = dp(18);
        barPosition.setMarginEnd(dp(8));
        frame.addView(bar, barPosition);
        Runnable update = () -> bar.setScroll(body.getHeight(), scroll.getHeight(), scroll.getScrollY());
        scroll.setOnScrollChangeListener((view, x, y, oldX, oldY) -> update.run());
        scroll.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> view.post(update));
        body.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> view.post(update));
        dialog.setContentView(frame);
        return body;
    }

    private void displaySideDialog(Dialog dialog) {
        int width = Math.round(content.getWidth() * SIDE_PANEL_WIDTH);
        int verticalMargin = Math.round(content.getHeight() * SIDE_PANEL_VERTICAL_MARGIN);
        dialog.getWindow().setLayout(width, content.getHeight() - 2 * verticalMargin);
        dialog.show();
    }

    private void showLauncherSettings() {
        SideDialog dialog = createSideDialog(KeyEvent.KEYCODE_UNKNOWN, () -> settingsMenu = null);
        if (dialog == null) return;
        homeFocusId = HOME_SETTINGS;
        settingsMenu = new SettingsMenu(dialog);
        settingsMenu.open(getString(R.string.launcher_settings), settingsMenu::mainRows);
        displaySideDialog(dialog);
        settingsMenu.focus();
    }

    private ResolveInfo currentHome() {
        return getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
    }

    private String currentHomeLabel(ResolveInfo home) {
        if (home == null || home.activityInfo == null || "android".equals(home.activityInfo.packageName)) {
            return getString(R.string.default_home_unknown);
        }
        return home.loadLabel(getPackageManager()).toString();
    }

    private boolean isSystemHome(ResolveInfo home) {
        return home != null && home.activityInfo != null
                && getPackageName().equals(home.activityInfo.packageName);
    }

    private void openAccessibilitySettings() {
        if (!openSettingsScreen(Settings.ACTION_ACCESSIBILITY_SETTINGS)) openSystemSettings();
    }

    private boolean homeServiceEnabled() {
        String services = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(services)) return false;
        ComponentName homeService = new ComponentName(this, HomeRedirectService.class);
        for (String service : services.split(":")) {
            if (homeService.equals(ComponentName.unflattenFromString(service))) return true;
        }
        return false;
    }

    private String notificationPermissionStatus() {
        return getString(LauncherNotifications.hasAccess(this)
                ? R.string.notification_permission_granted : R.string.notification_permission_missing);
    }

    private final class SettingsMenu {
        private final SideDialog dialog;
        private final List<SettingsPage> pages = new ArrayList<>();
        private Button focusRow;
        private Button networkRow;

        SettingsMenu(SideDialog dialog) {
            this.dialog = dialog;
            dialog.backAction = this::back;
        }

        void open(String title, Supplier<List<SettingsItem>> items) {
            open(title, items, null);
        }

        private void open(String title, Supplier<List<SettingsItem>> items, String favoriteId) {
            pages.add(new SettingsPage(title, items, favoriteId));
            render();
        }

        void back() {
            if (pages.size() == 1) {
                dialog.dismiss();
                return;
            }
            pages.remove(pages.size() - 1);
            render();
        }

        void refresh() {
            if (dialog.isShowing()) render();
        }

        void returnFromMove() {
            dialog.show();
            SettingsPage page = pages.get(pages.size() - 1);
            // Showing the dialog can focus its first action before the rows are rebuilt.
            page.focusKey = Integer.toString(R.string.reorder_favorites);
            render();
        }

        void updateNetwork(NetworkStatus status) {
            if (networkRow == null || !dialog.isShowing()) return;
            networkRow.setText(rowText(networkItem(status)));
            networkRow.setCompoundDrawablesRelative(
                    panelIcon(status.icon, 22, mutedColor()), null, null, null);
        }

        void focus() {
            if (focusRow != null) focusRow.requestFocus();
        }

        private void render() {
            SettingsPage page = pages.get(pages.size() - 1);
            while (page.favoriteId != null && !favoriteAvailable(page.favoriteId)) {
                pages.remove(pages.size() - 1);
                page = pages.get(pages.size() - 1);
            }
            SettingsPage current = page;
            String previousFocus = page.focusKey;
            LinearLayout body = setSideContent(dialog, page.title);
            focusRow = null;
            networkRow = null;
            Button nearestAction = null;
            int nearestDistance = Integer.MAX_VALUE;
            List<SettingsItem> rows = page.items.get();
            for (int i = 0; i < rows.size(); i++) {
                SettingsItem row = rows.get(i);
                boolean actionable = row.action != null;
                Drawable check = row.selected ? panelIcon(R.drawable.menu_check, 18, accentColor()) : null;
                int labelColor = row.selected ? accentColor()
                        : actionable || row.detail != null ? textColor() : mutedColor();
                Button control = row.switchChecked == null ? new Button(LauncherActivity.this)
                        : appearanceSwitch(row.switchChecked);
                Button button = stylePanelRow(control, rowText(row), row.icon, check, labelColor, 48);
                if (row.key.equals(Integer.toString(R.string.network_menu))) networkRow = button;
                if (row.selected) button.setContentDescription(getString(R.string.filter_selected, row.label));
                button.setFocusable(actionable);
                if (actionable) {
                    int rowIndex = i;
                    int distance = Math.abs(i - current.focusIndex);
                    if (distance < nearestDistance) {
                        nearestDistance = distance;
                        nearestAction = button;
                    }
                    if (row.key.equals(previousFocus)) focusRow = button;
                    button.setOnFocusChangeListener((view, focused) -> {
                        if (focused && dialog.getCurrentFocus() == view) {
                            current.focusKey = row.key;
                            current.focusIndex = rowIndex;
                        }
                    });
                    button.setOnClickListener(view -> {
                        current.focusKey = row.key;
                        current.focusIndex = rowIndex;
                        row.action.run();
                    });
                } else {
                    button.setClickable(false);
                }
                LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(-1, -2);
                if (i > 0) position.topMargin = dp(6);
                body.addView(button, position);
            }
            if (focusRow == null) focusRow = nearestAction;
            focus();
        }

        private boolean favoriteAvailable(String id) {
            AppCatalog.App app = installed.get(id);
            return app != null && favorites.contains(app);
        }

        private CharSequence rowText(SettingsItem row) {
            if (row.detail == null) return row.label;
            int detailStart = row.label.length() + 1;
            SpannableString text = new SpannableString(row.label + "\n" + row.detail);
            text.setSpan(new RelativeSizeSpan(0.78f), detailStart, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new ForegroundColorSpan(mutedColor()), detailStart, text.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return text;
        }

        private SettingsItem item(int name, int icon, String detail, Runnable action) {
            return new SettingsItem(Integer.toString(name), getString(name), panelIcon(icon, 22, mutedColor()),
                    detail, action);
        }

        private SettingsItem appItem(AppCatalog.App app, Runnable action) {
            Drawable icon = appIcon(app);
            icon.setBounds(0, 0, dp(22), dp(22));
            return new SettingsItem(app.id(), app.label, icon, null, action);
        }

        List<SettingsItem> mainRows() {
            return Arrays.asList(
                    item(R.string.android_tv_settings, R.drawable.toolbar_settings, null,
                            LauncherActivity.this::openSystemSettings),
                    item(R.string.appearance_settings, R.drawable.menu_appearance, null,
                            () -> open(getString(R.string.appearance_settings), this::appearanceRows)),
                    item(R.string.toolbar_settings, R.drawable.toolbar_settings, null,
                            () -> open(getString(R.string.toolbar_settings), this::toolbarRows)),
                    item(R.string.favorites_settings, R.drawable.menu_favorite, null,
                            () -> open(getString(R.string.favorites_settings), this::favoriteRows)),
                    item(R.string.home_settings, R.drawable.menu_home, null,
                            () -> open(getString(R.string.home_settings), this::homeRows)),
                    item(R.string.notifications, R.drawable.toolbar_bell, notificationPermissionStatus(),
                            () -> open(getString(R.string.notifications), this::notificationRows)),
                    networkItem(networkStatus()),
                    item(R.string.about_launcher, R.drawable.menu_info, null,
                            () -> open(getString(R.string.about_launcher), this::aboutRows)));
        }

        private SettingsItem networkItem(NetworkStatus network) {
            return item(R.string.network_menu, network.icon, getString(network.description),
                    LauncherActivity.this::openNetworkSettings);
        }

        private List<SettingsItem> toolbarRows() {
            return Arrays.asList(
                    toolbarSwitch(SHOW_NETWORK, R.string.network_menu, R.drawable.toolbar_network),
                    toolbarSwitch(SHOW_NOTIFICATIONS, R.string.notifications, R.drawable.toolbar_bell),
                    toolbarSwitch(SHOW_VPN, R.string.vpn_status, R.drawable.toolbar_vpn));
        }

        private SettingsItem toolbarSwitch(String key, int label, int icon) {
            return new SettingsItem(key, getString(label), panelIcon(icon, 22, mutedColor()), null, () -> {
                preferences.edit().putBoolean(key, !toolbarVisible(key)).apply();
                renderScreen();
                render();
            }, false, toolbarVisible(key));
        }

        private List<SettingsItem> appearanceRows() {
            return Arrays.asList(
                    item(R.string.wallpaper_settings, R.drawable.menu_appearance,
                            getString(appearance.wallpaper().label),
                            () -> open(getString(R.string.wallpaper_settings), this::wallpaperRows)),
                    item(R.string.dimming_settings, R.drawable.menu_dimming,
                            getString(appearance.dimming().label),
                            () -> open(getString(R.string.dimming_settings), this::dimmingRows)),
                    item(R.string.accent_settings, R.drawable.menu_palette,
                            getString(appearance.automatic() ? R.string.accent_automatic : appearance.accent().label),
                            () -> open(getString(R.string.accent_settings), this::accentRows)));
        }

        private List<SettingsItem> wallpaperRows() {
            List<SettingsItem> rows = new ArrayList<>();
            for (LauncherAppearance.Wallpaper wallpaper : LauncherAppearance.Wallpaper.values()) {
                rows.add(new SettingsItem(wallpaper.name(), getString(wallpaper.label), wallpaperThumbnail(wallpaper),
                        null, () -> {
                            appearance.setWallpaper(wallpaper);
                            applyAppearance();
                        }, wallpaper == appearance.wallpaper(), null));
            }
            return rows;
        }

        private List<SettingsItem> dimmingRows() {
            List<SettingsItem> rows = new ArrayList<>();
            for (LauncherAppearance.Dimming dimming : LauncherAppearance.Dimming.values()) {
                rows.add(new SettingsItem(dimming.name(), getString(dimming.label),
                        panelIcon(dimming.icon, 22, mutedColor()), null, () -> {
                            appearance.setDimming(dimming);
                            applyAppearance();
                        }, dimming == appearance.dimming(), null));
            }
            return rows;
        }

        private List<SettingsItem> accentRows() {
            List<SettingsItem> rows = new ArrayList<>();
            rows.add(new SettingsItem("automatic", getString(R.string.accent_automatic),
                    panelIcon(R.drawable.menu_palette, 22, mutedColor()), getString(appearance.accent().label), () -> {
                        appearance.setAutomatic(!appearance.automatic());
                        applyAppearance();
                    }, false, appearance.automatic()));
            if (!appearance.automatic()) {
                for (LauncherAppearance.Accent accent : LauncherAppearance.Accent.values()) {
                    Drawable swatch = surface(accent.color, Color.TRANSPARENT, 11);
                    swatch.setBounds(0, 0, dp(22), dp(22));
                    rows.add(new SettingsItem(accent.name(), getString(accent.label), swatch, null, () -> {
                        appearance.setManualAccent(accent);
                        applyAppearance();
                    }, accent == appearance.accent(), null));
                }
            }
            return rows;
        }

        private Switch appearanceSwitch(boolean checked) {
            Switch control = new Switch(LauncherActivity.this);
            control.setShowText(false);
            control.setSwitchPadding(dp(12));
            control.setChecked(checked);
            int accent = accentColor();
            int[][] states = {{android.R.attr.state_checked}, {}};
            control.setThumbTintList(new ColorStateList(states, new int[] {accent, mutedColor()}));
            control.setTrackTintList(new ColorStateList(states,
                    new int[] {0x78000000 | (accent & 0x00ffffff), paletteColor(0x605e6a84)}));
            return control;
        }

        private Drawable wallpaperThumbnail(LauncherAppearance.Wallpaper wallpaper) {
            Drawable thumbnail;
            if (wallpaper.drawable == 0) {
                thumbnail = surface(LauncherAppearance.SOLID_BACKGROUND, paletteColor(0x5074809a), 4);
            } else {
                Bitmap bitmap = wallpaperThumbnails.get(wallpaper.drawable);
                if (bitmap == null) {
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inSampleSize = 8;
                    bitmap = BitmapFactory.decodeResource(getResources(), wallpaper.drawable, options);
                    wallpaperThumbnails.put(wallpaper.drawable, bitmap);
                }
                BitmapDrawable image = new BitmapDrawable(getResources(), bitmap);
                image.setFilterBitmap(true);
                thumbnail = image;
            }
            thumbnail.setBounds(0, 0, dp(48), dp(27));
            return thumbnail;
        }

        private void applyAppearance() {
            renderWallpaper();
            renderScreen();
            render();
        }

        private List<SettingsItem> favoriteRows() {
            List<SettingsItem> rows = new ArrayList<>();
            for (AppCatalog.App app : favorites.available(installed)) {
                rows.add(appItem(app, () -> open(app.label, () -> favoriteActions(app), app.id())));
            }
            if (!favorites.isFull(installed)) {
                rows.add(item(R.string.add_favorite_settings, R.drawable.menu_favorite_add, null,
                        () -> open(getString(R.string.add_favorite_settings), () -> favoritePicker(null))));
            }
            return rows;
        }

        private List<SettingsItem> favoriteActions(AppCatalog.App app) {
            if (!installed.containsKey(app.id()) || !favorites.contains(app)) return Collections.emptyList();
            return Arrays.asList(
                    item(R.string.replace_favorite, R.drawable.menu_favorite_add, null,
                            () -> open(getString(R.string.replace_favorite),
                                    () -> favoritePicker(app), app.id())),
                    item(R.string.reorder_favorites, R.drawable.menu_reorder, null, () -> startMove(app, this)),
                    item(R.string.remove_favorite, R.drawable.menu_favorite_remove, null, () -> {
                        favorites.remove(app);
                        renderScreen();
                        back();
                    }));
        }

        private List<SettingsItem> favoritePicker(AppCatalog.App previous) {
            List<SettingsItem> rows = new ArrayList<>();
            for (AppCatalog.App app : apps) {
                if (!favorites.contains(app) && (showMobileApps || app.supportsTv())) {
                    rows.add(appItem(app, () -> {
                        if (!installed.containsKey(app.id())) {
                            refresh();
                            return;
                        }
                        if (previous != null) {
                            if (!favorites.replace(previous, app, installed)) {
                                refresh();
                                return;
                            }
                            pages.get(pages.size() - 3).focusKey = app.id();
                        } else if (!favorites.add(app, installed)) {
                            notifyUser(favoritesFullMessage());
                            back();
                            return;
                        }
                        renderScreen();
                        back();
                    }));
                }
            }
            if (rows.isEmpty()) rows.add(item(appsLoaded ? R.string.no_apps : R.string.loading,
                    R.drawable.menu_info, null, null));
            return rows;
        }

        private List<SettingsItem> homeRows() {
            boolean redirectEnabled = homeServiceEnabled();
            ResolveInfo home = currentHome();
            Runnable chooseHome = () -> {
                if (homeServiceEnabled()) {
                    open(getString(R.string.default_home_app), this::homeHelpRows);
                    return;
                }
                if (!openSettingsScreen(Settings.ACTION_HOME_SETTINGS)
                        && !openSettingsScreen(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) {
                    openSystemSettings();
                }
            };
            return Arrays.asList(
                    item(R.string.default_home_app, R.drawable.menu_home,
                            isSystemHome(home) ? getString(R.string.home_service_unneeded) : null, chooseHome),
                    item(R.string.home_service_status, R.drawable.toolbar_settings, getString(redirectEnabled
                            ? R.string.service_enabled : R.string.service_disabled),
                            LauncherActivity.this::openAccessibilitySettings),
                    item(R.string.home_route, R.drawable.menu_info, currentHomeLabel(home), null));
        }

        private List<SettingsItem> homeHelpRows() {
            return Arrays.asList(
                    item(R.string.home_service_disable_first, R.drawable.menu_info,
                            isSystemHome(currentHome()) ? getString(R.string.home_service_unneeded) : null, null),
                    item(R.string.open_accessibility_settings, R.drawable.toolbar_settings, null,
                            LauncherActivity.this::openAccessibilitySettings));
        }

        private List<SettingsItem> notificationRows() {
            return Collections.singletonList(item(R.string.notification_permission, R.drawable.toolbar_bell,
                    notificationPermissionStatus(), () -> {
                        if (!openSettingsScreen(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) {
                            notifyUser(getString(R.string.notification_access_unavailable));
                        }
                    }));
        }

        private List<SettingsItem> aboutRows() {
            try {
                PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
                long code = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                        ? info.getLongVersionCode() : info.versionCode;
                return Arrays.asList(
                        item(R.string.version_label, R.drawable.menu_info, info.versionName, null),
                        item(R.string.build_label, R.drawable.menu_info, Long.toString(code), null));
            } catch (PackageManager.NameNotFoundException ignored) {
                return Collections.emptyList();
            }
        }
    }

    private static final class SettingsPage {
        final String title;
        final Supplier<List<SettingsItem>> items;
        final String favoriteId;
        String focusKey;
        int focusIndex;

        SettingsPage(String title, Supplier<List<SettingsItem>> items, String favoriteId) {
            this.title = title;
            this.items = items;
            this.favoriteId = favoriteId;
        }
    }

    private static final class SettingsItem {
        final String key;
        final String label;
        final Drawable icon;
        final String detail;
        final Runnable action;
        final boolean selected;
        final Boolean switchChecked;

        SettingsItem(String key, String label, Drawable icon, String detail, Runnable action) {
            this(key, label, icon, detail, action, false, null);
        }

        SettingsItem(String key, String label, Drawable icon, String detail, Runnable action,
                boolean selected, Boolean switchChecked) {
            this.key = key;
            this.label = label;
            this.icon = icon;
            this.detail = detail;
            this.action = action;
            this.selected = selected;
            this.switchChecked = switchChecked;
        }
    }

    private static final class NetworkStatus {
        final int icon;
        final int description;

        NetworkStatus(int icon, int description) {
            this.icon = icon;
            this.description = description;
        }
    }

    private void showPackageScreen(AppCatalog.App app, String action) {
        try {
            startActivity(new Intent(action, Uri.fromParts("package", app.id(), null)));
        } catch (ActivityNotFoundException | SecurityException error) {
            notifyUser(getString(R.string.app_action_error, app.label));
        }
    }

    private void toggleFavorite(AppCatalog.App app) {
        boolean added = !favorites.contains(app);
        if (added) {
            if (!favorites.add(app, installed)) {
                notifyUser(favoritesFullMessage());
                return;
            }
        } else {
            if (!gridOpen && animationsEnabled()) {
                gridFocusId = app.id();
                openCatalog(-1, false, () -> showFavoriteChange(app, false, false));
            }
            favorites.remove(app);
        }
        if (!gridOpen) {
            gridFocusId = app.id();
            openCatalog(-1, false);
        }
        if (!openingCatalog) showFavoriteChange(app, added, false);
    }

    private void activateApp(AppCatalog.App app) {
        if (changingFavorite) return;
        if (!selectingFavorite) {
            launchApp(app);
            return;
        }
        if (favorites.contains(app)) return;
        if (!favorites.add(app, installed)) {
            notifyUser(favoritesFullMessage());
            return;
        }
        homeFocusId = app.id();
        selectingFavorite = false;
        boolean returnHome = returnHomeAfterFavoriteSelection;
        returnHomeAfterFavoriteSelection = false;
        showFavoriteChange(app, true, returnHome);
    }

    private String favoritesFullMessage() {
        return getString(R.string.favorites_full, Favorites.MAX_APPS);
    }

    private void showFavoriteChange(AppCatalog.App app, boolean added, boolean returnHome) {
        Map<String, int[]> previous = animationsEnabled()
                ? tilePositions(visibleCatalogTiles()) : Collections.emptyMap();
        int[] previousPickerPosition = animationsEnabled() && favoritePickerTile != null
                ? screenPosition(favoritePickerTile) : null;
        CatalogPosition viewport = grid == null || previous.isEmpty() ? null : grid.rememberPosition(app.id());
        gridFocusId = app.id();
        renderScreen();
        if (grid != null && viewport != null) grid.restorePosition(viewport, app.id());

        Runnable finish = () -> {
            clearFavoriteFlight();
            if (returnHome) closeCatalog();
            notifyUser(getString(added ? R.string.added : R.string.removed, app.label));
        };
        int[] from = previous.get(app.id());
        if (from == null) {
            finish.run();
            return;
        }

        View panel = catalogPanel;
        changingFavorite = true;
        ViewTreeObserver observer = panel.getViewTreeObserver();
        observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                ViewTreeObserver liveObserver = observer.isAlive() ? observer : panel.getViewTreeObserver();
                liveObserver.removeOnPreDrawListener(this);
                if (catalogPanel != panel || !changingFavorite) return true;
                Map<String, Tile> visible = visibleCatalogTiles();
                for (Map.Entry<String, int[]> entry : previous.entrySet()) {
                    if (entry.getKey().equals(app.id())) continue;
                    Tile neighbor = visible.get(entry.getKey());
                    if (neighbor != null) neighbor.animateFrom(entry.getValue());
                }
                if (previousPickerPosition != null && favoritePickerTile != null) {
                    int[] currentPickerPosition = screenPosition(favoritePickerTile);
                    favoritePickerTile.setTranslationX(previousPickerPosition[0] - currentPickerPosition[0]);
                    favoritePickerTile.animate().translationX(0).setDuration(230)
                            .setInterpolator(new DecelerateInterpolator()).start();
                }
                flyFavorite(app, from, visible.get(app.id()), finish);
                return true;
            }
        });
    }

    private Map<String, Tile> visibleCatalogTiles() {
        Map<String, Tile> visible = new HashMap<>(favoriteTiles);
        if (grid != null) {
            for (int i = 0; i < grid.getChildCount(); i++) {
                Tile tile = (Tile) grid.getChildAt(i);
                if (tile.getTag() instanceof AppCatalog.App) {
                    visible.put(((AppCatalog.App) tile.getTag()).id(), tile);
                }
            }
        }
        return visible;
    }

    private Map<String, int[]> tilePositions(Map<String, Tile> tiles) {
        Map<String, int[]> positions = new HashMap<>();
        for (Map.Entry<String, Tile> entry : tiles.entrySet()) {
            if (entry.getValue().isLaidOut()) positions.put(entry.getKey(), screenPosition(entry.getValue()));
        }
        return positions;
    }

    private int[] screenPosition(View view) {
        int[] position = new int[2];
        view.getLocationOnScreen(position);
        return position;
    }

    private void flyFavorite(AppCatalog.App app, int[] from, Tile landing, Runnable finish) {
        int[] to;
        if (landing != null) {
            to = screenPosition(landing);
        } else {
            int[] tray = screenPosition(catalogTray);
            to = new int[] {from[0], tray[1] + catalogTray.getHeight() + gap};
        }
        int[] origin = screenPosition(content);
        int left = from[0] - origin[0];
        int top = from[1] - origin[1];
        Tile flight = new Tile();
        flight.bind(app, false);
        flight.setBackground(surface(paletteColor(0xff323045), accentColor(), TILE_CORNER_RADIUS_DP));
        flight.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        flight.measure(View.MeasureSpec.makeMeasureSpec(cardWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(cardHeight, View.MeasureSpec.EXACTLY));
        flight.layout(left, top, left + cardWidth, top + cardHeight);
        content.getOverlay().add(flight);
        flyingFavorite = flight;
        favoriteLanding = landing;
        if (landing != null) landing.setAlpha(0f);
        flight.animate().translationX(to[0] - from[0]).translationY(to[1] - from[1])
                .alpha(landing == null ? 0f : 1f).setDuration(FAVORITE_FLIGHT_MS)
                .setInterpolator(new AccelerateDecelerateInterpolator()).withEndAction(finish).start();
    }

    private void clearFavoriteFlight() {
        changingFavorite = false;
        if (flyingFavorite != null) {
            flyingFavorite.animate().cancel();
            content.getOverlay().remove(flyingFavorite);
            flyingFavorite = null;
        }
        if (favoriteLanding != null) {
            favoriteLanding.setAlpha(1f);
            favoriteLanding = null;
        }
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
            CatalogGrid viewport) {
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
        viewport.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int state) {}

            @Override public void onScroll(AbsListView view, int first, int visible, int total) {
                update.run();
            }
        });
    }

    private void updateScrollbar(CatalogGrid viewport, TileScrollbar bar) {
        int visibleHeight = viewport.getHeight() - viewport.getPaddingTop() - viewport.getPaddingBottom();
        if (viewport.getChildCount() == 0 || visibleHeight <= 0) {
            bar.setScroll(0, 0, 0);
        } else {
            bar.setScroll(viewport.contentHeight(), visibleHeight, viewport.scrollOffset());
        }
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

    private Drawable favoriteTileBackground(AppCatalog.App app) {
        Integer top = favoriteColors.get(app.id());
        if (top == null) {
            top = sampleFavoriteColor(appIcon(app));
            favoriteColors.put(app.id(), top);
        }
        float[] hsv = new float[3];
        Color.colorToHSV(top, hsv);
        hsv[2] = Math.min(1f, hsv[2] + 0.055f);
        int focusedTop = Color.HSVToColor(hsv);
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[] {android.R.attr.state_focused},
                favoriteGradient(focusedTop, paletteColor(0xff323045), accentColor()));
        background.addState(new int[] {android.R.attr.state_selected},
                favoriteGradient(focusedTop, paletteColor(0xff323045), accentColor()));
        background.addState(new int[0], favoriteGradient(top, paletteColor(0xff1b2335),
                paletteColor(0x5074809a)));
        return background;
    }

    private GradientDrawable favoriteGradient(int top, int bottom, int edge) {
        GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {top, bottom});
        gradient.setCornerRadius(dp(TILE_CORNER_RADIUS_DP));
        gradient.setStroke(dp(2), edge);
        return gradient;
    }

    private int sampleFavoriteColor(Drawable drawable) {
        // A small icon sample keeps startup work bounded. Ignore transparent and near-neutral pixels.
        int size = 32;
        Bitmap sample = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Rect bounds = new Rect(drawable.getBounds());
        int[] pixels = new int[size * size];
        try {
            drawable.setBounds(0, 0, size, size);
            drawable.draw(new Canvas(sample));
            sample.getPixels(pixels, 0, size, 0, 0, size, size);
        } catch (IllegalArgumentException unsupportedBitmap) {
            return 0xff3d4d60;
        } finally {
            drawable.setBounds(bounds);
            sample.recycle();
        }

        float[] weights = new float[24];
        float[] hues = new float[24];
        float[] hsv = new float[3];
        for (int pixel : pixels) {
            if (Color.alpha(pixel) < 128) continue;
            Color.colorToHSV(pixel, hsv);
            if (hsv[1] < 0.23f || hsv[2] < 0.18f) continue;
            int bucket = Math.min(weights.length - 1, (int) (hsv[0] / 15f));
            float weight = hsv[1] * hsv[2] * Color.alpha(pixel) / 255f;
            weights[bucket] += weight;
            hues[bucket] += hsv[0] * weight;
        }
        int dominant = 0;
        for (int i = 1; i < weights.length; i++) {
            if (weights[i] > weights[dominant]) dominant = i;
        }
        if (weights[dominant] < 1f) return 0xff3d4d60;
        return Color.HSVToColor(new float[] {hues[dominant] / weights[dominant], 0.43f, 0.43f});
    }

    private GradientDrawable surface(int fill, int edge, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(2), edge);
        return shape;
    }

    private Drawable interactiveBackground(int radius) {
        return interactiveBackground(radius, 0xe31b2335, 0x5074809a);
    }

    private Drawable interactiveBackground(int radius, int fill, int edge) {
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[] {android.R.attr.state_focused},
                surface(paletteColor(0xff323045), accentColor(), radius));
        background.addState(new int[] {android.R.attr.state_selected},
                surface(paletteColor(0xff323045), accentColor(), radius));
        background.addState(new int[0], surface(paletteColor(fill), paletteColor(edge), radius));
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
        final SettingsMenu settingsOrigin;
        int position;

        FavoriteMove(List<AppCatalog.App> order, int position, float tileScale, SettingsMenu settingsOrigin) {
            this.order = order;
            this.position = position;
            this.tileScale = tileScale;
            this.settingsOrigin = settingsOrigin;
        }

        int destination(int key) {
            switch (key) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    return Math.max(0, position - 1);
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    return Math.min(order.size() - 1, position + 1);
                default:
                    return position;
            }
        }
    }

    private static final class PanelOption {
        final String label;
        final int icon;
        final Runnable action;

        PanelOption(String label, int icon, Runnable action) {
            this.label = label;
            this.icon = icon;
            this.action = action;
        }
    }

    private static final class CatalogPosition {
        final String anchorId;
        final int top;
        final int height;

        CatalogPosition(String anchorId, int top, int height) {
            this.anchorId = anchorId;
            this.top = top;
            this.height = height;
        }
    }

    private final class SideDialog extends Dialog {
        private final int openingKey;
        private boolean heldKeyPending;
        private Runnable backAction;

        SideDialog(int openingKey) {
            super(LauncherActivity.this, R.style.SidePanelDialog);
            this.openingKey = openingKey;
            heldKeyPending = openingKey != KeyEvent.KEYCODE_UNKNOWN;
        }

        @Override public void onBackPressed() {
            if (backAction == null) super.onBackPressed();
            else backAction.run();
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
        private final List<View> topRow;
        private final View filter;
        private ValueAnimator selectionScroll;
        private int pendingPosition = INVALID_POSITION;
        private View returnTile;
        private int entryPosition = INVALID_POSITION;

        CatalogGrid(List<View> topRow, View filter) {
            super(LauncherActivity.this);
            this.topRow = topRow;
            this.filter = filter;
        }

        void focusFirstRowColumn(int column) {
            focusFirstRowColumn(column, null);
        }

        void focusFirstRowColumn(int column, View origin) {
            int position = Math.min(column, getCount() - 1);
            cancelSelectionScroll();
            requestFocus();
            setSelection(position);
            returnTile = origin;
            entryPosition = position;
            gridFocusId = ((AppCatalog.App) getItemAtPosition(position)).id();
        }

        CatalogPosition rememberPosition(String movedId) {
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                AppCatalog.App app = (AppCatalog.App) child.getTag();
                if (app == null || app.id().equals(movedId)) continue;
                return new CatalogPosition(app.id(), child.getTop() - getPaddingTop(),
                        getHeight() - getPaddingTop() - getPaddingBottom());
            }
            return null;
        }

        void restorePosition(CatalogPosition viewport, String movedId) {
            int anchor = positionOf(viewport.anchorId);
            if (anchor < 0) return;
            if (!hasFocus()) {
                setSelectionFromTop(anchor, viewport.top);
                return;
            }
            int moved = positionOf(movedId);
            if (moved < 0) return;
            int top = viewport.top + (moved / COLUMNS - anchor / COLUMNS) * (cardHeight + gap);
            if (top >= 0 && top + cardHeight <= viewport.height) setSelectionFromTop(moved, top);
        }

        int positionOf(String id) {
            for (int position = 0; position < getCount(); position++) {
                AppCatalog.App app = (AppCatalog.App) getItemAtPosition(position);
                if (app.id().equals(id)) return position;
            }
            return INVALID_POSITION;
        }

        @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
            int position = selectionScroll == null ? getSelectedItemPosition() : pendingPosition;
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP && position >= 0 && position < COLUMNS) {
                View target = selectingFavorite ? filter : position == entryPosition && returnTile != null
                        ? returnTile : topRow.get(favoriteIndex(position, topRow.size()));
                cancelSelectionScroll();
                returnTile = null;
                entryPosition = INVALID_POSITION;
                return target.requestFocus();
            }
            boolean vertical = keyCode == KeyEvent.KEYCODE_DPAD_UP
                    || keyCode == KeyEvent.KEYCODE_DPAD_DOWN;
            boolean horizontal = keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                    || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT;
            if (vertical || horizontal) {
                returnTile = null;
                entryPosition = INVALID_POSITION;
            }
            if (getChildCount() == 0 || !animationsEnabled()
                    || (!vertical && !(horizontal && selectionScroll != null))) {
                return super.onKeyDown(keyCode, event);
            }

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
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                cancelSelectionScroll();
                returnTile = null;
                entryPosition = INVALID_POSITION;
            }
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
        private final int trackColor = paletteColor(0x50677897);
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
            paint.setColor(trackColor);
            canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, paint);
            paint.setColor(0xd9000000 | (accentColor() & 0x00ffffff));
            canvas.drawRoundRect(0, top, getWidth(), top + length, radius, radius, paint);
        }
    }

    private final class Tile extends FrameLayout {
        private final ImageView icon;
        private final TextView name;
        private final TextView star;
        private ObjectAnimator slide;
        private boolean scaled;

        Tile() {
            super(LauncherActivity.this);
            setBackground(interactiveBackground(TILE_CORNER_RADIUS_DP));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && appearance.accent() != LauncherAppearance.Accent.PINK) {
                int shadow = paletteColor(0xff161622);
                setOutlineAmbientShadowColor(shadow);
                setOutlineSpotShadowColor(shadow);
            }
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);

            LinearLayout stack = new LinearLayout(LauncherActivity.this);
            stack.setOrientation(LinearLayout.VERTICAL);
            stack.setGravity(Gravity.CENTER);
            stack.setPadding(dp(7), dp(3), dp(7), dp(3));
            stack.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            addView(stack, fillFrame());

            icon = new ImageView(LauncherActivity.this);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            GradientDrawable iconOutline = new GradientDrawable();
            iconOutline.setColor(Color.TRANSPARENT);
            iconOutline.setCornerRadius(dp(TILE_CORNER_RADIUS_DP));
            icon.setBackground(iconOutline);
            icon.setClipToOutline(true);
            int iconSize = Math.min(dp(45), Math.round(cardHeight * 0.45f));
            stack.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));
            name = label("", 14, textColor());
            name.setGravity(Gravity.CENTER);
            name.setSingleLine();
            name.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams namePosition = new LinearLayout.LayoutParams(-1, -2);
            namePosition.topMargin = dp(5);
            stack.addView(name, namePosition);

            star = label("★", 13, accentColor());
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
            setClipChildren(false);
            int scaledEdge = Math.round(cardWidth * (move.tileScale - 1f) / 2);
            int available = Math.max(1, (int) ((gap - scaledEdge) / move.tileScale));
            int width = Math.max(1, Math.min(dp(13), available - dp(3)));
            int offset = width + (available - width) / 2;
            if (move.destination(KeyEvent.KEYCODE_DPAD_LEFT) != move.position) {
                addMoveGuide(true, width, offset);
            }
            if (move.destination(KeyEvent.KEYCODE_DPAD_RIGHT) != move.position) {
                addMoveGuide(false, width, offset);
            }
        }

        private void addMoveGuide(boolean left, int width, int offset) {
            ImageView arrow = new ImageView(LauncherActivity.this);
            arrow.setImageResource(R.drawable.favorite_move_chevron);
            arrow.setImageTintList(ColorStateList.valueOf(accentColor()));
            arrow.setScaleType(ImageView.ScaleType.FIT_CENTER);
            arrow.setPadding(dp(1), 0, dp(1), 0);
            arrow.setScaleX(left ? -1f : 1f);
            arrow.setBackground(surface(paletteColor(0xfc322c42),
                    0x99000000 | (accentColor() & 0x00ffffff), 12));
            arrow.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            int gravity = (left ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL;
            FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(width, dp(24), gravity);
            if (left) position.leftMargin = -offset;
            else position.rightMargin = -offset;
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
