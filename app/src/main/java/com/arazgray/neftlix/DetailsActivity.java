package com.arazgray.neftlix;

import android.content.Intent;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DetailsActivity extends AppCompatActivity {
    public static final String EXTRA_URL = "url";
    public static final String EXTRA_TITLE = "title";

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final CatalogRepository repository = new CatalogRepository();
    private Ui ui;
    private ScrollView pageScroll;
    private View watchListBox;
    private LinearLayout page;
    private TextView status;
    private WatchlistStore watchlistStore;
    private ImageView backdropView;
    private FrameLayout loadingOverlay;
    private TextView loadingLabel;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashLogger.install(this);
        ui = new Ui(this);
        watchlistStore = new WatchlistStore(new java.io.File(getFilesDir(), "watchlist.json"));

        String url = getIntent().getStringExtra(EXTRA_URL);
        final String fallbackTitle = getIntent().getStringExtra(EXTRA_TITLE);
        if (url == null || url.isEmpty()) {
            Toast.makeText(this, getString(R.string.d_bad_url), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        LinearLayout root = ui.column();

        LinearLayout toolbar = ui.row();
        toolbar.setPadding(ui.dp(Ui.PAGE_PAD), ui.dp(10), ui.dp(Ui.PAGE_PAD), ui.dp(4));
        
        toolbar.setBackgroundColor(0xB30A0A0C);
        toolbar.setElevation(ui.dp(16));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo_transparent);
        logo.setAdjustViewBounds(true);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setFocusable(true);
        logo.setClickable(true);
        logo.setOnClickListener(v -> goHome());
        LinearLayout.LayoutParams logoParams = ui.params(ui.dp(96), ui.dp(34));
        logoParams.setMarginEnd(ui.dp(12));
        toolbar.addView(logo, logoParams);

        TextView homeBtn = ui.ghostButton(getString(R.string.nav_home), R.drawable.ic_home);
        homeBtn.setOnClickListener(v -> goHome());
        LinearLayout.LayoutParams homeParams = ui.params(-2, ui.dp(42));
        homeParams.setMarginEnd(ui.dp(8));
        toolbar.addView(homeBtn, homeParams);

        TextView back = ui.ghostButton(getString(R.string.back), R.drawable.ic_back);
        back.setOnClickListener(v -> finish());
        toolbar.addView(back, ui.params(-2, ui.dp(42)));

        status = ui.text("", 13, Ui.TEXT_DIM);
        status.setSingleLine(true);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams statusParams = ui.params(0, -2, 1f);
        statusParams.setMarginStart(ui.dp(14));
        toolbar.addView(status, statusParams);
        root.addView(toolbar, ui.params(-1, -2));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        page = ui.column();
        page.setClipChildren(false);
        page.setPadding(ui.dp(Ui.PAGE_PAD), ui.dp(4), ui.dp(Ui.PAGE_PAD), ui.dp(30));
        scroll.addView(page);
        pageScroll = scroll;
        root.addView(scroll, ui.params(-1, 0, 1f));

        backdropView = new ImageView(this);
        backdropView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        backdropView.setAlpha(0.42f);

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Ui.BG);
        frame.addView(backdropView, new FrameLayout.LayoutParams(-1, -1));
        frame.addView(ui.scrim(GradientDrawable.Orientation.BOTTOM_TOP,
                        0xFF0A0A0C, 0xB30A0A0C, 0x400A0A0C, 0x000A0A0C),
                new FrameLayout.LayoutParams(-1, -1));
        frame.addView(ui.scrim(GradientDrawable.Orientation.TOP_BOTTOM,
                        0xD90A0A0C, 0x400A0A0C, 0x000A0A0C),
                new FrameLayout.LayoutParams(-1, -1, Gravity.TOP));
        frame.addView(root, new FrameLayout.LayoutParams(-1, -1));

        loadingOverlay = centeredOverlay();
        frame.addView(loadingOverlay, new FrameLayout.LayoutParams(-1, -1));
        setContentView(frame);

        showLoading(getString(R.string.loading_catalog));
        io.execute(() -> {
            try {
                final ItemDetails details = repository.loadItem(url);
                runOnUiThread(() -> {
                    try {
                        hideLoading();
                        if (details.backdropUrl != null && !details.backdropUrl.isEmpty()) {
                            ui.loadCover(backdropView, details.backdropUrl);
                        }
                        renderItem(details, fallbackTitle);
                    } catch (Throwable error) {
                        hideLoading();
                        status.setText(getString(R.string.d_err_render));
                        addSmallText(CrashLogger.describe(this, error));
                    }
                });
            } catch (Throwable e) {
                runOnUiThread(() -> {
                    hideLoading();
                    status.setText(getString(R.string.d_err_page));
                    addSmallText(CrashLogger.describe(this, e));
                });
            }
        });
    }

    private FrameLayout centeredOverlay() {
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0xCC000000);
        overlay.setClickable(true);
        overlay.setFocusable(true);
        LinearLayout card = ui.column();
        card.setGravity(Gravity.CENTER);
        card.setBackground(ui.stroked(Ui.SURFACE, 14, 1, Ui.HAIRLINE));
        card.setPadding(ui.dp(30), ui.dp(22), ui.dp(30), ui.dp(22));
        android.widget.ProgressBar spinner = new android.widget.ProgressBar(this);
        LinearLayout.LayoutParams spinnerParams = ui.params(ui.dp(42), ui.dp(42));
        spinnerParams.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(spinner, spinnerParams);
        loadingLabel = ui.text("", 13, Ui.TEXT_DIM);
        loadingLabel.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams labelParams = ui.params(-2, -2);
        labelParams.topMargin = ui.dp(12);
        labelParams.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(loadingLabel, labelParams);
        overlay.addView(card, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        return overlay;
    }

    private void showLoading(String text) {
        if (loadingOverlay == null) return;
        if (text != null && loadingLabel != null) loadingLabel.setText(text);
        loadingOverlay.setVisibility(View.VISIBLE);
    }

    private void hideLoading() {
        if (loadingOverlay != null) loadingOverlay.setVisibility(View.GONE);
    }

    private void renderItem(ItemDetails details, String fallbackTitle) {
        page.removeAllViews();
        String rawTitle = details.title == null || details.title.isEmpty() ? fallbackTitle : details.title;
        String title = cleanTitle(rawTitle);
        status.setText(summaryOf(details));

        addHeader(title, details);

        if (details.groups.isEmpty() && details.story.isEmpty()) {
            page.addView(note(getString(R.string.d_no_info)));
            return;
        }

        LinearLayout columns = ui.row();
        columns.setGravity(Gravity.TOP);
        LinearLayout infoColumn = ui.column();
        columns.addView(infoColumn, ui.params(0, -2, 1f));
        LinearLayout leftColumn = ui.column();
        LinearLayout.LayoutParams leftParams = ui.params(0, -2, 1.15f);
        leftParams.setMarginStart(ui.dp(20));
        columns.addView(leftColumn, leftParams);
        page.addView(columns, ui.withTop(-1, -2, 4));

        if (!details.story.isEmpty() || !details.genres.isEmpty() || !details.flags.isEmpty()) {
            addInfoPanel(infoColumn, details);
        }
        if (!details.comments.isEmpty()) {
            leftColumn.addView(ui.expandable(getString(R.string.d_comments, ui.digits(details.comments.size())),
                    commentsView(details), 0));
        }
        if (!details.groups.isEmpty()) {
            LinearLayout watchList = ui.column();
            addWatchGroups(watchList, details);
            watchListBox = ui.expandable(getString(R.string.d_playlist), watchList, 0, this::scrollPageToBottom);
            leftColumn.addView(watchListBox);
        }
        focusFirst();
    }

    static String cleanTitle(String raw) {
        return DisplayText.cleanTitle(raw);
    }

    private String summaryOf(ItemDetails details) {
        StringBuilder summary = new StringBuilder();
        int links = countLinks(details);
        if (!details.imdbRating.isEmpty()) summary.append("IMDb ").append(details.imdbRating);
        if (!details.satisfaction.isEmpty()) {
            if (summary.length() > 0) summary.append(" · ");
            summary.append(getString(R.string.d_rating, details.satisfaction));
        }
        if (links > 0) {
            if (summary.length() > 0) summary.append(" · ");
            summary.append(getString(R.string.d_links, ui.digits(links)));
        }
        return summary.toString();
    }

    private void addHeader(String title, ItemDetails details) {
        LinearLayout header = ui.row();
        header.setGravity(Gravity.TOP);

        if (details.coverUrl != null && !details.coverUrl.isEmpty()) {
            ImageView poster = new ImageView(this);
            poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
            poster.setBackground(ui.rounded(Ui.SURFACE_2, Ui.RADIUS_CARD));
            try {
                poster.setClipToOutline(true);
            } catch (Exception ignored) {
            }
            ui.loadCover(poster, details.coverUrl);
            
            float posterWidth = 150f;
            LinearLayout.LayoutParams posterParams =
                    ui.params(ui.dp(posterWidth), ui.dp(posterWidth * 3f / 2f));
            posterParams.bottomMargin = ui.dp(8);
            header.addView(poster, posterParams);
        }

        LinearLayout info = ui.column();
        info.setPadding(0, ui.dp(2), 0, 0);
        TextView titleView = ui.text(title, 23, Ui.TEXT, true);
        titleView.setMaxLines(3);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(titleView);

        LinearLayout tags = ui.row();
        tags.setPadding(0, ui.dp(12), 0, 0);
        boolean first = true;
        if (!details.imdbRating.isEmpty()) {
            tags.addView(ui.tagPill("IMDb ‏" + details.imdbRating + "/10", ui.brand, ui.brand, Ui.TEXT, true));
            first = false;
        }
        if (!details.satisfaction.isEmpty()) {
            first = addTag(tags, getString(R.string.d_rating, details.satisfaction), first);
        }
        first = addTag(tags, ui.typeName(typeOf(details)), first);
        int links = countLinks(details);
        if (links > 0) {
            addTag(tags, getString(R.string.d_links, ui.digits(links)), first);
        }
        info.addView(tags);

        LinearLayout actions = ui.row();
        actions.setPadding(0, ui.dp(18), 0, 0);
        if (!details.groups.isEmpty()) {
            TextView free = ui.ghostButton(getString(R.string.d_free_play), R.drawable.ic_play);
            free.setTag("play");
            free.setOnClickListener(v -> jumpToPlaylist());
            actions.addView(free, ui.params(-2, ui.dp(44)));
        }
        TextView trailer = ui.ghostButton(getString(R.string.d_trailer), R.drawable.ic_play);
        trailer.setOnClickListener(v -> playTrailer(title));
        LinearLayout.LayoutParams trailerParams = ui.params(-2, ui.dp(44));
        trailerParams.setMarginStart(ui.dp(10));
        actions.addView(trailer, trailerParams);
        final String intentUrl = getIntent().getStringExtra(EXTRA_URL);
        final String targetUrl = (details.url != null && !details.url.isEmpty()) ? details.url : intentUrl;
        final BrowseItem savedItem = new BrowseItem(
                title, "", details.coverUrl, targetUrl, typeOf(details), "");
        final TextView saved = ui.ghostButton(getString(R.string.d_watchlist), R.drawable.ic_bookmark);
        LinearLayout.LayoutParams savedParams = ui.params(-2, ui.dp(44));
        savedParams.setMarginStart(ui.dp(10));
        tintSavedIcon(saved, watchlistStore.contains(targetUrl));
        saved.setOnFocusChangeListener((v, hasFocus) -> v.setBackground(hasFocus
                ? ui.stroked(Ui.GLASS, 20, 2, ui.brand)
                : ui.stroked(Ui.GLASS, 20, 1, Ui.HAIRLINE)));
        saved.setOnClickListener(v -> {
            boolean now = watchlistStore.toggle(savedItem);
            tintSavedIcon(saved, now);
            Toast.makeText(this,
                    now ? getString(R.string.d_added) : getString(R.string.d_removed),
                    Toast.LENGTH_SHORT).show();
        });
        actions.addView(saved, savedParams);
        info.addView(actions);

        LinearLayout.LayoutParams infoParams = ui.params(0, -2, 1f);
        infoParams.setMarginStart(ui.dp(16));
        header.addView(info, infoParams);
        page.addView(header, ui.withTop(-1, -2, 2));
    }

    private void tintSavedIcon(TextView saved, boolean inList) {
        for (android.graphics.drawable.Drawable drawable : saved.getCompoundDrawablesRelative()) {
            if (drawable != null) drawable.setTint(inList ? ui.brand : Ui.TEXT);
        }
        saved.invalidate();
    }

    private boolean addTag(LinearLayout row, String label, boolean first) {
        TextView pill = ui.tagPill(label, Ui.GLASS, Ui.HAIRLINE, Ui.TEXT_DIM, false);
        LinearLayout.LayoutParams params = ui.params(-2, -2);
        if (!first) params.setMarginStart(ui.dp(8));
        row.addView(pill, params);
        return false;
    }

    private String typeOf(ItemDetails details) {
        for (DownloadGroup group : details.groups) {
            if (group.season) return "series";
        }
        return details.url != null && details.url.contains("/series/") ? "series" : "movie";
    }

    private void addInfoPanel(LinearLayout parent, ItemDetails details) {
        LinearLayout panel = ui.panel();

        if (!details.genres.isEmpty() || !details.flags.isEmpty()) {
            LinearLayout genres = ui.row();
            genres.setGravity(Gravity.TOP);
            boolean first = true;
            for (String genre : details.genres) {
                TextView pill = ui.tagPill(ui.siteTitle(genre), 0x00000000, ui.brand, Ui.TEXT, false);
                LinearLayout.LayoutParams params = ui.params(-2, -2);
                if (!first) params.setMarginStart(ui.dp(8));
                genres.addView(pill, params);
                first = false;
            }
            panel.addView(genres);

            LinearLayout flags = ui.row();
            flags.setGravity(Gravity.TOP);
            flags.setPadding(0, ui.dp(8), 0, 0);
            first = true;
            for (String flag : details.flags) {
                TextView pill = ui.tagPill(ui.siteTitle(flag), Ui.GLASS, Ui.HAIRLINE, Ui.TEXT_DIM, false);
                LinearLayout.LayoutParams params = ui.params(-2, -2);
                if (!first) params.setMarginStart(ui.dp(8));
                flags.addView(pill, params);
                first = false;
            }
            panel.addView(flags);
        }

        if (!details.story.isEmpty()) {
            TextView story = ui.text(details.story, 14, 0xFFE6E6EC);
            story.setLineSpacing(0, 1.5f);
            story.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
            panel.addView(story, ui.withTop(-1, -2, 14));
        }

        parent.addView(panel);
    }

    private void scrollPageToBottom() {
        if (pageScroll == null || page == null) return;
        pageScroll.post(() -> pageScroll.smoothScrollTo(0, page.getBottom()));
    }

    private void jumpToPlaylist() {
        if (!(watchListBox instanceof android.view.ViewGroup)) return;
        android.view.ViewGroup box = (android.view.ViewGroup) watchListBox;
        if (box.getChildCount() < 2) return;
        View summary = box.getChildAt(0);
        View content = box.getChildAt(1);
        if (content.getVisibility() != View.VISIBLE) summary.performClick();
        content.post(() -> {
            View first = findFirstFocusable(content);
            if (first != null) first.requestFocus();
        });
    }

    private void addWatchGroups(LinearLayout parent, ItemDetails details) {
        for (DownloadGroup group : details.groups) {
            if (group.season) {
                LinearLayout seasonContent = ui.column();
                for (DownloadCategory category : group.categories) addCategory(seasonContent, category);
                String title = ui.siteTitle(group.title)
                        + (group.status == null || group.status.isEmpty() ? "" : "  ·  " + ui.siteTitle(group.status));
                parent.addView(ui.expandable(title, seasonContent, 0, this::scrollPageToBottom));
            } else {
                for (DownloadCategory category : group.categories) addCategory(parent, category);
            }
        }
    }

    private void addCategory(LinearLayout parent, DownloadCategory category) {
        LinearLayout content = ui.column();
        for (DownloadOption option : category.options) {
            
            if (option.links.size() == 1) {
                content.addView(singlePlayButton(option));
            } else {
                content.addView(ui.expandable(optionLabel(option), linkGrid(option), 2,
                        this::scrollPageToBottom));
            }
        }
        String title = category.title == null || category.title.isEmpty() ? getString(R.string.d_play) : ui.siteTitle(category.title);
        parent.addView(ui.expandable(title, content, 1, this::scrollPageToBottom));
    }

    private View singlePlayButton(DownloadOption option) {
        final MediaLink only = option.links.get(0);
        TextView play = ui.rowButton(singleLabel(option), R.drawable.ic_play, false);
        play.setOnClickListener(v -> play(only));
        LinearLayout.LayoutParams params = ui.params(-1, -2);
        params.bottomMargin = ui.dp(12);
        params.setMarginStart(ui.dp(32));
        play.setLayoutParams(params);
        return play;
    }

    private String singleLabel(DownloadOption option) {
        StringBuilder label = new StringBuilder();
        if (option.quality != null && !option.quality.isEmpty()) label.append(option.quality);
        if (option.encoder != null && !option.encoder.isEmpty()) {
            if (label.length() > 0) label.append("  ·  ");
            label.append(option.encoder);
        }
        if (label.length() == 0) label.append(getString(R.string.d_play));
        return label.toString();
    }

    private String optionLabel(DownloadOption option) {
        StringBuilder label = new StringBuilder();
        if (option.quality != null && !option.quality.isEmpty()) label.append(option.quality);
        if (option.encoder != null && !option.encoder.isEmpty()) {
            if (label.length() > 0) label.append("  ·  ");
            label.append(option.encoder);
        }
        if (label.length() == 0) label.append(getString(R.string.d_play));
        label.append("  ·  ").append(getString(R.string.d_links, ui.digits(option.links.size())));
        return label.toString();
    }

    private View linkGrid(DownloadOption option) {
        int columns = 3;
        LinearLayout container = ui.column();
        container.setPadding(0, ui.dp(8), 0, ui.dp(2));
        List<View> rowCards = new ArrayList<>();
        for (final MediaLink link : option.links) {
            String label = ui.persian ? DisplayText.watchLabel(link.label) : CatalogLabels.english(link.label);
            TextView button = ui.gridButton(label, R.drawable.ic_play);
            button.setOnClickListener(v -> play(link));
            rowCards.add(button);
            if (rowCards.size() == columns) {
                container.addView(linkRow(rowCards, columns));
                rowCards = new ArrayList<>();
            }
        }
        if (!rowCards.isEmpty()) container.addView(linkRow(rowCards, columns));
        return container;
    }

    private LinearLayout linkRow(List<View> buttons, int columns) {
        List<View> cells = new ArrayList<>(buttons);
        while (cells.size() < columns) {
            
            cells.add(new View(this));
        }
        LinearLayout row = ui.gridRow(cells);
        LinearLayout.LayoutParams params = ui.params(-1, -2);
        params.bottomMargin = ui.dp(8);
        params.setMarginStart(ui.dp(8));
        row.setLayoutParams(params);
        return row;
    }

    private void play(MediaLink link) {
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra(PlayerActivity.EXTRA_URL, link.url);
        intent.putExtra(PlayerActivity.EXTRA_TITLE, link.label);
        startActivity(intent);
    }

    private void playTrailer(String title) {
        String query = DisplayText.trailerQuery(title);
        try {
            Intent search = new Intent(Intent.ACTION_SEARCH);
            search.setPackage("com.google.android.youtube");
            search.putExtra("query", query);
            search.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(search);
        } catch (Exception first) {
            try {
                String url = "https://www.youtube.com/results?search_query="
                        + java.net.URLEncoder.encode(query, "UTF-8");
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
            } catch (Exception second) {
                Toast.makeText(this, getString(R.string.d_trailer_missing), Toast.LENGTH_LONG).show();
            }
        }
    }

    private View commentsView(ItemDetails details) {
        LinearLayout container = ui.column();
        container.setPadding(0, ui.dp(4), 0, 0);
        for (CommentItem comment : details.comments) {
            LinearLayout card = ui.column();
            card.setBackground(ui.stroked(Ui.SURFACE, Ui.RADIUS_CARD, 1, 0x14FFFFFF));
            card.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(14));
            LinearLayout.LayoutParams cardParams = ui.params(-1, -2);
            cardParams.bottomMargin = ui.dp(10);
            card.setLayoutParams(cardParams);

            String who = comment.author.isEmpty() ? getString(R.string.d_by_user) : comment.author;
            TextView head = ui.text(who + (comment.time.isEmpty() ? "" : "  ·  " + comment.time),
                    12, ui.brand, true);
            head.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
            card.addView(head);

            TextView body = ui.text(comment.text, 14, Ui.TEXT_DIM);
            body.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
            body.setLineSpacing(0, 1.35f);
            card.addView(body, ui.withTop(-1, -2, 6));
            container.addView(card);
        }
        return container;
    }

    private int countLinks(ItemDetails details) {
        int n = 0;
        for (DownloadGroup g : details.groups)
            for (DownloadCategory c : g.categories)
                for (DownloadOption o : c.options) n += o.links.size();
        return n;
    }

    private TextView note(String text) {
        TextView view = ui.dim(text, 14);
        view.setPadding(ui.dp(Ui.PAGE_PAD), ui.dp(8), ui.dp(Ui.PAGE_PAD), ui.dp(12));
        return view;
    }

    private void addSmallText(String text) {
        page.addView(note(text == null ? "" : text));
    }

    private void focusFirst() {
        page.post(() -> {
            View play = findTagged(page, "play");
            if (play != null) {
                play.requestFocus();
                return;
            }
            View first = findFirstFocusable(page);
            if (first != null) first.requestFocus();
        });
    }

    private View findFirstFocusable(View root) {
        if (root.isFocusable()) return root;
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findFirstFocusable(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private View findTagged(View root, String tag) {
        if (tag.equals(root.getTag()) && root.isFocusable()) return root;
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findTagged(group.getChildAt(i), tag);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void goHome() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }
}
