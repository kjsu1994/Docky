import { forwardRef, useEffect, useImperativeHandle, useRef } from "react";

const rgba = (rgb, a) => `rgba(${rgb[0]}, ${rgb[1]}, ${rgb[2]}, ${a})`;

const PokerFxCanvas = forwardRef(({ phase = "PREFLOP", isShowdown = false }, ref) => {
  const canvasRef = useRef(null);
  const flightsRef = useRef([]);
  const burstsRef = useRef([]);
  const showdownRef = useRef(isShowdown);
  const phaseRef = useRef(phase);

  useEffect(() => {
    phaseRef.current = phase;
    showdownRef.current = isShowdown;
  }, [isShowdown, phase]);

  useImperativeHandle(ref, () => ({
    emitChipFlight(fromX = 0.5, fromY = 0.78, rgb = [251, 191, 36]) {
      const chips = Array.from({ length: 6 }, (_, i) => ({
        sx: fromX + (Math.random() - 0.5) * 0.08,
        sy: fromY + (Math.random() - 0.5) * 0.04,
        tx: 0.5 + (Math.random() - 0.5) * 0.06,
        ty: 0.34 + (Math.random() - 0.5) * 0.04,
        t: -i * 0.06,
        speed: 0.048 + Math.random() * 0.012,
        rgb: i % 2 === 0 ? rgb : [254, 240, 138],
      }));
      flightsRef.current.push(...chips);
    },
    emitAllInShockwave() {
      const particles = Array.from({ length: 28 }, (_, i) => {
        const angle = (Math.PI * 2 * i) / 28 + Math.random() * 0.18;
        const speed = 2.0 + Math.random() * 3.2;
        return {
          x: 0.5,
          y: 0.42,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed,
          r: 2.4 + Math.random() * 3.4,
          life: 1,
          decay: 0.018 + Math.random() * 0.012,
          rgb: i % 2 === 0 ? [244, 63, 94] : [251, 191, 36],
        };
      });
      burstsRef.current.push({ x: 0.5, y: 0.42, ring: 0, ringColor: [244, 63, 94], particles });
      burstsRef.current.push({ x: 0.5, y: 0.42, ring: 14, ringColor: [251, 191, 36], particles: [] });
    },
    emitShowdownBurst() {
      const particles = Array.from({ length: 34 }, (_, i) => {
        const angle = (Math.PI * 2 * i) / 34;
        const speed = 1.8 + Math.random() * 3.4;
        return {
          x: 0.5,
          y: 0.38,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed - 0.6,
          r: 2.5 + Math.random() * 3.2,
          life: 1,
          decay: 0.014 + Math.random() * 0.01,
          rgb: i % 3 === 0 ? [250, 204, 21] : i % 3 === 1 ? [52, 211, 153] : [254, 249, 195],
        };
      });
      burstsRef.current.push({ x: 0.5, y: 0.38, ring: 0, ringColor: [250, 204, 21], particles });
    },
  }));

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return undefined;
    const ctx = canvas.getContext("2d");
    if (!ctx) return undefined;

    const reducedMotion =
      typeof window !== "undefined" &&
      window.matchMedia?.("(prefers-reduced-motion: reduce)")?.matches;

    let width = 0;
    let height = 0;
    const resize = () => {
      const rect = canvas.getBoundingClientRect();
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      width = Math.max(1, Math.floor(rect.width));
      height = Math.max(1, Math.floor(rect.height));
      canvas.width = Math.floor(width * dpr);
      canvas.height = Math.floor(height * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    };
    resize();

    const bokeh = Array.from({ length: 18 }, () => ({
      x: Math.random(),
      y: Math.random(),
      vx: (Math.random() - 0.5) * 0.00024,
      vy: -0.00018 - Math.random() * 0.0003,
      r: 1.6 + Math.random() * 2.8,
      alpha: 0.1 + Math.random() * 0.24,
      offset: Math.random() * Math.PI * 2,
    }));

    let rafId = 0;
    let tick = 0;

    const render = () => {
      tick += 0.016;
      ctx.clearRect(0, 0, width, height);

      // 1) Overhead dealer lamp spotlight glow
      const spot = ctx.createRadialGradient(
        width * 0.5,
        height * 0.28,
        12,
        width * 0.5,
        height * 0.42,
        Math.max(width, height) * 0.58,
      );
      if (showdownRef.current) {
        spot.addColorStop(0, "rgba(251, 191, 36, 0.20)");
        spot.addColorStop(0.5, "rgba(16, 185, 129, 0.08)");
        spot.addColorStop(1, "rgba(0,0,0,0)");
      } else if (phaseRef.current === "RIVER" || phaseRef.current === "FINAL_BET") {
        spot.addColorStop(0, "rgba(245, 158, 11, 0.14)");
        spot.addColorStop(0.55, "rgba(16, 185, 129, 0.06)");
        spot.addColorStop(1, "rgba(0,0,0,0)");
      } else {
        spot.addColorStop(0, "rgba(167, 243, 208, 0.12)");
        spot.addColorStop(0.55, "rgba(16, 185, 129, 0.04)");
        spot.addColorStop(1, "rgba(0,0,0,0)");
      }
      ctx.fillStyle = spot;
      ctx.fillRect(0, 0, width, height);

      // 2) Champagne-gold ambient dust motes
      for (const b of bokeh) {
        if (!reducedMotion) {
          b.x += b.vx + Math.sin(tick + b.offset) * 0.00012;
          b.y += b.vy;
          if (b.y < -0.05) {
            b.y = 1.05;
            b.x = Math.random();
          }
          if (b.x < -0.05) b.x = 1.05;
          if (b.x > 1.05) b.x = -0.05;
        }
        const pulse = 0.65 + 0.35 * Math.sin(tick * 1.9 + b.offset);
        ctx.fillStyle = rgba([253, 224, 71], b.alpha * pulse);
        ctx.beginPath();
        ctx.arc(b.x * width, b.y * height, b.r, 0, Math.PI * 2);
        ctx.fill();
      }

      // 3) Flying casino chips arcing into central pot
      if (flightsRef.current.length > 0) {
        const remaining = [];
        for (const chip of flightsRef.current) {
          chip.t += chip.speed;
          if (chip.t < 0) {
            remaining.push(chip);
            continue;
          }
          if (chip.t >= 1) {
            continue;
          }
          const ease = 1 - Math.pow(1 - chip.t, 3);
          const x = (chip.sx + (chip.tx - chip.sx) * ease) * width;
          const arcLift = Math.sin(chip.t * Math.PI) * Math.min(54, height * 0.18);
          const y = (chip.sy + (chip.ty - chip.sy) * ease) * height - arcLift;
          const alpha = chip.t > 0.82 ? (1 - chip.t) / 0.18 : 1;

          ctx.save();
          ctx.fillStyle = rgba(chip.rgb, alpha * 0.95);
          ctx.strokeStyle = rgba([255, 255, 255], alpha * 0.85);
          ctx.lineWidth = 1.8;
          ctx.beginPath();
          ctx.arc(x, y, 6.2, 0, Math.PI * 2);
          ctx.fill();
          ctx.stroke();
          ctx.restore();
          remaining.push(chip);
        }
        flightsRef.current = remaining;
      }

      // 4) Shockwave rings & showdown sparks
      if (burstsRef.current.length > 0) {
        const nextBursts = [];
        for (const burst of burstsRef.current) {
          burst.ring += 4.6;
          const ringAlpha = Math.max(0, 0.45 - burst.ring / 260);
          if (ringAlpha > 0.01) {
            ctx.strokeStyle = rgba(burst.ringColor, ringAlpha);
            ctx.lineWidth = 3;
            ctx.beginPath();
            ctx.arc(burst.x * width, burst.y * height, burst.ring, 0, Math.PI * 2);
            ctx.stroke();
          }
          let alive = 0;
          for (const p of burst.particles) {
            if (p.life <= 0) continue;
            p.x += p.vx / Math.max(width, 280);
            p.y += p.vy / Math.max(height, 180);
            p.life -= p.decay;
            if (p.life > 0) {
              alive += 1;
              ctx.fillStyle = rgba(p.rgb, p.life * 0.9);
              ctx.beginPath();
              ctx.arc(p.x * width, p.y * height, p.r * p.life, 0, Math.PI * 2);
              ctx.fill();
            }
          }
          if (alive > 0 || ringAlpha > 0.01) {
            nextBursts.push(burst);
          }
        }
        burstsRef.current = nextBursts;
      }

      if (!reducedMotion) {
        rafId = window.requestAnimationFrame(render);
      }
    };

    render();
    const ro = typeof ResizeObserver !== "undefined" ? new ResizeObserver(resize) : null;
    ro?.observe(canvas);

    return () => {
      if (rafId) window.cancelAnimationFrame(rafId);
      ro?.disconnect();
    };
  }, []);

  return (
    <canvas
      ref={canvasRef}
      aria-hidden="true"
      className="pointer-events-none absolute inset-0 h-full w-full"
    />
  );
});

PokerFxCanvas.displayName = "PokerFxCanvas";

export default PokerFxCanvas;
