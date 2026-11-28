#!/usr/bin/env bash
# RunQuest 정식 서명 키 만들기 (한 번만 실행)
#
# 사용법:  bash tools/make_release_keystore.sh [출력 폴더]   (기본: ~/runquest-release-key)
#
# 만드는 것 (출력 폴더, 저장소 밖):
#   runquest-release.jks   서명 키 (잃어버리면 같은 앱으로 업데이트할 수 없음 → 안전한 곳에 백업)
#   secrets.txt            GitHub Actions secret 4개 값과 Firebase 에 등록할 SHA-1·SHA-256
#
# 필요: keytool (JDK 17 이상, Android Studio 에 포함: <Android Studio>/jbr/bin/keytool)
# macOS·Linux 터미널과 Windows Git Bash 에서 동작한다.
set -euo pipefail
trap 'echo "오류: 스크립트 ${LINENO}번째 줄에서 멈췄습니다. 위 메시지를 확인하세요." >&2' ERR

OUT="${1:-$HOME/runquest-release-key}"
ALIAS="runquest"
JKS="$OUT/runquest-release.jks"
SECRETS="$OUT/secrets.txt"

if ! command -v keytool >/dev/null 2>&1; then
  echo "keytool 을 찾을 수 없습니다. JDK 17+ 를 설치하거나 Android Studio 의 jbr/bin 을 PATH 에 추가하세요." >&2
  exit 1
fi
if [ -e "$JKS" ]; then
  if [ ! -s "$SECRETS" ]; then
    # 예전 버전 스크립트가 키만 만들고 멈춘 경우: 비밀번호를 알 수 없어 이 키는 쓸 수 없다
    echo "이전 실행이 중간에 멈춰 $JKS 만 있고 secrets.txt 가 없습니다." >&2
    echo "이 키는 비밀번호를 알 수 없어 쓸 수 없습니다. 아무 데도 등록하지 않았다면 지우고 다시 실행하세요:" >&2
    echo "  rm \"$JKS\"" >&2
  else
    echo "이미 $JKS 가 있습니다. 덮어쓰지 않습니다 (키를 바꾸면 기존 설치 앱을 업데이트할 수 없음)." >&2
  fi
  exit 1
fi
# 저장소 안에 만들면 실수로 커밋할 수 있으므로 막는다 (출력 폴더가 있으면 그 폴더, 없으면 상위 폴더로 판단)
REPO="$(cd "$(dirname "$0")/.." && pwd)"
TARGET="$OUT"; [ -d "$TARGET" ] || TARGET="$(dirname "$OUT")"
case "$(cd "$TARGET" 2>/dev/null && pwd)/" in
  "$REPO"/*)
    echo "출력 폴더가 저장소 안입니다. 실수로 커밋하지 않도록 저장소 밖 폴더를 지정하세요." >&2
    exit 1 ;;
esac

mkdir -p "$OUT"
chmod 700 "$OUT" 2>/dev/null || true
umask 077

# PKCS12 키스토어는 저장소 비밀번호와 키 비밀번호가 같아야 한다. 영문·숫자 28자.
PASSWORD=""
while [ "${#PASSWORD}" -lt 28 ]; do
  PASSWORD="$PASSWORD$(od -An -N64 -tx1 /dev/urandom | tr -dc 'a-f0-9')"
done
PASSWORD="${PASSWORD:0:28}"

# keytool 메시지는 영어로 받는다 (Windows 등에서 한국어·다른 인코딩으로 나와 지문을 못 찾는 일 방지)
KT_LANG=(-J-Duser.language=en -J-Duser.country=US)

echo "서명 키를 만드는 중입니다 (RSA 4096, 10초 정도 걸릴 수 있음)…"
if ! GEN_LOG="$(keytool "${KT_LANG[@]}" -genkeypair -v \
  -keystore "$JKS" -storetype PKCS12 \
  -alias "$ALIAS" -keyalg RSA -keysize 4096 -validity 10000 \
  -storepass "$PASSWORD" -keypass "$PASSWORD" \
  -dname "CN=RunQuest, O=RunQuest" 2>&1)"; then
  echo "keytool 이 키를 만들지 못했습니다:" >&2
  echo "$GEN_LOG" >&2
  rm -f "$JKS"
  exit 1
fi
chmod 600 "$JKS" 2>/dev/null || true

# 비밀번호는 이 파일에만 남으므로, 다른 작업보다 먼저 저장한다
B64="$(base64 < "$JKS" | tr -d '\r\n')"
cat > "$SECRETS" <<EOF
# RunQuest 정식 서명 키 정보 — 다른 사람과 공유하지 마세요.
# GitHub 저장소 > Settings > Secrets and variables > Actions > New repository secret 에 아래 4개를 등록합니다.

RELEASE_KEYSTORE_BASE64=$B64

RELEASE_KEYSTORE_PASSWORD=$PASSWORD
RELEASE_KEY_ALIAS=$ALIAS
RELEASE_KEY_PASSWORD=$PASSWORD
EOF

# 지문 (Firebase 용). 못 읽어도 멈추지 않고 방법을 안내한다.
LIST="$(keytool "${KT_LANG[@]}" -list -v -keystore "$JKS" -storepass "$PASSWORD" -alias "$ALIAS" 2>&1 || true)"
FINGERPRINTS="$(printf '%s\n' "$LIST" | tr -d '\r' | grep -E 'SHA1:|SHA256:' | sed 's/^[[:space:]]*//' || true)"
{
  echo
  echo "# Firebase 콘솔 > 프로젝트 설정 > 내 앱(com.runquest.app) > 디지털 지문 추가 (Google 로그인용)"
  if [ -n "$FINGERPRINTS" ]; then
    echo "$FINGERPRINTS"
  else
    echo "# 지문을 자동으로 읽지 못했습니다. 아래 명령의 출력에서 SHA1·SHA256 줄을 찾으세요 (비밀번호는 위 RELEASE_KEYSTORE_PASSWORD):"
    echo "#   keytool -list -v -keystore \"$JKS\" -alias $ALIAS"
  fi
} >> "$SECRETS"
chmod 600 "$SECRETS" 2>/dev/null || true

echo
echo "서명 키를 만들었습니다."
echo "  키:     $JKS"
echo "  정보:   $SECRETS"
echo
echo "다음 할 일:"
echo "  1) $SECRETS 의 4개 값을 GitHub Actions secret 으로 등록 (README '서명 키 만들기' 참고)"
if [ -n "$FINGERPRINTS" ]; then
  echo "  2) Firebase 를 쓰면 아래 지문을 Firebase 콘솔에 추가한 뒤 google-services.json 을 다시 받기"
  echo "$FINGERPRINTS" | sed 's/^/       /'
else
  echo "  2) 지문을 자동으로 읽지 못했습니다. Firebase 를 쓰면 secrets.txt 끝의 안내대로 확인하세요." >&2
  echo "     keytool 출력:" >&2
  printf '%s\n' "$LIST" | head -20 | sed 's/^/       /' >&2
fi
echo "  3) 키 파일과 secrets.txt 를 비밀번호 관리자·외장 저장소 등 안전한 곳에 백업"
