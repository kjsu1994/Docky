import React, { useEffect, useImperativeHandle, useRef } from "react";
import { detectDarkTheme, getThemeFxPalette } from "../../../game-motion/motionTokens";

/**
 * 전 보드게임 공용 온라인 게임급 DOM-앵커 2D Canvas VFX 엔진.
 * - Retina DPR 자동 스케일링
 * - 활성 이펙트가 없으면 rAF 즉시 정지 (유휴 CPU 0%)
 * - 혜성 꼬리 비행 오브(flyOrb), 이중 충격파 & 크리스탈 버스트(burst), 떠오르는 골드 텍스트(floatText)
 */
export const GameVfxOverlay = React.forwardRef(function GameVfxOverlay(
  { containerRef, className = "z-30" },
  ref
) {
  const canvasRef = useRef(null);
  const particlesRef = useRef([]);
  const orbsRef = useRef([]);
  const ringsRef = useRef([]);
  const textsRef = useRef([]);
  const rafRef = useRef(0);

  const reducedMotion = () =>
    typeof window !== "undefined"
    && window.matchMedia?.("(prefers-reduced-motion: reduce)")?.matches;

  const resolvePoint = (anchor, fallbackNorm = { x: 0.5, y: 0.42 }) => {
    const host = containerRef?.current;
    if (!host) return null;
    if (anchor && typeof anchor === "string") {
      const el = host.querySelector(`[data-fx-anchor="${anchor}"]`);
      if (el) {
        const hRect = host.getBoundingClientRect();
        const r = el.getBoundingClientRect();
        return {
          x: r.left - hRect.left + r.width / 2,
          y: r.top - hRect.top + r.height / 2,
        };
      }
    }
    if (anchor && typeof anchor === "object" && Number.isFinite(anchor.x)) {
      return {
        x: anchor.x <= 1 ? anchor.x * host.clientWidth : anchor.x,
        y: anchor.y <= 1 ? anchor.y * host.clientHeight : anchor.y,
      };
    }
    return {
      x: (fallbackNorm.x ?? 0.5) * host.clientWidth,
      y: (fallbackNorm.y ?? 0.42) * host.clientHeight,
    };
  };

  const syncSize = () => {
    const canvas = canvasRef.current;
    const host = containerRef?.current;
    if (!canvas || !host) return null;
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const w = host.clientWidth || 1;
    const h = host.clientHeight || 1;
    if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) {
      canvas.width = Math.round(w * dpr);
      canvas.height = Math.round(h * dpr);
      canvas.style.width = `${w}px`;
      canvas.style.height = `${h}px`;
    }
    const ctx = canvas.getContext("2d");
    if (ctx) ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    return { ctx, w, h };
  };

  const spawnImpact = (x, y, color, count = 10) => {
    ringsRef.current.push({ x, y, r0: 6, r1: 46, color, age: 0, life: 0.38 });
    for (let i = 0; i < count; i += 1) {
      const a = (Math.PI * 2 * i) / count + Math.random() * 0.4;
      const sp = 48 + Math.random() * 120;
      particlesRef.current.push({
        x, y,
        vx: Math.cos(a) * sp,
        vy: Math.sin(a) * sp - 28,
        gravity: 230,
        size: 3 + Math.random() * 4,
        rot: Math.random() * Math.PI,
        vrot: (Math.random() - 0.5) * 9,
        color,
        age: 0,
        life: 0.4 + Math.random() * 0.25,
      });
    }
  };

  const ensureLoop = () => {
    if (rafRef.current) return;
    let last = performance.now();

    const frame = (now) => {
      const dt = Math.max(0, Math.min(0.05, (now - last) / 1000));
      last = now;
      const info = syncSize();
      if (!info || !info.ctx) {
        rafRef.current = 0;
        return;
      }
      const { ctx, w, h } = info;
      ctx.clearRect(0, 0, w, h);

      const palette = getThemeFxPalette(detectDarkTheme());
      ctx.globalCompositeOperation = palette.blendMode || "source-over";

      // 1. 충격파 링
      const nextRings = [];
      for (const r of ringsRef.current) {
        r.age += dt;
        const t = Math.max(0, Math.min(1, r.age / r.life));
        if (r.age >= r.life) continue;
        const ease = 1 - Math.pow(1 - t, 3);
        const radius = Math.max(0.5, r.r0 + (r.r1 - r.r0) * ease);
        ctx.save();
        ctx.globalAlpha = (1 - t) * (palette.ringAlpha || 0.72);
        ctx.strokeStyle = r.color;
        ctx.lineWidth = Math.max(1.4, 4.5 * (1 - t));
        ctx.shadowColor = r.color;
        ctx.shadowBlur = 10;
        ctx.beginPath();
        ctx.arc(r.x, r.y, radius, 0, Math.PI * 2);
        ctx.stroke();
        ctx.restore();
        nextRings.push(r);
      }
      ringsRef.current = nextRings;

      // 2. 혜성 꼬리 비행 오브
      const nextOrbs = [];
      for (const o of orbsRef.current) {
        o.age += dt;
        if (o.age < 0) {
          nextOrbs.push(o);
          continue;
        }
        const t = o.age / o.duration;
        if (t >= 1) {
          spawnImpact(o.x1, o.y1, o.color, 9);
          continue;
        }
        const ease = t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2;
        const x = o.x0 + (o.x1 - o.x0) * ease;
        const y = o.y0 + (o.y1 - o.y0) * ease - Math.sin(ease * Math.PI) * o.lift;

        o.trail.push({ x, y });
        if (o.trail.length > 10) o.trail.shift();

        for (let i = 1; i < o.trail.length; i += 1) {
          const frac = i / o.trail.length;
          ctx.save();
          ctx.globalAlpha = frac * 0.65;
          ctx.strokeStyle = o.color;
          ctx.lineWidth = o.radius * 1.45 * frac;
          ctx.lineCap = "round";
          ctx.beginPath();
          ctx.moveTo(o.trail[i - 1].x, o.trail[i - 1].y);
          ctx.lineTo(o.trail[i].x, o.trail[i].y);
          ctx.stroke();
          ctx.restore();
        }

        ctx.save();
        ctx.fillStyle = o.color;
        ctx.shadowColor = o.color;
        ctx.shadowBlur = 16;
        ctx.beginPath();
        ctx.arc(x, y, o.radius, 0, Math.PI * 2);
        ctx.fill();
        ctx.lineWidth = 2;
        ctx.strokeStyle = "#ffffff";
        ctx.stroke();
        ctx.restore();
        nextOrbs.push(o);
      }
      orbsRef.current = nextOrbs;

      // 3. 컷팅 다이아몬드 파티클
      const nextParticles = [];
      for (const p of particlesRef.current) {
        p.age += dt;
        const t = p.age / p.life;
        if (t >= 1) continue;
        p.vy += p.gravity * dt;
        p.x += p.vx * dt;
        p.y += p.vy * dt;
        p.rot += p.vrot * dt;

        ctx.save();
        ctx.translate(p.x, p.y);
        ctx.rotate(p.rot);
        ctx.globalAlpha = Math.max(0, 1 - t);
        ctx.fillStyle = p.color;
        ctx.shadowColor = p.color;
        ctx.shadowBlur = 8;
        const s = p.size * (1 - t * 0.35);
        ctx.beginPath();
        ctx.moveTo(0, -s);
        ctx.lineTo(s * 0.55, 0);
        ctx.lineTo(0, s);
        ctx.lineTo(-s * 0.55, 0);
        ctx.closePath();
        ctx.fill();
        ctx.restore();
        nextParticles.push(p);
      }
      particlesRef.current = nextParticles;

      // 4. 떠오르는 골드 플로팅 텍스트
      ctx.globalCompositeOperation = "source-over";
      const nextTexts = [];
      for (const ft of textsRef.current) {
        ft.age += dt;
        const t = ft.age / ft.life;
        if (t >= 1) continue;
        const y = ft.y - t * 50;
        const alpha = t < 0.18 ? t / 0.18 : 1 - (t - 0.18) / 0.82;
        ctx.save();
        ctx.globalAlpha = Math.max(0, alpha);
        ctx.font = "900 22px Georgia, serif";
        ctx.textAlign = "center";
        ctx.textBaseline = "middle";
        ctx.lineWidth = 4;
        ctx.strokeStyle = "rgba(15, 23, 42, 0.92)";
        ctx.strokeText(ft.text, ft.x, y);
        ctx.fillStyle = ft.color;
        ctx.fillText(ft.text, ft.x, y);
        ctx.restore();
        nextTexts.push(ft);
      }
      textsRef.current = nextTexts;

      if (
        ringsRef.current.length
        || orbsRef.current.length
        || particlesRef.current.length
        || textsRef.current.length
      ) {
        rafRef.current = requestAnimationFrame(frame);
      } else {
        ctx.clearRect(0, 0, w, h);
        rafRef.current = 0;
      }
    };

    rafRef.current = requestAnimationFrame(frame);
  };

  useImperativeHandle(ref, () => ({
    flyOrb({ fromAnchor, toAnchor, fxKey = "gold", count = 1, delayStep = 0.065, speed = 1 }) {
      if (reducedMotion()) return;
      const from = resolvePoint(fromAnchor, { x: 0.5, y: 0.65 });
      const to = resolvePoint(toAnchor, { x: 0.5, y: 0.3 });
      if (!from || !to) return;
      const palette = getThemeFxPalette(detectDarkTheme());
      const colors = palette[fxKey] || palette.gold;
      const n = Math.min(5, Math.max(1, Number(count || 1)));
      for (let i = 0; i < n; i += 1) {
        orbsRef.current.push({
          x0: from.x + (Math.random() - 0.5) * 14,
          y0: from.y + (Math.random() - 0.5) * 10,
          x1: to.x + (Math.random() - 0.5) * 18,
          y1: to.y + (Math.random() - 0.5) * 12,
          lift: 50 + Math.random() * 34,
          radius: 8.5,
          color: colors[i % colors.length],
          age: -i * (delayStep / speed),
          duration: 0.46 / speed,
          trail: [],
        });
      }
      ensureLoop();
    },

    burst({ anchor, fxKey = "gold", count = 24, ring = true, floatText = "", textColor = "#fef08a" }) {
      if (reducedMotion()) return;
      const center = resolvePoint(anchor, { x: 0.5, y: 0.4 });
      if (!center) return;
      const palette = getThemeFxPalette(detectDarkTheme());
      const colors = palette[fxKey] || palette.gold;

      if (ring) {
        ringsRef.current.push({ x: center.x, y: center.y, r0: 14, r1: 112, color: colors[0], age: 0, life: 0.56 });
        ringsRef.current.push({ x: center.x, y: center.y, r0: 8, r1: 72, color: "#fef08a", age: 0, life: 0.42 });
      }
      if (floatText) {
        textsRef.current.push({
          x: center.x,
          y: center.y - 12,
          text: floatText,
          color: textColor,
          age: 0,
          life: 1.1,
        });
      }
      const n = Math.min(44, Math.max(8, Number(count || 24)));
      for (let i = 0; i < n; i += 1) {
        const a = (Math.PI * 2 * i) / n + (Math.random() - 0.5) * 0.35;
        const sp = 85 + Math.random() * 210;
        particlesRef.current.push({
          x: center.x,
          y: center.y,
          vx: Math.cos(a) * sp,
          vy: Math.sin(a) * sp - 52,
          gravity: 270,
          size: 4.5 + Math.random() * 5.2,
          rot: Math.random() * Math.PI,
          vrot: (Math.random() - 0.5) * 9,
          color: colors[i % colors.length],
          age: 0,
          life: 0.5 + Math.random() * 0.35,
        });
      }
      ensureLoop();
    },
  }));

  useEffect(() => () => {
    if (rafRef.current) cancelAnimationFrame(rafRef.current);
  }, []);

  return (
    <canvas
      ref={canvasRef}
      aria-hidden="true"
      className={`pointer-events-none absolute inset-0 h-full w-full ${className}`}
    />
  );
});

export default GameVfxOverlay;
