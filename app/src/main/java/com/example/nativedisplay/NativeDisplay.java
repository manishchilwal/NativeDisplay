package com.example.nativedisplay;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.viewpager2.widget.ViewPager2;

import com.clevertap.android.sdk.CleverTapAPI;
import com.clevertap.android.sdk.displayunits.CTDisplayUnitType;
import com.clevertap.android.sdk.displayunits.DisplayUnitListener;
import com.clevertap.android.sdk.displayunits.model.CleverTapDisplayUnit;
import com.clevertap.android.sdk.displayunits.model.CleverTapDisplayUnitContent;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shows CleverTap Native Display campaigns.
 *
 * Top / Bottom / Full come from the campaign's custom key-value pair
 * "position", the carousel comes from the CleverTap display unit type.
 */
public class NativeDisplay extends AppCompatActivity implements DisplayUnitListener {

    /** Custom key-value pair configured on the campaign. Values are case-sensitive. */
    private static final String KEY_POSITION = "Position";
    private static final String POSITION_TOP = "Top";
    private static final String POSITION_BOTTOM = "Bottom";
    private static final String POSITION_FULL = "Full";

    /** Simple image loading: one small executor plus an in-memory cache. */
    private static final ExecutorService IMAGE_EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Map<String, Bitmap> IMAGE_CACHE = new HashMap<>();

    /** Keeps the viewed event from being sent twice for the same unit in this session. */
    private final Set<String> viewedUnitIds = new HashSet<>();

    private FrameLayout nativeDisplayContainer;
    private View emptyState;
    private TextView emptyStateTitle;
    private TextView emptyStateSubtitle;

    /** Lets the carousel adapter report a slide's action click back to this Activity. */
    interface ActionClickListener {
        void onActionClick(String actionUrl);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_native_display);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        nativeDisplayContainer = findViewById(R.id.native_display_container);
        emptyState = findViewById(R.id.empty_state);
        emptyStateTitle = findViewById(R.id.empty_state_title);
        emptyStateSubtitle = findViewById(R.id.empty_state_subtitle);

        findViewById(R.id.back_to_main_button).setOnClickListener(v -> finish());

