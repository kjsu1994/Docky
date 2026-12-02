import { forwardRef, useEffect, useImperativeHandle, useRef } from "react";
import { detectDarkTheme, getThemeFxPalette, isCompactViewport } from "./motionTokens.js";

/**
 * 보드게임 전용 경량 고해상도 2D Canvas FX 오버레이.
 * - 유휴 상태(활성 파티클 0)에서는 requestAnimationFrame을 완전히 정지해 배터리/CPU를 점유하지 않는다.
 * - 다크/라이트 모드 블렌딩 및 모바일(360px) 밀도 스케일을 자동 조절한다.
 */
export const BoardGameFxCanvas = forwardRef(({ disabled = false, className = "" }, ref) => {
  const canvasRef = useRef(null);
  const rafRef = useRef(null);
  const particlesRef = useRef([]);
  const ringsRef = useRef([]);
  const arcsRef = useRef([]);
  const ambientRef = useRef({ mood: "none", motes: [] });
  const sizeRef = useRef({ width: 0, height: 0, dpr: 1 });
  const disabledRef = useRef(disabled);
  disabledRef.current = disabled;

  const stopLoop = () => {
    if (rafRef.current) {
      cancelAnimationFrame(rafRef.current);
      rafRef.current = null;
    }
  };

  const syncSize = () => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const parent = canvas.parentElement;
    if (!parent) return;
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
      ctx.save();
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      ctx.clearRect(0, 0, width, height);

      const isDark = detectDarkTheme();
      const palette = getThemeFxPalette(isDark);

      // 1. 페이즈 무드 앰비언트(마피아 밤 안개/불티 등)
      const ambient = ambientRef.current;
      if (ambient.mood !== "none" && ambient.motes.length > 0) {
        ctx.globalCompositeOperation = palette.blendMode;
        const fill = ambient.mood === "night" ? palette.ambientNight : palette.ambientDay;
        for (const mote of ambient.motes) {
          mote.x += mote.vx * dt;
          mote.y += mote.vy * dt;
          mote.phase += dt * 1.4;
          if (mote.y < -12) mote.y = height + 12;
          if (mote.x < -12) mote.x = width + 12;
          if (mote.x > width + 12) mote.x = -12;
          const alpha = (0.35 + 0.35 * Math.sin(mote.phase)) * mote.opacity;
          ctx.globalAlpha = Math.max(0, Math.min(1, alpha));
          ctx.fillStyle = fill;
          ctx.beginPath();
          ctx.arc(mote.x, mote.y, mote.r, 0, Math.PI * 2);
          ctx.fill();
        }
      }

      // 2. 임팩트 링 (배치/착지 파동)
      const nextRings = [];
      ctx.globalCompositeOperation = palette.blendMode;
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
        ctx.globalAlpha = (1 - progress) * palette.ringAlpha;
        ctx.strokeStyle = ring.color;
        ctx.lineWidth = Math.max(1, ring.lineWidth * (1 - progress * 0.6));
        ctx.beginPath();
        ctx.arc(ring.x, ring.y, currentR, 0, Math.PI * 2);
        ctx.stroke();
        nextRings.push(ring);
      }
      ringsRef.current = nextRings;

      // 3. 칩/토큰 포물선 궤적
      const nextArcs = [];
      ctx.globalCompositeOperation = "source-over";
      for (const arc of arcsRef.current) {
        arc.age += dt;
        if (arc.age < 0) {
          nextArcs.push(arc);
          continue;
        }
        const t = Math.min(1, arc.age / arc.duration);
        const eased = 1 - Math.pow(1 - t, 2.6);
        const inv = 1 - eased;
        const x = inv * inv * arc.x0 + 2 * inv * eased * arc.cx + eased * eased * arc.x1;
        const y = inv * inv * arc.y0 + 2 * inv * eased * arc.cy + eased * eased * arc.y1;

        // 잔상 꼬리
        const trailT = Math.max(0, eased - 0.14);
        const invT = 1 - trailT;
        const tx = invT * invT * arc.x0 + 2 * invT * trailT * arc.cx + trailT * trailT * arc.x1;
        const ty = invT * invT * arc.y0 + 2 * invT * trailT * arc.cy + trailT * trailT * arc.y1;
        ctx.globalAlpha = (1 - t * 0.45) * 0.48;
        ctx.strokeStyle = arc.color;
        ctx.lineWidth = arc.radius * 0.9;
        ctx.lineCap = "round";
        ctx.beginPath();
        ctx.moveTo(tx, ty);
        ctx.lineTo(x, y);
        ctx.stroke();

        // 입체 칩 토큰
        ctx.globalAlpha = t > 0.85 ? (1 - t) / 0.15 : 1;
        ctx.fillStyle = arc.color;
        ctx.beginPath();
        ctx.arc(x, y, arc.radius, 0, Math.PI * 2);
        ctx.fill();
        ctx.strokeStyle = isDark ? "rgba(255,255,255,0.75)" : "rgba(255,255,255,0.92)";
        ctx.lineWidth = 1.6;
        ctx.stroke();

        if (t < 1) {
          nextArcs.push(arc);
        } else if (arc.impactRing) {
          ringsRef.current.push({
            x: arc.x1,
            y: arc.y1,
            startR: 6,
            endR: isCompactViewport() ? 30 : 42,
            lineWidth: 2.4,
            color: arc.color,
            age: 0,
            duration: 0.36,
          });
        }
      }
      arcsRef.current = nextArcs;

      // 4. 스파크 / 콘페티 파티클
      const nextParticles = [];
      for (const p of particlesRef.current) {
        p.age += dt;
        if (p.age >= p.life) continue;
        p.vx *= Math.pow(p.drag, dt * 60);
        p.vy = p.vy * Math.pow(p.drag, dt * 60) + p.gravity * dt;
        p.x += p.vx * dt;
        p.y += p.vy * dt;
        p.rot += p.vRot * dt;

        const lifeRatio = 1 - p.age / p.life;
        ctx.save();
        ctx.globalCompositeOperation = p.confetti ? "source-over" : palette.blendMode;
        ctx.globalAlpha = Math.max(0, Math.min(1, lifeRatio > 0.25 ? 1 : lifeRatio / 0.25));
        ctx.translate(p.x, p.y);
        ctx.rotate(p.rot);
        ctx.fillStyle = p.color;
        if (p.confetti) {
          const flutter = Math.cos(p.age * 9 + p.seed);
          ctx.scale(1, Math.max(0.25, Math.abs(flutter)));
          ctx.fillRect(-p.w / 2, -p.h / 2, p.w, p.h);
        } else {
          ctx.beginPath();
          ctx.arc(0, 0, p.r * (0.4 + 0.6 * lifeRatio), 0, Math.PI * 2);
          ctx.fill();
        }
        ctx.restore();
        nextParticles.push(p);
      }
      particlesRef.current = nextParticles;
      ctx.restore();

      const hasWork =
        particlesRef.current.length > 0
        || ringsRef.current.length > 0
        || arcsRef.current.length > 0
        || (ambient.mood !== "none" && ambient.motes.length > 0);
      if (hasWork) {
        rafRef.current = requestAnimationFrame(step);
      } else {
        rafRef.current = null;
      }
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
    return () => {
      observer?.disconnect();
      window.removeEventListener("resize", syncSize);
      stopLoop();
    };
  }, []);

  useEffect(() => {
    if (disabled) {
      particlesRef.current = [];
      ringsRef.current = [];
      arcsRef.current = [];
      ambientRef.current = { mood: "none", motes: [] };
      stopLoop();
      const canvas = canvasRef.current;
      const ctx = canvas?.getContext?.("2d");
      if (ctx && canvas) {
        ctx.clearRect(0, 0, canvas.width, canvas.height);
      }
    }
  }, [disabled]);

  useImperativeHandle(ref, () => ({
    getCanvasRect: () => canvasRef.current?.getBoundingClientRect?.() || null,

    emitImpactRing: ({ x, y, tone = "gold", radius } = {}) => {
      if (disabledRef.current) return;
      syncSize();
      const { width, height } = sizeRef.current;
      const palette = getThemeFxPalette();
      const colors = palette[tone] || palette.gold;
      const compact = isCompactViewport();
      const ox = Number.isFinite(x) ? x : width / 2;
      const oy = Number.isFinite(y) ? y : height / 2;
      const targetR = radius || (compact ? 48 : 74);
      ringsRef.current.push({
        x: ox,
        y: oy,
        startR: 8,
        endR: targetR,
        lineWidth: compact ? 2.4 : 3.2,
        color: colors[0],
        age: 0,
        duration: 0.44,
      });
      ringsRef.current.push({
        x: ox,
        y: oy,
        startR: 4,
        endR: targetR * 0.68,
        lineWidth: compact ? 1.5 : 2,
        color: colors[1] || colors[0],
        age: -0.05,
        duration: 0.38,
      });
      ensureLoop();
    },

    emitSparkBurst: ({ x, y, tone = "gold", count = 14 } = {}) => {
      if (disabledRef.current) return;
      syncSize();
      const { width, height } = sizeRef.current;
      const palette = getThemeFxPalette();
      const colors = palette[tone] || palette.gold;
      const compact = isCompactViewport();
      const finalCount = Math.max(4, Math.round(count * (compact ? 0.65 : 1)));
      const ox = Number.isFinite(x) ? x : width / 2;
      const oy = Number.isFinite(y) ? y : height / 2;

      for (let i = 0; i < finalCount; i += 1) {
        const angle = (Math.PI * 2 * i) / finalCount + (Math.random() - 0.5) * 0.45;
        const speed = (compact ? 75 : 110) + Math.random() * (compact ? 90 : 140);
        particlesRef.current.push({
          x: ox,
          y: oy,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed - 22,
          gravity: 210,
          drag: 0.94,
          r: 2.2 + Math.random() * 2.4,
          rot: 0,
          vRot: 0,
          color: colors[i % colors.length],
          age: 0,
          life: 0.38 + Math.random() * 0.22,
          confetti: false,
          seed: Math.random() * 6,
        });
      }
      ensureLoop();
    },

    emitChipArc: ({ x0, y0, x1, y1, tone = "gold", count = 3 } = {}) => {
      if (disabledRef.current) return;
      syncSize();
      const { width, height } = sizeRef.current;
      const palette = getThemeFxPalette();
      const colors = palette[tone] || palette.gold;
      const compact = isCompactViewport();
      const safeCount = Math.max(1, Math.min(6, compact ? Math.ceil(count * 0.7) : count));
      const sx = Number.isFinite(x0) ? x0 : width * 0.5;
      const sy = Number.isFinite(y0) ? y0 : height * 0.82;
      const ex = Number.isFinite(x1) ? x1 : width * 0.5;
      const ey = Number.isFinite(y1) ? y1 : height * 0.36;
      const arcLift = Math.max(42, Math.min(130, Math.hypot(ex - sx, ey - sy) * 0.32));

      for (let i = 0; i < safeCount; i += 1) {
        const jitterX = (Math.random() - 0.5) * 18;
        const jitterY = (Math.random() - 0.5) * 12;
        arcsRef.current.push({
          x0: sx + jitterX * 0.4,
          y0: sy + jitterY * 0.4,
          cx: (sx + ex) / 2 + jitterX,
          cy: Math.min(sy, ey) - arcLift - Math.random() * 18,
          x1: ex + jitterX * 0.3,
          y1: ey + jitterY * 0.3,
          radius: compact ? 5.5 : 7,
          color: colors[i % colors.length],
          age: -(i * 0.055),
          duration: 0.38 + i * 0.025,
          impactRing: i === safeCount - 1,
        });
      }
      ensureLoop();
    },

    emitConfetti: ({ intensity = 1 } = {}) => {
      if (disabledRef.current) return;
      syncSize();
      const { width, height } = sizeRef.current;
      const palette = getThemeFxPalette();
      const colors = palette.celebration;
      const compact = isCompactViewport();
      const count = Math.round((compact ? 32 : 54) * Math.max(0.4, Math.min(1.5, intensity)));
      const origins = [
        { x: width * 0.22, y: height * 0.36 },
        { x: width * 0.78, y: height * 0.36 },
      ];

      for (let i = 0; i < count; i += 1) {
        const origin = origins[i % origins.length];
        const spread = -Math.PI / 2 + (Math.random() - 0.5) * 1.45;
        const speed = (compact ? 170 : 240) + Math.random() * (compact ? 140 : 210);
        particlesRef.current.push({
          x: origin.x + (Math.random() - 0.5) * 24,
          y: origin.y + (Math.random() - 0.5) * 16,
          vx: Math.cos(spread) * speed,
          vy: Math.sin(spread) * speed,
          gravity: 340,
          drag: 0.985,
          w: compact ? 6 : 8.5,
          h: compact ? 3.5 : 4.8,
          r: 3,
          rot: Math.random() * Math.PI * 2,
          vRot: (Math.random() - 0.5) * 9,
          color: colors[i % colors.length],
          age: -(Math.random() * 0.14),
          life: 1.4 + Math.random() * 0.65,
          confetti: true,
          seed: Math.random() * 10,
        });
      }
      // 승리/피날레 쇼크웨이브 더블 링 (화려한 몰입감, 화면 가림 없음)
      ringsRef.current.push(
        {
          x: width * 0.5,
          y: height * 0.34,
          startR: 12,
          endR: compact ? 110 : 185,
          lineWidth: compact ? 2.6 : 3.6,
          color: colors[0],
          age: 0,
          duration: 0.62,
        },
        {
          x: width * 0.5,
          y: height * 0.34,
          startR: 8,
          endR: compact ? 80 : 132,
          lineWidth: compact ? 1.8 : 2.4,
          color: colors[2] || colors[0],
          age: -0.09,
          duration: 0.56,
        }
      );
      ensureLoop();
    },

    setAmbientMood: (mood = "none") => {
      if (disabledRef.current || mood === "none") {
        ambientRef.current = { mood: "none", motes: [] };
        return;
      }
      syncSize();
      const { width, height } = sizeRef.current;
      const moteCount = isCompactViewport() ? 10 : 18;
      if (ambientRef.current.mood === mood && ambientRef.current.motes.length > 0) {
        return;
      }
      const motes = Array.from({ length: moteCount }, () => ({
        x: Math.random() * Math.max(200, width),
        y: Math.random() * Math.max(200, height),
        vx: (Math.random() - 0.5) * 12,
        vy: mood === "night" ? -(8 + Math.random() * 14) : -(4 + Math.random() * 8),
        r: 1.8 + Math.random() * 2.8,
        opacity: 0.4 + Math.random() * 0.45,
        phase: Math.random() * Math.PI * 2,
      }));
      ambientRef.current = { mood, motes };
      ensureLoop();
    },
  }));

  return (
    <canvas
      ref={canvasRef}
      aria-hidden="true"
      data-smoke="game-fx-canvas"
      className={`pointer-events-none absolute inset-0 z-30 h-full w-full ${className}`}
    />
  );
});

BoardGameFxCanvas.displayName = "BoardGameFxCanvas";

export default BoardGameFxCanvas;
