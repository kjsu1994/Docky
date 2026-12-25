import {
  CanvasTexture,
  CircleGeometry,
  Color,
  ConeGeometry,
  CylinderGeometry,
  DodecahedronGeometry,
  Group,
  LatheGeometry,
  Mesh,
  MeshStandardMaterial,
  PlaneGeometry,
  RingGeometry,
  SphereGeometry,
  SRGBColorSpace,
  TorusGeometry,
  Vector2,
} from "three";
import { createOceanMaterial, updateOceanMood } from "./oceanShader.js";

export const MAHE_3D_TRACK_RADIUS = 5.15;
export const MAHE_3D_TILE_TOP_Y = 0.42;
export const MAHE_3D_BEACH_Y = 0.34;
export const MAHE_3D_BEACH_CENTER = { x: 0, z: 2.75 };
export const MAHE_3D_SHRINE_CENTER = { x: 0, z: -0.55 };

/**
 * 마헤 트랙 칸 번호(0=출발 해변, 1~20=원형 디딤돌)를 3D 월드 좌표로 변환.
 * - 12시(-Z)를 결승 아치 전용 공간으로 두고 1~20을 시계 방향으로 균등 배치한다.
 */
export const getMahe3DTrackCoords = (position, trackSize = 21) => {
  const safeTrack = Math.max(2, Number(trackSize) || 21);
  const pos = Number(position) || 0;
  if (pos <= 0) {
    return {
      x: MAHE_3D_BEACH_CENTER.x,
      y: MAHE_3D_BEACH_Y,
      z: MAHE_3D_BEACH_CENTER.z,
      facingY: Math.PI,
      angleRad: Math.PI / 2,
    };
  }
  const ringCount = safeTrack - 1;
  const index = (pos - 1) % ringCount;
  // angle = 0 -> 12시(-Z), 시계 방향으로 증가 (+X -> +Z -> -X -> -Z)
  const cwAngle = ((index + 0.5) / ringCount) * Math.PI * 2;
  const x = Math.sin(cwAngle) * MAHE_3D_TRACK_RADIUS;
  const z = -Math.cos(cwAngle) * MAHE_3D_TRACK_RADIUS;
  // 시계 방향 진행 탄젠트: dx = cos(cwAngle), dz = sin(cwAngle)
  // 거북이 모델 기본 정면이 +Z일 때 atan2(dx, dz)
  const facingY = Math.atan2(Math.cos(cwAngle), Math.sin(cwAngle));
  return {
    x,
    y: MAHE_3D_TILE_TOP_Y,
    z,
    facingY,
    angleRad: cwAngle,
  };
};

export const getMahe3DBeachSlot = (slotIdx, totalCount) => {
  const count = Math.max(1, Number(totalCount) || 1);
  const spread = Math.min(2.6, Math.max(0.95, count * 0.58));
  const t = count === 1 ? 0 : (slotIdx / (count - 1)) * 2 - 1;
  const x = t * (spread * 0.55);
  const z = MAHE_3D_BEACH_CENTER.z + Math.abs(t) * 0.28 + (slotIdx % 2 === 1 && count > 4 ? 0.52 : 0);
  return {
    x,
    y: MAHE_3D_BEACH_Y,
    z,
    facingY: Math.PI - t * 0.35,
  };
};

const createSandTexture = () => {
  const canvas = document.createElement("canvas");
  canvas.width = 512;
  canvas.height = 512;
  const ctx = canvas.getContext("2d");
  const grad = ctx.createRadialGradient(256, 256, 30, 256, 256, 256);
  grad.addColorStop(0, "#e5c285");
  grad.addColorStop(0.7, "#d6ab67");
  grad.addColorStop(1, "#bc8c47");
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, 512, 512);
  // 모래 결 리플 + 미세 입자
  ctx.strokeStyle = "rgba(120, 74, 24, 0.14)";
  ctx.lineWidth = 3;
  for (let r = 46; r < 252; r += 26) {
    ctx.beginPath();
    ctx.arc(256, 256, r, 0, Math.PI * 2);
    ctx.stroke();
  }
  let seed = 4242;
  const rand = () => { seed = (seed * 16807) % 2147483647; return (seed - 1) / 2147483646; };
  for (let i = 0; i < 2400; i += 1) {
    ctx.fillStyle = i % 2 === 0 ? "rgba(120,74,24,0.14)" : "rgba(255,248,220,0.18)";
    ctx.fillRect(rand() * 512, rand() * 512, 2, 2);
  }
  const tex = new CanvasTexture(canvas);
  tex.colorSpace = SRGBColorSpace;
  tex.anisotropy = 8;
  tex.needsUpdate = true;
  return tex;
};

