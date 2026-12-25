import { useCallback, useEffect, useRef } from "react";

let sharedAudioContext = null;
let sharedAudioOutput = null;
let audioUnlocked = false;
let globalUnlockInstalled = false;
let lastPlayMs = 0;
let lastDicePlayMs = 0;

// 전체 게임 효과음 출력 배율 (+50% 볼륨 업 + 소프트 리미터로 클리핑 방지)
const SFX_MASTER_GAIN = 1.5;

const HAPTIC_PATTERNS = {
  tap: 10,
  card: 12,
  chip: [10, 24, 10],
  dice: [12, 20, 10, 18, 14],
  place: 16,
  turn: [14, 34, 18],
  bust: [28, 30, 28],
  win: [18, 36, 18, 36, 32],
};

const getSharedAudioContext = () => {
  if (typeof window === "undefined") return null;
  if (!sharedAudioContext) {
    const AudioContextCtor = window.AudioContext || window.webkitAudioContext;
    sharedAudioContext = AudioContextCtor ? new AudioContextCtor() : null;
  }
  return sharedAudioContext;
};

const getSharedAudioOutput = (ctx) => {
  if (!ctx) return null;
  if (sharedAudioOutput && sharedAudioOutput.context === ctx) {
    return sharedAudioOutput;
  }
  const masterGain = ctx.createGain();
  masterGain.gain.setValueAtTime(SFX_MASTER_GAIN, ctx.currentTime);
  if (typeof ctx.createDynamicsCompressor === "function") {
    const limiter = ctx.createDynamicsCompressor();
    limiter.threshold.setValueAtTime(-3, ctx.currentTime);
    limiter.knee.setValueAtTime(12, ctx.currentTime);
    limiter.ratio.setValueAtTime(12, ctx.currentTime);
    limiter.attack.setValueAtTime(0.003, ctx.currentTime);
    limiter.release.setValueAtTime(0.12, ctx.currentTime);
    masterGain.connect(limiter);
    limiter.connect(ctx.destination);
  } else {
    masterGain.connect(ctx.destination);
  }
  sharedAudioOutput = masterGain;
  return sharedAudioOutput;
};

export const unlockGameAudio = () => {
  const ctx = getSharedAudioContext();
  if (!ctx) return;
  audioUnlocked = true;
  if (ctx.state === "suspended") {
    ctx.resume().catch(() => {});
  }
};

const installGlobalAudioUnlock = () => {
  if (globalUnlockInstalled || typeof window === "undefined") return;
  globalUnlockInstalled = true;
  const onGesture = () => {
    unlockGameAudio();
  };
  window.addEventListener("pointerdown", onGesture, { passive: true, capture: true });
  window.addEventListener("touchstart", onGesture, { passive: true, capture: true });
  window.addEventListener("keydown", onGesture, { capture: true });
};

installGlobalAudioUnlock();

export const triggerGameHaptic = (kind = "tap") => {
  try {
    if (typeof navigator === "undefined" || typeof navigator.vibrate !== "function") return;
    if (typeof window !== "undefined" && window.matchMedia?.("(prefers-reduced-motion: reduce)")?.matches) return;
    const pattern = HAPTIC_PATTERNS[kind] ?? HAPTIC_PATTERNS.tap;
    navigator.vibrate(pattern);
  } catch {
    // 진동 미지원 환경 무시
  }
};

const isSoundMutedByUser = () => {
  try {
    return typeof window !== "undefined" && window.localStorage.getItem("docky.game.sound") === "false";
  } catch {
    return false;
  }
};

const playNoiseBurst = (ctx, { start, duration, filterFreq, q = 1.4, gainPeak = 0.14 }) => {
  const sampleCount = Math.max(128, Math.floor(ctx.sampleRate * duration));
  const buffer = ctx.createBuffer(1, sampleCount, ctx.sampleRate);
  const data = buffer.getChannelData(0);
  for (let i = 0; i < sampleCount; i += 1) {
    data[i] = (Math.random() * 2 - 1) * Math.exp(-i / (sampleCount * 0.36));
  }
  const src = ctx.createBufferSource();
  src.buffer = buffer;

  const filter = ctx.createBiquadFilter();
  filter.type = "bandpass";
  filter.frequency.setValueAtTime(filterFreq, start);
  filter.Q.setValueAtTime(q, start);

  const gain = ctx.createGain();
  gain.gain.setValueAtTime(0.0001, start);
  gain.gain.exponentialRampToValueAtTime(gainPeak, start + 0.008);
  gain.gain.exponentialRampToValueAtTime(0.0001, start + duration);

  src.connect(filter);
  filter.connect(gain);
  gain.connect(getSharedAudioOutput(ctx) || ctx.destination);
  src.start(start);
  src.stop(start + duration + 0.01);
};

