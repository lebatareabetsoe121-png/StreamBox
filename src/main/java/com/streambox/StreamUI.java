package com.streambox;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import org.cef.CefApp;
import org.cef.CefClient;
import org.cef.browser.CefBrowser;
import org.cef.handler.CefLoadHandlerAdapter;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.JFXPanel;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.util.Duration;

public class StreamUI extends Application {

    // fixed dimensions
    private static final double POSTER_HEIGHT = 300;
    private static final double CARD_PADDING = 10;
    private static final double NAME_HEIGHT = 36;
    private static final double CARD_HEIGHT = POSTER_HEIGHT + 8 + NAME_HEIGHT + 2 * CARD_PADDING;
    private static final double TAG_EXTRA = 28;
    private static final double GLOW_ROOM = 10;
    private static final double GAP = 15;
    private static final double ARROW_W = 40;
    private static final double ARROW_HEIGHT = 320;
    private static final double ROW_SPACING = 15;
    private static final double ROOT_PAD_X = 30;
    private static final double CATEGORY_GAP = 0;
    private static final double TITLE_GAP = 4;
    private static final int VISIBLE = 5;

    // Control strips around the video window
    private static final double VIDEO_TOP = 80;
    private static final double VIDEO_BOTTOM = 100;
    private static final int MIN_LOADING_MS = 2200;
    private static final int MAX_LOADING_MS = 4500;

    private double cardWidth = 200;
    private double posterWidth = 180;
    private double scrollWidth = 1060;
    private String currentFilter = "";

    private static CefApp cefApp;
    private volatile CefClient client;
    private volatile CefBrowser browser;
    private Stage stage;

    // Video window 
    private JFrame videoWindow;
    private javax.swing.JPanel videoRoot;
    private java.awt.CardLayout cards;
    private javax.swing.Timer spinTimer;
    private volatile boolean videoOpen = false;
    private volatile boolean videoShown = false;
    private volatile boolean pageLoaded = false;
    private volatile long openedAt = 0;
    private volatile int session = 0;

    // Overlay control labels (fields so open/close can update them)
    private Label videoTitleLabel;
    private Label playPauseLabel;

    private StackPane mainContainer;
    private VBox contentContainer;
    private ScrollPane mainScroll;
    private VBox rowsContainer;
    private Timeline scrollAnimation;
    private SoundManager soundManager;

    private final List<RowRef> rows = new ArrayList<>();

    private static class RowRef {
        ScrollPane scroll; HBox cards;
        RowRef(ScrollPane s, HBox c){ scroll=s; cards=c; }
    }

    public static void setCefApp(CefApp app) { cefApp = app; }

    private void computeLayout(double sceneWidth) {
        double available = Math.floor(sceneWidth - 2 * ROOT_PAD_X - 2 * ARROW_W - 2 * ROW_SPACING - 4);
        cardWidth = Math.floor((available - (VISIBLE - 1) * GAP) / VISIBLE);
        posterWidth = cardWidth - 2 * CARD_PADDING;
        scrollWidth = VISIBLE * cardWidth + (VISIBLE - 1) * GAP;
    }

    @Override
    public void start(Stage primaryStage) {
        soundManager = new SoundManager();
        stage = primaryStage;

        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        double sceneWidth = Math.min(1330, screen.getWidth() - 20);
        double sceneHeight = Math.min(900, screen.getHeight() - 40);

        computeLayout(sceneWidth);

        contentContainer = createMainContent();
        mainContainer = new StackPane(contentContainer, createVideoOverlay());
        mainContainer.setStyle("-fx-background-color: #0a0a0a;");

        Scene scene = new Scene(mainContainer, sceneWidth, sceneHeight);
        scene.getStylesheets().add(getClass().getResource("/dark-scrollbars.css").toExternalForm());

        primaryStage.setTitle("StreamBox - Demo");
        primaryStage.setScene(scene);
        primaryStage.setResizable(true);
        primaryStage.setMinWidth(900);
        primaryStage.setMinHeight(620);
        primaryStage.setOnCloseRequest(event -> {
            CefBrowser b = browser;
            if (b != null) b.close(true);
            if (cefApp != null) cefApp.dispose();
            Platform.exit(); System.exit(0);
        });
        primaryStage.show();

        primaryStage.setX(screen.getMinX() + (screen.getWidth() - primaryStage.getWidth()) / 2);
        primaryStage.setY(screen.getMinY());

        followStage(primaryStage);
    }

