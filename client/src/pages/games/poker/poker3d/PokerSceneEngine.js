import {
  BoxGeometry,
  CylinderGeometry,
  Group,
  Mesh,
  MeshBasicMaterial,
  MeshStandardMaterial,
  RingGeometry,
  TorusGeometry,
} from "three";
import {
  createCardFaceTexture,
  createFeltTexture,
  createRoundTokenTexture,
  createThreeStageRuntime,
  createThreeVfxKit,
  createWoodTexture,
} from "../../shared/three3d/index.js";

const get = (obj, snake, camel, fallback = undefined) => obj?.[camel] ?? obj?.[snake] ?? fallback;

const SUIT_META = {
  SPADES: { sym: "♠", color: "#0f172a" },
  CLUBS: { sym: "♣", color: "#0f172a" },
  HEARTS: { sym: "♥", color: "#e11d48" },
  DIAMONDS: { sym: "♦", color: "#e11d48" },
};

const CHIP_COLORS = ["#fbbf24", "#f43f5e", "#10b981", "#38bdf8", "#a855f7"];

const buildCardMaterials = (card, { isWinner = false } = {}) => {
  const sideMat = new MeshStandardMaterial({ color: isWinner ? "#fde047" : "#e2e8f0", roughness: 0.4 });
  const backTex = createCardFaceTexture({
    isBack: true,
    centerMain: "DOCKY",
    bg: "#1e1b4b",
    bgBottom: "#0f172a",
    border: "#fbbf24",
    accent: "#38bdf8",
    ink: "#fef08a",
  });
  const backMat = new MeshStandardMaterial({ map: backTex, roughness: 0.35 });

  if (!card) {
    return [sideMat, sideMat, backMat, backMat, sideMat, sideMat];
  }

  const rank = String(get(card, "rank", "rank", "A"));
  const suitKey = String(get(card, "suit", "suit", "SPADES")).toUpperCase();
  const suit = SUIT_META[suitKey] || SUIT_META.SPADES;
  const faceTex = createCardFaceTexture({
    topLeft: `${rank}${suit.sym}`,
    centerMain: suit.sym,
    centerSub: rank,
    bg: "#ffffff",
    bgBottom: "#f8fafc",
    border: isWinner ? "#f59e0b" : "#cbd5e1",
    ink: suit.color,
    accent: suit.color,
  });
  const faceMat = new MeshStandardMaterial({
    map: faceTex,
    roughness: 0.28,
    emissive: isWinner ? "#f59e0b" : "#000000",
    emissiveIntensity: isWinner ? 0.28 : 0,
  });
  return [sideMat, sideMat, faceMat, backMat, sideMat, sideMat];
};

/**
 * 포커(Poker) Pure Three.js 3D VIP 오벌 펠트 카지노 테이블 엔진.
 */
export class PokerSceneEngine {
  constructor(canvas, { onProjectLabels = null, onContextLost = null } = {}) {
    this.onProjectLabels = onProjectLabels;

    this.boardCardsGroup = new Group();
    this.potGroup = new Group();
    this.seatsGroup = new Group();
    this.vfx = createThreeVfxKit();

    this.lastCardsSig = "";
    this.lastPotVal = -1;
    this.lastSeatsSig = "";
    this.lastDarkMode = null;
    this.lastLabelEmitMs = 0;
    this.seatAnchors = [];
    this.activeRings = [];

    this.runtime = createThreeStageRuntime(canvas, {
      fov: 34,
      fitWidth: 6.1,
      fitDepth: 4.3,
      fitHeight: 0.85,
      minDistance: 9.2,
      defaultTheta: 0,
      defaultPhi: 0.7,
      topPhi: 0.24,
      target: [0, 0.18, 0.12],
      shadowExtent: 10,
      onUpdate: (dt, elapsed) => this.update(dt, elapsed),
      onContextLost,
    });

    this.buildCasinoTable();
    this.runtime.scene.add(this.boardCardsGroup, this.potGroup, this.seatsGroup, this.vfx.root);
    this.applyTheme(true);
  }

  buildCasinoTable() {
    // 타원형 마호가니 패딩 레일 + 에메랄드 펠트
    const feltGeo = new CylinderGeometry(5.6, 5.75, 0.36, 48);
    feltGeo.scale(1.26, 1, 0.84);
    this.feltMat = new MeshStandardMaterial({
      map: createFeltTexture({ base: "#065f46", edge: "#022c22" }),
      roughness: 0.84,
    });
    const feltMesh = new Mesh(feltGeo, this.feltMat);
    feltMesh.position.y = -0.18;
    feltMesh.receiveShadow = true;

    const railGeo = new TorusGeometry(5.85, 0.42, 16, 56);
    railGeo.rotateX(Math.PI / 2);
    railGeo.scale(1.26, 1, 0.84);
    const railMat = new MeshStandardMaterial({
      map: createWoodTexture({ base: "#4a2511", grain: "#261106", highlight: "#6e391b" }),
      roughness: 0.42,
      metalness: 0.15,
    });
    const railMesh = new Mesh(railGeo, railMat);
    railMesh.position.y = 0.08;
    railMesh.castShadow = true;
    railMesh.receiveShadow = true;

    // 골드 이너 베팅 라인
    const innerRingGeo = new TorusGeometry(4.1, 0.035, 8, 48);
    innerRingGeo.rotateX(Math.PI / 2);
    innerRingGeo.scale(1.25, 1, 0.8);
    const innerRingMat = new MeshStandardMaterial({
      color: "#fbbf24",
      emissive: "#b45309",
      emissiveIntensity: 0.35,
      metalness: 0.8,
      roughness: 0.25,
    });
    const innerRing = new Mesh(innerRingGeo, innerRingMat);
    innerRing.position.y = 0.02;

    this.runtime.scene.add(feltMesh, railMesh, innerRing);
  }