        CleverTapAPI cleverTapAPI = CleverTapAPI.getDefaultInstance(this);
        if (cleverTapAPI != null) {
            cleverTapAPI.setDisplayUnitListener(this);
        }
        showEmptyState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Units already received by the SDK are not re-delivered to the listener,
        // so ask for them directly when the screen becomes visible.
        CleverTapAPI cleverTapAPI = CleverTapAPI.getDefaultInstance(this);
        if (cleverTapAPI != null && nativeDisplayContainer.getChildCount() == 0) {
            showFirstSupportedUnit(cleverTapAPI.getAllDisplayUnits());
        }
    }

    @Override
    public void onDisplayUnitsLoaded(ArrayList<CleverTapDisplayUnit> units) {
        runOnUiThread(() -> showFirstSupportedUnit(units));
    }

    /** Renders the first unit this demo knows how to show. */
    private void showFirstSupportedUnit(List<CleverTapDisplayUnit> units) {
        if (units == null || units.isEmpty()) {
            showEmptyState();
            return;
        }

        for (CleverTapDisplayUnit unit : units) {
            if (!isValid(unit)) {
                continue;
            }
            if (isCarousel(unit)) {
                renderCarousel(unit);
                return;
            }
            String position = positionOf(unit);
            if (POSITION_TOP.equals(position)
                    || POSITION_BOTTOM.equals(position)
                    || POSITION_FULL.equals(position)) {
                renderSingleUnit(unit, position);
                return;
            }
        }
        showUnsupported();
    }

    private boolean isValid(CleverTapDisplayUnit unit) {
        return unit != null
                && TextUtils.isEmpty(unit.getError())
                && unit.getContents() != null
                && !unit.getContents().isEmpty();
    }

    private boolean isCarousel(CleverTapDisplayUnit unit) {
        CTDisplayUnitType type = unit.getType();
        return type == CTDisplayUnitType.CAROUSEL || type == CTDisplayUnitType.CAROUSEL_WITH_IMAGE;
    }

    /** Reads the campaign's custom key-value pair "position". */
    private String positionOf(CleverTapDisplayUnit unit) {
        HashMap<String, String> customExtras = unit.getCustomExtras();
        return customExtras == null ? null : customExtras.get(KEY_POSITION);
    }

    private void renderSingleUnit(CleverTapDisplayUnit unit, String position) {
        View display = getLayoutInflater()
                .inflate(R.layout.view_native_display, nativeDisplayContainer, false);
        bindContent(display, unit.getContents().get(0), actionUrl -> handleAction(unit, actionUrl));
        display.findViewById(R.id.display_close).setOnClickListener(v -> closeNativeDisplay());

        FrameLayout.LayoutParams layoutParams;
        if (POSITION_FULL.equals(position)) {
            layoutParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            // Full covers the container and swallows touches, so nothing behind it is clickable.
            display.setClickable(true);
            display.setFocusable(true);
        } else {
            layoutParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            layoutParams.gravity = POSITION_BOTTOM.equals(position)
                    ? (Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL)
                    : (Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            applyCardMargins(layoutParams);
        }

        showDisplay(display, layoutParams, unit);
    }

    private void renderCarousel(CleverTapDisplayUnit unit) {
        View display = getLayoutInflater()
                .inflate(R.layout.view_native_display_carousel, nativeDisplayContainer, false);
        display.findViewById(R.id.display_close).setOnClickListener(v -> closeNativeDisplay());

        List<CleverTapDisplayUnitContent> contents = unit.getContents();
        ViewPager2 pager = display.findViewById(R.id.carousel_pager);
        pager.setAdapter(new CarouselAdapter(contents, actionUrl -> handleAction(unit, actionUrl)));

        setUpIndicator(display.findViewById(R.id.carousel_indicator), pager, contents.size());

        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        layoutParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        applyCardMargins(layoutParams);
        showDisplay(display, layoutParams, unit);
    }

    /** Keeps Top / Bottom / Carousel displays inset from the screen edges. */
    private void applyCardMargins(FrameLayout.LayoutParams layoutParams) {
        int margin = (int) (12 * getResources().getDisplayMetrics().density);
        layoutParams.setMargins(margin, margin, margin, margin);
    }

    /** A row of dots, with the current page highlighted. */
    private void setUpIndicator(LinearLayout indicator, ViewPager2 pager, int pageCount) {
        indicator.removeAllViews();
        if (pageCount < 2) {
            indicator.setVisibility(View.GONE);
            return;
        }

        int size = (int) (8 * getResources().getDisplayMetrics().density);
        int margin = size / 2;
        for (int i = 0; i < pageCount; i++) {
            View dot = new View(this);
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(size, size);
            dotParams.setMargins(margin, 0, margin, 0);
            dot.setLayoutParams(dotParams);
            dot.setBackgroundResource(R.drawable.dot_indicator);
            dot.setAlpha(i == 0 ? 1f : 0.3f);
            indicator.addView(dot);
        }

        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                for (int i = 0; i < indicator.getChildCount(); i++) {
                    indicator.getChildAt(i).setAlpha(i == position ? 1f : 0.3f);
                }
            }
        });
    }

    private void showDisplay(View display, FrameLayout.LayoutParams layoutParams,
            CleverTapDisplayUnit unit) {
        nativeDisplayContainer.removeAllViews();
        nativeDisplayContainer.addView(display, layoutParams);
        emptyState.setVisibility(View.GONE);
        // The viewed event goes out once the display is actually on screen.
        display.post(() -> markViewed(unit));
    }

    /** Fills in whatever the campaign content provides; hides the rest. */
    static void bindContent(View root, CleverTapDisplayUnitContent content,
            ActionClickListener actionClickListener) {
        TextView title = root.findViewById(R.id.display_title);
        setTextOrHide(title, content.getTitle());
        setTextOrHide(root.findViewById(R.id.display_message), content.getMessage());

        ImageView image = root.findViewById(R.id.display_image);
        String media = content.getMedia();
        if (!TextUtils.isEmpty(media) && !content.mediaIsVideo() && !content.mediaIsAudio()) {
            loadImage(media, image);
        } else {
            image.setVisibility(View.GONE);
        }

        View action = root.findViewById(R.id.display_action);
        final String actionUrl = content.getActionUrl();
        if (TextUtils.isEmpty(actionUrl)) {
            action.setVisibility(View.GONE);
        } else {
            action.setVisibility(View.VISIBLE);
            action.setOnClickListener(v -> actionClickListener.onActionClick(actionUrl));
        }
    }

    private static void setTextOrHide(TextView textView, String text) {
        if (TextUtils.isEmpty(text)) {
            textView.setVisibility(View.GONE);
        } else {
            textView.setText(text);
            textView.setVisibility(View.VISIBLE);
        }
    }

    private void handleAction(CleverTapDisplayUnit unit, String actionUrl) {
        CleverTapAPI cleverTapAPI = CleverTapAPI.getDefaultInstance(this);
        if (cleverTapAPI != null && unit.getUnitID() != null) {
            cleverTapAPI.pushDisplayUnitClickedEventForID(unit.getUnitID());
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(actionUrl)));
        } catch (Exception e) {
            Toast.makeText(this, R.string.error_invalid_action_url, Toast.LENGTH_SHORT).show();
        }
    }

    private void markViewed(CleverTapDisplayUnit unit) {
        String unitId = unit.getUnitID();
        if (TextUtils.isEmpty(unitId) || !viewedUnitIds.add(unitId)) {
            return;
        }
        CleverTapAPI cleverTapAPI = CleverTapAPI.getDefaultInstance(this);
        if (cleverTapAPI != null) {
            cleverTapAPI.pushDisplayUnitViewedEventForID(unitId);
        }
    }

    /** Close button: remove the display and go back to the empty state. */
    private void closeNativeDisplay() {
        nativeDisplayContainer.removeAllViews();
        showEmptyState();
    }

    private void showEmptyState() {
        emptyStateTitle.setText(R.string.empty_state_title);
        emptyStateSubtitle.setText(R.string.empty_state_subtitle);
        emptyStateSubtitle.setVisibility(View.VISIBLE);
        emptyState.setVisibility(View.VISIBLE);
    }

    private void showUnsupported() {
        nativeDisplayContainer.removeAllViews();
        emptyStateTitle.setText(R.string.unsupported_native_display);
        emptyStateSubtitle.setVisibility(View.GONE);
        emptyState.setVisibility(View.VISIBLE);
    }

    /** Loads a campaign image into the ImageView, keeping its aspect ratio. */
    static void loadImage(final String url, final ImageView target) {
        target.setTag(url);
        Bitmap cached = IMAGE_CACHE.get(url);
        if (cached != null) {
            target.setImageBitmap(cached);
            target.setVisibility(View.VISIBLE);
            return;
        }

        target.setVisibility(View.GONE);
        IMAGE_EXECUTOR.execute(() -> {
            final Bitmap bitmap = downloadBitmap(url);
            target.post(() -> {
                if (bitmap == null || !url.equals(target.getTag())) {
                    return;
                }
                IMAGE_CACHE.put(url, bitmap);
                target.setImageBitmap(bitmap);
                target.setVisibility(View.VISIBLE);
            });
        });
    }

    private static Bitmap downloadBitmap(String url) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            connection.setInstanceFollowRedirects(true);
            InputStream stream = connection.getInputStream();
            try {
                return BitmapFactory.decodeStream(stream);
            } finally {
                stream.close();
            }
        } catch (Exception e) {
            // Missing or broken media must not crash the demo.
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
