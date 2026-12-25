import {
  BoxGeometry,
  ConeGeometry,
  CylinderGeometry,
  Group,
  Mesh,
  MeshBasicMaterial,
  MeshStandardMaterial,
  OctahedronGeometry,
  RingGeometry,
} from "three";
import {
  createMarbleTexture,
  createThreeStageRuntime,
  createThreeVfxKit,
} from "../../shared/three3d/index.js";

const get = (obj, snake, camel, fallback = undefined) => obj?.[camel] ?? obj?.[snake] ?? fallback;

const DISTRICT_COLORS = {
  YELLOW: { base: "#fde68a", roof: "#d97706" },
  BLUE: { base: "#bfdbfe", roof: "#1d4ed8" },
  GREEN: { base: "#bbf7d0", roof: "#059669" },
  RED: { base: "#fecdd3", roof: "#dc2626" },
  PURPLE: { base: "#e9d5ff", roof: "#7e22ce" },
};

const buildDistrictMiniature = (colorKey, cost = 2) => {
  const pal = DISTRICT_COLORS[String(colorKey || "").toUpperCase()] || DISTRICT_COLORS.GREEN;
  const g = new Group();
  const hScale = 0.72 + Math.min(6, Math.max(1, Number(cost || 2))) * 0.14;
  const baseMat = new MeshStandardMaterial({ color: pal.base, roughness: 0.55 });
  const roofMat = new MeshStandardMaterial({
    color: pal.roof,
    roughness: 0.35,
    metalness: colorKey === "YELLOW" || colorKey === "PURPLE" ? 0.55 : 0.15,
  });

  if (colorKey === "YELLOW") {
    const body = new Mesh(new CylinderGeometry(0.22, 0.26, 0.42 * hScale, 8), baseMat);
    body.position.y = 0.21 * hScale;
    const spire = new Mesh(new ConeGeometry(0.24, 0.42 * hScale, 8), roofMat);
    spire.position.y = 0.62 * hScale;
    body.castShadow = true;
    spire.castShadow = true;
    g.add(body, spire);
  } else if (colorKey === "BLUE") {
    const nave = new Mesh(new BoxGeometry(0.42, 0.36 * hScale, 0.28), baseMat);
    nave.position.y = 0.18 * hScale;
    const tower = new Mesh(new BoxGeometry(0.16, 0.64 * hScale, 0.16), roofMat);
    tower.position.set(0.11, 0.32 * hScale, 0);
    nave.castShadow = true;
    tower.castShadow = true;
    g.add(nave, tower);
  } else if (colorKey === "RED") {
    const keep = new Mesh(new BoxGeometry(0.44, 0.46 * hScale, 0.44), roofMat);
    keep.position.y = 0.23 * hScale;
    const parapet = new Mesh(new BoxGeometry(0.5, 0.1, 0.5), baseMat);
    parapet.position.y = 0.48 * hScale;
    keep.castShadow = true;
    g.add(keep, parapet);
  } else if (colorKey === "PURPLE") {
    const tower = new Mesh(new CylinderGeometry(0.16, 0.24, 0.64 * hScale, 6), roofMat);
    tower.position.y = 0.32 * hScale;
    const crystal = new Mesh(
      new OctahedronGeometry(0.16, 0),
      new MeshStandardMaterial({
        color: "#e879f9",
        emissive: "#a855f7",
        emissiveIntensity: 0.7,
        metalness: 0.4,
        roughness: 0.2,
      }),
    );
    crystal.position.y = 0.78 * hScale;
    tower.castShadow = true;
    g.add(tower, crystal);
  } else {
    const hall = new Mesh(new BoxGeometry(0.46, 0.3 * hScale, 0.34), baseMat);
    hall.position.y = 0.15 * hScale;
    const roof = new Mesh(new ConeGeometry(0.34, 0.28 * hScale, 4), roofMat);
    roof.position.y = 0.42 * hScale;
    roof.rotation.y = Math.PI / 4;
    hall.castShadow = true;
    roof.castShadow = true;
    g.add(hall, roof);
  }
  return g;
};

/**
 * 시티델(Citadels) Pure Three.js 3D 중세 미니어처 도시 스카이라인 엔진.
 */
