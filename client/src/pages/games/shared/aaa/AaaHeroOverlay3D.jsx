import { useEffect, useRef } from "react";
import { Group } from "three";
import { supportsWebGL } from "../three3d/createThreeStageRuntime.js";
import { createHeroOverlayRuntime } from "../three3d/aaaStudioEnv.js";
import {
  createPbrBrassCoin,
  createPbrCasinoChip,
  createPbrRoyalCrown,
} from "../three3d/aaaSculptedAssets.js";
import { createThreeVfxKit } from "../three3d/threeVfxKit.js";

const POKER_CHIP_STYLES = [
  { color: "#e11d48", stripeColor: "#fef08a", label: "♥" },
  { color: "#0f766e", stripeColor: "#fde68a", label: "♣" },
  { color: "#1d4ed8", stripeColor: "#f8fafc", label: "♠" },
  { color: "#d97706", stripeColor: "#fffbeb", label: "♦" },
  { color: "#7c3aed", stripeColor: "#fef08a", label: "★" },
];

/**
 * 2.5D 스튜디오 일러스트 무대 위에 실사 PBR 3D 히어로 애셋(황동 주화·세라믹 칩·왕관)만
 * 투명 배경(alpha: true)으로 합성하는 AAA 공용 히어로 3D 오버레이.
 * - WebGL 미지원 또는 reducedMotion 시 조용히 null 반환해 2.5D 무대를 100% 유지한다.
 */
