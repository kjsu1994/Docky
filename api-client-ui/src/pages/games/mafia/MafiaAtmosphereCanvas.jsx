import { forwardRef, useEffect, useImperativeHandle, useRef } from "react";

const PHASE_PALETTES = {
  ROLE_REVEAL: { accent: [129, 140, 248], secondary: [244, 114, 182], mode: "moon" },
  NIGHT_MAFIA: { accent: [244, 63, 94], secondary: [251, 146, 60], mode: "blood" },
  NIGHT_POLICE: { accent: [56, 189, 248], secondary: [129, 140, 248], mode: "searchlight" },
  NIGHT_DOCTOR: { accent: [52, 211, 153], secondary: [45, 212, 191], mode: "heal" },
  DAWN: { accent: [251, 191, 36], secondary: [251, 146, 60], mode: "sunrise" },
  DISCUSSION: { accent: [253, 224, 71], secondary: [148, 163, 184], mode: "sunrise" },
  VOTING: { accent: [245, 158, 11], secondary: [244, 63, 94], mode: "spotlight" },
  TRIAL_RESULT: { accent: [239, 68, 68], secondary: [251, 191, 36], mode: "spotlight" },
  FINISHED: { accent: [250, 204, 21], secondary: [52, 211, 153], mode: "sunrise" },
};

const rgba = (rgb, a) => `rgba(${rgb[0]}, ${rgb[1]}, ${rgb[2]}, ${a})`;

