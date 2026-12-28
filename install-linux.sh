#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
data=${XDG_DATA_HOME:-"$HOME/.local/share"}
bin="$HOME/.local/bin"
install -d "$data/phonemic" "$data/applications" "$data/icons/hicolor/scalable/apps" "$bin"
install -m 644 "$root/linux/phone_mic.py" "$data/phonemic/phone_mic.py"
install -m 644 "$root/linux/org.phonemic.PhoneMic.svg" "$data/icons/hicolor/scalable/apps/org.phonemic.PhoneMic.svg"
# Use an absolute launcher path in the desktop entry so desktop environments
# can find it even when ~/.local/bin is absent from their PATH.
python3 - "$root/linux/org.phonemic.PhoneMic.desktop" "$data/applications/org.phonemic.PhoneMic.desktop" "$bin/phonemic" <<'PY'
from pathlib import Path
import sys
source, target, launcher = map(Path, sys.argv[1:])
escaped = str(launcher).replace('\\', '\\\\').replace('"', '\\"').replace('`', '\\`').replace('$', '\\$')
target.write_text(source.read_text().replace('Exec=phonemic', 'Exec="' + escaped + '"'))
PY
cat > "$bin/phonemic" <<'LAUNCHER'
#!/bin/sh
exec /usr/bin/python3 "${XDG_DATA_HOME:-$HOME/.local/share}/phonemic/phone_mic.py" "$@"
LAUNCHER
chmod 755 "$bin/phonemic"
printf '%s\n' "PhoneMic installed. Open it from your application menu." "Terminal launcher: $bin/phonemic"
