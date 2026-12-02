import { useEffect, useRef, useState } from "react";
import { playFoleySound } from "../../../hooks/useGameSound.js";

export const useTelestrationsChoreography = ({
  phase = "",
  currentStep = 0,
  stepDeadlineAt = 0,
  fxRef = null,
}) => {
  const [secondsLeft, setSecondsLeft] = useState(null);
  const prevPhaseStepRef = useRef("");

  // Trigger audio + confetti when transitioning across phases/steps
  useEffect(() => {
    const key = `${phase}:${currentStep}`;
    if (!phase || prevPhaseStepRef.current === key) return;
    const isInitial = !prevPhaseStepRef.current;
    prevPhaseStepRef.current = key;
    if (isInitial) return;

    if (phase === "REVEAL") {
      playFoleySound("revealFanfare");
      fxRef?.current?.emitRevealConfetti?.();
    } else if (phase === "DRAW" || phase === "GUESS" || phase === "PROMPT") {
      playFoleySound("paperFlip");
    }
  }, [phase, currentStep, fxRef]);

  // Synchronized countdown timer from server stepDeadlineAt
  useEffect(() => {
    const deadline = Number(stepDeadlineAt) || 0;
    if (!deadline || phase === "REVEAL" || phase === "FINISHED") {
      setSecondsLeft(null);
      return undefined;
    }
    const update = () => {
      const remain = Math.max(0, Math.ceil((deadline - Date.now()) / 1000));
      setSecondsLeft(remain);
    };
    update();
    const timer = window.setInterval(update, 500);
    return () => window.clearInterval(timer);
  }, [stepDeadlineAt, phase]);

  return {
    secondsLeft,
    isUrgent: secondsLeft !== null && secondsLeft > 0 && secondsLeft <= 8,
  };
};

export default useTelestrationsChoreography;
