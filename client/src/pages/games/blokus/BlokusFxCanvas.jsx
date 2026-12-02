import { forwardRef, useEffect, useImperativeHandle, useRef } from "react";
import { getCrystalTheme } from "./blokusCrystalPalette.js";

const rgba = (rgb, a) => `rgba(${rgb[0]}, ${rgb[1]}, ${rgb[2]}, ${a})`;

const BlokusFxCanvas = forwardRef(({ boardSize = 20 }, ref) => {
  const canvasRef = useRef(null);
  const effectsRef = useRef([]);
  const boardSizeRef = useRef(boardSize);

  useEffect(() => {
    boardSizeRef.current = boardSize;
  }, [boardSize]);

  useImperativeHandle(ref, () => ({
    emitCrystalSlam(cells = [], color = "BLUE") {
      if (!cells?.length) return;
      const theme = getCrystalTheme(color);
      const size = Math.max(1, boardSizeRef.current || 20);
      const avgX = cells.reduce((s, c) => s + (Number(c.x) + 0.5) / size, 0) / cells.length;
      const avgY = cells.reduce((s, c) => s + (Number(c.y) + 0.5) / size, 0) / cells.length;

      const shards = [];
      for (const cell of cells) {
        const cx = (Number(cell.x) + 0.5) / size;
        const cy = (Number(cell.y) + 0.5) / size;
        for (let i = 0; i < 5; i += 1) {
          const angle = Math.random() * Math.PI * 2;
          const speed = 1.2 + Math.random() * 2.8;
          shards.push({
            x: cx,
            y: cy,
            vx: Math.cos(angle) * speed,
            vy: Math.sin(angle) * speed,
            size: 2.2 + Math.random() * 3.0,
            rot: Math.random() * Math.PI,
            vrot: (Math.random() - 0.5) * 0.25,
            life: 1,
            decay: 0.024 + Math.random() * 0.014,
            rgb: i % 3 === 0 ? [255, 255, 255] : theme.rgb,
          });
        }
      }
      effectsRef.current.push({
        x: avgX,
        y: avgY,
        ring: 4,
        maxRing: 96 + cells.length * 14,
        rgb: theme.rgb,
        shards,
      });
    },
    emitVictoryPrism() {
      const palette = [
        [59, 130, 246],
        [245, 158, 11],
        [244, 63, 94],
        [16, 185, 129],
      ];
      const shards = Array.from({ length: 44 }, (_, i) => {
        const angle = (Math.PI * 2 * i) / 44 + Math.random() * 0.2;
        const speed = 2.0 + Math.random() * 4.0;
        return {
          x: 0.5,
          y: 0.5,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed,
          size: 3 + Math.random() * 3.5,
          rot: Math.random() * Math.PI,
          vrot: (Math.random() - 0.5) * 0.2,
          life: 1,
          decay: 0.015 + Math.random() * 0.01,
          rgb: palette[i % palette.length],
        };
      });
      effectsRef.current.push({ x: 0.5, y: 0.5, ring: 8, maxRing: 220, rgb: [251, 191, 36], shards });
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

    let rafId = 0;
    const render = () => {
      ctx.clearRect(0, 0, width, height);

      if (effectsRef.current.length > 0 && !reducedMotion) {
        const nextEffects = [];
        for (const fx of effectsRef.current) {
          fx.ring += 4.5;
          const ringAlpha = Math.max(0, 0.55 * (1 - fx.ring / fx.maxRing));
          if (ringAlpha > 0.01) {
            ctx.save();
            ctx.strokeStyle = rgba(fx.rgb, ringAlpha);
            ctx.lineWidth = 2.6;
            ctx.beginPath();
            ctx.arc(fx.x * width, fx.y * height, fx.ring, 0, Math.PI * 2);
            ctx.stroke();
            ctx.strokeStyle = rgba([255, 255, 255], ringAlpha * 0.65);
            ctx.lineWidth = 1.2;
            ctx.beginPath();
            ctx.arc(fx.x * width, fx.y * height, fx.ring * 0.68, 0, Math.PI * 2);
            ctx.stroke();
            ctx.restore();
          }

          let alive = 0;
          for (const s of fx.shards) {
            if (s.life <= 0) continue;
            s.x += s.vx / Math.max(width, 280);
            s.y += s.vy / Math.max(height, 280);
            s.vx *= 0.96;
            s.vy *= 0.96;
            s.rot += s.vrot;
            s.life -= s.decay;
            if (s.life > 0) {
              alive += 1;
              ctx.save();
              ctx.translate(s.x * width, s.y * height);
              ctx.rotate(s.rot);
              const sz = s.size * s.life;
              ctx.fillStyle = rgba(s.rgb, s.life * 0.92);
              // Faceted diamond crystal shard
              ctx.beginPath();
              ctx.moveTo(0, -sz * 1.2);
              ctx.lineTo(sz * 0.85, 0);
              ctx.lineTo(0, sz * 1.2);
              ctx.lineTo(-sz * 0.85, 0);
              ctx.closePath();
              ctx.fill();
              ctx.restore();
            }
          }
          if (alive > 0 || ringAlpha > 0.01) {
            nextEffects.push(fx);
          }
        }
        effectsRef.current = nextEffects;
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
      className="pointer-events-none absolute inset-0 z-30 h-full w-full"
    />
  );
});

BlokusFxCanvas.displayName = "BlokusFxCanvas";

export default BlokusFxCanvas;
