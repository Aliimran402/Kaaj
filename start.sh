#!/bin/sh
set -eu
cd -P "$(dirname "$0")"

has_node() {
  node -e "process.exit(Number(process.versions.node.split('.')[0]) >= 24 ? 0 : 1)" >/dev/null 2>&1 &&
    npm ci --help >/dev/null 2>&1
}

ensure_download_tools() {
  if command -v tar >/dev/null && { command -v curl >/dev/null || command -v wget >/dev/null; }; then
    return
  fi
  elevate=
  if [ "$(id -u)" != 0 ]; then elevate=sudo; fi
  if command -v apt-get >/dev/null; then
    $elevate apt-get update
    $elevate apt-get install -y --no-remove ca-certificates curl tar gzip
  elif command -v dnf >/dev/null; then
    $elevate dnf install -y ca-certificates curl tar gzip
  else
    echo "Install tar and curl or wget, then run sh start.sh again." >&2
    exit 1
  fi
}

# The same Node version as the Maven web profile, with hashes from the release's SHASUMS256.txt.
install_node() {
  ensure_download_tools
  echo "Installing Node.js 24 and npm in target/tools..."
  mkdir -p target/tools
  archive=$(mktemp target/tools/node.XXXXXXXX)
  trap 'rm -f "$archive"' EXIT
  url="https://nodejs.org/dist/v24.20.0/$dist.tar.gz"
  if command -v curl >/dev/null; then
    curl -fSL --retry 2 "$url" -o "$archive"
  else
    wget -O "$archive" "$url"
  fi
  if command -v sha256sum >/dev/null; then
    printf '%s  %s\n' "$checksum" "$archive" | sha256sum -c -
  else
    printf '%s  %s\n' "$checksum" "$archive" | shasum -a 256 -c -
  fi
  tar -xzf "$archive" -C target/tools
  rm -f "$archive"
  trap - EXIT
}

if ! has_node; then
  case "$(uname -s)-$(uname -m)" in
    Linux-x86_64)
      platform=linux-x64
      checksum=855d581f8a4eb1a8117e3426de25fe02770592febcfb31369aee1ffbfee9e8ec ;;
    Linux-aarch64|Linux-arm64)
      platform=linux-arm64
      checksum=3515603e2487879a39bc75716f1a2affd027500c64ba50e845cf72cb33219013 ;;
    Darwin-x86_64)
      platform=darwin-x64
      checksum=9e5b2644cf107befb6aefca676b96d3296bc10138096f022ed378d6233ed81f4 ;;
    Darwin-arm64)
      platform=darwin-arm64
      checksum=40e5607e5ecb3db9192723776da2d75d966260fc74a7a9e731c1bd67dda96bc8 ;;
    *) echo "Install Node.js 24 or newer with npm for this platform, or run start.cmd on Windows." >&2; exit 1 ;;
  esac
  dist="node-v24.20.0-$platform"
  export PATH="$PWD/target/tools/$dist/bin:$PATH"
  has_node || install_node
  has_node || { echo "Unable to run Node.js 24 and npm on this machine." >&2; exit 1; }
fi

exec node scripts/start.mjs
