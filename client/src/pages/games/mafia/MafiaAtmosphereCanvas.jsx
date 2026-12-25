import { forwardRef, useEffect, useImperativeHandle, useRef } from "react";

const rgba = (rgb, a) => `rgba(${rgb[0]}, ${rgb[1]}, ${rgb[2]}, ${Math.max(0, Math.min(1, a))})`;

/**
 * 마피아(Mafia) 시네마틱 2D Canvas VFX 오버레이.
 * - 유휴 시 rAF 완전 정지 (CPU 0%)
 * - 의사 구출 방패 파동, 밤의 비극 레드 펄스, 재판 처형 가벨 충격파 + 플로팅 텍스트
 */
const MafiaAtmosphereCanvas = forwardRef(({ phase = "ROLE_REVEAL", winnerTeam = "" }, ref) => {
  const canvasRef = useRef(null);
  const burstsRef = useRef([]);
  const textsRef = useRef([]);
  const rafRef = useRef(0);

  const reducedMotion = () =>
    typeof window !== "undefined"
    && window.matchMedia?.("(prefers-reduced-motion: reduce)")?.matches;

  const ensureLoop = () => {
    if (rafRef.current) return;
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

      if (burstsRef.current.length > 0) {
        const remaining = [];
        for (const b of burstsRef.current) {
          b.ring += 4.2;
          const cx = width * 0.5;
          const cy = height * 0.45;
          const ringAlpha = Math.max(0, 1 - b.ring / 140);
          if (ringAlpha > 0.02) {
            ctx.save();
            ctx.strokeStyle = rgba(b.ringColor, ringAlpha * 0.8);
            ctx.lineWidth = Math.max(1.5, 4 * ringAlpha);
            ctx.shadowColor = rgba(b.ringColor, 0.75);
            ctx.shadowBlur = 12;
            ctx.beginPath();
            ctx.arc(cx, cy, Math.max(1, b.ring), 0, Math.PI * 2);
            ctx.stroke();
            ctx.restore();
          }

          const alive = [];
          for (const p of b.particles) {
            p.x += p.vx / Math.max(1, width);
            p.y += p.vy / Math.max(1, height);
            p.life -= p.decay;
            if (p.life <= 0) continue;
            ctx.save();
            ctx.fillStyle = rgba(p.rgb, p.life);
            ctx.shadowColor = rgba(p.rgb, 0.7);
            ctx.shadowBlur = 8;
            ctx.beginPath();
            ctx.arc(p.x * width, p.y * height, Math.max(0.8, p.r * p.life), 0, Math.PI * 2);
            ctx.fill();
            ctx.restore();
            alive.push(p);
          }
          b.particles = alive;
          if (ringAlpha > 0.02 || alive.length > 0) remaining.push(b);
        }
        burstsRef.current = remaining;
      }

      if (textsRef.current.length > 0) {
        const remaining = [];
        for (const ft of textsRef.current) {
          ft.progress += 0.022;
          if (ft.progress >= 1) continue;
          const alpha = ft.progress < 0.18 ? ft.progress / 0.18 : 1 - (ft.progress - 0.18) / 0.82;
          ctx.save();
          ctx.globalAlpha = Math.max(0, alpha);
          ctx.font = "900 24px Georgia, serif";
          ctx.textAlign = "center";
          ctx.textBaseline = "middle";
          ctx.lineWidth = 4.5;
          ctx.strokeStyle = "rgba(9, 13, 24, 0.92)";
          ctx.strokeText(ft.text, width * 0.5, height * 0.4 - ft.progress * 44);
          ctx.fillStyle = ft.color;
          ctx.fillText(ft.text, width * 0.5, height * 0.4 - ft.progress * 44);
          ctx.restore();
          remaining.push(ft);
        }
        textsRef.current = remaining;
      }

      if (burstsRef.current.length || textsRef.current.length) {
        rafRef.current = requestAnimationFrame(render);
      } else {
        ctx.clearRect(0, 0, width, height);
        rafRef.current = 0;
      }
    };

    rafRef.current = requestAnimationFrame(render);
  };

  useImperativeHandle(ref, () => ({
    emitShieldBurst() {
      if (reducedMotion()) return;
      const particles = Array.from({ length: 26 }, (_, i) => {
        const angle = (Math.PI * 2 * i) / 26 + Math.random() * 0.2;
        const speed = 1.8 + Math.random() * 2.8;
        return {
          x: 0.5, y: 0.48,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed,
          r: 2.8 + Math.random() * 3.5,
          life: 1,
          decay: 0.018 + Math.random() * 0.012,
          rgb: i % 2 === 0 ? [52, 211, 153] : [167, 243, 208],
        };
      });
      burstsRef.current.push({ ring: 4, ringColor: [52, 211, 153], particles });
      textsRef.current.push({ text: "구출 성공!", color: "#6ee7b7", progress: 0 });
      ensureLoop();
    },
    emitTragedyPulse() {
      if (reducedMotion()) return;
      const particles = Array.from({ length: 24 }, () => ({
        x: 0.25 + Math.random() * 0.5,
        y: 0.2 + Math.random() * 0.5,
        vx: (Math.random() - 0.5) * 1.6,
        vy: -0.8 - Math.random() * 2.0,
        r: 2.4 + Math.random() * 3.2,
        life: 1,
        decay: 0.015 + Math.random() * 0.01,
        rgb: [244, 63, 94],
      }));
      burstsRef.current.push({ ring: 4, ringColor: [244, 63, 94], particles });
      textsRef.current.push({ text: "비극 발생...", color: "#fda4af", progress: 0 });
      ensureLoop();
    },
    emitGavelSlam() {
      if (reducedMotion()) return;
      const particles = Array.from({ length: 28 }, (_, i) => {
        const angle = (Math.PI * 2 * i) / 28;
        const speed = 2.2 + Math.random() * 3.2;
        return {
          x: 0.5, y: 0.52,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed,
          r: 2.5 + Math.random() * 3.0,
          life: 1,
          decay: 0.022 + Math.random() * 0.014,
          rgb: i % 2 === 0 ? [251, 191, 36] : [248, 113, 113],
        };
      });
      burstsRef.current.push({ ring: 4, ringColor: [251, 191, 36], particles });
      textsRef.current.push({ text: "재판 판결!", color: "#fde047", progress: 0 });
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
      data-winner={winnerTeam}
      aria-hidden="true"
      className="pointer-events-none absolute inset-0 z-20 h-full w-full"
    />
  );
});

MafiaAtmosphereCanvas.displayName = "MafiaAtmosphereCanvas";

export default MafiaAtmosphereCanvas;
