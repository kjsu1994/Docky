import { useCallback, useEffect, useRef, useState } from "react";

const SPEED_KEY = "docky.poker.speed";

const readSavedSpeed = () => {
  try {
    return typeof window !== "undefined" && window.localStorage.getItem(SPEED_KEY) === "2" ? 2 : 1;
  } catch {
    return 1;
  }
};

export const usePokerChoreography = ({
  phase = "",
  handNo = 0,
  pot = 0,
  lastPot = 0,
  communityCount = 0,
  events = [],
  resultHeading = "",
  resultMessage = "",
  canvasRef = null,
  playFoley = () => {},
  haptic = () => {},
  confetti = () => {},
}) => {
  const [speedMultiplier, setSpeedMultiplier] = useState(readSavedSpeed);
  const [cutInEvent, setCutInEvent] = useState(null);
  const [allInShake, setAllInShake] = useState(false);
  const [potPulse, setPotPulse] = useState(false);

  const prevCommunityRef = useRef(communityCount);
  const prevPotRef = useRef(pot);
  const prevPhaseRef = useRef(phase);
  const prevEventCountRef = useRef(events.length);
  const cutInTimerRef = useRef(0);
  const shakeTimerRef = useRef(0);
  const pulseTimerRef = useRef(0);

  const toggleSpeed = useCallback(() => {
    setSpeedMultiplier((prev) => {
      const next = prev === 2 ? 1 : 2;
      try {
        window.localStorage.setItem(SPEED_KEY, String(next));
      } catch {
        // ignore
      }
      return next;
    });
  }, []);

  const skipChoreography = useCallback(() => {
    if (cutInTimerRef.current) {
      window.clearTimeout(cutInTimerRef.current);
      cutInTimerRef.current = 0;
    }
    setCutInEvent(null);
    setAllInShake(false);
  }, []);

  const showCutIn = useCallback(
    (payload, baseMs = 2200) => {
      if (cutInTimerRef.current) window.clearTimeout(cutInTimerRef.current);
      setCutInEvent(payload);
      const ms = Math.max(850, Math.round(baseMs / speedMultiplier));
      cutInTimerRef.current = window.setTimeout(() => {
        setCutInEvent(null);
        cutInTimerRef.current = 0;
      }, ms);
    },
    [speedMultiplier],
  );

  useEffect(() => {
    return () => {
      if (cutInTimerRef.current) window.clearTimeout(cutInTimerRef.current);
      if (shakeTimerRef.current) window.clearTimeout(shakeTimerRef.current);
      if (pulseTimerRef.current) window.clearTimeout(pulseTimerRef.current);
    };
  }, []);

  // 1) 커뮤니티 카드 공개(Flop/Turn/River) -> 카드 슬라이드 음향 & 햅틱
  useEffect(() => {
    if (communityCount > prevCommunityRef.current) {
      playFoley("cardSlide");
      haptic("card");
    }
    prevCommunityRef.current = communityCount;
  }, [communityCount, haptic, playFoley]);

  // 2) 팟 증가 -> 칩 비행 & 팟 펄스
  useEffect(() => {
    if (pot > prevPotRef.current) {
      playFoley("chipRiffle");
      haptic("chip");
      setPotPulse(true);
      if (pulseTimerRef.current) window.clearTimeout(pulseTimerRef.current);
      pulseTimerRef.current = window.setTimeout(() => setPotPulse(false), 560);
      canvasRef?.current?.emitChipFlight?.(0.28 + Math.random() * 0.44, 0.78);
    }
    prevPotRef.current = pot;
  }, [canvasRef, haptic, playFoley, pot]);

  // 3) 최근 이벤트 감지(ALL_IN / FOLD)
  useEffect(() => {
    if (events.length > prevEventCountRef.current) {
      const latest = events[events.length - 1];
      const type = String(latest?.eventType ?? latest?.event_type ?? "").toUpperCase();
      const message = String(latest?.message ?? "");
      if (type === "ALL_IN") {
        playFoley("allInBoom");
        haptic("bust");
        setAllInShake(true);
        if (shakeTimerRef.current) window.clearTimeout(shakeTimerRef.current);
        shakeTimerRef.current = window.setTimeout(() => setAllInShake(false), 480);
        canvasRef?.current?.emitAllInShockwave?.();
        showCutIn(
          {
            id: `allin-${handNo}-${events.length}`,
            badge: "HIGH STAKES",
            title: "ALL-IN 선언!",
            subtitle: message || "모든 칩을 건 승부수가 던져졌습니다!",
            tone: "rose",
          },
          2300,
        );
      } else if (type === "FOLD") {
        playFoley("foldWhoosh");
      }
    }
    prevEventCountRef.current = events.length;
  }, [canvasRef, events, handNo, haptic, playFoley, showCutIn]);

  // 4) 핸드 종료 / 쇼다운 / 최종 우승
  useEffect(() => {
    if (phase && phase !== prevPhaseRef.current) {
      if (phase === "HAND_FINISHED" || phase === "FINISHED") {
        playFoley(phase === "FINISHED" ? "win" : "cashRegister");
        haptic("win");
        canvasRef?.current?.emitShowdownBurst?.();
        confetti({ count: phase === "FINISHED" ? 64 : 34 });
        showCutIn(
          {
            id: `sd-${handNo}-${phase}`,
            badge: phase === "FINISHED" ? "CHAMPION" : "SHOWDOWN",
            title: resultHeading || (phase === "FINISHED" ? "최종 우승!" : "핸드 정산 완료"),
            subtitle: resultMessage || `팟 ${lastPot || pot}칩 정산`,
            tone: "amber",
          },
          2500,
        );
      }
      prevPhaseRef.current = phase;
    }
  }, [canvasRef, confetti, handNo, haptic, lastPot, phase, playFoley, pot, resultHeading, resultMessage, showCutIn]);

  return {
    speedMultiplier,
    toggleSpeed,
    cutInEvent,
    allInShake,
    potPulse,
    skipChoreography,
  };
};

export default usePokerChoreography;
