# PhoneMic

Use um celular Android como microfone, como fone do computador Linux ou nas duas funções ao mesmo tempo. Conecte por Wi-Fi local ou cabo USB.

[English](README.md)

## Como começar

### Linux

O PhoneMic usa Python 3, GTK 3 com PyGObject e as ferramentas de linha de comando do PulseAudio (`pactl`, `pacat`, `parec`). São aceitos PulseAudio e PipeWire com o serviço de compatibilidade PulseAudio. O comando opcional `ip` ajuda a listar interfaces de rede. Para USB, instale também Android Platform Tools (`adb`) e deixe-o disponível no PATH.

Instale os pacotes da sua distribuição. No Debian ou Ubuntu:

```sh
sudo apt install python3 python3-gi gir1.2-gtk-3.0 pulseaudio-utils
# Opcional, para USB
sudo apt install adb
```

No Fedora:

```sh
sudo dnf install python3-gobject gtk3 pulseaudio-utils
# Opcional, para USB
sudo dnf install android-tools
```

Se o ambiente usa PipeWire, o serviço de compatibilidade PulseAudio precisa estar em execução. No Arch Linux com PipeWire:

```sh
sudo pacman -S python python-gobject gtk3 libpulse pipewire-pulse
# Opcional, para USB
sudo pacman -S android-tools
```

Na pasta do repositório, instale para o usuário atual:

```sh
./install-linux.sh
```

Abra **PhoneMic** no menu de aplicativos ou execute `~/.local/bin/phonemic`. Também é possível executar diretamente com `/usr/bin/python3 linux/phone_mic.py`. Para desinstalar, execute `./uninstall-linux.sh`.

### Android

Instale o APK de uma versão publicada ou compile o aplicativo conforme as instruções abaixo. É necessário Android 8.0 ou superior. Permita o acesso ao microfone quando usar esse modo. Para usar fones com fio ou Bluetooth, conecte-os ao celular e selecione a saída de mídia desejada no Android.

### Conexão por Wi-Fi

1. Coloque os dois dispositivos na mesma rede local.
2. Abra o PhoneMic no Linux e selecione **Iniciar servidor**.
3. No Android, escolha o modo de áudio e Wi-Fi. Informe o endereço e o código da sessão exibidos no Linux.
4. Selecione **Conectar**. No aplicativo de chamadas ou gravação do Linux, escolha **PhoneMic** como entrada quando usar o microfone do celular.

Para ouvir o PC no celular, o PhoneMic captura a saída padrão atual do Linux. Selecione a saída desejada nas configurações de som do ambiente de trabalho antes de conectar. O celular usa a saída de mídia selecionada no Android.

### Conexão por USB

1. Ative a depuração USB no Android, conecte um cabo que transmita dados e autorize o computador no celular.
2. Inicie o servidor no Linux, abra **Conexão USB** e selecione **Preparar USB**.
3. Escolha USB no Android, informe o código da sessão e selecione **Conectar**.

O USB usa encaminhamento reverso do ADB. Wi-Fi e USB usam os mesmos formatos de áudio. A latência depende dos dispositivos, do sistema de áudio e da conexão.

## Configurações de áudio

O Android oferece taxas de microfone PCM mono de 8, 16, 24 e 48 kHz, equivalentes a 128, 256, 384 e 768 kb/s de áudio bruto. As mudanças entram em vigor na próxima conexão. A reprodução do PC usa PCM estéreo de 48 kHz. O microfone virtual do Linux opera a 48 kHz.

Entre 23 e 27 de dezembro de cada ano, o aplicativo exibe uma leve neve usando a data local do dispositivo. As preferências de animação do sistema são respeitadas.

## Compilar o Android

Instale JDK 17 e Android SDK Platform 35, incluindo as ferramentas de compilação. Defina `ANDROID_HOME` para a pasta do SDK ou configure o caminho em `android/local.properties`.

```sh
cd android
./gradlew assembleDebug
```

O APK de depuração será criado em `android/app/build/outputs/apk/debug/`. Para uma versão pública, compile e assine um APK de lançamento com sua própria chave usando o processo padrão do Android. Mantenha a chave fora do repositório.

## Estrutura

- `linux/` contém o aplicativo GTK e os arquivos de integração com o ambiente de trabalho.
- `android/` contém o aplicativo Android e o Gradle Wrapper.
- `install-linux.sh` e `uninstall-linux.sh` gerenciam a instalação local no Linux.

O áudio trafega entre os dispositivos por TCP local ou encaminhamento USB. O transporte atual não cifra o áudio. Use uma rede local confiável. O código da sessão aparece no Linux quando o servidor é iniciado.

## Créditos e licença

Criado por 1bitkj. O Android usa Material Components for Android. O código do PhoneMic é distribuído sob a [licença MIT](LICENSE). As dependências mantêm suas respectivas licenças.

## Contribuições

Consulte [CONTRIBUTING.md](CONTRIBUTING.md).
