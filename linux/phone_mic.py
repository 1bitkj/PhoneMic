#!/usr/bin/python3
"""PhoneMic: full-duplex phone audio over local TCP or USB/ADB."""

import hmac
import json
import locale
import math
import os
import random
import secrets
import shutil
import socket
import struct
import subprocess
import sys
import threading
import time
from datetime import date

import gi
gi.require_version("Gtk", "3.0")
from gi.repository import Gtk, GLib, Gdk

APP_NAME = "PhoneMic"
PORT = 40123
SINK = "phonemic_sink"
SOURCE = "phone_mic_source"
RATE = 48000
FRAME_MS = 10
SUPPORTED_RATES = {8000, 16000, 24000, 48000}
MIC_BYTES = RATE // 100 * 2
PC_BYTES = RATE // 100 * 2 * 2  # 48 kHz, signed 16-bit stereo
MODES = {"mic", "headphones", "both"}

PORTUGUESE = {
    "PhoneMic": "PhoneMic",
    "Missing audio tools. Install the PulseAudio command-line tools.": "Faltam ferramentas de áudio. Instale as ferramentas de linha de comando do PulseAudio.",
    "The connection was closed.": "A conexão foi encerrada.",
    "Phone microphone and PC audio": "Microfone e áudio do PC no celular",
    "Connection": "Conexão",
    "Server off": "Servidor desligado",
    "Ready to connect your Android device.": "Pronto para conectar o Android.",
    "Start server": "Iniciar servidor",
    "Stop server": "Parar servidor",
    "Waiting for Android": "Aguardando Android",
    "Connected": "Conectado",
    "Wi-Fi address": "Endereço Wi-Fi",
    "Network interface": "Interface de rede",
    "Copy": "Copiar",
    "Copied": "Copiado",
    "Session code": "Código da sessão",
    "Available after starting": "Disponível após iniciar",
    "Start the server, then enter the address and code in the Android app.": "Inicie o servidor e informe o endereço e o código no app Android.",
    "USB connection": "Conexão USB",
    "Prepare USB": "Preparar USB",
    "USB ready": "USB preparado",
    "Enable USB debugging on Android, connect the cable and authorize this computer. Then prepare USB here and select USB in the Android app.": "Ative a depuração USB no Android, conecte o cabo e autorize este computador. Prepare o USB aqui e selecione USB no app Android.",
    "Audio": "Áudio",
    "Choose microphone, headphones or both in the Android app. Select PhoneMic as the input in your Linux apps.": "Escolha microfone, fone ou ambos no app Android. Selecione PhoneMic como entrada nos apps do Linux.",
    "Waiting for a connection": "Aguardando conexão",
    "Microphone active": "Microfone ativo",
    "Sending PC audio to Android": "Enviando o som do PC ao Android",
    "Connection active": "Conexão ativa",
    "Phone as microphone": "Celular como microfone",
    "PC audio on phone": "PC no celular",
    "Microphone and headphones": "Microfone e fone",
    "Wi-Fi": "Wi-Fi",
    "Connection ended": "Conexão encerrada",
    "Invalid connection request.": "Pedido de conexão inválido.",
    "The session code does not match.": "O código da sessão não confere.",
    "Unsupported audio mode.": "Modo de áudio não reconhecido.",
    "Unsupported sample rate.": "Taxa de áudio não suportada.",
    "Invalid audio frame.": "Quadro de áudio inválido.",
    "No default Linux audio output was found.": "Nenhuma saída de áudio padrão foi encontrada.",
    "Could not capture the default audio output.": "Não foi possível capturar a saída de áudio padrão.",
    "Could not create the virtual microphone. Check the PulseAudio or PipeWire audio service.": "Não foi possível criar o microfone virtual. Verifique o serviço de áudio PulseAudio ou PipeWire.",
    "Could not open the connection port.": "Não foi possível abrir a porta de conexão.",
    "Install Android Platform Tools (adb) to use USB.": "Instale o Android Platform Tools (adb) para usar USB.",
    "Connect and authorize the Android device with USB debugging enabled.": "Conecte e autorize o Android com a depuração USB ativada.",
    "USB is ready. Select USB in the Android app.": "USB pronto. Selecione USB no app Android.",
    "Could not prepare USB.": "Não foi possível preparar o USB.",
    "About PhoneMic": "Sobre o PhoneMic",
    "Use your Android device as a microphone or audio output for Linux.": "Use o Android como microfone ou saída de áudio do Linux.",
}


