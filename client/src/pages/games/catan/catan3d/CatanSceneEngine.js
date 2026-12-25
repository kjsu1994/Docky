import {
  ConeGeometry,
  CylinderGeometry,
  DodecahedronGeometry,
  ExtrudeGeometry,
  Group,
  LatheGeometry,
  Mesh,
  MeshBasicMaterial,
  MeshPhysicalMaterial,
  MeshStandardMaterial,
  PlaneGeometry,
  RingGeometry,
  Shape,
  SphereGeometry,
  Vector2,
} from "three";
import { RoundedBoxGeometry } from "three/examples/jsm/geometries/RoundedBoxGeometry.js";
import {
  createRoundTokenTexture,
  createThreeDiceKit,
  createThreeStageRuntime,
  createThreeVfxKit,
} from "../../shared/three3d/index.js";
import { attachStudioEnvironment, loadStudioTexture } from "../../shared/three3d/aaaStudioEnv.js";
import { createOceanMaterial, updateOceanMood } from "../../mahe/mahe3d/oceanShader.js";

const get = (obj, snake, camel, fallback = undefined) => obj?.[camel] ?? obj?.[snake] ?? fallback;

const TERRAIN_ART = {
  FOREST: { url: "/images/catan/art/res-wood.jpg", tint: "#a7f3d0", rim: "#14532d", height: 0.44 },
  PASTURE: { url: "/images/catan/art/res-wool.jpg", tint: "#dcfce7", rim: "#3f6212", height: 0.4 },
  FIELD: { url: "/images/catan/art/res-grain.jpg", tint: "#fef3c7", rim: "#a16207", height: 0.4 },
  HILL: { url: "/images/catan/art/res-brick.jpg", tint: "#fed7aa", rim: "#7c2d12", height: 0.48 },
  MOUNTAIN: { url: "/images/catan/art/res-ore.jpg", tint: "#e2e8f0", rim: "#334155", height: 0.56 },
  DESERT: { url: null, tint: "#e5c17b", rim: "#92400e", height: 0.34 },
  GOLD: { url: "/images/catan/art/res-ore.jpg", tint: "#fde047", rim: "#b45309", height: 0.5 },
  SEA: { url: null, tint: "#0284c7", rim: "#0c4a6e", height: 0.1 },
  UNEXPLORED: { url: null, tint: "#64748b", rim: "#1e293b", height: 0.26 },
};

const PLAYER_COLORS = {
  RED: { body: "#dc2626", roof: "#991b1b" },
  BLUE: { body: "#2563eb", roof: "#1e3a8a" },
  ORANGE: { body: "#ea580c", roof: "#9a3412" },
  WHITE: { body: "#f8fafc", roof: "#cbd5e1" },
  GREEN: { body: "#059669", roof: "#065f46" },
  BROWN: { body: "#92400e", roof: "#451a03" },
};

const SCALE = 0.16;
const toWorld = (x, y) => ({
  x: (Number(x || 50) - 50) * SCALE,
  z: (Number(y || 50) - 50) * SCALE,
});

const createBeveledHexGeometry = (radius, height) => {
  const shape = new Shape();
  for (let i = 0; i < 6; i += 1) {
    const a = (i / 6) * Math.PI * 2 - Math.PI / 6;
    const px = Math.cos(a) * radius;
    const py = Math.sin(a) * radius;
    if (i === 0) shape.moveTo(px, py);
    else shape.lineTo(px, py);
  }
  shape.closePath();

  const geo = new ExtrudeGeometry(shape, {
    depth: Math.max(0.1, height - 0.08),
    bevelEnabled: true,
    bevelThickness: 0.05,
    bevelSize: 0.05,
    bevelSegments: 2,
  });
  geo.rotateX(-Math.PI / 2);

  // UV를 0..1로 정규화해 스튜디오 지형 일러스트를 타일 상면에 선명하게 매핑
  const pos = geo.attributes.position;
  const uv = geo.attributes.uv;
  const span = radius * 2.1;
  for (let i = 0; i < pos.count; i += 1) {
    const x = pos.getX(i);
    const z = pos.getZ(i);
    uv.setXY(i, (x + radius * 1.05) / span, 1 - (z + radius * 1.05) / span);
  }
  uv.needsUpdate = true;
  return geo;
};

