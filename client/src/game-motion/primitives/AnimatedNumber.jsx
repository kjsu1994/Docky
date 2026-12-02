import { useEffect, useRef, useState } from "react";
import { prefersReducedMotion } from "../../utils/motion.js";

/**
 * 상금·팟·점수 변화를 부드럽게 보간하는 경량 스프링 카운터.
 */
export const AnimatedNumber = ({
  value = 0,
  durationMs = 380,
  format = (n) => Math.round(n).toLocaleString("ko-KR"),
  className = "",
}) => {
  const numeric = Number(value);
  const safeValue = Number.isFinite(numeric) ? numeric : 0;
  const [display, setDisplay] = useState(safeValue);
  const previousRef = useRef(safeValue);

  useEffect(() => {
    const startVal = previousRef.current;
    previousRef.current = safeValue;
    if (startVal === safeValue || prefersReducedMotion()) {
      setDisplay(safeValue);
      return undefined;
    }

    let frameId = null;
    const startedAt = performance.now();
    const tick = (now) => {
      const progress = Math.min(1, (now - startedAt) / durationMs);
      // easeOutCubic
      const eased = 1 - Math.pow(1 - progress, 3);
      setDisplay(startVal + (safeValue - startVal) * eased);
      if (progress < 1) {
        frameId = requestAnimationFrame(tick);
      } else {
        setDisplay(safeValue);
      }
    };
    frameId = requestAnimationFrame(tick);
    return () => {
      if (frameId) cancelAnimationFrame(frameId);
    };
  }, [durationMs, safeValue]);

  return <span className={`tabular-nums ${className}`}>{format(display)}</span>;
};

export default AnimatedNumber;
