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
set -euo pipefail

OUT="${1:-$HOME/runquest-release-key}"
ALIAS="runquest"
JKS="$OUT/runquest-release.jks"
SECRETS="$OUT/secrets.txt"

if ! command -v keytool >/dev/null 2>&1; then
  echo "keytool 을 찾을 수 없습니다. JDK 17+ 를 설치하거나 Android Studio 의 jbr/bin 을 PATH 에 추가하세요." >&2
  exit 1
fi
if [ -e "$JKS" ]; then
  echo "이미 $JKS 가 있습니다. 덮어쓰지 않습니다 (키를 바꾸면 기존 설치 앱을 업데이트할 수 없음)." >&2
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
chmod 700 "$OUT"
# PKCS12 키스토어는 저장소 비밀번호와 키 비밀번호가 같아야 한다
PASSWORD="$(head -c 24 /dev/urandom | base64 | tr -d '/+=' | head -c 28)"

keytool -genkeypair -v \
  -keystore "$JKS" -storetype PKCS12 \
  -alias "$ALIAS" -keyalg RSA -keysize 4096 -validity 10000 \
  -storepass "$PASSWORD" -keypass "$PASSWORD" \
  -dname "CN=RunQuest, O=RunQuest" >/dev/null 2>&1
chmod 600 "$JKS"

FINGERPRINTS="$(keytool -list -v -keystore "$JKS" -storepass "$PASSWORD" -alias "$ALIAS" | grep -E 'SHA1:|SHA256:' | sed 's/^[[:space:]]*//')"
if base64 --help 2>&1 | grep -q -- '-w'; then B64="$(base64 -w0 "$JKS")"; else B64="$(base64 < "$JKS" | tr -d '\n')"; fi

umask 077
cat > "$SECRETS" <<EOF
# RunQuest 정식 서명 키 정보 — 다른 사람과 공유하지 마세요.
# GitHub 저장소 > Settings > Secrets and variables > Actions > New repository secret 에 아래 4개를 등록합니다.

RELEASE_KEYSTORE_BASE64=$B64

RELEASE_KEYSTORE_PASSWORD=$PASSWORD
RELEASE_KEY_ALIAS=$ALIAS
RELEASE_KEY_PASSWORD=$PASSWORD

# Firebase 콘솔 > 프로젝트 설정 > 내 앱(com.runquest.app) > 디지털 지문 추가 (Google 로그인용)
$FINGERPRINTS
EOF

echo "서명 키를 만들었습니다."
echo "  키:     $JKS"
echo "  정보:   $SECRETS"
echo
echo "다음 할 일:"
echo "  1) $SECRETS 의 4개 값을 GitHub Actions secret 으로 등록"
echo "     (gh CLI 가 있으면:  gh secret set RELEASE_KEYSTORE_BASE64 --body \"\$(grep ^RELEASE_KEYSTORE_BASE64= '$SECRETS' | cut -d= -f2-)\"  … 나머지 3개도 같은 방식)"
echo "  2) Firebase 를 쓰면 아래 지문을 Firebase 콘솔에 추가한 뒤 google-services.json 을 다시 받기"
echo "$FINGERPRINTS" | sed 's/^/       /'
echo "  3) 키 파일과 secrets.txt 를 비밀번호 관리자·외장 저장소 등 안전한 곳에 백업"
