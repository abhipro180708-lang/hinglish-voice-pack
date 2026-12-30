package com.abhipro.texttomyvoice;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final String PREFS_NAME = "text_to_my_voice_prefs";
    private static final String KEY_SERVER_URL = "server_url";
    private static final String LATEST_WAV_NAME = "my_voice_latest.wav";
    private static final String COLAB_URL =
            "https://colab.research.google.com/github/abhipro180708-lang/hinglish-voice-pack/blob/main/youtube_voiceover_colab.ipynb";

    private TextView statusPill;
    private Button btnModeClone;
    private Button btnModeOffline;
    private LinearLayout serverCard;
    private EditText editServerUrl;
    private Button btnTestConnection;
    private TextView serverStatusText;
    private EditText editScript;
    private TextView charCount;
    private LinearLayout styleRow;
    private EditText editStyle;
    private TextView offlineNotice;
    private Button btnGenerate;
    private LinearLayout progressRow;
    private TextView progressText;
    private LinearLayout playerCard;
    private TextView playerTitle;
    private Button btnPlayPause;
    private SeekBar seekBar;
    private TextView timeText;
    private Button btnSave;
    private Button btnShare;

    private boolean isCloneMode = true;
    private boolean isGenerating = false;
    private SharedPreferences prefs;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private MediaPlayer mediaPlayer;
    private File currentWavFile;
    private TextToSpeech phoneTts;
    private boolean phoneTtsReady = false;

    private final Runnable seekUpdater = new Runnable() {
        @Override
        public void run() {
            if (mediaPlayer != null && mediaPlayer.isPlaying()) {
                int pos = mediaPlayer.getCurrentPosition();
                int dur = Math.max(mediaPlayer.getDuration(), 1);
                seekBar.setProgress(pos);
                timeText.setText(formatMs(pos) + " / " + formatMs(dur));
                mainHandler.postDelayed(this, 250);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        currentWavFile = new File(getCacheDir(), LATEST_WAV_NAME);

        bindViews();
        loadSavedSettings();
        initPhoneTts();
        setupListeners();

        // Silently test saved server URL on startup if present
        String saved = editServerUrl.getText().toString().trim();
        if (!saved.isEmpty()) {
            testServerConnection(saved, false);
        }
    }

    private void bindViews() {
        statusPill = findViewById(R.id.statusPill);
        btnModeClone = findViewById(R.id.btnModeClone);
        btnModeOffline = findViewById(R.id.btnModeOffline);
        serverCard = findViewById(R.id.serverCard);
        editServerUrl = findViewById(R.id.editServerUrl);
        btnTestConnection = findViewById(R.id.btnTestConnection);
        serverStatusText = findViewById(R.id.serverStatusText);
        editScript = findViewById(R.id.editScript);
        charCount = findViewById(R.id.charCount);
        styleRow = findViewById(R.id.styleRow);
        editStyle = findViewById(R.id.editStyle);
        offlineNotice = findViewById(R.id.offlineNotice);
        btnGenerate = findViewById(R.id.btnGenerate);
        progressRow = findViewById(R.id.progressRow);
        progressText = findViewById(R.id.progressText);
        playerCard = findViewById(R.id.playerCard);
        playerTitle = findViewById(R.id.playerTitle);
        btnPlayPause = findViewById(R.id.btnPlayPause);
        seekBar = findViewById(R.id.seekBar);
        timeText = findViewById(R.id.timeText);
        btnSave = findViewById(R.id.btnSave);
        btnShare = findViewById(R.id.btnShare);
    }

    private void loadSavedSettings() {
        String url = prefs.getString(KEY_SERVER_URL, "");
        editServerUrl.setText(url);
    }

    private void initPhoneTts() {
        phoneTts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                Locale hi = new Locale("hi", "IN");
                int res = phoneTts.setLanguage(hi);
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    phoneTts.setLanguage(new Locale("en", "IN"));
                }
                phoneTtsReady = true;
            }
        });
    }

    private void setupListeners() {
        btnModeClone.setOnClickListener(v -> switchMode(true));
        btnModeOffline.setOnClickListener(v -> switchMode(false));

        findViewById(R.id.btnOpenColab).setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(COLAB_URL));
            startActivity(intent);
        });

        btnTestConnection.setOnClickListener(v -> {
            String url = normalizeUrl(editServerUrl.getText().toString());
            if (url.isEmpty()) {
                toast("Pehle Colab Step 6 ka link paste karein.");
                return;
            }
            editServerUrl.setText(url);
            prefs.edit().putString(KEY_SERVER_URL, url).apply();
            testServerConnection(url, true);
        });

        findViewById(R.id.btnPaste).setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip()) {
                ClipData clip = cm.getPrimaryClip();
                if (clip != null && clip.getItemCount() > 0 && clip.getItemAt(0).coerceToText(this) != null) {
                    editScript.setText(clip.getItemAt(0).coerceToText(this).toString());
                    editScript.setSelection(editScript.getText().length());
                }
            }
        });

        findViewById(R.id.btnClear).setOnClickListener(v -> editScript.setText(""));

        editScript.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                charCount.setText(s.length() + " characters");
            }
            @Override
            public void afterTextChanged(Editable s) {}
        });

        btnGenerate.setOnClickListener(v -> onGenerateClicked());
        btnPlayPause.setOnClickListener(v -> togglePlayPause());
        btnSave.setOnClickListener(v -> saveAudioToMusic());
        btnShare.setOnClickListener(v -> shareAudio());

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser && mediaPlayer != null) {
                    mediaPlayer.seekTo(progress);
                    timeText.setText(formatMs(progress) + " / " + formatMs(mediaPlayer.getDuration()));
                }
            }
            @Override
            public void onStartTrackingTouch(SeekBar bar) {}
            @Override
            public void onStopTrackingTouch(SeekBar bar) {}
        });
    }

    private void switchMode(boolean cloneMode) {
        isCloneMode = cloneMode;
        if (cloneMode) {
            btnModeClone.setBackgroundResource(R.drawable.bg_btn_primary);
            btnModeClone.setTextColor(Color.WHITE);
            btnModeOffline.setBackgroundColor(Color.TRANSPARENT);
            btnModeOffline.setTextColor(Color.parseColor("#9CA3AF"));
            serverCard.setVisibility(View.VISIBLE);
            styleRow.setVisibility(View.VISIBLE);
            offlineNotice.setVisibility(View.GONE);
            btnGenerate.setText("Generate My Voice");
            setStatusPill("● Setup", "#FBBF24");
            String url = normalizeUrl(editServerUrl.getText().toString());
            if (!url.isEmpty()) {
                testServerConnection(url, false);
            }
        } else {
            btnModeOffline.setBackgroundResource(R.drawable.bg_btn_primary);
            btnModeOffline.setTextColor(Color.WHITE);
            btnModeClone.setBackgroundColor(Color.TRANSPARENT);
            btnModeClone.setTextColor(Color.parseColor("#9CA3AF"));
            serverCard.setVisibility(View.GONE);
            styleRow.setVisibility(View.GONE);
            offlineNotice.setVisibility(View.VISIBLE);
            btnGenerate.setText("Generate Offline Voice");
            setStatusPill("● Offline TTS", "#60A5FA");
        }
    }

    private void setStatusPill(String text, String colorHex) {
        statusPill.setText(text);
        statusPill.setTextColor(Color.parseColor(colorHex));
    }

    private String normalizeUrl(String raw) {
        String s = raw == null ? "" : raw.trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    private void testServerConnection(String baseUrl, boolean showToast) {
        serverStatusText.setText("Testing connection...");
        serverStatusText.setTextColor(Color.parseColor("#C7D2FE"));

        executor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(baseUrl + "/api/health");
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setRequestProperty("ngrok-skip-browser-warning", "true");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                int code = conn.getResponseCode();
                if (code == 200) {
                    String body = readStream(conn.getInputStream());
                    JSONObject obj = new JSONObject(body);
                    boolean voiceReady = obj.optBoolean("voice_ready", false);
                    String engine = obj.optString("engine", "VoxCPM2");
                    mainHandler.post(() -> {
                        if (voiceReady) {
                            serverStatusText.setText("Connected • " + engine + " Ready");
                            serverStatusText.setTextColor(Color.parseColor("#22C55E"));
                            if (isCloneMode) setStatusPill("● Connected", "#22C55E");
                            if (showToast) toast("Server connected! Voice ready hai.");
                        } else {
                            serverStatusText.setText("Connected, par Step 3 (voice upload) baaki hai");
                            serverStatusText.setTextColor(Color.parseColor("#FBBF24"));
                            if (isCloneMode) setStatusPill("● No Voice", "#FBBF24");
                            if (showToast) toast("Colab mein Step 3 run karke voice upload karein.");
                        }
                    });
                } else {
                    mainHandler.post(() -> {
                        serverStatusText.setText("Server response: HTTP " + code);
                        serverStatusText.setTextColor(Color.parseColor("#EF4444"));
                        if (isCloneMode) setStatusPill("● Offline", "#EF4444");
                    });
                }
            } catch (Exception e) {
                mainHandler.post(() -> {
                    serverStatusText.setText("Connect nahi hua — check Colab tab open hai ya nahi");
                    serverStatusText.setTextColor(Color.parseColor("#EF4444"));
                    if (isCloneMode) setStatusPill("● Offline", "#EF4444");
                    if (showToast) toast("Connection failed: " + e.getMessage());
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private void onGenerateClicked() {
        if (isGenerating) return;

        String script = editScript.getText().toString().trim();
        if (script.isEmpty()) {
            toast("Pehle text likhein!");
            return;
        }

        if (isCloneMode) {
            String baseUrl = normalizeUrl(editServerUrl.getText().toString());
            if (baseUrl.isEmpty()) {
                toast("Pehle Colab Step 6 ka link paste karein (ya 'Offline Phone TTS' use karein).");
                return;
            }
            prefs.edit().putString(KEY_SERVER_URL, baseUrl).apply();
            generateFromColab(baseUrl, script, editStyle.getText().toString().trim());
        } else {
            generateOfflinePhoneTts(script);
        }
    }

    private void setBusy(boolean busy, String message) {
        isGenerating = busy;
        btnGenerate.setEnabled(!busy);
        btnGenerate.setAlpha(busy ? 0.6f : 1.0f);
        progressRow.setVisibility(busy ? View.VISIBLE : View.GONE);
        if (message != null) {
            progressText.setText(message);
        }
    }

    private void generateFromColab(String baseUrl, String script, String style) {
        setBusy(true, "Aapki real voice generate ho rahi hai...");
        stopPlayback();

        executor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(baseUrl + "/api/tts");
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(180000);
                conn.setDoOutput(true);
                conn.setRequestProperty("ngrok-skip-browser-warning", "true");
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");

                JSONObject payload = new JSONObject();
                payload.put("text", script);
                payload.put("style", style);
                payload.put("mode", "controllable");

                try (OutputStream os = conn.getOutputStream()) {
                    os.write(payload.toString().getBytes(StandardCharsets.UTF_8));
                    os.flush();
                }

                int code = conn.getResponseCode();
                if (code == 200) {
                    File tmpFile = new File(getCacheDir(), "tmp_" + LATEST_WAV_NAME);
                    try (InputStream is = conn.getInputStream();
                         FileOutputStream fos = new FileOutputStream(tmpFile)) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = is.read(buf)) != -1) {
                            fos.write(buf, 0, n);
                        }
                    }
                    if (currentWavFile.exists()) {
                        currentWavFile.delete();
                    }
                    if (!tmpFile.renameTo(currentWavFile)) {
                        copyFile(tmpFile, currentWavFile);
                        tmpFile.delete();
                    }

                    mainHandler.post(() -> {
                        setBusy(false, null);
                        setStatusPill("● Connected", "#22C55E");
                        showPlayerAndPlay("My Real Voice Ready (48kHz WAV)");
                    });
                } else {
                    String err = conn.getErrorStream() != null ? readStream(conn.getErrorStream()) : ("HTTP " + code);
                    mainHandler.post(() -> {
                        setBusy(false, null);
                        toast("Server error (" + code + "): " + err);
                    });
                }
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setBusy(false, null);
                    setStatusPill("● Offline", "#EF4444");
                    toast("Error: " + e.getMessage());
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private void generateOfflinePhoneTts(String script) {
        if (!phoneTtsReady || phoneTts == null) {
            toast("Phone TTS abhi ready ho raha hai, 2 second baad try karein.");
            return;
        }
        setBusy(true, "Offline phone voice ban rahi hai...");
        stopPlayback();

        String utteranceId = "utt_" + System.currentTimeMillis();
        phoneTts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String id) {}

            @Override
            public void onDone(String id) {
                if (utteranceId.equals(id)) {
                    mainHandler.post(() -> {
                        setBusy(false, null);
                        showPlayerAndPlay("Offline Phone Voice Ready");
                    });
                }
            }

            @Override
            public void onError(String id) {
                if (utteranceId.equals(id)) {
                    mainHandler.post(() -> {
                        setBusy(false, null);
                        toast("Offline TTS error. Check Google Speech Services.");
                    });
                }
            }
        });

        int res = phoneTts.synthesizeToFile(script, null, currentWavFile, utteranceId);
        if (res != TextToSpeech.SUCCESS) {
            setBusy(false, null);
            toast("Audio generate nahi ho paaya.");
        }
    }

    private void showPlayerAndPlay(String title) {
        playerTitle.setText(title);
        playerCard.setVisibility(View.VISIBLE);
        try {
            stopPlayback();
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(currentWavFile.getAbsolutePath());
            mediaPlayer.prepare();
            int dur = mediaPlayer.getDuration();
            seekBar.setMax(Math.max(dur, 1));
            seekBar.setProgress(0);
            timeText.setText("00:00 / " + formatMs(dur));
            mediaPlayer.setOnCompletionListener(mp -> {
                btnPlayPause.setText("Play");
                seekBar.setProgress(0);
                timeText.setText("00:00 / " + formatMs(mp.getDuration()));
                mainHandler.removeCallbacks(seekUpdater);
            });
            mediaPlayer.start();
            btnPlayPause.setText("Pause");
            mainHandler.post(seekUpdater);
        } catch (Exception e) {
            toast("Audio play karne mein error: " + e.getMessage());
        }
    }

    private void togglePlayPause() {
        if (mediaPlayer == null) {
            if (currentWavFile.exists()) {
                showPlayerAndPlay(playerTitle.getText().toString());
            }
            return;
        }
        if (mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
            btnPlayPause.setText("Play");
            mainHandler.removeCallbacks(seekUpdater);
        } else {
            mediaPlayer.start();
            btnPlayPause.setText("Pause");
            mainHandler.post(seekUpdater);
        }
    }

    private void stopPlayback() {
        mainHandler.removeCallbacks(seekUpdater);
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) mediaPlayer.stop();
                mediaPlayer.release();
            } catch (Exception ignored) {}
            mediaPlayer = null;
        }
        btnPlayPause.setText("Play");
    }

    private void saveAudioToMusic() {
        if (!currentWavFile.exists()) {
            toast("Pehle audio generate karein.");
            return;
        }
        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String fileName = "my_voice_" + ts + ".wav";
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentResolver resolver = getContentResolver();
                ContentValues values = new ContentValues();
                values.put(MediaStore.Audio.Media.DISPLAY_NAME, fileName);
                values.put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav");
                values.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/TextToMyVoice");
                values.put(MediaStore.Audio.Media.IS_PENDING, 1);
                Uri uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values);
                if (uri == null) throw new Exception("MediaStore insert failed");
                try (OutputStream os = resolver.openOutputStream(uri);
                     FileInputStream fis = new FileInputStream(currentWavFile)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = fis.read(buf)) != -1) {
                        os.write(buf, 0, n);
                    }
                }
                values.clear();
                values.put(MediaStore.Audio.Media.IS_PENDING, 0);
                resolver.update(uri, values, null, null);
            } else {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "TextToMyVoice");
                if (!dir.exists() && !dir.mkdirs()) {
                    dir = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
                }
                if (dir == null) throw new Exception("Storage unavailable");
                try {
                    copyFile(currentWavFile, new File(dir, fileName));
                } catch (Exception legacyErr) {
                    File appDir = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
                    if (appDir == null) throw legacyErr;
                    if (!appDir.exists()) appDir.mkdirs();
                    copyFile(currentWavFile, new File(appDir, fileName));
                }
            }
            toast("Saved! Music/TextToMyVoice/" + fileName);
        } catch (Exception e) {
            toast("Save error: " + e.getMessage());
        }
    }

    private void shareAudio() {
        if (!currentWavFile.exists()) {
            toast("Pehle audio generate karein.");
            return;
        }
        Uri uri = WavFileProvider.uriFor(LATEST_WAV_NAME);
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("audio/wav");
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(intent, "Share Audio to CapCut / VN / WhatsApp"));
    }

    private static String readStream(InputStream is) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    private static void copyFile(File src, File dst) throws Exception {
        try (FileInputStream fis = new FileInputStream(src);
             FileOutputStream fos = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) != -1) {
                fos.write(buf, 0, n);
            }
        }
    }

    private static String formatMs(int ms) {
        int sec = Math.max(0, ms / 1000);
        return String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onDestroy() {
        stopPlayback();
        if (phoneTts != null) {
            phoneTts.stop();
            phoneTts.shutdown();
        }
        executor.shutdownNow();
        super.onDestroy();
    }
}
