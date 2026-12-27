package ai.foroauth.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.net.ssl.SSLException;

import ai.foroauth.mobile.AppModels.ChatMessage;
import ai.foroauth.mobile.AppModels.DocumentAttachment;
import ai.foroauth.mobile.AppModels.ImageAttachment;
import ai.foroauth.mobile.AppModels.CoralQuota;
import ai.foroauth.mobile.AppModels.CoralSession;
import ai.foroauth.mobile.AppModels.ModelInfo;
import ai.foroauth.mobile.AppModels.OpenCodeSession;
import ai.foroauth.mobile.AppModels.UsageInfo;
import ai.foroauth.mobile.AppModels.UsageMeter;

/**
 * ForOauth: a native Android chat client for CoralBricks and OpenCode GO.
 * Both providers are connected on-device through their browser approval /
 * OAuth device flows. The app intentionally has no API-key input field.
 */
public class MainActivity extends Activity {
    private static final String P_CORAL = "coral";
    private static final String P_OPENCODE = "opencode";
    private static final String P_OPENROUTER = "openrouter";
    private static final String P_DYNAMIC = "dynamic";
    private static final String MODEL_CORAL = "deepseek-v4.1-flash-value";
    private static final String MODEL_OPENCODE = "deepseek-v4.1-flash";

    private ForOauthApp app;
    private SharedPreferences prefs;

    private LinearLayout root;
    private LinearLayout chatContainer;
    private ScrollView chatScroll;
    private TextView tabCoral;
    private TextView tabOpenCode;
    private TextView tabOpenRouter;
    private TextView tabDynamic;
    private AppModels.DynamicProviderSession dynamicSession;
    private final List<ChatMessage> dynamicMessages = new ArrayList<>();
    private final List<ModelInfo> dynamicModels = new ArrayList<>();
    private ModelInfo dynamicSelected;
    private LinearLayout modelCard;
    private TextView modelIcon;
    private TextView modelLabel;
    private TextView modelName;
    private TextView modelMeta;
    private TextView modelChevron;
    private LinearLayout effortCard;
    private TextView effortIcon;
    private TextView effortValue;
    private TextView modelPill;
    private TextView providerBar;
    private TextView effortPill;
    private TextView attachButton;
    private HorizontalScrollView attachmentsScroll;
    private LinearLayout attachmentsRow;
    private final List<ImageAttachment> pendingImages = new ArrayList<>();
    private final List<DocumentAttachment> pendingDocs = new ArrayList<>();
    private Uri pendingCameraUri;
    private static final int MAX_ATTACHMENTS = 24;
    private static final int MAX_DOCS = 24;
    private static final int MAX_DOC_CHARS = Integer.MAX_VALUE;
    private static final int REQ_PICK_IMAGES = 7101;
    private static final int REQ_TAKE_PHOTO = 7102;
    private static final int REQ_PICK_FILES = 7103;
    private static final int REQ_VOICE_INPUT = 7104;
    private boolean imageProcessing;
    private volatile String processingTitle = "";
    private volatile String processingSub = "";

    private void startProcessing(String title, String sub) {
        processingTitle = title == null ? "첨부 처리 중…" : title;
        processingSub = sub == null ? "" : sub;
        imageProcessing = true;
        updateAttachmentsStrip();
        updateComposer();
    }

    private void finishProcessing() {
        imageProcessing = false;
        processingTitle = "";
        processingSub = "";
        updateAttachmentsStrip();
        updateComposer();
    }
    private TextView newChatButton;
    private TextView historyButton;
    private String currentConversationId = "";
    private TextView accountButton;
    private TextView sendButton;
    private EditText input;

    private String currentProvider = P_CORAL;
    private final List<ChatMessage> coralMessages = new ArrayList<>();
    private final List<ChatMessage> openMessages = new ArrayList<>();
    private final List<ChatMessage> routerMessages = new ArrayList<>();
    private final List<ModelInfo> coralModels = new ArrayList<>();
    private final List<ModelInfo> openModels = new ArrayList<>();
    private final List<ModelInfo> routerModels = new ArrayList<>();
    private ModelInfo coralSelected;
    private ModelInfo openSelected;
    private ModelInfo routerSelected;
    private boolean coralLoading;
    private boolean openLoading;
    private boolean routerLoading;
    private int coralGeneration;
    private int openGeneration;
    private int routerGeneration;
    private OpenRouterApi.Pending activeRouterAuth;
    private boolean routerAuthBusy;
    private int hfLoginGeneration;
    private int nanoLoginGeneration;
    private PoeOAuth.Pending activePoeAuth;
    private boolean poeAuthBusy;
    private ChatGptOAuth.Pending activeChatGptAuth;
    private boolean chatGptBusy;

    private boolean streaming;
    private StreamControl activeControl;
    private ChatBubble activeBubble;
    private StreamBuffer activeBuffer;
    private String activeProvider;
    private boolean notifGuideShown = false;
    private volatile boolean activityVisible = false;
    private TextView scrollBottomButton;
    private final AtomicBoolean paintPosted = new AtomicBoolean(false);
    private boolean streamAutoFollow = true;
    private boolean autoScrollPosted = false;

    private CoralAuth.Handoff activeHandoff;
    private boolean coralCompleting;
    private Dialog authDialog;
    private Dialog accountsDialog;
    private OpenCodeLogin activeOcLogin;
    private int ocLoginGeneration;

    private static final class StreamBuffer {
        final StringBuilder answer = new StringBuilder();
        final StringBuilder reasoning = new StringBuilder();

        synchronized void append(String text, boolean isReasoning) {
            if (text == null) return;
            if (isReasoning) reasoning.append(text);
            else answer.append(text);
        }

        synchronized Snapshot snapshot() {
            return new Snapshot(answer.toString(), reasoning.toString());
        }
    }

    private static final class Snapshot {
        final String answer;
        final String reasoning;

        Snapshot(String answer, String reasoning) {
            this.answer = answer;
            this.reasoning = reasoning;
        }
    }

    private static final class ChatBubble {
        View rootView;
        TextView contentView;
        TextView reasoningView;
        TextView errorView;
        ChatMessage message;
        LinearLayout contentHost;
        String streamShownAnswer = "";
        String streamShownReasoning = "";
        boolean exportRowAdded;
        boolean toolRunning;
        final java.util.Set<String> toolDocsShown = new java.util.HashSet<>();
        boolean assistant;
    }

    private String pendingExportMarkdown;
    private boolean pendingExportPdf;
    private static final int REQ_EXPORT_PDF = 8501, REQ_EXPORT_DOCX = 8502, REQ_SAVE_GENERATED_PDF = 8503;
    private AppModels.DocumentAttachment pendingGeneratedPdf;

    private static final class OpenCodeLogin {
        final String clientId;
        final OpenCodeApi.DeviceStart device;
        Dialog dialog;
        TextView status;
        TextView openButton;
        TextView cancelButton;
        TextView codeView;
        volatile boolean cancelled;
        boolean completed;
        boolean failed;
        OpenCodeApi.Tokens pendingTokens;

