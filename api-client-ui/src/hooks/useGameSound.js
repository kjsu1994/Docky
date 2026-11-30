import { useCallback, useEffect, useRef } from "react";

let sharedAudioContext = null;
let audioUnlocked = false;
let lastPlayMs = 0;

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

export const unlockGameAudio = () => {
  const ctx = getSharedAudioContext();
  if (!ctx) return;
  audioUnlocked = true;
  if (ctx.state === "suspended") {
    ctx.resume().catch(() => {});
  }
};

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
  gain.connect(ctx.destination);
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
  gain.connect(ctx.destination);
  osc.start(start);
  osc.stop(start + duration + 0.01);
};

/**
 * 프로시저럴 보드게임 Foley 사운드 엔진.
 * 외부 오디오 파일 없이 WebAudio로 목재 주사위·카드 스냅·세라믹 칩·승리 팡파르를 합성한다.
 */
export const playFoleySound = (kind = "action") => {
  if (isSoundMutedByUser()) return;
  const ctx = getSharedAudioContext();
  if (!ctx || !audioUnlocked) return;
  const nowMs = Date.now();
  if (nowMs - lastPlayMs < 48) return;
  lastPlayMs = nowMs;

  if (ctx.state === "suspended") {
    ctx.resume().catch(() => {});
  }
  const now = ctx.currentTime;

  try {
    if (kind === "dice") {
      // 목재 주사위 3단 바운스 클랙
      playNoiseBurst(ctx, { start: now, duration: 0.055, filterFreq: 1350, q: 2.2, gainPeak: 0.18 });
      playNoiseBurst(ctx, { start: now + 0.065, duration: 0.048, filterFreq: 1620, q: 2.4, gainPeak: 0.14 });
      playNoiseBurst(ctx, { start: now + 0.125, duration: 0.04, filterFreq: 1950, q: 2.8, gainPeak: 0.1 });
      playTone(ctx, { start: now + 0.125, duration: 0.06, freqFrom: 420, freqTo: 280, type: "triangle", gainPeak: 0.07 });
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
