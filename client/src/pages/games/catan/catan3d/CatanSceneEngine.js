import {
  BoxGeometry,
  ConeGeometry,
  CylinderGeometry,
  DodecahedronGeometry,
  Group,
  Mesh,
  MeshBasicMaterial,
  MeshStandardMaterial,
  RingGeometry,
  SphereGeometry,
} from "three";
import {
  createRoundTokenTexture,
  createThreeDiceKit,
  createThreeStageRuntime,
  createThreeVfxKit,
  createWoodTexture,
} from "../../shared/three3d/index.js";

const get = (obj, snake, camel, fallback = undefined) => obj?.[camel] ?? obj?.[snake] ?? fallback;

const TERRAIN_PALETTE = {
  FOREST: { top: "#247a4c", side: "#174f31", height: 0.48 },
  PASTURE: { top: "#7cc850", side: "#4e8a2e", height: 0.42 },
  FIELD: { top: "#eab838", side: "#a67c14", height: 0.42 },
  HILL: { top: "#c56436", side: "#843c1b", height: 0.5 },
  MOUNTAIN: { top: "#788496", side: "#475569", height: 0.56 },
  DESERT: { top: "#d8b46f", side: "#9e7b3c", height: 0.36 },
  GOLD: { top: "#f59e0b", side: "#b45309", height: 0.5 },
  SEA: { top: "#0ea5e9", side: "#0369a1", height: 0.14 },
  UNEXPLORED: { top: "#475569", side: "#334155", height: 0.28 },
};

const PLAYER_COLORS = {
  RED: "#ef4444",
  BLUE: "#3b82f6",
  ORANGE: "#f97316",
  WHITE: "#f8fafc",
  GREEN: "#10b981",
  BROWN: "#92400e",
};

const SCALE = 0.16;
const toWorld = (x, y) => ({
  x: (Number(x || 50) - 50) * SCALE,
  z: (Number(y || 50) - 50) * SCALE,
});

const buildTerrainProps = (terrainKey, tileHeight) => {
  const g = new Group();
  g.position.y = tileHeight;

  if (terrainKey === "FOREST") {
    const trunkMat = new MeshStandardMaterial({ color: "#5c341d", roughness: 0.85 });
    const leafMat = new MeshStandardMaterial({ color: "#14532d", roughness: 0.72 });
    const trunkGeo = new CylinderGeometry(0.055, 0.075, 0.24, 6);
    const coneGeo = new ConeGeometry(0.24, 0.48, 7);
    [[-0.42, -0.26], [0.44, -0.22], [0.02, 0.42]].forEach(([px, pz], idx) => {
      const s = 0.85 + (idx % 2) * 0.2;
      const trunk = new Mesh(trunkGeo, trunkMat);
      trunk.position.set(px, 0.12 * s, pz);
      trunk.scale.setScalar(s);
      const crown = new Mesh(coneGeo, leafMat);
      crown.position.set(px, 0.42 * s, pz);
      crown.scale.setScalar(s);
      crown.castShadow = true;
      g.add(trunk, crown);
    });
  } else if (terrainKey === "MOUNTAIN") {
    const rockMat = new MeshStandardMaterial({ color: "#64748b", roughness: 0.9, flatShading: true });
    const snowMat = new MeshStandardMaterial({ color: "#f8fafc", roughness: 0.5 });
    [[-0.36, -0.18, 0.72], [0.32, 0.14, 0.58]].forEach(([px, pz, h]) => {
      const peak = new Mesh(new ConeGeometry(0.42, h, 5), rockMat);
      peak.position.set(px, h / 2, pz);
      peak.castShadow = true;
      const cap = new Mesh(new ConeGeometry(0.17, h * 0.34, 5), snowMat);
      cap.position.set(px, h * 0.84, pz);
      g.add(peak, cap);
    });
  } else if (terrainKey === "HILL") {
    const clayMat = new MeshStandardMaterial({ color: "#b45309", roughness: 0.82 });
    [[-0.34, -0.22, 0.34], [0.36, 0.22, 0.28]].forEach(([px, pz, r]) => {
      const dome = new Mesh(new SphereGeometry(r, 10, 8, 0, Math.PI * 2, 0, Math.PI / 2), clayMat);
      dome.position.set(px, 0, pz);
      dome.scale.set(1.2, 0.78, 1);
      dome.castShadow = true;
      g.add(dome);
    });
  } else if (terrainKey === "FIELD") {
    const wheatMat = new MeshStandardMaterial({ color: "#facc15", roughness: 0.75 });
    const geo = new BoxGeometry(0.24, 0.14, 0.52);
    [[-0.42, 0.18], [0.42, -0.24]].forEach(([px, pz]) => {
      const sheaf = new Mesh(geo, wheatMat);
      sheaf.position.set(px, 0.07, pz);
      sheaf.rotation.y = 0.4;
      sheaf.castShadow = true;
      g.add(sheaf);
    });
  } else if (terrainKey === "PASTURE") {
    const sheepMat = new MeshStandardMaterial({ color: "#f8fafc", roughness: 0.85 });
    const geo = new SphereGeometry(0.14, 8, 6);
    [[-0.42, 0.2], [0.38, -0.26], [0.22, 0.36]].forEach(([px, pz]) => {
      const sheep = new Mesh(geo, sheepMat);
      sheep.position.set(px, 0.11, pz);
      sheep.scale.set(1.25, 0.9, 0.95);
      sheep.castShadow = true;
      g.add(sheep);
    });
  } else if (terrainKey === "GOLD") {
    const goldMat = new MeshStandardMaterial({
      color: "#fde047",
      emissive: "#d97706",
      emissiveIntensity: 0.38,
      metalness: 0.85,
      roughness: 0.2,
    });
    const geo = new DodecahedronGeometry(0.2, 0);
    [[-0.36, -0.2], [0.36, 0.2]].forEach(([px, pz]) => {
      const crystal = new Mesh(geo, goldMat);
      crystal.position.set(px, 0.16, pz);
      crystal.castShadow = true;
      g.add(crystal);
    });
  } else if (terrainKey === "DESERT") {
    const cactusMat = new MeshStandardMaterial({ color: "#15803d", roughness: 0.8 });
    const cactus = new Mesh(new CylinderGeometry(0.06, 0.07, 0.34, 6), cactusMat);
    cactus.position.set(0.45, 0.17, -0.22);
    g.add(cactus);
  }
  return g;
};

