import { forwardRef, useEffect, useImperativeHandle, useRef } from "react";
import { detectDarkTheme, isCompactViewport } from "../../../game-motion/motionTokens.js";

/**
 * 마헤(Mahe) 열대 섬 디오라마 전용 경량 2D Canvas FX 레이어.
 * - 상시 파도 링 & 반짝임(라이트: 햇빛 물결 / 다크: 발광 플랑크톤 / 파이널 라운드: 황금 노을 불티)
 * - 거북이 홉 물보라, 주사위 모래먼지, 버스트 충격 파도, 황금 알 광선 폭발을 60fps로 렌더링.
 * - reducedMotion/disabled 시 즉시 rAF를 중단해 CPU/배터리를 0%로 유지한다.
 */
export const MaheOceanFxCanvas = forwardRef(({ disabled = false, finalEggRound = false, tensionLevel = 0 }, ref) => {
  const canvasRef = useRef(null);
  const rafRef = useRef(null);
  const sizeRef = useRef({ width: 0, height: 0, dpr: 1 });
  const ringsRef = useRef([]);
  const particlesRef = useRef([]);
  const beamsRef = useRef([]);
  const motesRef = useRef([]);
  const tidePhaseRef = useRef(0);

  const disabledRef = useRef(disabled);
  const finalRoundRef = useRef(finalEggRound);
  const tensionRef = useRef(tensionLevel);
  disabledRef.current = disabled;
  finalRoundRef.current = finalEggRound;
  tensionRef.current = tensionLevel;

  const stopLoop = () => {
    if (rafRef.current) {
      cancelAnimationFrame(rafRef.current);
      rafRef.current = null;
    }
  };

  const syncSize = () => {
    const canvas = canvasRef.current;
    const parent = canvas?.parentElement;
    if (!canvas || !parent) return;
    const rect = parent.getBoundingClientRect();
    const width = Math.max(1, Math.round(rect.width));
    const height = Math.max(1, Math.round(rect.height));
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    if (sizeRef.current.width === width && sizeRef.current.height === height && sizeRef.current.dpr === dpr) {
      return;
    }
    sizeRef.current = { width, height, dpr };
    canvas.width = Math.round(width * dpr);
    canvas.height = Math.round(height * dpr);

    // 앰비언트 물결 반짝임/플랑크톤 초기화
    const moteCount = isCompactViewport() ? 10 : 18;
    motesRef.current = Array.from({ length: moteCount }, () => {
      const angle = Math.random() * Math.PI * 2;
      const rFactor = 0.28 + Math.random() * 0.2;
      return {
        angle,
        rFactor,
        speed: (Math.random() * 0.14 + 0.05) * (Math.random() > 0.5 ? 1 : -1),
        phase: Math.random() * Math.PI * 2,
        size: 1.4 + Math.random() * 2.2,
      };
    });
  };

  const toPx = (xPct, yPct) => {
    const { width, height } = sizeRef.current;
    return {
      x: (Number(xPct) / 100) * width,
      y: (Number(yPct) / 100) * height,
    };
  };

  const ensureLoop = () => {
    if (disabledRef.current || rafRef.current) return;
    syncSize();
    let lastTime = performance.now();

    const step = (now) => {
      const dt = Math.min(0.05, Math.max(0.004, (now - lastTime) / 1000));
      lastTime = now;

      const canvas = canvasRef.current;
      if (!canvas || disabledRef.current) {
        rafRef.current = null;
        return;
      }
      const ctx = canvas.getContext("2d");
      if (!ctx) {
        rafRef.current = null;
        return;
      }

      const { width, height, dpr } = sizeRef.current;
      const cx = width * 0.5;
      const cy = height * 0.5;
      const minDim = Math.min(width, height);
      const isDark = detectDarkTheme();
      const isGolden = finalRoundRef.current;
      const tension = tensionRef.current;

      ctx.save();
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      ctx.clearRect(0, 0, width, height);

      // 1. 살아 숨 쉬는 해안선 파도 링 (2중 위상차)
      tidePhaseRef.current = (tidePhaseRef.current + dt * (0.34 + tension * 0.08)) % 1;
      for (let i = 0; i < 2; i += 1) {
        const p = (tidePhaseRef.current + i * 0.5) % 1;
        const radius = minDim * (0.31 + p * 0.17);
        const alpha = Math.sin(p * Math.PI) * (isDark ? 0.16 : 0.24);
        ctx.save();
        ctx.strokeStyle = isGolden
          ? `rgba(251, 191, 36, ${alpha})`
          : isDark
            ? `rgba(56, 189, 248, ${alpha})`
            : `rgba(255, 255, 255, ${alpha * 1.15})`;
        ctx.lineWidth = 1.6;
        ctx.beginPath();
        ctx.arc(cx, cy, radius, 0, Math.PI * 2);
        ctx.stroke();
        ctx.restore();
      }

      // 2. 햇빛 수면 반짝임 / 야간 발광 플랑크톤 / 황금 노을 불티
      for (const mote of motesRef.current) {
        mote.angle += mote.speed * dt;
        mote.phase += dt * 2.1;
        const x = cx + Math.cos(mote.angle) * minDim * mote.rFactor;
        const y = cy + Math.sin(mote.angle) * minDim * mote.rFactor;
        const twinkle = 0.25 + 0.75 * Math.max(0, Math.sin(mote.phase));
        ctx.save();
        ctx.globalAlpha = twinkle * (isDark ? 0.65 : 0.5);
        ctx.fillStyle = isGolden ? "#fde047" : isDark ? "#67e8f9" : "#ffffff";
        ctx.beginPath();
        ctx.arc(x, y, mote.size * (0.7 + twinkle * 0.45), 0, Math.PI * 2);
        ctx.fill();
        ctx.restore();
      }

      // 3. 황금 알 광선(God-rays)
      const nextBeams = [];
      for (const beam of beamsRef.current) {
        beam.age += dt;
        const progress = beam.age / beam.duration;
        if (progress >= 1) continue;
        const alpha = Math.sin(progress * Math.PI) * 0.55;
        ctx.save();
        ctx.translate(beam.x, beam.y);
        ctx.rotate(beam.rot + progress * 0.9);
        ctx.globalAlpha = alpha;
        const rayCount = 8;
        const rayLen = minDim * (0.18 + progress * 0.24);
        for (let i = 0; i < rayCount; i += 1) {
          ctx.rotate((Math.PI * 2) / rayCount);
          const grad = ctx.createLinearGradient(0, 0, rayLen, 0);
          grad.addColorStop(0, "rgba(253, 224, 71, 0.9)");
          grad.addColorStop(1, "rgba(253, 224, 71, 0)");
          ctx.fillStyle = grad;
          ctx.beginPath();
          ctx.moveTo(0, -3);
          ctx.lineTo(rayLen, -14);
          ctx.lineTo(rayLen, 14);
          ctx.lineTo(0, 3);
          ctx.closePath();
          ctx.fill();
        }
        ctx.restore();
        nextBeams.push(beam);
      }
      beamsRef.current = nextBeams;

      // 4. 물보라·충격 파문 링
      const nextRings = [];
      for (const ring of ringsRef.current) {
        ring.age += dt;
        if (ring.age < 0) {
          nextRings.push(ring);
          continue;
        }
        const progress = ring.age / ring.duration;
        if (progress >= 1) continue;
        const eased = 1 - Math.pow(1 - progress, 3);
        const currentR = ring.startR + (ring.endR - ring.startR) * eased;
        ctx.save();
        ctx.globalAlpha = (1 - progress) * ring.alpha;
        ctx.strokeStyle = ring.color;
        ctx.lineWidth = Math.max(1, ring.lineWidth * (1 - progress * 0.55));
        ctx.beginPath();
        ctx.arc(ring.x, ring.y, currentR, 0, Math.PI * 2);
        ctx.stroke();
        ctx.restore();
        nextRings.push(ring);
      }
      ringsRef.current = nextRings;

      // 5. 물방울·모래·황금 별가루 파티클
      const nextParticles = [];
      for (const p of particlesRef.current) {
        p.age += dt;
        if (p.age >= p.life) continue;
        p.vx *= Math.pow(p.drag, dt * 60);
        p.vy = p.vy * Math.pow(p.drag, dt * 60) + p.gravity * dt;
        p.x += p.vx * dt;
        p.y += p.vy * dt;
        const lifeRatio = 1 - p.age / p.life;
        ctx.save();
        ctx.globalAlpha = Math.max(0, Math.min(1, lifeRatio * 1.2));
        ctx.fillStyle = p.color;
        ctx.beginPath();
        ctx.arc(p.x, p.y, p.r * (0.35 + 0.65 * lifeRatio), 0, Math.PI * 2);
        ctx.fill();
        ctx.restore();
        nextParticles.push(p);
      }
      particlesRef.current = nextParticles;

      ctx.restore();
      rafRef.current = requestAnimationFrame(step);
    };

    rafRef.current = requestAnimationFrame(step);
  };

  useEffect(() => {
    syncSize();
    const parent = canvasRef.current?.parentElement;
    if (!parent) return undefined;
    const observer = typeof ResizeObserver !== "undefined" ? new ResizeObserver(syncSize) : null;
    observer?.observe(parent);
    window.addEventListener("resize", syncSize);
    if (!disabled) {
      ensureLoop();
    }
    return () => {
      observer?.disconnect();
      window.removeEventListener("resize", syncSize);
      stopLoop();
    };
  }, [disabled]);

  useEffect(() => {
    if (disabled) {
      ringsRef.current = [];
      particlesRef.current = [];
      beamsRef.current = [];
      stopLoop();
      const canvas = canvasRef.current;
      const ctx = canvas?.getContext?.("2d");
      if (ctx && canvas) ctx.clearRect(0, 0, canvas.width, canvas.height);
    } else {
      ensureLoop();
    }
  }, [disabled]);

  useImperativeHandle(ref, () => ({
    emitSplash: (xPct, yPct, tone = "aqua") => {
      if (disabledRef.current) return;
      syncSize();
      const { x, y } = toPx(xPct, yPct);
      const compact = isCompactViewport();
      const colors = tone === "gold"
        ? ["#fde047", "#f59e0b", "#fef9c3"]
        : tone === "crimson"
          ? ["#fb7185", "#f43f5e", "#fda4af"]
          : ["#67e8f9", "#ffffff", "#34d399"];

      ringsRef.current.push(
        { x, y, startR: 6, endR: compact ? 28 : 42, lineWidth: 2.6, color: colors[0], alpha: 0.9, age: 0, duration: 0.42 },
        { x, y, startR: 4, endR: compact ? 18 : 28, lineWidth: 1.8, color: colors[1], alpha: 0.75, age: -0.05, duration: 0.34 },
      );

      const count = compact ? 7 : 12;
      for (let i = 0; i < count; i += 1) {
        const angle = (Math.PI * 2 * i) / count + (Math.random() - 0.5) * 0.4;
        const speed = (compact ? 42 : 68) + Math.random() * 55;
        particlesRef.current.push({
          x,
          y,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed - 24,
          gravity: 190,
          drag: 0.93,
          r: 2 + Math.random() * 2.2,
          color: colors[i % colors.length],
          age: 0,
          life: 0.34 + Math.random() * 0.2,
        });
      }
      ensureLoop();
    },

    emitSandPuff: (xPct, yPct) => {
      if (disabledRef.current) return;
      syncSize();
      const { x, y } = toPx(xPct, yPct);
      const compact = isCompactViewport();
      ringsRef.current.push({
        x, y, startR: 10, endR: compact ? 36 : 54, lineWidth: 2.2, color: "#fde68a", alpha: 0.75, age: 0, duration: 0.38,
      });
      const count = compact ? 6 : 10;
      for (let i = 0; i < count; i += 1) {
        const angle = (Math.PI * 2 * i) / count + Math.random() * 0.4;
        const speed = 35 + Math.random() * 48;
        particlesRef.current.push({
          x, y,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed - 12,
          gravity: 95,
          drag: 0.92,
          r: 2.2 + Math.random() * 2,
          color: i % 2 === 0 ? "#fef3c7" : "#fbbf24",
          age: 0,
          life: 0.32 + Math.random() * 0.16,
        });
      }
      ensureLoop();
    },

    emitBustWave: (xPct, yPct) => {
      if (disabledRef.current) return;
      syncSize();
      const { x, y } = toPx(xPct, yPct);
      const compact = isCompactViewport();
      ringsRef.current.push(
        { x, y, startR: 8, endR: compact ? 84 : 135, lineWidth: 4.2, color: "#fb7185", alpha: 0.95, age: 0, duration: 0.56 },
        { x, y, startR: 6, endR: compact ? 60 : 96, lineWidth: 3.0, color: "#38bdf8", alpha: 0.85, age: -0.07, duration: 0.48 },
      );
      const count = compact ? 14 : 24;
      for (let i = 0; i < count; i += 1) {
        const angle = (Math.PI * 2 * i) / count + (Math.random() - 0.5) * 0.35;
        const speed = (compact ? 85 : 130) + Math.random() * 90;
        particlesRef.current.push({
          x, y,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed - 35,
          gravity: 240,
          drag: 0.95,
          r: 2.8 + Math.random() * 2.6,
          color: i % 3 === 0 ? "#fb7185" : i % 3 === 1 ? "#38bdf8" : "#ffffff",
          age: 0,
          life: 0.52 + Math.random() * 0.25,
        });
      }
      ensureLoop();
    },

    emitEggBeam: (xPct, yPct) => {
      if (disabledRef.current) return;
      syncSize();
      const { x, y } = toPx(xPct, yPct);
      const compact = isCompactViewport();
      beamsRef.current.push({ x, y, rot: Math.random() * Math.PI, age: 0, duration: 0.95 });
      ringsRef.current.push(
        { x, y, startR: 12, endR: compact ? 95 : 155, lineWidth: 3.6, color: "#fde047", alpha: 0.95, age: 0, duration: 0.65 },
        { x, y, startR: 8, endR: compact ? 68 : 112, lineWidth: 2.4, color: "#f59e0b", alpha: 0.85, age: -0.09, duration: 0.55 },
      );
      const count = compact ? 16 : 28;
      for (let i = 0; i < count; i += 1) {
        const angle = (Math.PI * 2 * i) / count + (Math.random() - 0.5) * 0.3;
        const speed = (compact ? 70 : 110) + Math.random() * 95;
        particlesRef.current.push({
          x, y,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed - 40,
          gravity: 160,
          drag: 0.95,
          r: 2.4 + Math.random() * 2.5,
          color: i % 3 === 0 ? "#fef08a" : i % 3 === 1 ? "#f59e0b" : "#ffffff",
          age: 0,
          life: 0.65 + Math.random() * 0.35,
        });
      }
      ensureLoop();
    },
  }));

  return (
    <canvas
      ref={canvasRef}
      aria-hidden="true"
      className="pointer-events-none absolute inset-0 z-20 h-full w-full rounded-full"
    />
  );
});

MaheOceanFxCanvas.displayName = "MaheOceanFxCanvas";
export default MaheOceanFxCanvas;
