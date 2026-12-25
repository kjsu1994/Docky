import { forwardRef, useEffect, useImperativeHandle, useRef } from "react";

const rgba = (rgb, a) => `rgba(${rgb[0]}, ${rgb[1]}, ${rgb[2]}, ${Math.max(0, Math.min(1, a))})`;

/**
 * 포커 온라인 게임급 2D Canvas VFX 오버레이.
 * - 유휴 시 rAF 완전 정지 (CPU 0%)
 * - 혜성 꼬리 카지노 칩 비행, 올인 이중 충격파, 쇼다운 골드 버스트 & 플로팅 텍스트
 */
const PokerFxCanvas = forwardRef(({ phase = "PREFLOP", isShowdown = false }, ref) => {
  const canvasRef = useRef(null);
  const flightsRef = useRef([]);
  const burstsRef = useRef([]);
  const textsRef = useRef([]);
  const rafRef = useRef(0);
  const lastRef = useRef(0);

  const reducedMotion = () =>
    typeof window !== "undefined"
    && window.matchMedia?.("(prefers-reduced-motion: reduce)")?.matches;

  const ensureLoop = () => {
    if (rafRef.current) return;
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    lastRef.current = performance.now();

    const render = (now) => {
      const dt = Math.max(0.001, Math.min(0.05, (now - lastRef.current) / 1000));
      lastRef.current = now;

      const rect = canvas.getBoundingClientRect();
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const width = Math.max(1, Math.floor(rect.width));
      const height = Math.max(1, Math.floor(rect.height));
      if (canvas.width !== Math.floor(width * dpr) || canvas.height !== Math.floor(height * dpr)) {
        canvas.width = Math.floor(width * dpr);
        canvas.height = Math.floor(height * dpr);
      }
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      ctx.clearRect(0, 0, width, height);

      // 1) 혜성 꼬리 카지노 칩 비행
      if (flightsRef.current.length > 0) {
        const remaining = [];
        for (const chip of flightsRef.current) {
          chip.t += chip.speed * (dt * 60);
          if (chip.t < 0) {
            remaining.push(chip);
            continue;
          }
          if (chip.t >= 1) continue;
          const ease = 1 - Math.pow(1 - chip.t, 3);
          const x = (chip.sx + (chip.tx - chip.sx) * ease) * width;
          const arcLift = Math.sin(chip.t * Math.PI) * Math.min(62, height * 0.2);
          const y = (chip.sy + (chip.ty - chip.sy) * ease) * height - arcLift;
          const alpha = chip.t > 0.82 ? (1 - chip.t) / 0.18 : 1;

          chip.trail.push({ x, y });
          if (chip.trail.length > 8) chip.trail.shift();

          for (let i = 1; i < chip.trail.length; i += 1) {
            const frac = i / chip.trail.length;
            ctx.save();
            ctx.strokeStyle = rgba(chip.rgb, alpha * frac * 0.65);
            ctx.lineWidth = Math.max(1.2, 8.5 * frac);
            ctx.lineCap = "round";
            ctx.beginPath();
            ctx.moveTo(chip.trail[i - 1].x, chip.trail[i - 1].y);
            ctx.lineTo(chip.trail[i].x, chip.trail[i].y);
            ctx.stroke();
            ctx.restore();
          }

          ctx.save();
          ctx.fillStyle = rgba(chip.rgb, alpha * 0.96);
          ctx.shadowColor = rgba(chip.rgb, 0.85);
          ctx.shadowBlur = 12;
          ctx.strokeStyle = rgba([255, 255, 255], alpha * 0.9);
          ctx.lineWidth = 2;
          ctx.beginPath();
          ctx.arc(x, y, 7, 0, Math.PI * 2);
          ctx.fill();
          ctx.stroke();
          ctx.restore();
          remaining.push(chip);
        }
        flightsRef.current = remaining;
      }

      // 2) 충격파 링 + 다이아몬드 파티클 버스트
      if (burstsRef.current.length > 0) {
        const remaining = [];
        for (const b of burstsRef.current) {
          b.ring += 4.6 * (dt * 60);
          const cx = b.x * width;
          const cy = b.y * height;
          const ringAlpha = Math.max(0, 1 - b.ring / 140);
          if (ringAlpha > 0.02) {
            ctx.save();
            ctx.strokeStyle = rgba(b.ringColor, ringAlpha * 0.8);
            ctx.lineWidth = Math.max(1.4, 4 * ringAlpha);
            ctx.shadowColor = rgba(b.ringColor, 0.75);
            ctx.shadowBlur = 12;
            ctx.beginPath();
            ctx.arc(cx, cy, Math.max(1, b.ring), 0, Math.PI * 2);
            ctx.stroke();
            ctx.restore();
          }

          const alive = [];
          for (const p of b.particles) {
            p.x += (p.vx * dt * 60) / Math.max(1, width);
            p.y += (p.vy * dt * 60) / Math.max(1, height);
            p.vy += 0.08 * (dt * 60);
            p.life -= p.decay * (dt * 60);
            if (p.life <= 0) continue;
            ctx.save();
            ctx.fillStyle = rgba(p.rgb, p.life);
            ctx.shadowColor = rgba(p.rgb, 0.75);
            ctx.shadowBlur = 8;
            const px = p.x * width;
            const py = p.y * height;
            const s = Math.max(1.2, p.r * p.life);
            ctx.beginPath();
            ctx.moveTo(px, py - s);
            ctx.lineTo(px + s * 0.65, py);
            ctx.lineTo(px, py + s);
            ctx.lineTo(px - s * 0.65, py);
            ctx.closePath();
            ctx.fill();
            ctx.restore();
            alive.push(p);
          }
          b.particles = alive;
          if (ringAlpha > 0.02 || alive.length > 0) remaining.push(b);
        }
        burstsRef.current = remaining;
      }

      // 3) 떠오르는 플로팅 텍스트
      if (textsRef.current.length > 0) {
        const remaining = [];
        for (const ft of textsRef.current) {
          ft.age += dt;
          const t = ft.age / ft.life;
          if (t >= 1) continue;
          const y = ft.y * height - t * 52;
          const alpha = t < 0.16 ? t / 0.16 : 1 - (t - 0.16) / 0.84;
          ctx.save();
          ctx.globalAlpha = Math.max(0, alpha);
          ctx.font = "900 24px Georgia, serif";
          ctx.textAlign = "center";
          ctx.textBaseline = "middle";
          ctx.lineWidth = 4.5;
          ctx.strokeStyle = "rgba(9, 13, 24, 0.92)";
          ctx.strokeText(ft.text, ft.x * width, y);
          ctx.fillStyle = ft.color;
          ctx.fillText(ft.text, ft.x * width, y);
          ctx.restore();
          remaining.push(ft);
        }
        textsRef.current = remaining;
      }

      if (flightsRef.current.length || burstsRef.current.length || textsRef.current.length) {
        rafRef.current = requestAnimationFrame(render);
      } else {
        ctx.clearRect(0, 0, width, height);
        rafRef.current = 0;
      }
    };

    rafRef.current = requestAnimationFrame(render);
  };

  useImperativeHandle(ref, () => ({
    emitChipFlight(fromX = 0.5, fromY = 0.78, rgb = [251, 191, 36]) {
      if (reducedMotion()) return;
      const chips = Array.from({ length: 6 }, (_, i) => ({
        sx: fromX + (Math.random() - 0.5) * 0.08,
        sy: fromY + (Math.random() - 0.5) * 0.04,
        tx: 0.5 + (Math.random() - 0.5) * 0.06,
        ty: 0.34 + (Math.random() - 0.5) * 0.04,
        t: -i * 0.06,
        speed: 0.044 + Math.random() * 0.012,
        rgb: i % 2 === 0 ? rgb : [254, 240, 138],
        trail: [],
      }));
      flightsRef.current.push(...chips);
      ensureLoop();
    },
    emitAllInShockwave() {
      if (reducedMotion()) return;
      const particles = Array.from({ length: 30 }, (_, i) => {
        const angle = (Math.PI * 2 * i) / 30 + Math.random() * 0.18;
        const speed = 2.4 + Math.random() * 3.6;
        return {
          x: 0.5,
          y: 0.42,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed,
          r: 3 + Math.random() * 3.8,
          life: 1,
          decay: 0.018 + Math.random() * 0.012,
          rgb: i % 2 === 0 ? [244, 63, 94] : [251, 191, 36],
        };
      });
      burstsRef.current.push({ x: 0.5, y: 0.42, ring: 4, ringColor: [244, 63, 94], particles });
      burstsRef.current.push({ x: 0.5, y: 0.42, ring: 18, ringColor: [251, 191, 36], particles: [] });
      textsRef.current.push({ x: 0.5, y: 0.38, text: "ALL-IN!", color: "#fda4af", age: 0, life: 1.1 });
      ensureLoop();
    },
    emitShowdownBurst() {
      if (reducedMotion()) return;
      const particles = Array.from({ length: 36 }, (_, i) => {
        const angle = (Math.PI * 2 * i) / 36;
        const speed = 2.2 + Math.random() * 3.8;
        return {
          x: 0.5,
          y: 0.38,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed - 0.8,
          r: 3 + Math.random() * 3.5,
          life: 1,
          decay: 0.014 + Math.random() * 0.01,
          rgb: i % 3 === 0 ? [250, 204, 21] : i % 3 === 1 ? [52, 211, 153] : [254, 249, 195],
        };
      });
      burstsRef.current.push({ x: 0.5, y: 0.38, ring: 4, ringColor: [250, 204, 21], particles });
      textsRef.current.push({ x: 0.5, y: 0.34, text: "SHOWDOWN!", color: "#fde047", age: 0, life: 1.2 });
      ensureLoop();
    },
  }));

  useEffect(() => () => {
    if (rafRef.current) cancelAnimationFrame(rafRef.current);
  }, []);

  return (
    <canvas
      ref={canvasRef}
      data-phase={phase}
      data-showdown={isShowdown ? "1" : "0"}
      aria-hidden="true"
      className="pointer-events-none absolute inset-0 z-20 h-full w-full"
    />
  );
});

PokerFxCanvas.displayName = "PokerFxCanvas";

export default PokerFxCanvas;