export class CitadelsSceneEngine {
  constructor(canvas, { onProjectLabels = null, onContextLost = null } = {}) {
    this.onProjectLabels = onProjectLabels;

    this.citiesGroup = new Group();
    this.vfx = createThreeVfxKit();

    this.lastSig = "";
    this.lastDarkMode = null;
    this.lastLabelEmitMs = 0;
    this.cityAnchors = [];
    this.crownMesh = null;
    this.activeRings = [];
    this.prevCityCounts = new Map();

    this.runtime = createThreeStageRuntime(canvas, {
      fov: 34,
      fitWidth: 5.4,
      fitDepth: 5.0,
      fitHeight: 1.1,
      minDistance: 9.2,
      defaultTheta: 0,
      defaultPhi: 0.68,
      topPhi: 0.24,
      target: [0, 0.32, 0],
      shadowExtent: 10,
      onUpdate: (dt, elapsed) => this.update(dt, elapsed),
      onContextLost,
    });

    this.buildHarborBase();
    this.runtime.scene.add(this.citiesGroup, this.vfx.root);
    this.applyTheme(true);
  }

  buildHarborBase() {
    const sea = new Mesh(
      new CylinderGeometry(24, 24, 0.34, 48),
      new MeshStandardMaterial({ color: "#0f2942", roughness: 0.32, metalness: 0.2 }),
    );
    sea.position.y = -0.22;
    sea.receiveShadow = true;

    const plaza = new Mesh(
      new CylinderGeometry(1.4, 1.65, 0.24, 24),
      new MeshStandardMaterial({
        map: createMarbleTexture({ base: "#334155", vein: "rgba(251,191,36,0.22)", soft: "#1e293b" }),
        roughness: 0.5,
      }),
    );
    plaza.position.y = 0.02;
    plaza.receiveShadow = true;

    this.runtime.scene.add(sea, plaza);
  }