const createGrassTexture = () => {
  const canvas = document.createElement("canvas");
  canvas.width = 512;
  canvas.height = 512;
  const ctx = canvas.getContext("2d");
  const grad = ctx.createRadialGradient(256, 256, 24, 256, 256, 256);
  grad.addColorStop(0, "#22c55e");
  grad.addColorStop(0.65, "#16a34a");
  grad.addColorStop(1, "#15803d");
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, 512, 512);
  let seed = 9091;
  const rand = () => { seed = (seed * 16807) % 2147483647; return (seed - 1) / 2147483646; };
  for (let i = 0; i < 1800; i += 1) {
    ctx.fillStyle = i % 3 === 0 ? "rgba(187,247,208,0.22)" : "rgba(6,78,59,0.22)";
    ctx.fillRect(rand() * 512, rand() * 512, 3, 2);
  }
  const tex = new CanvasTexture(canvas);
  tex.colorSpace = SRGBColorSpace;
  tex.anisotropy = 8;
  tex.needsUpdate = true;
  return tex;
};

const createTileNumberTexture = (num, darkMode = false) => {
  const canvas = document.createElement("canvas");
  canvas.width = 320;
  canvas.height = 320;
  const ctx = canvas.getContext("2d");
  ctx.scale(2, 2);

  const grad = ctx.createRadialGradient(72, 62, 12, 80, 80, 80);
  if (darkMode) {
    grad.addColorStop(0, "#1e3a5f");
    grad.addColorStop(0.75, "#0f2942");
    grad.addColorStop(1, "#081c2e");
  } else {
    grad.addColorStop(0, "#fef7e6");
    grad.addColorStop(0.72, "#ead7b4");
    grad.addColorStop(1, "#c8a976");
  }
  ctx.fillStyle = grad;
  ctx.beginPath();
  ctx.arc(80, 80, 76, 0, Math.PI * 2);
  ctx.fill();

  ctx.strokeStyle = darkMode ? "rgba(56,189,248,0.75)" : "#8c6533";
  ctx.lineWidth = 8;
  ctx.beginPath();
  ctx.arc(80, 80, 68, 0, Math.PI * 2);
  ctx.stroke();

  ctx.fillStyle = darkMode ? "#f0f9ff" : "#1e293b";
  ctx.font = "900 72px 'Pretendard', system-ui, sans-serif";
  ctx.textAlign = "center";
  ctx.textBaseline = "middle";
  ctx.fillText(String(num), 80, 84);

  const tex = new CanvasTexture(canvas);
  tex.colorSpace = SRGBColorSpace;
  tex.anisotropy = 8;
  tex.needsUpdate = true;
  return tex;
};

const createPalmTree = (scale = 1, leanAngle = 0) => {
  const tree = new Group();

  const trunkMat = new MeshStandardMaterial({ color: "#92400e", roughness: 0.88, metalness: 0.04 });
  const leafMat = new MeshStandardMaterial({ color: "#15803d", roughness: 0.62, metalness: 0.05 });
  const leafHiMat = new MeshStandardMaterial({ color: "#22c55e", roughness: 0.56, metalness: 0.05 });
  const coconutMat = new MeshStandardMaterial({ color: "#5c2d0c", roughness: 0.78 });

  // 4단 곡선 기둥
  let yCursor = 0;
  let xCursor = 0;
  for (let i = 0; i < 4; i += 1) {
    const segH = 0.44 * scale;
    const rTop = (0.13 - i * 0.018) * scale;
    const rBot = (0.16 - i * 0.018) * scale;
    const seg = new Mesh(new CylinderGeometry(rTop, rBot, segH, 7), trunkMat);
    seg.position.set(xCursor, yCursor + segH * 0.5, 0);
    seg.rotation.z = -0.1 * (i + 1);
    seg.castShadow = true;
    tree.add(seg);
    yCursor += segH * 0.9;
    xCursor += Math.sin(0.1 * (i + 1)) * segH * 0.85;
  }

  const crown = new Group();
  crown.position.set(xCursor, yCursor + 0.06 * scale, 0);
  tree.add(crown);

  // 코코넛 3알
  for (let c = 0; c < 3; c += 1) {
    const a = (c / 3) * Math.PI * 2;
    const nut = new Mesh(new SphereGeometry(0.11 * scale, 10, 8), coconutMat);
    nut.position.set(Math.cos(a) * 0.14 * scale, -0.06 * scale, Math.sin(a) * 0.14 * scale);
    crown.add(nut);
  }

  // 야자 잎 6장
  for (let i = 0; i < 6; i += 1) {
    const a = (i / 6) * Math.PI * 2;
    const frondPivot = new Group();
    frondPivot.rotation.y = a;

    const leaf = new Mesh(new ConeGeometry(0.28 * scale, 1.35 * scale, 5), i % 2 === 0 ? leafHiMat : leafMat);
    leaf.scale.set(1.0, 1.0, 0.24);
    leaf.rotation.x = Math.PI * 0.58;
    leaf.position.set(0, 0.08 * scale, 0.62 * scale);
    leaf.castShadow = true;
    frondPivot.add(leaf);
    crown.add(frondPivot);
  }

  tree.rotation.y = leanAngle;
  tree.userData.crown = crown;
  return tree;
};

