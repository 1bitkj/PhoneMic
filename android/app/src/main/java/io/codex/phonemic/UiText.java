package io.codex.phonemic;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

final class UiText {
    private static final Map<String, String> EN = new HashMap<>();
    static {
        EN.put("Microfone e fone do computador no celular", "Your phone as a microphone and PC headphones");
        EN.put("STATUS DA CONEXÃO", "CONNECTION STATUS");
        EN.put("Pronto para conectar", "Ready to connect");
        EN.put("O áudio permanece entre os seus dispositivos.", "Audio stays between your devices.");
        EN.put("Conectar ao computador", "Connect to your computer");
        EN.put("Escolha como o celular vai trabalhar e por qual conexão.", "Choose an audio mode and connection type.");
        EN.put("Celular como microfone", "Phone as microphone");
        EN.put("Celular como fone do PC", "Phone as PC headphones");
        EN.put("Microfone e fone ao mesmo tempo", "Microphone and headphones");
        EN.put("Usar celular como", "Audio mode");
        EN.put("USB · cabo", "USB · cable");
        EN.put("Conexão", "Connection");
        EN.put("Endereço do computador", "Computer address");
        EN.put("USB usa Depuração USB e ADB reverso. No Linux, clique em Preparar USB antes de conectar.", "For USB, enable USB debugging and select Prepare USB on Linux before connecting.");
        EN.put("Código de conexão", "Connection code");
        EN.put("Código da sessão", "Session code");
        EN.put("Conectar", "Connect");
        EN.put("Desconectar", "Disconnect");
        EN.put("Configurações de áudio", "Audio settings");
        EN.put("Fechar configurações", "Close settings");
        EN.put("Ajuste a qualidade e a captura para a sua rede e o seu microfone.", "Adjust quality and capture for your network and microphone.");
        EN.put("128 kb/s · economia de rede", "128 kb/s · low bandwidth");
        EN.put("256 kb/s · equilibrado", "256 kb/s · balanced");
        EN.put("384 kb/s · voz detalhada", "384 kb/s · detailed voice");
        EN.put("768 kb/s · qualidade máxima", "768 kb/s · maximum quality");
        EN.put("Microfone padrão", "Default microphone");
        EN.put("Voz com processamento do sistema", "System voice processing");
        EN.put("Perfil de captura", "Capture profile");
        EN.put("As mudanças valem na próxima conexão. Qualidade mais alta usa mais dados da rede.", "Changes apply on the next connection. Higher quality uses more network data.");
        EN.put("Sobre o PhoneMic", "About PhoneMic");
        EN.put("Toque em um perfil para copiar.", "Tap a profile to copy it.");
        EN.put("Fechar", "Close");
        EN.put(" copiado", " copied");
        EN.put("Mantenha a notificação PhoneMic ativa durante a transmissão.", "Keep the PhoneMic notification active while streaming.");
        EN.put("No modo fone, o Android envia o som para a saída selecionada no celular. Conecte seu fone por cabo ou Bluetooth.", "In headphones mode, Android uses the selected audio output. Connect wired or Bluetooth headphones on your phone.");
        EN.put("Informe o endereço exibido no computador", "Enter the address shown on your computer");
        EN.put("O código deve ter 32 caracteres hexadecimais", "The code must contain 32 hexadecimal characters");
        EN.put("Porta inválida", "Invalid port");
        EN.put("Conectando a ", "Connecting to ");
        EN.put("Desconectado", "Disconnected");
        EN.put("A permissão do microfone é necessária", "Microphone permission is required");
        EN.put("Enviando o microfone do celular", "Sending phone microphone audio");
        EN.put("Recebendo o som do computador", "Receiving computer audio");
        EN.put("Microfone e áudio do computador ativos", "Microphone and computer audio active");
        EN.put("Conectando", "Connecting");
        EN.put("Conectado", "Connected");
        EN.put("Falha na conexão. Confira o endereço e o servidor.", "Connection failed. Check the address and server.");
    }
    private UiText() {}
    static String t(String text) {
        return "pt".equals(Locale.getDefault().getLanguage()) ? text : EN.getOrDefault(text, text);
    }
}
