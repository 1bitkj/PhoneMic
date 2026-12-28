package io.codex.phonemic;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.Process;
import org.json.JSONObject;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class PhoneMicService extends Service {
    public static final String ACTION_START = "io.codex.phonemic.START";
    static final String ACTION_STATE = "io.codex.phonemic.STATE";
    static volatile String connectionState = "ready";

    private void updateState(String state) {
        connectionState = state;
        sendBroadcast(new Intent(ACTION_STATE).setPackage(getPackageName()));
    }
    private static final String CHANNEL = "phone_mic_stream";
    private volatile boolean running = false;
    private Thread worker;
    private Thread playbackWorker;
    private Thread heartbeatWorker;
    private AudioRecord recorder;
    private AudioTrack audioTrack;
    private Socket socket;
    private PowerManager.WakeLock wakeLock;
    private WifiManager.WifiLock wifiLock;
    private DataInputStream input;
    private DataOutputStream output;
    private final Object outputLock = new Object();

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_START.equals(intent.getAction())) {
            String host = intent == null ? null : intent.getStringExtra("host");
            int port = intent == null ? 40123 : intent.getIntExtra("port", 40123);
            String token = intent == null ? null : intent.getStringExtra("token");
            String mode = intent == null ? "mic" : intent.getStringExtra("mode");
            String transport = intent == null ? "wifi" : intent.getStringExtra("transport");
            int sampleRate = intent == null ? 16000 : intent.getIntExtra("sampleRate", 16000);
            int audioSource = intent == null ? MediaRecorder.AudioSource.MIC :
                    intent.getIntExtra("audioSource", MediaRecorder.AudioSource.MIC);
            if (!validMode(mode) || host == null || token == null) { stopSelf(); return START_NOT_STICKY; }
            if (running) return START_NOT_STICKY;
            updateState("connecting");
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(7, notification(startingText(mode)), foregroundTypes(mode));
            else startForeground(7, notification(startingText(mode)));
            startStream(host, port, token, mode, transport, sampleRate, audioSource);
        }
        return START_NOT_STICKY;
    }

    private boolean validMode(String mode) {
        return "mic".equals(mode) || "headphones".equals(mode) || "both".equals(mode);
    }

    private String startingText(String mode) {
        if ("mic".equals(mode)) return UiText.t("Enviando o microfone do celular");
        if ("headphones".equals(mode)) return UiText.t("Recebendo o som do computador");
        return UiText.t("Microfone e áudio do computador ativos");
    }

    private int foregroundTypes(String mode) {
        int types = 0;
        if ("mic".equals(mode) || "both".equals(mode)) types |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        if ("headphones".equals(mode) || "both".equals(mode)) types |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK;
        return types;
    }

    private Notification notification(String text) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26)
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, "PhoneMic", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) :
                new Notification.Builder(this);
        return builder.setContentTitle("PhoneMic").setContentText(text)
                .setSmallIcon(R.drawable.ic_launcher_monochrome).setContentIntent(open).setOngoing(true).build();
    }

    private synchronized void startStream(String host, int port, String token, String mode,
                                         String transport, int sampleRate, int audioSource) {
        if (running) return;
        if (port < 1 || port > 65535 || !token.matches("(?i)[0-9a-f]{32}")) { stopSelf(); return; }
        if (sampleRate != 8000 && sampleRate != 16000 && sampleRate != 24000 && sampleRate != 48000) {
            stopSelf(); return;
        }
        running = true;
        worker = new Thread(() -> connectAndStream(host, port, token, mode, transport, sampleRate, audioSource),
                "PhoneMic-link");
        worker.start();
    }

    private void connectAndStream(String host, int port, String token, String mode, String transport,
                                  int sampleRate, int audioSource) {
        boolean failed = false;
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
        try {
            acquireLocks(transport);
            socket = new Socket();
            socket.setTcpNoDelay(true);
            socket.connect(new InetSocketAddress(host, port), 5000);
            input = new DataInputStream(socket.getInputStream());
            output = new DataOutputStream(socket.getOutputStream());
            JSONObject hello = new JSONObject();
            hello.put("token", token);
            hello.put("mode", mode);
            hello.put("transport", transport);
            hello.put("sample_rate", sampleRate);
            byte[] handshake = hello.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            output.writeInt(handshake.length);
            output.write(handshake);
            output.flush();

            boolean sendMic = "mic".equals(mode) || "both".equals(mode);
            boolean receivePc = "headphones".equals(mode) || "both".equals(mode);
            if (receivePc) startPlayback();
            startHeartbeat();
            updateState("connected");
            if (sendMic) captureLoop(sampleRate, audioSource);
            else while (running) Thread.sleep(250);
        } catch (Exception error) {
            failed = running;
            if (running) android.util.Log.e("PhoneMic", "Conexão PhoneMic encerrada", error);
        } finally {
            running = false;
            updateState(failed ? "failed" : "disconnected");
            closeSocket();
            releaseAudio();
            releaseLocks();
            android.os.Handler main = new android.os.Handler(getMainLooper());
            main.post(() -> { stopForeground(true); stopSelf(); });
        }
    }

    private void acquireLocks(String transport) {
        PowerManager pm = (PowerManager)getSystemService(POWER_SERVICE);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PhoneMic:audio");
        wakeLock.acquire();
        if (!"usb".equals(transport)) {
            WifiManager wm = (WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);
            wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "PhoneMic:stream");
            wifiLock.acquire();
        }
    }

    private void startPlayback() throws IOException {
        int min = AudioTrack.getMinBufferSize(48000, AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT);
        AudioFormat format = new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(48000).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build();
        AudioAttributes attributes = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        audioTrack = new AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(Math.max(min, 3840))
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY).build();
        if (audioTrack.getState() != AudioTrack.STATE_INITIALIZED)
            throw new IOException("Não foi possível iniciar a saída de áudio do celular.");
        audioTrack.play();
        playbackWorker = new Thread(this::playbackLoop, "PhoneMic-playback");
        playbackWorker.start();
    }

    private void playbackLoop() {
        try {
            while (running) {
                int size = input.readInt();
                if (size < 1 || size > 65536) throw new IOException("Quadro de saída inválido.");
                byte[] frame = new byte[size];
                input.readFully(frame);
                if (frame[0] == 'P' && audioTrack != null) {
                    int written = 1;
                    while (running && written < frame.length) {
                        int count = audioTrack.write(frame, written, frame.length - written, AudioTrack.WRITE_BLOCKING);
                        if (count < 0) throw new IOException("Falha ao reproduzir o áudio recebido.");
                        written += count;
                    }
                }
            }
        } catch (Exception error) {
            if (running) android.util.Log.e("PhoneMic", "A saída do computador foi encerrada", error);
            running = false;
            closeSocket();
        }
    }

    private void startHeartbeat() {
        heartbeatWorker = new Thread(() -> {
            while (running) {
                try {
                    Thread.sleep(1000);
                    if (running) sendFrame(new byte[]{'H'});
                } catch (InterruptedException ignored) {
                    return;
                } catch (IOException error) {
                    running = false;
                    closeSocket();
                    return;
                }
            }
        }, "PhoneMic-heartbeat");
        heartbeatWorker.start();
    }

    private void captureLoop(int sampleRate, int audioSource) throws IOException {
        int min = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
        int frameSamples = sampleRate / 100;
        AudioFormat format = new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build();
        recorder = new AudioRecord.Builder().setAudioSource(audioSource).setAudioFormat(format)
                .setBufferSizeInBytes(Math.max(min, frameSamples * 4)).build();
        if (recorder.getState() != AudioRecord.STATE_INITIALIZED)
            throw new IOException("Não foi possível iniciar o microfone do celular.");
        recorder.startRecording();
        short sequence = 0;
        byte[] pcm = new byte[frameSamples * 2];
        while (running) {
            int count = 0;
            while (running && count < frameSamples) {
                int read = recorder.read(pcm, count * 2, (frameSamples - count) * 2, AudioRecord.READ_BLOCKING);
                if (read > 0) count += read / 2;
                else if (read < 0) throw new IOException("Erro ao ler o microfone: " + read);
            }
            if (!running) break;
            ByteBuffer frame = ByteBuffer.allocate(5 + pcm.length).order(ByteOrder.BIG_ENDIAN);
            frame.put((byte)'M').putShort(sequence++).putShort((short)sampleRate).put(pcm);
            sendFrame(frame.array());
        }
    }

    private void sendFrame(byte[] frame) throws IOException {
        DataOutputStream out = output;
        if (out == null) throw new IOException("A conexão com o computador foi encerrada.");
        synchronized (outputLock) {
            out.writeInt(frame.length);
            out.write(frame);
            out.flush();
        }
    }

    private void closeSocket() {
        Socket s = socket;
        socket = null;
        if (s != null) try { s.close(); } catch (IOException ignored) { }
    }

    private synchronized void stopStream() {
        running = false;
        closeSocket();
        if (recorder != null) try { recorder.stop(); } catch (Exception ignored) { }
        if (audioTrack != null) try { audioTrack.stop(); } catch (Exception ignored) { }
        if (heartbeatWorker != null) heartbeatWorker.interrupt();
    }

    private void releaseAudio() {
        AudioRecord mic = recorder;
        recorder = null;
        if (mic != null) { try { mic.stop(); } catch (Exception ignored) { } mic.release(); }
        AudioTrack track = audioTrack;
        audioTrack = null;
        if (track != null) { try { track.stop(); } catch (Exception ignored) { } track.release(); }
    }

    private void releaseLocks() {
        if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        wifiLock = null;
        wakeLock = null;
    }

    @Override public void onDestroy() {
        stopStream();
        if (!"failed".equals(connectionState)) updateState("disconnected");
        stopForeground(true);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