const playTone = (ctx, { start, duration, freqFrom, freqTo = freqFrom, type = "sine", gainPeak = 0.12 }) => {
  const osc = ctx.createOscillator();
  const gain = ctx.createGain();
  osc.type = type;
  osc.frequency.setValueAtTime(freqFrom, start);
  if (freqTo !== freqFrom) {
    osc.frequency.exponentialRampToValueAtTime(Math.max(40, freqTo), start + duration);
  }
  gain.gain.setValueAtTime(0.0001, start);
  gain.gain.exponentialRampToValueAtTime(gainPeak, start + 0.012);
  gain.gain.exponentialRampToValueAtTime(0.0001, start + duration);
  osc.connect(gain);
  gain.connect(getSharedAudioOutput(ctx) || ctx.destination);
  osc.start(start);
  osc.stop(start + duration + 0.01);
};

/**
 * 프로시저럴 보드게임 Foley 사운드 엔진.
 * 외부 오디오 파일 없이 WebAudio로 목재 주사위·카드 스냅·세라믹 칩·승리 팡파르를 합성한다.
 */
const synthesizeFoley = (ctx, kind, options = {}) => {
  const now = ctx.currentTime + 0.005;

  try {
    if (kind === "dice") {
      // 목재/아이보리 주사위 4단 바운스 클랙
      playNoiseBurst(ctx, { start: now, duration: 0.055, filterFreq: 1450, q: 2.0, gainPeak: 0.24 });
      playTone(ctx, { start: now, duration: 0.045, freqFrom: 560, freqTo: 320, type: "triangle", gainPeak: 0.1 });
      playNoiseBurst(ctx, { start: now + 0.062, duration: 0.048, filterFreq: 1780, q: 2.2, gainPeak: 0.2 });
      playNoiseBurst(ctx, { start: now + 0.122, duration: 0.042, filterFreq: 2150, q: 2.5, gainPeak: 0.16 });
      playNoiseBurst(ctx, { start: now + 0.178, duration: 0.036, filterFreq: 2420, q: 2.6, gainPeak: 0.11 });
      playTone(ctx, { start: now + 0.13, duration: 0.07, freqFrom: 420, freqTo: 240, type: "triangle", gainPeak: 0.09 });
      return;
    }
    if (kind === "card") {
      // 깔끔한 종이 카드 플립/스냅
      playNoiseBurst(ctx, { start: now, duration: 0.075, filterFreq: 2400, q: 1.2, gainPeak: 0.15 });
      playTone(ctx, { start: now + 0.01, duration: 0.05, freqFrom: 340, freqTo: 220, type: "sine", gainPeak: 0.05 });
      return;
    }
    if (kind === "chip") {
      // 세라믹 칩 고음 2중 핑
      playTone(ctx, { start: now, duration: 0.095, freqFrom: 2480, freqTo: 2240, type: "sine", gainPeak: 0.09 });
      playTone(ctx, { start: now + 0.022, duration: 0.085, freqFrom: 3320, freqTo: 3060, type: "triangle", gainPeak: 0.06 });
      return;
    }
    if (kind === "place") {
      // 보드 타일/말 착지 우드 스냅
      playTone(ctx, { start: now, duration: 0.08, freqFrom: 260, freqTo: 135, type: "triangle", gainPeak: 0.14 });
      playNoiseBurst(ctx, { start: now, duration: 0.035, filterFreq: 980, q: 1.8, gainPeak: 0.11 });
      return;
    }
    if (kind === "bust") {
      playTone(ctx, { start: now, duration: 0.18, freqFrom: 260, freqTo: 120, type: "triangle", gainPeak: 0.14 });
      return;
    }
    if (kind === "win") {
      // 따뜻한 마림바 3화음 승리 팡파르
      playTone(ctx, { start: now, duration: 0.22, freqFrom: 523.25, type: "sine", gainPeak: 0.12 });
      playTone(ctx, { start: now + 0.085, duration: 0.24, freqFrom: 659.25, type: "sine", gainPeak: 0.12 });
      playTone(ctx, { start: now + 0.17, duration: 0.36, freqFrom: 783.99, type: "triangle", gainPeak: 0.14 });
      playTone(ctx, { start: now + 0.25, duration: 0.42, freqFrom: 1046.5, type: "sine", gainPeak: 0.11 });
      return;
    }
    if (kind === "hop") {
      // 마헤 거북이 칸별 점프: 스텝이 올라갈수록 펜타토닉 음정이 경쾌하게 상승!
      const pentatonic = [392.0, 440.0, 493.88, 587.33, 659.25, 783.99, 880.0, 987.77];
      const idx = Math.max(0, Number(options?.stepIndex || 0)) % pentatonic.length;
      const baseFreq = pentatonic[idx];
      playTone(ctx, { start: now, duration: 0.085, freqFrom: baseFreq * 0.92, freqTo: baseFreq * 1.12, type: "sine", gainPeak: 0.1 });
      playNoiseBurst(ctx, { start: now + 0.015, duration: 0.024, filterFreq: 1950, q: 1.4, gainPeak: 0.045 });
      return;
    }
    if (kind === "stack") {
      // 업고 가기 착지 스쿼시 바운스
      playTone(ctx, { start: now, duration: 0.13, freqFrom: 320, freqTo: 540, type: "triangle", gainPeak: 0.13 });
      playTone(ctx, { start: now + 0.06, duration: 0.11, freqFrom: 540, freqTo: 460, type: "sine", gainPeak: 0.08 });
      return;
    }
    if (kind === "splash") {
      // 버스트 파도 철썩 + 코믹 하강음
      playNoiseBurst(ctx, { start: now, duration: 0.24, filterFreq: 860, q: 0.9, gainPeak: 0.15 });
      playTone(ctx, { start: now + 0.02, duration: 0.26, freqFrom: 420, freqTo: 135, type: "triangle", gainPeak: 0.14 });
      return;
    }
    if (kind === "egg") {
      // 황금 알 획득 영롱한 Cmaj9 하프 아르페지오
      const notes = [523.25, 659.25, 783.99, 987.77, 1174.66];
      notes.forEach((freq, i) => {
        playTone(ctx, { start: now + i * 0.055, duration: 0.28, freqFrom: freq, type: "sine", gainPeak: 0.1 });
      });
      return;
    }
    if (kind === "diceCup") {
      // 라스베가스 가죽 주사위 컵 흔들림(4연타) + 펠트 테이블 다중 주사위 분산 착지(5연타)
      const cupShakes = [
        { offset: 0.0, freq: 1650, gain: 0.22 },
        { offset: 0.036, freq: 2150, gain: 0.19 },
        { offset: 0.072, freq: 1820, gain: 0.21 },
        { offset: 0.108, freq: 2380, gain: 0.17 },
      ];
      cupShakes.forEach((hit) => {
        playNoiseBurst(ctx, {
          start: now + hit.offset,
          duration: 0.032,
          filterFreq: hit.freq,
          q: 2.0,
          gainPeak: hit.gain,
        });
      });

      const tableBounces = [
        { offset: 0.148, freq: 1320, tone: 460, gain: 0.25 },
        { offset: 0.192, freq: 1760, tone: 520, gain: 0.21 },
        { offset: 0.238, freq: 2120, tone: 410, gain: 0.18 },
        { offset: 0.286, freq: 2480, tone: 340, gain: 0.14 },
        { offset: 0.338, freq: 2780, tone: 290, gain: 0.1 },
      ];
      tableBounces.forEach((hit) => {
        playNoiseBurst(ctx, {
          start: now + hit.offset,
          duration: 0.038,
          filterFreq: hit.freq,
          q: 2.2,
          gainPeak: hit.gain,
        });
        playTone(ctx, {
          start: now + hit.offset,
          duration: 0.048,
          freqFrom: hit.tone,
          freqTo: Math.max(150, hit.tone * 0.58),
          type: "triangle",
          gainPeak: hit.gain * 0.36,
        });
      });
      // 펠트 테이블 저음 공명 여운
      playTone(ctx, { start: now + 0.145, duration: 0.16, freqFrom: 210, freqTo: 105, type: "triangle", gainPeak: 0.11 });
      return;
    }
    if (kind === "tieClash") {
      // 라스베가스 동점 상쇄 발동: 날카로운 메탈릭 불협화음 + 전기 스파크
      playTone(ctx, { start: now, duration: 0.18, freqFrom: 466.16, freqTo: 311.13, type: "sawtooth", gainPeak: 0.09 });
      playTone(ctx, { start: now + 0.02, duration: 0.2, freqFrom: 440.0, freqTo: 277.18, type: "triangle", gainPeak: 0.11 });
      playNoiseBurst(ctx, { start: now, duration: 0.12, filterFreq: 2600, q: 1.3, gainPeak: 0.11 });
      return;
    }
    if (kind === "cashRegister") {
      // 라스베가스 라운드 정산: 클래식 카지노 "차칭(Cha-Ching!)" 벨 + 지폐 스냅
      playNoiseBurst(ctx, { start: now, duration: 0.06, filterFreq: 3100, q: 1.5, gainPeak: 0.11 });
      playTone(ctx, { start: now + 0.04, duration: 0.24, freqFrom: 1567.98, type: "sine", gainPeak: 0.1 });
      playTone(ctx, { start: now + 0.085, duration: 0.34, freqFrom: 2093.0, type: "sine", gainPeak: 0.12 });
      playTone(ctx, { start: now + 0.09, duration: 0.28, freqFrom: 3135.96, type: "triangle", gainPeak: 0.05 });
      return;
    }
    if (kind === "nightBell") {
      // 마피아 밤 개시: 묵직한 자정 시계탑 종소리 + 밤안개 여운
      playTone(ctx, { start: now, duration: 0.72, freqFrom: 146.83, freqTo: 138.59, type: "triangle", gainPeak: 0.15 });
      playTone(ctx, { start: now + 0.01, duration: 0.56, freqFrom: 220.0, freqTo: 215.0, type: "sine", gainPeak: 0.08 });
      playTone(ctx, { start: now + 0.02, duration: 0.38, freqFrom: 329.63, type: "sine", gainPeak: 0.045 });
      playNoiseBurst(ctx, { start: now, duration: 0.16, filterFreq: 680, q: 1.1, gainPeak: 0.05 });
      return;
    }
    if (kind === "heartbeat") {
      // 마피아 긴박한 마감 / 투표 직전 심장박동 (두근-두근)
      playTone(ctx, { start: now, duration: 0.11, freqFrom: 76, freqTo: 44, type: "sine", gainPeak: 0.18 });
      playTone(ctx, { start: now + 0.15, duration: 0.12, freqFrom: 88, freqTo: 48, type: "sine", gainPeak: 0.14 });
      return;
    }
    if (kind === "doctorSave") {
      // 마피아 의사의 기적적 구출: 따뜻한 에메랄드 보호막 화음
      const notes = [392.0, 493.88, 587.33, 783.99];
      notes.forEach((freq, i) => {
        playTone(ctx, { start: now + i * 0.06, duration: 0.32, freqFrom: freq, type: "sine", gainPeak: 0.095 });
      });
      return;
    }
    if (kind === "investigation") {
      // 마피아 경찰 조사 서류 개봉: 느와르 탐정 단서 스팅
      playNoiseBurst(ctx, { start: now, duration: 0.065, filterFreq: 2200, q: 1.4, gainPeak: 0.1 });
      playTone(ctx, { start: now + 0.03, duration: 0.18, freqFrom: 329.63, freqTo: 440.0, type: "triangle", gainPeak: 0.09 });
      playTone(ctx, { start: now + 0.14, duration: 0.24, freqFrom: 587.33, type: "sine", gainPeak: 0.085 });
      return;
    }
    if (kind === "gavel") {
      // 마피아 법정 처형 판사봉 2연타 쾅!
      playNoiseBurst(ctx, { start: now, duration: 0.055, filterFreq: 920, q: 1.6, gainPeak: 0.18 });
      playTone(ctx, { start: now, duration: 0.12, freqFrom: 165, freqTo: 68, type: "triangle", gainPeak: 0.17 });
      playNoiseBurst(ctx, { start: now + 0.17, duration: 0.06, filterFreq: 860, q: 1.7, gainPeak: 0.16 });
      playTone(ctx, { start: now + 0.17, duration: 0.14, freqFrom: 150, freqTo: 62, type: "triangle", gainPeak: 0.16 });
      return;
    }
    if (kind === "cardSlide") {
      // 포커 펠트 위 카드 슬라이드·플립 딜링
      playNoiseBurst(ctx, { start: now, duration: 0.09, filterFreq: 2100, q: 1.0, gainPeak: 0.12 });
      playTone(ctx, { start: now + 0.02, duration: 0.055, freqFrom: 420, freqTo: 290, type: "sine", gainPeak: 0.05 });
      return;
    }
    if (kind === "chipRiffle") {
      // 포커 세라믹 칩 4연타 리플·레이즈 스택
      [0, 0.032, 0.066, 0.102].forEach((offset, idx) => {
        playTone(ctx, {
          start: now + offset,
          duration: 0.075,
          freqFrom: 2280 + idx * 210,
          freqTo: 2040 + idx * 170,
          type: idx % 2 === 0 ? "sine" : "triangle",
          gainPeak: 0.085 - idx * 0.01,
        });
      });
      return;
    }
    if (kind === "allInBoom") {
      // 포커 올인 선언: 묵직한 저음 임팩트 + 골드 Shimmer
      playTone(ctx, { start: now, duration: 0.34, freqFrom: 98, freqTo: 42, type: "triangle", gainPeak: 0.22 });
      playNoiseBurst(ctx, { start: now, duration: 0.09, filterFreq: 1100, q: 1.5, gainPeak: 0.14 });
      playTone(ctx, { start: now + 0.05, duration: 0.28, freqFrom: 587.33, type: "sine", gainPeak: 0.09 });
      playTone(ctx, { start: now + 0.11, duration: 0.32, freqFrom: 880.0, type: "sine", gainPeak: 0.08 });
      return;
    }
    if (kind === "foldWhoosh") {
      // 포커 폴드: 절제된 낮은 카드 묵(Muck) 스윕
      playNoiseBurst(ctx, { start: now, duration: 0.11, filterFreq: 950, q: 0.9, gainPeak: 0.08 });
      playTone(ctx, { start: now, duration: 0.12, freqFrom: 240, freqTo: 135, type: "sine", gainPeak: 0.06 });
      return;
    }
    if (kind === "crystalPlace") {
      // 블로커스 반투명 아크릴 보석 타일 착지 "딱!" + 맑은 유리 공명 (칸 수 1~5에 따라 피치 변화)
      const size = Math.max(1, Math.min(5, Number(options?.pieceSize || 3)));
      const ringFreq = 1120 - size * 95;
      playNoiseBurst(ctx, { start: now, duration: 0.036, filterFreq: 2100 - size * 140, q: 2.2, gainPeak: 0.15 });
      playTone(ctx, { start: now, duration: 0.11, freqFrom: 340 - size * 24, freqTo: 165, type: "triangle", gainPeak: 0.14 });
      playTone(ctx, { start: now + 0.012, duration: 0.18, freqFrom: ringFreq, freqTo: ringFreq * 0.96, type: "sine", gainPeak: 0.08 });
      return;
    }
    if (kind === "pieceRotate") {
      // 블로커스 정밀 아크릴 90도 회전 틱
      playTone(ctx, { start: now, duration: 0.055, freqFrom: 980, freqTo: 1240, type: "sine", gainPeak: 0.07 });
      playNoiseBurst(ctx, { start: now, duration: 0.02, filterFreq: 2800, q: 2.0, gainPeak: 0.05 });
      return;
    }
    if (kind === "pieceFlip") {
      // 블로커스 아크릴 좌우 반전 플립 스냅
      playTone(ctx, { start: now, duration: 0.065, freqFrom: 1180, freqTo: 760, type: "triangle", gainPeak: 0.075 });
      playNoiseBurst(ctx, { start: now + 0.01, duration: 0.028, filterFreq: 2400, q: 1.6, gainPeak: 0.06 });
      return;
    }
    if (kind === "invalidBuzz") {
      // 블로커스 배치 불가 부드러운 거부음
      playTone(ctx, { start: now, duration: 0.11, freqFrom: 190, freqTo: 130, type: "triangle", gainPeak: 0.11 });
      return;
    }
    if (kind === "blockPass") {
      // 블로커스 턴 패스 차임
      playTone(ctx, { start: now, duration: 0.16, freqFrom: 440, freqTo: 329.63, type: "sine", gainPeak: 0.085 });
      return;
    }
    if (kind === "ntChipToss") {
      // 노땡스 주조 황동 칩 토스 클링크
      playTone(ctx, { start: now, duration: 0.09, freqFrom: 2680, freqTo: 2420, type: "sine", gainPeak: 0.095 });
      playTone(ctx, { start: now + 0.025, duration: 0.11, freqFrom: 3420, freqTo: 3120, type: "triangle", gainPeak: 0.055 });
      playNoiseBurst(ctx, { start: now, duration: 0.022, filterFreq: 3200, q: 2.2, gainPeak: 0.04 });
      return;
    }
    if (kind === "ntPotSweep") {
      // 노땡스 팟 황동 칩 캐스케이드 수확
      [0, 0.035, 0.072, 0.11, 0.148].forEach((offset, idx) => {
        playTone(ctx, {
          start: now + offset,
          duration: 0.09,
          freqFrom: 2100 + idx * 240,
          freqTo: 1920 + idx * 210,
          type: idx % 2 === 0 ? "sine" : "triangle",
          gainPeak: 0.08 - idx * 0.008,
        });
      });
      return;
    }
    if (kind === "ntRunLink") {
      // 노땡스 연속 번호 연결 하모닉 차임
      playTone(ctx, { start: now, duration: 0.14, freqFrom: 587.33, type: "sine", gainPeak: 0.1 });
      playTone(ctx, { start: now + 0.065, duration: 0.2, freqFrom: 880, type: "triangle", gainPeak: 0.095 });
      return;
    }
    if (kind === "ntBridge") {
      // 노땡스 양쪽 브릿지 붕괴 골드 3화음 아르페지오
      [523.25, 659.25, 783.99, 1046.5].forEach((freq, idx) => {
        playTone(ctx, {
          start: now + idx * 0.055,
          duration: 0.26,
          freqFrom: freq,
          type: idx === 3 ? "triangle" : "sine",
          gainPeak: 0.1 - idx * 0.01,
        });
      });
      return;
    }
    if (kind === "ntForcedTake") {
      // 노땡스 0칩 강제 수령 묵직한 저음
      playTone(ctx, { start: now, duration: 0.24, freqFrom: 170, freqTo: 92, type: "triangle", gainPeak: 0.16 });
      playNoiseBurst(ctx, { start: now, duration: 0.06, filterFreq: 900, q: 1.4, gainPeak: 0.09 });
      return;
    }
    if (kind === "snCardLock") {
      // 6 nimmt! 뒷면 카드 제출 잠금 스냅
      playNoiseBurst(ctx, { start: now, duration: 0.032, filterFreq: 2200, q: 1.8, gainPeak: 0.09 });
      playTone(ctx, { start: now, duration: 0.075, freqFrom: 520, freqTo: 360, type: "triangle", gainPeak: 0.075 });
      return;
    }
    if (kind === "snRevealFlip") {
      // 6 nimmt! 동시 공개 연쇄 카드 플립
      [0, 0.05, 0.1].forEach((offset, idx) => {
        playNoiseBurst(ctx, { start: now + offset, duration: 0.045, filterFreq: 1950 + idx * 250, q: 1.2, gainPeak: 0.08 });
        playTone(ctx, { start: now + offset + 0.01, duration: 0.06, freqFrom: 620 + idx * 90, freqTo: 480 + idx * 70, type: "sine", gainPeak: 0.05 });
      });
      return;
    }
    if (kind === "snCardPlace") {
      // 6 nimmt! 오름차순 레인 착지 목재 탁!
      playNoiseBurst(ctx, { start: now, duration: 0.035, filterFreq: 1650, q: 1.5, gainPeak: 0.11 });
      playTone(ctx, { start: now, duration: 0.09, freqFrom: 290, freqTo: 155, type: "triangle", gainPeak: 0.11 });
      return;
    }
    if (kind === "snBullBust") {
      // 6 nimmt! 6번째 카드 스탬피드 / 행 강제 회수 충격음
      playTone(ctx, { start: now, duration: 0.34, freqFrom: 130, freqTo: 54, type: "sawtooth", gainPeak: 0.15 });
      playNoiseBurst(ctx, { start: now, duration: 0.11, filterFreq: 1200, q: 1.3, gainPeak: 0.16 });
      playTone(ctx, { start: now + 0.07, duration: 0.18, freqFrom: 311.13, freqTo: 233.08, type: "triangle", gainPeak: 0.11 });
      return;
    }
    if (kind === "snRoundBell") {
      // 6 nimmt! 라운드 결산 알프스 종소리
      playTone(ctx, { start: now, duration: 0.38, freqFrom: 659.25, type: "sine", gainPeak: 0.11 });
      playTone(ctx, { start: now + 0.08, duration: 0.44, freqFrom: 987.77, type: "triangle", gainPeak: 0.085 });
      return;
    }
    if (kind === "paperFlip") {
      // 텔레스트레이션 스케치북 책장 넘김음
      playNoiseBurst(ctx, { start: now, duration: 0.065, filterFreq: 2100, q: 1.1, gainPeak: 0.085 });
      playTone(ctx, { start: now + 0.015, duration: 0.09, freqFrom: 420, freqTo: 290, type: "sine", gainPeak: 0.045 });
      return;
    }
    if (kind === "brushDip") {
      // 텔레스트레이션 브러시·도구 전환 톡 소리
      playTone(ctx, { start: now, duration: 0.065, freqFrom: 760, freqTo: 980, type: "sine", gainPeak: 0.06 });
      return;
    }
    if (kind === "stampSubmit") {
      // 텔레스트레이션 제출 도장 스냅
      playNoiseBurst(ctx, { start: now, duration: 0.038, filterFreq: 1400, q: 1.6, gainPeak: 0.12 });
      playTone(ctx, { start: now, duration: 0.11, freqFrom: 260, freqTo: 148, type: "triangle", gainPeak: 0.12 });
      playTone(ctx, { start: now + 0.045, duration: 0.14, freqFrom: 659.25, freqTo: 880, type: "sine", gainPeak: 0.085 });
      return;
    }
    if (kind === "revealFanfare") {
      // 텔레스트레이션 공개 극장 오픈 & 어워드 축하 차임벨
      [523.25, 659.25, 783.99, 1046.5].forEach((freq, idx) => {
        playTone(ctx, {
          start: now + idx * 0.065,
          duration: 0.28,
          freqFrom: freq,
          type: idx === 3 ? "triangle" : "sine",
          gainPeak: 0.095 - idx * 0.008,
        });
      });
      return;
    }
    if (kind === "gemClink") {
      // 스플렌더 묵직한 보석 세라믹 칩 클링크 (선택 개수 1~3에 따라 음정 상승)
      const scale = [1760, 2093, 2349.32, 2637.02];
      const idx = Math.max(0, Number(options?.pitchIndex || 0)) % scale.length;
      const base = scale[idx];
      playTone(ctx, { start: now, duration: 0.11, freqFrom: base, freqTo: base * 0.94, type: "sine", gainPeak: 0.095 });
      playTone(ctx, { start: now + 0.018, duration: 0.09, freqFrom: base * 1.48, freqTo: base * 1.38, type: "triangle", gainPeak: 0.05 });
      playNoiseBurst(ctx, { start: now, duration: 0.022, filterFreq: 3100, q: 2.4, gainPeak: 0.045 });
      return;
    }
    if (kind === "gemReturn") {
      // 스플렌더 보석 반납 (낮은 역순 차임)
      playTone(ctx, { start: now, duration: 0.1, freqFrom: 1320, freqTo: 980, type: "sine", gainPeak: 0.08 });
      playNoiseBurst(ctx, { start: now + 0.01, duration: 0.024, filterFreq: 2100, q: 2.0, gainPeak: 0.04 });
      return;
    }
    if (kind === "splendorBuy") {
      // 스플렌더 카드 구매: 세라믹 칩 지불 + 크리스탈 3화음
      playNoiseBurst(ctx, { start: now, duration: 0.055, filterFreq: 2500, q: 1.5, gainPeak: 0.11 });
      [587.33, 880.0, 1174.66].forEach((freq, i) => {
        playTone(ctx, { start: now + 0.03 + i * 0.048, duration: 0.24, freqFrom: freq, type: i === 2 ? "triangle" : "sine", gainPeak: 0.095 });
      });
      return;
    }
    if (kind === "splendorReserve") {
      // 스플렌더 카드 예약 + 황금 인장 스냅
      playNoiseBurst(ctx, { start: now, duration: 0.042, filterFreq: 1900, q: 1.8, gainPeak: 0.1 });
      playTone(ctx, { start: now, duration: 0.14, freqFrom: 440, freqTo: 659.25, type: "triangle", gainPeak: 0.085 });
      playTone(ctx, { start: now + 0.07, duration: 0.18, freqFrom: 1318.5, type: "sine", gainPeak: 0.075 });
      return;
    }
    if (kind === "nobleVisit") {
      // 스플렌더 귀족 방문: 르네상스 하프 & 팡파르 아르페지오
      [523.25, 659.25, 783.99, 1046.5, 1318.51].forEach((freq, i) => {
        playTone(ctx, {
          start: now + i * 0.058,
          duration: 0.34,
          freqFrom: freq,
          type: i >= 3 ? "triangle" : "sine",
          gainPeak: 0.11 - i * 0.01,
        });
      });
      return;
    }
    if (kind === "turn") {
      // 부드러운 내 차례 알림 차임
      playTone(ctx, { start: now, duration: 0.14, freqFrom: 587.33, freqTo: 659.25, type: "sine", gainPeak: 0.11 });
      playTone(ctx, { start: now + 0.06, duration: 0.18, freqFrom: 880, type: "triangle", gainPeak: 0.09 });
      return;
    }
    // 기본 액션 사운드
    playTone(ctx, { start: now, duration: 0.085, freqFrom: 640, freqTo: 520, type: "triangle", gainPeak: 0.08 });
  } catch {
    // 오디오 컨텍스트 오류 무시
  }
};

