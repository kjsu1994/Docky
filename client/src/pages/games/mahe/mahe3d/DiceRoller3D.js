import {
  CanvasTexture,
  Group,
  Mesh,
  MeshPhysicalMaterial,
  SRGBColorSpace,
} from "three";
import { RoundedBoxGeometry } from "three/examples/jsm/geometries/RoundedBoxGeometry.js";

// BoxGeometry 면 순서: [+X, -X, +Y, -Y, +Z, -Z]
// 표준 주사위(마주보는 면 합 = 7): +X=3, -X=4, +Y=1, -Y=6, +Z=2, -Z=5
const FACE_VALUES = [3, 4, 1, 6, 2, 5];

const TARGET_EULER_BY_VALUE = {
  1: { x: 0, z: 0 },
  6: { x: Math.PI, z: 0 },
  2: { x: -Math.PI / 2, z: 0 },
  5: { x: Math.PI / 2, z: 0 },
  3: { x: 0, z: Math.PI / 2 },
  4: { x: 0, z: -Math.PI / 2 },
};

const PIP_LAYOUTS = {
  1: [[0.5, 0.5]],
  2: [[0.28, 0.28], [0.72, 0.72]],
  3: [[0.28, 0.28], [0.5, 0.5], [0.72, 0.72]],
  4: [[0.28, 0.28], [0.72, 0.28], [0.28, 0.72], [0.72, 0.72]],
  5: [[0.28, 0.28], [0.72, 0.28], [0.5, 0.5], [0.28, 0.72], [0.72, 0.72]],
  6: [[0.28, 0.24], [0.72, 0.24], [0.28, 0.5], [0.72, 0.5], [0.28, 0.76], [0.72, 0.76]],
};

const createDiceFaceTexture = (value) => {
  const size = 160;
  const canvas = document.createElement("canvas");
  canvas.width = 320;
  canvas.height = 320;
  const ctx = canvas.getContext("2d");
  ctx.scale(2, 2);

  // 아이보리 본체 + 부드러운 둥근 베벨 테두리
  ctx.fillStyle = "#e2e8f0";
  ctx.fillRect(0, 0, size, size);

  const pad = 10;
  const r = 24;
  ctx.beginPath();
  ctx.moveTo(pad + r, pad);
  ctx.lineTo(size - pad - r, pad);
  ctx.quadraticCurveTo(size - pad, pad, size - pad, pad + r);
  ctx.lineTo(size - pad, size - pad - r);
  ctx.quadraticCurveTo(size - pad, size - pad, size - pad - r, size - pad);
  ctx.lineTo(pad + r, size - pad);
  ctx.quadraticCurveTo(pad, size - pad, pad, size - pad - r);
  ctx.lineTo(pad, pad + r);
  ctx.quadraticCurveTo(pad, pad, pad + r, pad);
  ctx.closePath();

  const grad = ctx.createLinearGradient(0, 0, size, size);
  grad.addColorStop(0, "#ffffff");
  grad.addColorStop(1, "#f8fafc");
  ctx.fillStyle = grad;
  ctx.fill();
  ctx.strokeStyle = "#cbd5e1";
  ctx.lineWidth = 4;
  ctx.stroke();

  // 눈금 피프 (1과 4는 클래식 루비 레드, 나머지는 딥 네이비)
  const pips = PIP_LAYOUTS[value] || PIP_LAYOUTS[1];
  const isRed = value === 1 || value === 4;
  const pipRadius = value === 1 ? 18 : 13;

  pips.forEach(([px, py]) => {
    const cx = px * size;
    const cy = py * size;
    ctx.beginPath();
    ctx.arc(cx, cy + 2, pipRadius, 0, Math.PI * 2);
    ctx.fillStyle = "rgba(15,23,42,0.16)";
    ctx.fill();

    ctx.beginPath();
    ctx.arc(cx, cy, pipRadius, 0, Math.PI * 2);
    ctx.fillStyle = isRed ? "#e11d48" : "#0f172a";
    ctx.fill();
  });

  const tex = new CanvasTexture(canvas);
  tex.colorSpace = SRGBColorSpace;
  tex.anisotropy = 8;
  tex.needsUpdate = true;
  return tex;
};

/**
 * 결정론적 3D 물리 주사위 롤러 (AAA RoundedBoxGeometry + Clearcoat + 2x HiDPI 텍스처).
 */
