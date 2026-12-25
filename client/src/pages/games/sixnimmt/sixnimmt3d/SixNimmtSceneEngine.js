import {
  BoxGeometry,
  CylinderGeometry,
  Group,
  Mesh,
  MeshStandardMaterial,
} from "three";
import {
  createCardFaceTexture,
  createThreeStageRuntime,
  createThreeVfxKit,
  createWoodTexture,
} from "../../shared/three3d/index.js";

const getField = (obj, snake, camel, fallback) => obj?.[camel] ?? obj?.[snake] ?? fallback;

const ROW_Z = [-3.3, -1.1, 1.1, 3.3];
const SLOT_X = [-3.6, -1.8, 0, 1.8, 3.6];

/**
 * 6 nimmt!(젝스님트) Pure Three.js 3D 알파인 우드 카드 레일 엔진.
 */
export class SixNimmtSceneEngine {
  constructor(canvas, { onChooseRow = null, onProjectLabels = null, onContextLost = null } = {}) {
    this.onChooseRow = onChooseRow;
    this.onProjectLabels = onProjectLabels;

    this.lanes = [];
    this.cardsGroup = new Group();
    this.vfx = createThreeVfxKit();

    this.lastCardsSig = "";
    this.lastBustRow = -1;
    this.lastDarkMode = null;
    this.lastLabelEmitMs = 0;
    this.laneMeta = [];

    this.runtime = createThreeStageRuntime(canvas, {
      fov: 34,
      fitWidth: 5.6,
      fitDepth: 4.5,
      fitHeight: 0.7,
      minDistance: 8.8,
      defaultTheta: 0,
      defaultPhi: 0.64,
      topPhi: 0.2,
      target: [-0.25, 0.15, 0],
      shadowExtent: 10,
      onUpdate: (dt, elapsed) => this.update(dt, elapsed),
      onPick: (hits) => this.handlePick(hits),
      onContextLost,
    });

    this.buildLodgeBoard();
    this.runtime.scene.add(this.cardsGroup, this.vfx.root);
    this.applyTheme(false);
  }

  buildLodgeBoard() {
    const woodMat = new MeshStandardMaterial({
      map: createWoodTexture({ base: "#6c4327", grain: "#452714", highlight: "#8c5c3a", repeatX: 4, repeatY: 4 }),
      roughness: 0.62,
    });
    const table = new Mesh(new BoxGeometry(24, 0.42, 18), woodMat);
    table.position.y = -0.21;
    table.receiveShadow = true;
    this.runtime.scene.add(table);

    const pickables = [];

    ROW_Z.forEach((z, rowIndex) => {
      const laneMat = new MeshStandardMaterial({
        color: "#2b1b12",
        roughness: 0.75,
        emissive: "#000000",
        emissiveIntensity: 0,
      });
      const laneRail = new Mesh(new BoxGeometry(10.2, 0.12, 1.82), laneMat);
      laneRail.position.set(0, 0.06, z);
      laneRail.receiveShadow = true;
      laneRail.userData = { rowIndex };
      pickables.push(laneRail);

      // 6번째 위험 경고 토템
      const totemMat = new MeshStandardMaterial({
        color: "#dc2626",
        emissive: "#991b1b",
        emissiveIntensity: 0.35,
        roughness: 0.3,
      });
      const totem = new Mesh(new CylinderGeometry(0.24, 0.32, 0.56, 8), totemMat);
      totem.position.set(4.95, 0.34, z);
      totem.castShadow = true;
      totem.userData = { rowIndex };
      pickables.push(totem);

      this.runtime.scene.add(laneRail, totem);
      this.lanes.push({ rowIndex, z, laneRail, laneMat, totem, totemMat });
    });

    this.runtime.setPickTargets(pickables);
  }

  applyTheme(darkMode) {
    if (this.lastDarkMode === darkMode) return;
    this.lastDarkMode = darkMode;
    this.runtime.setLightingPreset({
      bg: darkMode ? "#120c08" : "#291c14",
      hemiTop: "#fef3c7",
      hemiBottom: "#291c14",
      hemiIntensity: darkMode ? 0.8 : 1.0,
      keyColor: "#fffbeb",
      keyIntensity: 1.44,
      rimColor: "#f97316",
      rimIntensity: 0.52,
    });
  }

  handlePick(hits) {
    if (!hits || !hits.length) return;
    const rowIndex = hits[0].object?.userData?.rowIndex;
    if (rowIndex !== undefined && this.needsRowChoice) {
      this.onChooseRow?.(Number(rowIndex));
    }
  }

  clearCards() {
    while (this.cardsGroup.children.length > 0) {
      const child = this.cardsGroup.children[0];
      this.cardsGroup.remove(child);
      if (child.geometry) child.geometry.dispose();
      if (child.material) {
        const mats = Array.isArray(child.material) ? child.material : [child.material];
        mats.forEach((m) => m.dispose?.());
      }
    }
  }