    private VBox createMainContent() {
        VBox root = new VBox(20);
        root.setPadding(new Insets(20, ROOT_PAD_X, 20, ROOT_PAD_X));
        root.setStyle("-fx-background-color: #0a0a0a;");

        HBox header = new HBox(20);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(10, 0, 10, 0));

        Label logo = new Label("STREAMIFY");
        logo.setTextFill(Color.web("#e50914"));
        logo.setFont(Font.font("Arial", FontWeight.BOLD, 28));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        TextField search = new TextField();
        search.setPromptText("Search movies or genres...");
        String normalStyle = "-fx-background-color: #222; -fx-text-fill: white; -fx-prompt-text-fill: #888; " +
                             "-fx-border-color: #333; -fx-border-radius: 18; -fx-background-radius: 18; -fx-padding: 10 20; -fx-font-size: 14px;";
        String focusStyle  = "-fx-background-color: #222; -fx-text-fill: white; -fx-prompt-text-fill: #888; " +
                             "-fx-border-color: #e50914; -fx-border-radius: 18; -fx-background-radius: 18; -fx-padding: 10 20; -fx-font-size: 14px;";
        search.setStyle(normalStyle);
        search.setPrefWidth(320);

        search.focusedProperty().addListener((o, old, focused) -> search.setStyle(focused ? focusStyle : normalStyle));
        search.textProperty().addListener((o, old, txt) -> { currentFilter = txt; buildRows(txt); });

        Label bell = createIconLabel("🔔");
        Label avatar = createIconLabel("G");
        avatar.setStyle("-fx-background-color: #e50914; -fx-text-fill: white; -fx-padding: 10 14; " +
                "-fx-background-radius: 50%; -fx-font-weight: bold; -fx-font-size: 16px; -fx-cursor: hand;");

        header.getChildren().addAll(logo, spacer, search, bell, avatar);

        rowsContainer = new VBox(CATEGORY_GAP);
        buildRows("");

