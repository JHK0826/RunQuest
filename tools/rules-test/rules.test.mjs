// Firestore 보안 규칙(../../firestore.rules)을 Firebase 에뮬레이터에서 검사한다.
// 실기기 테스트 S-05(다른 사용자 데이터 차단)·S-06(본인 데이터 허용)을 콘솔 규칙 플레이그라운드 대신 확인하고,
// 랭킹·월드보스·친구 코드·공개 프로필의 쓰기 제한도 함께 본다.
//
// 실행: cd tools/rules-test && npm install && npm test
// (firebase emulators:exec 가 Firestore 에뮬레이터를 띄우고 이 파일을 실행한다. demo- 프로젝트라 로그인이 필요 없다)
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { doc, getDoc, setDoc, deleteDoc } from 'firebase/firestore';

const rules = readFileSync(new URL('../../firestore.rules', import.meta.url), 'utf8');
const env = await initializeTestEnvironment({ projectId: 'demo-runquest', firestore: { rules } });

// 미리 넣어 둘 데이터 (규칙을 거치지 않고 넣는다)
await env.withSecurityRulesDisabled(async (ctx) => {
  const db = ctx.firestore();
  await setDoc(doc(db, 'users/userA'), { nickname: '가상러너' });
  await setDoc(doc(db, 'users/userA/runs/run1'), { distanceMeters: 5000 });
  await setDoc(doc(db, 'users/userB'), { nickname: '새벽질주' });
  await setDoc(doc(db, 'users/userB/runs/run1'), { distanceMeters: 3000 });
  await setDoc(doc(db, 'friend_codes/ABC123'), { uid: 'userB' });
});

const a = env.authenticatedContext('userA').firestore();
const guest = env.unauthenticatedContext().firestore();

const rank = (value, extra = {}) => ({ nickname: '가상러너', value, level: 3, ...extra });
const boss = (damage) => ({ nickname: '가상러너', damage, runCount: 2 });

const cases = [
  // S-05: 다른 사용자 데이터
  ['S-05', 'A가 users/B 읽기', 'fail', () => getDoc(doc(a, 'users/userB'))],
  ['S-05', 'A가 users/B/runs 기록 읽기', 'fail', () => getDoc(doc(a, 'users/userB/runs/run1'))],
  ['S-05', 'A가 users/B/runs 에 기록 쓰기', 'fail', () => setDoc(doc(a, 'users/userB/runs/fake'), { distanceMeters: 1 })],
  ['S-05', '로그인 안 한 사용자가 users/A 읽기', 'fail', () => getDoc(doc(guest, 'users/userA'))],
  // S-06: 본인 데이터
  ['S-06', 'A가 users/A 읽기', 'ok', () => getDoc(doc(a, 'users/userA'))],
  ['S-06', 'A가 users/A/runs 기록 읽기', 'ok', () => getDoc(doc(a, 'users/userA/runs/run1'))],
  ['S-06', 'A가 users/A/runs 에 기록 쓰기', 'ok', () => setDoc(doc(a, 'users/userA/runs/run2'), { distanceMeters: 2000 })],
  // 랭킹·월드보스: 본인 항목만, 값 범위 검사
  ['랭킹', 'A가 자기 랭킹 항목 쓰기', 'ok', () => setDoc(doc(a, 'rankings/dist_W2026-49_ALL/entries/userA'), rank(5000))],
  ['랭킹', 'A가 B의 랭킹 항목 쓰기', 'fail', () => setDoc(doc(a, 'rankings/dist_W2026-49_ALL/entries/userB'), rank(5000))],
  ['랭킹', '음수 값', 'fail', () => setDoc(doc(a, 'rankings/dist_W2026-49_ALL/entries/userA'), rank(-1))],
  ['랭킹', '닉네임 13자', 'fail', () => setDoc(doc(a, 'rankings/dist_W2026-49_ALL/entries/userA'), rank(1, { nickname: '가'.repeat(13) }))],
  ['랭킹', '로그인 안 한 사용자가 랭킹 읽기', 'fail', () => getDoc(doc(guest, 'rankings/dist_W2026-49_ALL/entries/userA'))],
  ['월드보스', 'A가 자기 피해 기록 쓰기', 'ok', () => setDoc(doc(a, 'world_boss/W2026-49/entries/userA'), boss(18420))],
  ['월드보스', '피해 1억 이상', 'fail', () => setDoc(doc(a, 'world_boss/W2026-49/entries/userA'), boss(100000000))],
  ['월드보스', 'A가 B의 피해 기록 지우기', 'fail', () => deleteDoc(doc(a, 'world_boss/W2026-49/entries/userB'))],
  // 친구 코드·공개 프로필
  ['친구 코드', '남의 uid 로 코드 만들기', 'fail', () => setDoc(doc(a, 'friend_codes/ZZZ999'), { uid: 'userB' })],
  ['친구 코드', '남의 코드 지우기', 'fail', () => deleteDoc(doc(a, 'friend_codes/ABC123'))],
  ['친구 코드', '내 코드 만들기', 'ok', () => setDoc(doc(a, 'friend_codes/QWE456'), { uid: 'userA' })],
  ['공개 프로필', '빈 닉네임', 'fail', () => setDoc(doc(a, 'public_profiles/userA'), { nickname: '' })],
  ['공개 프로필', 'B의 프로필 쓰기', 'fail', () => setDoc(doc(a, 'public_profiles/userB'), { nickname: '가짜' })],
  ['공개 프로필', '내 프로필 쓰기', 'ok', () => setDoc(doc(a, 'public_profiles/userA'), { nickname: '가상러너' })],
];

let failed = 0;
for (const [id, name, expect, run] of cases) {
  let result;
  try {
    await (expect === 'ok' ? assertSucceeds(run()) : assertFails(run()));
    result = '통과';
  } catch (e) {
    result = '실패';
    failed++;
  }
  console.log(`| ${id} | ${name} | ${expect === 'ok' ? '허용' : '거부'} | ${result} |`);
}
await env.cleanup();
console.log(`\n${cases.length}개 중 ${cases.length - failed}개 통과`);
process.exit(failed === 0 ? 0 : 1);