  syncState({
    boardRows = [],
    needsRowChoice = false,
    recommendedRowIndex = -1,
    selectedRowIndex = -1,
    bustRowIndex = -1,
    darkMode = false,
  }) {
    this.applyTheme(darkMode);
    this.needsRowChoice = Boolean(needsRowChoice);

    this.laneMeta = [];
    this.lanes.forEach((lane) => {
      const row = boardRows[lane.rowIndex];
      const cards = Array.isArray(row?.cards) ? row.cards : [];
      const penalty = cards.reduce((s, c) => s + (Number(getField(c, "bulls", "bulls", 1)) || 1), 0);
      const isFull = cards.length >= 5;
      const isRec = needsRowChoice && recommendedRowIndex === lane.rowIndex;
      const isTarget = selectedRowIndex === lane.rowIndex;

      lane.laneMat.emissive.set(
        isRec ? "#10b981" : isFull ? "#e11d48" : isTarget ? "#f59e0b" : "#000000",
      );
      lane.laneMat.emissiveIntensity = isRec ? 0.42 : isFull ? 0.3 : isTarget ? 0.26 : 0;
      lane.totemMat.emissiveIntensity = isFull ? 0.95 : 0.28;

      this.laneMeta.push({
        rowIndex: lane.rowIndex,
        z: lane.z,
        count: cards.length,
        penalty,
        isFull,
        isRec,
      });
    });

    if (bustRowIndex >= 0 && bustRowIndex !== this.lastBustRow) {
      this.lastBustRow = bustRowIndex;
      const z = ROW_Z[bustRowIndex] ?? 0;
      this.vfx.emitRing({ x: 0, y: 0.2, z, color: "#f43f5e", maxScale: 4.0 });
      this.vfx.emitBurst({ x: 1.5, y: 0.5, z, color: "#fb7185", count: 16 });
    } else if (bustRowIndex < 0) {
      this.lastBustRow = -1;
    }

    const sig = boardRows
      .map((r) => (Array.isArray(r?.cards) ? r.cards.map((c) => `${getField(c, "value", "value", 0)}:${getField(c, "bulls", "bulls", 1)}`).join(",") : ""))
      .join("|");

    if (sig !== this.lastCardsSig) {
      this.lastCardsSig = sig;
      this.clearCards();

      const cardGeo = new BoxGeometry(1.54, 0.1, 1.64);
      const sideMat = new MeshStandardMaterial({ color: "#fef3c7", roughness: 0.5 });

      boardRows.forEach((row, rIdx) => {
        const cards = Array.isArray(row?.cards) ? row.cards : [];
        const z = ROW_Z[rIdx] ?? 0;
        cards.slice(0, 5).forEach((card, cIdx) => {
          const val = Number(getField(card, "value", "value", 0));
          const bulls = Math.max(1, Number(getField(card, "bulls", "bulls", 1)));
          const isTail = cIdx === cards.length - 1;
          const border = bulls >= 7 ? "#f59e0b" : bulls >= 5 ? "#e11d48" : bulls >= 3 ? "#0284c7" : "#92400e";
          const tex = createCardFaceTexture({
            topLeft: `🐮${bulls}`,
            centerMain: String(val),
            footer: `${bulls}벌점`,
            bg: bulls >= 7 ? "#fef3c7" : bulls >= 5 ? "#fff1f2" : "#ffffff",
            bgBottom: bulls >= 7 ? "#fde68a" : "#f1f5f9",
            border,
            ink: "#0f172a",
            accent: border,
          });
          const topMat = new MeshStandardMaterial({
            map: tex,
            roughness: 0.28,
            emissive: isTail ? "#f59e0b" : "#000000",
            emissiveIntensity: isTail ? 0.14 : 0,
          });
          const mesh = new Mesh(cardGeo.clone(), [sideMat, sideMat, topMat, sideMat, sideMat, sideMat]);
          mesh.position.set(SLOT_X[cIdx], 0.17, z);
          mesh.castShadow = true;
          mesh.userData = { rowIndex: rIdx };
          this.cardsGroup.add(mesh);
        });
      });

      cardGeo.dispose();
    }
  }

  update(dt, elapsed) {
    this.lanes.forEach((lane) => {
      const meta = this.laneMeta[lane.rowIndex];
      if (meta?.isFull) {
        lane.totem.scale.setScalar(1 + Math.sin(elapsed * 6) * 0.12);
      } else {
        lane.totem.scale.setScalar(1);
      }
    });
    this.vfx.update(dt);

    const now = performance.now();
    if (this.onProjectLabels && now - this.lastLabelEmitMs > 95) {
      this.lastLabelEmitMs = now;
      const rows = this.laneMeta.map((m) => ({
        ...m,
        ...this.runtime.projectWorldToPct(-5.55, 0.45, m.z),
      }));
      this.onProjectLabels({ rows });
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
