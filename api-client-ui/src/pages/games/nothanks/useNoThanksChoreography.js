import { useEffect, useRef, useState } from "react";
import { playFoleySound } from "../../../hooks/useGameSound.js";

export const useNoThanksChoreography = ({ gameState, fxRef, reducedMotion = false }) => {
  const [callout, setCallout] = useState(null);
  const [cardAnimKey, setCardAnimKey] = useState(0);
  const [potPulseKey, setPotPulseKey] = useState(0);
  const prevSigRef = useRef("");
  const prevStatusRef = useRef("");
  const timerRef = useRef(0);

  useEffect(() => {
    if (!gameState) return undefined;
    const status = String(gameState.roomStatus || "").toUpperCase();
    const seq = gameState.recentActions?.length
      ? gameState.recentActions[gameState.recentActions.length - 1]?.actionSeq
      : "";
    const sig = [
      status,
      gameState.currentCard,
      gameState.potChips,
      gameState.lastActionType,
      gameState.lastActorMemberId,
      seq,
    ].join("|");

    if (prevStatusRef.current && prevStatusRef.current !== "FINISHED" && status === "FINISHED") {
      playFoleySound("win");
      fxRef?.current?.emitVictoryShower?.();
    }
    prevStatusRef.current = status;

    if (!prevSigRef.current) {
      prevSigRef.current = sig;
      return undefined;
    }
    if (prevSigRef.current === sig) return undefined;
    prevSigRef.current = sig;

    const actionType = String(gameState.lastActionType || "").toUpperCase();
    const actor = gameState.lastActorNickname || "플레이어";
    const card = gameState.lastCard;
    const pot = Number(gameState.lastPotChips || 0);
    const runEffect = String(gameState.lastRunEffect || "NONE").toUpperCase();
    const saved = Number(gameState.lastRunSavedPoints || 0);

    if (actionType.includes("PASS")) {
      playFoleySound("ntChipToss");
      fxRef?.current?.emitChipToss?.();
      setPotPulseKey((k) => k + 1);
      setCallout({
        tone: "amber",
        title: `${actor} · 노땡스!`,
        detail: `${card ?? gameState.currentCard ?? ""}번에 황동 칩 +1 (팟 ${gameState.potChips}칩)`,
      });
    } else if (actionType.includes("TAKE")) {
      setCardAnimKey((k) => k + 1);
      if (runEffect === "BRIDGE") {
        playFoleySound("ntBridge");
      } else if (runEffect === "EXTEND_HIGH" || runEffect === "EXTEND_LOW") {
        playFoleySound("ntRunLink");
      } else if (pot >= 2) {
        playFoleySound("ntPotSweep");
      } else {
        playFoleySound("ntForcedTake");
      }
      fxRef?.current?.emitPotSweep?.(Math.max(2, pot), runEffect);
      setCallout({
        tone: runEffect === "BRIDGE" ? "gold" : runEffect !== "NONE" ? "emerald" : "rose",
        title:
          runEffect === "BRIDGE"
            ? `${actor} · 브릿지 완성! (-${saved}점)`
            : runEffect !== "NONE"
              ? `${actor} · 연속 연결! (-${saved}점)`
              : `${actor} · ${card ?? ""}번 카드 수령`,
        detail: pot > 0 ? `팟 황동 칩 +${pot}개 함께 수확` : "칩 없이 카드 수령 · 다음 카드 공개",
      });
    }

    window.clearTimeout(timerRef.current);
    timerRef.current = window.setTimeout(() => setCallout(null), reducedMotion ? 1600 : 2400);
    return () => window.clearTimeout(timerRef.current);
  }, [gameState, fxRef, reducedMotion]);

  return { callout, cardAnimKey, potPulseKey };
};

export default useNoThanksChoreography;
