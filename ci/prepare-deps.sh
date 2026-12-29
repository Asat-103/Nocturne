#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
# Only clean upstream dependency downloads. Nothing from a personal device, profile or signing store.
mkdir -p simplex-native-startup/downloads simplex-native-startup/relay/{config,log} android-native-sdk/jdk adapter-qa nocturne-towns/libs
fetch() {
  local url="$1" path="$2" digest="$3"
  if ! test -f "$path" || ! echo "$digest  $path" | sha256sum -c --status; then
    rm -f "$path"
    curl -fLsS --retry 2 --connect-timeout 15 --max-time 900 "$url" -o "$path"
  fi
  echo "$digest  $path" | sha256sum -c -
}
fetch 'https://github.com/simplex-chat/simplex-chat/releases/download/v7.1.10/simplex-desktop-ubuntu-22_04-x86_64.deb' simplex-native-startup/downloads/desktop.deb def4321ed6adf891415f7c660f2d282fef7a70bf9c70da118ebb92c4d748705f
fetch 'https://github.com/simplex-chat/simplexmq/releases/download/v7.2.0/smp-server-ubuntu-22_04-x86-64' simplex-native-startup/downloads/smp-server 7061b5da450f067934f8ce9a539690f79c732a6016cf2beeb1a6b4ecf262ee4f
fetch 'https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jdk_x64_linux_hotspot_21.0.13.1_2.tar.gz' android-native-sdk/jdk.tar.gz bb8a93f9ae6e7a693b2b721e85dbeff26ae1a77447985a8d7afcdd9c7cf6222e
fetch 'https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar' adapter-qa/json.jar 3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed
fetch 'https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar' nocturne-towns/libs/zxing-core-3.5.3.jar 8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82
dpkg-deb -x simplex-native-startup/downloads/desktop.deb simplex-native-startup/desktop
tar -xzf android-native-sdk/jdk.tar.gz -C android-native-sdk/jdk --strip-components=1 --no-same-owner
test -x android-native-sdk/jdk/bin/java
android-native-sdk/jdk/bin/java -version
(
  cd simplex-native-startup
  chmod u+x downloads/smp-server relay.sh
  gcc -O2 -Wall -shared -fPIC -o loopback_only.so loopback_only.c -ldl
  gcc -O2 -Wall -shared -fPIC -o relay-loopback.so relay-loopback.c -ldl
  if test -e relay/config/fingerprint; then
    echo 'Refusing to reuse a relay configuration: start from a clean CI checkout' >&2; exit 1
  fi
  ./relay.sh init -y --ip 127.0.0.1 --no-password --disable-web --source-code
  sed -i 's/^host = <hostnames>/host = 127.0.0.1/;s/^port = 5223,443/port = 15223/' relay/config/smp-server.ini
  grep -qx 'host = 127.0.0.1' relay/config/smp-server.ini
  grep -qx 'port = 15223' relay/config/smp-server.ini
  test -s relay/config/fingerprint
)
