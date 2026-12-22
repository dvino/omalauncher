#!/usr/bin/env bash
set -euo pipefail
umask 077
repo=dvino/omalauncher
run=50970965744
bootstrap=https://raw.githubusercontent.com/dvino/omalauncher/a78050ec4379d070587550c4b464c73b643f367c/scripts/setup-private-space-test-signing.sh
die() { printf '%s\n' "$*" >&2; exit 1; }
command -v pacman >/dev/null || die 'Открой Linux-терминал обычного Omalauncher (Arch).'
packages=()
command -v gh >/dev/null || packages+=(github-cli)
command -v curl >/dev/null || packages+=(curl)
command -v openssl >/dev/null || packages+=(openssl)
command -v keytool >/dev/null || packages+=(jdk21-openjdk)
if (( ${#packages[@]} )); then
  install=(pacman)
  if (( EUID != 0 )); then
    command -v sudo >/dev/null || die 'Для установки пакетов внутри Arch нужны sudo или root.'
    install=(sudo pacman)
  fi
  "${install[@]}" -S --needed --noconfirm "${packages[@]}" || die 'pacman не смог поставить пакеты. Не обновляю весь Arch автоматически; пришли текст ошибки.'
fi
export PATH="$PATH:/usr/lib/jvm/java-21-openjdk/bin"
export GH_HOST=github.com
if ! gh api --hostname github.com user --jq .login >/dev/null 2>&1; then
  printf '%s\n' 'Если браузер не открылся, открой https://github.com/login/device на телефоне. Введи код из терминала и подтверди вход как dvino.'
  gh auth login --hostname github.com --web --git-protocol https </dev/tty
fi
[[ $(gh api --hostname github.com user --jq .login) == dvino ]] || die 'Активен другой аккаунт. Выбери dvino через gh auth switch или добавь его через gh auth login.'
tmp=$(mktemp)
trap 'rm -f -- "$tmp"' EXIT
curl --proto '=https' -fsSL "$bootstrap" -o "$tmp"
bash "$tmp"
state=$(gh run view "$run" -R "$repo" --json status,conclusion --jq '.status + ":" + (.conclusion // "")')
case "$state" in
  completed:failure|completed:cancelled|completed:timed_out) gh run rerun "$run" -R "$repo" ;;
  completed:success|queued:*|in_progress:*|requested:*|pending:*|waiting:*) ;;
  *) die "Неожиданный статус Actions: $state. Сборку не перезапускаю." ;;
esac
printf '\nGitHub Actions: https://github.com/%s/actions/runs/%s\n' "$repo" "$run"
