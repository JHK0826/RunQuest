#!/usr/bin/env bash
# RunQuest Firestore 보안 규칙 배포 (firestore.rules → Firebase 프로젝트)
#
# 사용법:  bash tools/deploy_firebase.sh [--check] [프로젝트 ID]
#   --check      실제로 바꾸지 않고 규칙 문법만 검사 (dry run)
#   프로젝트 ID   생략하면 app/google-services.json 의 project_id 를 쓴다
#
# 필요: Node.js 18 이상 (https://nodejs.org). Firebase CLI(firebase-tools)가 없으면 npx 로 받아서 실행한다.
# 처음 한 번은 브라우저가 열려 Firebase 프로젝트 주인 Google 계정으로 로그인한다.
# macOS·Linux 터미널과 Windows Git Bash 에서 동작한다.
set -euo pipefail
trap 'echo "오류: 스크립트 ${LINENO}번째 줄에서 멈췄습니다. 위 메시지를 확인하세요." >&2' ERR

REPO="$(cd "$(dirname "$0")/.." && pwd)"
cd "$REPO"

CHECK=""
PROJECT=""
for arg in "$@"; do
  case "$arg" in
    --check | --dry-run) CHECK="--dry-run" ;;
    -h | --help) sed -n '2,10p' "$0"; exit 0 ;;
    *) PROJECT="$arg" ;;
  esac
done

# 프로젝트 ID: 인자 > app/google-services.json
if [ -z "$PROJECT" ]; then
  if [ ! -f app/google-services.json ]; then
    echo "app/google-services.json 이 없습니다. 프로젝트 ID 를 직접 적어 주세요:" >&2
    echo "  bash tools/deploy_firebase.sh <프로젝트 ID>" >&2
    echo "(Firebase 콘솔 > 프로젝트 설정 > 일반 > 프로젝트 ID)" >&2
    exit 1
  fi
  PROJECT="$(sed -n 's/.*"project_id"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' app/google-services.json | head -n 1)"
  if [ -z "$PROJECT" ]; then
    echo "app/google-services.json 에서 project_id 를 찾지 못했습니다. 프로젝트 ID 를 직접 적어 주세요." >&2
    exit 1
  fi
fi

# Firebase CLI: 설치돼 있으면 그대로, 없으면 npx 로 실행 (처음 한 번 내려받느라 조금 걸림)
if command -v firebase >/dev/null 2>&1; then
  FIREBASE=(firebase)
elif command -v npx >/dev/null 2>&1; then
  FIREBASE=(npx --yes firebase-tools@13)
else
  echo "Firebase CLI 와 npx 를 찾을 수 없습니다. Node.js 18 이상을 설치한 뒤 다시 실행하세요: https://nodejs.org" >&2
  echo "(또는 npm install -g firebase-tools)" >&2
  exit 1
fi

echo "프로젝트: $PROJECT"
echo "규칙 파일: firestore.rules"

# 로그인 (이미 로그인했으면 그대로 넘어감). Git Bash 에서도 브라우저가 열린다.
if ! "${FIREBASE[@]}" login:list 2>/dev/null | grep -q "@"; then
  echo "Firebase 로그인이 필요합니다. 브라우저에서 프로젝트 주인 Google 계정으로 로그인하세요."
  if ! "${FIREBASE[@]}" login; then
    # 오래된 Git Bash(mintty)는 Node 의 질문 창을 띄우지 못해 로그인이 실패할 수 있다.
    # 로그인 정보는 컴퓨터에 한 번 저장되면 Git Bash 에서도 그대로 쓰인다.
    echo "로그인하지 못했습니다. PowerShell 이나 명령 프롬프트에서 한 번만 로그인한 뒤 다시 실행하세요:" >&2
    echo "  npx --yes firebase-tools@13 login" >&2
    exit 1
  fi
fi

if [ -n "$CHECK" ]; then
  echo "문법 검사만 합니다 (배포하지 않음)…"
else
  echo "보안 규칙을 배포합니다…"
fi
"${FIREBASE[@]}" deploy --only firestore:rules --project "$PROJECT" $CHECK

if [ -n "$CHECK" ]; then
  echo "규칙에 문제가 없습니다. 배포하려면 --check 없이 다시 실행하세요."
else
  echo "완료: Firebase 콘솔 > Firestore Database > 규칙 탭에서 게시 시각을 확인할 수 있습니다."
fi
