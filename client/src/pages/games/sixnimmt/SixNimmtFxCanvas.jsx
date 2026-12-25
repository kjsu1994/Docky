import { forwardRef, useEffect, useImperativeHandle, useRef } from "react";

export const SixNimmtFxCanvas = forwardRef(function SixNimmtFxCanvas({ reducedMotion = false }, ref) {
  const canvasRef = useRef(null);
  const particlesRef = useRef([]);
  const ringsRef = useRef([]);
  const textsRef = useRef([]);
  const rafRef = useRef(0);

  const ensureLoop = () => {
    if (rafRef.current) return;
    const step = () => {
      const canvas = canvasRef.current;
      if (!canvas) {
        rafRef.current = 0;
        return;
      }
      const ctx = canvas.getContext("2d");
      const dpr = window.devicePixelRatio || 1;
      const w = canvas.clientWidth || 1;
      const h = canvas.clientHeight || 1;
      if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) {
        canvas.width = Math.round(w * dpr);
        canvas.height = Math.round(h * dpr);
      }
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      ctx.clearRect(0, 0, w, h);

      ringsRef.current = ringsRef.current.filter((ring) => {
        ring.progress += 0.04;
        if (ring.progress >= 1) return false;
        const ease = 1 - (1 - ring.progress) ** 3;
        const r = Math.max(1, ring.r0 + (ring.r1 - ring.r0) * ease);
        ctx.save();
        ctx.strokeStyle = ring.color;
        ctx.globalAlpha = (1 - ring.progress) * 0.78;
        ctx.lineWidth = Math.max(1.2, 3.6 * (1 - ring.progress));
        ctx.beginPath();
        ctx.arc(ring.x * w, ring.y * h, r, 0, Math.PI * 2);
        ctx.stroke();
        ctx.restore();
        return true;
      });

      particlesRef.current = particlesRef.current.filter((p) => {
        p.life -= 0.025;
        if (p.life <= 0) return false;
        p.x += p.vx;
        p.y += p.vy;
        p.vy += p.gravity;
        ctx.save();
        ctx.globalAlpha = Math.max(0, p.life);
        ctx.fillStyle = p.color;
        ctx.translate(p.x, p.y);
        ctx.rotate(p.rot);
        p.rot += p.vrot;
        ctx.fillRect(-p.size / 2, -p.size / 2, p.size, p.size * 0.7);
        ctx.restore();
        return true;
      });

      textsRef.current = textsRef.current.filter((ft) => {
        ft.progress += 0.022;
        if (ft.progress >= 1) return false;
        const alpha = ft.progress < 0.18 ? ft.progress / 0.18 : 1 - (ft.progress - 0.18) / 0.82;
        ctx.save();
        ctx.globalAlpha = Math.max(0, alpha);
        ctx.font = "900 22px Georgia, serif";
        ctx.textAlign = "center";
        ctx.textBaseline = "middle";
        ctx.lineWidth = 4;
        ctx.strokeStyle = "rgba(15, 23, 42, 0.92)";
        ctx.strokeText(ft.text, ft.x * w, ft.y * h - ft.progress * 44);
        ctx.fillStyle = ft.color;
        ctx.fillText(ft.text, ft.x * w, ft.y * h - ft.progress * 44);
        ctx.restore();
        return true;
      });

      if (ringsRef.current.length || particlesRef.current.length || textsRef.current.length) {
        rafRef.current = requestAnimationFrame(step);
      } else {
        rafRef.current = 0;
      }
    };
    rafRef.current = requestAnimationFrame(step);
  };

  useImperativeHandle(ref, () => ({
    emitPlace(rowIndex = 0, bulls = 1) {
      if (reducedMotion) return;
      const y = 0.28 + Math.max(0, Math.min(3, rowIndex)) * 0.19;
      const color = bulls >= 7 ? "#fbbf24" : bulls >= 5 ? "#e11d48" : "#10b981";
      ringsRef.current.push({ x: 0.54, y, r0: 8, r1: bulls >= 5 ? 88 : 56, progress: 0, color });
      ensureLoop();
    },
    emitBust(rowIndex = 0, bullsCollected = 5) {
      if (reducedMotion) return;
      const canvas = canvasRef.current;
      const w = canvas?.clientWidth || 560;
      const h = canvas?.clientHeight || 420;
      const yNorm = 0.28 + Math.max(0, Math.min(3, rowIndex)) * 0.19;
      ringsRef.current.push({ x: 0.5, y: yNorm, r0: 14, r1: 150, progress: 0, color: "#ef4444" });
      ringsRef.current.push({ x: 0.5, y: yNorm, r0: 8, r1: 105, progress: 0, color: "#f59e0b" });
      textsRef.current.push({ x: 0.5, y: yNorm, text: `+${bullsCollected} 벌점!`, color: "#fda4af", progress: 0 });
      const count = Math.min(36, 16 + Math.max(0, Number(bullsCollected) || 0) * 2);
      const colors = ["#ef4444", "#f97316", "#fbbf24", "#fde047"];
      for (let i = 0; i < count; i += 1) {
        const ang = (Math.PI * 2 * i) / count + Math.random() * 0.25;
        const spd = 2.4 + Math.random() * 4.8;
        particlesRef.current.push({
          x: w * 0.5,
          y: h * yNorm,
          vx: Math.cos(ang) * spd,
          vy: Math.sin(ang) * spd - 1.2,
          gravity: 0.15,
          size: 4.5 + Math.random() * 4,
          rot: Math.random() * Math.PI,
          vrot: (Math.random() - 0.5) * 0.28,
          life: 0.9 + Math.random() * 0.35,
          color: colors[i % colors.length],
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
      className="pointer-events-none absolute inset-0 z-20 h-full w-full"
    />
  );
});

export default SixNimmtFxCanvas;
