import {
  CanvasTexture,
  ConeGeometry,
  CylinderGeometry,
  Group,
  LatheGeometry,
  Mesh,
  MeshPhysicalMaterial,
  MeshStandardMaterial,
  OctahedronGeometry,
  SphereGeometry,
  SRGBColorSpace,
  TorusGeometry,
  Vector2,
} from "three";
import { RoundedBoxGeometry } from "three/examples/jsm/geometries/RoundedBoxGeometry.js";
import { createDiceFaceTexture } from "./threeMaterialsKit.js";

const cacheTex = new Map();

const buildCoinFaceTexture = (symbol = "★") => {
  const key = `aaa-coin:${symbol}`;
  if (cacheTex.has(key)) return cacheTex.get(key);
  const c = document.createElement("canvas");
  c.width = 256;
  c.height = 256;
  const ctx = c.getContext("2d");
  if (ctx) {
    const grad = ctx.createRadialGradient(110, 96, 16, 128, 128, 128);
    grad.addColorStop(0, "#fef9c3");
    grad.addColorStop(0.55, "#f59e0b");
    grad.addColorStop(1, "#92400e");
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, 256, 256);

    // 톱니 음각 링 + 내부 월계수 장식
    ctx.strokeStyle = "#fffbeb";
    ctx.lineWidth = 8;
    ctx.beginPath();
    ctx.arc(128, 128, 108, 0, Math.PI * 2);
    ctx.stroke();

    ctx.strokeStyle = "#78350f";
    ctx.lineWidth = 4;
    ctx.setLineDash([7, 7]);
    ctx.beginPath();
    ctx.arc(128, 128, 92, 0, Math.PI * 2);
    ctx.stroke();
    ctx.setLineDash([]);

    ctx.fillStyle = "#fffbeb";
    ctx.textAlign = "center";
    ctx.textBaseline = "middle";
    ctx.font = "900 94px serif";
    ctx.shadowColor = "rgba(120,53,15,0.65)";
    ctx.shadowBlur = 8;
    ctx.fillText(symbol, 128, 134);
  }
  const tex = new CanvasTexture(c);
  tex.colorSpace = SRGBColorSpace;
  tex.userData = { sharedCache: true };
  tex.needsUpdate = true;
  cacheTex.set(key, tex);
  return tex;
};

const buildCasinoChipTopTexture = (baseColor = "#dc2626", stripeColor = "#fef08a", label = "D") => {
  const key = `aaa-chip:${baseColor}:${stripeColor}:${label}`;
  if (cacheTex.has(key)) return cacheTex.get(key);
  const c = document.createElement("canvas");
  c.width = 256;
  c.height = 256;
  const ctx = c.getContext("2d");
  if (ctx) {
    ctx.fillStyle = baseColor;
    ctx.fillRect(0, 0, 256, 256);

    // 6개 외곽 인레이 스트라이프
    for (let i = 0; i < 6; i += 1) {
      const a = (i / 6) * Math.PI * 2;
      ctx.save();
      ctx.translate(128, 128);
      ctx.rotate(a);
      ctx.fillStyle = stripeColor;
      ctx.fillRect(-16, -124, 32, 34);
      ctx.restore();
    }

    // 점선 링
    ctx.strokeStyle = "rgba(255,255,255,0.85)";
    ctx.lineWidth = 5;
    ctx.setLineDash([12, 10]);
    ctx.beginPath();
    ctx.arc(128, 128, 86, 0, Math.PI * 2);
    ctx.stroke();
    ctx.setLineDash([]);

    // 중앙 세라믹 메달리온
    ctx.beginPath();
    ctx.arc(128, 128, 62, 0, Math.PI * 2);
    ctx.fillStyle = "#fffbeb";
    ctx.fill();
    ctx.lineWidth = 5;
    ctx.strokeStyle = stripeColor;
    ctx.stroke();

    ctx.fillStyle = "#0f172a";
    ctx.textAlign = "center";
    ctx.textBaseline = "middle";
    ctx.font = "900 54px serif";
    ctx.fillText(label, 128, 132);
  }
  const tex = new CanvasTexture(c);
  tex.colorSpace = SRGBColorSpace;
  tex.userData = { sharedCache: true };
  tex.needsUpdate = true;
  cacheTex.set(key, tex);
  return tex;
};

/**
 * AAA 실사 PBR 황동/금화 주화 (Lathe 베벨 림 + RoomEnvironment 금속 반사).
 */
export const createPbrBrassCoin = ({ radius = 0.42, height = 0.1, symbol = "♛" } = {}) => {
  const g = new Group();
  const faceTex = buildCoinFaceTexture(symbol);
  const rimMat = new MeshStandardMaterial({
    color: "#f59e0b",
    metalness: 0.94,
    roughness: 0.16,
    envMapIntensity: 1.5,
  });
  const faceMat = new MeshStandardMaterial({
    map: faceTex,
    metalness: 0.86,
    roughness: 0.2,
    envMapIntensity: 1.4,
  });
  const disc = new Mesh(new CylinderGeometry(radius, radius, height, 32), [rimMat, faceMat, faceMat]);
  disc.castShadow = true;
  disc.receiveShadow = true;

  // 돌출 베벨 테두리 링
  const bevel = new Mesh(new TorusGeometry(radius * 0.96, height * 0.34, 10, 32), rimMat);
  bevel.rotation.x = Math.PI / 2;
  bevel.position.y = height * 0.35;

  g.add(disc, bevel);
  return g;
};

