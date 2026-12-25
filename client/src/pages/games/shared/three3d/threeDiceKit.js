import { Group, Mesh, MeshPhysicalMaterial } from "three";
import { RoundedBoxGeometry } from "three/examples/jsm/geometries/RoundedBoxGeometry.js";
import { createDiceFaceTexture } from "./threeMaterialsKit.js";

// BoxGeometry 면 순서: [+X, -X, +Y, -Y, +Z, -Z]
const FACE_VALUES = [3, 4, 1, 6, 2, 5];

export const DICE_TARGET_EULER = {
  1: { x: 0, z: 0 },
  6: { x: Math.PI, z: 0 },
  2: { x: -Math.PI / 2, z: 0 },
  5: { x: Math.PI / 2, z: 0 },
  3: { x: 0, z: Math.PI / 2 },
  4: { x: 0, z: -Math.PI / 2 },
};

const buildDiceMaterials = ({
  bodyColor = "#ffffff",
  borderColor = "#cbd5e1",
  pipColor = "#0f172a",
  redPipColor = "#e11d48",
  highlightOne = true,
  emissive = "#000000",
  emissiveIntensity = 0,
} = {}) =>
  FACE_VALUES.map(
    (v) =>
      new MeshPhysicalMaterial({
        map: createDiceFaceTexture({
          value: v,
          bodyColor,
          borderColor,
          pipColor,
          redPipColor,
          highlightOne,
        }),
        roughness: 0.16,
        metalness: 0.06,
        clearcoat: 0.85,
        clearcoatRoughness: 0.12,
        emissive,
        emissiveIntensity,
      }),
  );

/**
 * 공용 결정론적 3D 주사위 풀 (AAA RoundedBoxGeometry + Clearcoat + 2x HiDPI 텍스처).
 */
export const createThreeDiceKit = ({ maxDice = 8, dieSize = 0.64 } = {}) => {
  const root = new Group();
  const dieGeo = new RoundedBoxGeometry(dieSize, dieSize, dieSize, 4, dieSize * 0.15);
  const pool = [];

  for (let i = 0; i < maxDice; i += 1) {
    const materials = buildDiceMaterials();
    const mesh = new Mesh(dieGeo, materials);
    mesh.castShadow = true;
    mesh.receiveShadow = true;
    mesh.visible = false;
    root.add(mesh);
    pool.push({
      mesh,
      materials,
      styleKey: "default",
      anim: null,
    });
  }

  let lastRollKey = "";

  /**
   * targets: [{ value, x, y, z, yaw, bodyColor, borderColor, pipColor, highlightOne, emissive, emissiveIntensity, userData }]
   */
  const syncDice = (targets = [], { rollKey = "", startFrom = { x: 0, y: 3.4, z: 3.6 }, instant = false } = {}) => {
    const list = Array.isArray(targets) ? targets.slice(0, maxDice) : [];
    const effectiveKey = rollKey || list.map((d) => `${d.value}:${d.bodyColor || "w"}`).join("|");
    const isFresh = effectiveKey !== lastRollKey && list.length > 0;
    lastRollKey = effectiveKey;

    pool.forEach((slot, idx) => {
      if (idx >= list.length) {
        slot.mesh.visible = false;
        slot.anim = null;
        return;
      }

      const item = list[idx];
      const val = Math.max(1, Math.min(6, Number(item.value) || 1));
      const euler = DICE_TARGET_EULER[val] || DICE_TARGET_EULER[1];
      const styleKey = `${item.bodyColor || "#ffffff"}:${item.borderColor || "#cbd5e1"}:${item.pipColor || "#0f172a"}:${item.highlightOne !== false}`;

      if (slot.styleKey !== styleKey) {
        slot.materials.forEach((m) => m.dispose());
        slot.materials = buildDiceMaterials({
          bodyColor: item.bodyColor || "#ffffff",
          borderColor: item.borderColor || "#cbd5e1",
          pipColor: item.pipColor || "#0f172a",
          highlightOne: item.highlightOne !== false,
        });
        slot.mesh.material = slot.materials;
        slot.styleKey = styleKey;
      }

      slot.materials.forEach((m) => {
        m.emissive.set(item.emissive || "#000000");
        m.emissiveIntensity = Number(item.emissiveIntensity || 0);
      });

      slot.mesh.userData = item.userData || {};
      slot.mesh.visible = true;

      const endX = Number(item.x || 0);
      const endY = Number(item.y ?? dieSize / 2);
      const endZ = Number(item.z || 0);
      const yaw = Number(item.yaw || 0);

      if (isFresh && !instant) {
        slot.anim = {
          elapsed: 0,
          duration: 0.44 + (idx % 4) * 0.055,
          startX: startFrom.x + (idx - list.length / 2) * 0.45,
          startY: startFrom.y + (idx % 2) * 0.4,
          startZ: startFrom.z,
          endX,
          endY,
          endZ,
          startRotX: euler.x - Math.PI * 4,
          startRotY: yaw - Math.PI * 2,
          startRotZ: euler.z + Math.PI * 2 * (idx % 2 === 0 ? 1 : -1),
          endRotX: euler.x,
          endRotY: yaw,
          endRotZ: euler.z,
        };
      } else if (!slot.anim) {
        slot.mesh.position.set(endX, endY, endZ);
        slot.mesh.rotation.set(euler.x, yaw, euler.z);
      }
    });
  };

  const update = (dt) => {
    pool.forEach((slot) => {
      if (!slot.mesh.visible || !slot.anim) return;
      const a = slot.anim;
      a.elapsed += dt;
      const p = Math.min(1, a.elapsed / a.duration);
      const easeOut = 1 - Math.pow(1 - p, 3);

      let bounceY = 0;
      if (p < 0.62) {
        const t = p / 0.62;
        bounceY = (1 - t * t) * Math.max(0.5, a.startY - a.endY);
      } else if (p < 0.85) {
        const t = (p - 0.62) / 0.23;
        bounceY = Math.sin(t * Math.PI) * 0.46;
      } else {
        const t = (p - 0.85) / 0.15;
        bounceY = Math.sin(t * Math.PI) * 0.14;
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
    });
  };

  const dispose = () => {
    dieGeo.dispose();
    pool.forEach((slot) => slot.materials.forEach((m) => m.dispose()));
  };

  return { root, pool, syncDice, update, dispose };
};