/**
 * 카탄(Catan) Pure Three.js 3D 육각 군도 미니어처 디오라마 엔진.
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
    this.diceKit = createThreeDiceKit({ maxDice: 2, dieSize: 0.88 });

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
      target: [0, 0.2, 0.25],
      shadowExtent: 12,
      onUpdate: (dt, elapsed) => this.update(dt, elapsed),
      onPick: (hits) => this.handlePick(hits),
      onContextLost,
    });

    // 풀블리드 바다 베이스 (어두운 여백 제거)
    const oceanGeo = new CylinderGeometry(26, 26, 0.36, 48);
    this.oceanMat = new MeshStandardMaterial({
      color: "#0284c7",
      roughness: 0.26,
      metalness: 0.18,
    });
    this.oceanMesh = new Mesh(oceanGeo, this.oceanMat);
    this.oceanMesh.position.y = -0.22;
    this.oceanMesh.receiveShadow = true;

    const rimGeo = new CylinderGeometry(14.3, 14.5, 0.45, 48, 1, true);
    const rimMat = new MeshStandardMaterial({
      map: createWoodTexture({ base: "#5c341d", grain: "#3a1e0e" }),
      roughness: 0.65,
    });
    const rimMesh = new Mesh(rimGeo, rimMat);
    rimMesh.position.y = -0.2;

    this.runtime.scene.add(this.oceanMesh, rimMesh, this.boardGroup, this.piecesGroup, this.diceKit.root, this.vfx.root);
    this.applyTheme(false);
  }

  applyTheme(darkMode) {
    if (this.lastDarkMode === darkMode) return;
    this.lastDarkMode = darkMode;
    if (darkMode) {
      this.oceanMat.color.set("#075985");
      this.runtime.setLightingPreset({
        bg: "#04101f",
        hemiTop: "#bae6fd",
        hemiBottom: "#082f49",
        hemiIntensity: 0.85,
        keyColor: "#fef3c7",
        keyIntensity: 1.35,
        rimColor: "#38bdf8",
        rimIntensity: 0.6,
      });
    } else {
      this.oceanMat.color.set("#0ea5e9");
      this.runtime.setLightingPreset({
        bg: "#0369a1",
        hemiTop: "#f0f9ff",
        hemiBottom: "#0c4a6e",
        hemiIntensity: 1.05,
        keyColor: "#fffbeb",
        keyIntensity: 1.48,
        rimColor: "#7dd3fc",
        rimIntensity: 0.45,
      });
    }
  }

  handlePick(hits) {
    if (!hits || !hits.length) return;
    // 정점 -> 변 -> 타일 우선순위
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
          mats.forEach((m) => m.dispose?.());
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
        PLAYER_COLORS[String(p.color || "").toUpperCase()] || "#f8fafc",
      ]),
    );

    // 1. 지형 육각 보드 리빌드 (지형/선택/숫자 변경 시)
    const boardSig = hexes
      .map((h) => `${h.id}:${h.terrain}:${get(h, "number_token", "numberToken", 0)}:${Number(h.id) === Number(selectedHexId)}:${Number(get(h, "number_token", "numberToken", 0)) === Number(lastRoll)}`)
      .join("|");

    if (boardSig !== this.lastBoardSig) {
      this.lastBoardSig = boardSig;
      this.clearGroup(this.boardGroup);
      this.hexEntries = [];

      const hexRadius3D = Math.max(0.85, Number(radius || 8.4) * SCALE * 0.96);

      hexes.forEach((hex) => {
        const terrainKey = String(hex.terrain || "DESERT").toUpperCase();
        const pal = TERRAIN_PALETTE[terrainKey] || TERRAIN_PALETTE.DESERT;
        const pos = toWorld(hex.x, hex.y);
        const isSelected = Number(hex.id) === Number(selectedHexId);
        const numberToken = Number(get(hex, "number_token", "numberToken", 0));
        const isHotRoll = numberToken > 0 && numberToken === Number(lastRoll) && Number(hex.id) !== Number(robberHexId);

        const group = new Group();
        group.position.set(pos.x, 0, pos.z);

        const tileGeo = new CylinderGeometry(hexRadius3D, hexRadius3D * 1.03, pal.height, 6);
        // Pointy-top hex alignment matching CatanBoard SVG (angle -30deg + 60deg*i)
        tileGeo.rotateY(0);
        const tileMat = new MeshStandardMaterial({
          color: pal.top,
          roughness: terrainKey === "SEA" ? 0.25 : 0.78,
          metalness: terrainKey === "GOLD" ? 0.35 : 0.06,
          emissive: isSelected ? "#fbbf24" : isHotRoll ? "#f59e0b" : "#000000",
          emissiveIntensity: isSelected ? 0.38 : isHotRoll ? 0.32 : 0,
        });
        const tileMesh = new Mesh(tileGeo, tileMat);
        tileMesh.position.y = pal.height / 2;
        tileMesh.receiveShadow = true;
        tileMesh.castShadow = true;
        tileMesh.userData = { pickType: "hex", id: Number(hex.id) };
        group.add(tileMesh);

        // 지형 3D 소품
        group.add(buildTerrainProps(terrainKey, pal.height));

        // 숫자 토큰 원반
        if (numberToken > 0) {
          const isHigh = numberToken === 6 || numberToken === 8;
          const tokenTex = createRoundTokenTexture({
            text: String(numberToken),
            subText: isHigh ? "•••" : "",
            bg: isHotRoll ? "#fef08a" : "#fffbeb",
            rim: isHigh ? "#dc2626" : "#78350f",
            ink: isHigh ? "#dc2626" : "#1e293b",
            accent: isHigh ? "#ef4444" : "#b45309",
          });
          const chipMesh = new Mesh(
            new CylinderGeometry(0.54, 0.56, 0.12, 22),
            [
              new MeshStandardMaterial({ color: "#92400e", roughness: 0.6 }),
              new MeshStandardMaterial({ map: tokenTex, roughness: 0.4 }),
              new MeshStandardMaterial({ color: "#78350f", roughness: 0.6 }),
            ],
          );
          chipMesh.position.y = pal.height + 0.06;
          chipMesh.castShadow = true;
          chipMesh.userData = { pickType: "hex", id: Number(hex.id) };
          group.add(chipMesh);
        }

        this.boardGroup.add(group);
        this.hexEntries.push({ id: Number(hex.id), pos, height: pal.height, numberToken });
      });
    }

    // 2. 도로 · 정착지 · 도시 · 기사 · 도적 · 해적 · 클릭 앵커 리빌드
    const piecesSig = [
      edges.map((e) => `${e.id}:${get(e, "owner_seat_no", "ownerSeatNo", 0)}:${get(e, "ship_owner_seat_no", "shipOwnerSeatNo", 0)}:${Number(e.id) === Number(selectedEdgeId)}`).join(","),
      vertices.map((v) => `${v.id}:${get(v, "owner_seat_no", "ownerSeatNo", 0)}:${get(v, "building_type", "buildingType", "")}:${get(v, "knight_owner_seat_no", "knightOwnerSeatNo", 0)}:${Number(v.id) === Number(selectedVertexId)}`).join(","),
      `${robberHexId}:${pirateHexId}`,
    ].join("#");

    if (piecesSig !== this.lastPiecesSig) {
      this.lastPiecesSig = piecesSig;
      this.clearGroup(this.piecesGroup);
      this.selectableRings = [];

      // 변(도로 & 배 & 선택 앵커)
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
          const col = colorBySeat.get(owner || shipOwner) || "#f8fafc";
          const road = new Mesh(
            new BoxGeometry(len, 0.14, 0.16),
            new MeshStandardMaterial({
              color: col,
              roughness: 0.35,
              emissive: selected ? "#fbbf24" : "#000000",
              emissiveIntensity: selected ? 0.5 : 0,
            }),
          );
          road.position.set(pMid.x, 0.56, pMid.z);
          road.rotation.y = -angle;
          road.castShadow = true;
          road.userData = { pickType: "edge", id: Number(edge.id) };
          this.piecesGroup.add(road);
        } else {
          // 빈 변 터치 히트 노드
          const node = new Mesh(
            new BoxGeometry(0.32, 0.08, 0.16),
            new MeshStandardMaterial({
              color: selected ? "#fbbf24" : "#cbd5e1",
              transparent: true,
              opacity: selected ? 0.95 : 0.42,
              emissive: selected ? "#f59e0b" : "#000000",
              emissiveIntensity: selected ? 0.6 : 0,
            }),
          );
          node.position.set(pMid.x, 0.52, pMid.z);
          node.rotation.y = -angle;
          node.userData = { pickType: "edge", id: Number(edge.id) };
          this.piecesGroup.add(node);
        }
      });

      // 정점(정착지 · 도시 · 기사 · 선택 앵커)
      vertices.forEach((vertex) => {
        const owner = Number(get(vertex, "owner_seat_no", "ownerSeatNo", 0));
        const bType = String(get(vertex, "building_type", "buildingType", "")).toUpperCase();
        const knightOwner = Number(get(vertex, "knight_owner_seat_no", "knightOwnerSeatNo", 0));
        const selected = Number(vertex.id) === Number(selectedVertexId);
        const pos = toWorld(vertex.x, vertex.y);

        if (owner) {
          const col = colorBySeat.get(owner) || "#f8fafc";
          const mat = new MeshStandardMaterial({
            color: col,
            roughness: 0.32,
            metalness: 0.12,
            emissive: selected ? "#fbbf24" : "#000000",
            emissiveIntensity: selected ? 0.45 : 0,
          });
          const g = new Group();
          g.position.set(pos.x, 0.52, pos.z);

          if (bType === "CITY") {
            const base = new Mesh(new BoxGeometry(0.46, 0.36, 0.34), mat);
            base.position.y = 0.18;
            const tower = new Mesh(new BoxGeometry(0.24, 0.62, 0.24), mat);
            tower.position.set(-0.1, 0.31, 0);
            const roof = new Mesh(new ConeGeometry(0.2, 0.24, 4), mat);
            roof.position.set(-0.1, 0.72, 0);
            roof.rotation.y = Math.PI / 4;
            [base, tower, roof].forEach((m) => {
              m.castShadow = true;
              m.userData = { pickType: "vertex", id: Number(vertex.id) };
              g.add(m);
            });
          } else {
            const body = new Mesh(new BoxGeometry(0.34, 0.28, 0.32), mat);
            body.position.y = 0.14;
            const roof = new Mesh(new ConeGeometry(0.27, 0.24, 4), mat);
            roof.position.y = 0.38;
            roof.rotation.y = Math.PI / 4;
            [body, roof].forEach((m) => {
              m.castShadow = true;
              m.userData = { pickType: "vertex", id: Number(vertex.id) };
              g.add(m);
            });
          }
          this.piecesGroup.add(g);
        } else {
          const node = new Mesh(
            new CylinderGeometry(selected ? 0.24 : 0.16, selected ? 0.24 : 0.16, 0.12, 14),
            new MeshStandardMaterial({
              color: selected ? "#fbbf24" : "#ffffff",
              emissive: selected ? "#f59e0b" : "#000000",
              emissiveIntensity: selected ? 0.65 : 0,
              roughness: 0.4,
            }),
          );
          node.position.set(pos.x, 0.54, pos.z);
          node.userData = { pickType: "vertex", id: Number(vertex.id) };
          this.piecesGroup.add(node);
        }

        if (selected) {
          const ring = new Mesh(
            new RingGeometry(0.28, 0.4, 24),
            new MeshBasicMaterial({ color: "#fde047", transparent: true, opacity: 0.92, side: 2 }),
          );
          ring.rotation.x = -Math.PI / 2;
          ring.position.set(pos.x, 0.62, pos.z);
          this.piecesGroup.add(ring);
          this.selectableRings.push(ring);
        }

        if (knightOwner) {
          const kCol = colorBySeat.get(knightOwner) || "#f8fafc";
          const pawn = new Mesh(
            new CylinderGeometry(0.12, 0.18, 0.5, 10),
            new MeshStandardMaterial({ color: kCol, metalness: 0.45, roughness: 0.35 }),
          );
          pawn.position.set(pos.x, 0.85, pos.z);
          pawn.castShadow = true;
          pawn.userData = { pickType: "vertex", id: Number(vertex.id) };
          this.piecesGroup.add(pawn);
        }
      });

      // 도적 / 해적 말
      const robberHex = hexes.find((h) => Number(h.id) === Number(robberHexId));
      if (robberHex) {
        const pos = toWorld(robberHex.x, robberHex.y);
        const robberGroup = new Group();
        const darkMat = new MeshStandardMaterial({ color: "#1e293b", roughness: 0.4, metalness: 0.3 });
        const body = new Mesh(new CylinderGeometry(0.14, 0.24, 0.56, 12), darkMat);
        body.position.y = 0.28;
        const head = new Mesh(new SphereGeometry(0.18, 12, 10), darkMat);
        head.position.y = 0.64;
        const aura = new Mesh(
          new RingGeometry(0.32, 0.44, 20),
          new MeshBasicMaterial({ color: "#ef4444", transparent: true, opacity: 0.78, side: 2 }),
        );
        aura.rotation.x = -Math.PI / 2;
        aura.position.y = 0.04;
        robberGroup.add(body, head, aura);
        robberGroup.position.set(pos.x + 0.42, 0.54, pos.z + 0.35);
        this.piecesGroup.add(robberGroup);
      }

      const pirateHex = hexes.find((h) => Number(h.id) === Number(pirateHexId));
      if (pirateHex) {
        const pos = toWorld(pirateHex.x, pirateHex.y);
        const ship = new Mesh(
          new BoxGeometry(0.54, 0.22, 0.26),
          new MeshStandardMaterial({ color: "#0f172a", roughness: 0.5 }),
        );
        ship.position.set(pos.x, 0.32, pos.z);
        this.piecesGroup.add(ship);
      }

      this.runtime.setPickTargets([this.piecesGroup, this.boardGroup]);
    }

    // 3. 3D 주사위 & 수확 버스트
    const d1 = Number(die1 || 0);
    const d2 = Number(die2 || 0);
    const rollSig = `${lastRoll}:${d1}:${d2}`;
    if (rollSig !== this.lastRollSig && Number(lastRoll) > 0) {
      this.lastRollSig = rollSig;
      const v1 = d1 || Math.max(1, Math.min(6, Math.floor(lastRoll / 2)));
      const v2 = d2 || Math.max(1, Math.min(6, lastRoll - v1));
      this.diceKit.syncDice(
        [
          { value: v1, x: -0.78, y: 0.48, z: 5.25, yaw: -0.18 },
          { value: v2, x: 0.78, y: 0.48, z: 5.15, yaw: 0.22, bodyColor: "#fef08a", redPipColor: "#dc2626" },
        ],
        { rollKey: rollSig, startFrom: { x: 0, y: 3.6, z: 7.6 } },
      );

      this.hexEntries
        .filter((e) => e.numberToken === Number(lastRoll) && e.id !== Number(robberHexId))
        .forEach((entry) => {
          this.vfx.emitRing({ x: entry.pos.x, y: entry.height + 0.1, z: entry.pos.z, color: "#fde047", maxScale: 2.8 });
          this.vfx.emitBurst({ x: entry.pos.x, y: entry.height + 0.35, z: entry.pos.z, color: "#fbbf24", count: 8, speed: 1.4 });
        });
    }

    // 항구 투영 데이터 보관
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
    this.oceanMesh.position.y = -0.22 + Math.sin(elapsed * 1.6) * 0.035;
    this.selectableRings.forEach((ring) => {
      const s = 1 + Math.sin(elapsed * 5.2) * 0.14;
      ring.scale.setScalar(s);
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
    this.vfx.dispose();
    this.diceKit.dispose();
    this.runtime.dispose();
  }
}
