import { forwardRef, useEffect, useImperativeHandle, useRef } from "react";

const CONFETTI_COLORS = ["#f59e0b", "#ef4444", "#0ea5e9", "#10b981", "#8b5cf6", "#ec4899"];

/**
 * 텔레스트레이션 아틀리에 2D Canvas VFX 오버레이.
 * - Retina DPR 자동 스케일링 (선명한 2x 렌더링)
 * - 유휴 시 rAF 완전 정지 (CPU 0%)
 */
export const TelestrationsFxCanvas = forwardRef(({ reducedMotion = false }, ref) => {
  const canvasRef = useRef(null);
  const particlesRef = useRef([]);
  const rafRef = useRef(0);

  const ensureLoop = () => {
    if (reducedMotion || rafRef.current) return;
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    const tick = () => {
      const parent = canvas.parentElement;
      const rect = parent ? parent.getBoundingClientRect() : canvas.getBoundingClientRect();
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const w = Math.max(1, Math.floor(rect.width));
      const h = Math.max(1, Math.floor(rect.height));
      if (canvas.width !== Math.floor(w * dpr) || canvas.height !== Math.floor(h * dpr)) {
        canvas.width = Math.floor(w * dpr);
        canvas.height = Math.floor(h * dpr);
      }
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      ctx.clearRect(0, 0, w, h);

      const list = particlesRef.current;
      for (let i = list.length - 1; i >= 0; i -= 1) {
        const p = list[i];
        p.life += 1;
        if (p.life >= p.maxLife) {
          list.splice(i, 1);
          continue;
        }
        p.x += p.vx;
        p.y += p.vy;
        p.alpha = Math.max(0, 1 - p.life / p.maxLife);
        ctx.save();
        ctx.globalAlpha = p.alpha;
        if (p.kind === "dot") {
          p.vy += 0.14;
          ctx.fillStyle = p.color;
          ctx.beginPath();
          ctx.arc(p.x, p.y, Math.max(0.8, p.radius), 0, Math.PI * 2);
          ctx.fill();
        } else if (p.kind === "confetti") {
          p.vy += 0.04;
          p.rot += p.vrot;
          ctx.translate(p.x, p.y);
          ctx.rotate(p.rot);
          ctx.fillStyle = p.color;
          ctx.fillRect(-p.w / 2, -p.h / 2, p.w, p.h);
        } else if (p.kind === "emoji") {
          ctx.font = `${Math.round(p.size)}px sans-serif`;
          ctx.textAlign = "center";
          ctx.fillText(p.emoji, p.x, p.y);
        }
        ctx.restore();
      }

      if (list.length > 0) {
        rafRef.current = window.requestAnimationFrame(tick);
      } else {
        ctx.clearRect(0, 0, w, h);
        rafRef.current = 0;
      }
    };

    rafRef.current = window.requestAnimationFrame(tick);
  };

  useImperativeHandle(ref, () => ({
    emitInkSplash(color = "#0ea5e9") {
      if (reducedMotion) return;
      const rect = canvasRef.current?.parentElement?.getBoundingClientRect();
      const w = rect?.width || 600;
      const h = rect?.height || 400;
      const cx = w * 0.5;
      const cy = h * 0.45;
      for (let i = 0; i < 24; i += 1) {
        const angle = (Math.PI * 2 * i) / 24 + (Math.random() - 0.5) * 0.35;
        const speed = 2.4 + Math.random() * 5.2;
        particlesRef.current.push({
          kind: "dot",
          x: cx,
          y: cy,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed - 1.2,
          radius: 3 + Math.random() * 5,
          color: i % 3 === 0 ? color : CONFETTI_COLORS[i % CONFETTI_COLORS.length],
          alpha: 1,
          life: 0,
          maxLife: 42 + Math.random() * 20,
        });
      }
      ensureLoop();
    },
    emitReactionBurst(emoji = "🎨") {
      if (reducedMotion) return;
      const rect = canvasRef.current?.parentElement?.getBoundingClientRect();
      const w = rect?.width || 600;
      const h = rect?.height || 400;
      const baseX = w * (0.3 + Math.random() * 0.4);
      const baseY = h * 0.65;
      for (let i = 0; i < 6; i += 1) {
        particlesRef.current.push({
          kind: "emoji",
          emoji,
          x: baseX + (Math.random() - 0.5) * 90,
          y: baseY + (Math.random() - 0.5) * 20,
          vx: (Math.random() - 0.5) * 1.8,
          vy: -(2.6 + Math.random() * 2.2),
          size: 20 + Math.random() * 10,
          alpha: 1,
          life: 0,
          maxLife: 56 + Math.random() * 18,
        });
      }
      ensureLoop();
    },
    emitRevealConfetti() {
      if (reducedMotion) return;
      const rect = canvasRef.current?.parentElement?.getBoundingClientRect();
      const w = rect?.width || 600;
      for (let i = 0; i < 42; i += 1) {
        particlesRef.current.push({
          kind: "confetti",
          x: w * (0.15 + Math.random() * 0.7),
          y: -12 - Math.random() * 50,
          vx: (Math.random() - 0.5) * 3.2,
          vy: 2.2 + Math.random() * 3.6,
          w: 7 + Math.random() * 6,
          h: 4 + Math.random() * 4,
          rot: Math.random() * Math.PI * 2,
          vrot: (Math.random() - 0.5) * 0.2,
          color: CONFETTI_COLORS[i % CONFETTI_COLORS.length],
          alpha: 1,
          life: 0,
          maxLife: 88 + Math.random() * 35,
        });
      }
      ensureLoop();
    },
  }));

  useEffect(() => () => {
    if (rafRef.current) window.cancelAnimationFrame(rafRef.current);
  }, []);

  if (reducedMotion) return null;

  return (
    <canvas
      ref={canvasRef}
      aria-hidden="true"
      className="pointer-events-none absolute inset-0 z-30 h-full w-full"
    />
  );
});

TelestrationsFxCanvas.displayName = "TelestrationsFxCanvas";
export default TelestrationsFxCanvas;
