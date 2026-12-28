package io.codex.phonemic;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.BroadcastReceiver;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.Insets;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

public class MainActivity extends Activity {
    private static final int MIC_PERMISSION = 41;
    private static final int NOTIFICATION_PERMISSION = 42;
    private static final int[] SAMPLE_RATES = {8000, 16000, 24000, 48000};
    private static final String[] RATE_LABELS = {
            "128 kb/s · economia de rede",
            "256 kb/s · equilibrado",
            "384 kb/s · voz detalhada",
            "768 kb/s · qualidade máxima"
    };
    private static final String[] SOURCE_LABELS = {
            "Microfone padrão",
            "Voz com processamento do sistema"
    };
    private static final int[] AUDIO_SOURCES = {1, 6}; // MIC, VOICE_RECOGNITION
    private static final String[] USE_LABELS = {
            "Celular como microfone",
            "Celular como fone do PC",
            "Microfone e fone ao mesmo tempo"
    };
    private static final String[] TRANSPORT_LABELS = {"Wi-Fi", "USB · cabo"};
    private static final String[] MODES = {"mic", "headphones", "both"};

    private EditText hostField;
    private EditText tokenField;
    private MaterialAutoCompleteTextView transportMenu;
    private MaterialAutoCompleteTextView useMenu;
    private TextView status;
    private TextView audioDescription;
    private TextView usbHelp;
    private SharedPreferences prefs;
    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { refreshStatus(); }
    };

    @Override protected void onStart() {
        super.onStart();
        ContextCompat.registerReceiver(this, stateReceiver, new IntentFilter(PhoneMicService.ACTION_STATE),
                ContextCompat.RECEIVER_NOT_EXPORTED);
        refreshStatus();
    }

    @Override protected void onStop() {
        unregisterReceiver(stateReceiver);
        super.onStop();
    }

    private void refreshStatus() {
        if (status == null) return;
        String state = PhoneMicService.connectionState;
        String label;
        switch (state) {
            case "connecting": label = "Conectando"; break;
            case "connected": label = "Conectado"; break;
            case "failed": label = "Falha na conexão. Confira o endereço e o servidor."; break;
            case "disconnected": label = "Desconectado"; break;
            default: label = "Pronto para conectar";
        }
        status.setText(UiText.t(label));
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        DynamicColors.applyToActivityIfAvailable(this);
        prefs = getSharedPreferences("phone-mic", MODE_PRIVATE);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(!dark);
        bars.setAppearanceLightNavigationBars(!dark);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(color(com.google.android.material.R.attr.colorSurface, 0xfff7f5fa));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(24), dp(20), dp(32));
        scroll.addView(page);

        TextView title = text("PhoneMic", 30, com.google.android.material.R.attr.colorOnSurface);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        page.addView(title);
        TextView subtitle = text("Microfone e fone do computador no celular", 15,
                com.google.android.material.R.attr.colorOnSurfaceVariant);
        addTop(page, subtitle, 4);

        MaterialCardView statusCard = card(com.google.android.material.R.attr.colorSecondaryContainer);
        LinearLayout statusContent = column();
        statusContent.setGravity(Gravity.CENTER_VERTICAL);
        TextView eyebrow = text("STATUS DA CONEXÃO", 12,
                com.google.android.material.R.attr.colorOnSecondaryContainer);
        eyebrow.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        statusContent.addView(eyebrow);
        status = text("Pronto para conectar", 18,
                com.google.android.material.R.attr.colorOnSecondaryContainer);
        status.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        addTop(statusContent, status, 5);
        statusContent.addView(text("O áudio permanece entre os seus dispositivos.", 13,
                com.google.android.material.R.attr.colorOnSecondaryContainer));
        statusCard.addView(statusContent);
        addTop(page, statusCard, 20);

        MaterialCardView connectionCard = card(surfaceContainerColor());
        LinearLayout connection = sectionContent(connectionCard, "Conectar ao computador");
        connection.addView(text("Escolha como o celular vai trabalhar e por qual conexão.", 14,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        useMenu = dropdown(USE_LABELS);
        int useIndex = Math.max(0, Math.min(prefs.getInt("use_mode", 0), USE_LABELS.length - 1));
        useMenu.setText(UiText.t(USE_LABELS[useIndex]), false);
        addTop(connection, dropdownLayout("Usar celular como", useMenu), 12);
        useMenu.setOnItemClickListener((parent, view, position, id) ->
                prefs.edit().putInt("use_mode", position).apply());
        transportMenu = dropdown(TRANSPORT_LABELS);
        int transportIndex = Math.max(0, Math.min(prefs.getInt("transport", 0), TRANSPORT_LABELS.length - 1));
        transportMenu.setText(UiText.t(TRANSPORT_LABELS[transportIndex]), false);
        addTop(connection, dropdownLayout("Conexão", transportMenu), 12);
        hostField = new TextInputEditText(this);
        hostField.setSingleLine(true);
        hostField.setHint("192.168.1.20:40123");
        hostField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        String savedAddress = prefs.getString("wifi_address", prefs.getString("address", ""));
        hostField.setText(transportIndex == 1 ? "127.0.0.1:40123" : savedAddress);
        hostField.setEnabled(transportIndex == 0);
        addTop(connection, textField("Endereço do computador", hostField), 12);
        transportMenu.setOnItemClickListener((parent, view, position, id) -> {
            if (position == 1) {
                String current = hostField.getText().toString().trim();
                if (!current.startsWith("127.0.0.1")) prefs.edit().putString("wifi_address", current).apply();
                hostField.setText("127.0.0.1:40123");
                hostField.setEnabled(false);
            } else {
                hostField.setEnabled(true);
                hostField.setText(prefs.getString("wifi_address", prefs.getString("address", "")));
            }
            usbHelp.setVisibility(position == 1 ? View.VISIBLE : View.GONE);
            prefs.edit().putInt("transport", position).apply();
        });
        usbHelp = text("USB usa Depuração USB e ADB reverso. No Linux, clique em Preparar USB antes de conectar.", 13,
                com.google.android.material.R.attr.colorOnSurfaceVariant);
        usbHelp.setVisibility(transportIndex == 1 ? View.VISIBLE : View.GONE);
        addTop(connection, usbHelp, 6);
        tokenField = new TextInputEditText(this);
        tokenField.setSingleLine(true);
        tokenField.setHint(UiText.t("Código de conexão"));
        tokenField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        tokenField.setText(prefs.getString("token", ""));
        addTop(connection, textField("Código da sessão", tokenField), 12);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton connect = new MaterialButton(this);
        connect.setText(UiText.t("Conectar"));
        connect.setOnClickListener(v -> requestOrStart());
        MaterialButton disconnect = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        disconnect.setText(UiText.t("Desconectar"));
        disconnect.setOnClickListener(v -> stopClient());
        LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(0, dp(52), 1f);
        buttonLp.topMargin = dp(14);
        buttonLp.rightMargin = dp(8);
        buttons.addView(connect, buttonLp);
        LinearLayout.LayoutParams disconnectLp = new LinearLayout.LayoutParams(0, dp(52), 1f);
        disconnectLp.topMargin = dp(14);
        disconnectLp.leftMargin = dp(8);
        buttons.addView(disconnect, disconnectLp);
        connection.addView(buttons);
        addTop(page, connectionCard, 14);

        MaterialCardView settingsCard = card(surfaceContainerColor());
        LinearLayout settings = sectionContent(settingsCard, "Configurações de áudio");
        settings.addView(text("Ajuste a qualidade e a captura para a sua rede e o seu microfone.", 14,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        int selectedRate = prefs.getInt("sample_rate", 16000);
        int rateIndex = rateIndex(selectedRate);
        MaterialAutoCompleteTextView rateMenu = dropdown(RATE_LABELS);
        rateMenu.setText(UiText.t(RATE_LABELS[rateIndex]), false);
        TextInputLayout rateLayout = dropdownLayout("Bitrate · PCM mono 16-bit", rateMenu);
        addTop(settings, rateLayout, 14);
        audioDescription = text(rateDescription(SAMPLE_RATES[rateIndex]), 13,
                com.google.android.material.R.attr.colorOnSurfaceVariant);
        addTop(settings, audioDescription, 4);
        rateMenu.setOnItemClickListener((parent, view, position, id) -> {
            int rate = SAMPLE_RATES[position];
            prefs.edit().putInt("sample_rate", rate).apply();
            audioDescription.setText(rateDescription(rate));
        });

        MaterialAutoCompleteTextView sourceMenu = dropdown(SOURCE_LABELS);
        int sourceIndex = prefs.getInt("audio_source_index", 0);
        sourceIndex = Math.max(0, Math.min(sourceIndex, SOURCE_LABELS.length - 1));
        sourceMenu.setText(UiText.t(SOURCE_LABELS[sourceIndex]), false);
        TextInputLayout sourceLayout = dropdownLayout("Perfil de captura", sourceMenu);
        addTop(settings, sourceLayout, 16);
        sourceMenu.setOnItemClickListener((parent, view, position, id) ->
                prefs.edit().putInt("audio_source_index", position).apply());
        addTop(settings, text("As mudanças valem na próxima conexão. Qualidade mais alta usa mais dados da rede.", 13,
                com.google.android.material.R.attr.colorOnSurfaceVariant), 8);
        MaterialButton settingsToggle = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        settingsToggle.setText(UiText.t("Configurações de áudio"));
        settingsToggle.setContentDescription(UiText.t("Configurações de áudio"));
        settingsCard.setVisibility(View.GONE);
        settingsToggle.setOnClickListener(v -> {
            boolean expand = settingsCard.getVisibility() != View.VISIBLE;
            settingsCard.setVisibility(expand ? View.VISIBLE : View.GONE);
            settingsToggle.setText(UiText.t(expand ? "Fechar configurações" : "Configurações de áudio"));
        });
        addTop(page, settingsToggle, 14);
        addTop(page, settingsCard, 6);

        MaterialButton about = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        about.setText(UiText.t("Sobre o PhoneMic"));
        about.setOnClickListener(v -> showAbout());
        addTop(page, about, 10);

        TextView footer = text("Mantenha a notificação PhoneMic ativa durante a transmissão.", 13,
                com.google.android.material.R.attr.colorOnSurfaceVariant);
        footer.setGravity(Gravity.CENTER);
        addTop(page, footer, 14);
        addTop(page, text("No modo fone, o Android envia o som para a saída selecionada no celular. Conecte seu fone por cabo ou Bluetooth.", 13,
                com.google.android.material.R.attr.colorOnSurfaceVariant), 8);
        FrameLayout shell = new FrameLayout(this);
        shell.setBackgroundColor(color(com.google.android.material.R.attr.colorSurface, 0xfff7f5fa));
        ViewCompat.setOnApplyWindowInsetsListener(shell, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        shell.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        shell.addView(new SnowOverlay(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(shell);
    }

    private void requestOrStart() {
        int transportIndex = prefs.getInt("transport", 0);
        String address = transportIndex == 1 ? "127.0.0.1:40123" : hostField.getText().toString().trim();
        if (address.isEmpty()) { hostField.setError(UiText.t("Informe o endereço exibido no computador")); return; }
        String token = tokenField.getText().toString().trim();
        if (!token.matches("(?i)[0-9a-f]{32}")) {
            tokenField.setError(UiText.t("O código deve ter 32 caracteres hexadecimais")); return;
        }
        if (transportIndex == 0) prefs.edit().putString("address", address).putString("wifi_address", address).apply();
        prefs.edit().putString("token", token).apply();
        int useIndex = Math.max(0, Math.min(prefs.getInt("use_mode", 0), MODES.length - 1));
        boolean needsMic = useIndex != 1;
        if (needsMic && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION); return;
        }
        startWithNotifications(address, token);
    }

    private void startWithNotifications(String address, String token) {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !prefs.getBoolean("notification_prompted", false)) {
            prefs.edit().putBoolean("notification_prompted", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION);
            return;
        }
        startClient(address, token);
    }

    private void startClient(String address, String token) {
        int transportIndex = prefs.getInt("transport", 0);
        String host = transportIndex == 1 ? "127.0.0.1" : address;
        int port = 40123;
        int colon = transportIndex == 1 ? -1 : address.lastIndexOf(':');
        if (colon > 0) {
            host = address.substring(0, colon).trim();
            try { port = Integer.parseInt(address.substring(colon + 1).trim()); }
            catch (NumberFormatException e) { Toast.makeText(this, UiText.t("Porta inválida"), Toast.LENGTH_SHORT).show(); return; }
        }
        if (port < 1 || port > 65535) { Toast.makeText(this, UiText.t("Porta inválida"), Toast.LENGTH_SHORT).show(); return; }
        int sampleRate = prefs.getInt("sample_rate", 16000);
        int sourceIndex = Math.max(0, Math.min(prefs.getInt("audio_source_index", 0), AUDIO_SOURCES.length - 1));
        int useIndex = Math.max(0, Math.min(prefs.getInt("use_mode", 0), MODES.length - 1));
        String transport = transportIndex == 1 ? "usb" : "wifi";
        Intent i = new Intent(this, PhoneMicService.class).setAction(PhoneMicService.ACTION_START)
                .putExtra("host", host).putExtra("port", port).putExtra("token", token)
                .putExtra("sampleRate", sampleRate).putExtra("audioSource", AUDIO_SOURCES[sourceIndex])
                .putExtra("mode", MODES[useIndex]).putExtra("transport", transport);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        status.setText(UiText.t("Conectando a ") + host + ":" + port);
    }

    private void stopClient() {
        stopService(new Intent(this, PhoneMicService.class));
        status.setText(UiText.t("Desconectado"));
    }

    @Override public void onRequestPermissionsResult(int req, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(req, permissions, results);
        if (req == MIC_PERMISSION) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED)
                startWithNotifications(hostField.getText().toString().trim(), tokenField.getText().toString().trim());
            else Toast.makeText(this, UiText.t("A permissão do microfone é necessária"), Toast.LENGTH_LONG).show();
        } else if (req == NOTIFICATION_PERMISSION) {
            startClient(hostField.getText().toString().trim(), tokenField.getText().toString().trim());
        }
    }

    private void showAbout() {
        LinearLayout socials = column();
        socials.setPadding(dp(24), 0, dp(24), dp(8));
        socials.addView(text("Toque em um perfil para copiar.", 14,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        addSocial(socials, "Discord", "1bitkj_");
        addSocial(socials, "Instagram", "IWonderWhy15y");
        addSocial(socials, "TikTok", "@1bitkj");
        new MaterialAlertDialogBuilder(this).setTitle(UiText.t("Sobre o PhoneMic"))
                .setView(socials).setPositiveButton(UiText.t("Fechar"), null).show();
    }

    private void addSocial(LinearLayout parent, String network, String handle) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(12), dp(2), dp(12));
        TextView name = text(network, 15, com.google.android.material.R.attr.colorOnSurfaceVariant);
        TextView value = text(handle, 15, androidx.appcompat.R.attr.colorPrimary);
        value.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(value);
        row.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText(network, handle));
            Toast.makeText(this, network + UiText.t(" copiado"), Toast.LENGTH_SHORT).show();
        });
        parent.addView(row);
    }

    private TextInputLayout textField(String hint, EditText input) {
        TextInputLayout layout = new TextInputLayout(this);
        layout.setHint(UiText.t(hint));
        layout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        layout.addView(input, new TextInputLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return layout;
    }

    private MaterialAutoCompleteTextView dropdown(String[] labels) {
        MaterialAutoCompleteTextView view = new MaterialAutoCompleteTextView(this);
        String[] translated = new String[labels.length];
        for (int i = 0; i < labels.length; i++) translated[i] = UiText.t(labels[i]);
        view.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, translated));
        view.setKeyListener(null);
        view.setFocusable(false);
        view.setSingleLine(true);
        return view;
    }

    private TextInputLayout dropdownLayout(String hint, MaterialAutoCompleteTextView input) {
        TextInputLayout layout = new TextInputLayout(this);
        layout.setHint(UiText.t(hint));
        layout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        layout.setEndIconMode(TextInputLayout.END_ICON_DROPDOWN_MENU);
        layout.addView(input, new TextInputLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return layout;
    }

    private LinearLayout sectionContent(MaterialCardView card, String title) {
        LinearLayout body = column();
        body.setPadding(dp(18), dp(18), dp(18), dp(18));
        TextView heading = text(title, 18, com.google.android.material.R.attr.colorOnSurface);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        body.addView(heading);
        card.addView(body);
        return body;
    }

    private MaterialCardView card(int backgroundColor) {
        MaterialCardView card = new MaterialCardView(this);
        card.setCardBackgroundColor(backgroundColor);
        card.setRadius(dp(22));
        card.setCardElevation(0);
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(color(com.google.android.material.R.attr.colorOutlineVariant, 0xffded9e4));
        card.setUseCompatPadding(false);
        return card;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView text(String value, float size, int colorAttribute) {
        TextView view = new TextView(this);
        view.setText(UiText.t(value));
        view.setTextSize(size);
        view.setTextColor(color(colorAttribute, 0xff1d1b20));
        return view;
    }

    private void addTop(ViewGroup parent, View child, int margin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(margin);
        parent.addView(child, lp);
    }

    private int surfaceContainerColor() {
        return color(com.google.android.material.R.attr.colorSurfaceContainerLow,
                color(com.google.android.material.R.attr.colorSurface, 0xfff7f5fa));
    }

    private int color(int attr, int fallback) {
        return MaterialColors.getColor(this, attr, fallback);
    }

    private String rateDescription(int rate) {
        return (rate / 1000) + " kHz · 16-bit mono · " + (rate * 16 / 1000) + " kb/s PCM";
    }

    private int rateIndex(int rate) {
        for (int i = 0; i < SAMPLE_RATES.length; i++) if (SAMPLE_RATES[i] == rate) return i;
        return 1;
    }

    private int dp(int value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
