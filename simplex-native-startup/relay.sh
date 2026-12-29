#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
exec bwrap --ro-bind /usr /usr --symlink usr/bin /bin --ro-bind /lib /lib --ro-bind /lib64 /lib64 --ro-bind /etc/ssl /etc/ssl --ro-bind /etc/passwd /etc/passwd --ro-bind /etc/group /etc/group --proc /proc --dev /dev --tmpfs /tmp --bind "$PWD/relay/config" /etc/opt/simplex --bind "$PWD/relay/log" /var/opt/simplex --ro-bind "$PWD/downloads/smp-server" /smp-server --ro-bind "$PWD/relay-loopback.so" /loopback_only.so --setenv LD_PRELOAD /loopback_only.so /smp-server "$@"