const buildSculptedTerrainProps = (terrainKey, tileHeight) => {
  const g = new Group();
  g.position.y = tileHeight;

  if (terrainKey === "FOREST") {
    const trunkMat = new MeshStandardMaterial({ color: "#5c341d", roughness: 0.85 });
    const leafDark = new MeshStandardMaterial({ color: "#14532d", roughness: 0.65 });
    const leafMid = new MeshStandardMaterial({ color: "#15803d", roughness: 0.58 });
    [[-0.44, -0.26, 1.05], [0.46, -0.22, 0.92], [0.05, 0.44, 0.96]].forEach(([px, pz, s]) => {
      const trunk = new Mesh(new CylinderGeometry(0.05 * s, 0.075 * s, 0.24 * s, 7), trunkMat);
      trunk.position.set(px, 0.12 * s, pz);
      const tier1 = new Mesh(new ConeGeometry(0.24 * s, 0.34 * s, 8), leafDark);
      tier1.position.set(px, 0.34 * s, pz);
      tier1.castShadow = true;
      const tier2 = new Mesh(new ConeGeometry(0.17 * s, 0.28 * s, 8), leafMid);
      tier2.position.set(px, 0.52 * s, pz);
      tier2.castShadow = true;
      g.add(trunk, tier1, tier2);
    });
  } else if (terrainKey === "MOUNTAIN") {
    const rockMat = new MeshStandardMaterial({ color: "#64748b", roughness: 0.85, flatShading: true });
    const snowMat = new MeshStandardMaterial({ color: "#f8fafc", roughness: 0.42, metalness: 0.05 });
    [[-0.38, -0.18, 0.78, 0.42], [0.34, 0.16, 0.62, 0.36]].forEach(([px, pz, h, r]) => {
      const peak = new Mesh(new ConeGeometry(r, h, 6), rockMat);
      peak.position.set(px, h / 2, pz);
      peak.castShadow = true;
      const cap = new Mesh(new ConeGeometry(r * 0.42, h * 0.36, 6), snowMat);
      cap.position.set(px, h * 0.84, pz);
      g.add(peak, cap);
    });
  } else if (terrainKey === "HILL") {
    const clayMat = new MeshStandardMaterial({ color: "#c2410c", roughness: 0.78 });
    const rimMat = new MeshStandardMaterial({ color: "#9a3412", roughness: 0.82 });
    [[-0.36, -0.22, 0.36], [0.38, 0.22, 0.3]].forEach(([px, pz, r], idx) => {
      const dome = new Mesh(new SphereGeometry(r, 12, 8, 0, Math.PI * 2, 0, Math.PI / 2), idx === 0 ? clayMat : rimMat);
      dome.position.set(px, 0, pz);
      dome.scale.set(1.22, 0.76, 1.0);
      dome.castShadow = true;
      g.add(dome);
    });
  } else if (terrainKey === "FIELD") {
    const wheatMat = new MeshStandardMaterial({ color: "#facc15", roughness: 0.68 });
    const bandMat = new MeshStandardMaterial({ color: "#b45309", roughness: 0.75 });
    [[-0.44, 0.18], [0.44, -0.22]].forEach(([px, pz]) => {
      const sheaf = new Mesh(new CylinderGeometry(0.14, 0.16, 0.34, 8), wheatMat);
      sheaf.position.set(px, 0.17, pz);
      sheaf.castShadow = true;
      const tie = new Mesh(new CylinderGeometry(0.15, 0.15, 0.05, 8), bandMat);
      tie.position.set(px, 0.16, pz);
      g.add(sheaf, tie);
    });
  } else if (terrainKey === "PASTURE") {
    const woolMat = new MeshStandardMaterial({ color: "#ffffff", roughness: 0.85 });
    const headMat = new MeshStandardMaterial({ color: "#334155", roughness: 0.75 });
    [[-0.42, 0.22], [0.4, -0.24]].forEach(([px, pz]) => {
      const body = new Mesh(new SphereGeometry(0.14, 10, 8), woolMat);
      body.position.set(px, 0.12, pz);
      body.scale.set(1.3, 0.9, 0.92);
      body.castShadow = true;
      const head = new Mesh(new SphereGeometry(0.075, 8, 6), headMat);
      head.position.set(px + 0.14, 0.15, pz);
      g.add(body, head);
    });
  } else if (terrainKey === "GOLD") {
    const goldMat = new MeshPhysicalMaterial({
      color: "#fde047",
      emissive: "#d97706",
      emissiveIntensity: 0.35,
      metalness: 0.92,
      roughness: 0.15,
      clearcoat: 0.8,
    });
    [[-0.38, -0.22, 0.22], [0.38, 0.2, 0.19]].forEach(([px, pz, r]) => {
      const crystal = new Mesh(new DodecahedronGeometry(r, 0), goldMat);
      crystal.position.set(px, r * 0.85, pz);
      crystal.castShadow = true;
      g.add(crystal);
    });
  }
  return g;
};