/**
 * 프로시저럴 보드게임 Foley 사운드 엔진.
 * 외부 오디오 파일 없이 WebAudio로 목재 주사위·카드 스냅·세라믹 칩·승리 팡파르를 합성한다.
 */
export const playFoleySound = (kind = "action", options = {}) => {
  if (isSoundMutedByUser()) return;
  const ctx = getSharedAudioContext();
  if (!ctx) return;

  const hasUserGesture = Boolean(
    options?.fromGesture ||
    audioUnlocked ||
    ctx.state === "running" ||
    (typeof navigator !== "undefined" && navigator.userActivation?.hasBeenActive)
  );
  if (!hasUserGesture) return;
  audioUnlocked = true;

  const nowMs = Date.now();
  const isDiceSound = kind === "dice" || kind === "diceCup";
  if (isDiceSound) {
    if (nowMs - lastDicePlayMs < 360) return;
    lastDicePlayMs = nowMs;
  } else if (nowMs - lastPlayMs < 48) {
    return;
  }
  lastPlayMs = nowMs;

  if (ctx.state === "suspended") {
    ctx
      .resume()
      .then(() => {
        if (ctx.state === "running") {
          synthesizeFoley(ctx, kind, options);
        }
      })
      .catch(() => {});
    return;
  }

  synthesizeFoley(ctx, kind, options);
};