export const createDiceRoller3D = () => {
  const root = new Group();
  const faceTextures = FACE_VALUES.map((v) => createDiceFaceTexture(v));
  const dieGeo = new RoundedBoxGeometry(0.7, 0.7, 0.7, 4, 0.11);
  const dicePool = [];

  for (let i = 0; i < 3; i += 1) {
    const materials = faceTextures.map(
      (tex) =>
        new MeshPhysicalMaterial({
          map: tex,
          roughness: 0.16,
          metalness: 0.06,
          clearcoat: 0.85,
          clearcoatRoughness: 0.12,
          emissive: "#000000",
          emissiveIntensity: 0,
        }),
    );
    const mesh = new Mesh(dieGeo, materials);
    mesh.castShadow = true;
    mesh.receiveShadow = true;
    mesh.visible = false;
    root.add(mesh);
    dicePool.push({
      mesh,
      materials,
      anim: null,
      settledX: 0,
      settledZ: 0.92,
      settledYaw: 0,
    });
  }

  let prevSig = "";
  let bustShakeUntil = 0;

  const syncDice = (dice = [], { isBust = false, instant = false } = {}) => {
    const clean = (Array.isArray(dice) ? dice : [])
      .map((n) => Math.max(1, Math.min(6, Number(n) || 1)))
      .slice(0, 3);
    const sig = clean.join(",");
    const prevCount = prevSig ? prevSig.split(",").length : 0;
    const isFreshRoll = sig !== prevSig;
    prevSig = sig;

    const count = clean.length;
    const baseY = 0.56 + 0.34; // 중앙 잔디 언덕 상면 + 주사위 반높이

    dicePool.forEach((slot, idx) => {
      if (idx >= count) {
        slot.mesh.visible = false;
        slot.anim = null;
        return;
      }

      const val = clean[idx];
      const target = TARGET_EULER_BY_VALUE[val] || TARGET_EULER_BY_VALUE[1];
      const offsetX = count === 1 ? 0 : (idx - (count - 1) / 2) * 0.92;
      const offsetZ = 1.05 + (idx % 2 === 0 ? -0.08 : 0.14);
      const yaw = (idx - 1) * 0.18;

      slot.settledX = offsetX;
      slot.settledZ = offsetZ;
      slot.settledYaw = yaw;
      slot.mesh.visible = true;

      // 버스트 시 붉은 발광 강조
      slot.materials.forEach((m) => {
        m.emissive.set(isBust ? "#e11d48" : "#000000");
        m.emissiveIntensity = isBust ? 0.32 : 0;
      });

      const shouldAnimate = isFreshRoll && !instant && (idx >= prevCount || count <= prevCount);
      if (shouldAnimate) {
        slot.anim = {
          elapsed: 0,
          duration: 0.48 + idx * 0.06,
          startX: offsetX * 1.4,
          startY: 2.85,
          startZ: 3.4,
          endX: offsetX,
          endY: baseY,
          endZ: offsetZ,
          startRotX: target.x - Math.PI * 4,
          startRotY: yaw - Math.PI * 2,
          startRotZ: target.z + Math.PI * 2 * (idx % 2 === 0 ? 1 : -1),
          endRotX: target.x,
          endRotY: yaw,
          endRotZ: target.z,
        };
      } else if (!slot.anim) {
        slot.mesh.position.set(offsetX, baseY, offsetZ);
        slot.mesh.rotation.set(target.x, yaw, target.z);
        slot.mesh.scale.set(1, 1, 1);
      }
    });

    if (isBust && isFreshRoll) {
      bustShakeUntil = performance.now() + 520;
    }
  };

  const update = (dt) => {
    let anyActive = false;
    const now = performance.now();
    const shaking = now < bustShakeUntil;

    dicePool.forEach((slot) => {
      if (!slot.mesh.visible) return;
      if (slot.anim) {
        anyActive = true;
        const a = slot.anim;
        a.elapsed += dt;
        const p = Math.min(1, a.elapsed / a.duration);
        const easeOut = 1 - Math.pow(1 - p, 3);

        // 2단 탄성 바운스 높이 곡선
        let bounceY = 0;
        if (p < 0.62) {
          const t = p / 0.62;
          bounceY = (1 - t * t) * (a.startY - a.endY);
        } else if (p < 0.84) {
          const t = (p - 0.62) / 0.22;
          bounceY = Math.sin(t * Math.PI) * 0.55;
        } else {
          const t = (p - 0.84) / 0.16;
          bounceY = Math.sin(t * Math.PI) * 0.16;
        }

        slot.mesh.position.set(
          a.startX + (a.endX - a.startX) * easeOut,
          a.endY + bounceY,
          a.startZ + (a.endZ - a.startZ) * easeOut,
        );
        slot.mesh.rotation.set(
          a.startRotX + (a.endRotX - a.startRotX) * easeOut,
          a.startRotY + (a.endRotY - a.startRotY) * easeOut,
          a.startRotZ + (a.endRotZ - a.startRotZ) * easeOut,
        );

        if (p >= 1) {
          slot.mesh.position.set(a.endX, a.endY, a.endZ);
          slot.mesh.rotation.set(a.endRotX, a.endRotY, a.endRotZ);
          slot.anim = null;
        }
      } else if (shaking) {
        anyActive = true;
        slot.mesh.position.x = slot.settledX + Math.sin(now * 0.06) * 0.08;
      } else {
        slot.mesh.position.x = slot.settledX;
      }
    });

    return anyActive;
  };

  const dispose = () => {
    dieGeo.dispose();
    faceTextures.forEach((t) => t.dispose());
    dicePool.forEach((slot) => slot.materials.forEach((m) => m.dispose()));
  };

  return { root, syncDice, update, dispose };
};