        OpenCodeLogin(String clientId, OpenCodeApi.DeviceStart device) {
            this.clientId = clientId;
            this.device = device;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiKit.init(this);
        app = (ForOauthApp) getApplication();
        prefs = app.prefs;
        setContentView(buildRoot());
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            Window window = getWindow();
            root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets insets) {
                    android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.ime());
                    v.setPadding(0, bars.top, 0, bars.bottom);
                    return insets;
                }
            });
            root.requestApplyInsets();
        }
        loadLocalState();
        refreshAllUi();
        renderConversation();
        refreshModels(P_CORAL, false);
        refreshModels(P_OPENCODE, false);
        syncKeepAliveIdle();
    }

    private void syncKeepAliveIdle() {
        if (prefs != null && prefs.getBoolean("bg_keepalive_v2", true)) StreamKeepAliveService.startIdle(this, providerTitle(currentProvider));
        else StreamKeepAliveService.stop(this);
    }

    private String keepAliveDiagnostics() {
        boolean granted = android.os.Build.VERSION.SDK_INT < 33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED;
        String enabled = "예"; String channel = "없음";
        try { android.app.NotificationManager nm = getSystemService(android.app.NotificationManager.class); if (nm != null) { enabled = nm.areNotificationsEnabled() ? "예" : "아니오"; android.app.NotificationChannel ch = nm.getNotificationChannel("foroauth_stream_v2"); if (ch != null) channel = ch.getImportance() == 0 ? "차단됨" : "중요도 " + ch.getImportance(); } } catch (Throwable ignored) {}
        String err = StreamKeepAliveService.lastError; return "상태: " + StreamKeepAliveService.stateDescription + "\n알림 권한: " + (granted ? "허용" : "필요") + " · 시스템 알림: " + enabled + " · 채널: " + channel + (err == null || err.isEmpty() ? "" : "\n마지막 오류: " + err);
    }

    @Override protected void onResume() {
        super.onResume();
        activityVisible = true;
        if (!streaming) syncKeepAliveIdle();
    }

    @Override protected void onPause() {
        activityVisible = false;
        if (!streaming) StreamKeepAliveService.stop(this);
        super.onPause();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (streaming) {
            toast("앱을 닫아 백그라운드 작업을 중지합니다.");
            if (activeControl != null) activeControl.cancel();
        }
        super.onBackPressed();
    }
    @Override
    protected void onDestroy() {
        if (isFinishing()) {
            activityVisible = false;
            StreamKeepAliveService.stopCallback = null;
            StreamKeepAliveService.stop(this);
            if (activeControl != null) activeControl.cancel();
            if (!streaming) historyIo.shutdown();
            if (activeHandoff != null) activeHandoff.close();
            if (activeOcLogin != null) activeOcLogin.cancelled = true;
            ocLoginGeneration++;
        }
        super.onDestroy();
    }

    // ---------------------------------------------------------------------
    // Layout
    // ---------------------------------------------------------------------

    private void showAttachmentSheet() {
        if (streaming || imageProcessing) return;
        final Dialog dialog = newSheet();
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 32f));
        sheet.setPadding(UiKit.dp(16), UiKit.dp(12), UiKit.dp(16), UiKit.dp(22));
        sheet.addView(grabber());
        TextView title = UiKit.bold(this, "첨부", 20, UiKit.TEXT);
        LinearLayout.LayoutParams tlp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); tlp.leftMargin = UiKit.dp(4); sheet.addView(title, tlp);
        TextView sub = UiKit.text(this, "이미지·문서·음성을 메시지에 추가하세요.", 12, UiKit.MUTED);
        LinearLayout.LayoutParams slp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); slp.leftMargin = UiKit.dp(4); slp.topMargin = UiKit.dp(4); slp.bottomMargin = UiKit.dp(16); sheet.addView(sub, slp);
        LinearLayout row = UiKit.row(this);
        row.setGravity(Gravity.TOP);
        final String[] labels = {"앨범", "사진 촬영", "파일", "음성 입력", "클립보드"};
        final String[] glyphs = {"▧", "◉", "▤", "♬", "▣"};
        final int[] tiles = {Color.parseColor("#D7ECFF"), Color.parseColor("#FFDDEB"), Color.parseColor("#FFE6C7"), Color.parseColor("#D7F5E8"), Color.parseColor("#E9DEFF")};
        final int[] inks = {Color.parseColor("#205B8F"), Color.parseColor("#A43863"), Color.parseColor("#96520A"), Color.parseColor("#176B55"), Color.parseColor("#5A3AC7")};
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            LinearLayout tile = UiKit.column(this); tile.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView icon = UiKit.bold(this, glyphs[i], 24, inks[i]);
            icon.setGravity(Gravity.CENTER); icon.setBackground(UiKit.rounded(tiles[i], 18f));
            tile.addView(icon, UiKit.lp(UiKit.dp(54), UiKit.dp(54)));
            TextView label = UiKit.bold(this, labels[i], 11.2f, UiKit.TEXT); label.setGravity(Gravity.CENTER); label.setSingleLine(true);
            LinearLayout.LayoutParams llp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); llp.topMargin = UiKit.dp(8); tile.addView(label, llp);
            tile.setClickable(true); tile.setFocusable(true);
            tile.setBackground(UiKit.ripple(Color.TRANSPARENT, 16f, 0, 0, 0x1F6C4CE6));
            tile.setPadding(UiKit.dp(2), UiKit.dp(4), UiKit.dp(2), UiKit.dp(4));
            tile.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
                dialog.dismiss();
                if (index == 0) pickImages(); else if (index == 1) takePhoto(); else if (index == 2) pickFiles(); else if (index == 3) startVoiceInput(); else pasteClipboard();
            }});
            row.addView(tile, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        sheet.addView(row, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        showSheet(dialog, sheet);
    }

    private boolean requireImageCapableModel() {
        if (streaming || imageProcessing) return false;
        if (!isSignedIn(currentProvider)) { toast(providerTitle(currentProvider) + " 연결이 먼저 필요합니다."); startLoginFor(currentProvider); return false; }
        ModelInfo model = activeSelected();
        if (model == null) { toast("이미지를 보낼 모델을 먼저 선택하세요."); return false; }
        if (!model.image) { toast("선택한 모델은 이미지 입력을 지원하지 않습니다. 이미지 지원 모델을 선택하세요."); return false; }
        if (pendingImages.size() >= MAX_ATTACHMENTS) { toast("이미지는 최대 " + MAX_ATTACHMENTS + "장까지 첨부할 수 있습니다."); return false; }
        return true;
    }

    private void takePhoto() {
        if (!requireImageCapableModel()) return;
        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        pendingCameraUri = null;
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            try {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, "ModuuiAI_" + System.currentTimeMillis() + ".jpg");
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ModuuiAI");
                pendingCameraUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (pendingCameraUri != null) intent.putExtra(MediaStore.EXTRA_OUTPUT, pendingCameraUri);
            } catch (Exception e) { pendingCameraUri = null; }
        }
        try { startActivityForResult(intent, REQ_TAKE_PHOTO); }
        catch (ActivityNotFoundException e) { cleanupCameraUri(); toast("카메라 앱을 찾을 수 없습니다."); }
    }

    private void cleanupCameraUri() {
        Uri uri = pendingCameraUri; pendingCameraUri = null;
        if (uri != null) { try { getContentResolver().delete(uri, null, null); } catch (Exception ignored) {} }
    }

    @SuppressWarnings("deprecation")
    private void handleCameraResult(int resultCode, Intent data) {
        final Uri uri = pendingCameraUri;
        if (resultCode != RESULT_OK) { cleanupCameraUri(); return; }
        if (uri != null) {
            pendingCameraUri = null; startProcessing("사진 준비 중…", "촬영한 이미지를 회전 보정하고 압축하는 중입니다");
            app.io.execute(new Runnable() { @Override public void run() {
                ImageAttachment loaded = null; final String[] error = {null};
                try { loaded = ImageSupport.load(MainActivity.this, uri); } catch (Throwable t) { error[0] = t.getMessage(); }
                try { getContentResolver().delete(uri, null, null); } catch (Exception ignored) {}
                final ImageAttachment result = loaded;
                app.main.post(new Runnable() { @Override public void run() {
                    finishProcessing();
                    if (result != null && pendingImages.size() < MAX_ATTACHMENTS) pendingImages.add(result);
                    if (error[0] != null) toast(error[0]);
                    updateAttachmentsStrip(); updateComposer();
                }});
            }});
        } else if (data != null && data.getExtras() != null) {
            final Object raw = data.getExtras().get("data");
            if (raw instanceof Bitmap) {
                Bitmap bm = (Bitmap) raw; final String[] encoded = {null};
                try { ByteArrayOutputStream out = new ByteArrayOutputStream(); bm.compress(Bitmap.CompressFormat.JPEG, 85, out); encoded[0] = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP); } catch (Exception ignored) {}
                if (encoded[0] != null && pendingImages.size() < MAX_ATTACHMENTS) pendingImages.add(new ImageAttachment("image/jpeg", encoded[0]));
                updateAttachmentsStrip(); updateComposer();
            }
        }
    }

    private void pickFiles() {
        if (streaming || imageProcessing) return;
        if (!isSignedIn(currentProvider)) { toast(providerTitle(currentProvider) + " 연결이 먼저 필요합니다."); startLoginFor(currentProvider); return; }
        if (pendingImages.size() >= MAX_ATTACHMENTS && pendingDocs.size() >= MAX_DOCS) { toast("첨부 한도에 도달했습니다."); return; }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT); intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("*/*"); intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(Intent.createChooser(intent, "파일 선택"), REQ_PICK_FILES); }
        catch (ActivityNotFoundException e) { toast("파일 선택기를 열 수 없습니다."); }
    }

    private static boolean isTextLike(String name, String mime) {
        String m = mime == null ? "" : mime.toLowerCase(Locale.ROOT); String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (m.startsWith("text/") || m.contains("json") || m.contains("xml") || m.contains("javascript") || m.contains("yaml")) return true;
        String[] exts = {".txt", ".md", ".markdown", ".json", ".csv", ".tsv", ".xml", ".yaml", ".yml", ".js", ".mjs", ".ts", ".tsx", ".jsx", ".java", ".kt", ".kts", ".py", ".c", ".h", ".cpp", ".hpp", ".cs", ".go", ".rs", ".rb", ".php", ".swift", ".sh", ".bash", ".sql", ".html", ".css", ".scss", ".gradle", ".properties", ".toml", ".ini", ".conf", ".log"};
        for (String e : exts) if (n.endsWith(e)) return true;
        return false;
    }

    private DocumentAttachment readTextDocument(Uri uri) throws Exception {
        ContentResolver cr = getContentResolver(); String name = "document.txt", mime = cr.getType(uri);
        Cursor c = cr.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
        if (c != null) { try { if (c.moveToFirst()) { int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (idx >= 0) { String n = c.getString(idx); if (n != null && !n.isEmpty()) name = n; } } } finally { c.close(); } }
        if (mime == null || mime.isEmpty()) mime = "text/plain";
        InputStream in = cr.openInputStream(uri); if (in == null) throw new Exception("파일을 열지 못했습니다.");
        ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int total = 0; int n;
        try { while ((n = in.read(buf)) != -1) { total += n; if (total > 600000) throw new Exception("파일이 너무 큽니다. 텍스트는 약 200,000자 이하만 첨부할 수 있습니다."); out.write(buf, 0, n); } } finally { in.close(); }
        byte[] raw = out.toByteArray(); for (byte b : raw) if (b == 0) throw new Exception("바이너리 파일은 아직 지원하지 않습니다. 이미지 또는 텍스트/코드 파일을 선택하세요.");
        String text = new String(raw, StandardCharsets.UTF_8); if (text.length() > MAX_DOC_CHARS) text = text.substring(0, MAX_DOC_CHARS) + "\n… (이하 생략)";
        return new DocumentAttachment(name, mime, text);
    }

    private void processDocumentUris(final List<Uri> uris) {
        final int imageSlots = MAX_ATTACHMENTS - pendingImages.size(); final int docSlots = MAX_DOCS - pendingDocs.size();
        final boolean modelCanImage = activeSelected() != null && activeSelected().image;
        startProcessing("PDF·문서 불러오는 중…", uris.size() + "개 파일 · 페이지 변환과 텍스트 추출 중");
        app.io.execute(new Runnable() { @Override public void run() {
            final List<ImageAttachment> loadedImages = new ArrayList<>(); final List<DocumentAttachment> loadedDocs = new ArrayList<>(); final StringBuilder errors = new StringBuilder();
            for (Uri uri : uris) {
                try {
                    String mime = getContentResolver().getType(uri); String name = "";
                    Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
                    if (c != null) { try { if (c.moveToFirst()) { int id = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (id >= 0) name = c.getString(id); } } finally { c.close(); } }
                    if (mime != null && mime.toLowerCase(Locale.ROOT).startsWith("image/")) {
                        if (loadedImages.size() >= imageSlots) { errors.append(errors.length() > 0 ? " / " : "").append("이미지는 최대 ").append(MAX_ATTACHMENTS).append("장까지 첨부할 수 있습니다."); continue; }
                        if (!modelCanImage) { errors.append(errors.length() > 0 ? " / " : "").append("선택한 모델은 이미지 입력을 지원하지 않습니다."); continue; }
                        loadedImages.add(ImageSupport.load(MainActivity.this, uri));
                    } else {
                        if (loadedDocs.size() >= docSlots) { errors.append(errors.length() > 0 ? " / " : "").append("문서는 최대 ").append(MAX_DOCS).append("개까지 첨부할 수 있습니다."); continue; }
                        DocumentExtractor.Result extracted = DocumentExtractor.extract(MainActivity.this, uri, name, mime);
                        if (!extracted.images.isEmpty()) {
                            if (!modelCanImage) {
                                if (extracted.hasExtractedText) { extracted.images.clear(); }
                                else { errors.append(errors.length() > 0 ? " / " : "").append("스캔 PDF는 이미지 입력을 지원하는 모델에서 첨부할 수 있습니다."); continue; }
                            }
                            // PDF pages are transport-only images for vision models. They never consume the visible photo limit and are hidden from bubbles.
                            for (ImageAttachment pi : extracted.images) loadedImages.add(pi);
                            extracted.document.pages.addAll(extracted.pages);
                        }
                        loadedDocs.add(extracted.document);
                    }
                } catch (Throwable t) { errors.append(errors.length() > 0 ? " / " : "").append(t.getMessage() == null ? "파일을 읽지 못했습니다." : t.getMessage()); }
            }
            app.main.post(new Runnable() { @Override public void run() {
                finishProcessing();
                int ai = Math.min(loadedImages.size(), MAX_ATTACHMENTS - pendingImages.size()); int addedImages = 0; for (int i = 0; i < loadedImages.size() && addedImages < ai; i++) { ImageAttachment img = loadedImages.get(i); if (!img.internal) { pendingImages.add(img); addedImages++; } }
                int di = Math.min(loadedDocs.size(), MAX_DOCS - pendingDocs.size()); for (int i = 0; i < di; i++) pendingDocs.add(loadedDocs.get(i));
                if (errors.length() > 0) toast(errors.toString()); updateAttachmentsStrip(); updateComposer();
            }});
        }});
    }

    private void startVoiceInput() {
        if (streaming) { toast("응답 생성 중에는 음성 입력을 사용할 수 없습니다."); return; }
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH); intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM); intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR"); intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "말씀하세요…");
        try { startActivityForResult(intent, REQ_VOICE_INPUT); } catch (ActivityNotFoundException e) { toast("음성 인식 앱을 찾을 수 없습니다."); }
    }

    private void pasteClipboard() {
        if (streaming) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE); if (cm == null || !cm.hasPrimaryClip()) { toast("클립보드가 비어 있습니다."); return; }
        ClipData clip = cm.getPrimaryClip(); if (clip == null || clip.getItemCount() == 0) return;
        ClipData.Item item = clip.getItemAt(0); Uri uri = item.getUri();
        if (uri != null) {
            String mime = getContentResolver().getType(uri); if (mime != null && mime.startsWith("image/")) { if (!requireImageCapableModel()) return; List<Uri> one = new ArrayList<>(); one.add(uri); processDocumentUris(one); return; }
        }
        CharSequence text = item.coerceToText(this); if (text == null || text.length() == 0) { toast("붙여넣을 텍스트가 없습니다."); return; }
        String s = text.toString(); if (s.length() > 20000) s = s.substring(0, 20000); int start = Math.max(0, input.getSelectionStart()); input.getText().insert(start, s);
    }

    private void pickImages() {
        if (streaming || imageProcessing) return;
        if (!isSignedIn(currentProvider)) { toast(providerTitle(currentProvider) + " 연결이 먼저 필요합니다."); startLoginFor(currentProvider); return; }
        if (pendingImages.size() >= MAX_ATTACHMENTS) { toast("이미지는 최대 " + MAX_ATTACHMENTS + "장까지 첨부할 수 있습니다."); return; }
        ModelInfo model = activeSelected();
        if (model == null) { toast("이미지를 보낼 모델을 먼저 선택하세요."); return; }
        if (!model.image) { toast("선택한 모델은 이미지 입력을 지원하지 않습니다. 이미지 지원 모델을 선택하세요."); return; }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/jpeg", "image/png", "image/webp", "image/gif", "image/heic", "image/heif"});
        try { startActivityForResult(Intent.createChooser(intent, "이미지 선택"), REQ_PICK_IMAGES); }
        catch (ActivityNotFoundException e) { toast("사진 선택기를 열 수 없습니다."); }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EXPORT_PDF || requestCode == REQ_EXPORT_DOCX) { handleDocumentExportResult(requestCode, resultCode, data); return; }
        if (requestCode == REQ_SAVE_GENERATED_PDF) { handleGeneratedPdfSaveResult(resultCode, data); return; }
        if (requestCode == REQ_TAKE_PHOTO) { handleCameraResult(resultCode, data); return; }
        if (requestCode == REQ_VOICE_INPUT) {
            if (resultCode == RESULT_OK && data != null) {
                java.util.ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (results != null && !results.isEmpty()) {
                    String spoken = results.get(0); int start = Math.max(0, input.getSelectionStart());
                    input.getText().insert(start, spoken);
                }
            }
            return;
        }
        if (resultCode != RESULT_OK) return;
        if (requestCode == REQ_PICK_FILES) {
            if (data == null) return;
            final List<Uri> picked = new ArrayList<>(); ClipData fc = data.getClipData();
            if (fc != null) { for (int i = 0; i < fc.getItemCount(); i++) { Uri u = fc.getItemAt(i).getUri(); if (u != null) picked.add(u); } }
            else if (data.getData() != null) picked.add(data.getData());
            if (!picked.isEmpty()) processDocumentUris(picked);
            return;
        }
        if (requestCode != REQ_PICK_IMAGES || data == null) return;
        final List<Uri> uris = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) { Uri u = clip.getItemAt(i).getUri(); if (u != null) uris.add(u); }
        } else if (data.getData() != null) uris.add(data.getData());
        if (uris.isEmpty()) return;
        final int slots = MAX_ATTACHMENTS - pendingImages.size();
        startProcessing("이미지 처리 중…", uris.size() + "개 사진을 회전 보정하고 압축하는 중");
        app.io.execute(new Runnable() { @Override public void run() {
            final List<ImageAttachment> loaded = new ArrayList<>(); final StringBuilder errors = new StringBuilder();
            for (int i = 0; i < uris.size() && loaded.size() < slots; i++) {
                try { loaded.add(ImageSupport.load(MainActivity.this, uris.get(i))); }
                catch (Throwable t) { if (errors.length() > 0) errors.append(" / "); errors.append(t.getMessage() == null ? "이미지를 읽지 못했습니다." : t.getMessage()); }
            }
            app.main.post(new Runnable() { @Override public void run() {
                finishProcessing();
                int canAdd = Math.min(loaded.size(), MAX_ATTACHMENTS - pendingImages.size());
                for (int i = 0; i < canAdd; i++) pendingImages.add(loaded.get(i));
                if (canAdd < loaded.size() || uris.size() > slots) toast("이미지는 최대 " + MAX_ATTACHMENTS + "장까지 첨부할 수 있습니다.");
                if (errors.length() > 0) toast(errors.toString());
                updateAttachmentsStrip(); updateComposer();
            }});
        }});
    }

    private void updateAttachmentsStrip() {
        if (attachmentsRow == null || attachmentsScroll == null) return;
        attachmentsRow.removeAllViews();
        if (!imageProcessing && pendingImages.isEmpty() && pendingDocs.isEmpty()) { attachmentsScroll.setVisibility(View.GONE); return; }
        attachmentsScroll.setVisibility(View.VISIBLE);
        if (imageProcessing) {
            LinearLayout card = UiKit.row(this); card.setGravity(Gravity.CENTER_VERTICAL); card.setPadding(UiKit.dp(12), UiKit.dp(8), UiKit.dp(14), UiKit.dp(8)); card.setBackground(UiKit.roundedStroke(UiKit.SURFACE_2, UiKit.PRIMARY, 16f, 1.2f));
            ProgressBar spinner = new ProgressBar(this); spinner.setIndeterminate(true); try { spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(UiKit.PRIMARY)); } catch (Throwable ignored) {}
            card.addView(spinner, UiKit.lp(UiKit.dp(30), UiKit.dp(30)));
            LinearLayout texts = UiKit.column(this); LinearLayout.LayoutParams textLp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); textLp.leftMargin = UiKit.dp(10);
            texts.addView(UiKit.bold(this, processingTitle.isEmpty() ? "첨부 처리 중…" : processingTitle, 13.2f, UiKit.PRIMARY_INK));
            if (!processingSub.isEmpty()) { TextView sub = UiKit.text(this, processingSub, 11.4f, UiKit.MUTED); sub.setSingleLine(true); texts.addView(sub); }
            card.addView(texts, textLp);
            attachmentsRow.addView(card, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            attachmentsRow.setContentDescription(processingTitle + " " + processingSub);
        }
        for (int i = 0; i < pendingImages.size(); i++) {
            final int index = i;
            final ImageAttachment attachment = pendingImages.get(i);
            FrameLayout thumb = new FrameLayout(this);
            thumb.setBackground(UiKit.rounded(UiKit.SURFACE_2, 16f));
            thumb.setClipToOutline(true);
            thumb.setElevation(UiKit.dpF(2f));
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Bitmap bm = ImageSupport.preview(attachment, 180);
            if (bm != null) iv.setImageBitmap(bm);
            iv.setContentDescription("첨부 이미지 " + (i + 1) + " 크게 보기");
            iv.setClickable(true);
            iv.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showImagePreview(attachment); } });
            thumb.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            TextView remove = UiKit.bold(this, "×", 15, Color.WHITE);
            remove.setGravity(Gravity.CENTER);
            remove.setContentDescription("첨부 이미지 " + (i + 1) + " 삭제");
            remove.setBackground(UiKit.rounded(0xCC312A45, 12f));
            FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(UiKit.dp(24), UiKit.dp(24));
            rlp.gravity = Gravity.TOP | Gravity.END; rlp.topMargin = UiKit.dp(4); rlp.rightMargin = UiKit.dp(4);
            remove.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
                if (index < pendingImages.size()) { pendingImages.remove(index); updateAttachmentsStrip(); updateComposer(); }
            }});
            thumb.addView(remove, rlp);
            LinearLayout.LayoutParams tlp = UiKit.lp(UiKit.dp(72), UiKit.dp(72)); tlp.rightMargin = UiKit.dp(8);
            attachmentsRow.addView(thumb, tlp);
        }
        for (int i = 0; i < pendingDocs.size(); i++) {
            final int index = i; final DocumentAttachment doc = pendingDocs.get(i);
            FrameLayout tile = new FrameLayout(this);
            tile.setBackground(UiKit.ripple(UiKit.blend(UiKit.YELLOW, Color.WHITE, 0.62f), 16f, 0, 0, 0x336C4CE6));
            tile.setElevation(UiKit.dpF(2f));
            tile.setClickable(true); tile.setContentDescription("첨부 문서 미리보기: " + doc.name);
            tile.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showDocumentPreview(doc); } });
            LinearLayout inner = UiKit.column(this); inner.setGravity(Gravity.CENTER);
            TextView glyph = UiKit.bold(this, "▤", 22, Color.parseColor("#8A5A08")); glyph.setGravity(Gravity.CENTER); inner.addView(glyph);
            TextView fn = UiKit.bold(this, doc.name, 9.2f, Color.parseColor("#6B4A12")); fn.setSingleLine(true); fn.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE); fn.setGravity(Gravity.CENTER); fn.setMaxWidth(UiKit.dp(72)); inner.addView(fn);
            tile.addView(inner, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            TextView remove = UiKit.bold(this, "×", 15, Color.WHITE); remove.setGravity(Gravity.CENTER); remove.setBackground(UiKit.rounded(0xCC312A45, 12f));
            FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(UiKit.dp(24), UiKit.dp(24)); rlp.gravity = Gravity.TOP | Gravity.END; rlp.topMargin = UiKit.dp(4); rlp.rightMargin = UiKit.dp(4);
            remove.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (index < pendingDocs.size()) { pendingDocs.remove(index); updateAttachmentsStrip(); updateComposer(); } } });
            tile.addView(remove, rlp);
            LinearLayout.LayoutParams tlp = UiKit.lp(UiKit.dp(76), UiKit.dp(72)); tlp.rightMargin = UiKit.dp(8); attachmentsRow.addView(tile, tlp);
        }
    }

    private View buildRoot() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(UiKit.pageBackdrop());

        LinearLayout topBar = UiKit.row(this);
        topBar.setPadding(UiKit.dp(18), UiKit.dp(12), UiKit.dp(14), UiKit.dp(6));
        historyButton = UiKit.bold(this, "☰", 19, UiKit.TEXT);
        historyButton.setGravity(Gravity.CENTER);
        historyButton.setContentDescription("채팅 목록");
        historyButton.setBackground(UiKit.ripple(UiKit.PAPER, 20f, UiKit.OUTLINE_STRONG, 1.2f, 0x336C4CE6));
        historyButton.setElevation(UiKit.dpF(1.5f));
        historyButton.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showConversationList(); } });
        LinearLayout.LayoutParams histLp = UiKit.lp(UiKit.dp(40), UiKit.dp(40)); histLp.rightMargin = UiKit.dp(8);
        topBar.addView(historyButton, histLp);
        View mark = UiKit.brandMark(this, 42, 0, false);
        topBar.addView(mark);

        LinearLayout brandCol = UiKit.column(this);
        brandCol.setPadding(UiKit.dp(10), 0, 0, 0);
        TextView brand = UiKit.bold(this, "ForOauth", 20, UiKit.TEXT);
        brand.setLetterSpacing(-0.02f);
        brandCol.addView(brand);
        TextView tagline = UiKit.medium(this, "OAuth · API 키 지원", 10.5f, UiKit.MUTED);
        LinearLayout.LayoutParams tagLp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tagLp.topMargin = UiKit.dp(3);
        brandCol.addView(tagline, tagLp);
        topBar.addView(brandCol, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        newChatButton = UiKit.outlineButton(this, "새 대화", UiKit.TEXT, UiKit.OUTLINE);
        newChatButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        newChatButton.setPadding(UiKit.dp(12), UiKit.dp(8), UiKit.dp(12), UiKit.dp(8));
        newChatButton.setMinHeight(UiKit.dp(38));
        newChatButton.setElevation(UiKit.dpF(1.5f));
        newChatButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startNewChat(); }
        });
        topBar.addView(newChatButton);

        accountButton = UiKit.outlineButton(this, "계정", UiKit.PRIMARY_INK, UiKit.OUTLINE);
        accountButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        accountButton.setPadding(UiKit.dp(12), UiKit.dp(8), UiKit.dp(12), UiKit.dp(8));
        accountButton.setMinHeight(UiKit.dp(38));
        accountButton.setElevation(UiKit.dpF(1.5f));
        LinearLayout.LayoutParams accountLp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        accountLp.leftMargin = UiKit.dp(8);
        accountButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (streaming) {
                    toast("응답 생성 중에는 계정을 변경할 수 없습니다.");
                    return;
                }
                showAccountsDialog();
            }
        });
        topBar.addView(accountButton, accountLp);
        root.addView(topBar);
        LinearLayout updateRow = UiKit.row(this);
        updateRow.setGravity(Gravity.END);
        updateRow.setPadding(UiKit.dp(18), 0, UiKit.dp(18), UiKit.dp(3));
        TextView updateCheckButton = UiKit.outlineButton(this, "Update check", UiKit.PRIMARY_INK, UiKit.OUTLINE);
        updateCheckButton.setTextSize(11.5f);
        updateCheckButton.setPadding(UiKit.dp(12), UiKit.dp(4), UiKit.dp(12), UiKit.dp(4));
        updateCheckButton.setMinHeight(0); updateCheckButton.setMinimumHeight(0);
        updateCheckButton.setContentDescription("GitHub 최신 버전 확인 및 업데이트 다운로드");
        updateCheckButton.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { UpdateManager.check(MainActivity.this, true); } });
        updateRow.addView(updateCheckButton);
        root.addView(updateRow);

        LinearLayout tabs = UiKit.row(this);
        tabs.setPadding(UiKit.dp(4), UiKit.dp(4), UiKit.dp(4), UiKit.dp(4));
        tabs.setBackground(UiKit.roundedStroke(UiKit.PAPER, UiKit.OUTLINE, 24f, 1.2f));
        tabs.setElevation(UiKit.dpF(3f));
        tabCoral = UiKit.bold(this, "CoralBricks", 14, UiKit.MUTED);
        tabCoral.setGravity(Gravity.CENTER);
        tabCoral.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchProvider(P_CORAL); }
        });
        LinearLayout.LayoutParams tabLp1 = UiKit.lp(0, UiKit.dp(44), 1f);
        tabLp1.rightMargin = UiKit.dp(2);
        tabs.addView(tabCoral, tabLp1);

        tabOpenCode = UiKit.bold(this, "OpenCode", 13.2f, UiKit.MUTED);
        tabOpenCode.setGravity(Gravity.CENTER);
        tabOpenCode.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchProvider(P_OPENCODE); }
        });
        LinearLayout.LayoutParams tabLp2 = UiKit.lp(0, UiKit.dp(44), 1f);
        tabLp2.leftMargin = UiKit.dp(2);
        tabLp2.rightMargin = UiKit.dp(2);
        tabs.addView(tabOpenCode, tabLp2);

        tabOpenRouter = UiKit.bold(this, "OpenRouter", 12.8f, UiKit.MUTED);
        tabOpenRouter.setGravity(Gravity.CENTER);
        tabOpenRouter.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchProvider(P_OPENROUTER); }
        });
        tabs.addView(tabOpenRouter, UiKit.lp(0, UiKit.dp(44), 1f));

        tabDynamic = UiKit.bold(this, "＋ 제공자", 12.8f, UiKit.MUTED);
        tabDynamic.setGravity(Gravity.CENTER);
        tabDynamic.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (dynamicSession == null) showProviderDirectory(); else switchProvider(P_DYNAMIC);
            }
        });
        tabs.addView(tabDynamic, UiKit.lp(0, UiKit.dp(44), 1f));
        LinearLayout.LayoutParams tabsLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tabsLp.setMargins(UiKit.dp(16), UiKit.dp(8), UiKit.dp(16), UiKit.dp(6));
        providerBar = UiKit.bold(this, "⌕  제공자 검색 · OAuth · API 키", 14.2f, UiKit.PRIMARY_INK);
        providerBar.setGravity(Gravity.CENTER);
        providerBar.setSingleLine(true);
        providerBar.setEllipsize(android.text.TextUtils.TruncateAt.END);
        providerBar.setPadding(UiKit.dp(14), UiKit.dp(11), UiKit.dp(14), UiKit.dp(11));
        providerBar.setBackground(UiKit.ripple(UiKit.PAPER, 24f, UiKit.OUTLINE_STRONG, 1.2f, 0x336C4CE6));
        providerBar.setElevation(UiKit.dpF(3f));
        providerBar.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            if (streaming) { toast("응답 생성 중에는 제공자를 바꿀 수 없습니다."); return; }
            showProviderDirectory();
        }});
        LinearLayout.LayoutParams providerBarLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(46));
        providerBarLp.setMargins(UiKit.dp(16), UiKit.dp(8), UiKit.dp(16), UiKit.dp(6));
        root.addView(providerBar, providerBarLp);

        modelCard = UiKit.row(this);
        modelCard.setPadding(UiKit.dp(14), UiKit.dp(11), UiKit.dp(12), UiKit.dp(11));
        modelCard.setBackground(UiKit.ripple(UiKit.PAPER, 26f, 0, 0, 0x226C4CE6));
        modelCard.setElevation(UiKit.dpF(5f));
        modelCard.setClickable(true);
        modelCard.setFocusable(true);
        modelCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { handleModelCardClick(); }
        });

        modelIcon = UiKit.bold(this, "✦", 19, UiKit.CORAL);
        modelIcon.setGravity(Gravity.CENTER);
        modelIcon.setBackground(UiKit.rounded(UiKit.CORAL_SOFT, 14f));
        LinearLayout.LayoutParams iconLp = UiKit.lp(UiKit.dp(42), UiKit.dp(42));
        iconLp.rightMargin = UiKit.dp(12);
        modelCard.addView(modelIcon, iconLp);

        LinearLayout modelCol = UiKit.column(this);
        modelLabel = UiKit.bold(this, "사용할 모델", 10.5f, UiKit.CORAL);
        modelCol.addView(modelLabel);
        modelName = UiKit.bold(this, "모델을 불러오는 중…", 15.8f, UiKit.TEXT);
        modelName.setSingleLine(true);
        modelName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nameLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nameLp.topMargin = UiKit.dp(4);
        modelCol.addView(modelName, nameLp);
        modelMeta = UiKit.text(this, "", 11.5f, UiKit.MUTED);
        modelMeta.setSingleLine(true);
        modelMeta.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams metaLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = UiKit.dp(4);
        modelCol.addView(modelMeta, metaLp);
        modelCard.addView(modelCol, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        modelChevron = UiKit.bold(this, "›", 23, UiKit.CORAL);
        modelChevron.setGravity(Gravity.CENTER);
        modelChevron.setBackground(UiKit.rounded(UiKit.CORAL_SOFT, 16f));
        LinearLayout.LayoutParams chevronLp = UiKit.lp(UiKit.dp(32), UiKit.dp(32));
        chevronLp.leftMargin = UiKit.dp(8);
        modelCard.addView(modelChevron, chevronLp);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(UiKit.dp(16), UiKit.dp(4), UiKit.dp(16), UiKit.dp(8));
        // Model and reasoning-effort controls live inside the bottom composer (compact chat layout).

        effortCard = UiKit.row(this);
        effortCard.setPadding(UiKit.dp(14), UiKit.dp(9), UiKit.dp(12), UiKit.dp(9));
        effortCard.setBackground(UiKit.ripple(UiKit.PAPER, 22f, 0, 0, 0x226C4CE6));
        effortCard.setElevation(UiKit.dpF(3.5f));
        effortCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showEffortPicker(); }
        });
        effortIcon = UiKit.bold(this, "✧", 17, UiKit.PRIMARY_INK);
        effortIcon.setGravity(Gravity.CENTER);
        effortIcon.setBackground(UiKit.rounded(UiKit.LAVENDER, 12f));
        LinearLayout.LayoutParams effortIconLp = UiKit.lp(UiKit.dp(34), UiKit.dp(34));
        effortIconLp.rightMargin = UiKit.dp(11);
        effortCard.addView(effortIcon, effortIconLp);
        effortCard.addView(UiKit.bold(this, "Reasoning effort", 13.2f, UiKit.TEXT), UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        effortValue = UiKit.bold(this, "자동", 12.5f, UiKit.PRIMARY_INK);
        effortValue.setPadding(UiKit.dp(11), UiKit.dp(6), UiKit.dp(11), UiKit.dp(6));
        effortValue.setBackground(UiKit.rounded(UiKit.LAVENDER, 14f));
        effortCard.addView(effortValue);
        LinearLayout.LayoutParams effortLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        effortLp.setMargins(UiKit.dp(16), 0, UiKit.dp(16), UiKit.dp(8));
        // effortCard is kept initialized for state syncing; the visible compact chip is built in the composer below.

        chatScroll = new ScrollView(this);
        chatScroll.setFillViewport(true);
        chatScroll.setVerticalScrollBarEnabled(false);
        chatScroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        chatScroll.setOnScrollChangeListener(new View.OnScrollChangeListener() { @Override public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
            updateScrollButton();
            if (!streaming) return;
            int max = Math.max(0, chatContainer.getHeight() + chatScroll.getPaddingTop() + chatScroll.getPaddingBottom() - chatScroll.getHeight());
            if (scrollY >= oldScrollY) { if (max - scrollY <= UiKit.dp(48)) streamAutoFollow = true; return; }
            if (max - scrollY > UiKit.dp(120)) streamAutoFollow = false;
        }});
        chatContainer = UiKit.column(this);
        chatContainer.setPadding(UiKit.dp(16), UiKit.dp(8), UiKit.dp(16), UiKit.dp(16));
        chatScroll.addView(chatContainer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout chatFrame = new FrameLayout(this);
        chatFrame.addView(chatScroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scrollBottomButton = UiKit.bold(this, "↓", 22, Color.WHITE);
        scrollBottomButton.setGravity(Gravity.CENTER);
        scrollBottomButton.setContentDescription("채팅 맨 아래로 이동");
        scrollBottomButton.setBackground(UiKit.ripple(UiKit.PRIMARY, 23f, 0, 0, 0x55FFFFFF));
        scrollBottomButton.setElevation(UiKit.dpF(5f));
        scrollBottomButton.setVisibility(View.GONE);
        scrollBottomButton.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            streamAutoFollow = true;
            int max = Math.max(0, chatContainer.getHeight() + chatScroll.getPaddingTop() + chatScroll.getPaddingBottom() - chatScroll.getHeight());
            chatScroll.smoothScrollTo(0, max);
        }});
        FrameLayout.LayoutParams sblp = new FrameLayout.LayoutParams(UiKit.dp(46), UiKit.dp(46));
        sblp.gravity = Gravity.BOTTOM | Gravity.END; sblp.rightMargin = UiKit.dp(18); sblp.bottomMargin = UiKit.dp(12);
        chatFrame.addView(scrollBottomButton, sblp);
        root.addView(chatFrame, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout composerWrap = UiKit.column(this);
        composerWrap.setPadding(UiKit.dp(12), UiKit.dp(6), UiKit.dp(12), UiKit.dp(6));
        LinearLayout composer = UiKit.row(this);
        composer.setPadding(UiKit.dp(9), UiKit.dp(8), UiKit.dp(8), UiKit.dp(8));
        composer.setBackground(UiKit.roundedStroke(UiKit.PAPER, UiKit.OUTLINE_STRONG, 28f, 1.4f));
        composer.setElevation(UiKit.dpF(6f));

        attachmentsScroll = new HorizontalScrollView(this);
        attachmentsScroll.setHorizontalScrollBarEnabled(false);
        attachmentsScroll.setVisibility(View.GONE);
        attachmentsRow = UiKit.row(this);
        attachmentsRow.setPadding(0, 0, 0, UiKit.dp(7));
        attachmentsScroll.addView(attachmentsRow, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        composerWrap.addView(attachmentsScroll, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        attachButton = UiKit.bold(this, "＋", 22, UiKit.PRIMARY_INK);
        attachButton.setGravity(Gravity.CENTER);
        attachButton.setContentDescription("이미지 첨부");
        attachButton.setBackground(UiKit.ripple(UiKit.PAPER, 22f, UiKit.OUTLINE_STRONG, 1.5f, 0x336C4CE6));
        attachButton.setClickable(true);
        attachButton.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showAttachmentSheet(); } });
        LinearLayout.LayoutParams attachLp = UiKit.lp(UiKit.dp(44), UiKit.dp(44)); attachLp.rightMargin = UiKit.dp(4);
        composer.addView(attachButton, attachLp);

        input = new EditText(this);
        input.setHint("메시지를 입력하세요…");
        input.setTextColor(UiKit.TEXT);
        input.setHintTextColor(UiKit.DIM);
        input.setTypeface(UiKit.regularTypeface());
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.2f);
        input.setBackground(null);
        input.setPadding(UiKit.dp(6), UiKit.dp(5), UiKit.dp(4), UiKit.dp(2));
        input.setMaxLines(4);
        input.setMinHeight(UiKit.dp(38));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_NONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setIncludeFontPadding(false);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { updateComposer(); }
        });
        LinearLayout centerCol = UiKit.column(this);
        centerCol.setPadding(UiKit.dp(4), 0, 0, 0);
        centerCol.addView(input, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout pillRow = UiKit.row(this);
        pillRow.setPadding(0, UiKit.dp(2), 0, 0);

        modelPill = UiKit.bold(this, "모델 선택", 11.8f, UiKit.PRIMARY_INK);
        modelPill.setSingleLine(true);
        modelPill.setEllipsize(android.text.TextUtils.TruncateAt.END);
        modelPill.setGravity(Gravity.CENTER_VERTICAL);
        modelPill.setPadding(UiKit.dp(11), UiKit.dp(6), UiKit.dp(10), UiKit.dp(6));
        modelPill.setBackground(UiKit.ripple(UiKit.SURFACE_2, 16f, UiKit.OUTLINE, 1f, 0x226C4CE6));
        modelPill.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { handleModelCardClick(); } });
        pillRow.addView(modelPill, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        effortPill = UiKit.bold(this, "추론 자동", 11.5f, UiKit.PRIMARY_INK);
        effortPill.setSingleLine(true);
        effortPill.setGravity(Gravity.CENTER);
        effortPill.setPadding(UiKit.dp(10), UiKit.dp(6), UiKit.dp(10), UiKit.dp(6));
        effortPill.setBackground(UiKit.ripple(UiKit.LAVENDER, 16f, UiKit.OUTLINE, 1f, 0x226C4CE6));
        effortPill.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showEffortPicker(); } });
        LinearLayout.LayoutParams effLp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); effLp.leftMargin = UiKit.dp(6);
        pillRow.addView(effortPill, effLp);
        centerCol.addView(pillRow, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        composer.addView(centerCol, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        sendButton = UiKit.bold(this, "↑", 23, Color.WHITE);
        sendButton.setGravity(Gravity.CENTER);
        sendButton.setClickable(true);
        sendButton.setFocusable(true);
        sendButton.setElevation(UiKit.dpF(3f));
        sendButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (streaming) {
                    if (activeControl != null) activeControl.cancel();
                } else {
                    sendCurrentMessage();
                }
            }
        });
        LinearLayout.LayoutParams sendLp = UiKit.lp(UiKit.dp(48), UiKit.dp(48));
        sendLp.leftMargin = UiKit.dp(6);
        composer.addView(sendButton, sendLp);
        composerWrap.addView(composer);

        TextView footer = UiKit.text(this, "OAuth 세션은 Android Keystore로 이 기기에만 암호화 저장됩니다", 10.2f, UiKit.MUTED);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin = UiKit.dp(8);
        composerWrap.addView(footer, footerLp);
        root.addView(composerWrap);
        return root;
    }

    private boolean isOpen() {
        return P_OPENCODE.equals(currentProvider);
    }

    private boolean isRouter() { return P_OPENROUTER.equals(currentProvider); }
    private boolean isDynamic() { return P_DYNAMIC.equals(currentProvider); }

    private boolean isSignedIn(String provider) {
        if (P_OPENCODE.equals(provider)) return app.hasOpenCode();
        if (P_OPENROUTER.equals(provider)) return app.accounts.getRouter() != null;
        if (P_DYNAMIC.equals(provider)) return dynamicSession != null;
        return app.hasCoral();
    }

    private void loadLocalState() {
        // Remove experimental per-chat agent permission settings left by 1.13.0.
        android.content.SharedPreferences.Editor cleanup = prefs.edit();
        for (String key : new ArrayList<String>(prefs.getAll().keySet())) {
            if (key.startsWith("agent_mode_") || key.equals("agent_default_mode")) cleanup.remove(key);
            else if (key.startsWith("workspace_")) {
                Object v = prefs.getAll().get(key);
                if (v instanceof String) { try { getContentResolver().releasePersistableUriPermission(Uri.parse((String) v), Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); } catch (Exception ignored) {} }
                cleanup.remove(key);
            }
        }
        if (!prefs.contains("bg_keepalive_v2")) {
            cleanup.putBoolean("bg_keepalive_v2", true).remove("bg_keepalive_v2").remove("bg_keepalive_asked").putBoolean("notif_permission_asked", false);
        }
        cleanup.apply();
        coralModels.clear();
        if (app.hasCoral()) {
            coralModels.addAll(ModelCache.decode(prefs.getString("models_coral", "")));
            resolveSelection(P_CORAL);
        }
        openModels.clear();
        if (app.hasOpenCode()) {
            openModels.addAll(ModelCache.decode(prefs.getString("models_opencode", "")));
            if (openModels.isEmpty()) openModels.addAll(OpenCodeApi.fallbackCatalog());
            resolveSelection(P_OPENCODE);
        }
        routerModels.clear();
        if (isSignedIn(P_OPENROUTER)) {
            routerModels.addAll(ModelCache.decode(prefs.getString("models_openrouter", "")));
            resolveSelection(P_OPENROUTER);
        }
        String activeDyn = prefs.getString("dynamic_active", "");
        dynamicSession = app.accounts.getDynamicProvider(activeDyn);
        if (dynamicSession != null) {
            dynamicModels.addAll(dynamicSession.models);
            resolveSelection(P_DYNAMIC);
        }
        initializeConversations();
    }

    private String dynamicKey(String id) { return "dynamic_" + id.replaceAll("[^a-zA-Z0-9_-]", "_"); }

    private final java.util.concurrent.ExecutorService historyIo = java.util.concurrent.Executors.newSingleThreadExecutor();

    private String collapseText(String s, int max) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() <= max ? t : t.substring(0, Math.max(1, max - 1)) + "…";
    }

    private String titleForMessages(List<ChatMessage> messages) {
        for (ChatMessage m : messages) if ("user".equals(m.role) && m.content != null && !m.content.trim().isEmpty()) return collapseText(m.content, 42);
        return "새 채팅";
    }

    private String previewForMessages(List<ChatMessage> messages) {
        for (int i = messages.size() - 1; i >= 0; i--) {
            ChatMessage m = messages.get(i);
            if (m.content != null && !m.content.trim().isEmpty()) return collapseText(m.content, 96);
            if (m.images != null && !m.images.isEmpty()) return "이미지 " + m.images.size() + "장";
        }
        return "";
    }

    private void migrateLegacyProvider(String provider, String providerName, String dynamicId) {
        List<ChatMessage> old = P_DYNAMIC.equals(provider) && dynamicId != null ? app.accounts.loadMessages(dynamicKey(dynamicId)) : app.accounts.loadMessages(provider);
        if (old.isEmpty()) return;
        String legacyId = prefs.getString("conv_" + provider, "");
        String id = legacyId == null || legacyId.trim().isEmpty() ? UUID.randomUUID().toString() : legacyId;
        AppModels.ConversationMeta m = new AppModels.ConversationMeta();
        m.id = id; m.provider = provider; m.providerName = providerName; m.dynamicId = dynamicId == null ? "" : dynamicId; m.title = titleForMessages(old); m.preview = previewForMessages(old); m.updatedAt = System.currentTimeMillis();
        String modelPref = P_DYNAMIC.equals(provider) ? "model_dynamic" : (P_OPENCODE.equals(provider) ? "model_opencode" : P_OPENROUTER.equals(provider) ? "model_openrouter" : "model_coral");
        m.modelId = prefs.getString(modelPref, "");
        app.accounts.upsertConversation(m); app.accounts.saveConversationMessages(id, old);
        if (prefs.getString("active_conv_id", "").isEmpty()) prefs.edit().putString("active_conv_id", id).putString("provider", provider).apply();
    }

    private void migrateLegacyConversations() {
        migrateLegacyProvider(P_CORAL, "CoralBricks", "");
        migrateLegacyProvider(P_OPENCODE, "OpenCode GO", "");
        migrateLegacyProvider(P_OPENROUTER, "OpenRouter", "");
        if (dynamicSession != null) migrateLegacyProvider(P_DYNAMIC, dynamicSession.name, dynamicSession.id);
    }

    private void initializeConversations() {
        if (app.accounts.getConversations().isEmpty()) migrateLegacyConversations();
        String provider = prefs.getString("provider", P_CORAL);
        if (!P_OPENCODE.equals(provider) && !P_OPENROUTER.equals(provider) && !P_DYNAMIC.equals(provider)) provider = P_CORAL;
        if (P_DYNAMIC.equals(provider) && dynamicSession == null) provider = P_CORAL;
        AppModels.ConversationMeta meta = app.accounts.getConversation(prefs.getString("active_conv_id", ""));
        if (meta != null && provider.equals(meta.provider)) {
            if (!P_DYNAMIC.equals(provider) || (dynamicSession != null && dynamicSession.id.equals(meta.dynamicId))) { openConversation(meta.id, false); return; }
        }
        String dynamicId = P_DYNAMIC.equals(provider) && dynamicSession != null ? dynamicSession.id : null;
        meta = app.accounts.getLastConversation(provider, dynamicId);
        if (meta != null && (!P_DYNAMIC.equals(provider) || (dynamicSession != null && dynamicSession.id.equals(meta.dynamicId)))) { openConversation(meta.id, false); return; }
        currentProvider = provider;
        beginDraft();
    }

    private void beginDraft() {
        currentConversationId = UUID.randomUUID().toString();
        activeMessages().clear();
        prefs.edit().putString("active_conv_id", currentConversationId).putString("provider", currentProvider).putString("conv_" + currentProvider, currentConversationId).apply();
    }

    private void loadConversationSlot(String provider, String conversationId) {
        List<ChatMessage> target = P_DYNAMIC.equals(provider) ? dynamicMessages : (P_OPENROUTER.equals(provider) ? routerMessages : (P_OPENCODE.equals(provider) ? openMessages : coralMessages));
        target.clear(); target.addAll(app.accounts.loadConversationMessages(conversationId));
    }

    private void applyConversationModel(AppModels.ConversationMeta meta) {
        if (meta == null || meta.modelId == null || meta.modelId.isEmpty()) return;
        if (P_DYNAMIC.equals(meta.provider)) {
            for (ModelInfo m : dynamicModels) if (meta.modelId.equals(m.id)) { dynamicSelected = m; prefs.edit().putString("model_dynamic", m.id).apply(); break; }
        } else if (P_OPENCODE.equals(meta.provider)) {
            for (ModelInfo m : openModels) if (meta.modelId.equals(m.id)) { openSelected = m; prefs.edit().putString("model_opencode", m.id).apply(); break; }
        } else if (P_OPENROUTER.equals(meta.provider)) {
            for (ModelInfo m : routerModels) if (meta.modelId.equals(m.id)) { routerSelected = m; prefs.edit().putString("model_openrouter", m.id).apply(); break; }
        } else {
            for (ModelInfo m : coralModels) if (meta.modelId.equals(m.id)) { coralSelected = m; prefs.edit().putString("model_coral", m.id).apply(); break; }
        }
    }

    private void openConversation(String id, boolean announce) {
        if (streaming) { toast("응답 생성 중에는 대화를 바꿀 수 없습니다."); return; }
        AppModels.ConversationMeta meta = app.accounts.getConversation(id);
        if (meta == null) { toast("대화를 찾을 수 없습니다."); return; }
        if (P_DYNAMIC.equals(meta.provider)) {
            AppModels.DynamicProviderSession ds = app.accounts.getDynamicProvider(meta.dynamicId);
            if (ds == null) { toast("이 대화의 제공자 연결이 필요합니다. 제공자 검색에서 다시 연결하세요."); return; }
            dynamicSession = ds; prefs.edit().putString("dynamic_active", ds.id).apply();
            dynamicModels.clear(); dynamicModels.addAll(ds.models); dynamicSelected = null; resolveSelection(P_DYNAMIC);
        }
        currentProvider = meta.provider; currentConversationId = meta.id;
        loadConversationSlot(currentProvider, currentConversationId);
        applyConversationModel(meta);
        pendingImages.clear(); pendingDocs.clear(); updateAttachmentsStrip();
        if (input != null) input.setText("");
        prefs.edit().putString("provider", currentProvider).putString("active_conv_id", currentConversationId).putString("conv_" + currentProvider, currentConversationId).apply();
        updateTabs(); updateModelChip(); updateEffortChip(); updateComposer(); renderConversation();
        if (announce) toast("대화를 열었습니다.");
    }

    private void ensureConversationForPrompt(String provider, String prompt, ModelInfo model) {
        AppModels.ConversationMeta meta = app.accounts.getConversation(currentConversationId);
        long now = System.currentTimeMillis();
        if (meta == null) {
            meta = new AppModels.ConversationMeta(); meta.id = currentConversationId; meta.provider = provider; meta.title = collapseText(prompt, 42); meta.preview = ""; meta.updatedAt = now;
        }
        meta.providerName = providerTitle(provider); meta.dynamicId = P_DYNAMIC.equals(provider) && dynamicSession != null ? dynamicSession.id : ""; meta.modelId = model == null ? "" : model.id; meta.updatedAt = now;
        app.accounts.upsertConversation(meta);
        prefs.edit().putString("active_conv_id", currentConversationId).putString("provider", provider).apply();
    }

    private void confirmDeleteConversation(final AppModels.ConversationMeta meta, final Dialog listDialog) {
        new AlertDialog.Builder(this).setTitle("채팅 삭제").setMessage("「" + meta.title + "」\n이 대화를 영구 삭제할까요?")
            .setNegativeButton("취소", null).setPositiveButton("삭제", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) {
                if (listDialog != null && listDialog.isShowing()) listDialog.dismiss();
                boolean wasActive = meta.id.equals(currentConversationId);
                app.accounts.deleteConversation(meta.id);
                if (wasActive) {
                    beginDraft(); pendingImages.clear(); pendingDocs.clear(); updateAttachmentsStrip(); if (input != null) input.setText("");
                    updateTabs(); updateModelChip(); updateEffortChip(); updateComposer(); renderConversation();
                }
                showConversationList();
                toast("채팅을 삭제했습니다.");
            }}).show();
    }

    private void showConversationList() {
        if (streaming) { toast("응답 생성 중에는 채팅 목록을 열 수 없습니다."); return; }
        final Dialog dialog = newSheet();
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 32f));
        sheet.setPadding(UiKit.dp(18), UiKit.dp(12), UiKit.dp(18), UiKit.dp(18));
        sheet.addView(grabber());
        LinearLayout header = UiKit.row(this); header.setGravity(Gravity.CENTER_VERTICAL); header.setPadding(UiKit.dp(4), UiKit.dp(10), UiKit.dp(4), UiKit.dp(8));
        header.addView(UiKit.bold(this, "채팅 목록", 22, UiKit.TEXT), UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = UiKit.bold(this, "닫기", 13, UiKit.PRIMARY_INK); close.setPadding(UiKit.dp(12), UiKit.dp(10), UiKit.dp(12), UiKit.dp(10)); close.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { dialog.dismiss(); } });
        header.addView(close); sheet.addView(header, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final List<AppModels.ConversationMeta> all = app.accounts.getConversations();
        if (all.isEmpty()) {
            LinearLayout empty = UiKit.column(this); empty.setGravity(Gravity.CENTER);
            TextView em = UiKit.bold(this, "아직 저장된 채팅이 없습니다", 16, UiKit.TEXT); em.setGravity(Gravity.CENTER); empty.addView(em);
            TextView es = UiKit.text(this, "새 대화에서 메시지를 보내면\n여기에 자동으로 저장됩니다.", 12.5f, UiKit.MUTED); es.setGravity(Gravity.CENTER); es.setLineSpacing(UiKit.dpF(3), 1f); LinearLayout.LayoutParams elp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); elp.topMargin = UiKit.dp(8); empty.addView(es, elp);
            empty.setPadding(0, UiKit.dp(46), 0, UiKit.dp(54)); sheet.addView(empty, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            TextView count = UiKit.text(this, "총 " + all.size() + "개 · 최근 대화가 위에 표시됩니다", 11.8f, UiKit.MUTED); count.setPadding(UiKit.dp(4), 0, UiKit.dp(4), UiKit.dp(10)); sheet.addView(count);
            ScrollView scroll = new ScrollView(this); scroll.setVerticalScrollBarEnabled(false);
            LinearLayout rows = UiKit.column(this);
            scroll.addView(rows, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            scroll.setLayoutParams(UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(UiKit.dp(260), Math.min(UiKit.dp(610), (int) (screenHeight() * 0.62f)))));
            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MM.dd HH:mm").withZone(ZoneId.systemDefault());
            for (final AppModels.ConversationMeta meta : all) {
                boolean active = meta.id.equals(currentConversationId);
                LinearLayout card = UiKit.row(this); card.setGravity(Gravity.CENTER_VERTICAL); card.setPadding(UiKit.dp(14), UiKit.dp(12), UiKit.dp(10), UiKit.dp(12));
                card.setBackground(UiKit.ripple(active ? UiKit.blend(UiKit.LAVENDER, Color.WHITE, 0.25f) : UiKit.SURFACE_2, 18f, active ? UiKit.OUTLINE_STRONG : UiKit.OUTLINE, 1.1f, 0x226C4CE6));
                LinearLayout texts = UiKit.column(this);
                LinearLayout titleRow = UiKit.row(this); titleRow.setGravity(Gravity.CENTER_VERTICAL);
                TextView title = UiKit.bold(this, meta.title == null || meta.title.isEmpty() ? "새 채팅" : meta.title, 14.5f, UiKit.TEXT); title.setSingleLine(true); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                titleRow.addView(title, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView providerBadge = UiKit.bold(this, meta.providerName == null || meta.providerName.isEmpty() ? providerTitle(meta.provider) : meta.providerName, 9.8f, active ? UiKit.PRIMARY_INK : UiKit.MUTED); providerBadge.setSingleLine(true); providerBadge.setEllipsize(android.text.TextUtils.TruncateAt.END); providerBadge.setPadding(UiKit.dp(7), UiKit.dp(3), UiKit.dp(7), UiKit.dp(3)); providerBadge.setBackground(UiKit.rounded(active ? UiKit.LAVENDER : Color.WHITE, 10f));
                LinearLayout.LayoutParams pblp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); pblp.leftMargin = UiKit.dp(8); titleRow.addView(providerBadge, pblp);
                texts.addView(titleRow, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                TextView prev = UiKit.text(this, meta.preview == null || meta.preview.isEmpty() ? "내용 없음" : meta.preview, 11.8f, UiKit.MUTED); prev.setSingleLine(true); prev.setEllipsize(android.text.TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams plp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); plp.topMargin = UiKit.dp(5); texts.addView(prev, plp);
                TextView time = UiKit.text(this, fmt.format(Instant.ofEpochMilli(meta.updatedAt <= 0 ? System.currentTimeMillis() : meta.updatedAt)) + (active ? "  ·  현재 대화" : ""), 10.5f, active ? UiKit.PRIMARY_INK : UiKit.DIM);
                LinearLayout.LayoutParams tmlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); tmlp.topMargin = UiKit.dp(4); texts.addView(time, tmlp);
                card.addView(texts, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView del = UiKit.bold(this, "삭제", 11.5f, UiKit.ERROR); del.setGravity(Gravity.CENTER); del.setPadding(UiKit.dp(9), UiKit.dp(8), UiKit.dp(9), UiKit.dp(8)); del.setBackground(UiKit.ripple(Color.parseColor("#FFF0EC"), 14f, Color.parseColor("#FFD2C8"), 1f, 0x33D45C4A)); del.setContentDescription("채팅 삭제");
                del.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { confirmDeleteConversation(meta, dialog); } });
                LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); dlp.leftMargin = UiKit.dp(8); card.addView(del, dlp);
                card.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { dialog.dismiss(); openConversation(meta.id, false); } });
                LinearLayout.LayoutParams clp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); clp.bottomMargin = UiKit.dp(9); rows.addView(card, clp);
            }
            sheet.addView(scroll);
        }
        showSheet(dialog, sheet);
    }

    private void refreshAllUi() {
        updateTabs();
        updateModelChip();
        updateComposer();
    }

    private void updateTabs() {
        boolean open = isOpen();
        styleTab(tabCoral, P_CORAL.equals(currentProvider), false);
        styleTab(tabOpenCode, open, true);
        boolean router = isRouter() || isDynamic();
        if (isDynamic()) {
            tabDynamic.setText(dynamicSession == null ? "＋ 제공자" : dynamicSession.name);
            tabDynamic.setTextColor(Color.WHITE);
            tabDynamic.setBackground(UiKit.rippleGradientHorizontal(UiKit.PRIMARY, UiKit.PRIMARY_END, 18f, 0x33FFFFFF));
            tabDynamic.setElevation(UiKit.dpF(1.5f));
        } else {
            tabDynamic.setText(dynamicSession == null ? "＋ 제공자" : dynamicSession.name);
            tabDynamic.setTextColor(dynamicSession == null ? UiKit.MUTED : UiKit.PRIMARY_INK);
            tabDynamic.setBackground(UiKit.ripple(Color.TRANSPARENT, 18f, 0, 0, 0x246C4CE6));
            tabDynamic.setElevation(0f);
        }
        if (isRouter()) {
            tabOpenRouter.setTextColor(Color.WHITE);
            tabOpenRouter.setBackground(UiKit.rippleGradientHorizontal(UiKit.PRIMARY, UiKit.PRIMARY_END, 18f, 0x33FFFFFF));
            tabOpenRouter.setElevation(UiKit.dpF(1.5f));
        } else {
            tabOpenRouter.setTextColor(UiKit.MUTED);
            tabOpenRouter.setBackground(UiKit.ripple(Color.TRANSPARENT, 18f, 0, 0, 0x246C4CE6));
            tabOpenRouter.setElevation(0f);
        }
        if (providerBar != null) providerBar.setText("⌕  " + providerTitle(currentProvider) + "  ·  제공자 변경");
        accountButton.setTextColor(UiKit.PRIMARY_INK);
        accountButton.setBackground(UiKit.ripple(UiKit.PAPER, 16f, UiKit.OUTLINE_STRONG, 1.2f, 0x336C4CE6));
        int connected = (app.hasCoral() ? 1 : 0) + (app.hasOpenCode() ? 1 : 0) + (isSignedIn(P_OPENROUTER) ? 1 : 0) + app.accounts.getDynamicProviders().size();
        accountButton.setText(connected > 0 ? "연결 " + connected + "개" : "계정");
        accountButton.setContentDescription("계정 및 연결, 연결된 제공자 " + connected + "개");
    }

    private void styleTab(TextView tab, boolean selected, boolean openCode) {
        if (selected) {
            tab.setTextColor(UiKit.accentInk(openCode));
            tab.setBackground(UiKit.rippleGradientHorizontal(
                    UiKit.accentStart(openCode), UiKit.accentEnd(openCode), 18f, 0x33FFFFFF));
            tab.setElevation(UiKit.dpF(1.5f));
        } else {
            tab.setTextColor(UiKit.MUTED);
            tab.setBackground(UiKit.ripple(Color.TRANSPARENT, 18f, 0, 0, 0x246C4CE6));
            tab.setElevation(0f);
        }
        tab.setTypeface(UiKit.boldTypeface());
    }

    private void updateModelChip() {
        boolean open = isOpen();
        boolean router = isRouter() || isDynamic();
        int accent = router ? UiKit.PRIMARY : UiKit.accent(open);
        int soft = router ? UiKit.LAVENDER : UiKit.accentSoft(open);
        boolean signed = isSignedIn(currentProvider);
        modelLabel.setTextColor(accent);
        modelChevron.setTextColor(accent);
        modelChevron.setBackground(UiKit.rounded(soft, 16f));
        modelIcon.setTextColor(accent);
        modelIcon.setBackground(UiKit.rounded(soft, 14f));
        modelName.setTextColor(UiKit.TEXT);
        ModelInfo selected = activeSelected();
        List<ModelInfo> models = activeModels();
        boolean loading = router ? routerLoading : (open ? openLoading : coralLoading);        if (!signed) {
            modelName.setText("로그인하고 시작하기");
            modelMeta.setText(providerTitle(currentProvider) + (isRouter() ? " 연결 · OAuth 또는 API 키" : " OAuth로 연결 · API 키 입력 없음"));
        } else if (models.isEmpty()) {
            if (loading) {
                modelName.setText("모델 목록을 불러오는 중…");
                modelMeta.setText("잠시만 기다려 주세요");
            } else {
                modelName.setText("모델을 불러오지 못했습니다");
                modelMeta.setText("탭하여 다시 시도");
            }
        } else if (selected != null) {
            modelName.setText(selected.name);
            String meta = selected.compactMeta();
            modelMeta.setText(meta.isEmpty() ? selected.id : meta + " · " + selected.id);
        } else {
            modelName.setText("모델 선택");
            modelMeta.setText("탭하여 사용할 모델 고르기");
        }
        if (modelPill != null) { modelPill.setText(modelName.getText()); modelPill.setTextColor(UiKit.PRIMARY_INK); }
        updateEffortChip();
    }

    private String effortShortLabel(String value) {
        if (value == null || value.isEmpty() || "auto".equals(value)) return "자동";
        if ("none".equals(value)) return "끄기";
        if ("minimal".equals(value)) return "최소";
        if ("low".equals(value)) return "낮음";
        if ("medium".equals(value)) return "보통";
        if ("high".equals(value)) return "높음";
        if ("xhigh".equals(value)) return "매우높음";
        if ("max".equals(value)) return "최대";
        return value;
    }

    private String providerTitle(String provider) {
        if (P_OPENCODE.equals(provider)) return "OpenCode GO";
        if (P_OPENROUTER.equals(provider)) return "OpenRouter";
        if (P_DYNAMIC.equals(provider)) return dynamicSession == null ? "선택한 제공자" : dynamicSession.name;
        return "CoralBricks";
    }

    private void updateEffortChip() {
        if (effortValue == null) return;
        boolean signed = isSignedIn(currentProvider);
        ModelInfo selected = activeSelected();
        if (!signed || selected == null || selected.efforts == null || selected.efforts.isEmpty()) {
            effortValue.setText("자동");
            if (effortPill != null) { effortPill.setText("추론 자동"); effortPill.setContentDescription("Reasoning effort: 자동"); effortPill.setTextColor(UiKit.DIM); effortPill.setAlpha(0.72f); }
            effortValue.setTextColor(UiKit.DIM);
            effortValue.setBackground(UiKit.rounded(UiKit.SURFACE_2, 14f));
            effortCard.setAlpha(0.72f);
            return;
        }
        effortCard.setAlpha(1f);
        String saved = prefs.getString("effort_" + currentProvider, "auto");
        if (!"auto".equals(saved) && !selected.efforts.contains(saved)) {
            saved = "auto";
            prefs.edit().putString("effort_" + currentProvider, "auto").apply();
        }
        effortValue.setText(effortLabel(saved));
        effortValue.setTextColor(UiKit.PRIMARY_INK);
        effortValue.setBackground(UiKit.rounded(UiKit.LAVENDER, 14f));
        if (effortPill != null) {
            effortPill.setText("추론 " + effortShortLabel(saved));
            effortPill.setContentDescription("Reasoning effort: " + effortShortLabel(saved));
            effortPill.setTextColor(UiKit.PRIMARY_INK);
            effortPill.setAlpha(1f);
            effortPill.setBackground(UiKit.ripple("auto".equals(saved) ? UiKit.LAVENDER : UiKit.blend(UiKit.LAVENDER, UiKit.PRIMARY, 0.10f), 16f, UiKit.OUTLINE_STRONG, 1f, 0x226C4CE6));
        }
    }

    private String effortLabel(String value) {
        if (value == null || value.isEmpty() || "auto".equals(value)) return "자동";
        switch (value) {
            case "none": return "끄기 · none";
            case "minimal": return "최소 · minimal";
            case "low": return "낮음 · low";
            case "medium": return "보통 · medium";
            case "high": return "높음 · high";
            case "xhigh": return "매우 높음 · xhigh";
            case "max": return "최대 · max";
            default: return value;
        }
    }

    private void showEffortPicker() {
        if (streaming) {
            toast("응답 생성 중에는 추론 강도를 바꿀 수 없습니다.");
            return;
        }
        if (!isSignedIn(currentProvider)) {
            toast(providerTitle(currentProvider) + " 로그인이 먼저 필요합니다.");
            startLoginFor(currentProvider);
            return;
        }
        final ModelInfo model = activeSelected();
        if (model == null || model.efforts == null || model.efforts.isEmpty()) {
            toast("이 모델은 reasoning effort 선택을 지원하지 않습니다.");
            return;
        }
        final String provider = currentProvider;
        final List<String> options = new ArrayList<>();
        options.add("auto");
        options.addAll(model.efforts);
        final Dialog dialog = newSheet();
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f));
        sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(20));
        sheet.addView(grabber());
        sheet.addView(UiKit.bold(this, "Reasoning effort", 21, UiKit.TEXT));
        TextView sub = UiKit.text(this, model.name + " · 모델이 지원하는 추론 강도", 12, UiKit.MUTED);
        LinearLayout.LayoutParams subLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = UiKit.dp(5);
        subLp.bottomMargin = UiKit.dp(14);
        sheet.addView(sub, subLp);
        String current = prefs.getString("effort_" + provider, "auto");
        for (final String option : options) {
            boolean selected = option.equals(current);
            TextView row = UiKit.bold(this, (selected ? "✓  " : "     ") + effortLabel(option), 14.5f, selected ? UiKit.PRIMARY_INK : UiKit.TEXT);
            row.setPadding(UiKit.dp(15), UiKit.dp(13), UiKit.dp(15), UiKit.dp(13));
            row.setBackground(UiKit.ripple(selected ? UiKit.LAVENDER : UiKit.SURFACE_2, 16f, selected ? UiKit.PRIMARY : UiKit.OUTLINE, selected ? 1.4f : 1f, 0x226C4CE6));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    prefs.edit().putString("effort_" + provider, option).apply();
                    dialog.dismiss();
                    updateEffortChip();
                }
            });
            LinearLayout.LayoutParams rlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = UiKit.dp(8);
            sheet.addView(row, rlp);
        }
        TextView note = UiKit.text(this, "자동은 요청에 effort 값을 넣지 않고 제공자 기본값을 사용합니다.", 11.2f, UiKit.MUTED);
        note.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = UiKit.dp(5);
        sheet.addView(note, nlp);
        showSheet(dialog, sheet);
    }

    private void updateComposer() {
        boolean hasText = input.getText() != null && input.getText().toString().trim().length() > 0;
        if (streaming) {
            sendButton.setBackground(UiKit.rippleGradient(UiKit.CORAL_START, UiKit.CORAL_END, 24f, 0x44FFFFFF));
            sendButton.setTextColor(UiKit.CORAL_INK);
            sendButton.setText("■");
        } else {
            sendButton.setBackground(UiKit.rippleGradient(UiKit.PRIMARY, UiKit.PRIMARY_END, 24f, 0x44FFFFFF));
            sendButton.setTextColor(Color.WHITE);
            sendButton.setText("↑");
        }
        sendButton.setElevation(UiKit.dpF(3f));
        boolean hasContent = hasText || !pendingImages.isEmpty() || !pendingDocs.isEmpty();
        boolean canSend = !imageProcessing && hasContent;
        sendButton.setEnabled(streaming || canSend);
        sendButton.setAlpha(streaming || canSend ? 1f : 0.45f);
        input.setEnabled(!streaming && !imageProcessing);
        input.setAlpha(streaming || imageProcessing ? 0.55f : 1f);
        if (!streaming) input.setHint(imageProcessing && !processingTitle.isEmpty() ? processingTitle : "메시지를 입력하세요…");
        if (attachButton != null) {
            boolean full = pendingImages.size() >= MAX_ATTACHMENTS && pendingDocs.size() >= MAX_DOCS;
            attachButton.setEnabled(!streaming && !imageProcessing && !full);
            attachButton.setAlpha(streaming || imageProcessing || full ? 0.4f : 1f);
            attachButton.setBackground(UiKit.ripple(UiKit.PAPER, 22f, UiKit.OUTLINE_STRONG, 1.5f, 0x336C4CE6));
        }
        if (modelPill != null) { modelPill.setEnabled(!streaming); modelPill.setAlpha(streaming ? 0.55f : 1f); }
        if (effortPill != null) { effortPill.setEnabled(!streaming); effortPill.setAlpha(streaming ? 0.55f : 1f); }
        newChatButton.setAlpha(streaming ? 0.45f : 1f);
    }

    private void switchProvider(String provider) {
        if (streaming) {
            toast("응답 생성 중에는 제공자를 바꿀 수 없습니다.");
            return;
        }
        if (provider.equals(currentProvider)) return;
        AppModels.ConversationMeta latest = app.accounts.getLastConversation(provider, P_DYNAMIC.equals(provider) && dynamicSession != null ? dynamicSession.id : null);
        if (latest != null) { openConversation(latest.id, false); return; }
        currentProvider = provider;
        if (!pendingImages.isEmpty() || !pendingDocs.isEmpty()) { pendingImages.clear(); pendingDocs.clear(); updateAttachmentsStrip(); }
        if (input != null) input.setText("");
        beginDraft();
        updateTabs();
        updateModelChip();
        updateEffortChip();
        updateComposer();
        renderConversation();
    }

    private List<ChatMessage> activeMessages() {
        if (isDynamic()) return dynamicMessages;
        if (isRouter()) return routerMessages;
        return isOpen() ? openMessages : coralMessages;
    }

    private List<ModelInfo> activeModels() {
        if (isDynamic()) return dynamicModels;
        if (isRouter()) return routerModels;
        return isOpen() ? openModels : coralModels;
    }

    private ModelInfo activeSelected() {
        if (isDynamic()) return dynamicSelected;
        if (isRouter()) return routerSelected;
        return isOpen() ? openSelected : coralSelected;
    }

    private long screenHeight() {
        return getResources().getDisplayMetrics().heightPixels;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void updateScrollButton() {
        if (chatScroll == null || chatContainer == null || scrollBottomButton == null) return;
        int max = Math.max(0, chatContainer.getHeight() + chatScroll.getPaddingTop() + chatScroll.getPaddingBottom() - chatScroll.getHeight());
        scrollBottomButton.setVisibility(max - chatScroll.getScrollY() > UiKit.dp(96) ? View.VISIBLE : View.GONE);
    }

    private void scrollToBottom() {
        chatScroll.post(new Runnable() {
            @Override public void run() {
                chatScroll.fullScroll(View.FOCUS_DOWN);
                updateScrollButton();
            }
        });
    }

    /** Follow growing stream content with small one-way scroll steps, never restarting a full scroll animation per token. */
    private void autoFollowStream() {
        if (autoScrollPosted || !streamAutoFollow) return;
        autoScrollPosted = true;
        chatScroll.postOnAnimation(new Runnable() {
            @Override public void run() {
                autoScrollPosted = false;
                if (!streaming || !streamAutoFollow) return;
                int max = Math.max(0, chatContainer.getHeight() + chatScroll.getPaddingTop() + chatScroll.getPaddingBottom() - chatScroll.getHeight());
                int delta = max - chatScroll.getScrollY();
                if (delta <= 0) return;
                if (delta > UiKit.dp(220)) delta = Math.max(UiKit.dp(42), delta / 3);
                chatScroll.scrollBy(0, delta);
            }
        });
    }

    // ---------------------------------------------------------------------
    // Conversation rendering
    // ---------------------------------------------------------------------

    private void renderConversation() {
        if (chatContainer == null) return;
        chatContainer.removeAllViews();
        List<ChatMessage> messages = activeMessages();
        if (messages.isEmpty()) {
            addWelcomeView();
        } else {
            for (ChatMessage m : messages) addMessageBubble(m, false);
        }
        scrollToBottom();
    }

    private void addWelcomeView() {
        // Forge identity: deep-space cobalt console, lime signal accents and a geometric robot.
        FrameLayout hero = new FrameLayout(this);
        int[] inkBlue = new int[]{Color.parseColor("#07122B"), Color.parseColor("#0F2A5C"), Color.parseColor("#123C78")};
        hero.setBackground(UiKit.gradient(inkBlue, 26f, GradientDrawable.Orientation.TL_BR));
        hero.setClipToOutline(true);
        hero.setElevation(UiKit.dpF(3f));

        // Technical blueprint ring behind the robot.
        GradientDrawable ringBg = new GradientDrawable(); ringBg.setShape(GradientDrawable.OVAL); ringBg.setColor(Color.TRANSPARENT); ringBg.setStroke(UiKit.dp(1), 0x553B82F6);
        View ring = new View(this); ring.setBackground(ringBg);
        FrameLayout.LayoutParams ringLp = new FrameLayout.LayoutParams(UiKit.dp(176), UiKit.dp(176)); ringLp.gravity = Gravity.END | Gravity.BOTTOM; ringLp.rightMargin = -UiKit.dp(38); ringLp.bottomMargin = -UiKit.dp(48); hero.addView(ring, ringLp);
        GradientDrawable ring2 = new GradientDrawable(); ring2.setShape(GradientDrawable.OVAL); ring2.setColor(Color.TRANSPARENT); ring2.setStroke(UiKit.dp(1), 0x3322D3EE);
        View innerRing = new View(this); innerRing.setBackground(ring2);
        FrameLayout.LayoutParams ring2Lp = new FrameLayout.LayoutParams(UiKit.dp(128), UiKit.dp(128)); ring2Lp.gravity = Gravity.END | Gravity.BOTTOM; ring2Lp.rightMargin = -UiKit.dp(14); ring2Lp.bottomMargin = -UiKit.dp(24); hero.addView(innerRing, ring2Lp);

        MascotView forge = new MascotView(this, 112);
        FrameLayout.LayoutParams forgeLp = new FrameLayout.LayoutParams(UiKit.dp(112), UiKit.dp(112));
        forgeLp.gravity = Gravity.END | Gravity.BOTTOM; forgeLp.rightMargin = UiKit.dp(10); forgeLp.bottomMargin = UiKit.dp(3);
        hero.addView(forge, forgeLp);

        LinearLayout heroCopy = UiKit.column(this);
        heroCopy.setPadding(UiKit.dp(22), UiKit.dp(20), UiKit.dp(22), UiKit.dp(22));
        TextView pill = UiKit.bold(this, "FORGE · MULTI-AI CONSOLE", 9.5f, Color.parseColor("#D9F99D"));
        pill.setLetterSpacing(0.06f);
        pill.setPadding(UiKit.dp(10), UiKit.dp(5), UiKit.dp(10), UiKit.dp(5));
        pill.setBackground(UiKit.roundedStroke(0xFF10285A, 0x663B82F6, 8f, 1f));
        heroCopy.addView(pill, UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = UiKit.bold(this, "하나의 계정,\n모든 AI를 연결.", 25, Color.WHITE);
        title.setLineSpacing(UiKit.dpF(3f), 1.0f);
        LinearLayout.LayoutParams titleLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = UiKit.dp(13); heroCopy.addView(title, titleLp);

        TextView desc = UiKit.text(this, "OAuth·API 키로 원하는 모델과\n바로 대화를 시작하세요.", 12.3f, Color.parseColor("#D7E6FF"));
        desc.setLineSpacing(UiKit.dpF(3.4f), 1.0f); desc.setPadding(0, 0, UiKit.dp(108), 0);
        LinearLayout.LayoutParams descLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descLp.topMargin = UiKit.dp(9); heroCopy.addView(desc, descLp);

        TextView status = UiKit.bold(this, "● KEYSTORE VAULT  /  300+ PROVIDERS", 8.8f, Color.parseColor("#7DD3FC"));
        status.setLetterSpacing(0.05f);
        LinearLayout.LayoutParams statusLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); statusLp.topMargin = UiKit.dp(15); heroCopy.addView(status, statusLp);
        hero.addView(heroCopy);

        TextView index = UiKit.bold(this, "NODE 01", 9.2f, Color.parseColor("#60A5FA")); index.setLetterSpacing(0.1f);
        FrameLayout.LayoutParams idxLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); idxLp.gravity = Gravity.TOP | Gravity.END; idxLp.topMargin = UiKit.dp(18); idxLp.rightMargin = UiKit.dp(20); hero.addView(index, idxLp);
        chatContainer.addView(hero, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }
    private TextView providerTile(boolean openCode, int sizeDp) {
        int accent = UiKit.accent(openCode);
        TextView tile = UiKit.bold(this, openCode ? "◆" : "✦", sizeDp * 0.42f, accent);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(UiKit.rounded(UiKit.PAPER, sizeDp * 0.36f));
        tile.setElevation(UiKit.dpF(1.5f));
        return tile;
    }

    private void showDocumentPreview(DocumentAttachment doc) {
        if (doc == null) return;
        final Dialog dialog = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(this); root.setBackgroundColor(0xFF0B1020);
        TextView title = UiKit.bold(this, "📄 " + doc.name, 13, Color.WHITE); title.setSingleLine(true); title.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE); title.setPadding(UiKit.dp(14), UiKit.dp(10), UiKit.dp(48), UiKit.dp(10)); title.setBackground(UiKit.rounded(0xDD111827, 16f));
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); tlp.gravity = Gravity.TOP | Gravity.START; tlp.topMargin = UiKit.dp(28); tlp.leftMargin = UiKit.dp(14); tlp.rightMargin = UiKit.dp(70); root.addView(title, tlp);
        final Bitmap[] currentBitmap = new Bitmap[1];
        TextView close = UiKit.bold(this, "✕", 20, Color.WHITE); close.setGravity(Gravity.CENTER); close.setContentDescription("문서 닫기"); close.setBackground(UiKit.ripple(0xDD111827, 20f, 0x55FFFFFF, 1f, 0x55FFFFFF));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(UiKit.dp(44), UiKit.dp(44)); clp.gravity = Gravity.TOP | Gravity.END; clp.topMargin = UiKit.dp(24); clp.rightMargin = UiKit.dp(14); close.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { dialog.dismiss(); } }); root.addView(close, clp);
        if (doc.pages != null && !doc.pages.isEmpty()) {
            final int total = doc.pages.size();
            final ImageView pageView = new ImageView(this); pageView.setAdjustViewBounds(true); pageView.setScaleType(ImageView.ScaleType.FIT_CENTER); pageView.setBackground(UiKit.rounded(Color.WHITE, 8f));
            FrameLayout.LayoutParams ivlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT); ivlp.topMargin = UiKit.dp(78); ivlp.bottomMargin = UiKit.dp(100); root.addView(pageView, ivlp);
            TextView prev = UiKit.bold(this, "‹ 이전", 15, Color.WHITE); prev.setGravity(Gravity.CENTER); prev.setPadding(UiKit.dp(14), UiKit.dp(10), UiKit.dp(14), UiKit.dp(10)); prev.setBackground(UiKit.ripple(0xFF1E3A8A, 18f, 0, 0, 0x44FFFFFF));
            TextView next = UiKit.bold(this, "다음 ›", 15, Color.WHITE); next.setGravity(Gravity.CENTER); next.setPadding(UiKit.dp(14), UiKit.dp(10), UiKit.dp(14), UiKit.dp(10)); next.setBackground(UiKit.ripple(0xFF1E3A8A, 18f, 0, 0, 0x44FFFFFF));
            final TextView label = UiKit.bold(this, "", 12.5f, 0xFFE2E8F0); label.setGravity(Gravity.CENTER); label.setPadding(UiKit.dp(10), UiKit.dp(10), UiKit.dp(10), UiKit.dp(10)); label.setBackground(UiKit.rounded(0xCC111827, 16f));
            final int[] index = new int[]{0}; final Runnable[] render = new Runnable[1];
            render[0] = new Runnable() { @Override public void run() { int i = index[0]; Bitmap old = currentBitmap[0]; pageView.setImageDrawable(null); if (old != null && !old.isRecycled()) old.recycle(); currentBitmap[0] = null; Bitmap bm = ImageSupport.preview(doc.pages.get(i), 1800); currentBitmap[0] = bm; pageView.setImageBitmap(bm); label.setText((i + 1) + " / " + total + " 페이지"); prev.setAlpha(i > 0 ? 1f : 0.35f); next.setAlpha(i + 1 < total ? 1f : 0.35f); } };
            prev.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (index[0] > 0) { index[0]--; render[0].run(); } } });
            next.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (index[0] + 1 < total) { index[0]++; render[0].run(); } } });
            FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); plp.gravity = Gravity.BOTTOM | Gravity.START; plp.leftMargin = UiKit.dp(14); plp.bottomMargin = UiKit.dp(24); root.addView(prev, plp);
            FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); nlp.gravity = Gravity.BOTTOM | Gravity.END; nlp.rightMargin = UiKit.dp(14); nlp.bottomMargin = UiKit.dp(24); root.addView(next, nlp);
            FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); llp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL; llp.bottomMargin = UiKit.dp(26); root.addView(label, llp);
            dialog.setOnDismissListener(new DialogInterface.OnDismissListener() { @Override public void onDismiss(DialogInterface d) { pageView.setImageDrawable(null); Bitmap b = currentBitmap[0]; currentBitmap[0] = null; if (b != null && !b.isRecycled()) b.recycle(); } });
            render[0].run();
        } else {
            ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(0xFF0B1020);
            TextView text = UiKit.text(this, doc.text == null || doc.text.isEmpty() ? "(문서 내용이 없습니다)" : doc.text, 14.5f, 0xFFF8FAFC); text.setTextIsSelectable(true); text.setLineSpacing(UiKit.dpF(4.5f), 1f); text.setPadding(UiKit.dp(20), UiKit.dp(76), UiKit.dp(20), UiKit.dp(64)); text.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
            scroll.addView(text, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)); root.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        dialog.setContentView(root); dialog.show();
    }
    void showImagePreview(ImageAttachment attachment) {
        if (attachment == null) return;
        final Dialog dialog = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        ImageView full = new ImageView(this);
        full.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Bitmap bitmap = ImageSupport.preview(attachment, 2048);
        if (bitmap != null) full.setImageBitmap(bitmap);
        full.setContentDescription("첨부 이미지 전체 화면");
        root.addView(full, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        TextView close = UiKit.bold(this, "✕", 20, Color.WHITE);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("이미지 닫기");
        close.setBackground(UiKit.ripple(0xAA111827, 20f, 0x55FFFFFF, 1f, 0x55FFFFFF));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(UiKit.dp(44), UiKit.dp(44));
        clp.gravity = Gravity.TOP | Gravity.END; clp.topMargin = UiKit.dp(34); clp.rightMargin = UiKit.dp(18);
        close.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { dialog.dismiss(); } });
        root.addView(close, clp);
        TextView hint = UiKit.text(this, "화면을 탭하면 닫힙니다", 12, 0xCCFFFFFF);
        hint.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.gravity = Gravity.BOTTOM; hlp.bottomMargin = UiKit.dp(40);
        root.addView(hint, hlp);
        root.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { dialog.dismiss(); } });
        dialog.setContentView(root);
        dialog.show();
    }

    private ChatBubble addMessageBubble(ChatMessage message, boolean streamingPlaceholder) {
        boolean open = isOpen();
        int accent = (isRouter() || isDynamic()) ? UiKit.PRIMARY : UiKit.accent(open);
        ChatBubble bubble = new ChatBubble();
        bubble.message = message;
        bubble.assistant = "assistant".equals(message.role);
        int width = getResources().getDisplayMetrics().widthPixels;
        if (!bubble.assistant) {
            LinearLayout row = UiKit.row(this);
            row.setGravity(Gravity.END);
            LinearLayout.LayoutParams rowLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = UiKit.dp(7);
            rowLp.bottomMargin = UiKit.dp(7);
            boolean withImages = false; if (message.images != null) for (ImageAttachment candidate : message.images) if (!candidate.internal) { withImages = true; break; }
            boolean withDocs = message.documents != null && !message.documents.isEmpty();
            if (!withImages && !withDocs) {
                TextView tv = UiKit.text(this, message.content, 15.0f, Color.WHITE);
                tv.setTextIsSelectable(true);
                tv.setMaxWidth((int) (width * 0.82f));
                tv.setPadding(UiKit.dp(15), UiKit.dp(11), UiKit.dp(15), UiKit.dp(11));
                tv.setLineSpacing(UiKit.dpF(3.5f), 1.0f);
                tv.setBackground(UiKit.gradientBubble(UiKit.PRIMARY, UiKit.PRIMARY_END, 25, 25, 25, 25));
                tv.setClipToOutline(true);
                tv.setElevation(0f);
                row.addView(tv);
                bubble.contentView = tv;
            } else {
                final int attachmentBubbleWidth = Math.min(UiKit.dp(250), (int) (width * 0.82f));
                final int attachmentInnerWidth = attachmentBubbleWidth - UiKit.dp(16);
                LinearLayout box = UiKit.column(this);
                box.setPadding(UiKit.dp(8), UiKit.dp(8), UiKit.dp(8), UiKit.dp(12));
                box.setBackground(UiKit.gradientBubble(UiKit.PRIMARY, UiKit.PRIMARY_END, 25, 25, 25, 25));
                box.setClipToOutline(false);
                box.setElevation(0f);
                if (withDocs) for (final DocumentAttachment doc : message.documents) {
                    TextView chip = UiKit.bold(this, "▤  " + doc.name, 12.2f, Color.WHITE);
                    chip.setSingleLine(true); chip.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
                    chip.setPadding(UiKit.dp(10), UiKit.dp(7), UiKit.dp(10), UiKit.dp(7));
                    chip.setBackground(UiKit.ripple(0x30FFFFFF, 12f, 0, 0, 0x44FFFFFF));
                    chip.setClickable(true);
                    chip.setContentDescription("첨부 문서 보기: " + doc.name);
                    chip.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showDocumentPreview(doc); } });
                    LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); dlp.bottomMargin = UiKit.dp(6); box.addView(chip, dlp);
                }
                for (final ImageAttachment img : message.images) { if (img.internal) continue;
                    Bitmap bm = ImageSupport.preview(img, 440);
                    ImageView iv = new ImageView(this);
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    iv.setContentDescription("첨부 이미지 크게 보기");
                    iv.setClickable(true);
                    iv.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showImagePreview(img); } });
                    if (bm != null) {
                        iv.setImageBitmap(bm);
                        int targetW = attachmentInnerWidth;
                        int targetH = Math.max(UiKit.dp(112), Math.min(UiKit.dp(250), Math.round(targetW * (bm.getHeight() / (float) bm.getWidth()))));
                        LinearLayout.LayoutParams ilp = UiKit.lp(targetW, targetH); ilp.bottomMargin = UiKit.dp(6);
                        iv.setBackground(UiKit.rounded(UiKit.SURFACE_2, 15f)); iv.setClipToOutline(true);
                        box.addView(iv, ilp);
                    }
                }
                if (message.content != null && !message.content.isEmpty()) {
                    TextView tv = UiKit.text(this, message.content, 15.0f, Color.WHITE);
                    tv.setTextIsSelectable(true);
                    tv.setPadding(UiKit.dp(8), UiKit.dp(4), UiKit.dp(8), UiKit.dp(4));
                    tv.setLineSpacing(UiKit.dpF(3.8f), 1.0f);
                    tv.setClipToOutline(false);
                    box.addView(tv, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    bubble.contentView = tv;
                }
                row.addView(box, UiKit.lp(attachmentBubbleWidth, ViewGroup.LayoutParams.WRAP_CONTENT));
                if (bubble.contentView == null) { TextView hidden = new TextView(this); bubble.contentView = hidden; }
            }
            bubble.rootView = row;
            chatContainer.addView(row, rowLp);
            animateBubbleIn(row);
            return bubble;
        }

        LinearLayout wrapper = UiKit.column(this);
        LinearLayout.LayoutParams wrapperLp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wrapperLp.topMargin = UiKit.dp(8);
        wrapperLp.bottomMargin = UiKit.dp(8);
        TextView role = UiKit.bold(this, isDynamic() ? dynamicSession.name.toUpperCase(Locale.ROOT) : (isRouter() ? "OPENROUTER" : (open ? "OPENCODE GO" : "CORALBRICKS")), 10f, accent);
        role.setLetterSpacing(0.09f);
        role.setPadding(UiKit.dp(6), 0, 0, UiKit.dp(6));
        wrapper.addView(role);

        LinearLayout box = UiKit.column(this);
        box.setPadding(UiKit.dp(15), UiKit.dp(12), UiKit.dp(15), UiKit.dp(12));
        box.setBackground(UiKit.bubble(UiKit.PAPER, 26, 26, 26, 26));
        box.setClipToOutline(true);
        box.setElevation(0f);

        TextView reasoning = UiKit.text(this, "", 12.3f, UiKit.MUTED);
        reasoning.setTypeface(Typeface.create(UiKit.regularTypeface(), Typeface.ITALIC));
        reasoning.setMaxWidth((int) (width * 0.80f));
        reasoning.setLineSpacing(UiKit.dpF(3), 1.0f);
        reasoning.setPadding(UiKit.dp(10), UiKit.dp(8), UiKit.dp(10), UiKit.dp(8));
        reasoning.setBackground(UiKit.rounded(UiKit.SURFACE_2, 14f));
        reasoning.setVisibility(View.GONE);
        LinearLayout.LayoutParams rlp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = UiKit.dp(8);
        box.addView(reasoning, rlp);
        bubble.reasoningView = reasoning;

        TextView content = UiKit.text(this, "", 15.1f, UiKit.TEXT);
        content.setTextIsSelectable(true);
        content.setMaxWidth((int) (width * 0.80f));
        content.setLineSpacing(UiKit.dpF(3.8f), 1.0f);
        LinearLayout contentHost = UiKit.column(this);
        contentHost.addView(content, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(contentHost);
        bubble.contentHost = contentHost;
        bubble.contentView = content;

        TextView error = UiKit.text(this, "", 12.3f, UiKit.ERROR);
        error.setMaxWidth((int) (width * 0.80f));
        error.setVisibility(View.GONE);
        LinearLayout.LayoutParams elp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = UiKit.dp(8);
        box.addView(error, elp);
        bubble.errorView = error;

        wrapper.addView(box);
        bubble.rootView = wrapper;
        chatContainer.addView(wrapper, wrapperLp);
        paintBubble(bubble, message.content, message.reasoning, streamingPlaceholder);
        animateBubbleIn(wrapper);
        return bubble;
    }

    private void animateBubbleIn(View bubble) {
        if (bubble == null) return;
        bubble.setAlpha(0f);
        bubble.setTranslationY(UiKit.dpF(10f));
        bubble.setScaleX(0.965f);
        bubble.setScaleY(0.965f);
        bubble.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setStartDelay(20L).setDuration(280L)
                .setInterpolator(new DecelerateInterpolator(1.7f)).start();
    }

    private void attachToolDocumentTile(ChatBubble bubble, final AppModels.DocumentAttachment doc) {
        if (bubble == null || bubble.contentHost == null || doc == null) return;
        final String docKey = (doc.docId == null || doc.docId.isEmpty() ? doc.name : doc.docId) + "|" + doc.name;
        if (!bubble.toolDocsShown.add(docKey)) return;
        final boolean generated = doc.filePath != null && !doc.filePath.isEmpty();
        TextView chip = UiKit.bold(this, (generated ? "⬇ " : "▤ ") + doc.name + (generated ? "  ·  저장" : ""), 12.4f, UiKit.PRIMARY_INK);
        chip.setSingleLine(true); chip.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE); chip.setPadding(UiKit.dp(10), UiKit.dp(9), UiKit.dp(10), UiKit.dp(9));
        chip.setBackground(UiKit.ripple(UiKit.LAVENDER, 12f, UiKit.OUTLINE_STRONG, 1f, 0x226C4CE6)); chip.setClickable(true); chip.setContentDescription(generated ? "생성된 PDF 저장: " + doc.name : "생성된 문서 열기: " + doc.name);
        chip.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (generated) beginSaveGeneratedPdf(doc); else showDocumentPreview(doc); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); lp.topMargin = UiKit.dp(8); bubble.contentHost.addView(chip, lp);
    }

    private void beginSaveGeneratedPdf(final AppModels.DocumentAttachment doc) {
        if (doc == null || doc.filePath == null || doc.filePath.isEmpty() || !new java.io.File(doc.filePath).isFile()) { toast("생성된 PDF 파일을 찾을 수 없습니다."); return; }
        try {
            pendingGeneratedPdf = doc;
            Intent picker = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf").putExtra(Intent.EXTRA_TITLE, doc.name);
            startActivityForResult(picker, REQ_SAVE_GENERATED_PDF);
        } catch (Throwable t) { pendingGeneratedPdf = null; toast("PDF 저장 화면을 열지 못했습니다: " + t.getMessage()); }
    }

    private void handleGeneratedPdfSaveResult(int resultCode, Intent data) {
        final AppModels.DocumentAttachment doc = pendingGeneratedPdf; pendingGeneratedPdf = null;
        if (resultCode != RESULT_OK || data == null || data.getData() == null || doc == null) return;
        final Uri destination = data.getData();
        toast("생성된 PDF를 저장하는 중…");
        app.io.execute(new Runnable() { @Override public void run() {
            Throwable failure = null;
            try (java.io.InputStream in = new java.io.FileInputStream(doc.filePath); java.io.OutputStream out = getContentResolver().openOutputStream(destination, "w")) {
                if (out == null) throw new Exception("저장 위치를 열 수 없습니다."); byte[] buf = new byte[32768]; int n; while ((n = in.read(buf)) != -1) out.write(buf, 0, n); out.flush();
            } catch (Throwable t) { failure = t; }
            final Throwable error = failure;
            app.main.post(new Runnable() { @Override public void run() { toast(error == null ? "PDF 저장 완료 · " + doc.name : "PDF 저장 실패: " + friendlyError(error)); } });
        }});
    }

    private void paintBubble(ChatBubble bubble, String content, String reasoning, boolean isStreaming) {
        if (bubble == null || !bubble.assistant) return;
        if (bubble.toolRunning) { bubble.toolRunning = false; bubble.errorView.setVisibility(View.GONE); }
        String cleanReasoning = reasoning == null ? "" : reasoning.trim();
        if (!cleanReasoning.isEmpty()) {
            bubble.reasoningView.setVisibility(View.VISIBLE);
            if (isStreaming) {
                String prev = bubble.streamShownReasoning == null ? "" : bubble.streamShownReasoning;
                if (prev.isEmpty() || !cleanReasoning.startsWith(prev)) {
                    bubble.reasoningView.setText("사고 과정\n" + reasoningPreview(cleanReasoning));
                } else if (prev.length() < 720) {
                    String added = cleanReasoning.substring(prev.length());
                    if (cleanReasoning.length() <= 720) bubble.reasoningView.append(added);
                    else bubble.reasoningView.setText("사고 과정\n" + reasoningPreview(cleanReasoning));
                }
                bubble.streamShownReasoning = cleanReasoning;
            } else {
                MarkdownRenderer.apply(this, bubble.reasoningView, "사고 과정\n" + reasoningPreview(cleanReasoning));
            }
        } else {
            bubble.streamShownReasoning = "";
            if (!isStreaming) bubble.reasoningView.setText("사고 과정\n" + reasoningPreview(cleanReasoning));
            bubble.reasoningView.setVisibility(View.GONE);
        }
        if (isStreaming) {
            if (content != null && !content.isEmpty()) {
                String shown = bubble.streamShownAnswer == null ? "" : bubble.streamShownAnswer;
                bubble.contentView.setTextColor(UiKit.TEXT);
                if (!shown.isEmpty() && content.startsWith(shown)) {
                    bubble.contentView.append(content.substring(shown.length()));
                } else {
                    bubble.contentView.setText(content);
                }
                bubble.streamShownAnswer = content;
            } else {
                bubble.streamShownAnswer = "";
                bubble.contentView.setTextColor(UiKit.MUTED);
                bubble.contentView.setText("답변을 작성하는 중…");
            }
            return;
        }
        bubble.streamShownAnswer = "";
        if (content != null && !content.isEmpty()) {
            bubble.contentView.setTextColor(UiKit.TEXT);
            boolean richRebuilt = false;
            if ((RichMarkdownRenderer.hasTable(content) || RichMarkdownRenderer.hasLocalImage(content)) && bubble.contentHost != null) {
                int contentWidth = Math.max(UiKit.dp(200), (int) (getResources().getDisplayMetrics().widthPixels * 0.80f) - UiKit.dp(30));
                ViewGroup.LayoutParams hlp = bubble.contentHost.getLayoutParams();
                if (hlp != null) { hlp.width = contentWidth; bubble.contentHost.setLayoutParams(hlp); }
                RichMarkdownRenderer.render(this, bubble.contentHost, content, contentWidth);
                bubble.toolDocsShown.clear(); richRebuilt = true;
            } else {
                MarkdownRenderer.apply(this, bubble.contentView, content);
            }
            if (!bubble.exportRowAdded && bubble.contentHost != null) {
                bubble.exportRowAdded = true;
                final String exportText = content;
                LinearLayout exportRow = UiKit.row(this); exportRow.setPadding(0, UiKit.dp(8), 0, 0);
                TextView pdfButton = UiKit.outlineButton(this, "PDF로 저장", UiKit.PRIMARY_INK, UiKit.OUTLINE); pdfButton.setTextSize(12f); pdfButton.setMinHeight(0); pdfButton.setMinimumHeight(0); pdfButton.setPadding(UiKit.dp(12), UiKit.dp(6), UiKit.dp(12), UiKit.dp(6));
                pdfButton.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { beginExportDocument(true, exportText); } });
                TextView docxButton = UiKit.outlineButton(this, "Word로 저장", UiKit.PRIMARY_INK, UiKit.OUTLINE); docxButton.setTextSize(12f); docxButton.setMinHeight(0); docxButton.setMinimumHeight(0); docxButton.setPadding(UiKit.dp(12), UiKit.dp(6), UiKit.dp(12), UiKit.dp(6));
                docxButton.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { beginExportDocument(false, exportText); } });
                exportRow.addView(pdfButton); LinearLayout.LayoutParams dLp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); dLp.leftMargin = UiKit.dp(8); exportRow.addView(docxButton, dLp);
                bubble.contentHost.addView(exportRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            if (bubble.message != null && bubble.message.documents != null) for (AppModels.DocumentAttachment generatedDoc : bubble.message.documents) if (generatedDoc.filePath != null && !generatedDoc.filePath.isEmpty()) attachToolDocumentTile(bubble, generatedDoc);
        } else {
            bubble.contentView.setTextColor(UiKit.MUTED);
            bubble.contentView.setText("(본문 없음)");
        }
    }

    private void beginExportDocument(boolean pdf, String markdown) {
        if (markdown == null || markdown.trim().isEmpty()) { toast("저장할 답변 내용이 없습니다."); return; }
        if (streaming) { toast("응답이 완료된 뒤 저장할 수 있습니다."); return; }
        pendingExportMarkdown = markdown; pendingExportPdf = pdf;
        try {
            Intent picker = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(pdf ? "application/pdf" : "application/vnd.openxmlformats-officedocument.wordprocessingml.document").putExtra(Intent.EXTRA_TITLE, DocumentExporter.timestampName(pdf ? "pdf" : "docx"));
            startActivityForResult(picker, pdf ? REQ_EXPORT_PDF : REQ_EXPORT_DOCX);
        } catch (Throwable t) { pendingExportMarkdown = null; toast("문서 저장 화면을 열지 못했습니다: " + t.getMessage()); }
    }

    private void handleDocumentExportResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQ_EXPORT_PDF && requestCode != REQ_EXPORT_DOCX) return;
        final String markdown = pendingExportMarkdown; final boolean pdf = requestCode == REQ_EXPORT_PDF; pendingExportMarkdown = null;
        if (resultCode != RESULT_OK || data == null || data.getData() == null || markdown == null) return;
        final Uri destination = data.getData();
        toast(pdf ? "PDF 문서를 생성하는 중…" : "Word 문서를 생성하는 중…");
        app.io.execute(new Runnable() { @Override public void run() {
            Throwable failure = null; int pages = 0;
            try (java.io.OutputStream out = getContentResolver().openOutputStream(destination, "w")) { if (out == null) throw new Exception("저장 위치를 열 수 없습니다."); if (pdf) pages = DocumentExporter.renderPdf(MainActivity.this, markdown, out); else DocumentExporter.writeDocx(markdown, out); out.flush(); }
            catch (Throwable t) { failure = t; }
            final Throwable error = failure; final int pageCount = pages;
            app.main.post(new Runnable() { @Override public void run() {
                if (error != null) toast("문서 생성 실패: " + friendlyError(error)); else toast(pdf ? "PDF 저장 완료 · " + pageCount + "페이지" : "Word(DOCX) 저장 완료");
            }});
        }});
    }

    private String reasoningPreview(String reasoning) {
        if (reasoning.length() <= 720) return reasoning;
        return reasoning.substring(0, 720).trim() + "…";
    }

    // ---------------------------------------------------------------------
    // Chat streaming
    // ---------------------------------------------------------------------