const MafiaAtmosphereCanvas = forwardRef(({ phase = "ROLE_REVEAL", winnerTeam = "" }, ref) => {
  const canvasRef = useRef(null);
  const burstsRef = useRef([]);
  const phaseRef = useRef(phase);
  const winnerRef = useRef(winnerTeam);

  useEffect(() => {
    phaseRef.current = phase;
    winnerRef.current = winnerTeam;
  }, [phase, winnerTeam]);

  useImperativeHandle(ref, () => ({
    emitShieldBurst() {
      const particles = Array.from({ length: 26 }, (_, i) => {
        const angle = (Math.PI * 2 * i) / 26 + Math.random() * 0.2;
        const speed = 1.6 + Math.random() * 2.6;
        return {
          x: 0.5,
          y: 0.48,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed,
          r: 2.5 + Math.random() * 3.5,
          life: 1,
          decay: 0.018 + Math.random() * 0.012,
          rgb: i % 2 === 0 ? [52, 211, 153] : [167, 243, 208],
        };
      });
      burstsRef.current.push({ ring: 0, ringColor: [52, 211, 153], particles });
    },
    emitTragedyPulse() {
      const particles = Array.from({ length: 22 }, () => ({
        x: 0.25 + Math.random() * 0.5,
        y: 0.2 + Math.random() * 0.5,
        vx: (Math.random() - 0.5) * 1.4,
        vy: -0.6 - Math.random() * 1.8,
        r: 2 + Math.random() * 3.2,
        life: 1,
        decay: 0.015 + Math.random() * 0.01,
        rgb: [244, 63, 94],
      }));
      burstsRef.current.push({ ring: 0, ringColor: [244, 63, 94], particles });
    },
    emitGavelSlam() {
      const particles = Array.from({ length: 28 }, (_, i) => {
        const angle = (Math.PI * 2 * i) / 28;
        const speed = 2.0 + Math.random() * 3.2;
        return {
          x: 0.5,
          y: 0.52,
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed,
          r: 2.2 + Math.random() * 3.0,
          life: 1,
          decay: 0.022 + Math.random() * 0.014,
          rgb: i % 2 === 0 ? [251, 191, 36] : [248, 113, 113],
        };
      });
      burstsRef.current.push({ ring: 0, ringColor: [251, 191, 36], particles });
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

    const motes = Array.from({ length: 28 }, () => ({
      x: Math.random(),
      y: Math.random(),
      vx: (Math.random() - 0.5) * 0.00035,
      vy: -0.00025 - Math.random() * 0.0005,
      size: 1.4 + Math.random() * 2.6,
      alpha: 0.16 + Math.random() * 0.42,
      phaseOffset: Math.random() * Math.PI * 2,
    }));

    let rafId = 0;
    let tick = 0;

    const render = () => {
      tick += 0.016;
      ctx.clearRect(0, 0, width, height);

      const curPhase = phaseRef.current;
      const palette =
        curPhase === "FINISHED" && winnerRef.current === "MAFIA"
          ? { accent: [244, 63, 94], secondary: [251, 191, 36], mode: "blood" }
          : PHASE_PALETTES[curPhase] || PHASE_PALETTES.ROLE_REVEAL;

      // 1) Phase-specific atmospheric lighting
      if (palette.mode === "blood" || palette.mode === "moon" || palette.mode === "heal") {
        const moonX = width * 0.86;
        const moonY = height * 0.22;
        const grad = ctx.createRadialGradient(moonX, moonY, 6, moonX, moonY, Math.max(width, height) * 0.45);
        grad.addColorStop(0, rgba(palette.accent, 0.24));
        grad.addColorStop(0.45, rgba(palette.secondary, 0.08));
        grad.addColorStop(1, "rgba(0,0,0,0)");
        ctx.fillStyle = grad;
        ctx.fillRect(0, 0, width, height);
      } else if (palette.mode === "searchlight") {
        const sweep = Math.sin(tick * 0.85) * width * 0.26;
        const cx = width * 0.5 + sweep;
        const grad = ctx.createRadialGradient(cx, height * 0.15, 8, cx, height * 0.55, width * 0.48);
        grad.addColorStop(0, rgba(palette.accent, 0.22));
        grad.addColorStop(0.55, rgba(palette.secondary, 0.07));
        grad.addColorStop(1, "rgba(0,0,0,0)");
        ctx.fillStyle = grad;
        ctx.fillRect(0, 0, width, height);
      } else if (palette.mode === "sunrise") {
        const grad = ctx.createRadialGradient(width * 0.16, 0, 10, width * 0.22, height * 0.2, width * 0.72);
        grad.addColorStop(0, rgba(palette.accent, 0.22));
        grad.addColorStop(0.5, rgba(palette.secondary, 0.08));
        grad.addColorStop(1, "rgba(0,0,0,0)");
        ctx.fillStyle = grad;
        ctx.fillRect(0, 0, width, height);
      } else if (palette.mode === "spotlight") {
        ctx.save();
        const beamGrad = ctx.createLinearGradient(width * 0.5, 0, width * 0.5, height);
        beamGrad.addColorStop(0, rgba(palette.accent, 0.22));
        beamGrad.addColorStop(0.65, rgba(palette.secondary, 0.06));
        beamGrad.addColorStop(1, "rgba(0,0,0,0)");
        ctx.fillStyle = beamGrad;
        ctx.beginPath();
        ctx.moveTo(width * 0.36, 0);
        ctx.lineTo(width * 0.64, 0);
        ctx.lineTo(width * 0.84, height);
        ctx.lineTo(width * 0.16, height);
        ctx.closePath();
        ctx.fill();
        ctx.restore();
      }

      // 2) Floating ambient motes / embers
      for (const m of motes) {
        if (!reducedMotion) {
          m.x += m.vx + Math.sin(tick + m.phaseOffset) * 0.00018;
          m.y += m.vy;
          if (m.y < -0.05) {
            m.y = 1.05;
            m.x = Math.random();
          }
          if (m.x < -0.05) m.x = 1.05;
          if (m.x > 1.05) m.x = -0.05;
        }
        const twinkle = 0.65 + 0.35 * Math.sin(tick * 2.1 + m.phaseOffset);
        ctx.fillStyle = rgba(palette.accent, m.alpha * twinkle);
        ctx.beginPath();
        ctx.arc(m.x * width, m.y * height, m.size, 0, Math.PI * 2);
        ctx.fill();
      }

      // 3) Imperative cinematic bursts (Doctor save shield / Gavel shockwave / Night tragedy)
      if (burstsRef.current.length > 0) {
        const nextBursts = [];
        for (const burst of burstsRef.current) {
          burst.ring += 4.2;
          const ringAlpha = Math.max(0, 0.42 - burst.ring / 260);
          if (ringAlpha > 0.01) {
            ctx.strokeStyle = rgba(burst.ringColor, ringAlpha);
            ctx.lineWidth = 3;
            ctx.beginPath();
            ctx.arc(width * 0.5, height * 0.5, burst.ring, 0, Math.PI * 2);
            ctx.stroke();
          }
          let aliveCount = 0;
          for (const p of burst.particles) {
            if (p.life <= 0) continue;
            p.x += p.vx / Math.max(width, 280);
            p.y += p.vy / Math.max(height, 180);
            p.life -= p.decay;
            if (p.life > 0) {
              aliveCount += 1;
              ctx.fillStyle = rgba(p.rgb, p.life * 0.85);
              ctx.beginPath();
              ctx.arc(p.x * width, p.y * height, p.r * p.life, 0, Math.PI * 2);
              ctx.fill();
            }
          }
          if (aliveCount > 0 || ringAlpha > 0.01) {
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
      className="pointer-events-none absolute inset-0 h-full w-full opacity-90"
    />
  );
});

MafiaAtmosphereCanvas.displayName = "MafiaAtmosphereCanvas";

export default MafiaAtmosphereCanvas;
