#!/bin/sh
set -eu
data=${XDG_DATA_HOME:-"$HOME/.local/share"}
rm -f "$data/phonemic/phone_mic.py" \
    "$data/applications/org.phonemic.PhoneMic.desktop" \
    "$data/icons/hicolor/scalable/apps/org.phonemic.PhoneMic.svg" \
    "$HOME/.local/bin/phonemic"
rmdir "$data/phonemic" 2>/dev/null || true
printf '%s\n' "PhoneMic removed."