/**
 * 카탄(Catan) 마헤급 AAA Pure Three.js 3D 육각 군도 디오라마 엔진.
 * - 마헤 GLSL 해안선 파도 셰이더 + RoomEnvironment IBL + 실제 자원 일러스트 베벨 육각 타일
 * - LatheGeometry 도적/기사/성채 미니어처 + RoundedBoxGeometry PBR 주사위
 */
export class CatanSceneEngine {
  constructor(
    canvas,
    { onSelectHex = null, onSelectEdge = null, onSelectVertex = null, onProjectLabels = null, onContextLost = null } = {},
  ) {
    this.onSelectHex = onSelectHex;
    this.onSelectEdge = onSelectEdge;
    this.onSelectVertex = onSelectVertex;
    this.onProjectLabels = onProjectLabels;

    this.boardGroup = new Group();
    this.piecesGroup = new Group();
    this.vfx = createThreeVfxKit();
    this.diceKit = createThreeDiceKit({ maxDice: 2, dieSize: 0.86 });

    this.hexEntries = [];
    this.selectableRings = [];
    this.lastBoardSig = "";
    this.lastPiecesSig = "";
    this.lastRollSig = "";
    this.lastDarkMode = null;
    this.lastLabelEmitMs = 0;

    this.runtime = createThreeStageRuntime(canvas, {
      fov: 34,
      fitWidth: 6.4,
      fitDepth: 6.4,
      fitHeight: 1.0,
      minDistance: 10.6,
      defaultTheta: 0,
      defaultPhi: 0.68,
      topPhi: 0.2,
      target: [0, 0.2, 0.2],
      shadowExtent: 12,
      onUpdate: (dt, elapsed) => this.update(dt, elapsed),
      onPick: (hits) => this.handlePick(hits),
      onContextLost,
    });

    // RoomEnvironment 실사 스튜디오 IBL 반사 부착 (과노출 방지를 위해 적정 강도 0.32 적용)
    this.envRT = attachStudioEnvironment(this.runtime.renderer, this.runtime.scene);
    this.runtime.scene.environmentIntensity = 0.32;

    // 마헤 GLSL 해안선 파도 & 수면 스파클 바다 셰이더 재사용!
    this.oceanMat = createOceanMaterial("day");
    const oceanGeo = new PlaneGeometry(92, 92, 56, 56);
    oceanGeo.rotateX(-Math.PI / 2);
    this.oceanMesh = new Mesh(oceanGeo, this.oceanMat);
    this.oceanMesh.position.y = -0.02;

    this.runtime.scene.add(this.oceanMesh, this.boardGroup, this.piecesGroup, this.diceKit.root, this.vfx.root);
    this.applyTheme(false);
  }