def tr(message):
    language = (locale.getlocale()[0] or "").lower()
    return PORTUGUESE.get(message, message) if language.startswith("pt") else message


def run_cmd(args, timeout=4):
    return subprocess.run(args, text=True, capture_output=True, check=False, timeout=timeout,
                          env={**os.environ, "LC_ALL": "C"})


def recv_exact(sock, size):
    data = bytearray()
    while len(data) < size:
        part = sock.recv(size - len(data))
        if not part:
            raise ConnectionError(tr("The connection was closed."))
        data.extend(part)
    return bytes(data)


def read_pipe_exact(stream, size):
    data = bytearray()
    while len(data) < size:
        part = stream.read(size - len(data))
        if not part:
            return None
        data.extend(part)
    return bytes(data)


def resample_10ms(pcm, input_rate):
    """Convert signed 16-bit mono PCM to the virtual mic's 48 kHz."""
    if input_rate == RATE:
        return pcm
    count = input_rate // 100
    samples = struct.unpack("<" + "h" * count, pcm)
    output = bytearray(MIC_BYTES)
    for index in range(RATE // 100):
        position = index * count / (RATE // 100)
        left = min(int(position), count - 1)
        right = min(left + 1, count - 1)
        fraction = position - left
        value = round(samples[left] * (1.0 - fraction) + samples[right] * fraction)
        struct.pack_into("<h", output, index * 2, value)
    return bytes(output)


def local_ip():
    try:
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        sock.connect(("192.0.2.1", 80))
        address = sock.getsockname()[0]
        sock.close()
        return address
    except OSError:
        return "127.0.0.1"


def network_addresses():
    """List usable IPv4 addresses, preferring the default route."""
    preferred = local_ip()
    addresses = []
    try:
        result = run_cmd(["ip", "-o", "-4", "addr", "show", "up", "scope", "global"])
        for line in result.stdout.splitlines():
            fields = line.split()
            if "inet" in fields:
                address = fields[fields.index("inet") + 1].split("/")[0]
                if address not in addresses:
                    addresses.append(address)
    except (OSError, subprocess.TimeoutExpired, IndexError):
        pass
    if preferred != "127.0.0.1":
        addresses = [preferred] + [item for item in addresses if item != preferred]
    return addresses or [preferred]


def source_exists(name):
    try:
        result = run_cmd(["pactl", "list", "short", "sources"])
        return any(line.split("\t")[1:2] == [name] for line in result.stdout.splitlines())
    except (OSError, subprocess.TimeoutExpired):
        return False


class SeasonalSnow(Gtk.Fixed):
    """A small, non-interactive decoration for the December holiday period."""

    def __init__(self):
        super().__init__()
        self.set_hexpand(True)
        self.set_vexpand(True)
        self.set_can_focus(False)
        self.set_no_show_all(True)
        self.get_style_context().add_class("snow-layer")
        self.flakes = []
        self.tick_id = 0
        self.started = time.monotonic()
        rng = random.Random(23)
        for index in range(18):
            label = Gtk.Label(label="❄" if index % 3 == 0 else "•")
            label.get_style_context().add_class("snowflake")
            label.set_opacity(rng.uniform(0.35, 0.65))
            self.put(label, 0, 0)
            label.show()
            self.flakes.append((label, rng.random(), rng.random(),
                                rng.uniform(0.025, 0.055), rng.random() * 6.28))
        self.season_id = GLib.timeout_add_seconds(30, self.update_season)
        self.update_season()

    def update_season(self):
        today = date.today()
        settings = Gtk.Settings.get_default()
        animations = not settings or settings.get_property("gtk-enable-animations")
        enabled = today.month == 12 and 23 <= today.day <= 27 and animations
        if enabled and not self.tick_id:
            self.started = time.monotonic()
            self.show()
            self.tick_id = GLib.timeout_add(50, self.tick)
        elif not enabled and self.tick_id:
            GLib.source_remove(self.tick_id)
            self.tick_id = 0
            self.hide()
        return True

    def tick(self):
        if not self.get_mapped():
            return True
        width, height = self.get_allocated_width(), self.get_allocated_height()
        if width < 2 or height < 2:
            return True
        elapsed = time.monotonic() - self.started
        for label, x, y, speed, phase in self.flakes:
            px = (x + 0.025 * math.sin(elapsed * 0.6 + phase)) % 1
            py = (y + elapsed * speed) % 1
            self.move(label, int(px * max(1, width - 16)), int(py * max(1, height - 16)))
        return True

    def stop(self):
        if self.tick_id:
            GLib.source_remove(self.tick_id)
            self.tick_id = 0
        if self.season_id:
            GLib.source_remove(self.season_id)
            self.season_id = 0


class PhoneMic(Gtk.Window):
    def __init__(self):
        super().__init__(title=APP_NAME)
        self.set_default_size(620, 650)
        self.set_position(Gtk.WindowPosition.CENTER)
        self.set_border_width(0)
        self.set_resizable(True)
        self.set_icon_name("org.phonemic.PhoneMic")
        self.running = False
        self.audio_ready = False
        self.client_connected = False
        self.last_packet = 0
        self.packet_count = 0
        self.audio_rate = 0
        self.active_mode = ""
        self.active_transport = ""
        self.token = b""
        self.listener = None
        self.client = None
        self.server_thread = None
        self.output_thread = None
        self.mic_proc = None
        self.output_proc = None
        self.proc_lock = threading.Lock()
        self.modules = []
        self.usb_ready = False
        self._css()
        self._build()
        self.connect("delete-event", self._close)
        GLib.timeout_add(1000, self._refresh)

    def _css(self):
        css = b"""
        .panel { background-color: @theme_base_color; border: 1px solid alpha(@theme_fg_color, 0.14); border-radius: 18px; }
        .hero { background-color: alpha(@theme_selected_bg_color, 0.12); border: 1px solid alpha(@theme_selected_bg_color, 0.25); border-radius: 20px; }
        .heading { font-size: 20px; font-weight: bold; }
        .section { font-size: 15px; font-weight: bold; }
        .muted { opacity: 0.78; }
        .snowflake { color: #8abfe5; font-size: 13px; }
        .snow-layer { background-color: transparent; }
        button, entry, combobox { min-height: 36px; }
        """
        provider = Gtk.CssProvider()
        provider.load_from_data(css)
        Gtk.StyleContext.add_provider_for_screen(Gdk.Screen.get_default(), provider,
                                                   Gtk.STYLE_PROVIDER_PRIORITY_APPLICATION)

    def _label(self, message, css=None):
        widget = Gtk.Label(label=tr(message))
        widget.set_xalign(0)
        widget.set_line_wrap(True)
        widget.set_max_width_chars(76)
        if css:
            widget.get_style_context().add_class(css)
        return widget

    def _panel(self, css="panel"):
        box = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=10)
        box.set_border_width(18)
        box.get_style_context().add_class(css)
        return box

    def _build(self):
        header = Gtk.HeaderBar()
        header.set_title(APP_NAME)
        header.set_subtitle(tr("Phone microphone and PC audio"))
        header.set_show_close_button(True)
        about = Gtk.Button.new_from_icon_name("help-about-symbolic", Gtk.IconSize.BUTTON)
        about.set_tooltip_text(tr("About PhoneMic"))
        about.connect("clicked", self._about)
        header.pack_end(about)
        self.set_titlebar(header)

        overlay = Gtk.Overlay()
        self.add(overlay)
        scroll = Gtk.ScrolledWindow()
        scroll.set_policy(Gtk.PolicyType.NEVER, Gtk.PolicyType.AUTOMATIC)
        overlay.add(scroll)
        root = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=14)
        root.set_border_width(22)
        scroll.add(root)

        hero = self._panel("hero")
        root.pack_start(hero, False, False, 0)
        hero.pack_start(self._label("Connection", "heading"), False, False, 0)
        statusrow = Gtk.Box(spacing=8)
        hero.pack_start(statusrow, False, False, 0)
        self.dot = Gtk.Label(label="●")
        self.state = self._label("Server off", "section")
        statusrow.pack_start(self.dot, False, False, 0)
        statusrow.pack_start(self.state, False, False, 0)
        self.detail = self._label("Ready to connect your Android device.", "muted")
        hero.pack_start(self.detail, False, False, 0)
        self.start_btn = Gtk.Button(label=tr("Start server"))
        self.start_btn.get_style_context().add_class("suggested-action")
        self.start_btn.connect("clicked", self._toggle_server)
        hero.pack_start(self.start_btn, False, False, 0)

        connection = self._panel()
        root.pack_start(connection, False, False, 0)
        connection.pack_start(self._label("Wi-Fi address", "section"), False, False, 0)
        addressrow = Gtk.Box(spacing=8)
        connection.pack_start(addressrow, False, False, 0)
        self.address = Gtk.Entry()
        self.address.set_editable(False)
        self.address.set_hexpand(True)
        addressrow.pack_start(self.address, True, True, 0)
        self.copy_btn = Gtk.Button(label=tr("Copy"))
        self.copy_btn.connect("clicked", self._copy_address)
        addressrow.pack_start(self.copy_btn, False, False, 0)
        refresh = Gtk.Button.new_from_icon_name("view-refresh-symbolic", Gtk.IconSize.BUTTON)
        refresh.set_tooltip_text(tr("Network interface"))
        refresh.connect("clicked", self._refresh_network)
        addressrow.pack_start(refresh, False, False, 0)
        self.network_menu = Gtk.ComboBoxText()
        self.network_menu.set_no_show_all(True)
        self.network_menu.connect("changed", self._network_changed)
        connection.pack_start(self.network_menu, False, False, 0)
        self._refresh_network()

        connection.pack_start(self._label("Session code", "section"), False, False, 0)
        keyrow = Gtk.Box(spacing=8)
        connection.pack_start(keyrow, False, False, 0)
        self.token_entry = Gtk.Entry()
        self.token_entry.set_editable(False)
        self.token_entry.set_placeholder_text(tr("Available after starting"))
        self.token_entry.set_hexpand(True)
        keyrow.pack_start(self.token_entry, True, True, 0)
        self.copy_token_btn = Gtk.Button(label=tr("Copy"))
        self.copy_token_btn.connect("clicked", self._copy_token)
        keyrow.pack_start(self.copy_token_btn, False, False, 0)
        connection.pack_start(self._label("Start the server, then enter the address and code in the Android app.", "muted"), False, False, 0)

        usb = self._panel()
        root.pack_start(usb, False, False, 0)
        self.usb_section = Gtk.Expander(label=tr("USB connection"))
        usb.pack_start(self.usb_section, False, False, 0)
        usb_content = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=10)
        usb_content.set_border_width(8)
        self.usb_section.add(usb_content)
        usb_content.pack_start(self._label("Enable USB debugging on Android, connect the cable and authorize this computer. Then prepare USB here and select USB in the Android app.", "muted"), False, False, 0)
        self.usb_btn = Gtk.Button(label=tr("Prepare USB"))
        self.usb_btn.connect("clicked", self._prepare_usb)
        usb_content.pack_start(self.usb_btn, False, False, 0)

        audio = self._panel()
        root.pack_start(audio, False, False, 0)
        audio.pack_start(self._label("Audio", "section"), False, False, 0)
        audio.pack_start(self._label("Choose microphone, headphones or both in the Android app. Select PhoneMic as the input in your Linux apps.", "muted"), False, False, 0)
        self.meter = self._label("Waiting for a connection", "muted")
        audio.pack_start(self.meter, False, False, 0)

        self.snow = SeasonalSnow()
        overlay.add_overlay(self.snow)
        overlay.set_overlay_pass_through(self.snow, True)

    def _refresh_network(self, *_):
        self.addresses = network_addresses()
        self.network_menu.remove_all()
        for address in self.addresses:
            self.network_menu.append_text(address)
        self.network_menu.set_active(0)
        self.address.set_text(f"{self.addresses[0]}:{PORT}")
        if len(self.addresses) > 1:
            self.network_menu.show()
        else:
            self.network_menu.hide()

    def _network_changed(self, menu):
        index = menu.get_active()
        if 0 <= index < len(self.addresses):
            self.address.set_text(f"{self.addresses[index]}:{PORT}")

    def _about(self, *_):
        dialog = Gtk.AboutDialog(transient_for=self, modal=True)
        dialog.set_program_name(APP_NAME)
        dialog.set_version("1.3")
        dialog.set_comments(tr("Use your Android device as a microphone or audio output for Linux."))
        dialog.set_license_type(Gtk.License.MIT_X11)
        dialog.run()
        dialog.destroy()

    def _prepare_audio(self):
        if source_exists(SOURCE):
            self.audio_ready = True
            return
        if not source_exists(SOURCE):
            try:
                result = run_cmd(["pactl", "load-module", "module-null-sink", f"sink_name={SINK}",
                                  "format=s16le", f"rate={RATE}", "channels=1",
                                  "sink_properties=device.description=PhoneMic"])
                if result.returncode == 0 and result.stdout.strip().isdigit():
                    self.modules.append(result.stdout.strip())
                if source_exists(f"{SINK}.monitor"):
                    remap = run_cmd(["pactl", "load-module", "module-remap-source",
                                     f"master={SINK}.monitor", f"source_name={SOURCE}",
                                     "source_properties=device.description=PhoneMic"])
                    if remap.returncode == 0 and remap.stdout.strip().isdigit():
                        self.modules.append(remap.stdout.strip())
            except (OSError, subprocess.TimeoutExpired):
                pass
        self.audio_ready = source_exists(SOURCE)

    def _toggle_server(self, *_):
        if self.running:
            self._stop_server()
        else:
            self._start_server()

    def _start_server(self):
        missing = [name for name in ("pactl", "pacat", "parec") if not shutil.which(name)]
        if missing:
            self._error(tr("Missing audio tools. Install the PulseAudio command-line tools.") +
                        "\n\n" + ", ".join(missing))
            return
        self._prepare_audio()
        if not self.audio_ready:
            self._error(tr("Could not create the virtual microphone. Check the PulseAudio or PipeWire audio service."))
            return
        try:
            server = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
            server.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            server.bind(("0.0.0.0", PORT))
            server.listen(1)
            server.settimeout(0.5)
        except OSError as error:
            self._error(tr("Could not open the connection port.") + f" {PORT}: {error}")
            return
        self.listener = server
        self.running = True
        self.client_connected = False
        self.token = secrets.token_bytes(16)
        self.token_entry.set_text(self.token.hex())
        self.packet_count = 0
        self.last_packet = 0
        self.server_thread = threading.Thread(target=self._serve, daemon=True)
        self.server_thread.start()
        self.state.set_text(tr("Waiting for Android"))
        self.dot.set_markup('<span foreground="#f1bd62">●</span>')
        self.detail.set_text(f"Wi-Fi: {self.address.get_text()} · USB: 127.0.0.1:{PORT}")
        self.start_btn.set_label(tr("Stop server"))

    def _serve(self):
        while self.running:
            try:
                listener = self.listener
                if listener is None:
                    break
                client, peer = listener.accept()
            except socket.timeout:
                continue
            except OSError:
                break
            client.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
            client.settimeout(None)
            self.client = client
            try:
                self._client_session(client, peer)
            except (OSError, ConnectionError, ValueError, KeyError, json.JSONDecodeError, struct.error) as error:
                if self.running:
                    GLib.idle_add(self._set_status, tr("Connection ended"), str(error))
            finally:
                self.client_connected = False
                self._cleanup_audio()
                try:
                    client.close()
                except OSError:
                    pass
                self.client = None
                if self.running:
                    GLib.idle_add(self._set_status, tr("Waiting for Android"),
                                  f"Wi-Fi: {self.address.get_text()} · USB: 127.0.0.1:{PORT}.")

    def _client_session(self, client, peer):
        handshake_size = struct.unpack("!I", recv_exact(client, 4))[0]
        if handshake_size > 4096:
            raise ValueError(tr("Invalid connection request."))
        handshake = json.loads(recv_exact(client, handshake_size).decode("utf-8"))
        token = bytes.fromhex(handshake["token"])
        mode = handshake["mode"]
        if len(token) != 16 or not hmac.compare_digest(token, self.token):
            raise ValueError(tr("The session code does not match."))
        if mode not in MODES:
            raise ValueError(tr("Unsupported audio mode."))
        sample_rate = int(handshake.get("sample_rate", 16000))
        if sample_rate not in SUPPORTED_RATES:
            raise ValueError(tr("Unsupported sample rate."))
        transport = handshake.get("transport", "wifi")
        self.active_mode = mode
        self.active_transport = transport
        self.client_connected = True
        self.last_packet = time.monotonic()
        self.packet_count = 0
        if mode in ("mic", "both"):
            self.mic_proc = subprocess.Popen(["pacat", "--raw", "--playback", "--latency-msec=20", f"--device={SINK}",
                                              "--format=s16le", f"--rate={RATE}", "--channels=1"],
                                             stdin=subprocess.PIPE, bufsize=0)
        if mode in ("headphones", "both"):
            self.output_proc = self._start_output_capture()
            self.output_thread = threading.Thread(target=self._send_pc_audio,
                                                  args=(client, self.output_proc.stdout), daemon=True)
            self.output_thread.start()
        display = tr({"mic": "Phone as microphone", "headphones": "PC audio on phone", "both": "Microphone and headphones"}[mode])
        link = "USB" if transport == "usb" else "Wi-Fi"
        GLib.idle_add(self._set_status, f"{display} · {link}", f'{tr("Connected")} · {peer[0]}')
        while self.running:
            frame_size = struct.unpack("!I", recv_exact(client, 4))[0]
            if frame_size < 1 or frame_size > 65536:
                raise ValueError(tr("Invalid audio frame."))
            frame = recv_exact(client, frame_size)
            kind = frame[0:1]
            self.last_packet = time.monotonic()
            if kind == b"H":
                continue
            if kind != b"M" or mode not in ("mic", "both") or len(frame) < 5:
                continue
            rate = struct.unpack_from("!H", frame, 3)[0]
            if rate not in SUPPORTED_RATES:
                continue
            sample_count = rate // 100
            pcm = frame[5:]
            if len(pcm) != sample_count * 2:
                continue
            pcm = resample_10ms(pcm, rate)
            if self.mic_proc and self.mic_proc.stdin:
                self.mic_proc.stdin.write(pcm)
                self.packet_count += 1
                self.audio_rate = rate

    def _start_output_capture(self):
        info = run_cmd(["pactl", "info"])
        sink = next((line.partition(":")[2].strip() for line in info.stdout.splitlines()
                     if line.startswith("Default Sink:")), "")
        if not sink:
            raise ValueError(tr("No default Linux audio output was found."))
        monitor = sink + ".monitor"
        proc = subprocess.Popen(["parec", "--raw", "--latency-msec=20", f"--device={monitor}",
                                 "--format=s16le", f"--rate={RATE}", "--channels=2"],
                                stdout=subprocess.PIPE, stderr=subprocess.PIPE, bufsize=0)
        time.sleep(0.15)
        if proc.poll() is not None:
            message = proc.stderr.read(512).decode("utf-8", "replace") if proc.stderr else ""
            raise ValueError(tr("Could not capture the default audio output.") + " " + message.strip())
        return proc

    def _send_pc_audio(self, client, stream):
        while self.running and self.client_connected:
            chunk = read_pipe_exact(stream, PC_BYTES)
            if not chunk:
                break
            frame = b"P" + chunk
            try:
                client.sendall(struct.pack("!I", len(frame)) + frame)
            except OSError:
                break

    def _prepare_usb(self, *_):
        adb = shutil.which("adb")
        if not adb:
            self._error(tr("Install Android Platform Tools (adb) to use USB."))
            return
        try:
            result = run_cmd([adb, "reverse", f"tcp:{PORT}", f"tcp:{PORT}"], timeout=8)
        except (OSError, subprocess.TimeoutExpired) as error:
            self._error(tr("Could not prepare USB.") + f" {error}")
            return
        if result.returncode != 0:
            message = (result.stderr or result.stdout or "Nenhum Android autorizado por USB.").strip()
            self._error(tr("Connect and authorize the Android device with USB debugging enabled.") + "\n\n" + message)
            return
        self.usb_ready = True
        self.detail.set_text(tr("USB is ready. Select USB in the Android app."))
        self.usb_btn.set_label(tr("USB ready"))

    def _cleanup_audio(self):
        with self.proc_lock:
            mic, self.mic_proc = self.mic_proc, None
            output, self.output_proc = self.output_proc, None
        for proc in (mic, output):
            if not proc:
                continue
            try:
                proc.terminate()
                proc.wait(timeout=1)
            except Exception:
                try:
                    proc.kill()
                except Exception:
                    pass

    def _set_status(self, state, detail):
        self.state.set_text(state)
        self.detail.set_text(detail)
        return False

    def _stop_server(self):
        self.running = False
        self.client_connected = False
        self.token = b""
        self.token_entry.set_text("")
        for sock in (self.client, self.listener):
            if sock:
                try:
                    sock.shutdown(socket.SHUT_RDWR)
                except OSError:
                    pass
                try:
                    sock.close()
                except OSError:
                    pass
        self.client = None
        self.listener = None
        self._cleanup_audio()
        if self.usb_ready:
            adb = shutil.which("adb")
            try:
                if adb:
                    run_cmd([adb, "reverse", "--remove", f"tcp:{PORT}"])
            except (OSError, subprocess.TimeoutExpired):
                pass
            self.usb_ready = False
            self.usb_btn.set_label(tr("Prepare USB"))
        self.state.set_text(tr("Server off"))
        self.detail.set_text(tr("Ready to connect your Android device."))
        self.start_btn.set_label(tr("Start server"))
        self.meter.set_text(tr("Waiting for a connection"))

    def _refresh(self):
        if self.running and self.client_connected:
            if self.active_mode in ("mic", "both") and self.packet_count:
                self.meter.set_text(f'{tr("Microphone active")} · {self.audio_rate // 1000} kHz')
            elif self.active_mode in ("headphones", "both"):
                self.meter.set_text(tr("Sending PC audio to Android"))
            else:
                self.meter.set_text(tr("Connection active"))
            color = "#65e6ad"
        elif self.running:
            if not self.client_connected:
                self.state.set_text(tr("Waiting for Android"))
            self.meter.set_text(tr("Waiting for a connection"))
            color = "#f1bd62"
        else:
            color = "#8390a7"
        self.dot.set_markup(f'<span foreground="{color}">●</span>')
        return True

    def _copy_address(self, *_):
        Gtk.Clipboard.get(Gdk.SELECTION_CLIPBOARD).set_text(self.address.get_text(), -1)
        self.copy_btn.set_label(tr("Copied"))
        GLib.timeout_add(1400, lambda: (self.copy_btn.set_label(tr("Copy")), False)[1])

    def _copy_token(self, *_):
        if self.token:
            Gtk.Clipboard.get(Gdk.SELECTION_CLIPBOARD).set_text(self.token.hex(), -1)
            self.copy_token_btn.set_label(tr("Copied"))
            GLib.timeout_add(1400, lambda: (self.copy_token_btn.set_label(tr("Copy")), False)[1])

    def _error(self, message):
        dialog = Gtk.MessageDialog(transient_for=self, flags=0, message_type=Gtk.MessageType.ERROR,
                                   buttons=Gtk.ButtonsType.CLOSE, text="PhoneMic")
        dialog.format_secondary_text(message)
        dialog.run()
        dialog.destroy()

    def _close(self, *_):
        self.snow.stop()
        self._stop_server()
        for module in reversed(self.modules):
            try:
                run_cmd(["pactl", "unload-module", module])
            except (OSError, subprocess.TimeoutExpired):
                pass
        Gtk.main_quit()
        return False


if __name__ == "__main__":
    window = PhoneMic()
    window.show_all()
    Gtk.main()
