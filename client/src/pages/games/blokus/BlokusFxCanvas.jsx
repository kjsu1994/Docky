import { forwardRef, useEffect, useImperativeHandle, useRef } from "react";
import { getCrystalTheme } from "./blokusCrystalPalette.js";

const rgba = (rgb, a) => `rgba(${rgb[0]}, ${rgb[1]}, ${rgb[2]}, ${Math.max(0, Math.min(1, a))})`;

/**
 * 블로커스(Blokus) 크리스탈 2D Canvas VFX 오버레이.
 * - 유휴 시 rAF 완전 정지 (CPU 0%)
 * - 크리스탈 착지 파동 + 파편 + "+5칸!" / "완벽 승리!" 플로팅 텍스트
 */
const BlokusFxCanvas = forwardRef(({ boardSize = 20 }, ref) => {
  const canvasRef = useRef(null);
  const effectsRef = useRef([]);
  const textsRef = useRef([]);
  const rafRef = useRef(0);
  const boardSizeRef = useRef(boardSize);

  useEffect(() => {
    boardSizeRef.current = boardSize;
  }, [boardSize]);

  const reducedMotion = () =>
    typeof window !== "undefined"
    && window.matchMedia?.("(prefers-reduced-motion: reduce)")?.matches;

  const ensureLoop = () => {
    if (reducedMotion() || rafRef.current) return;
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    const render = () => {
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

      if (effectsRef.current.length > 0) {
        const nextEffects = [];
        for (const fx of effectsRef.current) {
          fx.ring += 4.5;
          const ringAlpha = Math.max(0, 0.55 * (1 - fx.ring / fx.maxRing));
          if (ringAlpha > 0.01) {
            ctx.save();
            ctx.strokeStyle = rgba(fx.rgb, ringAlpha);
            ctx.lineWidth = 2.6;
            ctx.beginPath();
            ctx.arc(fx.x * width, fx.y * height, Math.max(1, fx.ring), 0, Math.PI * 2);
            ctx.stroke();
            ctx.strokeStyle = rgba([255, 255, 255], ringAlpha * 0.65);
            ctx.lineWidth = 1.2;
            ctx.beginPath();
            ctx.arc(fx.x * width, fx.y * height, Math.max(1, fx.ring * 0.68), 0, Math.PI * 2);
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
              const sz = Math.max(0.8, s.size * s.life);
              ctx.fillStyle = rgba(s.rgb, s.life * 0.92);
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
          if (alive > 0 || ringAlpha > 0.01) nextEffects.push(fx);
        }
        effectsRef.current = nextEffects;
      }

      if (textsRef.current.length > 0) {
        const nextTexts = [];
        for (const ft of textsRef.current) {
          ft.progress += 0.022;
          if (ft.progress >= 1) continue;
          const alpha = ft.progress < 0.18 ? ft.progress / 0.18 : 1 - (ft.progress - 0.18) / 0.82;
          ctx.save();
          ctx.globalAlpha = Math.max(0, alpha);
          ctx.font = "900 20px Georgia, serif";
          ctx.textAlign = "center";
          ctx.textBaseline = "middle";
          ctx.lineWidth = 4;
          ctx.strokeStyle = "rgba(15, 23, 42, 0.92)";
          ctx.strokeText(ft.text, ft.x * width, ft.y * height - ft.progress * 38);
          ctx.fillStyle = ft.color;
          ctx.fillText(ft.text, ft.x * width, ft.y * height - ft.progress * 38);
          ctx.restore();
          nextTexts.push(ft);
        }
        textsRef.current = nextTexts;
      }

      if (effectsRef.current.length || textsRef.current.length) {
        rafRef.current = window.requestAnimationFrame(render);
      } else {
        ctx.clearRect(0, 0, width, height);
        rafRef.current = 0;
      }
    };

    rafRef.current = window.requestAnimationFrame(render);
  };

  useImperativeHandle(ref, () => ({
    emitCrystalSlam(cells = [], color = "BLUE") {
      if (!cells?.length || reducedMotion()) return;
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
            x: cx, y: cy,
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
        x: avgX, y: avgY,
        ring: 4, maxRing: 96 + cells.length * 14,
        rgb: theme.rgb, shards,
      });
      textsRef.current.push({
        x: avgX, y: avgY,
        text: cells.length >= 5 ? "+5 펜토미노!" : `+${cells.length}칸!`,
        color: "#fde047",
        progress: 0,
      });
      ensureLoop();
    },
    emitVictoryPrism() {
      if (reducedMotion()) return;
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
          x: 0.5, y: 0.5,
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
      textsRef.current.push({ x: 0.5, y: 0.45, text: "BLOKUS 승리!", color: "#fde047", progress: 0 });
      ensureLoop();
    },
  }));

  useEffect(() => () => {
    if (rafRef.current) window.cancelAnimationFrame(rafRef.current);
  }, []);

  return (
    <canvas
      ref={canvasRef}
      aria-hidden="true"
      className="pointer-events-none absolute inset-0 z-20 h-full w-full"
    />
  );
});

BlokusFxCanvas.displayName = "BlokusFxCanvas";

export default BlokusFxCanvas;
