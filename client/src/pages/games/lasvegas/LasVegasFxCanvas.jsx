import { forwardRef, useEffect, useImperativeHandle, useRef } from "react";

/**
 * 라스베가스(Las Vegas) 그랜드 스트립 전용 60fps 2D Canvas FX 레이어.
 * - pointer-events-none으로 모든 터치/클릭을 통과시킨다.
 * - 샴페인 골드 보케 + 주사위 착지 펠트 충격파 + 동점 상쇄 전기 스파크 + 라운드 정산 황금 코인 분수 연출.
 */
export const LasVegasFxCanvas = forwardRef(({ disabled = false, isFinalRound = false }, ref) => {
    const canvasRef = useRef(null);
    const particlesRef = useRef([]);
    const ringsRef = useRef([]);
    const flashesRef = useRef([]);
    const ambientRef = useRef([]);
    const rafRef = useRef(0);
    const finalRef = useRef(isFinalRound);
    finalRef.current = isFinalRound;

    useImperativeHandle(ref, () => ({
        emitDiceSlam(xPct, yPct, color = "#facc15") {
            if (disabled) return;
            ringsRef.current.push({ xPct, yPct, r: 10, maxR: 86, alpha: 0.9, color, width: 3.5 });
            ringsRef.current.push({ xPct, yPct, r: 4, maxR: 54, alpha: 0.7, color: "#ffffff", width: 2 });
            for (let i = 0; i < 16; i += 1) {
                const angle = (Math.PI * 2 * i) / 16 + Math.random() * 0.25;
                const speed = 1.6 + Math.random() * 3.4;
                particlesRef.current.push({
                    xPct,
                    yPct,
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
        },
        emitTieClash(xPct, yPct) {
            if (disabled) return;
            ringsRef.current.push({ xPct, yPct, r: 12, maxR: 96, alpha: 0.95, color: "#f43f5e", width: 4 });
            flashesRef.current.push({ xPct, yPct, alpha: 1, scale: 0.6 });
            for (let i = 0; i < 22; i += 1) {
                const angle = Math.random() * Math.PI * 2;
                const speed = 2.4 + Math.random() * 4.5;
                particlesRef.current.push({
                    xPct,
                    yPct,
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
        },
        emitCashFountain(xPct, yPct) {
            if (disabled) return;
            ringsRef.current.push({ xPct, yPct, r: 10, maxR: 92, alpha: 0.95, color: "#facc15", width: 4 });
            const colors = ["#facc15", "#fde047", "#34d399", "#fbbf24", "#ffffff"];
            for (let i = 0; i < 26; i += 1) {
                const angle = -Math.PI / 2 + (Math.random() - 0.5) * 1.65;
                const speed = 2.8 + Math.random() * 4.4;
                particlesRef.current.push({
                    xPct,
                    yPct,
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
        },
        emitJackpotSweep() {
            if (disabled) return;
            const colors = ["#facc15", "#fde047", "#34d399", "#38bdf8", "#fb7185"];
            for (let i = 0; i < 48; i += 1) {
                const xPct = 15 + Math.random() * 70;
                const yPct = 20 + Math.random() * 45;
                const angle = -Math.PI / 2 + (Math.random() - 0.5) * 2.2;
                const speed = 2 + Math.random() * 4.5;
                particlesRef.current.push({
                    xPct,
                    yPct,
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
        },
    }), [disabled]);

    useEffect(() => {
        if (disabled) return undefined;
        const canvas = canvasRef.current;
        if (!canvas) return undefined;
        const ctx = canvas.getContext("2d");
        if (!ctx) return undefined;

        let width = 0;
        let height = 0;
        const resize = () => {
            const rect = canvas.getBoundingClientRect();
            const dpr = Math.min(window.devicePixelRatio || 1, 2);
            width = Math.max(1, rect.width);
            height = Math.max(1, rect.height);
            canvas.width = Math.round(width * dpr);
            canvas.height = Math.round(height * dpr);
            ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
        };
        resize();
        const ro = typeof ResizeObserver !== "undefined" ? new ResizeObserver(resize) : null;
        ro?.observe(canvas);

        // 은은한 샴페인 골드 보케 부유 입자 초기화
        ambientRef.current = Array.from({ length: 16 }, () => ({
            x: Math.random(),
            y: Math.random(),
            r: 1.4 + Math.random() * 2.2,
            vy: -0.00018 - Math.random() * 0.00024,
            phase: Math.random() * Math.PI * 2,
        }));

        const loop = (ts) => {
            ctx.clearRect(0, 0, width, height);

            // 1. 샴페인 골드 보케 입자
            const ambientAlpha = finalRef.current ? 0.34 : 0.18;
            for (let i = 0; i < ambientRef.current.length; i += 1) {
                const a = ambientRef.current[i];
                a.y += a.vy;
                if (a.y < -0.05) {
                    a.y = 1.05;
                    a.x = Math.random();
                }
                const pulse = 0.55 + 0.45 * Math.sin(ts * 0.002 + a.phase);
                ctx.save();
                ctx.globalAlpha = ambientAlpha * pulse;
                ctx.fillStyle = finalRef.current ? "#fde047" : "#fbbf24";
                ctx.beginPath();
                ctx.arc(a.x * width, a.y * height, a.r, 0, Math.PI * 2);
                ctx.fill();
                ctx.restore();
            }

            // 2. 펠트 충격파 링
            for (let i = ringsRef.current.length - 1; i >= 0; i -= 1) {
                const ring = ringsRef.current[i];
                ring.r += (ring.maxR - ring.r) * 0.16;
                ring.alpha -= 0.036;
                if (ring.alpha <= 0.02) {
                    ringsRef.current.splice(i, 1);
                    continue;
                }
                ctx.save();
                ctx.globalAlpha = ring.alpha;
                ctx.strokeStyle = ring.color;
                ctx.lineWidth = ring.width;
                ctx.beginPath();
                ctx.arc((ring.xPct / 100) * width, (ring.yPct / 100) * height, ring.r, 0, Math.PI * 2);
                ctx.stroke();
                ctx.restore();
            }

            // 3. 동점 상쇄 X 섬광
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
                const len = 24 * f.scale;
                ctx.save();
                ctx.globalAlpha = f.alpha;
                ctx.strokeStyle = "#fb7185";
                ctx.lineWidth = 4.5;
                ctx.lineCap = "round";
                ctx.beginPath();
                ctx.moveTo(cx - len, cy - len);
                ctx.lineTo(cx + len, cy + len);
                ctx.moveTo(cx + len, cy - len);
                ctx.lineTo(cx - len, cy + len);
                ctx.stroke();
                ctx.restore();
            }

            // 4. 칩/코인/지폐/스파크 파티클
            for (let i = particlesRef.current.length - 1; i >= 0; i -= 1) {
                const p = particlesRef.current[i];
                p.xPct += (p.vx / Math.max(240, width)) * 100;
                p.yPct += (p.vy / Math.max(240, height)) * 100;
                p.vy += p.gravity;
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
                if (p.shape === "bill") {
                    ctx.translate(px, py);
                    ctx.rotate(ts * 0.008 + i);
                    ctx.fillRect(-p.size * 1.1, -p.size * 0.55, p.size * 2.2, p.size * 1.1);
                } else if (p.shape === "diamond" || p.shape === "spark") {
                    ctx.translate(px, py);
                    ctx.rotate(Math.PI / 4);
                    ctx.fillRect(-p.size * 0.65, -p.size * 0.65, p.size * 1.3, p.size * 1.3);
                } else {
                    ctx.beginPath();
                    ctx.arc(px, py, p.size * 0.6, 0, Math.PI * 2);
                    ctx.fill();
                }
                ctx.restore();
            }

            rafRef.current = window.requestAnimationFrame(loop);
        };

        rafRef.current = window.requestAnimationFrame(loop);
        return () => {
            window.cancelAnimationFrame(rafRef.current);
            ro?.disconnect();
        };
    }, [disabled]);

    if (disabled) return null;

    return (
        <canvas
            ref={canvasRef}
            className="pointer-events-none absolute inset-0 z-30 h-full w-full rounded-[1.8rem]"
            aria-hidden="true"
        />
    );
});

LasVegasFxCanvas.displayName = "LasVegasFxCanvas";
export default LasVegasFxCanvas;
