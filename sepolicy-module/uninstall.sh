#!/system/bin/sh
# Only the SELinux rule and its boot marker are removed with this module. The hook's own state (hide choices, names,
# icons) lives in /data/system/hfw and is deliberately kept, so removing this module never wipes the user's configuration.
rm -f /data/system/hfw/sepolicy_ready
exit 0
