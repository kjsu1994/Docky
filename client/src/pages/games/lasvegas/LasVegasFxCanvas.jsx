import { forwardRef, useEffect, useImperativeHandle, useRef } from "react";

/**
 * 라스베가스(Las Vegas) 그랜드 스트립 전용 2D Canvas VFX 레이어.
 * - 유휴 시 rAF 완전 정지 (CPU 0%)
 * - 주사위 착지 펠트 충격파 + 동점 상쇄 스파크 & "TIE CLASH!" + 황금 코인 분수 & "JACKPOT!" 플로팅 텍스트
 */
export const LasVegasFxCanvas = forwardRef(({ disabled = false, isFinalRound = false }, ref) => {
    const canvasRef = useRef(null);
    const particlesRef = useRef([]);
    const ringsRef = useRef([]);
    const flashesRef = useRef([]);
    const textsRef = useRef([]);
    const rafRef = useRef(0);

    const ensureLoop = () => {
        if (disabled || rafRef.current) return;
        const canvas = canvasRef.current;
        if (!canvas) return;
        const ctx = canvas.getContext("2d");
        if (!ctx) return;

        const loop = () => {
            const rect = canvas.getBoundingClientRect();
            const dpr = Math.min(window.devicePixelRatio || 1, 2);
            const width = Math.max(1, rect.width);
            const height = Math.max(1, rect.height);
            if (canvas.width !== Math.round(width * dpr) || canvas.height !== Math.round(height * dpr)) {
                canvas.width = Math.round(width * dpr);
                canvas.height = Math.round(height * dpr);
            }
            ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
            ctx.clearRect(0, 0, width, height);

            // 1. 펠트 충격파 링
            for (let i = ringsRef.current.length - 1; i >= 0; i -= 1) {
                const ring = ringsRef.current[i];
                ring.r += (ring.maxR - ring.r) * 0.16;
                ring.alpha -= 0.036;
                if (ring.alpha <= 0.02) {
                    ringsRef.current.splice(i, 1);
                    continue;
                }
                ctx.save();
                ctx.globalAlpha = Math.max(0, ring.alpha);
                ctx.strokeStyle = ring.color;
                ctx.lineWidth = ring.width;
                ctx.shadowColor = ring.color;
                ctx.shadowBlur = 10;
                ctx.beginPath();
                ctx.arc((ring.xPct / 100) * width, (ring.yPct / 100) * height, Math.max(1, ring.r), 0, Math.PI * 2);
                ctx.stroke();
                ctx.restore();
            }

            // 2. 동점 상쇄 X 섬광
            for (let i = flashesRef.current.length - 1; i >= 0; i -= 1) {
                const f = flashesRef.current[i];
                f.scale += 0.08;
                f.alpha -= 0.045;
                if (f.alpha <= 0.02) {
                    flashesRef.current.splice(i, 1);
                    continue;
                }
                const cx = (f.xPct / 100) * width;
                const cy = (f.yPct / 100) * height;
                const arm = 22 * f.scale;
                ctx.save();
                ctx.globalAlpha = Math.max(0, f.alpha);
                ctx.strokeStyle = "#fb7185";
                ctx.lineWidth = 4;
                ctx.lineCap = "round";
                ctx.beginPath();
                ctx.moveTo(cx - arm, cy - arm);
                ctx.lineTo(cx + arm, cy + arm);
                ctx.moveTo(cx + arm, cy - arm);
                ctx.lineTo(cx - arm, cy + arm);
                ctx.stroke();
                ctx.restore();
            }

            // 3. 파티클
            for (let i = particlesRef.current.length - 1; i >= 0; i -= 1) {
                const p = particlesRef.current[i];
                p.vx *= 0.985;
                p.vy += p.gravity;
                p.xPct += (p.vx / Math.max(1, width)) * 100;
                p.yPct += (p.vy / Math.max(1, height)) * 100;
                p.alpha -= p.decay;
                if (p.alpha <= 0.02) {
                    particlesRef.current.splice(i, 1);
                    continue;
                }
                const px = (p.xPct / 100) * width;
                const py = (p.yPct / 100) * height;
                ctx.save();
                ctx.globalAlpha = Math.max(0, p.alpha);
                ctx.fillStyle = p.color;
                ctx.shadowColor = p.color;
                ctx.shadowBlur = 8;
                if (p.shape === "bill") {
                    ctx.translate(px, py);
                    ctx.rotate(p.vx * 0.4);
                    ctx.fillRect(-p.size * 1.1, -p.size * 0.6, p.size * 2.2, p.size * 1.2);
                } else if (p.shape === "diamond" || p.shape === "spark") {
                    ctx.beginPath();
                    ctx.moveTo(px, py - p.size);
                    ctx.lineTo(px + p.size * 0.7, py);
                    ctx.lineTo(px, py + p.size);
                    ctx.lineTo(px - p.size * 0.7, py);
                    ctx.closePath();
                    ctx.fill();
                } else {
                    ctx.beginPath();
                    ctx.arc(px, py, Math.max(0.8, p.size * 0.7), 0, Math.PI * 2);
                    ctx.fill();
                }
                ctx.restore();
            }

            // 4. 플로팅 텍스트
            for (let i = textsRef.current.length - 1; i >= 0; i -= 1) {
                const ft = textsRef.current[i];
                ft.progress += 0.022;
                if (ft.progress >= 1) {
                    textsRef.current.splice(i, 1);
                    continue;
                }
                const tx = (ft.xPct / 100) * width;
                const ty = (ft.yPct / 100) * height - ft.progress * 44;
                const alpha = ft.progress < 0.18 ? ft.progress / 0.18 : 1 - (ft.progress - 0.18) / 0.82;
                ctx.save();
                ctx.globalAlpha = Math.max(0, alpha);
                ctx.font = "900 22px Georgia, serif";
                ctx.textAlign = "center";
                ctx.textBaseline = "middle";
                ctx.lineWidth = 4;
                ctx.strokeStyle = "rgba(9, 13, 24, 0.92)";
                ctx.strokeText(ft.text, tx, ty);
                ctx.fillStyle = ft.color;
                ctx.fillText(ft.text, tx, ty);
                ctx.restore();
            }

            if (ringsRef.current.length || flashesRef.current.length || particlesRef.current.length || textsRef.current.length) {
                rafRef.current = requestAnimationFrame(loop);
            } else {
                ctx.clearRect(0, 0, width, height);
                rafRef.current = 0;
            }
        };

        rafRef.current = requestAnimationFrame(loop);
    };

    useImperativeHandle(ref, () => ({
        emitDiceSlam(xPct, yPct, color = "#facc15") {
            if (disabled) return;
            ringsRef.current.push({ xPct, yPct, r: 10, maxR: 86, alpha: 0.9, color, width: 3.5 });
            ringsRef.current.push({ xPct, yPct, r: 4, maxR: 54, alpha: 0.7, color: "#ffffff", width: 2 });
            for (let i = 0; i < 16; i += 1) {
                const angle = (Math.PI * 2 * i) / 16 + Math.random() * 0.25;
                const speed = 1.6 + Math.random() * 3.4;
                particlesRef.current.push({
                    xPct, yPct,
                    vx: Math.cos(angle) * speed,
                    vy: Math.sin(angle) * speed - 0.6,
                    gravity: 0.08,
                    size: 2.6 + Math.random() * 2.8,
                    alpha: 1,
                    decay: 0.028 + Math.random() * 0.015,
                    color: i % 3 === 0 ? "#fef08a" : color,
                    shape: i % 2 === 0 ? "circle" : "diamond",
                });
            }
            ensureLoop();
        },
        emitTieClash(xPct, yPct) {
            if (disabled) return;
            ringsRef.current.push({ xPct, yPct, r: 12, maxR: 96, alpha: 0.95, color: "#f43f5e", width: 4 });
            flashesRef.current.push({ xPct, yPct, alpha: 1, scale: 0.6 });
            textsRef.current.push({ xPct, yPct: Math.max(12, yPct - 4), text: "TIE CLASH!", color: "#fda4af", progress: 0 });
            for (let i = 0; i < 22; i += 1) {
                const angle = Math.random() * Math.PI * 2;
                const speed = 2.4 + Math.random() * 4.5;
                particlesRef.current.push({
                    xPct, yPct,
                    vx: Math.cos(angle) * speed,
                    vy: Math.sin(angle) * speed,
                    gravity: 0.04,
                    size: 2.5 + Math.random() * 3,
                    alpha: 1,
                    decay: 0.032 + Math.random() * 0.018,
                    color: i % 2 === 0 ? "#fb7185" : "#fde047",
                    shape: "spark",
                });
            }
            ensureLoop();
        },
        emitCashFountain(xPct, yPct) {
            if (disabled) return;
            ringsRef.current.push({ xPct, yPct, r: 10, maxR: 92, alpha: 0.95, color: "#facc15", width: 4 });
            textsRef.current.push({ xPct, yPct: Math.max(12, yPct - 4), text: "PAYOUT!", color: "#fde047", progress: 0 });
            const colors = ["#facc15", "#fde047", "#34d399", "#fbbf24", "#ffffff"];
            for (let i = 0; i < 26; i += 1) {
                const angle = -Math.PI / 2 + (Math.random() - 0.5) * 1.65;
                const speed = 2.8 + Math.random() * 4.4;
                particlesRef.current.push({
                    xPct, yPct,
                    vx: Math.cos(angle) * speed,
                    vy: Math.sin(angle) * speed,
                    gravity: 0.14,
                    size: 3.4 + Math.random() * 3.4,
                    alpha: 1,
                    decay: 0.017 + Math.random() * 0.01,
                    color: colors[i % colors.length],
                    shape: i % 3 === 0 ? "bill" : "circle",
                });
            }
            ensureLoop();
        },
        emitJackpotSweep() {
            if (disabled) return;
            textsRef.current.push({ xPct: 50, yPct: 35, text: "JACKPOT!", color: "#fde047", progress: 0 });
            const colors = ["#facc15", "#fde047", "#34d399", "#38bdf8", "#fb7185"];
            for (let i = 0; i < 48; i += 1) {
                const xPct = 15 + Math.random() * 70;
                const yPct = 20 + Math.random() * 45;
                const angle = -Math.PI / 2 + (Math.random() - 0.5) * 2.2;
                const speed = 2 + Math.random() * 4.5;
                particlesRef.current.push({
                    xPct, yPct,
                    vx: Math.cos(angle) * speed,
                    vy: Math.sin(angle) * speed,
                    gravity: 0.1,
                    size: 3 + Math.random() * 4,
                    alpha: 1,
                    decay: 0.013 + Math.random() * 0.008,
                    color: colors[i % colors.length],
                    shape: i % 2 === 0 ? "bill" : "diamond",
                });
            }
            ensureLoop();
        },
    }), [disabled]);

    useEffect(() => () => {
        if (rafRef.current) cancelAnimationFrame(rafRef.current);
    }, []);

    return (
        <canvas
            ref={canvasRef}
            data-final-round={isFinalRound ? "1" : "0"}
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 z-30 h-full w-full"
        />
    );
});

LasVegasFxCanvas.displayName = "LasVegasFxCanvas";

export default LasVegasFxCanvas;
