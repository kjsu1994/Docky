import { useCallback, useEffect, useRef, useState } from "react";

const SPEED_KEY = "docky.mafia.speed";

const readSavedSpeed = () => {
  try {
    return typeof window !== "undefined" && window.localStorage.getItem(SPEED_KEY) === "2" ? 2 : 1;
  } catch {
    return 1;
  }
};

export const useMafiaChoreography = ({
  phase = "",
  roundNo = 0,
  remainingSeconds = 0,
  myAlive = true,
  mySubmitted = false,
  actionType = "",
  lastNightResult = null,
  lastTrialResult = null,
  winnerTeam = "",
  playerNameBySeat = (seatNo) => `${seatNo}번`,
  canvasRef = null,
  playFoley = () => {},
  haptic = () => {},
  confetti = () => {},
}) => {
  const [speedMultiplier, setSpeedMultiplier] = useState(readSavedSpeed);
  const [cutInEvent, setCutInEvent] = useState(null);
  const [gavelShake, setGavelShake] = useState(false);

  const prevKeyRef = useRef("");
  const cutInTimerRef = useRef(0);
  const shakeTimerRef = useRef(0);
  const lastHeartbeatSecRef = useRef(-1);

  const toggleSpeed = useCallback(() => {
    setSpeedMultiplier((prev) => {
      const next = prev === 2 ? 1 : 2;
      try {
        window.localStorage.setItem(SPEED_KEY, String(next));
      } catch {
        // ignore storage errors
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
    setGavelShake(false);
  }, []);

  const showCutIn = useCallback(
    (payload, baseMs = 2400) => {
      if (cutInTimerRef.current) window.clearTimeout(cutInTimerRef.current);
      setCutInEvent(payload);
      const duration = Math.max(900, Math.round(baseMs / speedMultiplier));
      cutInTimerRef.current = window.setTimeout(() => {
        setCutInEvent(null);
        cutInTimerRef.current = 0;
      }, duration);
    },
    [speedMultiplier],
  );

  useEffect(() => {
    return () => {
      if (cutInTimerRef.current) window.clearTimeout(cutInTimerRef.current);
      if (shakeTimerRef.current) window.clearTimeout(shakeTimerRef.current);
    };
  }, []);

  useEffect(() => {
    if (!phase) return;
    const transitionKey = `${roundNo}:${phase}`;
    if (!prevKeyRef.current) {
      prevKeyRef.current = transitionKey;
      return;
    }
    if (prevKeyRef.current === transitionKey) return;
    prevKeyRef.current = transitionKey;

    if (phase === "NIGHT_MAFIA") {
      playFoley("nightBell");
      haptic("turn");
      return;
    }
    if (phase === "NIGHT_POLICE") {
      playFoley("investigation");
      return;
    }
    if (phase === "NIGHT_DOCTOR") {
      playFoley("action");
      return;
    }
    if (phase === "DAWN") {
      const saved = Boolean(lastNightResult?.protectedByDoctor ?? lastNightResult?.protected_by_doctor);
      const killedSeat = Number(lastNightResult?.killedSeatNo ?? lastNightResult?.killed_seat_no ?? 0);
      if (saved) {
        playFoley("doctorSave");
        haptic("win");
        canvasRef?.current?.emitShieldBurst?.();
        showCutIn(
          {
            id: `dawn-save-${roundNo}`,
            badge: "MIRACLE SAVE",
            title: "의사의 기적적 구출!",
            subtitle: "어젯밤 마피아의 습격을 완벽하게 막아냈습니다.",
            tone: "emerald",
          },
          2600,
        );
      } else if (killedSeat > 0) {
        playFoley("bust");
        haptic("bust");
        canvasRef?.current?.emitTragedyPulse?.();
        showCutIn(
          {
            id: `dawn-kill-${roundNo}`,
            badge: "NIGHT TRAGEDY",
            title: `${playerNameBySeat(killedSeat)}님 희생`,
            subtitle: lastNightResult?.message || "어젯밤 어둠 속에서 비극이 발생했습니다.",
            tone: "rose",
          },
          2600,
        );
      } else {
        playFoley("turn");
      }
      return;
    }
    if (phase === "TRIAL_RESULT") {
      const executedSeat = Number(lastTrialResult?.executedSeatNo ?? lastTrialResult?.executed_seat_no ?? 0);
      playFoley("gavel");
      haptic("bust");
      setGavelShake(true);
      if (shakeTimerRef.current) window.clearTimeout(shakeTimerRef.current);
      shakeTimerRef.current = window.setTimeout(() => setGavelShake(false), 480);
      canvasRef?.current?.emitGavelSlam?.();
      showCutIn(
        executedSeat > 0
          ? {
              id: `trial-exec-${roundNo}`,
              badge: "VERDICT",
              title: `${playerNameBySeat(executedSeat)}님 처형 집행`,
              subtitle: lastTrialResult?.message || "마을 투표로 최종 판결이 내려졌습니다.",
              tone: "amber",
            }
          : {
              id: `trial-tie-${roundNo}`,
              badge: "HUNG JURY",
              title: "동률 · 처형 무산",
              subtitle: lastTrialResult?.message || "의견이 갈려 오늘은 아무도 처형되지 않았습니다.",
              tone: "slate",
            },
        2400,
      );
      return;
    }
    if (phase === "FINISHED") {
      playFoley("win");
      haptic("win");
      confetti({ count: 64 });
      return;
    }
    playFoley("turn");
  }, [
    canvasRef,
    confetti,
    haptic,
    lastNightResult,
    lastTrialResult,
    phase,
    playFoley,
    playerNameBySeat,
    roundNo,
    showCutIn,
    winnerTeam,
  ]);

  // 마감 8초 이하 + 행동 미제출 시 심장박동 긴장감 연출
  useEffect(() => {
    const tensePhase = phase.startsWith("NIGHT_") || phase === "VOTING";
    if (!tensePhase || !myAlive || mySubmitted || !actionType) {
      lastHeartbeatSecRef.current = -1;
      return;
    }
    if (remainingSeconds > 0 && remainingSeconds <= 8 && remainingSeconds % 2 === 0) {
      if (lastHeartbeatSecRef.current !== remainingSeconds) {
        lastHeartbeatSecRef.current = remainingSeconds;
        playFoley("heartbeat");
      }
    }
  }, [actionType, myAlive, mySubmitted, phase, playFoley, remainingSeconds]);

  const isUrgent =
    (phase.startsWith("NIGHT_") || phase === "VOTING") &&
    myAlive &&
    !mySubmitted &&
    Boolean(actionType) &&
    remainingSeconds > 0 &&
    remainingSeconds <= 8;

  return {
    speedMultiplier,
    toggleSpeed,
    cutInEvent,
    gavelShake,
    isUrgent,
    skipChoreography,
  };
};

export default useMafiaChoreography;
