import {
  BoxGeometry,
  ConeGeometry,
  CylinderGeometry,
  Group,
  Mesh,
  MeshBasicMaterial,
  MeshStandardMaterial,
  RingGeometry,
} from "three";
import {
  createCardFaceTexture,
  createFeltTexture,
  createThreeStageRuntime,
  createThreeVfxKit,
  createWoodTexture,
} from "../../shared/three3d/index.js";

/**
 * 달무티(Dalmuti) Pure Three.js 3D 중세 왕실 연회 테이블 엔진.
 */
export class DalmutiSceneEngine {
  constructor(canvas, { onProjectLabels = null, onContextLost = null } = {}) {
    this.onProjectLabels = onProjectLabels;

    this.trickGroup = new Group();
    this.seatsGroup = new Group();
    this.vfx = createThreeVfxKit();

    this.lastTrickSig = "";
    this.lastSeatsSig = "";
    this.lastDarkMode = null;
    this.lastLabelEmitMs = 0;
    this.seatAnchors = [];
    this.crownMesh = null;
    this.activeRings = [];

    this.runtime = createThreeStageRuntime(canvas, {
      fov: 34,
      fitWidth: 4.8,
      fitDepth: 4.5,
      fitHeight: 0.9,
      minDistance: 8.6,
      defaultTheta: 0,
      defaultPhi: 0.72,
      topPhi: 0.26,
      target: [0, 0.22, 0],
      shadowExtent: 9,
      onUpdate: (dt, elapsed) => this.update(dt, elapsed),
      onContextLost,
    });

    this.buildBanquetTable();
    this.runtime.scene.add(this.trickGroup, this.seatsGroup, this.vfx.root);
    this.applyTheme(true);
  }

  buildBanquetTable() {
    const woodMat = new MeshStandardMaterial({
      map: createWoodTexture({ base: "#522b18", grain: "#32170a", highlight: "#723f24" }),
      roughness: 0.56,
    });
    const table = new Mesh(new CylinderGeometry(5.2, 5.4, 0.42, 48), woodMat);
    table.position.y = -0.21;
    table.receiveShadow = true;

    // 중앙 왕실 벨벳 러너
    const runner = new Mesh(
      new CylinderGeometry(2.6, 2.6, 0.05, 36),
      new MeshStandardMaterial({
        map: createFeltTexture({ base: "#581c87", edge: "#3b0764" }),
        roughness: 0.85,
      }),
    );
    runner.position.y = 0.025;
    runner.receiveShadow = true;

    this.runtime.scene.add(table, runner);
  }