  applyTheme(darkMode) {
    if (this.lastDarkMode === darkMode) return;
    this.lastDarkMode = darkMode;
    updateOceanMood(this.oceanMat, darkMode ? "night" : "day");
    if (darkMode) {
      this.runtime.setLightingPreset({
        bg: "#030e1c",
        hemiTop: "#bae6fd",
        hemiBottom: "#082f49",
        hemiIntensity: 0.82,
        keyColor: "#fef3c7",
        keyIntensity: 1.48,
        rimColor: "#38bdf8",
        rimIntensity: 0.68,
      });
    } else {
      this.runtime.setLightingPreset({
        bg: "#075985",
        hemiTop: "#f0f9ff",
        hemiBottom: "#0c4a6e",
        hemiIntensity: 1.04,
        keyColor: "#fffbeb",
        keyIntensity: 1.56,
        rimColor: "#7dd3fc",
        rimIntensity: 0.48,
      });
    }
  }

  handlePick(hits) {
    if (!hits || !hits.length) return;
    const priority = { vertex: 3, edge: 2, hex: 1 };
    let best = null;
    for (const hit of hits) {
      const ud = hit.object?.userData;
      if (!ud?.pickType) continue;
      if (!best || (priority[ud.pickType] || 0) > (priority[best.pickType] || 0)) {
        best = ud;
      }
    }
    if (!best) return;
    if (best.pickType === "vertex") this.onSelectVertex?.(Number(best.id));
    else if (best.pickType === "edge") this.onSelectEdge?.(Number(best.id));
    else if (best.pickType === "hex") this.onSelectHex?.(Number(best.id));
  }

  clearGroup(group) {
    while (group.children.length > 0) {
      const child = group.children[0];
      group.remove(child);
      child.traverse?.((obj) => {
        if (obj.geometry) obj.geometry.dispose();
        if (obj.material) {
          const mats = Array.isArray(obj.material) ? obj.material : [obj.material];
          mats.forEach((m) => {
            if (m.map && !m.map.userData?.sharedCache) m.map.dispose();
            m.dispose?.();
          });
        }
      });
    }
  }