  applyTheme(darkMode) {
    if (this.lastDarkMode === darkMode) return;
    this.lastDarkMode = darkMode;
    this.runtime.setLightingPreset({
      bg: darkMode ? "#060b16" : "#172554",
      hemiTop: "#fef3c7",
      hemiBottom: "#0f172a",
      hemiIntensity: darkMode ? 0.8 : 1.0,
      keyColor: "#fffbeb",
      keyIntensity: 1.48,
      rimColor: "#f59e0b",
      rimIntensity: 0.55,
    });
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

  syncState({
    citadelsPlayers = [],
    activeSeatNo = 0,
    crownSeatNo = 0,
    mySeatNo = 0,
    darkMode = true,
  }) {
    this.applyTheme(darkMode);

    const sig = [
      activeSeatNo,
      crownSeatNo,
      citadelsPlayers
        .map((p) => {
          const seat = Number(get(p, "seat_no", "seatNo", 0));
          const city = Array.isArray(get(p, "city", "city", [])) ? get(p, "city", "city", []) : [];
          return `${seat}:${get(p, "gold", "gold", 0)}:${city.map((c) => `${get(c, "color", "color", "")}-${get(c, "cost", "cost", 1)}`).join(",")}`;
        })
        .join("|"),
    ].join("#");

    if (sig === this.lastSig) return;
    this.lastSig = sig;

    this.clearGroup(this.citiesGroup);
    this.cityAnchors = [];
    this.activeRings = [];
    this.crownMesh = null;

    const count = Math.max(1, citadelsPlayers.length);
    const orbitRadius = count <= 4 ? 3.9 : 4.65;
    const islandRadius = count <= 4 ? 1.85 : 1.55;
    const coinGeo = new CylinderGeometry(0.18, 0.18, 0.08, 14);
    const coinMat = new MeshStandardMaterial({ color: "#fbbf24", metalness: 0.88, roughness: 0.2 });

    citadelsPlayers.forEach((player, idx) => {
      const seatNo = Number(get(player, "seat_no", "seatNo", idx + 1));
      const gold = Number(get(player, "gold", "gold", 0));
      const city = Array.isArray(get(player, "city", "city", [])) ? get(player, "city", "city", []) : [];
      const isActive = seatNo === Number(activeSeatNo);
      const isCrown = seatNo === Number(crownSeatNo);
      const isMe = seatNo === Number(mySeatNo);

      const angle = Math.PI / 2 + (idx / count) * Math.PI * 2;
      const cx = Math.cos(angle) * orbitRadius;
      const cz = Math.sin(angle) * orbitRadius;

      const island = new Mesh(
        new CylinderGeometry(islandRadius, islandRadius * 1.08, 0.34, 24),
        new MeshStandardMaterial({
          color: isMe ? "#334155" : "#475569",
          roughness: 0.72,
          emissive: isActive ? "#d97706" : "#000000",
          emissiveIntensity: isActive ? 0.24 : 0,
        }),
      );
      island.position.set(cx, 0.08, cz);
      island.receiveShadow = true;
      island.castShadow = true;
      this.citiesGroup.add(island);

      // 건설된 구역 미니어처 건물 배치
      city.slice(0, 8).forEach((card, bIdx) => {
        const bAngle = (bIdx / Math.max(1, Math.min(8, city.length))) * Math.PI * 2;
        const bDist = city.length === 1 ? 0 : islandRadius * 0.56;
        const bx = cx + Math.cos(bAngle) * bDist;
        const bz = cz + Math.sin(bAngle) * bDist;
        const building = buildDistrictMiniature(
          get(card, "color", "color", "GREEN"),
          get(card, "cost", "cost", 2),
        );
        building.position.set(bx, 0.25, bz);
        building.scale.setScalar(1.42);
        this.citiesGroup.add(building);
      });

      const prevCount = this.prevCityCounts.get(seatNo);
      if (prevCount !== undefined && city.length > prevCount) {
        this.vfx.emitRing({ x: cx, y: 0.3, z: cz, color: "#fde047", maxScale: 3.2 });
        this.vfx.emitBurst({ x: cx, y: 0.75, z: cz, color: "#fbbf24", count: 14 });
      }
      this.prevCityCounts.set(seatNo, city.length);

      // 금화 스택
      const visibleGold = Math.min(10, Math.max(0, gold));
      for (let gIdx = 0; gIdx < visibleGold; gIdx += 1) {
        const coin = new Mesh(coinGeo.clone(), coinMat);
        coin.position.set(cx + islandRadius * 0.74, 0.28 + gIdx * 0.068, cz);
        this.citiesGroup.add(coin);
      }

      // 왕관 소유자 황금 왕관
      if (isCrown) {
        const crown = new Mesh(
          new ConeGeometry(0.28, 0.38, 6),
          new MeshStandardMaterial({
            color: "#fde047",
            emissive: "#f59e0b",
            emissiveIntensity: 0.55,
            metalness: 0.9,
            roughness: 0.16,
          }),
        );
        crown.position.set(cx, 1.55, cz);
        this.citiesGroup.add(crown);
        this.crownMesh = crown;
      }

      if (isActive) {
        const ring = new Mesh(
          new RingGeometry(islandRadius + 0.08, islandRadius + 0.24, 32),
          new MeshBasicMaterial({ color: "#fde047", transparent: true, opacity: 0.9, side: 2 }),
        );
        ring.rotation.x = -Math.PI / 2;
        ring.position.set(cx, 0.12, cz);
        this.citiesGroup.add(ring);
        this.activeRings.push(ring);
      }

      this.cityAnchors.push({ seatNo, x: cx, z: cz, gold, districtCount: city.length, isActive, isCrown, isMe });
    });

    coinGeo.dispose();
  }

  update(dt, elapsed) {
    if (this.crownMesh) {
      this.crownMesh.rotation.y += dt * 1.5;
      this.crownMesh.position.y = 1.55 + Math.sin(elapsed * 2.8) * 0.08;
    }
    this.activeRings.forEach((r) => r.scale.setScalar(1 + Math.sin(elapsed * 4.5) * 0.06));
    this.vfx.update(dt);

    const now = performance.now();
    if (this.onProjectLabels && now - this.lastLabelEmitMs > 95) {
      this.lastLabelEmitMs = now;
      const cities = this.cityAnchors.map((c) => ({
        ...c,
        ...this.runtime.projectWorldToPct(c.x, 1.25, c.z),
      }));
      this.onProjectLabels({ cities });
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
    this.runtime.dispose();
  }
}