  applyTheme(darkMode) {
    if (this.lastDarkMode === darkMode) return;
    this.lastDarkMode = darkMode;
    this.runtime.setLightingPreset({
      bg: darkMode ? "#0d0718" : "#1e1b4b",
      hemiTop: "#fde68a",
      hemiBottom: "#2e1065",
      hemiIntensity: darkMode ? 0.82 : 0.98,
      keyColor: "#fff7ed",
      keyIntensity: 1.44,
      rimColor: "#c084fc",
      rimIntensity: 0.58,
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
    currentTrickRank = 0,
    currentTrickCount = 0,
    currentTrickName = "",
    turnOrderSeatNos = [],
    activeSeatNo = 0,
    mySeatNo = 0,
    handCountBySeat = {},
    darkMode = true,
  }) {
    this.applyTheme(darkMode);

    // 1. 중앙 3D 트릭 카드 부채꼴 스택
    const trickSig = `${currentTrickRank}:${currentTrickCount}:${currentTrickName}`;
    if (trickSig !== this.lastTrickSig) {
      const changed = this.lastTrickSig !== "";
      this.lastTrickSig = trickSig;
      this.clearGroup(this.trickGroup);

      if (currentTrickRank > 0 && currentTrickCount > 0) {
        const isHigh = currentTrickRank <= 4;
        const isJester = currentTrickRank === 13;
        const cardTex = createCardFaceTexture({
          topLeft: `No.${currentTrickRank}`,
          centerMain: String(currentTrickRank),
          centerSub: currentTrickName || `${currentTrickRank}계급`,
          footer: `${currentTrickCount}장 제출`,
          bg: isJester ? "#312e81" : isHigh ? "#fffbeb" : "#f8fafc",
          bgBottom: isJester ? "#1e1b4b" : isHigh ? "#fef3c7" : "#e2e8f0",
          border: isHigh || isJester ? "#f59e0b" : "#64748b",
          ink: isJester ? "#fef08a" : "#1e293b",
          accent: isHigh ? "#b45309" : isJester ? "#fbbf24" : "#0f766e",
        });
        const sideMat = new MeshStandardMaterial({ color: "#e2e8f0" });
        const topMat = new MeshStandardMaterial({ map: cardTex, roughness: 0.28 });

        const visible = Math.min(8, currentTrickCount);
        const geo = new BoxGeometry(1.42, 0.055, 1.98);
        for (let i = 0; i < visible; i += 1) {
          const spread = visible === 1 ? 0 : (i - (visible - 1) / 2);
          const mesh = new Mesh(geo.clone(), [sideMat, sideMat, topMat, sideMat, sideMat, sideMat]);
          mesh.position.set(spread * 0.42, 0.08 + i * 0.052, Math.abs(spread) * 0.08);
          mesh.rotation.y = -spread * 0.16;
          mesh.castShadow = true;
          this.trickGroup.add(mesh);
        }
        geo.dispose();

        if (changed) {
          this.vfx.emitRing({ x: 0, y: 0.1, z: 0, color: "#fbbf24", maxScale: 3.1 });
          this.vfx.emitBurst({ x: 0, y: 0.5, z: 0, color: "#fde047", count: 12 });
        }
      }
    }

    // 2. 원형 계급 좌석 (1위 대 달무티 왕관 ~ 최하위 농노)
    const seatsSig = [
      turnOrderSeatNos.join(","),
      activeSeatNo,
      Object.entries(handCountBySeat)
        .map(([k, v]) => `${k}=${v}`)
        .sort()
        .join(","),
    ].join("|");

    if (seatsSig !== this.lastSeatsSig) {
      this.lastSeatsSig = seatsSig;
      this.clearGroup(this.seatsGroup);
      this.seatAnchors = [];
      this.activeRings = [];
      this.crownMesh = null;

      const list = turnOrderSeatNos.length > 0 ? turnOrderSeatNos : [1, 2, 3, 4];
      const count = list.length;

      list.forEach((rawSeat, idx) => {
        const seatNo = Number(rawSeat);
        const angle = -Math.PI / 2 + (idx / count) * Math.PI * 2;
        const sx = Math.cos(angle) * 3.95;
        const sz = Math.sin(angle) * 3.95;
        const cardsLeft = Number(handCountBySeat[seatNo] ?? 0);
        const isActive = seatNo === Number(activeSeatNo);
        const isMe = seatNo === Number(mySeatNo);
        const isTop = idx === 0;
        const isOut = cardsLeft === 0 && Object.keys(handCountBySeat).length > 0;

        const baseColor = isTop ? "#f59e0b" : isMe ? "#38bdf8" : isOut ? "#10b981" : "#64748b";
        const pedestal = new Mesh(
          new CylinderGeometry(0.46, 0.54, isTop ? 0.42 : 0.24, 16),
          new MeshStandardMaterial({ color: baseColor, metalness: isTop ? 0.72 : 0.25, roughness: 0.35 }),
        );
        pedestal.position.set(sx, isTop ? 0.21 : 0.12, sz);
        pedestal.castShadow = true;
        this.seatsGroup.add(pedestal);

        if (isTop) {
          const crown = new Mesh(
            new ConeGeometry(0.28, 0.36, 6),
            new MeshStandardMaterial({
              color: "#fde047",
              emissive: "#d97706",
              emissiveIntensity: 0.4,
              metalness: 0.9,
              roughness: 0.18,
            }),
          );
          crown.position.set(sx, 0.68, sz);
          this.seatsGroup.add(crown);
          this.crownMesh = crown;
        }

        if (isActive) {
          const ring = new Mesh(
            new RingGeometry(0.62, 0.8, 24),
            new MeshBasicMaterial({ color: "#fde047", transparent: true, opacity: 0.92, side: 2 }),
          );
          ring.rotation.x = -Math.PI / 2;
          ring.position.set(sx, 0.05, sz);
          this.seatsGroup.add(ring);
          this.activeRings.push(ring);
        }

        this.seatAnchors.push({ seatNo, rankOrder: idx + 1, x: sx, z: sz, cardsLeft, isActive, isMe, isOut });
      });
    }
  }

  update(dt, elapsed) {
    if (this.crownMesh) {
      this.crownMesh.rotation.y += dt * 1.4;
      this.crownMesh.position.y = 0.68 + Math.sin(elapsed * 2.6) * 0.06;
    }
    this.activeRings.forEach((r) => r.scale.setScalar(1 + Math.sin(elapsed * 5) * 0.13));
    this.vfx.update(dt);

    const now = performance.now();
    if (this.onProjectLabels && now - this.lastLabelEmitMs > 95) {
      this.lastLabelEmitMs = now;
      const seats = this.seatAnchors.map((s) => ({
        ...s,
        ...this.runtime.projectWorldToPct(s.x, 0.95, s.z),
      }));
      this.onProjectLabels({ seats });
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