  applyTheme(darkMode) {
    if (this.lastDarkMode === darkMode) return;
    this.lastDarkMode = darkMode;
    this.runtime.setLightingPreset({
      bg: darkMode ? "#040b0e" : "#0f172a",
      hemiTop: "#fde68a",
      hemiBottom: "#022c22",
      hemiIntensity: darkMode ? 0.78 : 0.96,
      keyColor: "#fffbeb",
      keyIntensity: 1.42,
      rimColor: "#10b981",
      rimIntensity: 0.52,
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
    phase = "",
    pot = 0,
    activeSeatNo = 0,
    dealerSeatNo = 0,
    mySeatNo = 0,
    communityCards = [],
    pokerPlayers = [],
    winningCardIdSet = new Set(),
    isFiveCardDraw = false,
    darkMode = true,
  }) {
    this.applyTheme(darkMode);

    // 1. 중앙 3D 커뮤니티 카드 5장
    const cardsSig = isFiveCardDraw
      ? "draw"
      : [0, 1, 2, 3, 4]
          .map((i) => {
            const c = communityCards[i];
            if (!c) return "_";
            const id = get(c, "id", "id", `${get(c, "rank", "rank", "")}-${get(c, "suit", "suit", "")}`);
            return `${id}:${winningCardIdSet.has(id)}`;
          })
          .join("|");

    if (cardsSig !== this.lastCardsSig) {
      this.lastCardsSig = cardsSig;
      this.clearGroup(this.boardCardsGroup);

      if (!isFiveCardDraw) {
        const cardGeo = new BoxGeometry(1.26, 0.055, 1.78);
        for (let i = 0; i < 5; i += 1) {
          const card = communityCards[i] || null;
          const id = card ? get(card, "id", "id", `${get(card, "rank", "rank", "")}-${get(card, "suit", "suit", "")}`) : "";
          const isWin = Boolean(id && winningCardIdSet.has(id));
          const mesh = new Mesh(cardGeo.clone(), buildCardMaterials(card, { isWinner: isWin }));
          mesh.position.set((i - 2) * 1.4, isWin ? 0.16 : 0.07, -0.45);
          mesh.castShadow = true;
          this.boardCardsGroup.add(mesh);
        }
        cardGeo.dispose();
      }
    }

    // 2. 중앙 3D 팟 칩 타워
    const safePot = Math.max(0, Number(pot || 0));
    if (safePot !== this.lastPotVal) {
      const increased = this.lastPotVal >= 0 && safePot > this.lastPotVal;
      this.lastPotVal = safePot;
      this.clearGroup(this.potGroup);

      const totalChips = Math.min(24, Math.max(safePot > 0 ? 2 : 0, Math.ceil(safePot / 12)));
      const chipGeo = new CylinderGeometry(0.32, 0.32, 0.09, 20);
      for (let i = 0; i < totalChips; i += 1) {
        const stackIdx = i % 3;
        const heightIdx = Math.floor(i / 3);
        const sx = (stackIdx - 1) * 0.62;
        const sz = 1.25 + (stackIdx === 1 ? -0.22 : 0.12);
        const mat = new MeshStandardMaterial({
          color: CHIP_COLORS[heightIdx % CHIP_COLORS.length],
          roughness: 0.3,
          metalness: 0.35,
        });
        const chip = new Mesh(chipGeo.clone(), mat);
        chip.position.set(sx, 0.05 + heightIdx * 0.082, sz);
        chip.castShadow = true;
        this.potGroup.add(chip);
      }
      chipGeo.dispose();

      if (increased) {
        this.vfx.emitArcToken({
          from: { x: 0, y: 0.4, z: 3.4 },
          to: { x: 0, y: 0.4, z: 1.2 },
          color: "#fbbf24",
          duration: 0.46,
        });
      }
    }

    // 3. 원형 좌석별 3D 칩 타워 · 미니 홀 카드 · 딜러 버튼
    const seatsSig = pokerPlayers
      .map((p) => {
        const s = Number(get(p, "seat_no", "seatNo", 0));
        return `${s}:${get(p, "chips", "chips", 0)}:${get(p, "folded", "folded", false)}:${get(p, "winner", "winner", false)}:${s === Number(activeSeatNo)}:${s === Number(dealerSeatNo)}:${get(p, "last_action", "lastAction", "")}`;
      })
      .join("|");

    if (seatsSig !== this.lastSeatsSig) {
      this.lastSeatsSig = seatsSig;
      this.clearGroup(this.seatsGroup);
      this.seatAnchors = [];
      this.activeRings = [];

      const count = Math.max(1, pokerPlayers.length);
      const myIdx = Math.max(
        0,
        pokerPlayers.findIndex((p) => Number(get(p, "seat_no", "seatNo", 0)) === Number(mySeatNo)),
      );

      const chipGeo = new CylinderGeometry(0.2, 0.2, 0.07, 16);
      const miniCardGeo = new BoxGeometry(0.54, 0.03, 0.76);

      pokerPlayers.forEach((player, rawIdx) => {
        const relIdx = (rawIdx - myIdx + count) % count;
        const angle = Math.PI / 2 + (relIdx / count) * Math.PI * 2;
        const sx = Math.cos(angle) * 5.25;
        const sz = Math.sin(angle) * 3.55;

        const seatNo = Number(get(player, "seat_no", "seatNo", 0));
        const chips = Number(get(player, "chips", "chips", 0));
        const folded = Boolean(get(player, "folded", "folded", false));
        const winner = Boolean(get(player, "winner", "winner", false));
        const isActive = seatNo === Number(activeSeatNo);
        const isDealer = seatNo === Number(dealerSeatNo);
        const lastAction = String(get(player, "last_action", "lastAction", "") || "");

        // 칩 타워
        const stackHeight = Math.min(9, Math.max(chips > 0 ? 1 : 0, Math.ceil(chips / 35)));
        for (let k = 0; k < stackHeight; k += 1) {
          const chip = new Mesh(
            chipGeo.clone(),
            new MeshStandardMaterial({
              color: CHIP_COLORS[(seatNo + k) % CHIP_COLORS.length],
              roughness: 0.32,
              metalness: 0.3,
              transparent: folded,
              opacity: folded ? 0.35 : 1,
            }),
          );
          chip.position.set(sx, 0.05 + k * 0.078, sz);
          chip.castShadow = true;
          this.seatsGroup.add(chip);
        }

        // 미니 홀 카드 2장
        if (!folded) {
          const backMats = buildCardMaterials(null);
          [-0.24, 0.24].forEach((off, cIdx) => {
            const cMesh = new Mesh(miniCardGeo.clone(), backMats);
            cMesh.position.set(sx * 0.8 + off * 0.7, 0.04 + cIdx * 0.015, sz * 0.8);
            cMesh.rotation.y = -angle + (cIdx === 0 ? -0.14 : 0.14);
            this.seatsGroup.add(cMesh);
          });
        }

        // 딜러 퍽
        if (isDealer) {
          const puckTex = createRoundTokenTexture({
            text: "D",
            bg: "#ffffff",
            rim: "#0f172a",
            ink: "#0f172a",
            accent: "#f59e0b",
          });
          const puck = new Mesh(
            new CylinderGeometry(0.28, 0.28, 0.09, 20),
            [
              new MeshStandardMaterial({ color: "#e2e8f0" }),
              new MeshStandardMaterial({ map: puckTex }),
              new MeshStandardMaterial({ color: "#cbd5e1" }),
            ],
          );
          puck.position.set(sx * 0.68, 0.06, sz * 0.68);
          this.seatsGroup.add(puck);
        }

        // 활성 턴 / 승자 링
        if (isActive || winner) {
          const ring = new Mesh(
            new RingGeometry(0.45, 0.62, 24),
            new MeshBasicMaterial({
              color: winner ? "#fde047" : "#34d399",
              transparent: true,
              opacity: 0.9,
              side: 2,
            }),
          );
          ring.rotation.x = -Math.PI / 2;
          ring.position.set(sx, 0.04, sz);
          this.seatsGroup.add(ring);
          this.activeRings.push(ring);
          if (winner && (phase === "HAND_FINISHED" || phase === "FINISHED")) {
            this.vfx.emitFireworks({ x: sx, y: 0.9, z: sz });
          }
        }

        this.seatAnchors.push({
          seatNo,
          x: sx,
          z: sz,
          chips,
          folded,
          winner,
          isActive,
          isDealer,
          lastAction,
        });
      });

      chipGeo.dispose();
      miniCardGeo.dispose();
    }
  }

  update(dt, elapsed) {
    this.activeRings.forEach((ring) => {
      ring.scale.setScalar(1 + Math.sin(elapsed * 5) * 0.14);
    });
    this.vfx.update(dt);

    const now = performance.now();
    if (this.onProjectLabels && now - this.lastLabelEmitMs > 95) {
      this.lastLabelEmitMs = now;
      const seats = this.seatAnchors.map((s) => ({
        ...s,
        ...this.runtime.projectWorldToPct(s.x, 0.9, s.z),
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