/**
 * AAA 실사 세라믹 카지노 칩 (인레이 스트라이프 + 클리어코트 광택).
 */
export const createPbrCasinoChip = ({
  color = "#e11d48",
  stripeColor = "#fef08a",
  label = "♣",
  radius = 0.44,
  height = 0.11,
} = {}) => {
  const topTex = buildCasinoChipTopTexture(color, stripeColor, label);
  const sideMat = new MeshPhysicalMaterial({
    color,
    roughness: 0.22,
    metalness: 0.12,
    clearcoat: 0.85,
    clearcoatRoughness: 0.14,
  });
  const topMat = new MeshPhysicalMaterial({
    map: topTex,
    roughness: 0.2,
    metalness: 0.1,
    clearcoat: 0.9,
    clearcoatRoughness: 0.12,
  });
  const mesh = new Mesh(new CylinderGeometry(radius, radius, height, 32), [sideMat, topMat, topMat]);
  mesh.castShadow = true;
  mesh.receiveShadow = true;
  return mesh;
};

/**
 * AAA 보석 박힌 중세 황금 왕관 (Lathe 본체 + 8개 첨탑 + 루비/사파이어 보석 + 벨벳 쿠션).
 */
export const createPbrRoyalCrown = ({ scale = 1 } = {}) => {
  const g = new Group();
  const goldMat = new MeshStandardMaterial({
    color: "#fbbf24",
    emissive: "#92400e",
    emissiveIntensity: 0.14,
    metalness: 0.95,
    roughness: 0.15,
    envMapIntensity: 1.65,
  });
  const velvetMat = new MeshStandardMaterial({ color: "#7f1d1d", roughness: 0.88, metalness: 0.05 });
  const rubyMat = new MeshPhysicalMaterial({
    color: "#e11d48",
    emissive: "#be123c",
    emissiveIntensity: 0.45,
    roughness: 0.08,
    metalness: 0.1,
    clearcoat: 1,
  });
  const sapphireMat = new MeshPhysicalMaterial({
    color: "#2563eb",
    emissive: "#1d4ed8",
    emissiveIntensity: 0.45,
    roughness: 0.08,
    metalness: 0.1,
    clearcoat: 1,
  });

  // LatheGeometry로 곡면 밴드 조형
  const pts = [
    new Vector2(0.58, 0),
    new Vector2(0.64, 0.08),
    new Vector2(0.62, 0.26),
    new Vector2(0.72, 0.5),
    new Vector2(0.66, 0.54),
    new Vector2(0.56, 0.12),
  ];
  const band = new Mesh(new LatheGeometry(pts, 32), goldMat);
  band.castShadow = true;
  g.add(band);

  // 내부 붉은 왕실 벨벳 돔
  const cushion = new Mesh(new SphereGeometry(0.56, 20, 14, 0, Math.PI * 2, 0, Math.PI * 0.55), velvetMat);
  cushion.position.y = 0.22;
  g.add(cushion);

  // 상단 8개 황금 첨탑 + 진주 끝장식 + 루비/사파이어 교차 보석
  const spireGeo = new ConeGeometry(0.11, 0.34, 6);
  const pearlGeo = new SphereGeometry(0.065, 12, 10);
  const gemGeo = new OctahedronGeometry(0.085, 0);

  for (let i = 0; i < 8; i += 1) {
    const a = (i / 8) * Math.PI * 2;
    const sx = Math.cos(a) * 0.66;
    const sz = Math.sin(a) * 0.66;

    const spire = new Mesh(spireGeo, goldMat);
    spire.position.set(sx, 0.66, sz);
    spire.rotation.z = -Math.cos(a) * 0.16;
    spire.rotation.x = Math.sin(a) * 0.16;

    const pearl = new Mesh(pearlGeo, goldMat);
    pearl.position.set(sx * 1.04, 0.85, sz * 1.04);

    const gem = new Mesh(gemGeo, i % 2 === 0 ? rubyMat : sapphireMat);
    gem.position.set(Math.cos(a) * 0.64, 0.28, Math.sin(a) * 0.64);
    gem.rotation.y = -a;

    g.add(spire, pearl, gem);
  }

  g.scale.setScalar(scale);
  return g;
};

const FACE_VALUES = [3, 4, 1, 6, 2, 5];

/**
 * AAA 둥근 모서리 PBR 주사위 (RoundedBoxGeometry + 클리어코트).
 */
export const createPbrRoundedDieMesh = ({
  size = 0.72,
  bodyColor = "#fffbeb",
  borderColor = "#d6d3d1",
  pipColor = "#0f172a",
  redPipColor = "#dc2626",
} = {}) => {
  const geo = new RoundedBoxGeometry(size, size, size, 4, size * 0.16);
  const mats = FACE_VALUES.map(
    (v) =>
      new MeshPhysicalMaterial({
        map: createDiceFaceTexture({ value: v, bodyColor, borderColor, pipColor, redPipColor }),
        roughness: 0.16,
        metalness: 0.06,
        clearcoat: 0.85,
        clearcoatRoughness: 0.12,
      }),
  );
  const mesh = new Mesh(geo, mats);
  mesh.castShadow = true;
  mesh.receiveShadow = true;
  return mesh;
};