const createGoldenEggMesh = () => {
  const pts = [];
  for (let i = 0; i <= 18; i += 1) {
    const t = i / 18;
    const angle = t * Math.PI;
    // 아래는 통통하고 위는 부드럽게 좁아지는 달걀 곡선
    const radius = Math.sin(angle) * (0.48 - 0.1 * Math.cos(angle));
    const y = -Math.cos(angle) * 0.62;
    pts.push(new Vector2(Math.max(0.001, radius), y));
  }
  const geo = new LatheGeometry(pts, 24);
  const mat = new MeshStandardMaterial({
    color: "#fbbf24",
    emissive: "#d97706",
    emissiveIntensity: 0.28,
    metalness: 0.72,
    roughness: 0.22,
  });
  const mesh = new Mesh(geo, mat);
  mesh.castShadow = true;
  return mesh;
};

export const buildIslandDiorama = ({ trackSize = 21, mood = "day" } = {}) => {
  const root = new Group();
  const darkMode = mood === "night";
  const disposables = [];

  // 1. 에메랄드 바다 원판 (울트라와이드/회전 시에도 화면 끝까지 빈틈없이 채움)
  const oceanGeo = new CircleGeometry(48, 84);
  oceanGeo.rotateX(-Math.PI / 2);
  const oceanMat = createOceanMaterial(mood);
  const oceanMesh = new Mesh(oceanGeo, oceanMat);
  oceanMesh.position.y = 0;
  oceanMesh.receiveShadow = true;
  root.add(oceanMesh);
  disposables.push(oceanGeo, oceanMat);

  // 2. 열대 섬 본체 (고해상도 모래 결 해변 + 에메랄드 잔디 언덕)
  const sandTex = createSandTexture();
  const grassTex = createGrassTexture();
  disposables.push(sandTex, grassTex);

  const sandGeo = new CylinderGeometry(5.85, 6.45, 0.34, 64);
  const sandMat = new MeshStandardMaterial({
    map: sandTex,
    color: darkMode ? "#475569" : "#ffffff",
    roughness: 0.94,
    metalness: 0.0,
  });
  const sandMesh = new Mesh(sandGeo, sandMat);
  sandMesh.position.y = 0.17;
  sandMesh.receiveShadow = true;
  root.add(sandMesh);
  disposables.push(sandGeo, sandMat);

  const grassGeo = new CylinderGeometry(3.55, 4.1, 0.28, 48);
  const grassMat = new MeshStandardMaterial({
    map: grassTex,
    color: darkMode ? "#115e59" : "#ffffff",
    roughness: 0.88,
    metalness: 0.02,
  });
  const grassMesh = new Mesh(grassGeo, grassMat);
  grassMesh.position.set(0, 0.42, -0.55);
  grassMesh.receiveShadow = true;
  root.add(grassMesh);
  disposables.push(grassGeo, grassMat);

  // 출발 해변 패드 (6시 방향)
  const beachPadGeo = new CircleGeometry(1.75, 36);
  beachPadGeo.rotateX(-Math.PI / 2);
  const beachPadMat = new MeshStandardMaterial({
    color: darkMode ? "#1e3a5f" : "#c8954d",
    roughness: 0.92,
  });
  const beachPad = new Mesh(beachPadGeo, beachPadMat);
  beachPad.position.set(MAHE_3D_BEACH_CENTER.x, 0.345, MAHE_3D_BEACH_CENTER.z);
  beachPad.receiveShadow = true;
  beachPad.userData.trackPos = 0;
  root.add(beachPad);
  disposables.push(beachPadGeo, beachPadMat);

  // 3. 야자수 4그루 + 장식 바위
  const palmConfigs = [
    { x: -2.45, z: -2.15, s: 1.05, a: 0.6 },
    { x: 2.55, z: -1.95, s: 0.95, a: 2.4 },
    { x: -2.6, z: 0.85, s: 0.88, a: 4.1 },
    { x: 2.65, z: 0.95, s: 0.92, a: 5.2 },
  ];
  const palms = palmConfigs.map((cfg) => {
    const palm = createPalmTree(cfg.s, cfg.a);
    palm.position.set(cfg.x, 0.54, cfg.z);
    root.add(palm);
    return palm;
  });

  const rockMat = new MeshStandardMaterial({ color: darkMode ? "#475569" : "#94a3b8", roughness: 0.9 });
  const rockGeo = new DodecahedronGeometry(0.28, 0);
  disposables.push(rockMat, rockGeo);
  [
    [-2.05, 0.56, -2.55, 1.1],
    [2.15, 0.54, -2.4, 0.85],
    [-1.95, 0.42, 2.3, 0.75],
    [2.0, 0.42, 2.25, 0.9],
  ].forEach(([x, y, z, sc]) => {
    const rock = new Mesh(rockGeo, rockMat);
    rock.position.set(x, y, z);
    rock.scale.set(sc, sc * 0.65, sc);
    rock.castShadow = true;
    rock.receiveShadow = true;
    root.add(rock);
  });

  // 4. 20개 3D 원형 디딤돌 트랙
  const ringCount = Math.max(1, trackSize - 1);
  const tileBaseGeo = new CylinderGeometry(0.56, 0.64, 0.18, 20);
  const tileTopGeo = new CircleGeometry(0.51, 20);
  tileTopGeo.rotateX(-Math.PI / 2);
  const tileRingGeo = new RingGeometry(0.58, 0.72, 24);
  tileRingGeo.rotateX(-Math.PI / 2);
  const tileSideMat = new MeshStandardMaterial({
    color: darkMode ? "#1e293b" : "#cbd5e1",
    roughness: 0.75,
    metalness: 0.08,
  });
  disposables.push(tileBaseGeo, tileTopGeo, tileRingGeo, tileSideMat);

  const tiles = [];
  for (let pos = 1; pos <= ringCount; pos += 1) {
    const coord = getMahe3DTrackCoords(pos, trackSize);
    const tileGroup = new Group();
    tileGroup.position.set(coord.x, 0.33, coord.z);
    tileGroup.userData.trackPos = pos;

    const base = new Mesh(tileBaseGeo, tileSideMat);
    base.castShadow = true;
    base.receiveShadow = true;
    base.userData.trackPos = pos;
    tileGroup.add(base);

    const numTex = createTileNumberTexture(pos, darkMode);
    const topMat = new MeshStandardMaterial({
      map: numTex,
      roughness: 0.65,
      metalness: 0.05,
    });
    const topMesh = new Mesh(tileTopGeo, topMat);
    topMesh.position.y = 0.095;
    topMesh.receiveShadow = true;
    topMesh.userData.trackPos = pos;
    tileGroup.add(topMesh);

    const glowMat = new MeshStandardMaterial({
      color: "#fbbf24",
      emissive: "#f59e0b",
      emissiveIntensity: 0.9,
      transparent: true,
      opacity: 0,
      roughness: 0.3,
    });
    const glowRing = new Mesh(tileRingGeo, glowMat);
    glowRing.position.y = 0.098;
    tileGroup.add(glowRing);

    disposables.push(numTex, topMat, glowMat);
    root.add(tileGroup);
    tiles.push({ pos, group: tileGroup, baseY: 0.33, topMat, glowRing, glowMat });
  }

  // 5. 예상 이동 경로 발광 비즈 (최대 21개 풀 재사용)
  const pathGroup = new Group();
  const pathBeadGeo = new SphereGeometry(0.11, 10, 8);
  const pathBeadMat = new MeshStandardMaterial({
    color: "#fde047",
    emissive: "#f59e0b",
    emissiveIntensity: 1.0,
    roughness: 0.25,
  });
  disposables.push(pathBeadGeo, pathBeadMat);
  const pathBeads = [];
  for (let i = 0; i < 24; i += 1) {
    const bead = new Mesh(pathBeadGeo, pathBeadMat);
    bead.visible = false;
    pathGroup.add(bead);
    pathBeads.push(bead);
  }
  root.add(pathGroup);

  // 6. 12시 황금 결승 아치
  const archGroup = new Group();
  archGroup.position.set(0, 0.36, -MAHE_3D_TRACK_RADIUS - 0.15);
  const pillarGeo = new CylinderGeometry(0.15, 0.2, 1.55, 10);
  const pillarMat = new MeshStandardMaterial({ color: "#e2e8f0", roughness: 0.5, metalness: 0.1 });
  const archBeamGeo = new TorusGeometry(0.92, 0.13, 10, 24, Math.PI);
  const archBeamMat = new MeshStandardMaterial({
    color: "#fbbf24",
    emissive: "#d97706",
    emissiveIntensity: 0.25,
    metalness: 0.78,
    roughness: 0.22,
  });
  disposables.push(pillarGeo, pillarMat, archBeamGeo, archBeamMat);

  const leftPillar = new Mesh(pillarGeo, pillarMat);
  leftPillar.position.set(-0.92, 0.76, 0);
  leftPillar.castShadow = true;
  const rightPillar = new Mesh(pillarGeo, pillarMat);
  rightPillar.position.set(0.92, 0.76, 0);
  rightPillar.castShadow = true;
  const archBeam = new Mesh(archBeamGeo, archBeamMat);
  archBeam.position.set(0, 1.48, 0);
  archBeam.castShadow = true;

  archGroup.add(leftPillar, rightPillar, archBeam);
  root.add(archGroup);

  // 7. 중앙 황금 알 신전
  const shrineGroup = new Group();
  shrineGroup.position.set(MAHE_3D_SHRINE_CENTER.x, 0.56, MAHE_3D_SHRINE_CENTER.z);

  const altarBaseGeo = new CylinderGeometry(1.05, 1.25, 0.26, 12);
  const altarTopGeo = new CylinderGeometry(0.74, 0.88, 0.22, 12);
  const altarMat = new MeshStandardMaterial({ color: darkMode ? "#334155" : "#e2e8f0", roughness: 0.65 });
  const altarRingGeo = new RingGeometry(0.76, 0.94, 24);
  altarRingGeo.rotateX(-Math.PI / 2);
  const altarRingMat = new MeshStandardMaterial({
    color: "#fbbf24",
    emissive: "#f59e0b",
    emissiveIntensity: 0.5,
    roughness: 0.3,
  });
  disposables.push(altarBaseGeo, altarTopGeo, altarMat, altarRingGeo, altarRingMat);

  const altarBase = new Mesh(altarBaseGeo, altarMat);
  altarBase.position.y = 0.13;
  altarBase.receiveShadow = true;
  altarBase.castShadow = true;
  const altarTop = new Mesh(altarTopGeo, altarMat);
  altarTop.position.y = 0.35;
  altarTop.receiveShadow = true;
  altarTop.castShadow = true;
  const altarRing = new Mesh(altarRingGeo, altarRingMat);
  altarRing.position.y = 0.465;

  const goldenEgg = createGoldenEggMesh();
  goldenEgg.position.y = 1.26;
  disposables.push(goldenEgg.geometry, goldenEgg.material);

  shrineGroup.add(altarBase, altarTop, altarRing, goldenEgg);
  root.add(shrineGroup);

  // 8. 출발 해변 깃발 장식
  const flagPoleGeo = new CylinderGeometry(0.03, 0.035, 0.9, 6);
  const flagPoleMat = new MeshStandardMaterial({ color: "#f8fafc", metalness: 0.3, roughness: 0.4 });
  const flagClothGeo = new PlaneGeometry(0.46, 0.26);
  const flagClothMat = new MeshStandardMaterial({ color: "#0ea5e9", roughness: 0.6, side: 2 });
  disposables.push(flagPoleGeo, flagPoleMat, flagClothGeo, flagClothMat);
  const flagPole = new Mesh(flagPoleGeo, flagPoleMat);
  flagPole.position.set(-1.55, 0.78, MAHE_3D_BEACH_CENTER.z - 0.3);
  const flagCloth = new Mesh(flagClothGeo, flagClothMat);
  flagCloth.position.set(-1.32, 1.05, MAHE_3D_BEACH_CENTER.z - 0.3);
  root.add(flagPole, flagCloth);

  const setMood = (nextMood) => {
    const isNight = nextMood === "night";
    const isSunset = nextMood === "sunset";
    updateOceanMood(oceanMat, nextMood);
    sandMat.color.set(isNight ? "#475569" : isSunset ? "#f5c58e" : "#ffffff");
    grassMat.color.set(isNight ? "#115e59" : isSunset ? "#86efac" : "#ffffff");
    beachPadMat.color.set(isNight ? "#1e3a5f" : isSunset ? "#d99b48" : "#c8954d");
    tileSideMat.color.set(isNight ? "#1e293b" : "#9c7a4c");
    altarMat.color.set(isNight ? "#334155" : "#c7b89e");
    tiles.forEach((tile) => {
      const oldTex = tile.topMat.map;
      const fresh = createTileNumberTexture(tile.pos, isNight);
      tile.topMat.map = fresh;
      tile.topMat.needsUpdate = true;
      oldTex?.dispose?.();
      disposables.push(fresh);
    });
  };

  const setTileHighlights = ({ activePos = 0, projectedDest = 0, projectedScores = false, archHot = false, projectedHops = [] }) => {
    tiles.forEach((tile) => {
      const isDest = projectedDest > 0 && tile.pos === projectedDest;
      const isActive = activePos > 0 && tile.pos === activePos;
      if (isDest) {
        tile.glowMat.color.set(projectedScores ? "#fbbf24" : "#34d399");
        tile.glowMat.emissive.set(projectedScores ? "#f59e0b" : "#10b981");
        tile.glowMat.opacity = 0.92;
      } else if (isActive) {
        tile.glowMat.color.set("#38bdf8");
        tile.glowMat.emissive.set("#0284c7");
        tile.glowMat.opacity = 0.72;
      } else {
        tile.glowMat.opacity = 0;
      }
    });

    archBeamMat.emissiveIntensity = archHot ? 1.15 : 0.25;
    archBeamMat.color.set(archHot ? "#fef08a" : "#fbbf24");

    // 예상 경로 비즈 배치
    pathBeads.forEach((bead, idx) => {
      if (idx < projectedHops.length) {
        const pt = getMahe3DTrackCoords(projectedHops[idx], trackSize);
        bead.position.set(pt.x, pt.y + 0.32, pt.z);
        bead.visible = true;
      } else {
        bead.visible = false;
      }
    });
    pathBeadMat.color.set(projectedScores ? "#fde047" : "#6ee7b7");
    pathBeadMat.emissive.set(projectedScores ? "#f59e0b" : "#10b981");
  };

  const update = (elapsed, hasEgg = true) => {
    oceanMat.uniforms.uTime.value = elapsed;
    // 야자수 부드러운 바람 흔들림
    palms.forEach((palm, idx) => {
      const crown = palm.userData.crown;
      if (crown) {
        crown.rotation.z = Math.sin(elapsed * 1.3 + idx * 1.4) * 0.045;
        crown.rotation.x = Math.cos(elapsed * 1.1 + idx * 1.1) * 0.035;
      }
    });
    // 중앙 황금 알 부유 + 자전
    goldenEgg.visible = Boolean(hasEgg);
    if (hasEgg) {
      goldenEgg.position.y = 1.24 + Math.sin(elapsed * 2.1) * 0.1;
      goldenEgg.rotation.y = elapsed * 0.85;
    }
    // 예상 경로 비즈 물결 부유
    pathBeads.forEach((bead, idx) => {
      if (bead.visible) {
        bead.position.y = MAHE_3D_TILE_TOP_Y + 0.32 + Math.sin(elapsed * 4.0 - idx * 0.5) * 0.06;
      }
    });
  };

  const dispose = () => {
    disposables.forEach((item) => item?.dispose?.());
    root.traverse((obj) => {
      if (obj.isMesh) {
        obj.geometry?.dispose?.();
        if (Array.isArray(obj.material)) obj.material.forEach((m) => m?.dispose?.());
        else obj.material?.dispose?.();
      }
    });
  };

  return {
    root,
    tiles,
    goldenEgg,
    archGroup,
    shrineGroup,
    beachPad,
    setMood,
    setTileHighlights,
    update,
    dispose,
  };
};