private void startNewChat() {
        if (streaming) { toast("응답 생성 중에는 새 대화를 시작할 수 없습니다."); return; }
        if (activeMessages().isEmpty()) {
            pendingImages.clear(); pendingDocs.clear(); updateAttachmentsStrip(); if (input != null) input.setText(""); updateComposer();
            toast("새 채팅 화면입니다."); return;
        }
        beginDraft();
        pendingImages.clear(); pendingDocs.clear(); updateAttachmentsStrip(); if (input != null) input.setText("");
        updateComposer(); renderConversation();
    }
    private void sendCurrentMessage() {
        if (streaming || input.getText() == null) return;
        String rawPrompt = input.getText().toString().trim();
        final boolean hasImages = !pendingImages.isEmpty();
        final boolean hasDocs = !pendingDocs.isEmpty();
        if (rawPrompt.isEmpty() && !hasImages && !hasDocs) return;
        final String provider = currentProvider;
        if (!isSignedIn(provider)) {
            toast(providerTitle(provider) + " 연결이 먼저 필요합니다.");
            startLoginFor(provider);
            return;
        }
        ModelInfo model = activeSelected();
        if (model == null) {
            toast("사용할 모델을 먼저 선택하세요.");
            handleModelCardClick();
            return;
        }
        if (hasImages && !model.image) {
            toast("선택한 모델은 이미지 입력을 지원하지 않습니다. 이미지 지원 모델을 선택하세요.");
            return;
        }
        if (rawPrompt.isEmpty()) rawPrompt = hasImages ? "이 이미지를 설명해 주세요." : "첨부한 파일의 내용을 확인해 주세요.";
        final String prompt = rawPrompt;
        ensureConversationForPrompt(provider, prompt, model);
        final List<ChatMessage> target = activeMessages();
        final boolean wasEmpty = target.isEmpty();
        ChatMessage user = new ChatMessage("user", prompt, "");
        if (hasImages) user.images.addAll(pendingImages);
        if (hasDocs) { user.documents.addAll(pendingDocs); if (model.image) for (DocumentAttachment doc : pendingDocs) if (doc.pages != null) for (ImageAttachment page : doc.pages) if (page.internal) user.images.add(page); }
        if (hasImages || hasDocs) {
            pendingImages.clear(); pendingDocs.clear();
            updateAttachmentsStrip();
            updateComposer();
        }
        target.add(user);
        saveHistory(provider);
        input.setText("");
        if (wasEmpty) chatContainer.removeAllViews();
        addMessageBubble(user, false);
        final List<ChatMessage> requestHistory = new ArrayList<>(target);

        ChatMessage assistant = new ChatMessage("assistant", "", "");
        target.add(assistant);
        final ChatBubble bubble = addMessageBubble(assistant, true);
        scrollToBottom();
        String savedEffort = prefs.getString("effort_" + provider, "auto");
        if (model.efforts == null || model.efforts.isEmpty() || (!"auto".equals(savedEffort) && !model.efforts.contains(savedEffort))) savedEffort = "";
        startStreaming(provider, model, requestHistory, assistant, bubble, savedEffort);
    }

    private void maybeEnableBackgroundKeepAlive(final String provider, final ModelInfo model) {
        if (prefs.getBoolean("bg_keepalive_v2", true)) { enableBackgroundKeepAlive(provider, model); requestNotificationPermissionIfNeeded(); return; }
        if (prefs.getBoolean("bg_keepalive_asked", false)) return;
        prefs.edit().putBoolean("bg_keepalive_asked", true).apply();
        new AlertDialog.Builder(this)
            .setTitle("백그라운드에서도 응답을 계속할까요?")
            .setMessage("긴 답변이 생성되는 동안 앱을 나가거나 화면을 꺼도 계속 받으려면 포그라운드 서비스가 필요합니다.\n\n· 진행 상태만 담은 지속 알림이 표시됩니다.\n· 알림에는 대화 내용이 표시되지 않습니다.\n· 응답이 끝나거나 취소되면 서비스와 알림이 자동으로 사라집니다.\n\n나중에 계정 및 연결에서 언제든 변경할 수 있습니다.")
            .setPositiveButton("백그라운드 계속", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) {
                prefs.edit().putBoolean("bg_keepalive_v2", true).apply();
                if (streaming) enableBackgroundKeepAlive(provider, model);
                requestNotificationPermissionIfNeeded();
                toast("백그라운드 응답을 켰습니다.");
            }})
            .setNegativeButton("이번엔 앱에서만", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) {
                prefs.edit().putBoolean("bg_keepalive_v2", false).apply();
                toast("이 응답은 앱을 보고 있을 때만 계속됩니다.");
            }})
            .setCancelable(false).show();
    }

    private void enableBackgroundKeepAlive(String provider, ModelInfo model) {
        StreamKeepAliveService.start(this, providerTitle(provider) + " 응답 생성 중", (model == null ? "AI" : (model.name == null ? model.id : model.name)) + " · 앱을 나가도 응답이 계속 진행됩니다");
        app.main.postDelayed(new Runnable() { @Override public void run() {
            if (StreamKeepAliveService.lastError != null && !StreamKeepAliveService.lastError.isEmpty()) toast("알림 서비스를 시작하지 못했습니다: " + StreamKeepAliveService.lastError);
        }}, 1200L);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            boolean asked = prefs.getBoolean("notif_permission_asked", false);
            if (!asked) {
                prefs.edit().putBoolean("notif_permission_asked", true).apply();
                try { requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 7201); } catch (Throwable ignored) { showNotificationSettingsGuide(); }
            } else showNotificationSettingsGuide();
            return;
        }
        try {
            android.app.NotificationManager nm = getSystemService(android.app.NotificationManager.class);
            if (nm != null && !nm.areNotificationsEnabled()) { showNotificationSettingsGuide(); return; }
            if (nm != null) { android.app.NotificationChannel ch = nm.getNotificationChannel("foroauth_stream_v2"); if (ch != null && ch.getImportance() == android.app.NotificationManager.IMPORTANCE_NONE) showNotificationSettingsGuide(); }
        } catch (Throwable ignored) {}
    }

    private void showNotificationSettingsGuide() {
        if (notifGuideShown || isFinishing()) return;
        notifGuideShown = true;
        new AlertDialog.Builder(this).setTitle("진행 상태 알림이 보이지 않습니다")
            .setMessage("Android 알림 권한이 꺼져 있어 [ForOauth] 작업하는 중 카드가 알림창에 표시되지 않습니다.\n\n기기 설정 → 앱 → ForOauth → 알림에서 ‘알림 표시’와 ‘ForOauth 작업 상태’ 채널을 허용하세요. 백그라운드 서비스 자체는 계속 동작할 수 있습니다.")
            .setPositiveButton("알림 설정 열기", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) {
                try { Intent i = new Intent("android.settings.APP_NOTIFICATION_SETTINGS"); i.putExtra("android.provider.extra.APP_PACKAGE", getPackageName()); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); }
                catch (Throwable t) { try { startActivity(new Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.parse("package:" + getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable ignored) {} }
            }}).setNegativeButton("닫기", null).show();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 7201) {
            boolean granted = grantResults.length > 0 && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
            if (!granted) { toast("알림 권한이 필요합니다. 설정을 자동으로 안내합니다."); showNotificationSettingsGuide(); }
        }
    }
    private void startStreaming(final String provider, final ModelInfo model, final List<ChatMessage> history,
                                final ChatMessage assistant, final ChatBubble bubble, final String effort) {
        final StreamBuffer buffer = new StreamBuffer();
        final StreamControl control = new StreamControl();
        activeBuffer = buffer;
        activeControl = control;
        StreamKeepAliveService.stopCallback = new Runnable() { @Override public void run() { control.cancel(); } };
        activeBubble = bubble;
        activeProvider = provider;
        streaming = true;
        streamAutoFollow = true;
        maybeEnableBackgroundKeepAlive(provider, model);
        updateTabs();
        updateComposer();
        final String conversationId = currentConversationId == null || currentConversationId.isEmpty() ? UUID.randomUUID().toString() : currentConversationId;
        final StreamControl.Sink sink = new StreamControl.Sink() {
            @Override public void onDelta(String text, boolean reasoning) {
                buffer.append(text, reasoning);
                queuePaint(bubble, buffer);
            }
            @Override public void onToolStatus(final String status) {
                StreamKeepAliveService.setActivityStatus(status);
                app.main.post(new Runnable() { @Override public void run() {
                    if (!streaming || activeBubble != bubble) return;
                    bubble.toolRunning = true;
                    bubble.errorView.setTextColor(UiKit.PRIMARY_INK);
                    bubble.errorView.setText("⚙ " + status);
                    bubble.errorView.setVisibility(View.VISIBLE);
                }});
            }
            @Override public void onToolDocument(final AppModels.DocumentAttachment document) {
                if (document == null) return;
                assistant.documents.add(document);
                app.main.post(new Runnable() { @Override public void run() {
                    if (streaming && activeBubble == bubble) {
                        attachToolDocumentTile(bubble, document);
                        saveHistory(provider);
                    }
                }});
            }
        };
        app.io.execute(new Runnable() {
            @Override public void run() {
                Throwable error = null;
                try { TransportOptimizer.fit(history); } catch (Throwable ignored) {}
                for (int attempt = 0; attempt < 2; attempt++) {
                try {
                    if (P_CORAL.equals(provider)) {
                        CoralSession session = app.requireCoral();
                        CoralApi.streamChat(session.apiKey, model.id, history, conversationId, effort, control, sink);
                    } else if (P_DYNAMIC.equals(provider)) {
                        if (dynamicSession == null) throw new ApiException("선택한 제공자 연결이 필요합니다.", 401, "login_required");
                        if ("hf_oauth".equals(dynamicSession.authKind) && dynamicSession.expiresAt > 0 && System.currentTimeMillis() >= dynamicSession.expiresAt - 60000L) {
                            HuggingFaceOAuth.Tokens refreshed = HuggingFaceOAuth.refresh(dynamicSession.refreshToken);
                            dynamicSession.apiKey = refreshed.accessToken; dynamicSession.refreshToken = refreshed.refreshToken; dynamicSession.expiresAt = refreshed.expiresAt;
                            app.accounts.saveDynamicProvider(dynamicSession);
                        } else if ("chatgpt_oauth".equals(dynamicSession.authKind) && dynamicSession.expiresAt > 0 && System.currentTimeMillis() >= dynamicSession.expiresAt - 60000L) {
                            ChatGptOAuth.Tokens refreshed = ChatGptOAuth.refresh(dynamicSession.clientId, dynamicSession.refreshToken);
                            dynamicSession.apiKey = refreshed.accessToken; dynamicSession.refreshToken = refreshed.refreshToken; dynamicSession.expiresAt = refreshed.expiresAt;
                            app.accounts.saveDynamicProvider(dynamicSession);
                        }
                        DynamicApi.streamChat(dynamicSession.apiBase, dynamicSession.apiKey, model, history, effort, control, sink);
                    } else if (P_OPENROUTER.equals(provider)) {
                        AppModels.RouterSession session = app.accounts.getRouter();
                        if (session == null) throw new ApiException("OpenRouter 연결이 필요합니다.", 401, "login_required");
                        OpenRouterApi.streamChat(session.apiKey, model.id, history, conversationId, effort, control, sink);
                    } else {
                        String token = app.freshOpenCodeToken();
                        OpenCodeSession session = app.accounts.getOpenCode();
                        if (session == null) throw new ApiException("OpenCode 로그인이 필요합니다.", 401, "login_required");
                        OpenCodeApi.streamChat(MainActivity.this, token, session.orgId, model, history, conversationId, effort, control, sink);
                    }
                    error = null; break;
                } catch (Throwable t) {
                    Snapshot partial = buffer.snapshot();
                    boolean transientNetwork = (t instanceof SocketException || t instanceof SocketTimeoutException || t instanceof SSLException || t instanceof ConnectException);
                    if (attempt == 0 && transientNetwork && partial.answer.isEmpty() && partial.reasoning.isEmpty() && !control.isCancelled()) {
                        try { Thread.sleep(1400L); } catch (InterruptedException ignored) {}
                        if (control.isCancelled()) { error = t; break; }
                        continue;
                    }
                    error = t; break;
                }
                }
                final Throwable finalError = error;
                app.main.post(new Runnable() {
                    @Override public void run() {
                        finishStreaming(control, finalError);
                    }
                });
            }
        });
    }

    private void queuePaint(final ChatBubble bubble, final StreamBuffer buffer) {
        if (!paintPosted.compareAndSet(false, true)) return;
        app.main.postDelayed(new Runnable() {
            @Override public void run() {
                paintPosted.set(false);
                if (!streaming || activeBubble != bubble || activeBuffer != buffer) return;
                Snapshot s = buffer.snapshot();
                paintBubble(bubble, s.answer, s.reasoning, true);
                autoFollowStream();
                updateScrollButton();
            }
        }, 48);
    }

    private void finishStreaming(StreamControl control, Throwable error) {
        if (!streaming || control != activeControl) return;
        StreamKeepAliveService.setActivityStatus(null);
        final ChatBubble bubble = activeBubble;
        final StreamBuffer buffer = activeBuffer;
        final String provider = activeProvider;
        final ChatMessage message = bubble.message;
        final Snapshot s = buffer.snapshot();
        final boolean cancelled = control.isCancelled();
        List<ChatMessage> messages = P_DYNAMIC.equals(provider) ? dynamicMessages : (P_OPENROUTER.equals(provider) ? routerMessages : (P_OPENCODE.equals(provider) ? openMessages : coralMessages));

        if (cancelled) {
            if (s.answer.isEmpty() && s.reasoning.isEmpty()) {
                messages.remove(message);
                chatContainer.removeView(bubble.rootView);
            } else {
                message.content = s.answer;
                message.reasoning = s.reasoning;
                paintBubble(bubble, s.answer, s.reasoning, false);
                bubble.errorView.setTextColor(UiKit.MUTED);
                bubble.errorView.setText("생성을 중지했습니다.");
                bubble.errorView.setVisibility(View.VISIBLE);
                saveHistory(provider);
            }
            toast("생성을 중지했습니다.");
        } else if (error != null) {
            String friendly = friendlyError(error);
            if (s.answer.isEmpty() && s.reasoning.isEmpty()) {
                messages.remove(message);
                bubble.contentView.setTextColor(UiKit.MUTED);
                bubble.contentView.setText("응답을 받지 못했습니다.");
                bubble.errorView.setTextColor(UiKit.ERROR);
                bubble.errorView.setText(friendly);
                bubble.errorView.setVisibility(View.VISIBLE);
            } else {
                message.content = s.answer;
                message.reasoning = s.reasoning;
                paintBubble(bubble, s.answer, s.reasoning, false);
                BubbleViews.showError(bubble, friendly);
                saveHistory(provider);
            }
        } else if (s.answer.isEmpty() && s.reasoning.isEmpty()) {
            messages.remove(message);
            bubble.contentView.setTextColor(UiKit.MUTED);
            bubble.contentView.setText("응답을 받지 못했습니다.");
            bubble.errorView.setTextColor(UiKit.ERROR);
            bubble.errorView.setText("모델이 빈 응답을 반환했습니다.");
            bubble.errorView.setVisibility(View.VISIBLE);
        } else {
            message.content = s.answer;
            message.reasoning = s.reasoning;
            paintBubble(bubble, s.answer, s.reasoning, false);
            saveHistory(provider);
        }

        streaming = false;
        StreamKeepAliveService.stopCallback = null;
        if (activityVisible) syncKeepAliveIdle(); else StreamKeepAliveService.stop(this);
        activeControl = null;
        activeBubble = null;
        activeBuffer = null;
        activeProvider = null;
        updateTabs();
        updateModelChip();
        updateComposer();
        scrollToBottom();
        if (isFinishing()) historyIo.shutdown();
    }

    /** Tiny indirection keeps notifyDataSetChanged-style concerns out of finishStreaming. */
    private static final class BubbleViews {
        static void showError(ChatBubble bubble, String message) {
            bubble.errorView.setTextColor(UiKit.ERROR);
            bubble.errorView.setText("⚠ " + message);
            bubble.errorView.setVisibility(View.VISIBLE);
        }
    }

    private void saveHistory(final String provider) {
        final List<ChatMessage> snapshot = new ArrayList<>(P_DYNAMIC.equals(provider) ? dynamicMessages : (P_OPENROUTER.equals(provider) ? routerMessages : (P_OPENCODE.equals(provider) ? openMessages : coralMessages)));
        final String conversationId = currentConversationId;
        if (conversationId == null || conversationId.isEmpty()) return;
        final String preview = previewForMessages(snapshot);
        historyIo.execute(new Runnable() {
            @Override public void run() {
                app.accounts.saveConversationMessages(conversationId, snapshot);
                app.accounts.touchConversation(conversationId, System.currentTimeMillis(), preview);
            }
        });
    }

    private String friendlyError(Throwable t) {
        if (t instanceof ApiException) {
            ApiException e = (ApiException) t;
            String msg = e.getMessage() == null ? "" : e.getMessage().trim();
            if (e.status == 401) {
                if (msg.contains("만료") || msg.contains("로그인")) return msg;
                return "로그인이 필요합니다. 계정에서 다시 연결하세요." + (msg.isEmpty() ? "" : " (" + shorten(msg, 160) + ")");
            }
            if (e.status == 403) return "이 모델을 사용할 권한이 없습니다. " + shorten(msg, 360);
            if (e.status == 429) return "요청 한도에 도달했습니다. 잠시 후 다시 시도하세요." + (msg.isEmpty() ? "" : " (" + shorten(msg, 180) + ")");
            if (e.status >= 500) return "공급자 서버가 일시적으로 응답하지 않습니다 (" + e.status + "). 잠시 후 다시 시도하세요.";
            if (e.status == 200) return "공급자 스트림 오류: " + shorten(msg, 420);
            if (e.status > 0) return "요청이 거부되었습니다 (" + e.status + "): " + shorten(msg, 420);
            return shorten(msg.isEmpty() ? "알 수 없는 오류가 발생했습니다." : msg, 420);
        }
        if (t instanceof UnknownHostException) return "네트워크에 연결할 수 없습니다. 인터넷 연결과 비행기 모드를 확인하세요.";
        if (t instanceof SocketTimeoutException) return "응답 시간이 초과되었습니다. 연결 상태를 확인한 뒤 다시 시도하세요.";
        if (t instanceof SSLException) return "보안 연결(TLS)을 맺지 못했습니다. 네트워크를 확인한 뒤 다시 시도하세요.";
        if (t instanceof ConnectException) return "서버에 연결하지 못했습니다. 인터넷 연결을 확인하세요.";
        if (t instanceof SocketException || t instanceof IOException) return "네트워크 연결이 끊어졌습니다. 다시 시도하세요.";
        String msg = t.getMessage();
        return "예기치 못한 오류가 발생했습니다" + (msg == null || msg.trim().isEmpty() ? "." : ": " + shorten(msg, 220));
    }

    private String shorten(String s, int max) {
        if (s == null) return "";
        String out = s.replace('\n', ' ').replace('\r', ' ').trim();
        if (out.length() > max) out = out.substring(0, max) + "…";
        return out;
    }

    // ---------------------------------------------------------------------
    // Models
    // ---------------------------------------------------------------------

    private String modelPrefKey(String provider) {
        if (P_DYNAMIC.equals(provider)) return "model_dynamic";
        if (P_OPENROUTER.equals(provider)) return "model_openrouter";
        return P_OPENCODE.equals(provider) ? "model_opencode" : "model_coral";
    }

    private void resolveSelection(String provider) {
        boolean open = P_OPENCODE.equals(provider);
        boolean router = P_OPENROUTER.equals(provider) || P_DYNAMIC.equals(provider);
        List<ModelInfo> list = P_DYNAMIC.equals(provider) ? dynamicModels : (router ? routerModels : (open ? openModels : coralModels));
        String saved = prefs.getString(modelPrefKey(provider), "");
        ModelInfo chosen = findModel(list, saved);
        if (chosen == null) {
            String[] preferred = router
                    ? new String[]{"deepseek/deepseek-v4.1-flash", "openai/gpt-6-luna", "anthropic/claude-haiku-5-5", "google/gemini-4-argon"}
                    : (open
                    ? new String[]{"deepseek-v4.1-flash", "deepseek-v4.1-flash-fast", "claude-haiku-5-5", "gpt-6-luna", "glm-5.4", "kimi-k3.2-flash"}
                    : new String[]{"deepseek-v4.1-flash-value", "deepseek-v4.1-flash", "deepseek-v4.1-flash-fast", "amazon-ergo-1.0-value", "qwen4-35b-a3b-value"});
            for (String id : preferred) {
                chosen = findModel(list, id);
                if (chosen != null) break;
            }
        }
        if (chosen == null && !list.isEmpty()) chosen = list.get(0);
        if (P_DYNAMIC.equals(provider)) dynamicSelected = chosen;
        else if (router) routerSelected = chosen;
        else if (open) openSelected = chosen;
        else coralSelected = chosen;
        if (chosen != null) prefs.edit().putString(modelPrefKey(provider), chosen.id).apply();
    }

    private ModelInfo findModel(List<ModelInfo> list, String id) {
        if (id == null || id.isEmpty()) return null;
        for (ModelInfo m : list) if (id.equals(m.id)) return m;
        return null;
    }

    private void selectModel(String provider, ModelInfo model) {
        if (P_DYNAMIC.equals(provider)) dynamicSelected = model;
        else if (P_OPENROUTER.equals(provider)) routerSelected = model;
        else if (P_OPENCODE.equals(provider)) openSelected = model;
        else coralSelected = model;
        prefs.edit().putString(modelPrefKey(provider), model.id).apply();
    }

    private void refreshRouterModels(final boolean announce) {
        if (!isSignedIn(P_OPENROUTER)) return;
        final int gen = ++routerGeneration;
        routerLoading = true;
        if (isRouter()) updateModelChip();
        app.io.execute(new Runnable() { @Override public void run() {
            List<ModelInfo> fetched = null; Throwable failure = null;
            try {
                AppModels.RouterSession session = app.accounts.getRouter();
                if (session == null) throw new ApiException("OpenRouter 연결이 필요합니다.", 401, "login_required");
                fetched = OpenRouterApi.fetchModels(session.apiKey);
            } catch (Throwable t) { failure = t; }
            final List<ModelInfo> result = fetched; final Throwable err = failure;
            app.main.post(new Runnable() { @Override public void run() {
                if (gen != routerGeneration) return;
                routerLoading = false;
                if (result != null) { routerModels.clear(); routerModels.addAll(result); prefs.edit().putString("models_openrouter", ModelCache.encode(routerModels)).apply(); resolveSelection(P_OPENROUTER); }
                updateModelChip(); updateEffortChip();
                if (announce) toast(err != null ? "OpenRouter 모델을 불러오지 못했습니다: " + shorten(friendlyError(err), 120) : "OpenRouter 모델 목록을 새로 고쳤습니다.");
            }});
        }});
    }

    private void refreshModels(final String provider, final boolean announce) {
        if (P_DYNAMIC.equals(provider)) return;
        if (P_OPENROUTER.equals(provider)) { refreshRouterModels(announce); return; }
        if (!isSignedIn(provider)) {
            updateModelChip();
            return;
        }
        if (P_CORAL.equals(provider)) {
            final int gen = ++coralGeneration;
            coralLoading = true;
            if (P_CORAL.equals(currentProvider)) updateModelChip();
            app.io.execute(new Runnable() {
                @Override public void run() {
                    List<ModelInfo> fetched = null;
                    Throwable failure = null;
                    try {
                        CoralSession session = app.accounts.getCoral();
                        if (session == null) throw new ApiException("CoralBricks 로그인이 필요합니다.", 401, "login_required");
                        fetched = CoralApi.fetchModels(session.apiKey);
                    } catch (Throwable t) {
                        failure = t;
                    }
                    final List<ModelInfo> result = fetched;
                    final Throwable err = failure;
                    app.main.post(new Runnable() {
                        @Override public void run() {
                            if (gen != coralGeneration) return;
                            coralLoading = false;
                            if (result != null) {
                                coralModels.clear();
                                coralModels.addAll(result);
                                prefs.edit().putString("models_coral", ModelCache.encode(coralModels)).apply();
                                resolveSelection(P_CORAL);
                            }
                            updateModelChip();
                            if (announce) {
                                if (err != null) toast("모델 목록을 새로 고치지 못했습니다: " + shorten(friendlyError(err), 140));
                                else if (result != null && result.isEmpty()) toast("이 계정에서 사용할 수 있는 채팅 모델이 없습니다.");
                                else toast("CoralBricks 모델 목록을 새로 고쳤습니다.");
                            }
                        }
                    });
                }
            });
        } else {
            final int gen = ++openGeneration;
            openLoading = true;
            if (P_OPENCODE.equals(currentProvider)) updateModelChip();
            app.io.execute(new Runnable() {
                @Override public void run() {
                    List<ModelInfo> fetched = null;
                    Throwable failure = null;
                    try {
                        fetched = OpenCodeApi.fetchCatalog();
                    } catch (Throwable t) {
                        failure = t;
                    }
                    final List<ModelInfo> result = fetched;
                    final Throwable err = failure;
                    app.main.post(new Runnable() {
                        @Override public void run() {
                            if (gen != openGeneration) return;
                            openLoading = false;
                            boolean usedFallback = false;
                            if (result != null) {
                                openModels.clear();
                                openModels.addAll(result);
                                prefs.edit().putString("models_opencode", ModelCache.encode(openModels)).apply();
                            } else if (openModels.isEmpty()) {
                                openModels.addAll(OpenCodeApi.fallbackCatalog());
                                usedFallback = true;
                            }
                            resolveSelection(P_OPENCODE);
                            updateModelChip();
                            if (announce) {
                                if (err != null) toast("실시간 카탈로그에 연결하지 못해 " + (usedFallback ? "기본 모델 목록을 사용합니다." : "캐시된 목록을 유지합니다."));
                                else toast("OpenCode GO 모델 목록을 새로 고쳤습니다.");
                            }
                        }
                    });
                }
            });
        }
    }

    private void handleModelCardClick() {
        if (streaming) {
            toast("응답 생성 중에는 모델을 바꿀 수 없습니다.");
            return;
        }
        final String provider = currentProvider;
        if (!isSignedIn(provider)) {
            startLoginFor(provider);
            return;
        }
        List<ModelInfo> models = activeModels();
        if (models.isEmpty()) {
            boolean loading = P_OPENROUTER.equals(provider) ? routerLoading : (P_OPENCODE.equals(provider) ? openLoading : coralLoading);
            if (loading) toast("모델 목록을 불러오는 중입니다.");
            else refreshModels(provider, true);
            return;
        }
        showModelPicker();
    }

    private void showModelPicker() {
        final String provider = currentProvider;
        final boolean open = P_OPENCODE.equals(provider);
        final boolean router = P_OPENROUTER.equals(provider) || P_DYNAMIC.equals(provider);
        final int accent = router ? UiKit.PRIMARY : UiKit.accent(open);
        final int softAccent = router ? UiKit.LAVENDER : UiKit.accentSoft(open);
        final List<ModelInfo> source = new ArrayList<>(activeModels());
        final ModelInfo current = activeSelected();
        final Dialog dialog = newSheet();
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 32f));
        sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(18));
        sheet.addView(grabber());

        LinearLayout header = UiKit.row(this);
        LinearLayout titleCol = UiKit.column(this);
        TextView title = UiKit.bold(this, "모델 선택", 20.5f, UiKit.TEXT);
        titleCol.addView(title);
        TextView sub = UiKit.text(this, providerTitle(provider) + " · 사용 가능한 모델 " + source.size() + "개", 12, UiKit.MUTED);
        LinearLayout.LayoutParams subLp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = UiKit.dp(4);
        titleCol.addView(sub, subLp);
        header.addView(titleCol, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = UiKit.bold(this, "닫기", 12.5f, accent);
        close.setPadding(UiKit.dp(10), UiKit.dp(8), UiKit.dp(10), UiKit.dp(8));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        header.addView(close);
        LinearLayout.LayoutParams headerLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headerLp.topMargin = UiKit.dp(4);
        sheet.addView(header, headerLp);

        final EditText search = new EditText(this);
        search.setHint("모델 이름 또는 ID 검색");
        search.setHintTextColor(UiKit.DIM);
        search.setTextColor(UiKit.TEXT);
        search.setTypeface(UiKit.regularTypeface());
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setBackground(UiKit.roundedStroke(UiKit.SURFACE_2, UiKit.OUTLINE, 18f, 1.2f));
        search.setPadding(UiKit.dp(15), UiKit.dp(12), UiKit.dp(15), UiKit.dp(12));
        search.setIncludeFontPadding(false);
        LinearLayout.LayoutParams searchLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchLp.topMargin = UiKit.dp(16);
        sheet.addView(search, searchLp);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        final LinearLayout listCol = UiKit.column(this);
        scroll.addView(listCol, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(UiKit.dp(220), Math.min(UiKit.dp(460), (int) (screenHeight() * 0.52f))));
        scrollLp.topMargin = UiKit.dp(12);
        sheet.addView(scroll, scrollLp);

        final Runnable populate = new Runnable() {
            @Override public void run() {
                listCol.removeAllViews();
                String q = search.getText() == null ? "" : search.getText().toString().trim().toLowerCase(Locale.ROOT);
                int shown = 0;
                for (final ModelInfo m : source) {
                    String haystack = (m.name + " " + m.id).toLowerCase(Locale.ROOT);
                    if (!q.isEmpty() && !haystack.contains(q)) continue;
                    boolean selected = current != null && m.id.equals(current.id);
                    LinearLayout row = UiKit.row(thisHolder());
                    row.setBackground(UiKit.ripple(selected ? softAccent : UiKit.SURFACE_2, 18f, selected ? accent : UiKit.OUTLINE, selected ? 1.4f : 1f, 0x226C4CE6));
                    row.setPadding(UiKit.dp(15), UiKit.dp(12), UiKit.dp(15), UiKit.dp(12));
                    if (selected) row.setElevation(UiKit.dpF(1.5f));
                    LinearLayout col = UiKit.column(thisHolder());
                    TextView name = UiKit.bold(thisHolder(), m.name, 15, UiKit.TEXT);
                    name.setSingleLine(true);
                    name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    col.addView(name);
                    String meta = m.compactMeta();
                    TextView idView = UiKit.text(thisHolder(), m.id + (meta.isEmpty() ? "" : " · " + meta), 11.5f, selected ? accent : UiKit.MUTED);
                    idView.setSingleLine(true);
                    idView.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    LinearLayout.LayoutParams idLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    idLp.topMargin = UiKit.dp(4);
                    col.addView(idView, idLp);
                    row.addView(col, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    if (selected) {
                        TextView check = UiKit.bold(thisHolder(), "✓", 18, accent);
                        LinearLayout.LayoutParams checkLp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        checkLp.leftMargin = UiKit.dp(10);
                        row.addView(check, checkLp);
                    }
                    row.setClickable(true);
                    row.setFocusable(true);
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            selectModel(provider, m);
                            dialog.dismiss();
                            updateModelChip();
                        }
                    });
                    LinearLayout.LayoutParams rowLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rowLp.bottomMargin = UiKit.dp(8);
                    listCol.addView(row, rowLp);
                    shown++;
                }
                if (shown == 0) {
                    TextView none = UiKit.text(thisHolder(), "검색 결과가 없습니다.", 13, UiKit.MUTED);
                    none.setGravity(Gravity.CENTER);
                    none.setPadding(0, UiKit.dp(34), 0, UiKit.dp(34));
                    listCol.addView(none);
                }
            }
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { populate.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        populate.run();
        showSheet(dialog, sheet);
    }

    /** Context bridge for anonymous inner classes inside static-looking UI builders. */
    private Context thisHolder() {
        return this;
    }

    // ---------------------------------------------------------------------
    // Bottom-sheet and browser helpers
    // ---------------------------------------------------------------------

    private Dialog newSheet() {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.36f);
        }
        return d;
    }

    private void showSheet(Dialog dialog, View content) {
        dialog.setContentView(content);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            WindowManager.LayoutParams params = w.getAttributes();
            params.width = WindowManager.LayoutParams.MATCH_PARENT;
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity = Gravity.BOTTOM;
            params.dimAmount = 0.36f;
            params.flags |= WindowManager.LayoutParams.FLAG_DIM_BEHIND;
            w.setAttributes(params);
        }
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
        if (w != null) w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
    }

    private View grabber() {
        View v = new View(this);
        v.setBackground(UiKit.rounded(UiKit.OUTLINE_STRONG, 3f));
        LinearLayout.LayoutParams p = UiKit.lp(UiKit.dp(40), UiKit.dp(4));
        p.gravity = Gravity.CENTER_HORIZONTAL;
        p.bottomMargin = UiKit.dp(14);
        v.setLayoutParams(p);
        return v;
    }

    private void openBrowser(String url, TextView status) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            if (status != null) {
                status.setTextColor(UiKit.ERROR);
                status.setText("브라우저를 열지 못했습니다. 기본 브라우저를 설치한 뒤 다시 시도하세요.");
            }
        } catch (Exception e) {
            if (status != null) {
                status.setTextColor(UiKit.ERROR);
                status.setText("브라우저를 열지 못했습니다: " + shorten(e.getMessage(), 120));
            }
        }
    }

    private void showErrorSheet(String title, String message, int accent, final Runnable retry) {
        final Dialog dialog = newSheet();
        authDialog = dialog;
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f));
        sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(22));
        sheet.addView(grabber());
        TextView t = UiKit.bold(this, title, 21, UiKit.TEXT);
        sheet.addView(t);
        TextView body = UiKit.text(this, message, 13.5f, UiKit.MUTED);
        body.setTextIsSelectable(true);
        body.setLineSpacing(UiKit.dpF(4), 1.0f);
        LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = UiKit.dp(12);
        sheet.addView(body, blp);
        LinearLayout buttons = UiKit.row(this);
        LinearLayout.LayoutParams rowLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = UiKit.dp(20);
        TextView retryButton = UiKit.primaryButton(this, "다시 시도", accent);
        retryButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dialog.dismiss();
                if (authDialog == dialog) authDialog = null;
                retry.run();
            }
        });
        buttons.addView(retryButton, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = UiKit.outlineButton(this, "닫기", UiKit.TEXT, UiKit.OUTLINE);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        LinearLayout.LayoutParams closeLp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.leftMargin = UiKit.dp(10);
        buttons.addView(close, closeLp);
        sheet.addView(buttons, rowLp);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) {
                if (authDialog == dialog) authDialog = null;
            }
        });
        showSheet(dialog, sheet);
    }

    // ---------------------------------------------------------------------
    // OpenRouter: OAuth PKCE or normal API key
    // ---------------------------------------------------------------------

    private void startLoginFor(String provider) {
        if (P_OPENCODE.equals(provider)) startOpenCodeLogin();
        else if (P_OPENROUTER.equals(provider)) showRouterConnectSheet();
        else if (P_DYNAMIC.equals(provider)) showProviderDirectory();
        else startCoralLogin();
    }

    private void showRouterConnectSheet() {
        if (isSignedIn(P_OPENROUTER)) { showAccountsDialog(); return; }
        final Dialog d = newSheet();
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f));
        sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(22));
        sheet.addView(grabber());
        TextView eye = UiKit.bold(this, "OPENROUTER · OAUTH PKCE OR API KEY", 10f, UiKit.PRIMARY_INK);
        sheet.addView(eye);
        TextView title = UiKit.bold(this, "OpenRouter 연결", 22, UiKit.TEXT);
        LinearLayout.LayoutParams tlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = UiKit.dp(8);
        sheet.addView(title, tlp);
        TextView desc = UiKit.text(this, "공식 OAuth PKCE로 브라우저에서 연결하거나, OpenRouter에서 발급한 API 키를 직접 입력할 수 있습니다. 어느 쪽이든 자격 증명은 Android Keystore로 암호화되어 이 기기에만 저장됩니다.", 13.2f, UiKit.MUTED);
        desc.setLineSpacing(UiKit.dpF(4), 1.0f);
        LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = UiKit.dp(10);
        sheet.addView(desc, dlp);
        TextView oauth = UiKit.primaryButton(this, "OAuth로 로그인 (권장)", UiKit.PRIMARY);
        oauth.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); startRouterOAuth(); } });
        LinearLayout.LayoutParams olp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.topMargin = UiKit.dp(18);
        sheet.addView(oauth, olp);
        TextView key = UiKit.outlineButton(this, "API 키 직접 입력", UiKit.PRIMARY_INK, UiKit.OUTLINE);
        key.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); showRouterApiKeyDialog(); } });
        LinearLayout.LayoutParams klp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        klp.topMargin = UiKit.dp(9);
        sheet.addView(key, klp);
        TextView cancel = UiKit.text(this, "취소", 12.5f, UiKit.MUTED);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, UiKit.dp(15), 0, UiKit.dp(5));
        cancel.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); } });
        sheet.addView(cancel, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        showSheet(d, sheet);
    }

    private void startRouterOAuth() {
        final OpenRouterApi.Pending pending;
        try { pending = OpenRouterApi.startOAuth(); }
        catch (Throwable t) { showErrorSheet("OpenRouter 연결 실패", friendlyError(t), UiKit.PRIMARY, new Runnable() { @Override public void run() { startRouterOAuth(); } }); return; }
        activeRouterAuth = pending;
        final Dialog dialog = newSheet();
        authDialog = dialog;
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f));
        sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(20));
        sheet.addView(grabber());
        sheet.addView(UiKit.bold(this, "OPENROUTER · OAUTH PKCE", 10f, UiKit.PRIMARY_INK));
        TextView title = UiKit.bold(this, "브라우저에서 승인", 22, UiKit.TEXT);
        LinearLayout.LayoutParams tlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = UiKit.dp(8);
        sheet.addView(title, tlp);
        TextView desc = UiKit.text(this, "열린 OpenRouter 페이지에서 로그인 후 승인하면 브라우저가 이 기기의 일회용 콜백으로 돌아옵니다. 코드는 SHA-256 PKCE로 보호되며 앱이 받은 키는 이 기기에만 암호화 저장됩니다.", 13.2f, UiKit.MUTED);
        desc.setLineSpacing(UiKit.dpF(4), 1.0f);
        LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = UiKit.dp(10);
        sheet.addView(desc, dlp);
        final TextView status = UiKit.text(this, "브라우저 승인을 기다리는 중…", 12.3f, UiKit.MUTED);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = UiKit.dp(16);
        sheet.addView(status, slp);
        LinearLayout buttons = UiKit.row(this);
        TextView open = UiKit.primaryButton(this, "브라우저 열기", UiKit.PRIMARY);
        open.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (activeRouterAuth == pending) openBrowser(pending.url, status); } });
        buttons.addView(open, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cancel = UiKit.outlineButton(this, "취소", UiKit.TEXT, UiKit.OUTLINE);
        cancel.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { dialog.dismiss(); } });
        LinearLayout.LayoutParams clp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = UiKit.dp(10);
        buttons.addView(cancel, clp);
        LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = UiKit.dp(16);
        sheet.addView(buttons, blp);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() { @Override public void onDismiss(DialogInterface di) {
            if (activeRouterAuth == pending) { OpenRouterApi.cancel(pending); activeRouterAuth = null; }
            if (authDialog == dialog) authDialog = null;
        }});
        showSheet(dialog, sheet);
        openBrowser(pending.url, status);
        OpenRouterApi.listen(pending, new OpenRouterApi.Listener() {
            @Override public void onCode(final String code) { app.main.post(new Runnable() { @Override public void run() { completeRouterOAuth(pending, code, dialog, status); } }); }
            @Override public void onError(final String message) { app.main.post(new Runnable() { @Override public void run() { if (activeRouterAuth == pending && !routerAuthBusy && dialog.isShowing()) { status.setTextColor(UiKit.ERROR); status.setText("⚠ " + message); } } }); }
        });
    }

    private void completeRouterOAuth(final OpenRouterApi.Pending pending, final String code, final Dialog dialog, final TextView status) {
        if (routerAuthBusy || activeRouterAuth != pending) return;
        routerAuthBusy = true;
        status.setTextColor(UiKit.MUTED); status.setText("PKCE 코드를 교환하고 키를 확인하는 중…");
        app.io.execute(new Runnable() { @Override public void run() {
            String key = null; Throwable failure = null;
            try { key = OpenRouterApi.exchangeCode(code, pending.verifier); OpenRouterApi.verifyKey(key); } catch (Throwable t) { failure = t; }
            final String finalKey = key; final Throwable err = failure;
            app.main.post(new Runnable() { @Override public void run() {
                routerAuthBusy = false;
                if (activeRouterAuth != pending) return;
                if (finalKey == null) { status.setTextColor(UiKit.ERROR); status.setText("⚠ " + friendlyAuthError(err)); return; }
                try { app.accounts.saveRouter(new AppModels.RouterSession(finalKey, "oauth", System.currentTimeMillis())); }
                catch (Throwable t) { status.setTextColor(UiKit.ERROR); status.setText("⚠ " + friendlyAuthError(t)); return; }
                activeRouterAuth = null; OpenRouterApi.cancel(pending);
                if (authDialog == dialog) authDialog = null;
                if (dialog.isShowing()) dialog.dismiss();
                onRouterConnected();
            }});
        }});
    }

    private void showRouterApiKeyDialog() {
        final Dialog d = newSheet();
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f));
        sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(20));
        sheet.addView(grabber());
        sheet.addView(UiKit.bold(this, "OpenRouter API 키", 21, UiKit.TEXT));
        TextView desc = UiKit.text(this, "openrouter.ai/settings/keys에서 만든 키를 입력하세요. 키는 Keystore로 암호화되어 기기에만 저장되며, OAuth 연결과 별도로 API 키 방식 계정으로 관리됩니다.", 13, UiKit.MUTED);
        LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = UiKit.dp(10);
        sheet.addView(desc, dlp);
        final EditText edit = new EditText(this);
        edit.setHint("sk-or-v1-…"); edit.setTextColor(UiKit.TEXT); edit.setHintTextColor(UiKit.DIM);
        edit.setTypeface(UiKit.regularTypeface()); edit.setSingleLine(true);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        edit.setBackground(UiKit.roundedStroke(UiKit.SURFACE_2, UiKit.OUTLINE, 18f, 1.2f));
        edit.setPadding(UiKit.dp(15), UiKit.dp(13), UiKit.dp(15), UiKit.dp(13));
        LinearLayout.LayoutParams elp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = UiKit.dp(14);
        sheet.addView(edit, elp);
        final TextView status = UiKit.text(this, "입력한 키는 이 기기 밖으로 암호화되어 저장되지 않습니다.", 11.5f, UiKit.MUTED);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = UiKit.dp(12);
        sheet.addView(status, slp);
        LinearLayout buttons = UiKit.row(this);
        TextView ok = UiKit.primaryButton(this, "키 확인 후 연결", UiKit.PRIMARY);
        ok.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            final String key = edit.getText() == null ? "" : edit.getText().toString().trim();
            if (key.isEmpty()) { toast("OpenRouter API 키를 입력하세요."); return; }
            status.setTextColor(UiKit.MUTED); status.setText("OpenRouter에서 키를 확인하는 중…");
            app.io.execute(new Runnable() { @Override public void run() {
                Throwable err = null; try { OpenRouterApi.verifyKey(key); } catch (Throwable t) { err = t; }
                final Throwable failure = err;
                app.main.post(new Runnable() { @Override public void run() {
                    if (failure != null) { status.setTextColor(UiKit.ERROR); status.setText("⚠ 키를 확인하지 못했습니다: " + friendlyAuthError(failure)); return; }
                    try { app.accounts.saveRouter(new AppModels.RouterSession(key, "api_key", System.currentTimeMillis())); }
                    catch (Throwable t) { status.setTextColor(UiKit.ERROR); status.setText("⚠ " + friendlyAuthError(t)); return; }
                    if (d.isShowing()) d.dismiss(); onRouterConnected();
                }});
            }});
        }});
        buttons.addView(ok, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cancel = UiKit.outlineButton(this, "취소", UiKit.TEXT, UiKit.OUTLINE);
        cancel.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); } });
        LinearLayout.LayoutParams clp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = UiKit.dp(10);
        buttons.addView(cancel, clp);
        LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = UiKit.dp(16);
        sheet.addView(buttons, blp);
        showSheet(d, sheet);
    }

    private void onRouterConnected() {
        routerGeneration++; routerLoading = false; routerModels.clear();
        switchProvider(P_OPENROUTER);
        resolveSelection(P_OPENROUTER);
        updateTabs(); updateModelChip(); updateEffortChip(); updateComposer(); renderConversation();
        toast("OpenRouter 연결 완료"); refreshRouterModels(false);
    }

    // ---------------------------------------------------------------------
    // CoralBricks browser-sealed login
    // ---------------------------------------------------------------------

    private void startCoralLogin() {
        if (app.hasCoral()) {
            showAccountsDialog();
            return;
        }
        if (activeHandoff != null) activeHandoff.close();
        activeHandoff = null;
        final CoralAuth.Handoff handoff;
        try {
            handoff = CoralAuth.create("ForOauth Android");
        } catch (Throwable t) {
            showErrorSheet("CoralBricks 연결 실패", "기기 승인 키를 만들지 못했습니다.\n" + friendlyError(t), UiKit.CORAL, new Runnable() {
                @Override public void run() { startCoralLogin(); }
            });
            return;
        }
        activeHandoff = handoff;
        coralCompleting = false;
        final Dialog dialog = newSheet();
        authDialog = dialog;
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f));
        sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(20));
        sheet.addView(grabber());

        TextView eyebrow = UiKit.bold(this, "CORALBRICKS · BROWSER APPROVAL", 10f, UiKit.CORAL);
        eyebrow.setLetterSpacing(0.1f);
        sheet.addView(eyebrow);
        TextView title = UiKit.bold(this, "브라우저에서 연결 승인", 22, UiKit.TEXT);
        LinearLayout.LayoutParams tlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = UiKit.dp(8);
        sheet.addView(title, tlp);
        TextView desc = UiKit.text(this, "열린 브라우저에서 CoralBricks에 로그인한 뒤, 페이지에 표시된 확인 코드가 아래와 같은지 확인하고 'Connect terminal'을 누르세요. 새 기기 전용 키가 이 휴대폰으로만 봉인되어 전달됩니다.", 13.3f, UiKit.MUTED);
        desc.setLineSpacing(UiKit.dpF(4), 1.0f);
        LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = UiKit.dp(10);
        sheet.addView(desc, dlp);

        TextView codeLabel = UiKit.medium(this, "확인 코드", 11, UiKit.MUTED);
        LinearLayout.LayoutParams clp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = UiKit.dp(18);
        sheet.addView(codeLabel, clp);
        final TextView codeView = UiKit.mono(this, handoff.checkCode, 32, UiKit.CORAL);
        codeView.setGravity(Gravity.CENTER);
        codeView.setLetterSpacing(0.12f);
        codeView.setPadding(UiKit.dp(16), UiKit.dp(18), UiKit.dp(16), UiKit.dp(18));
        codeView.setBackground(UiKit.roundedStroke(UiKit.CORAL_SOFT, UiKit.blend(UiKit.CORAL_START, Color.WHITE, 0.35f), 20f, 1.3f));
        LinearLayout.LayoutParams codeLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        codeLp.topMargin = UiKit.dp(8);
        sheet.addView(codeView, codeLp);

        final TextView status = UiKit.text(this, "브라우저 승인을 기다리는 중…", 12.3f, UiKit.MUTED);
        status.setGravity(Gravity.CENTER);
        status.setLineSpacing(UiKit.dpF(3), 1.0f);
        LinearLayout.LayoutParams slp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = UiKit.dp(14);
        sheet.addView(status, slp);

        LinearLayout buttons = UiKit.row(this);
        final TextView openButton = UiKit.primaryButton(this, "브라우저 열기", UiKit.CORAL);
        openButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (activeHandoff == handoff) openBrowser(handoff.loginUrl, status);
            }
        });
        buttons.addView(openButton, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cancel = UiKit.outlineButton(this, "취소", UiKit.TEXT, UiKit.OUTLINE);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        LinearLayout.LayoutParams cancelLp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cancelLp.leftMargin = UiKit.dp(10);
        buttons.addView(cancel, cancelLp);
        LinearLayout.LayoutParams buttonsLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonsLp.topMargin = UiKit.dp(16);
        sheet.addView(buttons, buttonsLp);

        TextView manual = UiKit.medium(this, "브라우저가 자동으로 돌아오지 않으면 코드 직접 입력 ›", 12, UiKit.CORAL);
        manual.setGravity(Gravity.CENTER);
        manual.setPadding(UiKit.dp(4), UiKit.dp(12), UiKit.dp(4), UiKit.dp(6));
        manual.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { promptManualCoralBricks(handoff, dialog, status); }
        });
        LinearLayout.LayoutParams mlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = UiKit.dp(6);
        sheet.addView(manual, mlp);

        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) {
                if (activeHandoff == handoff) {
                    handoff.close();
                    activeHandoff = null;
                }
                if (authDialog == dialog) authDialog = null;
            }
        });
        showSheet(dialog, sheet);
        openBrowser(handoff.loginUrl, status);

        CoralAuth.listen(handoff, new CoralAuth.Listener() {
            @Override public void onCode(final String sealedCode) {
                app.main.post(new Runnable() {
                    @Override public void run() {
                        if (activeHandoff != handoff || !dialog.isShowing()) return;
                        completeCoralLogin(handoff, sealedCode, dialog, status);
                    }
                });
            }

            @Override public void onError(final String message) {
                app.main.post(new Runnable() {
                    @Override public void run() {
                        if (activeHandoff != handoff || !dialog.isShowing() || coralCompleting) return;
                        status.setTextColor(UiKit.ERROR);
                        status.setText("⚠ " + message);
                    }
                });
            }
        });
    }

    private void promptManualCoralBricks(final CoralAuth.Handoff handoff, final Dialog authSheet, final TextView status) {
        if (activeHandoff != handoff) return;
        final Dialog dialog = newSheet();
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f));
        sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(20));
        sheet.addView(grabber());
        sheet.addView(UiKit.bold(this, "발급 코드 붙여넣기", 21, UiKit.TEXT));
        TextView desc = UiKit.text(this, "CoralBricks 페이지에 표시된 긴 코드를 그대로 붙여넣으세요. 코드는 이 휴대폰의 일회용 개인 키로만 해독됩니다.", 13, UiKit.MUTED);
        LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = UiKit.dp(10);
        sheet.addView(desc, dlp);
        final EditText edit = new EditText(this);
        edit.setHint("브라우저에 표시된 코드");
        edit.setHintTextColor(UiKit.DIM);
        edit.setTextColor(UiKit.TEXT);
        edit.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
        edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        edit.setBackground(UiKit.roundedStroke(UiKit.SURFACE_2, UiKit.OUTLINE, 18f, 1.2f));
        edit.setPadding(UiKit.dp(15), UiKit.dp(13), UiKit.dp(15), UiKit.dp(13));
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        edit.setMinLines(3);
        edit.setGravity(Gravity.TOP | Gravity.START);
        LinearLayout.LayoutParams elp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = UiKit.dp(14);
        sheet.addView(edit, elp);
        LinearLayout buttons = UiKit.row(this);
        TextView confirm = UiKit.primaryButton(this, "해독하기", UiKit.CORAL);
        confirm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String code = edit.getText() == null ? "" : edit.getText().toString().trim();
                if (code.isEmpty()) {
                    toast("발급 코드를 붙여넣어 주세요.");
                    return;
                }
                dialog.dismiss();
                if (authSheet.isShowing()) completeCoralLogin(handoff, code, authSheet, status);
            }
        });
        buttons.addView(confirm, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cancel = UiKit.outlineButton(this, "취소", UiKit.TEXT, UiKit.OUTLINE);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        LinearLayout.LayoutParams clp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = UiKit.dp(10);
        buttons.addView(cancel, clp);
        LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = UiKit.dp(16);
        sheet.addView(buttons, blp);
        showSheet(dialog, sheet);
    }

    private void completeCoralLogin(final CoralAuth.Handoff handoff, final String sealedCode,
                                    final Dialog dialog, final TextView status) {
        if (coralCompleting || activeHandoff != handoff) return;
        coralCompleting = true;
        status.setTextColor(UiKit.MUTED);
        status.setText("발급된 키를 해독하고 이 기기에서 확인하는 중…");
        app.io.execute(new Runnable() {
            @Override public void run() {
                String key = null;
                List<ModelInfo> models = null;
                Throwable failure = null;
                try {
                    key = CoralAuth.openSealed(handoff, sealedCode);
                    models = verifyCoralKey(key);
                } catch (Throwable t) {
                    failure = t;
                }
                final String finalKey = key;
                final List<ModelInfo> finalModels = models;
                final Throwable finalFailure = failure;
                app.main.post(new Runnable() {
                    @Override public void run() {
                        coralCompleting = false;
                        if (activeHandoff != handoff) return;
                        if (finalKey == null) {
                            status.setTextColor(UiKit.ERROR);
                            status.setText("⚠ " + friendlyAuthError(finalFailure));
                            return;
                        }
                        try {
                            app.accounts.saveCoral(new CoralSession(finalKey, System.currentTimeMillis()));
                        } catch (Throwable saveError) {
                            status.setTextColor(UiKit.ERROR);
                            status.setText("⚠ " + friendlyAuthError(saveError));
                            return;
                        }
                        activeHandoff = null;
                        handoff.close();
                        coralGeneration++;
                        coralLoading = false;
                        coralModels.clear();
                        if (finalModels != null) coralModels.addAll(finalModels);
                        prefs.edit().putString("models_coral", ModelCache.encode(coralModels)).apply();
                        switchProvider(P_CORAL);
                        resolveSelection(P_CORAL);
                        if (authDialog == dialog) authDialog = null;
                        if (dialog.isShowing()) dialog.dismiss();
                        updateTabs();
                        updateModelChip();
                        updateComposer();
                        renderConversation();
                        toast("CoralBricks 연결 완료");
                        // A newly minted key can briefly return an empty catalog while it propagates.
                        refreshModels(P_CORAL, false);
                    }
                });
            }
        });
    }

    private List<ModelInfo> verifyCoralKey(String key) throws Exception {
        long until = System.currentTimeMillis() + 60000L;
        while (true) {
            try {
                List<ModelInfo> models = CoralApi.fetchModels(key);
                if (!models.isEmpty()) return models;
                if (System.currentTimeMillis() >= until) return models;
            } catch (ApiException e) {
                if (!(e.status == 401 || e.status == 403) || System.currentTimeMillis() >= until) throw e;
            }
            try {
                Thread.sleep(3000L);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw interrupted;
            }
        }
    }

    private String friendlyAuthError(Throwable t) {
        if (t instanceof IllegalArgumentException) {
            String msg = t.getMessage();
            return msg == null || msg.trim().isEmpty() ? "코드를 해독하지 못했습니다. 다시 시도하세요." : msg;
        }
        if (t instanceof ApiException) {
            ApiException e = (ApiException) t;
            String msg = e.getMessage() == null ? "" : e.getMessage().trim();
            if (e.status == 401 || e.status == 403) {
                return "발급된 키가 아직 활성화되지 않았거나 거부되었습니다" + (msg.isEmpty() ? "." : ": " + shorten(msg, 260));
            }
            return "연결 확인에 실패했습니다: " + shorten(msg.isEmpty() ? "HTTP " + e.status : msg, 320);
        }
        if (t instanceof UnknownHostException || t instanceof ConnectException || t instanceof SocketTimeoutException || t instanceof SSLException || t instanceof IOException) {
            return friendlyError(t);
        }
        String msg = t.getMessage();
        return "연결하지 못했습니다" + (msg == null || msg.trim().isEmpty() ? "." : ": " + shorten(msg, 220));
    }

    // ---------------------------------------------------------------------
    // OpenCode GO OAuth device authorization
    // ---------------------------------------------------------------------

    private void startOpenCodeLogin() {
        if (app.hasOpenCode()) {
            showAccountsDialog();
            return;
        }
        if (activeOcLogin != null) {
            activeOcLogin.cancelled = true;
            if (activeOcLogin.dialog != null && activeOcLogin.dialog.isShowing()) activeOcLogin.dialog.dismiss();
            activeOcLogin = null;
        }
        final int generation = ++ocLoginGeneration;
        if (authDialog != null && authDialog.isShowing()) authDialog.dismiss();
        authDialog = null;

        final Dialog loading = newSheet();
        authDialog = loading;
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f));
        sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(22));
        sheet.addView(grabber());
        TextView title = UiKit.bold(this, "OpenCode GO 연결", 21, UiKit.TEXT);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        sheet.addView(title, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ProgressBar spinner = new ProgressBar(this);
        spinner.setIndeterminate(true);
        spinner.setIndeterminateTintList(ColorStateList.valueOf(UiKit.TEAL));
        LinearLayout.LayoutParams sp = UiKit.lp(UiKit.dp(34), UiKit.dp(34));
        sp.gravity = Gravity.CENTER_HORIZONTAL;
        sp.topMargin = UiKit.dp(18);
        sheet.addView(spinner, sp);
        TextView status = UiKit.text(this, "OAuth 클라이언트를 등록하고 기기 코드를 요청하는 중…", 13, UiKit.MUTED);
        status.setGravity(Gravity.CENTER);
        status.setLineSpacing(UiKit.dpF(3.5f), 1.0f);
        LinearLayout.LayoutParams slp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = UiKit.dp(14);
        sheet.addView(status, slp);
        LinearLayout buttons = UiKit.row(this);
        TextView cancel = UiKit.outlineButton(this, "취소", UiKit.TEXT, UiKit.OUTLINE);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (generation == ocLoginGeneration) ocLoginGeneration++;
                loading.dismiss();
                if (authDialog == loading) authDialog = null;
            }
        });
        LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = UiKit.dp(18);
        buttons.addView(cancel, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        sheet.addView(buttons, blp);
        loading.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) {
                if (authDialog == loading) authDialog = null;
            }
        });
        showSheet(loading, sheet);

        app.io.execute(new Runnable() {
            @Override public void run() {
                String clientId = null;
                OpenCodeApi.DeviceStart device = null;
                Throwable failure = null;
                try {
                    clientId = OpenCodeApi.register().clientId;
                    device = OpenCodeApi.startDevice(clientId);
                } catch (Throwable t) {
                    failure = t;
                }
                final String finalClientId = clientId;
                final OpenCodeApi.DeviceStart finalDevice = device;
                final Throwable finalFailure = failure;
                app.main.post(new Runnable() {
                    @Override public void run() {
                        if (generation != ocLoginGeneration) return;
                        if (loading.isShowing()) loading.dismiss();
                        if (authDialog == loading) authDialog = null;
                        if (finalClientId == null || finalDevice == null) {
                            showErrorSheet("OpenCode GO 연결 실패", friendlyError(finalFailure), UiKit.TEAL, new Runnable() {
                                @Override public void run() { startOpenCodeLogin(); }
                            });
                        } else {
                            showOpenCodeDeviceDialog(finalClientId, finalDevice, generation);
                        }
                    }
                });
            }
        });
    }

    private void showOpenCodeDeviceDialog(final String clientId, final OpenCodeApi.DeviceStart device, final int generation) {
        if (generation != ocLoginGeneration) return;
        final OpenCodeLogin login = new OpenCodeLogin(clientId, device);
        activeOcLogin = login;
        final Dialog dialog = newSheet();
        login.dialog = dialog;
        authDialog = dialog;

        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f));
        sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(20));
        sheet.addView(grabber());
        TextView eyebrow = UiKit.bold(this, "OPENCODE GO · OAUTH DEVICE FLOW", 10f, UiKit.TEAL);
        eyebrow.setLetterSpacing(0.1f);
        sheet.addView(eyebrow);
        TextView title = UiKit.bold(this, "기기 코드로 로그인", 22, UiKit.TEXT);
        LinearLayout.LayoutParams tlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = UiKit.dp(8);
        sheet.addView(title, tlp);
        TextView desc = UiKit.text(this, "열린 OpenCode Console 페이지에서 아래 코드가 같은지 확인한 뒤 승인하세요. 승인이 끝나면 이 창이 자동으로 닫히고, 토큰은 이 기기에서만 갱신됩니다.", 13.3f, UiKit.MUTED);
        desc.setLineSpacing(UiKit.dpF(4), 1.0f);
        LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = UiKit.dp(10);
        sheet.addView(desc, dlp);

        TextView codeLabel = UiKit.medium(this, "기기 코드", 11, UiKit.MUTED);
        LinearLayout.LayoutParams clp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = UiKit.dp(18);
        sheet.addView(codeLabel, clp);
        TextView codeView = UiKit.mono(this, device.userCode, 32, UiKit.TEAL);
        login.codeView = codeView;
        codeView.setGravity(Gravity.CENTER);
        codeView.setLetterSpacing(0.08f);
        codeView.setPadding(UiKit.dp(16), UiKit.dp(18), UiKit.dp(16), UiKit.dp(18));
        codeView.setBackground(UiKit.roundedStroke(UiKit.TEAL_SOFT, UiKit.blend(UiKit.MINT_START, Color.WHITE, 0.3f), 20f, 1.3f));
        LinearLayout.LayoutParams codeLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        codeLp.topMargin = UiKit.dp(8);
        sheet.addView(codeView, codeLp);

        final TextView status = UiKit.text(this, "브라우저에서 승인을 기다리는 중…", 12.3f, UiKit.MUTED);
        login.status = status;
        status.setGravity(Gravity.CENTER);
        status.setLineSpacing(UiKit.dpF(3), 1.0f);
        LinearLayout.LayoutParams slp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = UiKit.dp(14);
        sheet.addView(status, slp);

        LinearLayout buttons = UiKit.row(this);
        TextView openButton = UiKit.primaryButton(this, "브라우저에서 승인", UiKit.TEAL);
        login.openButton = openButton;
        openButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!login.cancelled && !login.failed) openBrowser(device.activationUrl, login.status);
            }
        });
        buttons.addView(openButton, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cancel = UiKit.outlineButton(this, "취소", UiKit.TEXT, UiKit.OUTLINE);
        login.cancelButton = cancel;
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { cancelOpenCodeLogin(login); }
        });
        LinearLayout.LayoutParams cancelLp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cancelLp.leftMargin = UiKit.dp(10);
        buttons.addView(cancel, cancelLp);
        LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = UiKit.dp(16);
        sheet.addView(buttons, blp);

        dialog.setOnCancelListener(new DialogInterface.OnCancelListener() {
            @Override public void onCancel(DialogInterface d) { cancelOpenCodeLogin(login); }
        });
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) {
                if (authDialog == dialog) authDialog = null;
                if (!login.completed && !login.cancelled) {
                    login.cancelled = true;
                    if (generation == ocLoginGeneration) ocLoginGeneration++;
                }
            }
        });
        showSheet(dialog, sheet);
        openBrowser(device.activationUrl, status);
        startOpenCodePolling(login, generation);
    }

    private void startOpenCodePolling(final OpenCodeLogin login, final int generation) {
        app.io.execute(new Runnable() {
            @Override public void run() {
                long intervalMs = login.device.intervalMs;
                while (!login.cancelled && !login.completed && generation == ocLoginGeneration && System.currentTimeMillis() < login.device.expiresAt) {
                    OpenCodeApi.PollResult result = null;
                    Throwable failure = null;
                    try {
                        result = OpenCodeApi.pollDevice(login.clientId, login.device.deviceCode);
                    } catch (Throwable t) {
                        failure = t;
                    }
                    if (login.cancelled || login.completed || generation != ocLoginGeneration) return;
                    if (result != null) {
                        if ("approved".equals(result.state) && result.tokens != null) {
                            final OpenCodeApi.Tokens tokens = result.tokens;
                            app.main.post(new Runnable() {
                                @Override public void run() { handleOpenCodeApproved(login, tokens, generation); }
                            });
                            return;
                        }
                        if ("pending".equals(result.state)) {
                            app.main.post(new Runnable() {
                                @Override public void run() {
                                    if (login.cancelled || login.completed || login.failed || generation != ocLoginGeneration || login.status == null) return;
                                    login.status.setTextColor(UiKit.MUTED);
                                    login.status.setText("브라우저에서 승인을 기다리는 중…");
                                }
                            });
                        } else {
                            final String message = result.error == null || result.error.isEmpty() ? "OpenCode 승인이 완료되지 않았습니다." : result.error;
                            app.main.post(new Runnable() {
                                @Override public void run() { failOpenCodeLogin(login, message, generation); }
                            });
                            return;
                        }
                        if (result.slowDown) intervalMs += 5000L;
                    } else if (failure != null) {
                        app.main.post(new Runnable() {
                            @Override public void run() {
                                if (login.cancelled || login.completed || generation != ocLoginGeneration || login.failed) return;
                                if (login.status != null) {
                                    login.status.setTextColor(UiKit.MUTED);
                                    login.status.setText("승인 대기 중 · 네트워크 재시도 중…");
                                }
                            }
                        });
                    }
                    long until = System.currentTimeMillis() + intervalMs;
                    while (System.currentTimeMillis() < until) {
                        if (login.cancelled || login.completed || generation != ocLoginGeneration) return;
                        try {
                            Thread.sleep(250L);
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                            return;
                        }
                    }
                }
                if (!login.cancelled && !login.completed && generation == ocLoginGeneration) {
                    app.main.post(new Runnable() {
                        @Override public void run() { failOpenCodeLogin(login, "승인 시간이 초과되었습니다. 다시 시도하세요.", generation); }
                    });
                }
            }
        });
    }

    private void handleOpenCodeApproved(final OpenCodeLogin login, final OpenCodeApi.Tokens tokens, final int generation) {
        if (login.cancelled || login.completed || generation != ocLoginGeneration) {
            revokeOrphan(login.clientId, tokens);
            return;
        }
        login.pendingTokens = tokens;
        if (tokens.orgId != null && !tokens.orgId.isEmpty()) {
            OpenCodeApi.Workspace ws = new OpenCodeApi.Workspace();
            ws.id = tokens.orgId;
            ws.name = tokens.orgId;
            completeOpenCodeLogin(login, tokens, ws, generation);
            return;
        }
        if (login.openButton != null) login.openButton.setEnabled(false);
        if (login.status != null) {
            login.status.setTextColor(UiKit.MUTED);
            login.status.setText("승인 완료 · 사용할 워크스페이스를 확인하는 중…");
        }
        app.io.execute(new Runnable() {
            @Override public void run() {
                List<OpenCodeApi.Workspace> workspaces = null;
                Throwable failure = null;
                try {
                    workspaces = OpenCodeApi.fetchWorkspaces(tokens.accessToken);
                } catch (Throwable t) {
                    failure = t;
                }
                final List<OpenCodeApi.Workspace> finalWorkspaces = workspaces;
                final Throwable finalFailure = failure;
                app.main.post(new Runnable() {
                    @Override public void run() {
                        if (login.cancelled || login.completed || generation != ocLoginGeneration) {
                            revokeOrphan(login.clientId, tokens);
                            return;
                        }
                        if (finalFailure != null || finalWorkspaces == null) {
                            failOpenCodeLogin(login, friendlyError(finalFailure), generation);
                        } else if (finalWorkspaces.isEmpty()) {
                            failOpenCodeLogin(login, "이 OpenCode 계정에는 사용할 수 있는 워크스페이스가 없습니다. 콘솔에서 먼저 워크스페이스를 만드세요.", generation);
                        } else if (finalWorkspaces.size() == 1) {
                            completeOpenCodeLogin(login, tokens, finalWorkspaces.get(0), generation);
                        } else {
                            promptWorkspaceSelection(login, tokens, finalWorkspaces, generation);
                        }
                    }
                });
            }
        });
    }

    private void promptWorkspaceSelection(final OpenCodeLogin login, final OpenCodeApi.Tokens tokens,
                                          final List<OpenCodeApi.Workspace> workspaces, final int generation) {
        if (login.cancelled || login.completed || generation != ocLoginGeneration) {
            revokeOrphan(login.clientId, tokens);
            return;
        }
        if (login.openButton != null) login.openButton.setEnabled(false);
        if (login.status != null) {
            login.status.setTextColor(UiKit.TEAL);
            login.status.setText("승인 완료 · 결제에 사용할 워크스페이스를 선택하세요.");
        }
        String[] names = new String[workspaces.size()];
        for (int i = 0; i < names.length; i++) names[i] = workspaces.get(i).name;
        new AlertDialog.Builder(this)
                .setTitle("결제 워크스페이스 선택")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (login.cancelled || login.completed || generation != ocLoginGeneration) return;
                        completeOpenCodeLogin(login, tokens, workspaces.get(which), generation);
                    }
                })
                .setNegativeButton("취소", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { cancelOpenCodeLogin(login); }
                })
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    @Override public void onCancel(DialogInterface d) { cancelOpenCodeLogin(login); }
                })
                .show();
    }

    private void completeOpenCodeLogin(final OpenCodeLogin login, final OpenCodeApi.Tokens tokens,
                                       final OpenCodeApi.Workspace workspace, final int generation) {
        if (login.cancelled || login.completed || generation != ocLoginGeneration) {
            revokeOrphan(login.clientId, tokens);
            return;
        }
        OpenCodeSession session = new OpenCodeSession();
        session.clientId = login.clientId;
        session.accessToken = tokens.accessToken;
        session.refreshToken = tokens.refreshToken;
        session.expiresAt = tokens.expiresAt;
        session.refreshAt = tokens.refreshAt;
        session.orgId = workspace.id;
        session.orgName = workspace.name == null || workspace.name.isEmpty() ? workspace.id : workspace.name;
        session.refreshedAt = System.currentTimeMillis();
        try {
            app.accounts.saveOpenCode(session);
        } catch (Throwable t) {
            failOpenCodeLogin(login, friendlyAuthError(t), generation);
            return;
        }
        login.completed = true;
        login.cancelled = true;
        login.pendingTokens = null;
        if (login.dialog != null && login.dialog.isShowing()) login.dialog.dismiss();
        if (activeOcLogin == login) activeOcLogin = null;
        if (authDialog == login.dialog) authDialog = null;
        ocLoginGeneration++;
        openGeneration++;
        openLoading = false;
        openModels.clear();
        openModels.addAll(OpenCodeApi.fallbackCatalog());
        prefs.edit().putString("models_opencode", ModelCache.encode(openModels)).apply();
        switchProvider(P_OPENCODE);
        resolveSelection(P_OPENCODE);
        updateTabs();
        updateModelChip();
        updateComposer();
        renderConversation();
        toast("OpenCode GO 연결 완료");
        refreshModels(P_OPENCODE, false);
    }

    private void cancelOpenCodeLogin(OpenCodeLogin login) {
        if (login.completed || login.cancelled) return;
        login.cancelled = true;
        OpenCodeApi.Tokens pending = login.pendingTokens;
        login.pendingTokens = null;
        if (pending != null) revokeOrphan(login.clientId, pending);
        if (login.dialog != null && login.dialog.isShowing()) login.dialog.dismiss();
        if (activeOcLogin == login) activeOcLogin = null;
        if (authDialog == login.dialog) authDialog = null;
        ocLoginGeneration++;
    }

    private void failOpenCodeLogin(final OpenCodeLogin login, String message, int generation) {
        if (login.cancelled || login.completed || generation != ocLoginGeneration || login.failed) return;
        login.failed = true;
        OpenCodeApi.Tokens pending = login.pendingTokens;
        login.pendingTokens = null;
        if (pending != null) revokeOrphan(login.clientId, pending);
        ocLoginGeneration++;
        if (login.status != null) {
            login.status.setTextColor(UiKit.ERROR);
            login.status.setText("⚠ " + message);
        }
        if (login.codeView != null) login.codeView.setAlpha(0.35f);
        if (login.openButton != null) {
            login.openButton.setText("다시 시도");
            login.openButton.setEnabled(true);
            login.openButton.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    cancelFailedOpenCodeLogin(login);
                    startOpenCodeLogin();
                }
            });
        }
        if (login.cancelButton != null) login.cancelButton.setText("닫기");
    }

    private void cancelFailedOpenCodeLogin(OpenCodeLogin login) {
        login.cancelled = true;
        if (login.dialog != null && login.dialog.isShowing()) login.dialog.dismiss();
        if (activeOcLogin == login) activeOcLogin = null;
        if (authDialog == login.dialog) authDialog = null;
        ocLoginGeneration++;
    }

    private void revokeOrphan(final String clientId, final OpenCodeApi.Tokens tokens) {
        if (tokens == null) return;
        app.io.execute(new Runnable() {
            @Override public void run() {
                try {
                    OpenCodeApi.revoke(clientId, tokens.accessToken, tokens.refreshToken);
                } catch (Throwable ignored) {}
            }
        });
    }

    // ---------------------------------------------------------------------
    // Accounts, plan/quota display, logout
    // ---------------------------------------------------------------------

    private void showProviderDirectory() {
        final Dialog dialog = newSheet();
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 32f));
        sheet.setPadding(UiKit.dp(20), UiKit.dp(12), UiKit.dp(20), UiKit.dp(18));
        sheet.addView(grabber());
        LinearLayout head = UiKit.row(this);
        LinearLayout hc = UiKit.column(this);
        hc.addView(UiKit.bold(this, "실시간 제공자 탐색", 20.5f, UiKit.TEXT));
        TextView hs = UiKit.text(this, "models.dev · 검색해서 원하는 제공자를 찾으세요", 12, UiKit.MUTED);
        LinearLayout.LayoutParams hslp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); hslp.topMargin = UiKit.dp(4);
        hc.addView(hs, hslp);
        head.addView(hc, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = UiKit.bold(this, "닫기", 12.5f, UiKit.PRIMARY_INK);
        close.setPadding(UiKit.dp(10), UiKit.dp(8), UiKit.dp(10), UiKit.dp(8));
        close.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { dialog.dismiss(); } });
        head.addView(close);
        LinearLayout.LayoutParams hlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); hlp.topMargin = UiKit.dp(4);
        sheet.addView(head, hlp);
        final EditText search = new EditText(this);
        search.setHint("제공자 이름 · ID · API 주소 검색 (예: groq, deepseek, cerebras)");
        search.setHintTextColor(UiKit.DIM); search.setTextColor(UiKit.TEXT); search.setTypeface(UiKit.regularTypeface()); search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        search.setSingleLine(true); search.setBackground(UiKit.roundedStroke(UiKit.SURFACE_2, UiKit.OUTLINE, 18f, 1.2f));
        search.setPadding(UiKit.dp(15), UiKit.dp(12), UiKit.dp(15), UiKit.dp(12));
        LinearLayout.LayoutParams slp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); slp.topMargin = UiKit.dp(14);
        sheet.addView(search, slp);
        final TextView status = UiKit.text(this, "models.dev에서 실시간 제공자 목록을 불러오는 중…", 12.5f, UiKit.MUTED);
        status.setGravity(Gravity.CENTER); status.setPadding(0, UiKit.dp(26), 0, UiKit.dp(26));
        sheet.addView(status, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final ScrollView scroll = new ScrollView(this); scroll.setVerticalScrollBarEnabled(false);
        final LinearLayout list = UiKit.column(this);
        scroll.addView(list, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(UiKit.dp(260), Math.min(UiKit.dp(520), (int) (screenHeight() * 0.56f))));
        scp.topMargin = UiKit.dp(10); sheet.addView(scroll, scp); scroll.setVisibility(View.GONE);
        showSheet(dialog, sheet);
        app.io.execute(new Runnable() { @Override public void run() {
            List<ProviderDirectoryApi.Provider> providers = null; Throwable err = null;
            try { providers = ProviderDirectoryApi.fetchDirectory(); } catch (Throwable t) { err = t; }
            final List<ProviderDirectoryApi.Provider> all = providers; final Throwable failure = err;
            app.main.post(new Runnable() { @Override public void run() {
                if (!dialog.isShowing()) return;
                if (failure != null || all == null) { status.setText("제공자 목록을 불러오지 못했습니다.\n" + shorten(friendlyError(failure), 180)); status.setTextColor(UiKit.ERROR); return; }
                status.setVisibility(View.GONE); scroll.setVisibility(View.VISIBLE);
                final Runnable render = new Runnable() { @Override public void run() {
                    list.removeAllViews();
                    String query = search.getText() == null ? "" : search.getText().toString();
                    List<ProviderDirectoryApi.Provider> found = ProviderDirectoryApi.search(all, query);
                    addPinnedProviderRows(list, query, all, dialog);
                    if (found.isEmpty() && !hasPinnedMatch(query)) { TextView none = UiKit.text(thisHolder(), "검색 결과가 없습니다.", 13, UiKit.MUTED); none.setGravity(Gravity.CENTER); none.setPadding(0, UiKit.dp(34), 0, UiKit.dp(34)); list.addView(none); return; }
                    int count = 0;
                    for (final ProviderDirectoryApi.Provider p : found) {
                        if ("huggingface".equals(p.id) || "poe".equals(p.id) || "openai".equals(p.id) || "nano-gpt".equals(p.id)) continue;
                        if (count++ >= 80) break;
                        LinearLayout row = UiKit.column(thisHolder());
                        row.setPadding(UiKit.dp(14), UiKit.dp(11), UiKit.dp(14), UiKit.dp(11));
                        row.setBackground(UiKit.ripple(UiKit.SURFACE_2, 16f, UiKit.OUTLINE, 1f, 0x226C4CE6));
                        LinearLayout top = UiKit.row(thisHolder());
                        top.addView(UiKit.bold(thisHolder(), p.name, 14.6f, UiKit.TEXT), UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                        TextView badge = UiKit.bold(thisHolder(), p.modelCount + " 모델", 10.5f, UiKit.PRIMARY_INK);
                        badge.setPadding(UiKit.dp(8), UiKit.dp(4), UiKit.dp(8), UiKit.dp(4)); badge.setBackground(UiKit.rounded(UiKit.LAVENDER, 11f)); top.addView(badge);
                        row.addView(top);
                        TextView meta = UiKit.text(thisHolder(), p.id + " · " + ("chat".equals(p.protocol()) ? "OpenAI-compatible" : "responses".equals(p.protocol()) ? "OpenAI Responses" : "Anthropic Messages") + "\n" + p.api, 11.2f, UiKit.MUTED);
                        LinearLayout.LayoutParams mlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); mlp.topMargin = UiKit.dp(5); row.addView(meta, mlp);
                        row.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { onDirectoryProviderClick(p, dialog); } });
                        LinearLayout.LayoutParams rlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); rlp.bottomMargin = UiKit.dp(8); list.addView(row, rlp);
                    }
                    if (found.size() > 80) { TextView more = UiKit.text(thisHolder(), "검색어를 입력하면 더 좁혀서 볼 수 있습니다. (" + found.size() + "개 중 상위 80개)", 11, UiKit.MUTED); more.setGravity(Gravity.CENTER); more.setPadding(0, UiKit.dp(8), 0, UiKit.dp(8)); list.addView(more); }
                }};
                search.addTextChangedListener(new TextWatcher() { @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {} @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); } @Override public void afterTextChanged(Editable s) {} });
                render.run();
            }});
        }});
    }

    private static boolean pinnedMatches(String name, String id, String q) {
        if (q == null || q.isEmpty()) return true;
        return name.toLowerCase(Locale.ROOT).contains(q) || id.toLowerCase(Locale.ROOT).contains(q);
    }

    private boolean hasPinnedMatch(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String[][] pins = {{"CoralBricks","coralbricks"},{"OpenCode GO","opencode"},{"OpenRouter","openrouter"},{"NanoGPT","nano-gpt nanogpt"},{"Hugging Face","huggingface"},{"Poe","poe"},{"OpenAI · ChatGPT","openai chatgpt"}};
        for (String[] pin : pins) if (pinnedMatches(pin[0], pin[1], q)) return true;
        return false;
    }

    private void addPinnedProviderRows(final LinearLayout list, String query, final List<ProviderDirectoryApi.Provider> all, final Dialog dialog) {
        final String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (pinnedMatches("CoralBricks", "coralbricks", q)) addPinnedRow(list, "CoralBricks", "브라우저 승인 기기 키 또는 API 키 · OAuth 공식 CLI 흐름", "OAuth · API 키", app.hasCoral(), new Runnable() { @Override public void run() {
            dialog.dismiss(); if (app.hasCoral()) switchProvider(P_CORAL); else showCoralConnectSheet();
        }});
        if (pinnedMatches("OpenCode GO", "opencodego opencode", q)) addPinnedRow(list, "OpenCode GO", "공식 기기 코드 OAuth · refresh 자동 갱신", "OAuth", app.hasOpenCode(), new Runnable() { @Override public void run() {
            dialog.dismiss(); if (app.hasOpenCode()) switchProvider(P_OPENCODE); else startOpenCodeLogin();
        }});
        if (pinnedMatches("OpenRouter", "openrouter", q)) addPinnedRow(list, "OpenRouter", "공식 OAuth PKCE 또는 OpenRouter API 키 · 300+ 모델", "OAuth · API 키", app.accounts.getRouter() != null, new Runnable() { @Override public void run() {
            dialog.dismiss(); if (app.accounts.getRouter() != null) switchProvider(P_OPENROUTER); else showRouterConnectSheet();
        }});
        if (pinnedMatches("NanoGPT", "nano-gpt nanogpt", q)) {
            final ProviderDirectoryApi.Provider np = findDirectoryProvider(all, "nano-gpt");
            final AppModels.DynamicProviderSession ns = app.accounts.getDynamicProvider("nano-gpt");
            if (np != null) addPinnedRow(list, "NanoGPT", "공식 NanoGPT 기기 OAuth · 구독/잔액 사용 · API 키 · 604개 모델", "OAuth · API 키", ns != null, new Runnable() { @Override public void run() {
                if (ns != null) { dialog.dismiss(); activateDynamic(ns); } else onDirectoryProviderClick(np, dialog);
            }});
        }
        final String[] ids = {"huggingface", "poe", "openai"};
        final String[] names = {"Hugging Face", "Poe", "OpenAI · ChatGPT"};
        final String[] subs = {"공식 디바이스 OAuth 또는 Hugging Face API 키 · 112개 모델", "공식 Sign in with Poe(PKCE) 또는 Poe API 키 · 139개 모델", "Sign in with ChatGPT 토큰 공유 또는 OpenAI API 키 · Responses API"};
        final String[] badges = {"OAuth · API 키", "OAuth · API 키", "OAuth · API 키"};
        for (int i = 0; i < ids.length; i++) {
            final ProviderDirectoryApi.Provider p = findDirectoryProvider(all, ids[i]);
            if (p == null || !pinnedMatches(names[i], ids[i] + (i == 2 ? " chatgpt" : ""), q)) continue;
            AppModels.DynamicProviderSession existing = app.accounts.getDynamicProvider(ids[i]);
            if (existing == null && i == 2) existing = app.accounts.getDynamicProvider("chatgpt-oauth");
            final AppModels.DynamicProviderSession connectedSession = existing;
            final boolean connected = existing != null;
            addPinnedRow(list, names[i], subs[i], badges[i], connected, new Runnable() { @Override public void run() {
                if (connectedSession != null) { dialog.dismiss(); activateDynamic(connectedSession); }
                else onDirectoryProviderClick(p, dialog);
            }});
        }
    }

    private ProviderDirectoryApi.Provider findDirectoryProvider(List<ProviderDirectoryApi.Provider> all, String id) {
        if (all == null) return null;
        for (ProviderDirectoryApi.Provider p : all) if (id.equals(p.id)) return p;
        return null;
    }

    private void addPinnedRow(final LinearLayout list, String name, String subtitle, String badgeText, boolean connected, final Runnable click) {
        LinearLayout row = UiKit.column(this);
        row.setPadding(UiKit.dp(14), UiKit.dp(11), UiKit.dp(14), UiKit.dp(11));
        row.setBackground(UiKit.ripple(connected ? UiKit.blend(UiKit.MINT_START, Color.WHITE, 0.74f) : UiKit.PAPER, 16f, UiKit.OUTLINE_STRONG, 1f, 0x226C4CE6));
        row.setElevation(UiKit.dpF(1f));
        LinearLayout top = UiKit.row(this);
        top.addView(UiKit.bold(this, name, 14.6f, UiKit.TEXT), UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView badge = UiKit.bold(this, badgeText, 10.2f, UiKit.PRIMARY_INK);
        badge.setPadding(UiKit.dp(8), UiKit.dp(4), UiKit.dp(8), UiKit.dp(4)); badge.setBackground(UiKit.rounded(UiKit.LAVENDER, 11f)); top.addView(badge);
        row.addView(top);
        TextView meta = UiKit.text(this, subtitle + "\n" + (connected ? "● 연결됨 · 탭하여 이 제공자로 대화" : "○ 탭하여 연결"), 11.2f, connected ? UiKit.PRIMARY_INK : UiKit.MUTED);
        LinearLayout.LayoutParams mlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); mlp.topMargin = UiKit.dp(5); row.addView(meta, mlp);
        row.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { click.run(); } });
        LinearLayout.LayoutParams rlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); rlp.bottomMargin = UiKit.dp(8); list.addView(row, rlp);
    }

    private void showCoralConnectSheet() {
        final Dialog dialog = newSheet();
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 32f));
        sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(22));
        sheet.addView(grabber());
        sheet.addView(UiKit.bold(this, "CORALBRICKS · 연결 방식", 10f, UiKit.CORAL));
        TextView title = UiKit.bold(this, "CoralBricks 연결", 22, UiKit.TEXT);
        LinearLayout.LayoutParams tlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); tlp.topMargin = UiKit.dp(8); sheet.addView(title, tlp);
        TextView desc = UiKit.text(this, "공식 브라우저 승인으로 기기 전용 키를 받거나, CoralBricks 콘솔에서 발급한 cb_…/ak_… API 키를 직접 입력하세요.", 13, UiKit.MUTED);
        LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); dlp.topMargin = UiKit.dp(10); dlp.bottomMargin = UiKit.dp(8); sheet.addView(desc, dlp);
        TextView oauth = UiKit.primaryButton(this, "브라우저 OAuth로 로그인", UiKit.CORAL);
        oauth.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { dialog.dismiss(); startCoralLogin(); } });
        LinearLayout.LayoutParams olp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); olp.topMargin = UiKit.dp(14); sheet.addView(oauth, olp);
        TextView key = UiKit.outlineButton(this, "CoralBricks API 키로 연결", UiKit.CORAL, UiKit.OUTLINE);
        key.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { dialog.dismiss(); showCoralApiKeyDialog(); } });
        LinearLayout.LayoutParams klp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); klp.topMargin = UiKit.dp(10); sheet.addView(key, klp);
        showSheet(dialog, sheet);
    }

    private void onDirectoryProviderClick(final ProviderDirectoryApi.Provider p, final Dialog directory) {
        AppModels.DynamicProviderSession existing = app.accounts.getDynamicProvider(p.id);
        if (existing == null && "openai".equals(p.id)) existing = app.accounts.getDynamicProvider("chatgpt-oauth");
        if (existing != null) { directory.dismiss(); activateDynamic(existing); return; }
        if ("unsupported".equals(p.protocol()) || p.protocol().isEmpty()) { toast(p.name + " · 이 프로토콜은 아직 지원되지 않습니다."); return; }
        if (p.modelInfos.isEmpty()) { toast("이 제공자는 모델 메타데이터가 없습니다."); return; }
        showDynamicKeyDialog(p, directory);
    }

    private void showDynamicKeyDialog(final ProviderDirectoryApi.Provider p, final Dialog directory) {
        final Dialog d = newSheet();
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f));
        sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(20));
        sheet.addView(grabber());
        sheet.addView(UiKit.bold(this, "실시간 제공자 연결 · " + p.modelCount + "개 모델", 10f, UiKit.PRIMARY_INK));
        TextView title = UiKit.bold(this, p.name, 22, UiKit.TEXT);
        LinearLayout.LayoutParams tlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); tlp.topMargin = UiKit.dp(8); sheet.addView(title, tlp);
        TextView meta = UiKit.text(this, p.api + "\n" + ("responses".equals(p.protocol()) ? "OpenAI Responses" : "anthropic".equals(p.protocol()) ? "Anthropic Messages" : "OpenAI-compatible") + " · API 키는 확인 후 Android Keystore로 암호화 저장됩니다.", 11.6f, UiKit.MUTED);
        meta.setTextIsSelectable(true);
        LinearLayout.LayoutParams mlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); mlp.topMargin = UiKit.dp(6); sheet.addView(meta, mlp);
        final EditText edit = new EditText(this);
        edit.setHint(p.env.isEmpty() ? "API 키" : p.env + " 값"); edit.setTextColor(UiKit.TEXT); edit.setHintTextColor(UiKit.DIM);
        edit.setTypeface(UiKit.regularTypeface()); edit.setSingleLine(true); edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        edit.setBackground(UiKit.roundedStroke(UiKit.SURFACE_2, UiKit.OUTLINE, 18f, 1.2f)); edit.setPadding(UiKit.dp(15), UiKit.dp(13), UiKit.dp(15), UiKit.dp(13));
        LinearLayout.LayoutParams elp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); elp.topMargin = UiKit.dp(14); sheet.addView(edit, elp);
        final TextView status = UiKit.text(this, "제공자 공식 API로 키를 확인한 뒤 연결합니다.", 11.5f, UiKit.MUTED);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); slp.topMargin = UiKit.dp(12); sheet.addView(status, slp);
        if ("nano-gpt".equals(p.id)) {
            TextView nano = UiKit.primaryButton(this, "NanoGPT OAuth로 로그인 (구독·잔액 사용)", UiKit.PRIMARY);
            nano.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); startNanoGptOAuth(p, directory); } });
            LinearLayout.LayoutParams nlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); nlp.topMargin = UiKit.dp(12); sheet.addView(nano, nlp);
            TextView nsep = UiKit.text(this, "공식 NanoGPT 앱 승인 · 구독/잔액 한도 내 사용 · 또는 API 키 직접 입력", 11.2f, UiKit.MUTED); nsep.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams nslp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); nslp.topMargin = UiKit.dp(10); sheet.addView(nsep, nslp);
        } else if ("huggingface".equals(p.id)) {
            TextView hf = UiKit.primaryButton(this, "Hugging Face OAuth로 로그인", UiKit.PRIMARY);
            hf.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); startHuggingFaceOAuth(p, directory); } });
            LinearLayout.LayoutParams hlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); hlp.topMargin = UiKit.dp(12); sheet.addView(hf, hlp);
            TextView sep = UiKit.text(this, "또는 API 키 직접 입력", 11.2f, UiKit.MUTED); sep.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams seplp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); seplp.topMargin = UiKit.dp(10); sheet.addView(sep, seplp);
        } else if ("openai".equals(p.id)) {
            TextView cg = UiKit.primaryButton(this, "Sign in with ChatGPT (공식 토큰 공유)", UiKit.PRIMARY);
            cg.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); startChatGptOAuth(p, directory); } });
            LinearLayout.LayoutParams cglp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); cglp.topMargin = UiKit.dp(12); sheet.addView(cg, cglp);
            TextView cgsep = UiKit.text(this, "ChatGPT Plus/Pro 플랜을 동적 에이전트 클라이언트로 연결 · 또는 API 키 직접 입력", 11.2f, UiKit.MUTED); cgsep.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams cgslp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); cgslp.topMargin = UiKit.dp(10); sheet.addView(cgsep, cgslp);
        } else if ("poe".equals(p.id)) {
            TextView poe = UiKit.primaryButton(this, "Poe OAuth로 로그인 (공식 PKCE)", UiKit.PRIMARY);
            poe.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); promptPoeClientId(p, directory); } });
            LinearLayout.LayoutParams plp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); plp.topMargin = UiKit.dp(12); sheet.addView(poe, plp);
            TextView sep = UiKit.text(this, "또는 API 키 직접 입력 · Poe OAuth는 poe.com/api/clients에서 발급한 Client ID가 필요합니다.", 11.2f, UiKit.MUTED); sep.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams seplp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); seplp.topMargin = UiKit.dp(10); sheet.addView(sep, seplp);
        }
        LinearLayout buttons = UiKit.row(this);
        final TextView ok = UiKit.primaryButton(this, "키 확인 후 연결", UiKit.PRIMARY);
        ok.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            final String key = edit.getText() == null ? "" : edit.getText().toString().trim();
            if (key.isEmpty()) { toast("API 키를 입력하세요."); return; }
            ok.setEnabled(false); ok.setAlpha(0.55f);
            status.setTextColor(UiKit.MUTED); status.setText("제공자 API에서 키를 확인하는 중…");
            app.io.execute(new Runnable() { @Override public void run() {
                Throwable err = null; try { DynamicApi.verifyKey(p.api, key, p.protocol()); } catch (Throwable t) { err = t; }
                final Throwable failure = err;
                app.main.post(new Runnable() { @Override public void run() {
                    if (failure != null) { ok.setEnabled(true); ok.setAlpha(1f); status.setTextColor(UiKit.ERROR); status.setText("⚠ 키를 확인하지 못했습니다: " + friendlyAuthError(failure)); return; }
                    AppModels.DynamicProviderSession s = new AppModels.DynamicProviderSession();
                    s.id = p.id; s.name = p.name; s.apiBase = p.api; s.apiKey = key; s.models = new ArrayList<>(p.modelInfos);
                    try { app.accounts.saveDynamicProvider(s); } catch (Throwable t) { ok.setEnabled(true); ok.setAlpha(1f); status.setTextColor(UiKit.ERROR); status.setText("⚠ " + friendlyAuthError(t)); return; }
                    if (d.isShowing()) d.dismiss(); if (directory.isShowing()) directory.dismiss();
                    activateDynamic(s);
                }});
            }});
        }});
        buttons.addView(ok, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cancel = UiKit.outlineButton(this, "취소", UiKit.TEXT, UiKit.OUTLINE);
        cancel.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); } });
        LinearLayout.LayoutParams clp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); clp.leftMargin = UiKit.dp(10); buttons.addView(cancel, clp);
        LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); blp.topMargin = UiKit.dp(16); sheet.addView(buttons, blp);
        showSheet(d, sheet);
    }

    private void startNanoGptOAuth(final ProviderDirectoryApi.Provider p, final Dialog directory) {
        final int generation = ++nanoLoginGeneration;
        app.io.execute(new Runnable() { @Override public void run() {
            NanoGptOAuth.Device device = null; Throwable failure = null;
            try { device = NanoGptOAuth.start(); } catch (Throwable t) { failure = t; }
            final NanoGptOAuth.Device dev = device; final Throwable err = failure;
            app.main.post(new Runnable() { @Override public void run() {
                if (generation != nanoLoginGeneration) return;
                if (err != null || dev == null) { showErrorSheet("NanoGPT OAuth 실패", friendlyError(err), UiKit.PRIMARY, new Runnable() { @Override public void run() { startNanoGptOAuth(p, directory); } }); return; }
                final Dialog dialog = newSheet(); authDialog = dialog;
                LinearLayout sheet = UiKit.column(thisHolder());
                sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f)); sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(20)); sheet.addView(grabber());
                sheet.addView(UiKit.bold(thisHolder(), "NANOGPT · 공식 CLI DEVICE OAUTH", 10f, UiKit.PRIMARY_INK));
                TextView title = UiKit.bold(thisHolder(), "NanoGPT 계정으로 로그인", 21, UiKit.TEXT);
                LinearLayout.LayoutParams tlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); tlp.topMargin = UiKit.dp(8); sheet.addView(title, tlp);
                TextView desc = UiKit.text(thisHolder(), "브라우저에서 아래 코드를 확인하고 승인하세요. 앱 전용 NanoGPT 키가 발급되며 구독 포함 한도나 NanoGPT 잔액으로 사용됩니다. 키는 Android Keystore에만 암호화 저장됩니다.", 13.1f, UiKit.MUTED);
                LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); dlp.topMargin = UiKit.dp(10); sheet.addView(desc, dlp);
                TextView code = UiKit.mono(thisHolder(), dev.userCode, 32, UiKit.PRIMARY_INK); code.setGravity(Gravity.CENTER); code.setLetterSpacing(0.08f); code.setPadding(UiKit.dp(16), UiKit.dp(18), UiKit.dp(16), UiKit.dp(18)); code.setBackground(UiKit.roundedStroke(UiKit.LAVENDER, UiKit.OUTLINE_STRONG, 20f, 1.3f));
                LinearLayout.LayoutParams clp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); clp.topMargin = UiKit.dp(16); sheet.addView(code, clp);
                final TextView status = UiKit.text(thisHolder(), "브라우저에서 NanoGPT 승인을 기다리는 중…", 12.3f, UiKit.MUTED); status.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams slp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); slp.topMargin = UiKit.dp(14); sheet.addView(status, slp);
                LinearLayout buttons = UiKit.row(thisHolder());
                TextView open = UiKit.primaryButton(thisHolder(), "브라우저에서 승인", UiKit.PRIMARY); open.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openBrowser(dev.verificationComplete, status); } });
                buttons.addView(open, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView cancel = UiKit.outlineButton(thisHolder(), "취소", UiKit.TEXT, UiKit.OUTLINE); cancel.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (generation == nanoLoginGeneration) nanoLoginGeneration++; dialog.dismiss(); } });
                LinearLayout.LayoutParams cl = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); cl.leftMargin = UiKit.dp(10); buttons.addView(cancel, cl);
                LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); blp.topMargin = UiKit.dp(16); sheet.addView(buttons, blp);
                dialog.setOnCancelListener(new DialogInterface.OnCancelListener() { @Override public void onCancel(DialogInterface di) { if (generation == nanoLoginGeneration) nanoLoginGeneration++; } });
                showSheet(dialog, sheet); openBrowser(dev.verificationComplete, status);
                app.io.execute(new Runnable() { @Override public void run() {
                    while (generation == nanoLoginGeneration && System.currentTimeMillis() < dev.expiresAt) {
                        NanoGptOAuth.Poll result = null; Throwable failure = null;
                        try { result = NanoGptOAuth.poll(dev.deviceCode); } catch (Throwable t) { failure = t; android.util.Log.w("ForOauthNano", "NanoGPT poll retry", t); }
                        if (generation != nanoLoginGeneration) return;
                        if (result != null && "approved".equals(result.state)) {
                            final String key = result.apiKey;
                            app.main.post(new Runnable() { @Override public void run() {
                                if (generation != nanoLoginGeneration) return;
                                AppModels.DynamicProviderSession s = new AppModels.DynamicProviderSession();
                                s.id = p.id; s.name = "NanoGPT"; s.apiBase = "https://api.nano-gpt.com/api/v1"; s.apiKey = key; s.authKind = "nanogpt_oauth"; s.expiresAt = 0L; s.models = new ArrayList<>(p.modelInfos);
                                try { app.accounts.saveDynamicProvider(s); } catch (Throwable t) { status.setTextColor(UiKit.ERROR); status.setText("⚠ " + friendlyAuthError(t)); return; }
                                nanoLoginGeneration++; if (dialog.isShowing()) dialog.dismiss(); if (directory.isShowing()) directory.dismiss(); activateDynamic(s);
                            }});
                            return;
                        }
                        if (result != null && !"pending".equals(result.state)) {
                            final String msg = result.error == null || result.error.isEmpty() ? "NanoGPT 승인이 완료되지 않았습니다." : result.error;
                            app.main.post(new Runnable() { @Override public void run() { if (generation == nanoLoginGeneration) { status.setTextColor(UiKit.ERROR); status.setText("⚠ " + msg); } } });
                            return;
                        }
                        if (failure != null) app.main.post(new Runnable() { @Override public void run() { if (generation == nanoLoginGeneration) status.setText("승인 대기 중 · 네트워크 재시도 중…"); } });
                        else app.main.post(new Runnable() { @Override public void run() { if (generation == nanoLoginGeneration) { status.setTextColor(UiKit.MUTED); status.setText("브라우저에서 NanoGPT 승인을 기다리는 중…"); } } });
                        try { Thread.sleep(dev.interval * 1000L); } catch (InterruptedException e) { return; }
                    }
                }});
            }});
        }});
    }

    private void startHuggingFaceOAuth(final ProviderDirectoryApi.Provider p, final Dialog directory) {
        final int generation = ++hfLoginGeneration;
        app.io.execute(new Runnable() { @Override public void run() {
            HuggingFaceOAuth.Device device = null; Throwable failure = null;
            try { device = HuggingFaceOAuth.startDevice(); } catch (Throwable t) { failure = t; }
            final HuggingFaceOAuth.Device dev = device; final Throwable err = failure;
            app.main.post(new Runnable() { @Override public void run() {
                if (generation != hfLoginGeneration) return;
                if (err != null || dev == null) { showErrorSheet("Hugging Face OAuth 실패", friendlyError(err), UiKit.PRIMARY, new Runnable() { @Override public void run() { startHuggingFaceOAuth(p, directory); } }); return; }
                final Dialog dialog = newSheet(); authDialog = dialog;
                LinearLayout sheet = UiKit.column(thisHolder());
                sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f)); sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(20)); sheet.addView(grabber());
                sheet.addView(UiKit.bold(thisHolder(), "HUGGING FACE · OAUTH DEVICE FLOW", 10f, UiKit.PRIMARY_INK));
                TextView title = UiKit.bold(thisHolder(), "기기 코드로 Hugging Face 로그인", 21, UiKit.TEXT);
                LinearLayout.LayoutParams tlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); tlp.topMargin = UiKit.dp(8); sheet.addView(title, tlp);
                TextView desc = UiKit.text(thisHolder(), "열린 Hugging Face 페이지에서 아래 코드를 확인하고 승인하세요. 승인되면 토큰이 이 기기로만 암호화 저장되고 만료 시 자동 갱신됩니다.", 13.1f, UiKit.MUTED);
                LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); dlp.topMargin = UiKit.dp(10); sheet.addView(desc, dlp);
                TextView code = UiKit.mono(thisHolder(), dev.userCode, 32, UiKit.PRIMARY_INK); code.setGravity(Gravity.CENTER); code.setLetterSpacing(0.08f); code.setPadding(UiKit.dp(16), UiKit.dp(18), UiKit.dp(16), UiKit.dp(18)); code.setBackground(UiKit.roundedStroke(UiKit.LAVENDER, UiKit.OUTLINE_STRONG, 20f, 1.3f));
                LinearLayout.LayoutParams clp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); clp.topMargin = UiKit.dp(16); sheet.addView(code, clp);
                final TextView status = UiKit.text(thisHolder(), "브라우저에서 승인을 기다리는 중…", 12.3f, UiKit.MUTED); status.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams slp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); slp.topMargin = UiKit.dp(14); sheet.addView(status, slp);
                LinearLayout buttons = UiKit.row(thisHolder());
                TextView open = UiKit.primaryButton(thisHolder(), "브라우저에서 승인", UiKit.PRIMARY); open.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openBrowser(dev.verificationUrl, status); } });
                buttons.addView(open, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView cancel = UiKit.outlineButton(thisHolder(), "취소", UiKit.TEXT, UiKit.OUTLINE); cancel.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (generation == hfLoginGeneration) hfLoginGeneration++; dialog.dismiss(); } });
                LinearLayout.LayoutParams cl = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); cl.leftMargin = UiKit.dp(10); buttons.addView(cancel, cl);
                LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); blp.topMargin = UiKit.dp(16); sheet.addView(buttons, blp);
                dialog.setOnCancelListener(new DialogInterface.OnCancelListener() { @Override public void onCancel(DialogInterface di) { if (generation == hfLoginGeneration) hfLoginGeneration++; } });
                showSheet(dialog, sheet); openBrowser(dev.verificationUrl, status);
                app.io.execute(new Runnable() { @Override public void run() {
                    while (generation == hfLoginGeneration && System.currentTimeMillis() < dev.expiresAt) {
                        HuggingFaceOAuth.Poll result = null; Throwable failure = null;
                        try { result = HuggingFaceOAuth.poll(dev.deviceCode); } catch (Throwable t) { failure = t; }
                        if (generation != hfLoginGeneration) return;
                        if (result != null && "approved".equals(result.state) && result.tokens != null) {
                            final HuggingFaceOAuth.Tokens tokens = result.tokens;
                            app.main.post(new Runnable() { @Override public void run() {
                                if (generation != hfLoginGeneration) return;
                                AppModels.DynamicProviderSession s = new AppModels.DynamicProviderSession();
                                s.id = p.id; s.name = p.name; s.apiBase = p.api; s.apiKey = tokens.accessToken; s.refreshToken = tokens.refreshToken; s.expiresAt = tokens.expiresAt; s.authKind = "hf_oauth"; s.models = new ArrayList<>(p.modelInfos);
                                try { app.accounts.saveDynamicProvider(s); } catch (Throwable t) { status.setTextColor(UiKit.ERROR); status.setText("⚠ " + friendlyAuthError(t)); return; }
                                hfLoginGeneration++; if (dialog.isShowing()) dialog.dismiss(); if (directory.isShowing()) directory.dismiss(); activateDynamic(s);
                            }});
                            return;
                        }
                        if (result != null && !"pending".equals(result.state)) {
                            final String msg = result.error == null || result.error.isEmpty() ? "Hugging Face 승인이 완료되지 않았습니다." : result.error;
                            app.main.post(new Runnable() { @Override public void run() { if (generation == hfLoginGeneration) { status.setTextColor(UiKit.ERROR); status.setText("⚠ " + msg); } } });
                            return;
                        }
                        if (failure != null) app.main.post(new Runnable() { @Override public void run() { if (generation == hfLoginGeneration) { status.setTextColor(UiKit.MUTED); status.setText("승인 대기 중 · 네트워크 재시도 중…"); } } });
                        else app.main.post(new Runnable() { @Override public void run() { if (generation == hfLoginGeneration) { status.setTextColor(UiKit.MUTED); status.setText("브라우저에서 승인을 기다리는 중…"); } } });
                        try { Thread.sleep(5000L); } catch (InterruptedException e) { return; }
                    }
                }});
            }});
        }});
    }

    private void promptPoeClientId(final ProviderDirectoryApi.Provider p, final Dialog directory) {
        final Dialog d = newSheet();
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f)); sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(20)); sheet.addView(grabber());
        sheet.addView(UiKit.bold(this, "POE · 공식 OAUTH PKCE", 10f, UiKit.PRIMARY_INK));
        TextView title = UiKit.bold(this, "Poe Client ID", 21, UiKit.TEXT);
        LinearLayout.LayoutParams tlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); tlp.topMargin = UiKit.dp(8); sheet.addView(title, tlp);
        TextView desc = UiKit.text(this, "poe.com/api/clients에서 앱용 Client를 만든 뒤 Client ID를 입력하세요. Redirect URI는 localhost/127.0.0.1 콜백을 그대로 사용하며, Client Secret은 필요하지 않습니다. 입력한 Client ID는 이 기기에만 저장됩니다.", 13, UiKit.MUTED);
        LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); dlp.topMargin = UiKit.dp(10); sheet.addView(desc, dlp);
        final EditText edit = new EditText(this); edit.setHint("client_…"); edit.setTextColor(UiKit.TEXT); edit.setHintTextColor(UiKit.DIM); edit.setText(prefs.getString("poe_client_id", ""));
        edit.setTypeface(UiKit.regularTypeface()); edit.setSingleLine(true); edit.setBackground(UiKit.roundedStroke(UiKit.SURFACE_2, UiKit.OUTLINE, 18f, 1.2f)); edit.setPadding(UiKit.dp(15), UiKit.dp(13), UiKit.dp(15), UiKit.dp(13));
        LinearLayout.LayoutParams elp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); elp.topMargin = UiKit.dp(14); sheet.addView(edit, elp);
        LinearLayout buttons = UiKit.row(this);
        TextView ok = UiKit.primaryButton(this, "Poe로 승인", UiKit.PRIMARY);
        ok.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            String id = edit.getText() == null ? "" : edit.getText().toString().trim();
            if (id.isEmpty()) { toast("Poe Client ID를 입력하세요."); return; }
            prefs.edit().putString("poe_client_id", id).apply(); d.dismiss(); startPoeOAuth(p, directory, id);
        }});
        buttons.addView(ok, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cancel = UiKit.outlineButton(this, "취소", UiKit.TEXT, UiKit.OUTLINE); cancel.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); } });
        LinearLayout.LayoutParams clp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); clp.leftMargin = UiKit.dp(10); buttons.addView(cancel, clp);
        LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); blp.topMargin = UiKit.dp(16); sheet.addView(buttons, blp);
        showSheet(d, sheet);
    }

    private void startPoeOAuth(final ProviderDirectoryApi.Provider p, final Dialog directory, String clientId) {
        final PoeOAuth.Pending pending;
        try { pending = PoeOAuth.start(clientId); } catch (Throwable t) { showErrorSheet("Poe OAuth 실패", friendlyError(t), UiKit.PRIMARY, new Runnable() { @Override public void run() { promptPoeClientId(p, directory); } }); return; }
        activePoeAuth = pending; poeAuthBusy = false;
        final Dialog dialog = newSheet(); authDialog = dialog;
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f)); sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(20)); sheet.addView(grabber());
        sheet.addView(UiKit.bold(this, "POE · SIGN IN WITH POE", 10f, UiKit.PRIMARY_INK));
        TextView title = UiKit.bold(this, "브라우저에서 Poe 승인", 22, UiKit.TEXT);
        LinearLayout.LayoutParams tlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); tlp.topMargin = UiKit.dp(8); sheet.addView(title, tlp);
        TextView desc = UiKit.text(this, "열린 Poe 페이지에서 이 앱의 연결을 승인하세요. 승인 후 발급되는 API 키는 이 기기에만 암호화 저장되며, Poe 구독·포인트로 과금됩니다.", 13.2f, UiKit.MUTED);
        LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); dlp.topMargin = UiKit.dp(10); sheet.addView(desc, dlp);
        final TextView status = UiKit.text(this, "브라우저 승인을 기다리는 중…", 12.3f, UiKit.MUTED); status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); slp.topMargin = UiKit.dp(16); sheet.addView(status, slp);
        LinearLayout buttons = UiKit.row(this);
        TextView open = UiKit.primaryButton(this, "브라우저 열기", UiKit.PRIMARY); open.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (activePoeAuth == pending) openBrowser(pending.url, status); } });
        buttons.addView(open, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cancel = UiKit.outlineButton(this, "취소", UiKit.TEXT, UiKit.OUTLINE); cancel.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { dialog.dismiss(); } });
        LinearLayout.LayoutParams clp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); clp.leftMargin = UiKit.dp(10); buttons.addView(cancel, clp);
        LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); blp.topMargin = UiKit.dp(16); sheet.addView(buttons, blp);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() { @Override public void onDismiss(DialogInterface di) { if (activePoeAuth == pending) { PoeOAuth.cancel(pending); activePoeAuth = null; } if (authDialog == dialog) authDialog = null; } });
        showSheet(dialog, sheet); openBrowser(pending.url, status);
        PoeOAuth.listen(pending, new PoeOAuth.Listener() {
            @Override public void onCode(final String code) { app.main.post(new Runnable() { @Override public void run() {
                if (activePoeAuth != pending || poeAuthBusy) return; poeAuthBusy = true; status.setTextColor(UiKit.MUTED); status.setText("Poe 키를 교환하고 확인하는 중…");
                app.io.execute(new Runnable() { @Override public void run() {
                    PoeOAuth.Token token = null; Throwable failure = null; try { token = PoeOAuth.exchange(pending, code); } catch (Throwable t) { failure = t; }
                    final PoeOAuth.Token tk = token; final Throwable err = failure;
                    app.main.post(new Runnable() { @Override public void run() {
                        poeAuthBusy = false; if (activePoeAuth != pending) return;
                        if (tk == null) { status.setTextColor(UiKit.ERROR); status.setText("⚠ " + friendlyAuthError(err)); return; }
                        AppModels.DynamicProviderSession s = new AppModels.DynamicProviderSession(); s.id = p.id; s.name = p.name; s.apiBase = p.api; s.apiKey = tk.apiKey; s.authKind = "poe_oauth"; s.expiresAt = tk.expiresAt; s.models = new ArrayList<>(p.modelInfos);
                        try { app.accounts.saveDynamicProvider(s); } catch (Throwable t) { status.setTextColor(UiKit.ERROR); status.setText("⚠ " + friendlyAuthError(t)); return; }
                        activePoeAuth = null; PoeOAuth.cancel(pending); if (dialog.isShowing()) dialog.dismiss(); if (directory.isShowing()) directory.dismiss(); activateDynamic(s);
                    }});
                }});
            }}); }
            @Override public void onError(final String message) { app.main.post(new Runnable() { @Override public void run() { if (activePoeAuth == pending && !poeAuthBusy && dialog.isShowing()) { status.setTextColor(UiKit.ERROR); status.setText("⚠ " + message); } } }); }
        });
    }

    private void startChatGptOAuth(final ProviderDirectoryApi.Provider p, final Dialog directory) {
        final ChatGptOAuth.Pending pending;
        try { pending = ChatGptOAuth.start(); } catch (Throwable t) { showErrorSheet("ChatGPT OAuth 실패", friendlyError(t), UiKit.PRIMARY, new Runnable() { @Override public void run() { startChatGptOAuth(p, directory); } }); return; }
        activeChatGptAuth = pending; chatGptBusy = false;
        final Dialog dialog = newSheet(); authDialog = dialog;
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f)); sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(20)); sheet.addView(grabber());
        sheet.addView(UiKit.bold(this, "OPENAI · SIGN IN WITH CHATGPT", 10f, UiKit.PRIMARY_INK));
        TextView title = UiKit.bold(this, "ChatGPT 계정으로 연결", 22, UiKit.TEXT);
        LinearLayout.LayoutParams tlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); tlp.topMargin = UiKit.dp(8); sheet.addView(title, tlp);
        TextView desc = UiKit.text(this, "공식 Sign in with ChatGPT 토큰 공유 동의 화면에서 이 앱을 승인하세요. ChatGPT Plus/Pro 플랜 사용량이 적용되며, API 키를 입력하지 않아도 됩니다. 토큰은 이 기기에만 암호화 저장됩니다.", 13.1f, UiKit.MUTED);
        LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); dlp.topMargin = UiKit.dp(10); sheet.addView(desc, dlp);
        final TextView status = UiKit.text(this, "브라우저 승인을 기다리는 중…", 12.3f, UiKit.MUTED); status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); slp.topMargin = UiKit.dp(16); sheet.addView(status, slp);
        LinearLayout buttons = UiKit.row(this);
        TextView open = UiKit.primaryButton(this, "ChatGPT로 로그인", UiKit.PRIMARY); open.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (activeChatGptAuth == pending) openBrowser(pending.url, status); } });
        buttons.addView(open, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cancel = UiKit.outlineButton(this, "취소", UiKit.TEXT, UiKit.OUTLINE); cancel.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { dialog.dismiss(); } });
        LinearLayout.LayoutParams clp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); clp.leftMargin = UiKit.dp(10); buttons.addView(cancel, clp);
        LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); blp.topMargin = UiKit.dp(16); sheet.addView(buttons, blp);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() { @Override public void onDismiss(DialogInterface di) { if (activeChatGptAuth == pending) { ChatGptOAuth.cancel(pending); activeChatGptAuth = null; } if (authDialog == dialog) authDialog = null; } });
        showSheet(dialog, sheet); openBrowser(pending.url, status);
        ChatGptOAuth.listen(pending, new ChatGptOAuth.Listener() {
            @Override public void onCode(final String code, final String issuedClientId) { app.main.post(new Runnable() { @Override public void run() {
                if (activeChatGptAuth != pending || chatGptBusy) return; chatGptBusy = true; status.setTextColor(UiKit.MUTED); status.setText("토큰을 교환하고 토큰 공유 동의 범위를 확인하는 중…");
                app.io.execute(new Runnable() { @Override public void run() {
                    ChatGptOAuth.Tokens token = null; Throwable failure = null; try { token = ChatGptOAuth.exchange(pending, code, issuedClientId); } catch (Throwable t) { failure = t; }
                    final ChatGptOAuth.Tokens tk = token; final Throwable err = failure;
                    app.main.post(new Runnable() { @Override public void run() {
                        chatGptBusy = false; if (activeChatGptAuth != pending) return;
                        if (tk == null) { status.setTextColor(UiKit.ERROR); status.setText("⚠ " + friendlyAuthError(err)); return; }
                        AppModels.DynamicProviderSession s = new AppModels.DynamicProviderSession(); s.id = "chatgpt-oauth"; s.name = "ChatGPT"; s.apiBase = "https://api.openai.com/v1"; s.apiKey = tk.accessToken; s.refreshToken = tk.refreshToken; s.clientId = tk.clientId; s.authKind = "chatgpt_oauth"; s.expiresAt = tk.expiresAt; s.models = new ArrayList<>(p.modelInfos);
                        try { app.accounts.saveDynamicProvider(s); } catch (Throwable t) { status.setTextColor(UiKit.ERROR); status.setText("⚠ " + friendlyAuthError(t)); return; }
                        activeChatGptAuth = null; ChatGptOAuth.cancel(pending); if (dialog.isShowing()) dialog.dismiss(); if (directory.isShowing()) directory.dismiss(); activateDynamic(s);
                    }});
                }});
            }}); }
            @Override public void onError(final String message) { app.main.post(new Runnable() { @Override public void run() { if (activeChatGptAuth == pending && !chatGptBusy && dialog.isShowing()) { status.setTextColor(UiKit.ERROR); status.setText("⚠ " + message); } } }); }
        });
    }

