import { forwardRef, useEffect, useImperativeHandle, useRef } from "react";

export const NoThanksFxCanvas = forwardRef(function NoThanksFxCanvas({ reducedMotion = false }, ref) {
  const canvasRef = useRef(null);
  const particlesRef = useRef([]);
  const ringsRef = useRef([]);
  const chipsRef = useRef([]);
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

      // Shockwave rings
      ringsRef.current = ringsRef.current.filter((ring) => {
        ring.progress += 0.036;
        if (ring.progress >= 1) return false;
        const ease = 1 - (1 - ring.progress) ** 3;
        const r = Math.max(1, ring.r0 + (ring.r1 - ring.r0) * ease);
        ctx.save();
        ctx.strokeStyle = ring.color;
        ctx.globalAlpha = (1 - ring.progress) * 0.72;
        ctx.lineWidth = Math.max(1, 3.2 * (1 - ring.progress));
        ctx.beginPath();
        ctx.arc(ring.x * w, ring.y * h, r, 0, Math.PI * 2);
        ctx.stroke();
        ctx.restore();
        return true;
      });

      // Flying brass chips
      chipsRef.current = chipsRef.current.filter((chip) => {
        chip.t += chip.speed;
        if (chip.t >= 1) return false;
        const u = chip.t;
        const ease = u < 0.5 ? 2 * u * u : 1 - ((-2 * u + 2) ** 2) / 2;
        const x = (chip.x0 + (chip.x1 - chip.x0) * ease) * w;
        const arc = -Math.sin(u * Math.PI) * chip.arcHeight;
        const y = (chip.y0 + (chip.y1 - chip.y0) * ease) * h + arc;
        ctx.save();
        ctx.translate(x, y);
        ctx.rotate(u * Math.PI * 3);
        ctx.fillStyle = "#f59e0b";
        ctx.strokeStyle = "#fef3c7";
        ctx.lineWidth = 2;
        ctx.beginPath();
        ctx.arc(0, 0, chip.size, 0, Math.PI * 2);
        ctx.fill();
        ctx.stroke();
        ctx.fillStyle = "#fffbeb";
        ctx.beginPath();
        ctx.arc(0, 0, chip.size * 0.48, 0, Math.PI * 2);
        ctx.fill();
        ctx.restore();
        return true;
      });

      // Spark particles
      particlesRef.current = particlesRef.current.filter((p) => {
        p.life -= 0.024;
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
        ctx.fillRect(-p.size / 2, -p.size / 2, p.size, p.size * 0.65);
        ctx.restore();
        return true;
      });

      // Floating texts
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

      if (ringsRef.current.length || chipsRef.current.length || particlesRef.current.length || textsRef.current.length) {
        rafRef.current = requestAnimationFrame(step);
      } else {
        rafRef.current = 0;
      }
    };
    rafRef.current = requestAnimationFrame(step);
  };

  useImperativeHandle(ref, () => ({
    emitChipToss() {
      if (reducedMotion) return;
      chipsRef.current.push({
        x0: 0.16 + Math.random() * 0.68,
        y0: 0.88,
        x1: 0.56,
        y1: 0.52,
        t: 0,
        speed: 0.055,
        arcHeight: 68,
        size: 10,
      });
      ringsRef.current.push({ x: 0.56, y: 0.52, r0: 10, r1: 64, progress: 0, color: "#f59e0b" });
      textsRef.current.push({ x: 0.56, y: 0.44, text: "PASS -1칩", color: "#fde047", progress: 0 });
      ensureLoop();
    },
    emitPotSweep(count = 4, runEffect = "NONE") {
      if (reducedMotion) return;
      const canvas = canvasRef.current;
      const w = canvas?.clientWidth || 600;
      const h = canvas?.clientHeight || 360;
      const chipTotal = Math.max(1, Math.min(10, Number(count) || 1));
      for (let i = 0; i < chipTotal; i += 1) {
        chipsRef.current.push({
          x0: 0.5 + (Math.random() - 0.5) * 0.16,
          y0: 0.5 + (Math.random() - 0.5) * 0.12,
          x1: 0.5 + (Math.random() - 0.5) * 0.35,
          y1: 0.94,
          t: -i * 0.05,
          speed: 0.048,
          arcHeight: 42 + i * 5,
          size: 9,
        });
      }
      const isSpecial = runEffect === "BRIDGE" || runEffect === "EXTEND_HIGH" || runEffect === "EXTEND_LOW";
      textsRef.current.push({
        x: 0.45,
        y: 0.42,
        text: runEffect === "BRIDGE" ? "BRIDGE!" : isSpecial ? "연속 연결!" : `+${chipTotal} 칩`,
        color: runEffect === "BRIDGE" ? "#fde047" : isSpecial ? "#6ee7b7" : "#fbbf24",
        progress: 0,
      });
      ringsRef.current.push({
        x: 0.42,
        y: 0.48,
        r0: 14,
        r1: isSpecial ? 140 : 92,
        progress: 0,
        color: runEffect === "BRIDGE" ? "#fbbf24" : isSpecial ? "#10b981" : "#f97316",
      });
      const sparkCount = runEffect === "BRIDGE" ? 34 : isSpecial ? 22 : 14;
      const colors = runEffect === "BRIDGE"
        ? ["#fbbf24", "#10b981", "#fef08a", "#34d399"]
        : isSpecial
          ? ["#10b981", "#34d399", "#fbbf24"]
          : ["#f59e0b", "#fb923c", "#fde68a"];
      for (let i = 0; i < sparkCount; i += 1) {
        const ang = (Math.PI * 2 * i) / sparkCount + Math.random() * 0.3;
        const spd = 2.2 + Math.random() * 4.5;
        particlesRef.current.push({
          x: w * 0.45,
          y: h * 0.48,
          vx: Math.cos(ang) * spd,
          vy: Math.sin(ang) * spd - 1.4,
          gravity: 0.14,
          size: 4 + Math.random() * 4,
          rot: Math.random() * Math.PI,
          vrot: (Math.random() - 0.5) * 0.25,
          life: 0.85 + Math.random() * 0.35,
          color: colors[i % colors.length],
        });
      }
      ensureLoop();
    },
    emitVictoryShower() {
      if (reducedMotion) return;
      const canvas = canvasRef.current;
      const w = canvas?.clientWidth || 600;
      const colors = ["#fbbf24", "#10b981", "#f97316", "#fde047", "#38bdf8"];
      for (let i = 0; i < 42; i += 1) {
        particlesRef.current.push({
          x: w * (0.1 + Math.random() * 0.8),
          y: -10 - Math.random() * 40,
          vx: (Math.random() - 0.5) * 2.2,
          vy: 1.5 + Math.random() * 3.2,
          gravity: 0.06,
          size: 5 + Math.random() * 4,
          rot: Math.random() * Math.PI,
          vrot: (Math.random() - 0.5) * 0.22,
          life: 1.3 + Math.random() * 0.4,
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

export default NoThanksFxCanvas;