export const useGameSound = ({ myTurn = false, actionSignal = "" } = {}) => {
  const previousMyTurnRef = useRef(false);
  const previousActionSignalRef = useRef("");

  const unlock = useCallback(() => {
    unlockGameAudio();
  }, []);

  const play = useCallback((kind) => {
    playFoleySound(kind);
  }, []);

  useEffect(() => {
    const onUserGesture = () => unlockGameAudio();
    window.addEventListener("pointerdown", onUserGesture, { passive: true });
    window.addEventListener("keydown", onUserGesture);
    return () => {
      window.removeEventListener("pointerdown", onUserGesture);
      window.removeEventListener("keydown", onUserGesture);
    };
  }, []);

  useEffect(() => {
    if (myTurn && !previousMyTurnRef.current) {
      playFoleySound("turn");
      triggerGameHaptic("turn");
    }
    previousMyTurnRef.current = Boolean(myTurn);
  }, [myTurn]);

  useEffect(() => {
    if (actionSignal && previousActionSignalRef.current && actionSignal !== previousActionSignalRef.current) {
      playFoleySound("action");
    }
    previousActionSignalRef.current = actionSignal || "";
  }, [actionSignal]);

  return { unlockGameSound: unlock, playGameSound: play, triggerGameHaptic };
};

export default useGameSound;
