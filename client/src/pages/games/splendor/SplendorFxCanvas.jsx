import React, { useEffect, useImperativeHandle, useRef } from "react";
import { detectDarkTheme, getThemeFxPalette } from "../../../game-motion/motionTokens";

/**
 * 온라인 게임급 DOM-앵커 2D Canvas 보석 VFX 엔진.
 * - 혜성 꼬리(Comet Trail)가 달린 포물선 비행 보석 오브 + 착지 충격파
 * - 컷팅 다이아몬드 스파클 폭발 & 이중 충격파 링
 * - 카드 구매/귀족 방문 시 떠오르는 골드 플로팅 텍스트 (+N점)
 * - 활성 이펙트가 없을 때는 rAF 즉시 정지 (유휴 CPU 0%)
 */
const SplendorFxCanvas = React.forwardRef(function SplendorFxCanvas({ containerRef }, ref) {
  const canvasRef = useRef(null);
  const particlesRef = useRef([]);
  const arcsRef = useRef([]);
  const ringsRef = useRef([]);
  const textsRef = useRef([]);
  const rafRef = useRef(0);

  const reducedMotion = () =>
    typeof window !== "undefined"
    && window.matchMedia?.("(prefers-reduced-motion: reduce)")?.matches;

  const getAnchorCenter = (anchorName) => {
    const host = containerRef?.current;
    if (!host || !anchorName) return null;
    const el = host.querySelector(`[data-fx-anchor="${anchorName}"]`);
    if (!el) return null;
    const hostRect = host.getBoundingClientRect();
    const rect = el.getBoundingClientRect();
    return {
      x: rect.left - hostRect.left + rect.width / 2,
      y: rect.top - hostRect.top + rect.height / 2,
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
    ringsRef.current.push({ x, y, r0: 6, r1: 42, color, age: 0, life: 0.36 });
    for (let i = 0; i < count; i += 1) {
      const a = (Math.PI * 2 * i) / count + Math.random() * 0.4;
      const sp = 45 + Math.random() * 110;
      particlesRef.current.push({
        x, y,
        vx: Math.cos(a) * sp,
        vy: Math.sin(a) * sp - 25,
        gravity: 220,
        size: 3 + Math.random() * 4,
        rot: Math.random() * Math.PI,
        vrot: (Math.random() - 0.5) * 9,
        color,
        age: 0,
        life: 0.38 + Math.random() * 0.24,
      });
    }
  };

  const ensureLoop = () => {
    if (rafRef.current) return;
    let last = performance.now();

    const frame = (now) => {
      const dt = Math.min(0.05, (now - last) / 1000);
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

      // 1. 이중 충격파 링
      const nextRings = [];
      for (const r of ringsRef.current) {
        r.age += dt;
        const t = r.age / r.life;
        if (t >= 1) continue;
        const ease = 1 - Math.pow(1 - t, 3);
        const radius = r.r0 + (r.r1 - r.r0) * ease;
        ctx.save();
        ctx.globalAlpha = (1 - t) * (palette.ringAlpha || 0.72);
        ctx.strokeStyle = r.color;
        ctx.lineWidth = Math.max(1.5, 4.5 * (1 - t));
        ctx.shadowColor = r.color;
        ctx.shadowBlur = 10;
        ctx.beginPath();
        ctx.arc(r.x, r.y, radius, 0, Math.PI * 2);
        ctx.stroke();
        ctx.restore();
        nextRings.push(r);
      }
      ringsRef.current = nextRings;

      // 2. 혜성 꼬리가 달린 포물선 보석 오브
      const nextArcs = [];
      for (const a of arcsRef.current) {
        a.age += dt;
        if (a.age < 0) {
          nextArcs.push(a);
          continue;
        }
        const t = a.age / a.duration;
        if (t >= 1) {
          spawnImpact(a.x1, a.y1, a.color, 9);
          continue;
        }
        const ease = t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2;
        const x = a.x0 + (a.x1 - a.x0) * ease;
        const y = a.y0 + (a.y1 - a.y0) * ease - Math.sin(ease * Math.PI) * a.lift;

        a.trail.push({ x, y });
        if (a.trail.length > 10) a.trail.shift();

        // 혜성 에너지 꼬리 렌더
        for (let i = 1; i < a.trail.length; i += 1) {
          const frac = i / a.trail.length;
          ctx.save();
          ctx.globalAlpha = frac * 0.65;
          ctx.strokeStyle = a.color;
          ctx.lineWidth = a.radius * 1.45 * frac;
          ctx.lineCap = "round";
          ctx.beginPath();
          ctx.moveTo(a.trail[i - 1].x, a.trail[i - 1].y);
          ctx.lineTo(a.trail[i].x, a.trail[i].y);
          ctx.stroke();
          ctx.restore();
        }

        // 미세 스파클 잔상 배출
        if (Math.random() < 0.45) {
          particlesRef.current.push({
            x, y,
            vx: (Math.random() - 0.5) * 36,
            vy: (Math.random() - 0.5) * 36,
            gravity: 60,
            size: 2.2 + Math.random() * 2.4,
            rot: Math.random() * Math.PI,
            vrot: 6,
            color: "#ffffff",
            age: 0,
            life: 0.25,
          });
        }

        // 보석 코어 오브
        ctx.save();
        ctx.fillStyle = a.color;
        ctx.shadowColor = a.color;
        ctx.shadowBlur = 18;
        ctx.beginPath();
        ctx.arc(x, y, a.radius, 0, Math.PI * 2);
        ctx.fill();
        ctx.lineWidth = 2.2;
        ctx.strokeStyle = "#ffffff";
        ctx.stroke();
        ctx.restore();
        nextArcs.push(a);
      }
      arcsRef.current = nextArcs;

      // 3. 컷팅 다이아몬드 스파클 파티클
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

      // 4. 떠오르는 골드 플로팅 텍스트 (+N점 / 귀족!)
      ctx.globalCompositeOperation = "source-over";
      const nextTexts = [];
      for (const ft of textsRef.current) {
        ft.age += dt;
        const t = ft.age / ft.life;
        if (t >= 1) continue;
        const y = ft.y - t * 48;
        const alpha = t < 0.2 ? t / 0.2 : 1 - (t - 0.2) / 0.8;
        ctx.save();
        ctx.globalAlpha = Math.max(0, alpha);
        ctx.font = "900 22px Georgia, serif";
        ctx.textAlign = "center";
        ctx.textBaseline = "middle";
        ctx.lineWidth = 4;
        ctx.strokeStyle = "rgba(15, 23, 42, 0.9)";
        ctx.strokeText(ft.text, ft.x, y);
        ctx.fillStyle = ft.color;
        ctx.fillText(ft.text, ft.x, y);
        ctx.restore();
        nextTexts.push(ft);
      }
      textsRef.current = nextTexts;

      if (
        ringsRef.current.length
        || arcsRef.current.length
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
    flyGem({ fromAnchor, toAnchor, fxKey = "gold", count = 1, delayStep = 0.065, speed = 1 }) {
      if (reducedMotion()) return;
      const from = getAnchorCenter(fromAnchor);
      const to = getAnchorCenter(toAnchor);
      if (!from || !to) return;
      const palette = getThemeFxPalette(detectDarkTheme());
      const colors = palette[fxKey] || palette.gold;
      const n = Math.min(4, Math.max(1, Number(count || 1)));
      for (let i = 0; i < n; i += 1) {
        arcsRef.current.push({
          x0: from.x + (Math.random() - 0.5) * 14,
          y0: from.y + (Math.random() - 0.5) * 10,
          x1: to.x + (Math.random() - 0.5) * 18,
          y1: to.y + (Math.random() - 0.5) * 12,
          lift: 54 + Math.random() * 34,
          radius: 9,
          color: colors[i % colors.length],
          age: -i * (delayStep / speed),
          duration: 0.48 / speed,
          trail: [],
        });
      }
      ensureLoop();
    },

    burstAnchor({ anchor, fxKey = "gold", count = 24, ring = true, floatText = "" }) {
      if (reducedMotion()) return;
      const pos = getAnchorCenter(anchor);
      const host = containerRef?.current;
      const center = pos || (host ? { x: host.clientWidth / 2, y: host.clientHeight * 0.35 } : null);
      if (!center) return;
      const palette = getThemeFxPalette(detectDarkTheme());
      const colors = palette[fxKey] || palette.gold;

      if (ring) {
        ringsRef.current.push({ x: center.x, y: center.y, r0: 14, r1: 112, color: colors[0], age: 0, life: 0.56 });
        ringsRef.current.push({ x: center.x, y: center.y, r0: 8, r1: 74, color: "#fef08a", age: 0, life: 0.42 });
      }

      if (floatText) {
        textsRef.current.push({
          x: center.x,
          y: center.y - 12,
          text: floatText,
          color: "#fef08a",
          age: 0,
          life: 1.05,
        });
      }

      const n = Math.min(44, Math.max(8, Number(count || 24)));
      for (let i = 0; i < n; i += 1) {
        const angle = (Math.PI * 2 * i) / n + (Math.random() - 0.5) * 0.35;
        const speed = 85 + Math.random() * 210;
        particlesRef.current.push({
          x: center.x,
          y: center.y,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed - 55,
          gravity: 270,
          size: 4.5 + Math.random() * 5.5,
          rot: Math.random() * Math.PI,
          vrot: (Math.random() - 0.5) * 9,
          color: colors[i % colors.length],
          age: 0,
          life: 0.52 + Math.random() * 0.36,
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
      className="pointer-events-none absolute inset-0 z-30 h-full w-full"
    />
  );
});

export default SplendorFxCanvas;