  syncState(props) {
    const {
      hexes = [],
      edges = [],
      vertices = [],
      ports = [],
      catanPlayers = [],
      radius = 8.4,
      selectedHexId = null,
      selectedEdgeId = null,
      selectedVertexId = null,
      robberHexId = null,
      pirateHexId = null,
      lastRoll = 0,
      die1 = 0,
      die2 = 0,
      darkMode = false,
      zoom = 1,
    } = props;

    this.applyTheme(darkMode);
    this.runtime.setZoom(1 / Math.max(0.75, Math.min(1.6, Number(zoom) || 1)));

    const vertexMap = new Map(vertices.map((v) => [Number(v.id), v]));
    const colorBySeat = new Map(
      catanPlayers.map((p) => [
        Number(get(p, "seat_no", "seatNo", 0)),
        PLAYER_COLORS[String(p.color || "").toUpperCase()] || PLAYER_COLORS.WHITE,
      ]),
    );

    // 1. 스튜디오 일러스트 매핑 베벨 육각 지형 보드
    const boardSig = hexes
      .map((h) => `${h.id}:${h.terrain}:${get(h, "number_token", "numberToken", 0)}:${Number(h.id) === Number(selectedHexId)}:${Number(get(h, "number_token", "numberToken", 0)) === Number(lastRoll)}`)
      .join("|");

    if (boardSig !== this.lastBoardSig) {
      this.lastBoardSig = boardSig;
      this.clearGroup(this.boardGroup);
      this.hexEntries = [];

      const hexRadius3D = Math.max(0.84, Number(radius || 8.4) * SCALE * 0.93);

      hexes.forEach((hex) => {
        const terrainKey = String(hex.terrain || "DESERT").toUpperCase();
        const art = TERRAIN_ART[terrainKey] || TERRAIN_ART.DESERT;
        const pos = toWorld(hex.x, hex.y);
        const isSelected = Number(hex.id) === Number(selectedHexId);
        const numberToken = Number(get(hex, "number_token", "numberToken", 0));
        const isHotRoll = numberToken > 0 && numberToken === Number(lastRoll) && Number(hex.id) !== Number(robberHexId);

        const group = new Group();
        group.position.set(pos.x, 0, pos.z);

        const hexGeo = createBeveledHexGeometry(hexRadius3D, art.height);
        const studioMap = art.url ? loadStudioTexture(art.url) : null;
        const topMat = new MeshStandardMaterial({
          map: studioMap || null,
          color: art.tint,
          roughness: terrainKey === "GOLD" ? 0.25 : 0.66,
          metalness: terrainKey === "GOLD" ? 0.45 : 0.08,
          emissive: isSelected ? "#fbbf24" : isHotRoll ? "#f59e0b" : "#000000",
          emissiveIntensity: isSelected ? 0.35 : isHotRoll ? 0.3 : 0,
        });
        const sideMat = new MeshStandardMaterial({
          color: art.rim,
          roughness: 0.72,
          metalness: 0.1,
        });

        const tileMesh = new Mesh(hexGeo, [topMat, sideMat]);
        tileMesh.receiveShadow = true;
        tileMesh.castShadow = true;
        tileMesh.userData = { pickType: "hex", id: Number(hex.id) };
        group.add(tileMesh);

        // 조형된 미니어처 지형 소품
        group.add(buildSculptedTerrainProps(terrainKey, art.height));

        // 양각 황동 림 숫자 토큰 원반
        if (numberToken > 0) {
          const isHigh = numberToken === 6 || numberToken === 8;
          const tokenTex = createRoundTokenTexture({
            text: String(numberToken),
            subText: isHigh ? "•••" : "",
            bg: isHotRoll ? "#fef08a" : "#fffbeb",
            rim: isHigh ? "#dc2626" : "#92400e",
            ink: isHigh ? "#dc2626" : "#1e293b",
            accent: isHigh ? "#ef4444" : "#b45309",
          });
          const chipMesh = new Mesh(
            new CylinderGeometry(0.54, 0.57, 0.13, 28),
            [
              new MeshStandardMaterial({ color: "#b45309", metalness: 0.75, roughness: 0.28 }),
              new MeshStandardMaterial({ map: tokenTex, roughness: 0.32, metalness: 0.08 }),
              new MeshStandardMaterial({ color: "#78350f", roughness: 0.6 }),
            ],
          );
          chipMesh.position.y = art.height + 0.065;
          chipMesh.castShadow = true;
          chipMesh.userData = { pickType: "hex", id: Number(hex.id) };
          group.add(chipMesh);
        }

        this.boardGroup.add(group);
        this.hexEntries.push({ id: Number(hex.id), pos, height: art.height, numberToken });
      });
    }

    // 2. 도로 · 정착지 · 성채(도시) · 기사 · 도적 · 클릭 앵커
    const piecesSig = [
      edges.map((e) => `${e.id}:${get(e, "owner_seat_no", "ownerSeatNo", 0)}:${get(e, "ship_owner_seat_no", "shipOwnerSeatNo", 0)}:${Number(e.id) === Number(selectedEdgeId)}`).join(","),
      vertices.map((v) => `${v.id}:${get(v, "owner_seat_no", "ownerSeatNo", 0)}:${get(v, "building_type", "buildingType", "")}:${get(v, "knight_owner_seat_no", "knightOwnerSeatNo", 0)}:${Number(v.id) === Number(selectedVertexId)}`).join(","),
      `${robberHexId}:${pirateHexId}`,
    ].join("#");

    if (piecesSig !== this.lastPiecesSig) {
      this.lastPiecesSig = piecesSig;
      this.clearGroup(this.piecesGroup);
      this.selectableRings = [];

      // 베벨 도로
      edges.forEach((edge) => {
        const owner = Number(get(edge, "owner_seat_no", "ownerSeatNo", 0));
        const shipOwner = Number(get(edge, "ship_owner_seat_no", "shipOwnerSeatNo", 0));
        const selected = Number(edge.id) === Number(selectedEdgeId);
        const v1 = vertexMap.get(Number(get(edge, "v1", "vertex1Id", get(edge, "vertex_1_id", 0))));
        const v2 = vertexMap.get(Number(get(edge, "v2", "vertex2Id", get(edge, "vertex_2_id", 0))));
        const pMid = toWorld(edge.x, edge.y);
        let angle = 0;
        let len = 0.85;
        if (v1 && v2) {
          const p1 = toWorld(v1.x, v1.y);
          const p2 = toWorld(v2.x, v2.y);
          angle = Math.atan2(p2.z - p1.z, p2.x - p1.x);
          len = Math.max(0.55, Math.hypot(p2.x - p1.x, p2.z - p1.z) * 0.72);
        }

        if (owner || shipOwner) {
          const pal = colorBySeat.get(owner || shipOwner) || PLAYER_COLORS.WHITE;
          const road = new Mesh(
            new RoundedBoxGeometry(len, 0.16, 0.18, 2, 0.04),
            new MeshPhysicalMaterial({
              color: pal.body,
              roughness: 0.25,
              metalness: 0.12,
              clearcoat: 0.65,
              emissive: selected ? "#fbbf24" : "#000000",
              emissiveIntensity: selected ? 0.5 : 0,
            }),
          );
          road.position.set(pMid.x, 0.54, pMid.z);
          road.rotation.y = -angle;
          road.castShadow = true;
          road.userData = { pickType: "edge", id: Number(edge.id) };
          this.piecesGroup.add(road);
        } else {
          const node = new Mesh(
            new RoundedBoxGeometry(0.32, 0.08, 0.16, 2, 0.02),
            new MeshStandardMaterial({
              color: selected ? "#fbbf24" : "#e2e8f0",
              transparent: true,
              opacity: selected ? 0.95 : 0.36,
              emissive: selected ? "#f59e0b" : "#000000",
              emissiveIntensity: selected ? 0.6 : 0,
            }),
          );
          node.position.set(pMid.x, 0.5, pMid.z);
          node.rotation.y = -angle;
          node.userData = { pickType: "edge", id: Number(edge.id) };
          this.piecesGroup.add(node);
        }
      });

      // 정착지 · 성채(도시) · 기사
      vertices.forEach((vertex) => {
        const owner = Number(get(vertex, "owner_seat_no", "ownerSeatNo", 0));
        const bType = String(get(vertex, "building_type", "buildingType", "")).toUpperCase();
        const knightOwner = Number(get(vertex, "knight_owner_seat_no", "knightOwnerSeatNo", 0));
        const selected = Number(vertex.id) === Number(selectedVertexId);
        const pos = toWorld(vertex.x, vertex.y);

        if (owner) {
          const pal = colorBySeat.get(owner) || PLAYER_COLORS.WHITE;
          const bodyMat = new MeshPhysicalMaterial({
            color: pal.body,
            roughness: 0.24,
            metalness: 0.12,
            clearcoat: 0.72,
            emissive: selected ? "#fbbf24" : "#000000",
            emissiveIntensity: selected ? 0.45 : 0,
          });
          const roofMat = new MeshStandardMaterial({ color: pal.roof, roughness: 0.35, metalness: 0.2 });
          const g = new Group();
          g.position.set(pos.x, 0.5, pos.z);

          if (bType === "CITY") {
            const hall = new Mesh(new RoundedBoxGeometry(0.52, 0.38, 0.38, 2, 0.04), bodyMat);
            hall.position.y = 0.19;
            const tower = new Mesh(new CylinderGeometry(0.16, 0.19, 0.68, 8), bodyMat);
            tower.position.set(-0.12, 0.34, 0);
            const spire = new Mesh(new ConeGeometry(0.21, 0.3, 8), roofMat);
            spire.position.set(-0.12, 0.82, 0);
            [hall, tower, spire].forEach((m) => {
              m.castShadow = true;
              m.userData = { pickType: "vertex", id: Number(vertex.id) };
              g.add(m);
            });
          } else {
            const house = new Mesh(new RoundedBoxGeometry(0.38, 0.3, 0.34, 2, 0.04), bodyMat);
            house.position.y = 0.15;
            const roof = new Mesh(new ConeGeometry(0.3, 0.26, 4), roofMat);
            roof.position.y = 0.42;
            roof.rotation.y = Math.PI / 4;
            [house, roof].forEach((m) => {
              m.castShadow = true;
              m.userData = { pickType: "vertex", id: Number(vertex.id) };
              g.add(m);
            });
          }
          this.piecesGroup.add(g);
        } else {
          const node = new Mesh(
            new CylinderGeometry(selected ? 0.24 : 0.16, selected ? 0.24 : 0.16, 0.12, 18),
            new MeshStandardMaterial({
              color: selected ? "#fbbf24" : "#ffffff",
              emissive: selected ? "#f59e0b" : "#000000",
              emissiveIntensity: selected ? 0.65 : 0,
              roughness: 0.35,
            }),
          );
          node.position.set(pos.x, 0.52, pos.z);
          node.userData = { pickType: "vertex", id: Number(vertex.id) };
          this.piecesGroup.add(node);
        }

        if (selected) {
          const ring = new Mesh(
            new RingGeometry(0.3, 0.44, 28),
            new MeshBasicMaterial({ color: "#fde047", transparent: true, opacity: 0.92, side: 2 }),
          );
          ring.rotation.x = -Math.PI / 2;
          ring.position.set(pos.x, 0.6, pos.z);
          this.piecesGroup.add(ring);
          this.selectableRings.push(ring);
        }

        if (knightOwner) {
          const kPal = colorBySeat.get(knightOwner) || PLAYER_COLORS.WHITE;
          const pawnPts = [new Vector2(0.01, 0), new Vector2(0.22, 0), new Vector2(0.16, 0.22), new Vector2(0.12, 0.46), new Vector2(0.18, 0.56), new Vector2(0.01, 0.68)];
          const pawn = new Mesh(
            new LatheGeometry(pawnPts, 16),
            new MeshStandardMaterial({ color: kPal.body, metalness: 0.65, roughness: 0.25 }),
          );
          pawn.position.set(pos.x, 0.52, pos.z);
          pawn.castShadow = true;
          pawn.userData = { pickType: "vertex", id: Number(vertex.id) };
          this.piecesGroup.add(pawn);
        }
      });

      // LatheGeometry 도적 피규어
      const robberHex = hexes.find((h) => Number(h.id) === Number(robberHexId));
      if (robberHex) {
        const pos = toWorld(robberHex.x, robberHex.y);
        const robberGroup = new Group();
        const darkMat = new MeshPhysicalMaterial({ color: "#0f172a", roughness: 0.24, metalness: 0.45, clearcoat: 0.6 });
        const pts = [new Vector2(0.01, 0), new Vector2(0.28, 0), new Vector2(0.24, 0.14), new Vector2(0.16, 0.5), new Vector2(0.2, 0.68), new Vector2(0.14, 0.84), new Vector2(0.01, 0.88)];
        const pawn = new Mesh(new LatheGeometry(pts, 20), darkMat);
        pawn.castShadow = true;
        const aura = new Mesh(
          new RingGeometry(0.34, 0.48, 24),
          new MeshBasicMaterial({ color: "#ef4444", transparent: true, opacity: 0.82, side: 2 }),
        );
        aura.rotation.x = -Math.PI / 2;
        aura.position.y = 0.04;
        robberGroup.add(pawn, aura);
        robberGroup.position.set(pos.x + 0.42, 0.5, pos.z + 0.34);
        this.piecesGroup.add(robberGroup);
      }

      const pirateHex = hexes.find((h) => Number(h.id) === Number(pirateHexId));
      if (pirateHex) {
        const pos = toWorld(pirateHex.x, pirateHex.y);
        const ship = new Mesh(
          new RoundedBoxGeometry(0.58, 0.22, 0.28, 2, 0.05),
          new MeshStandardMaterial({ color: "#0f172a", roughness: 0.45 }),
        );
        ship.position.set(pos.x, 0.28, pos.z);
        this.piecesGroup.add(ship);
      }

      this.runtime.setPickTargets([this.piecesGroup, this.boardGroup]);
    }

    // 3. 3D 주사위 & 수확 자원 오브 버스트
    const d1 = Number(die1 || 0);
    const d2 = Number(die2 || 0);
    const rollSig = `${lastRoll}:${d1}:${d2}`;
    if (rollSig !== this.lastRollSig && Number(lastRoll) > 0) {
      this.lastRollSig = rollSig;
      const v1 = d1 || Math.max(1, Math.min(6, Math.floor(lastRoll / 2)));
      const v2 = d2 || Math.max(1, Math.min(6, lastRoll - v1));
      this.diceKit.syncDice(
        [
          { value: v1, x: -0.82, y: 0.48, z: 5.2, yaw: -0.18 },
          { value: v2, x: 0.82, y: 0.48, z: 5.1, yaw: 0.22, bodyColor: "#fef08a", redPipColor: "#dc2626" },
        ],
        { rollKey: rollSig, startFrom: { x: 0, y: 3.6, z: 7.5 } },
      );

      this.hexEntries
        .filter((e) => e.numberToken === Number(lastRoll) && e.id !== Number(robberHexId))
        .forEach((entry) => {
          this.vfx.emitRing({ x: entry.pos.x, y: entry.height + 0.12, z: entry.pos.z, color: "#fde047", maxScale: 3.0 });
          this.vfx.emitBurst({ x: entry.pos.x, y: entry.height + 0.35, z: entry.pos.z, color: "#fbbf24", count: 10, speed: 1.5 });
          this.vfx.emitArcToken({
            from: { x: entry.pos.x, y: entry.height + 0.4, z: entry.pos.z },
            to: { x: 0, y: 0.8, z: 6.2 },
            color: "#fde047",
            duration: 0.65,
            arcHeight: 2.2,
          });
        });
    }

    this.latestPorts = ports
      .map((port) => {
        const edge = edges.find((e) => Number(e.id) === Number(get(port, "edge_id", "edgeId", 0)));
        if (!edge) return null;
        return {
          id: port.id,
          pos: toWorld(edge.x, edge.y),
          ratio: Number(port.ratio || 3),
          resource: String(get(port, "resource", "resourceType", "ANY") || "ANY").toUpperCase(),
        };
      })
      .filter(Boolean);
  }

  update(dt, elapsed) {
    if (this.oceanMat?.uniforms?.uTime) {
      this.oceanMat.uniforms.uTime.value = elapsed;
    }
    this.selectableRings.forEach((ring) => {
      ring.scale.setScalar(1 + Math.sin(elapsed * 5.2) * 0.14);
    });
    this.diceKit.update(dt);
    this.vfx.update(dt);

    const now = performance.now();
    if (this.onProjectLabels && now - this.lastLabelEmitMs > 90) {
      this.lastLabelEmitMs = now;
      const projectedPorts = (this.latestPorts || []).map((p) => ({
        ...p,
        ...this.runtime.projectWorldToPct(p.pos.x, 0.85, p.pos.z),
      }));
      this.onProjectLabels({ ports: projectedPorts });
    }
  }

  toggleTopView() {
    return this.runtime.toggleTopView();
  }

  resetCamera() {
    this.runtime.resetCamera();
  }

  dispose() {
    this.envRT?.dispose();
    this.vfx.dispose();
    this.diceKit.dispose();
    this.runtime.dispose();
  }
}