private void activateDynamic(AppModels.DynamicProviderSession s) {
        dynamicSession = s; prefs.edit().putString("dynamic_active", s.id).apply();
        dynamicModels.clear(); dynamicModels.addAll(s.models); dynamicSelected = null;
        currentProvider = P_DYNAMIC; prefs.edit().putString("provider", P_DYNAMIC).apply();
        AppModels.ConversationMeta latest = app.accounts.getLastConversation(P_DYNAMIC, s.id);
        if (latest != null) { openConversation(latest.id, false); } else { resolveSelection(P_DYNAMIC); beginDraft(); pendingImages.clear(); pendingDocs.clear(); updateAttachmentsStrip(); if (input != null) input.setText(""); updateTabs(); updateModelChip(); updateEffortChip(); updateComposer(); renderConversation(); }
        toast(s.name + " 연결 완료 · " + dynamicModels.size() + "개 모델");
    }
    private void showAccountsDialog() {
        if (streaming) {
            toast("응답 생성 중에는 계정을 변경할 수 없습니다.");
            return;
        }
        if (accountsDialog != null && accountsDialog.isShowing()) accountsDialog.dismiss();
        final Dialog dialog = newSheet();
        accountsDialog = dialog;
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f));
        sheet.setPadding(UiKit.dp(20), UiKit.dp(12), UiKit.dp(20), UiKit.dp(18));
        sheet.addView(grabber());

        LinearLayout header = UiKit.row(this);
        LinearLayout titleCol = UiKit.column(this);
        titleCol.addView(UiKit.bold(this, "계정 및 연결", 21.5f, UiKit.TEXT));
        TextView sub = UiKit.text(this, "연결된 제공자만 표시합니다. 새 연결은 실시간 검색에서 하세요.", 12.2f, UiKit.MUTED);
        LinearLayout.LayoutParams subLp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = UiKit.dp(4);
        titleCol.addView(sub, subLp);
        header.addView(titleCol, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = UiKit.bold(this, "닫기", 12.5f, UiKit.PRIMARY_INK);
        close.setPadding(UiKit.dp(10), UiKit.dp(8), UiKit.dp(10), UiKit.dp(8));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        header.addView(close);
        LinearLayout.LayoutParams hl = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hl.topMargin = UiKit.dp(4);
        sheet.addView(header, hl);
        TextView directoryButton = UiKit.outlineButton(this, "실시간 제공자 찾기 · models.dev 전체 검색", UiKit.PRIMARY_INK, UiKit.OUTLINE);
        directoryButton.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { dialog.dismiss(); showProviderDirectory(); } });
        LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = UiKit.dp(12);
        sheet.addView(directoryButton, dlp);
        final TextView bgToggle = UiKit.outlineButton(this, "백그라운드 응답: " + (prefs.getBoolean("bg_keepalive_v2", true) ? "켜짐" : "꺼짐"), UiKit.PRIMARY_INK, UiKit.OUTLINE);
        bgToggle.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            boolean now = !prefs.getBoolean("bg_keepalive_v2", true);
            prefs.edit().putBoolean("bg_keepalive_v2", now).putBoolean("bg_keepalive_asked", true).apply();
            bgToggle.setText("백그라운드 응답: " + (now ? "켜짐" : "꺼짐"));
            if (now) { requestNotificationPermissionIfNeeded(); StreamKeepAliveService.startIdle(MainActivity.this, providerTitle(currentProvider)); } else StreamKeepAliveService.stop(MainActivity.this);
            toast(now ? "백그라운드 응답 연결을 켰습니다. 알림창에 ForOauth 연결이 유지됩니다." : "백그라운드 응답을 껐습니다.");
        }});
        LinearLayout.LayoutParams bglp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); bglp.topMargin = UiKit.dp(8); sheet.addView(bgToggle, bglp);
        TextView updateButton = UiKit.outlineButton(this, "Update check", UiKit.PRIMARY_INK, UiKit.OUTLINE);
        updateButton.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { UpdateManager.check(MainActivity.this, true); } });
        LinearLayout.LayoutParams ulp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); ulp.topMargin = UiKit.dp(8); sheet.addView(updateButton, ulp);
        final TextView bgStatus = UiKit.text(this, keepAliveDiagnostics(), 11.5f, UiKit.MUTED);
        bgStatus.setLineSpacing(UiKit.dpF(3f), 1f); bgStatus.setPadding(UiKit.dp(10), UiKit.dp(8), UiKit.dp(10), UiKit.dp(8));
        LinearLayout.LayoutParams bslp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); bslp.topMargin = UiKit.dp(6); sheet.addView(bgStatus, bslp);
        bgStatus.postDelayed(new Runnable() { @Override public void run() { if (bgStatus.isAttachedToWindow()) bgStatus.setText(keepAliveDiagnostics()); } }, 1400L);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