export const AaaHeroOverlay3D = ({
  mode = "brass-coins", // "brass-coins" | "poker-chips" | "royal-crown"
  count = 0,
  pulseKey = "",
  accentColor = "#fbbf24",
  reducedMotion = false,
  className = "h-28 w-28 sm:h-36 sm:w-36",
  ariaLabel = "3D 히어로 애셋",
}) => {
  const canvasRef = useRef(null);
  const stateRef = useRef({ count, pulseKey, accentColor });
  stateRef.current = { count, pulseKey, accentColor };
  const rebuildRef = useRef(null);

  const enabled = !reducedMotion && supportsWebGL();

  useEffect(() => {
    if (!enabled) return undefined;
    const canvas = canvasRef.current;
    if (!canvas) return undefined;

    const heroGroup = new Group();
    const vfx = createThreeVfxKit();
    let lastSig = "";
    let lastPulse = "";
    let burstScale = 0;

    const camCfg =
      mode === "royal-crown"
        ? { fov: 30, cameraPos: [0, 1.5, 3.8], lookAt: [0, 0.35, 0] }
        : mode === "poker-chips"
          ? { fov: 32, cameraPos: [0, 2.5, 4.4], lookAt: [0, 0.35, 0] }
          : { fov: 32, cameraPos: [0, 2.4, 4.2], lookAt: [0, 0.3, 0] };

    const runtime = createHeroOverlayRuntime(canvas, {
      ...camCfg,
      onUpdate: (dt, elapsed) => {
        if (mode === "royal-crown") {
          heroGroup.rotation.y = elapsed * 0.72;
          heroGroup.position.y = Math.sin(elapsed * 2.4) * 0.08;
        } else {
          heroGroup.rotation.y = Math.sin(elapsed * 0.55) * 0.28;
        }
        if (burstScale > 0) {
          burstScale = Math.max(0, burstScale - dt * 3.2);
          heroGroup.scale.setScalar(1 + Math.sin(burstScale * Math.PI) * 0.14);
        } else {
          heroGroup.scale.setScalar(1);
        }
        vfx.update(dt);
      },
    });

    runtime.scene.add(heroGroup, vfx.root);

    const clearHero = () => {
      while (heroGroup.children.length > 0) {
        const ch = heroGroup.children[0];
        heroGroup.remove(ch);
        ch.traverse?.((o) => {
          if (o.geometry) o.geometry.dispose();
          if (o.material) {
            const ms = Array.isArray(o.material) ? o.material : [o.material];
            ms.forEach((m) => m.dispose?.());
          }
        });
      }
    };

    const rebuild = () => {
      const curCount = Math.max(0, Number(stateRef.current.count || 0));
      const curPulse = String(stateRef.current.pulseKey || "");
      const sig = `${mode}:${curCount}`;

      if (sig !== lastSig) {
        const hadPrev = lastSig !== "";
        lastSig = sig;
        clearHero();

        if (mode === "royal-crown") {
          const crown = createPbrRoyalCrown({ scale: 1.05 });
          heroGroup.add(crown);
          if (curCount > 0) {
            const coins = Math.min(8, curCount);
            for (let i = 0; i < coins; i += 1) {
              const c = createPbrBrassCoin({ radius: 0.24, height: 0.065, symbol: "₩" });
              c.position.set(1.05, -0.15 + i * 0.072, 0.25);
              heroGroup.add(c);
            }
          }
        } else if (mode === "poker-chips") {
          const total = Math.min(21, Math.max(curCount > 0 ? 3 : 1, Math.ceil(curCount / 14)));
          for (let i = 0; i < total; i += 1) {
            const stack = i % 3;
            const lv = Math.floor(i / 3);
            const style = POKER_CHIP_STYLES[(lv + stack) % POKER_CHIP_STYLES.length];
            const chip = createPbrCasinoChip({ ...style, radius: 0.44, height: 0.115 });
            chip.position.set((stack - 1) * 0.92, -0.15 + lv * 0.122, stack === 1 ? -0.32 : 0.24);
            chip.rotation.y = (i * 0.5) % (Math.PI * 2);
            heroGroup.add(chip);
          }
        } else {
          // brass-coins (노 땡스 / 시티델 금화 팟)
          const total = Math.min(20, Math.max(curCount > 0 ? curCount : 0, 0));
          for (let i = 0; i < total; i += 1) {
            const stack = i % 4;
            const lv = Math.floor(i / 4);
            const a = (stack / 4) * Math.PI * 2 + 0.45;
            const coin = createPbrBrassCoin({ radius: 0.42, height: 0.105, symbol: "★" });
            coin.position.set(Math.cos(a) * 0.62, -0.18 + lv * 0.115, Math.sin(a) * 0.54);
            coin.rotation.y = i * 0.4;
            heroGroup.add(coin);
          }
        }

        if (hadPrev) {
          burstScale = 1;
          vfx.emitRing({ x: 0, y: 0.1, z: 0, color: stateRef.current.accentColor || "#fbbf24", maxScale: 2.4 });
          vfx.emitBurst({ x: 0, y: 0.45, z: 0, color: stateRef.current.accentColor || "#fde047", count: 10, speed: 1.6 });
        }
      }

      if (curPulse && curPulse !== lastPulse) {
        const hadPulse = lastPulse !== "";
        lastPulse = curPulse;
        if (hadPulse) {
          burstScale = 1;
          vfx.emitArcToken({
            from: { x: 0, y: 0.6, z: 2.2 },
            to: { x: 0, y: 0.35, z: 0 },
            color: stateRef.current.accentColor || "#fbbf24",
            duration: 0.38,
            arcHeight: 1.2,
          });
        }
      }
    };

    rebuildRef.current = rebuild;
    rebuild();

    return () => {
      rebuildRef.current = null;
      vfx.dispose();
      runtime.dispose();
    };
  }, [enabled, mode]);

  useEffect(() => {
    rebuildRef.current?.();
  }, [count, pulseKey, accentColor]);

  if (!enabled) return null;

  return (
    <div
      data-smoke={`aaa-hero-3d-${mode}`}
      className={`pointer-events-none relative shrink-0 overflow-visible ${className}`}
    >
      <canvas ref={canvasRef} aria-label={ariaLabel} className="block h-full w-full" />
    </div>
  );
};

export default AaaHeroOverlay3D;