        mainScroll = new ScrollPane(rowsContainer);
        mainScroll.setFitToWidth(true);
        mainScroll.setStyle("-fx-background-color: transparent; -fx-border-color: transparent; -fx-padding: 0;");
        mainScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        mainScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);

        mainScroll.addEventFilter(ScrollEvent.SCROLL, e -> {
            double range = rowsContainer.getHeight() - mainScroll.getViewportBounds().getHeight();
            if (range > 0 && e.getDeltaY() != 0) {
                double v = mainScroll.getVvalue() - (e.getDeltaY() * 2) / range;
                mainScroll.setVvalue(Math.max(0, Math.min(1, v)));
                e.consume();
            }
        });

        VBox.setVgrow(mainScroll, Priority.ALWAYS);
        root.getChildren().addAll(header, mainScroll);
        return root;
    }

    private void buildRows(String filter) {
        rowsContainer.getChildren().clear();
        rows.clear();
        String f = filter == null ? "" : filter.trim().toLowerCase();

        if (f.isEmpty()) {
            addRow("Action", getActionMovies(), false);
            addRow("Comedy", getComedyMovies(), false);
            addRow("Thriller", getThrillerMovies(), false);
        } else {
            List<Movie> allMovies = new ArrayList<>();
            allMovies.addAll(getActionMovies());
            allMovies.addAll(getComedyMovies());
            allMovies.addAll(getThrillerMovies());
            List<Movie> matches = new ArrayList<>();
            for (Movie m : allMovies) if (m.getTitle().toLowerCase().contains(f)) matches.add(m);

            if (matches.isEmpty()) {
                Label noResults = new Label("No results found for \"" + filter + "\"");
                noResults.setTextFill(Color.GRAY);
                noResults.setFont(Font.font("Arial", 22));
                noResults.setPadding(new Insets(60, 0, 0, 0));
                rowsContainer.getChildren().add(noResults);
            } else {
                addRow("Search Results", matches, true);
            }
        }
    }

    private void addRow(String title, List<Movie> movies, boolean showCategoryTag) {
        if (movies.isEmpty()) return;

        VBox rowContainer = new VBox(TITLE_GAP);
        Label rowTitle = new Label(title);
        rowTitle.setTextFill(Color.WHITE);
        rowTitle.setFont(Font.font("Arial", FontWeight.BOLD, 20));

        HBox cardsBox = new HBox(GAP);
        cardsBox.setPadding(new Insets(GLOW_ROOM, 0, GLOW_ROOM, 0));
        for (Movie m : movies) cardsBox.getChildren().add(createMovieCard(m, showCategoryTag));

        ScrollPane scroll = new ScrollPane(cardsBox);
        scroll.setPrefWidth(scrollWidth);
        scroll.setMinWidth(scrollWidth);
        scroll.setMaxWidth(scrollWidth);

        double rowHeight = CARD_HEIGHT + 2 * GLOW_ROOM + (showCategoryTag ? TAG_EXTRA : 0);
        scroll.setPrefHeight(rowHeight);
        scroll.setMinHeight(rowHeight);
        scroll.setMaxHeight(rowHeight);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setFitToHeight(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-border-color: transparent; "
                + "-fx-padding: 0; -fx-background-insets: 0;");

        StackPane leftArrow  = createCustomArrow("‹", -1, scroll);
        StackPane rightArrow = createCustomArrow("›",  1, scroll);

        HBox rowBody = new HBox(ROW_SPACING, leftArrow, scroll, rightArrow);
        rowBody.setAlignment(Pos.TOP_LEFT);
        rowContainer.getChildren().addAll(rowTitle, rowBody);
        rowsContainer.getChildren().add(rowContainer);
        rows.add(new RowRef(scroll, cardsBox));
    }

    private StackPane createCustomArrow(String symbol, int direction, ScrollPane scrollPane) {
        Label label = new Label(symbol);
        label.setStyle("-fx-text-fill: white; -fx-font-size: 24px; -fx-font-weight: bold;");
        StackPane arrow = new StackPane(label);
        String normal = "-fx-background-color: rgba(30,30,30,0.85); -fx-background-radius: 10; -fx-padding: 10 12; -fx-cursor: hand;";
        String hover  = "-fx-background-color: #e50914; -fx-background-radius: 10; -fx-padding: 10 12; -fx-cursor: hand;";
        arrow.setStyle(normal);
        arrow.setMinWidth(ARROW_W); arrow.setPrefWidth(ARROW_W); arrow.setMaxWidth(ARROW_W);
        arrow.setMinHeight(ARROW_HEIGHT); arrow.setPrefHeight(ARROW_HEIGHT); arrow.setMaxHeight(ARROW_HEIGHT);
        double top = GLOW_ROOM + CARD_PADDING + POSTER_HEIGHT / 2 - ARROW_HEIGHT / 2;
        HBox.setMargin(arrow, new Insets(top, 0, 0, 0));
        arrow.setOnMouseEntered(e -> { arrow.setStyle(hover); soundManager.playHover(); });
        arrow.setOnMouseExited(e -> arrow.setStyle(normal));
        arrow.setOnMouseClicked(e -> { soundManager.playClick(); scrollBy(direction, scrollPane); });
        return arrow;
    }

    private void scrollBy(int direction, ScrollPane scrollPane) {
        double maxScroll = scrollPane.getContent().getBoundsInLocal().getWidth()
                         - scrollPane.getViewportBounds().getWidth();
        if (maxScroll <= 0) return;
        double page = (cardWidth + GAP) * VISIBLE - GAP;
        double currentPx = scrollPane.getHvalue() * maxScroll;
        double targetPx = Math.max(0, Math.min(maxScroll, currentPx + direction * page));
        if (scrollAnimation != null) scrollAnimation.stop();
        scrollAnimation = new Timeline(new KeyFrame(Duration.millis(450),
                new KeyValue(scrollPane.hvalueProperty(), targetPx / maxScroll, Interpolator.EASE_BOTH)));
        scrollAnimation.play();
    }

    private VBox createMovieCard(Movie movie, boolean showCategoryTag) {
        Image image = new Image(movie.getThumbnailUrl(), true);
        ImageView poster = new ImageView(image);
        poster.setFitWidth(posterWidth);
        poster.setFitHeight(POSTER_HEIGHT);
        poster.setPreserveRatio(false);

        image.progressProperty().addListener((o, was, p) -> { if (p.doubleValue() >= 1.0) cropToFit(poster, image); });
        if (image.getProgress() >= 1.0) cropToFit(poster, image);

        Rectangle clip = new Rectangle(posterWidth, POSTER_HEIGHT);
        clip.setArcWidth(20); clip.setArcHeight(20);
        poster.setClip(clip);

        Label name = new Label(movie.getTitle());
        name.setTextFill(Color.WHITE);
        // --- CHANGE 1: Bolder, stronger font for movie titles ---
        name.setFont(Font.font("Arial", FontWeight.BOLD, 13)); 
        name.setMaxWidth(posterWidth);
        name.setWrapText(true);
        name.setAlignment(Pos.TOP_CENTER);
        name.setTextAlignment(TextAlignment.CENTER);
        name.setMinHeight(NAME_HEIGHT);

        VBox innerBox = new VBox(8, poster, name);
        innerBox.setAlignment(Pos.CENTER);
        innerBox.setPrefWidth(posterWidth);

        if (showCategoryTag) {
            Label tag = new Label(movie.getCategory().toUpperCase());
            tag.setStyle("-fx-background-color: #e50914; -fx-text-fill: white; " +
                         "-fx-font-size: 10px; -fx-font-weight: bold; -fx-padding: 2 8; " +
                         "-fx-background-radius: 10;");
            innerBox.getChildren().add(1, tag);
        }

        VBox card = new VBox(innerBox);
        card.setAlignment(Pos.TOP_CENTER);
        double cardHeight = CARD_HEIGHT + (showCategoryTag ? TAG_EXTRA : 0);
        card.setPrefSize(cardWidth, cardHeight);
        card.setMinSize(cardWidth, cardHeight);
        card.setMaxSize(cardWidth, cardHeight);
        card.setStyle("-fx-padding: 10; -fx-background-color: transparent; -fx-cursor: hand;");

        DropShadow redGlow = new DropShadow();
        redGlow.setColor(Color.web("#e50914"));
        redGlow.setRadius(15);
        redGlow.setSpread(0.3);

        card.setOnMouseEntered(e -> {
            soundManager.playHover();
            card.setEffect(redGlow);
            ScaleTransition st = new ScaleTransition(Duration.millis(200), poster);
            st.setToX(1.05); st.setToY(1.05); st.play();
        });
        card.setOnMouseExited(e -> {
            card.setEffect(null);
            ScaleTransition st = new ScaleTransition(Duration.millis(200), poster);
            st.setToX(1.0); st.setToY(1.0); st.play();
        });
        card.setOnMouseClicked(e -> {
            soundManager.playClick();
            openVideoPlayer(movie.getYoutubeId(), movie.getTitle());
        });
        return card;
    }

    private void cropToFit(ImageView view, Image image) {
        if (image.isError() || image.getWidth() <= 0 || image.getHeight() <= 0) return;
        double ratio = posterWidth / POSTER_HEIGHT;
        double w = image.getWidth();
        double h = image.getHeight();
        double vw = Math.min(w, h * ratio);
        double vh = vw / ratio;
        view.setViewport(new Rectangle2D((w - vw) / 2, (h - vh) / 2, vw, vh));
    }

    private StackPane createVideoOverlay() {
        StackPane overlay = new StackPane();
        overlay.setStyle("-fx-background-color: black;");
        overlay.setVisible(false);

        // Movie title 
        videoTitleLabel = new Label();
        videoTitleLabel.setTextFill(Color.WHITE);
        videoTitleLabel.setFont(Font.font("Arial", FontWeight.BOLD, 22));
        videoTitleLabel.setStyle("-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.85), 10, 0, 0, 2);");
        videoTitleLabel.setMaxWidth(620);
        videoTitleLabel.setWrapText(true);
        StackPane.setAlignment(videoTitleLabel, Pos.TOP_LEFT);
        StackPane.setMargin(videoTitleLabel, new Insets(28, 0, 0, 28));

        // Close button
        Label closeBtn = new Label("✕");
        closeBtn.setTextFill(Color.WHITE);
        closeBtn.setFont(Font.font("Arial", FontWeight.BOLD, 20));
        String closeNormal = "-fx-background-color: rgba(255,255,255,0.14); -fx-background-radius: 50; " +
                             "-fx-padding: 12 14; -fx-cursor: hand;";
        String closeHover  = "-fx-background-color: #e50914; -fx-background-radius: 50; " +
                             "-fx-padding: 12 14; -fx-cursor: hand;";
        closeBtn.setStyle(closeNormal);
        closeBtn.setOnMouseEntered(e -> closeBtn.setStyle(closeHover));
        closeBtn.setOnMouseExited(e -> closeBtn.setStyle(closeNormal));
        closeBtn.setOnMouseClicked(e -> { soundManager.playClick(); closeVideoPlayer(overlay); });
        StackPane.setAlignment(closeBtn, Pos.TOP_RIGHT);
        StackPane.setMargin(closeBtn, new Insets(24, 24, 0, 0));

        // Play / Pause button
        playPauseLabel = new Label("▶");
        playPauseLabel.setTextFill(Color.WHITE);
        playPauseLabel.setFont(Font.font("Arial", FontWeight.BOLD, 26));
        String ppNormal = "-fx-background-color: rgba(0,0,0,0.55); -fx-background-radius: 50; " +
                          "-fx-padding: 18; -fx-cursor: hand; " +
                          "-fx-border-color: rgba(255,255,255,0.45); -fx-border-radius: 50; -fx-border-width: 2;";
        String ppHover  = "-fx-background-color: rgba(229,9,20,0.85); -fx-background-radius: 50; " +
                          "-fx-padding: 18; -fx-cursor: hand; " +
                          "-fx-border-color: white; -fx-border-radius: 50; -fx-border-width: 2;";
        playPauseLabel.setStyle(ppNormal);
        playPauseLabel.setOnMouseEntered(e -> {
            playPauseLabel.setScaleX(1.15); playPauseLabel.setScaleY(1.15);
            playPauseLabel.setStyle(ppHover);
        });
        playPauseLabel.setOnMouseExited(e -> {
            playPauseLabel.setScaleX(1.0); playPauseLabel.setScaleY(1.0);
            playPauseLabel.setStyle(ppNormal);
        });
        playPauseLabel.setOnMouseClicked(e -> {
            soundManager.playClick();
            CefBrowser b = browser;
            if (b != null) {
                b.executeJavaScript(
                    "var v=document.querySelector('video'); if(v){ v.paused?v.play():v.pause(); }",
                    b.getURL(), 0);
                playPauseLabel.setText("▶".equals(playPauseLabel.getText()) ? "⏸" : "▶");
            }
        });
        StackPane.setAlignment(playPauseLabel, Pos.BOTTOM_CENTER);
        StackPane.setMargin(playPauseLabel, new Insets(0, 0, (VIDEO_BOTTOM - 60) / 2.0, 0));

        overlay.getChildren().addAll(videoTitleLabel, playPauseLabel, closeBtn);
        return overlay;
    }

    private void openVideoPlayer(String youtubeId, String movieTitle) {
        soundManager.playOpen();
        if (videoOpen) return;
        videoOpen = true;
        videoShown = false;
        pageLoaded = false;
        session++;
        openedAt = System.currentTimeMillis();

        StackPane overlay = (StackPane) mainContainer.getChildren().get(1);
        overlay.setVisible(true);

        videoTitleLabel.setText(movieTitle);
        videoTitleLabel.setOpacity(0);
        new Timeline(new KeyFrame(Duration.millis(600),
                new KeyValue(videoTitleLabel.opacityProperty(), 1))).play();
        playPauseLabel.setText("▶");

        final java.awt.Rectangle target = videoBounds();
        final String url = "https://www.youtube.com/watch?v=" + youtubeId;

        SwingUtilities.invokeLater(() -> {
            if (!videoOpen) return;

            JFrame w = new JFrame();
            w.setType(java.awt.Window.Type.UTILITY);
            w.setUndecorated(true);
            w.setFocusableWindowState(false);
            w.setAlwaysOnTop(true);

            cards = new java.awt.CardLayout();
            videoRoot = new javax.swing.JPanel(cards);
            videoRoot.setBackground(java.awt.Color.BLACK);
            videoRoot.add(createSpinnerPanel(), "loading");

            client = cefApp.createClient();
            client.addLoadHandler(new CefLoadHandlerAdapter() {
                @Override
                public void onLoadingStateChange(CefBrowser b, boolean isLoading,
                                                 boolean canGoBack, boolean canGoForward) {
                    if (!isLoading) {
                        SwingUtilities.invokeLater(() -> {
                            pageLoaded = true;
                            injectCleanView();
                            later(400, StreamUI.this::injectCleanView);
                            later(900, StreamUI.this::injectCleanView);
                            later(1800, StreamUI.this::injectCleanView);
                            later(500, StreamUI.this::tryReveal);
                        });
                    }
                }
            });

            browser = client.createBrowser(url, false, false);
            videoRoot.add(browser.getUIComponent(), "video");
            cards.show(videoRoot, "loading");

            w.setContentPane(videoRoot);
            w.setBounds(target);
            w.setVisible(true);
            videoWindow = w;

            later(MAX_LOADING_MS, StreamUI.this::revealVideo);
        });
    }

    private void tryReveal() {
        if (!videoOpen || videoShown || !pageLoaded) return;
        long remaining = MIN_LOADING_MS - (System.currentTimeMillis() - openedAt);
        if (remaining > 0) { later((int) remaining, this::tryReveal); return; }
        revealVideo();
    }

    private void revealVideo() {
        if (videoShown || !videoOpen || videoWindow == null) return;
        videoShown = true;
        if (spinTimer != null) spinTimer.stop();
        cards.show(videoRoot, "video");
    }

    private void closeVideoPlayer(StackPane overlay) {
        overlay.setVisible(false);
        playPauseLabel.setText("▶");
        videoOpen = false;
        videoShown = false;
        session++;
        SwingUtilities.invokeLater(() -> {
            CefBrowser b = browser;
            CefClient c = client;
            JFrame w = videoWindow;
            browser = null;
            client = null;
            videoWindow = null;
            if (spinTimer != null) spinTimer.stop();
            if (b != null) { b.loadURL("about:blank"); b.close(true); }
            if (c != null) c.dispose();
            if (w != null) w.dispose();
        });
    }

    // loading animation
    private javax.swing.JPanel createSpinnerPanel() {
        JFXPanel fxPanel = new JFXPanel();
        Platform.runLater(() -> {
            StackPane root = new StackPane();
            root.setStyle("-fx-background-color: #141414;");
            root.setPrefSize(400, 300);

            Group spinnerGroup = new Group();
            int numDots = 8;
            double ringRadius = 40;
            double dotRadius = 6;

            //Create the small circles for animation
            for (int i = 0; i < numDots; i++) {
                double angle = Math.toRadians(i * (360.0 / numDots));
                double x = ringRadius * Math.cos(angle);
                double y = ringRadius * Math.sin(angle);

                Circle dot = new Circle(x, y, dotRadius);
                dot.setFill(Color.web("#E50914")); 
                // Create the fading tail effect
                dot.setOpacity(1.0 - (i * (1.0 / numDots)));
                spinnerGroup.getChildren().add(dot);
            }


            Label loadingText = new Label("Loading Trailer...");
            loadingText.setTextFill(Color.WHITE);
            loadingText.setFont(Font.font("Arial", FontWeight.BOLD, 17));
            loadingText.setTranslateY(ringRadius + 30); 

            root.getChildren().addAll(spinnerGroup, loadingText);

            // Duration of animation
            Duration cycleDuration = Duration.seconds(2);

            // animation controller
            Timeline spinTimeline = new Timeline();
            spinTimeline.setCycleCount(Timeline.INDEFINITE); // Loop forever

            KeyValue rotateKV = new KeyValue(
                spinnerGroup.rotateProperty(), 360, Interpolator.LINEAR
            );

            KeyFrame rotateKF = new KeyFrame(cycleDuration, rotateKV);

            spinTimeline.getKeyFrames().add(rotateKF);
            // Start the animation
            spinTimeline.play(); 

            Scene scene = new Scene(root, 400, 300, Color.TRANSPARENT);
            fxPanel.setScene(scene);
        });

        javax.swing.JPanel wrapper = new javax.swing.JPanel(new java.awt.BorderLayout());
        wrapper.setBackground(java.awt.Color.BLACK);
        wrapper.add(fxPanel, java.awt.BorderLayout.CENTER);
        return wrapper;
    }

    private java.awt.Rectangle videoBounds() {
        Scene sc = stage.getScene();
        int x = (int) Math.round(stage.getX() + sc.getX());
        int y = (int) Math.round(stage.getY() + sc.getY() + VIDEO_TOP);
        int w = (int) Math.round(sc.getWidth());
        int h = (int) Math.round(sc.getHeight() - VIDEO_TOP - VIDEO_BOTTOM);
        return new java.awt.Rectangle(x, y, w, h);
    }

    private void followStage(Stage s) {
        s.xProperty().addListener((o, a, b) -> updateVideoWindow());
        s.yProperty().addListener((o, a, b) -> updateVideoWindow());
        s.widthProperty().addListener((o, a, b) -> Platform.runLater(() -> {
            computeLayout(s.getWidth());
            buildRows(currentFilter);
            updateVideoWindow();
        }));
        s.heightProperty().addListener((o, a, b) -> updateVideoWindow());
        s.iconifiedProperty().addListener((o, was, minimised) -> {
            JFrame w = videoWindow;
            if (w != null) SwingUtilities.invokeLater(() -> w.setVisible(!minimised));
        });
    }

    private void updateVideoWindow() {
        JFrame w = videoWindow;
        if (w == null) return;
        java.awt.Rectangle r = videoBounds();
        SwingUtilities.invokeLater(() -> w.setBounds(r));
    }

    private void injectCleanView() {
        CefBrowser b = browser;
        if (b != null && videoOpen) b.executeJavaScript(CLEAN_VIEW_JS, b.getURL(), 0);
    }

    private void later(int ms, Runnable action) {
        final int s = session;
        javax.swing.Timer t = new javax.swing.Timer(ms, e -> { if (s == session) action.run(); });
        t.setRepeats(false);
        t.start();
    }

    private static final String CLEAN_VIEW_JS =
        "(function(){"
      + "function apply(){"
      + "var p=document.getElementById('movie_player');if(!p)return;"
      + "if(!document.getElementById('mf-style')){"
      + "var st=document.createElement('style');st.id='mf-style';"
      + "st.textContent='html,body{margin:0!important;padding:0!important;overflow:hidden!important;background:#000!important}"
      + ".mf-keep{display:block!important;position:static!important;margin:0!important;padding:0!important;"
      + "width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;"
      + "min-width:0!important;min-height:0!important;transform:none!important;contain:none!important;"
      + "float:none!important;border:0!important;overflow:hidden!important}"
      + ".mf-hide{display:none!important}"
      + "#movie_player{width:100vw!important;height:100vh!important}"
      + ".html5-video-container{width:100%!important;height:100%!important}"
      + "video.html5-main-video{width:100%!important;height:100%!important;left:0!important;top:0!important;object-fit:contain!important}';"
      + "document.head.appendChild(st);}"
      + "var n=p.parentElement;"
      + "while(n&&n!==document.documentElement){"
      + "if(n!==document.body){n.classList.add('mf-keep');}"
      + "var par=n.parentElement;"
      + "if(par){for(var i=0;i<par.children.length;i++){var s=par.children[i];"
      + "if(s!==n&&s.tagName!=='SCRIPT'&&s.tagName!=='STYLE'&&s.tagName!=='LINK'&&s.tagName!=='HEAD'){s.classList.add('mf-hide');}}}"
      + "n=par;}"
      + "var sib=p.parentElement.children;"
      + "for(var j=0;j<sib.length;j++){if(sib[j]!==p){sib[j].classList.add('mf-hide');}}"
      + "window.dispatchEvent(new Event('resize'));}"
      + "apply();"
      + "if(!window.__mfTimer){window.__mfTimer=setInterval(apply,1000);}"
      + "})();";

    //Header icons and movie data

    private Label createIconLabel(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-background-color: #222; -fx-text-fill: white; -fx-padding: 10; " +
                "-fx-background-radius: 50%; -fx-font-size: 18px; -fx-cursor: hand;");
        label.setOnMouseEntered(e -> soundManager.playHover());
        label.setOnMouseClicked(e -> soundManager.playClick());
        return label;
    }

    private List<Movie> getActionMovies() {
        return Arrays.asList(
             new Movie("Fast Five", "ArOAiIqSV9Y", "Action", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcSE7K_1IjktuA-PTpdhkAecFwlfzZXxpDFTRoDHzM_wpRy4Ft8wMuTEWAs&s=10"),
               new Movie("The Amazing Spiderman", "8TZMtslA3UY", "Action", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcToYCfHEO1DjhBccpakx4mYsflvVHK5UXOz_CohYkL39g&s=10"),
            new Movie("John Wick", "C0BMx-qxsP4", "Action", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcQOuNFh2wBNx0WyFWL05nOHzOjbYEukVB350ZMnw8sPLNMBw-gCi7BWh68&s=10"),
            new Movie("Casino Royale", "p7D4U5YsZlM", "Action", "https://a.ltrbxd.com/resized/sm/upload/qb/if/j8/jr/zlWBxz2pTA9p45kUTrI8AQiKrHm-0-230-0-345-crop.jpg?v=c06add9fe8"),
            new Movie("The Beekeeper", "SzINZZ6iqxY", "Action", "https://m.media-amazon.com/images/M/MV5BNGEwYWU2NmQtNjU5NS00ZjkzLWE2ZTYtYzgzMjEzOGJhYWQwXkEyXkFqcGc@._V1_.jpg"),
            new Movie("The Equalizer", "EXeTwQWrcwY", "Action", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcR0j3ipSyPWIlmIIEJ-VyIVq6QoLvtTAUP8b49iEYNF_BNdxHGfVOPV4rs&s=10"),
            new Movie("Plane", "u48UrWtCn5E", "Action", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcTDIvdC-BZpWcU3aMdcQCUqOOcWGrtaw53CgacknsdzhA&s=10"),
            new Movie("Taken", "yRz1_2VvR9o", "Action", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcRulfOI1AMFu6ttfVbsMxz42O4VFFKCJ94Hy3XtVCS25jLnJVDMlpMzSuP6&s=10"));
    }

    private List<Movie> getComedyMovies() {
        return Arrays.asList(
             new Movie("21 Jump Street", "Bs_T2XcsIrw", "Comedy", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcQlmXTGvzjrfcfrLVQVHU9Rs1FPZDNNhpFvRNbnfQuyXhsrHyoNtJ_qLmo&s=10"),
            new Movie("Little Man", "HFIdZpc2L6w", "Comedy", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcRncvWepw_H4U4T64PeiDo20SGWAqJQRelCEyaB-E1t3Q&s=10"),
            new Movie("3 Idiots", "FOvN-2AJue8", "Comedy", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcQnhSNsZtQskG-npkqtr7ILETn_5sCoH0hH5tcldiYF6w&s=10"),
            new Movie("Daddy Day Care", "GZHqvOeBMPY", "Comedy", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcS_MFOWD5ValvdoEW2IooCQmzzy2AMtKTOfi_w5qPlndxI7C1BICnu5kx4&s=10"),
            new Movie("Norbit", "78hbh-09hyt", "Comedy", "https://i.redd.it/ty8g2jmjremd1.jpeg"),
            new Movie("White Chicks", "tcdUhdOlz9M", "Comedy", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcSWUjH3Mg9sX9q3tvCssp64tGdqMleGb_WI-ezkkTY8jug-Mnnozlgd4SVZ&s=10"),
            new Movie("Mr Bean's Holiday", "yc9hu9vvZxM", "Comedy", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcSdtYrHTuvKSdjF8Wmjd2QBSFBOmI2J9l3Qkb3tE6yLDAmTbstQF9LCmhU&s=10"),
            new Movie("Meet The Parents", "1Fg5iWmQjwk", "Comedy", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcRcqvOO1H5AuHwWQmi1cne6zID30idePaKQcL8k2ao632iM1qtLPlhwVrVd&s=10"));
    }

    private List<Movie> getThrillerMovies() {
        return Arrays.asList(
            new Movie("The Call", "hxkKeniT-0Q", "Thriller", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcTkktucfBMMRpdscky09etNGyAAexxecoNtW5GxnRqWIT1Sqbg2-zEZVqA&s=10"),
            new Movie("Fractured", "sCimThZW-Ew", "Thriller", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcRN6eJi4RMuyNeQniRDRnc2rk01KzvucGGfetgJRJiS-GGwas1MGW3Kpxg7&s=10"),
            new Movie("Prisoners", "-dNbPQbTDYw", "Thriller", "https://m.media-amazon.com/images/M/MV5BMTg0NTIzMjQ1NV5BMl5BanBnXkFtZTcwNDc3MzM5OQ@@._V1_FMjpg_UX1000_.jpg"),
            new Movie("Last Breath", "sNMyooXZZTM", "Thriller", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcRjvtg2Kbdn8dPEvisUFM45_3b-wAtdumKkSSZUeyniDv330kM3bKux27TC&s=10"),
            new Movie("The Girl On The Train", "y5yk-HGqKmM", "Thriller", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcSrdKsVJPsUt8ap0XOCEatKfGdP_eiGGU9hyHUIQPxu52-GOXCW6hH8SmaG&s=10"),
             new Movie("Shutter Island", "v8yrZSkKxTA", "Thriller", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcQNvOkg7GiattqZOe4KtAuXzQKuXPxtJDW0Rb97WVJVaeAIxfxWHY_6xfQ&s=10"),
            new Movie("Bird Box", "INJ2bPFy108", "Thriller", "https://m.media-amazon.com/images/M/MV5BMjAzMTI1MjMyN15BMl5BanBnXkFtZTgwNzU5MTE2NjM@._V1_FMjpg_UX1000_.jpg"),
            new Movie("Megan", "BRb4U99OU80", "Thriller", "https://images.moviesanywhere.com/5c572cc08ad138dd93117acdc49dd363/09f7a298-b537-4080-aa86-c482f785e43a.jpg")
            );
    }
}