LinearLayout content = UiKit.column(this);
        boolean firstCard = true;
        if (app.hasCoral()) { LinearLayout card = buildCoralAccountCard(dialog); LinearLayout.LayoutParams lp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); if (!firstCard) lp.topMargin = UiKit.dp(12); content.addView(card, lp); firstCard = false; }
        if (app.hasOpenCode()) { LinearLayout card = buildOpenCodeAccountCard(dialog); LinearLayout.LayoutParams lp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); if (!firstCard) lp.topMargin = UiKit.dp(12); content.addView(card, lp); firstCard = false; }
        if (app.accounts.getRouter() != null) { LinearLayout card = buildRouterAccountCard(dialog); LinearLayout.LayoutParams lp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); if (!firstCard) lp.topMargin = UiKit.dp(12); content.addView(card, lp); firstCard = false; }
        for (final AppModels.DynamicProviderSession ds : app.accounts.getDynamicProviders()) { LinearLayout card = buildDynamicAccountCard(dialog, ds); LinearLayout.LayoutParams lp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); if (!firstCard) lp.topMargin = UiKit.dp(12); content.addView(card, lp); firstCard = false; }
        if (firstCard) {
            LinearLayout empty = UiKit.column(this); empty.setGravity(Gravity.CENTER); empty.setPadding(UiKit.dp(12), UiKit.dp(42), UiKit.dp(12), UiKit.dp(46));
            TextView et = UiKit.bold(this, "연결된 제공자가 없습니다", 16, UiKit.TEXT); et.setGravity(Gravity.CENTER); empty.addView(et);
            TextView es = UiKit.text(this, "실시간 제공자 찾기에서 OAuth 또는 API 키로\n원하는 제공자를 연결하세요.", 12.3f, UiKit.MUTED); es.setGravity(Gravity.CENTER); es.setLineSpacing(UiKit.dpF(3), 1f); LinearLayout.LayoutParams elp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); elp.topMargin = UiKit.dp(8); empty.addView(es, elp);
            content.addView(empty, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        TextView privacy = UiKit.text(this, "토큰은 Android Keystore로 암호화되어 이 기기에만 저장됩니다.\n로그아웃하면 해당 제공자의 자격 증명과 대화 기록이 삭제됩니다.", 10.8f, UiKit.MUTED);
        privacy.setGravity(Gravity.CENTER);
        privacy.setLineSpacing(UiKit.dpF(3), 1.0f);
        LinearLayout.LayoutParams plp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = UiKit.dp(14);
        content.addView(privacy, plp);
        scroll.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollLp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.min(UiKit.dp(620), Math.max(UiKit.dp(260), (int) (screenHeight() * 0.68f))));
        scrollLp.topMargin = UiKit.dp(8);
        sheet.addView(scroll, scrollLp);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) {
                if (accountsDialog == dialog) accountsDialog = null;
            }
        });
        showSheet(dialog, sheet);
    }

    private LinearLayout buildDynamicAccountCard(final Dialog accountsSheet, final AppModels.DynamicProviderSession session) {
        LinearLayout card = UiKit.column(this);
        card.setPadding(UiKit.dp(17), UiKit.dp(16), UiKit.dp(17), UiKit.dp(16));
        card.setBackground(UiKit.roundedStroke(UiKit.LAVENDER, UiKit.blend(UiKit.PRIMARY, Color.WHITE, 0.62f), 24f, 1.2f));
        card.setElevation(UiKit.dpF(1.5f));
        LinearLayout header = UiKit.row(this); header.setGravity(Gravity.CENTER_VERTICAL);
        String initial = session.name == null || session.name.isEmpty() ? "AI" : session.name.substring(0, 1).toUpperCase(Locale.ROOT);
        TextView tile = UiKit.bold(this, initial, 15, UiKit.PRIMARY_INK); tile.setGravity(Gravity.CENTER); tile.setBackground(UiKit.rounded(UiKit.PAPER, 13f));
        LinearLayout.LayoutParams tlp = UiKit.lp(UiKit.dp(37), UiKit.dp(37)); tlp.rightMargin = UiKit.dp(10); header.addView(tile, tlp);
        header.addView(UiKit.bold(this, session.name == null ? session.id : session.name, 16.5f, UiKit.TEXT), UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(connectionBadge("연결됨", true, UiKit.PRIMARY_INK, false));
        card.addView(header);
        String kind;
        if ("hf_oauth".equals(session.authKind)) kind = "Hugging Face 공식 OAuth · 자동 갱신";
        else if ("poe_oauth".equals(session.authKind)) kind = "Poe 공식 OAuth PKCE";
        else if ("chatgpt_oauth".equals(session.authKind)) kind = "Sign in with ChatGPT · 자동 갱신";
        else if ("nanogpt_oauth".equals(session.authKind)) kind = "NanoGPT 공식 Device OAuth · 구독/잔액 사용";
        else kind = "API 키 연결";
        TextView desc = UiKit.text(this, kind + "\n" + session.apiBase + "\n모델 " + (session.models == null ? 0 : session.models.size()) + "개 · Android Keystore 암호화 저장", 11.8f, UiKit.MUTED);
        desc.setLineSpacing(UiKit.dpF(3), 1f);
        LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); dlp.topMargin = UiKit.dp(10); card.addView(desc, dlp);
        TextView logout = UiKit.outlineButton(this, "로그아웃", UiKit.ERROR, UiKit.OUTLINE);
        logout.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { confirmLogoutDynamic(accountsSheet, session); } });
        LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); blp.topMargin = UiKit.dp(12); card.addView(logout, blp);
        return card;
    }

    private void confirmLogoutDynamic(final Dialog accountsSheet, final AppModels.DynamicProviderSession session) {
        new AlertDialog.Builder(this).setTitle(session.name + " 연결 해제")
            .setMessage("이 기기에 저장된 토큰·API 키와 이 제공자의 대화 기록을 삭제합니다. 제공자 콘솔에서도 키를 폐기할 수 있습니다.")
            .setNegativeButton("취소", null)
            .setPositiveButton("로그아웃", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) { accountsSheet.dismiss(); logoutDynamic(session); } }).show();
    }

    private void logoutDynamic(AppModels.DynamicProviderSession session) {
        if (streaming) { toast("응답 생성 중에는 로그아웃할 수 없습니다."); return; }
        boolean active = dynamicSession != null && session.id.equals(dynamicSession.id) && P_DYNAMIC.equals(currentProvider);
        app.accounts.removeDynamicProvider(session.id);
        app.accounts.deleteConversationsForProvider(P_DYNAMIC, session.id);
        if (active) {
            dynamicSession = null; dynamicMessages.clear(); dynamicModels.clear(); dynamicSelected = null;
            prefs.edit().remove("dynamic_active").remove("model_dynamic").remove("effort_dynamic").apply();
            AppModels.DynamicProviderSession next = null;
            for (AppModels.DynamicProviderSession candidate : app.accounts.getDynamicProviders()) if (next == null) next = candidate;
            if (next != null) {
                dynamicSession = next; prefs.edit().putString("dynamic_active", next.id).apply(); dynamicModels.addAll(next.models); currentProvider = P_DYNAMIC; resolveSelection(P_DYNAMIC);
                AppModels.ConversationMeta latest = app.accounts.getLastConversation(P_DYNAMIC, next.id);
                if (latest != null) openConversation(latest.id, false);
                else { beginDraft(); pendingImages.clear(); pendingDocs.clear(); updateAttachmentsStrip(); if (input != null) input.setText(""); updateTabs(); updateModelChip(); updateEffortChip(); updateComposer(); renderConversation(); }
            } else {
                String fallback = null;
                if (app.hasCoral()) fallback = P_CORAL; else if (app.hasOpenCode()) fallback = P_OPENCODE; else if (app.accounts.getRouter() != null) fallback = P_OPENROUTER;
                currentProvider = fallback == null ? P_CORAL : fallback;
                AppModels.ConversationMeta latest = fallback == null ? null : app.accounts.getLastConversation(fallback, null);
                if (latest != null) openConversation(latest.id, false);
                else { if (fallback != null) resolveSelection(fallback); beginDraft(); pendingImages.clear(); pendingDocs.clear(); updateAttachmentsStrip(); if (input != null) input.setText(""); updateTabs(); updateModelChip(); updateEffortChip(); updateComposer(); renderConversation(); }
            }
        }
        updateTabs(); updateModelChip(); updateEffortChip(); updateComposer();
        toast((session.name == null ? session.id : session.name) + " 연결을 해제했습니다.");
    }

    private TextView connectionBadge(String text, boolean connected, int accent, boolean teal) {
        TextView v = UiKit.bold(this, text, 11, connected ? accent : UiKit.MUTED);
        v.setPadding(UiKit.dp(11), UiKit.dp(6), UiKit.dp(11), UiKit.dp(6));
        v.setBackground(UiKit.rounded(connected ? UiKit.PAPER : UiKit.SURFACE_3, 14f));
        if (connected) v.setElevation(UiKit.dpF(1f));
        return v;
    }

    private LinearLayout buildCoralAccountCard(final Dialog accountsSheet) {
        boolean signed = app.hasCoral();
        final int accent = UiKit.CORAL;
        LinearLayout card = UiKit.column(this);
        card.setPadding(UiKit.dp(17), UiKit.dp(16), UiKit.dp(17), UiKit.dp(16));
        card.setBackground(UiKit.roundedStroke(UiKit.CORAL_SOFT, UiKit.blend(accent, Color.WHITE, 0.62f), 24f, 1.2f));
        card.setElevation(UiKit.dpF(1.5f));

        LinearLayout header = UiKit.row(this);
        TextView tile = providerTile(false, 37);
        LinearLayout.LayoutParams tileLp = UiKit.lp(UiKit.dp(37), UiKit.dp(37));
        tileLp.rightMargin = UiKit.dp(10);
        header.addView(tile, tileLp);
        header.addView(UiKit.bold(this, "CoralBricks", 16.5f, UiKit.TEXT), UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(connectionBadge(signed ? "연결됨" : "연결 안 됨", signed, accent, false));
        card.addView(header);

        if (signed) {
            TextView desc = UiKit.text(this, "브라우저 승인 완료 · 이 기기로 봉인된 전용 키", 12, UiKit.MUTED);
            LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = UiKit.dp(9);
            card.addView(desc, dlp);
            final TextView plan = UiKit.text(this, "플랜 정보를 불러오는 중…", 12.5f, UiKit.MUTED);
            plan.setLineSpacing(UiKit.dpF(3.5f), 1.0f);
            LinearLayout.LayoutParams plp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.topMargin = UiKit.dp(10);
            card.addView(plan, plp);
            TextView logout = UiKit.outlineButton(this, "로그아웃", UiKit.ERROR, UiKit.OUTLINE);
            logout.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { confirmLogoutCoral(accountsSheet); }
            });
            LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = UiKit.dp(13);
            card.addView(logout, blp);

            final CoralSession session = app.accounts.getCoral();
            if (session != null) {
                app.io.execute(new Runnable() {
                    @Override public void run() {
                        CoralQuota quota = null;
                        Throwable failure = null;
                        try {
                            quota = CoralApi.fetchQuota(session.apiKey);
                        } catch (Throwable t) {
                            failure = t;
                        }
                        final CoralQuota forUi = quota;
                        final Throwable err = failure;
                        app.main.post(new Runnable() {
                            @Override public void run() {
                                if (!accountsSheet.isShowing()) return;
                                if (forUi != null) {
                                    plan.setTextColor(UiKit.TEXT);
                                    plan.setText(formatCoralQuota(forUi));
                                } else {
                                    plan.setTextColor(UiKit.MUTED);
                                    plan.setText("플랜 정보를 불러오지 못했습니다. 채팅은 계속 사용할 수 있습니다.");
                                }
                            }
                        });
                    }
                });
            }
        } else {
            TextView desc = UiKit.text(this, "브라우저에서 기기 연결을 승인하면 기기 전용 키가 이 휴대폰으로만 봉인되어 전달됩니다.", 12.5f, UiKit.MUTED);
            desc.setLineSpacing(UiKit.dpF(3.5f), 1.0f);
            LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = UiKit.dp(10);
            card.addView(desc, dlp);
            TextView login = UiKit.primaryButton(this, "CoralBricks로 로그인", accent);
            login.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    accountsSheet.dismiss();
                    startCoralLogin();
                }
            });
            LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = UiKit.dp(14);
            card.addView(login, blp);
            TextView apiKey = UiKit.outlineButton(this, "CoralBricks API 키로 연결", UiKit.CORAL, UiKit.OUTLINE);
            apiKey.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    accountsSheet.dismiss();
                    showCoralApiKeyDialog();
                }
            });
            LinearLayout.LayoutParams akp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            akp.topMargin = UiKit.dp(9);
            card.addView(apiKey, akp);
        }
        return card;
    }

    private void showCoralApiKeyDialog() {
        final Dialog d = newSheet();
        LinearLayout sheet = UiKit.column(this);
        sheet.setBackground(UiKit.topRounded(UiKit.PAPER, 30f));
        sheet.setPadding(UiKit.dp(22), UiKit.dp(12), UiKit.dp(22), UiKit.dp(20));
        sheet.addView(grabber());
        sheet.addView(UiKit.bold(this, "CORALBRICKS · API KEY", 10f, UiKit.CORAL));
        TextView title = UiKit.bold(this, "CoralBricks API 키 연결", 21, UiKit.TEXT);
        LinearLayout.LayoutParams tlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = UiKit.dp(8);
        sheet.addView(title, tlp);
        TextView desc = UiKit.text(this, "CoralBricks 콘솔에서 발급한 cb_… 또는 이전 ak_… 형식의 키를 입력하세요. 키는 검증 후 Android Keystore로 암호화되어 이 기기에만 저장되며, OAuth 연결과 같은 계정 카드에 표시됩니다.", 13.1f, UiKit.MUTED);
        desc.setLineSpacing(UiKit.dpF(4), 1.0f);
        LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = UiKit.dp(10);
        sheet.addView(desc, dlp);
        final EditText edit = new EditText(this);
        edit.setHint("cb_…"); edit.setTextColor(UiKit.TEXT); edit.setHintTextColor(UiKit.DIM);
        edit.setTypeface(UiKit.regularTypeface()); edit.setSingleLine(true);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        edit.setBackground(UiKit.roundedStroke(UiKit.SURFACE_2, UiKit.OUTLINE, 18f, 1.2f));
        edit.setPadding(UiKit.dp(15), UiKit.dp(13), UiKit.dp(15), UiKit.dp(13));
        LinearLayout.LayoutParams elp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = UiKit.dp(14);
        sheet.addView(edit, elp);
        final TextView status = UiKit.text(this, "새 키는 활성화까지 수십 초 걸릴 수 있습니다.", 11.5f, UiKit.MUTED);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = UiKit.dp(12);
        sheet.addView(status, slp);
        LinearLayout buttons = UiKit.row(this);
        final TextView ok = UiKit.primaryButton(this, "키 확인 후 연결", UiKit.CORAL);
        ok.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            final String key = edit.getText() == null ? "" : edit.getText().toString().trim();
            if (key.isEmpty()) { toast("CoralBricks API 키를 입력하세요."); return; }
            if (key.length() < 16 || !(key.startsWith("cb_") || key.startsWith("ak_"))) {
                status.setTextColor(UiKit.ERROR); status.setText("⚠ cb_ 또는 ak_ 형식의 CoralBricks 키를 입력하세요."); return;
            }
            ok.setEnabled(false); ok.setAlpha(0.55f);
            status.setTextColor(UiKit.MUTED); status.setText("키를 확인하고 사용 가능한 모델을 불러오는 중…");
            app.io.execute(new Runnable() { @Override public void run() {
                List<ModelInfo> models = null; Throwable failure = null;
                try { models = verifyCoralKey(key); } catch (Throwable t) { failure = t; }
                final List<ModelInfo> finalModels = models; final Throwable err = failure;
                app.main.post(new Runnable() { @Override public void run() {
                    if (err != null) {
                        ok.setEnabled(true); ok.setAlpha(1f);
                        status.setTextColor(UiKit.ERROR); status.setText("⚠ 키를 확인하지 못했습니다: " + friendlyAuthError(err)); return;
                    }
                    try { app.accounts.saveCoral(new CoralSession(key, System.currentTimeMillis())); }
                    catch (Throwable t) { ok.setEnabled(true); ok.setAlpha(1f); status.setTextColor(UiKit.ERROR); status.setText("⚠ " + friendlyAuthError(t)); return; }
                    coralGeneration++; coralLoading = false; coralModels.clear();
                    if (finalModels != null) coralModels.addAll(finalModels);
                    prefs.edit().putString("models_coral", ModelCache.encode(coralModels)).apply();
                    resolveSelection(P_CORAL);
                    if (d.isShowing()) d.dismiss();
                    updateTabs(); updateModelChip(); updateEffortChip(); updateComposer(); renderConversation();
                    toast("CoralBricks API 키 연결 완료");
                }});
            }});
        }});
        buttons.addView(ok, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cancel = UiKit.outlineButton(this, "취소", UiKit.TEXT, UiKit.OUTLINE);
        cancel.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); } });
        LinearLayout.LayoutParams clp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = UiKit.dp(10);
        buttons.addView(cancel, clp);
        LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = UiKit.dp(16);
        sheet.addView(buttons, blp);
        showSheet(d, sheet);
    }

    private LinearLayout buildRouterAccountCard(final Dialog accountsSheet) {
        final AppModels.RouterSession session = app.accounts.getRouter();
        boolean signed = session != null;
        LinearLayout card = UiKit.column(this);
        card.setPadding(UiKit.dp(17), UiKit.dp(16), UiKit.dp(17), UiKit.dp(16));
        card.setBackground(UiKit.roundedStroke(UiKit.LAVENDER, UiKit.blend(UiKit.PRIMARY, Color.WHITE, 0.55f), 24f, 1.2f));
        LinearLayout header = UiKit.row(this);
        TextView tile = UiKit.bold(this, "✦", 16, UiKit.PRIMARY_INK);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(UiKit.rounded(UiKit.PAPER, 13f));
        LinearLayout.LayoutParams tlp = UiKit.lp(UiKit.dp(37), UiKit.dp(37)); tlp.rightMargin = UiKit.dp(10);
        header.addView(tile, tlp);
        header.addView(UiKit.bold(this, "OpenRouter", 16.5f, UiKit.TEXT), UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(connectionBadge(signed ? "연결됨" : "연결 안 됨", signed, UiKit.PRIMARY_INK, false));
        card.addView(header);
        if (signed) {
            String kind = "api_key".equals(session.authKind) ? "API 키 연결 · Keystore 암호화 저장" : "공식 OAuth PKCE 연결 · 사용자 소유 키";
            TextView desc = UiKit.text(this, kind + "\n통합 모델 라우터 · 사용자 크레딧으로 과금", 12, UiKit.MUTED);
            LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); dlp.topMargin = UiKit.dp(10);
            card.addView(desc, dlp);
            TextView logout = UiKit.outlineButton(this, "로그아웃", UiKit.ERROR, UiKit.OUTLINE);
            logout.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { confirmLogoutRouter(accountsSheet); } });
            LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); blp.topMargin = UiKit.dp(12);
            card.addView(logout, blp);
        } else {
            TextView desc = UiKit.text(this, "공식 OAuth PKCE 로그인과 일반 API 키 입력을 모두 지원합니다.", 12, UiKit.MUTED);
            LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); dlp.topMargin = UiKit.dp(10);
            card.addView(desc, dlp);
            LinearLayout buttons = UiKit.row(this);
            TextView oauth = UiKit.primaryButton(this, "OAuth 로그인", UiKit.PRIMARY);
            oauth.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { accountsSheet.dismiss(); startRouterOAuth(); } });
            buttons.addView(oauth, UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView key = UiKit.outlineButton(this, "API 키 입력", UiKit.PRIMARY_INK, UiKit.OUTLINE);
            key.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { accountsSheet.dismiss(); showRouterApiKeyDialog(); } });
            LinearLayout.LayoutParams klp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); klp.leftMargin = UiKit.dp(9);
            buttons.addView(key, klp);
            LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); blp.topMargin = UiKit.dp(13);
            card.addView(buttons, blp);
        }
        return card;
    }

    private void confirmLogoutRouter(final Dialog accountsSheet) {
        new AlertDialog.Builder(this).setTitle("OpenRouter 연결 해제")
                .setMessage("이 기기에 저장된 OpenRouter 자격 증명과 OpenRouter 대화 기록을 삭제합니다. OAuth 키나 API 키 자체는 openrouter.ai 설정에서 폐기할 수 있습니다.")
                .setNegativeButton("취소", null)
                .setPositiveButton("로그아웃", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) { accountsSheet.dismiss(); logoutRouter(); } }).show();
    }

    private void logoutRouter() {
        if (streaming) { toast("응답 생성 중에는 로그아웃할 수 없습니다."); return; }
        app.accounts.clearRouter();
        routerGeneration++; routerLoading = false; routerModels.clear(); routerSelected = null;
        prefs.edit().remove("models_openrouter").remove("model_openrouter").remove("effort_openrouter").putString("conv_openrouter", UUID.randomUUID().toString()).apply();
        app.accounts.deleteConversationsForProvider(P_OPENROUTER, null);
        routerMessages.clear(); if (P_OPENROUTER.equals(currentProvider)) { beginDraft(); renderConversation(); }
        if (isRouter()) renderConversation();
        updateTabs(); updateModelChip(); updateEffortChip(); updateComposer();
        toast("OpenRouter 연결을 해제했습니다.");
    }

    private LinearLayout buildOpenCodeAccountCard(final Dialog accountsSheet) {
        boolean signed = app.hasOpenCode();
        final int accent = UiKit.TEAL;
        LinearLayout card = UiKit.column(this);
        card.setPadding(UiKit.dp(17), UiKit.dp(16), UiKit.dp(17), UiKit.dp(16));
        card.setBackground(UiKit.roundedStroke(UiKit.TEAL_SOFT, UiKit.blend(accent, Color.WHITE, 0.62f), 24f, 1.2f));
        card.setElevation(UiKit.dpF(1.5f));

        LinearLayout header = UiKit.row(this);
        TextView tile = providerTile(true, 37);
        LinearLayout.LayoutParams tileLp = UiKit.lp(UiKit.dp(37), UiKit.dp(37));
        tileLp.rightMargin = UiKit.dp(10);
        header.addView(tile, tileLp);
        header.addView(UiKit.bold(this, "OpenCode GO", 16.5f, UiKit.TEXT), UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final OpenCodeSession signedSession = app.accounts.getOpenCode();
        final TextView badge = connectionBadge(signed ? "연결됨" : "연결 안 됨", signed, accent, true);
        header.addView(badge);
        card.addView(header);

        if (signed && signedSession != null) {
            TextView desc = UiKit.text(this, "워크스페이스 · " + signedSession.orgName + "\nOAuth 기기 승인 완료 · 토큰 자동 갱신", 12, UiKit.MUTED);
            desc.setLineSpacing(UiKit.dpF(3.5f), 1.0f);
            LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = UiKit.dp(9);
            card.addView(desc, dlp);
            final LinearLayout usageBox = UiKit.column(this);
            TextView loading = UiKit.text(this, "사용량을 불러오는 중…", 12.2f, UiKit.MUTED);
            usageBox.addView(loading);
            LinearLayout.LayoutParams ulp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ulp.topMargin = UiKit.dp(11);
            card.addView(usageBox, ulp);
            TextView logout = UiKit.outlineButton(this, "로그아웃", UiKit.ERROR, UiKit.OUTLINE);
            logout.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { confirmLogoutOpenCode(accountsSheet); }
            });
            LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = UiKit.dp(12);
            card.addView(logout, blp);

            app.io.execute(new Runnable() {
                @Override public void run() {
                    UsageInfo usage = null;
                    Throwable failure = null;
                    try {
                        String token = app.freshOpenCodeToken();
                        OpenCodeSession current = app.accounts.getOpenCode();
                        if (current == null) throw new ApiException("OpenCode 로그인이 필요합니다.", 401, "login_required");
                        usage = OpenCodeApi.fetchUsage(token, current.orgId);
                    } catch (Throwable t) {
                        failure = t;
                    }
                    final UsageInfo forUi = usage;
                    final Throwable err = failure;
                    app.main.post(new Runnable() {
                        @Override public void run() {
                            if (!accountsSheet.isShowing()) return;
                            if (!app.hasOpenCode()) {
                                badge.setText("연결 안 됨");
                                badge.setTextColor(UiKit.MUTED);
                                badge.setBackground(UiKit.rounded(UiKit.SURFACE_3, 14f));
                                badge.setElevation(0f);
                                updateTabs();
                                updateModelChip();
                            }
                            populateUsage(usageBox, forUi, err);
                        }
                    });
                }
            });
        } else {
            TextView desc = UiKit.text(this, "OpenCode Console 기기 코드(OAuth Device Flow)로 승인합니다. 비밀번호나 API 키를 이 앱에 입력하지 않습니다.", 12.5f, UiKit.MUTED);
            desc.setLineSpacing(UiKit.dpF(3.5f), 1.0f);
            LinearLayout.LayoutParams dlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = UiKit.dp(10);
            card.addView(desc, dlp);
            TextView login = UiKit.primaryButton(this, "OpenCode로 로그인", accent);
            login.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    accountsSheet.dismiss();
                    startOpenCodeLogin();
                }
            });
            LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = UiKit.dp(14);
            card.addView(login, blp);
        }
        return card;
    }

    private void populateUsage(LinearLayout box, UsageInfo info, Throwable error) {
        box.removeAllViews();
        if (error != null || info == null) {
            String message;
            if (error instanceof ApiException && ((ApiException) error).status == 403) {
                message = "이 워크스페이스에서 활성 OpenCode GO 구독을 확인하지 못했습니다.";
            } else {
                message = "사용량을 불러오지 못했습니다. " + shorten(friendlyError(error == null ? new IOException("no data") : error), 220);
            }
            TextView tv = UiKit.text(this, message, 12, UiKit.MUTED);
            tv.setLineSpacing(UiKit.dpF(3), 1.0f);
            box.addView(tv);
            return;
        }
        for (int i = 0; i < info.meters.size(); i++) {
            UsageMeter m = info.meters.get(i);
            LinearLayout top = UiKit.row(this);
            top.addView(UiKit.medium(this, m.label, 12.5f, UiKit.TEXT), UiKit.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(UiKit.medium(this, formatPercent(m.percent), 12.5f, UiKit.TEAL));
            box.addView(top, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(1000);
            bar.setProgress(Math.round((float) m.percent * 10f));
            bar.setProgressTintList(ColorStateList.valueOf(UiKit.blend(UiKit.MINT_START, UiKit.TEAL, 0.32f)));
            bar.setProgressBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#D4EFE8")));
            LinearLayout.LayoutParams blp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(7));
            blp.topMargin = UiKit.dp(6);
            box.addView(bar, blp);

            String reset = formatReset(m.resetsAt);
            if (!reset.isEmpty()) {
                TextView resetView = UiKit.text(this, reset, 10.8f, UiKit.MUTED);
                LinearLayout.LayoutParams rlp = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.topMargin = UiKit.dp(4);
                if (i == info.meters.size() - 1) rlp.bottomMargin = UiKit.dp(0);
                box.addView(resetView, rlp);
            }
            if (i < info.meters.size() - 1) {
                View gap = new View(this);
                gap.setLayoutParams(UiKit.lp(1, UiKit.dp(11)));
                box.addView(gap);
            }
        }
    }

    private String formatCoralQuota(CoralQuota q) {
        StringBuilder sb = new StringBuilder();
        if (q.plan != null && !q.plan.isEmpty()) {
            sb.append("구독 플랜 ").append(q.plan);
            if (q.status != null && !q.status.isEmpty()) sb.append(" · ").append(q.status);
            if (q.tokensRemaining > 0) {
                sb.append("\n토큰 ").append(compactNumber(q.tokensRemaining)).append(" 남음");
            }
            String until = formatDateOnly(q.periodEnd);
            if (!until.isEmpty()) sb.append(" · ").append(until).append("까지");
        }
        if (q.balance > 0 || sb.length() == 0) {
            if (sb.length() > 0) sb.append("\n");
            sb.append("크레딧 $").append(String.format(Locale.US, "%.2f", q.balance));
            if (q.pendingCents > 0) sb.append(" · 정산 대기 ").append(String.format(Locale.US, "$%.2f", q.pendingCents / 100.0));
        }
        return sb.length() == 0 ? "연결된 플랜 정보가 없습니다." : sb.toString();
    }

    private String compactNumber(long n) {
        if (n >= 1_000_000_000L) return String.format(Locale.US, "%.1fB", n / 1_000_000_000.0);
        if (n >= 1_000_000L) return String.format(Locale.US, "%.1fM", n / 1_000_000.0);
        if (n >= 1_000L) return String.format(Locale.US, "%.1fK", n / 1000.0);
        return String.valueOf(n);
    }

    private String formatPercent(double p) {
        if (p >= 10 || Math.abs(p - Math.rint(p)) < 0.05) return String.format(Locale.US, "%.0f%%", p);
        return String.format(Locale.US, "%.1f%%", p);
    }

    private String formatDateOnly(String iso) {
        if (iso == null || iso.trim().isEmpty()) return "";
        try {
            return DateTimeFormatter.ofPattern("yyyy.MM.dd", Locale.KOREA).withZone(ZoneId.systemDefault()).format(Instant.parse(iso.trim()));
        } catch (Exception e) {
            return "";
        }
    }

    private String formatReset(String iso) {
        if (iso == null || iso.trim().isEmpty()) return "";
        try {
            return "리셋 " + DateTimeFormatter.ofPattern("M/d HH:mm", Locale.KOREA).withZone(ZoneId.systemDefault()).format(Instant.parse(iso.trim()));
        } catch (Exception e) {
            return "";
        }
    }

    private void confirmLogoutCoral(final Dialog accountsSheet) {
        new AlertDialog.Builder(this)
                .setTitle("CoralBricks 연결 해제")
                .setMessage("이 기기에 저장된 CoralBricks 기기 키와 CoralBricks 대화 기록을 삭제합니다. 필요하면 CoralBricks 콘솔에서도 해당 기기 키를 폐기할 수 있습니다.")
                .setNegativeButton("취소", null)
                .setPositiveButton("로그아웃", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        accountsSheet.dismiss();
                        logoutCoral();
                    }
                }).show();
    }

    private void logoutCoral() {
        if (streaming) {
            toast("응답 생성 중에는 로그아웃할 수 없습니다.");
            return;
        }
        app.accounts.clearCoral();
        coralGeneration++;
        coralLoading = false;
        coralModels.clear();
        coralSelected = null;
        prefs.edit().remove("models_coral").remove("model_coral")
                .putString("conv_coral", UUID.randomUUID().toString()).apply();
        coralMessages.clear(); app.accounts.deleteConversationsForProvider(P_CORAL, null); if (P_CORAL.equals(currentProvider)) { beginDraft(); renderConversation(); }
        if (P_CORAL.equals(currentProvider)) renderConversation();
        updateTabs();
        updateModelChip();
        updateComposer();
        toast("CoralBricks 연결을 해제했습니다.");
    }

    private void confirmLogoutOpenCode(final Dialog accountsSheet) {
        new AlertDialog.Builder(this)
                .setTitle("OpenCode 연결 해제")
                .setMessage("이 기기에 저장된 OpenCode OAuth 토큰을 서버에서 해지하고 OpenCode 대화 기록을 삭제합니다.")
                .setNegativeButton("취소", null)
                .setPositiveButton("로그아웃", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        accountsSheet.dismiss();
                        logoutOpenCode();
                    }
                }).show();
    }

    private void logoutOpenCode() {
        if (streaming) {
            toast("응답 생성 중에는 로그아웃할 수 없습니다.");
            return;
        }
        final OpenCodeSession old = app.accounts.getOpenCode();
        app.accounts.clearOpenCode();
        openGeneration++;
        openLoading = false;
        openModels.clear();
        openSelected = null;
        prefs.edit().remove("models_opencode").remove("model_opencode")
                .putString("conv_opencode", UUID.randomUUID().toString()).apply();
        openMessages.clear(); app.accounts.deleteConversationsForProvider(P_OPENCODE, null); if (P_OPENCODE.equals(currentProvider)) { beginDraft(); renderConversation(); }
        updateTabs();
        updateModelChip();
        updateComposer();
        if (old != null) {
            app.io.execute(new Runnable() {
                @Override public void run() {
                    try {
                        OpenCodeApi.revoke(old.clientId, old.accessToken, old.refreshToken);
                    } catch (Throwable ignored) {}
                }
            });
        }
        prefs.edit().remove("effort_opencode").apply();
        if (P_OPENCODE.equals(currentProvider)) renderConversation();
        updateTabs();
        updateModelChip();
        updateComposer();
        toast("OpenCode 연결을 해제했습니다.");
    }
}
