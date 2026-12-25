import {
  BoxGeometry,
  CylinderGeometry,
  Group,
  Mesh,
  MeshStandardMaterial,
  PointLight,
  TorusGeometry,
} from "three";
import {
  createCardFaceTexture,
  createMarbleTexture,
  createThreeStageRuntime,
  createThreeVfxKit,
} from "../../shared/three3d/index.js";

/**
 * 노 땡스(No Thanks) Pure Three.js 3D 황금 금고 대리석 테이블 엔진.
 */
export class NoThanksSceneEngine {
  constructor(canvas, { onContextLost = null } = {}) {
    this.cardGroup = new Group();
    this.deckGroup = new Group();
    this.coinGroup = new Group();
    this.vfx = createThreeVfxKit();

    this.lastCardVal = null;
    this.lastPotChips = -1;
    this.lastDeckRem = -1;
    this.lastDarkMode = null;
    this.heroCardMesh = null;
    this.flipAnim = 0;

    this.runtime = createThreeStageRuntime(canvas, {
      fov: 34,
      fitWidth: 3.9,
      fitDepth: 3.3,
      fitHeight: 0.9,
      minDistance: 6.2,
      defaultTheta: 0,
      defaultPhi: 0.72,
      topPhi: 0.28,
      target: [0, 0.35, 0],
      shadowExtent: 7,
      onUpdate: (dt, elapsed) => this.update(dt, elapsed),
      onContextLost,
    });

    this.buildVaultTable();
    this.runtime.scene.add(this.deckGroup, this.cardGroup, this.coinGroup, this.vfx.root);
    this.applyTheme(true);
  }

  buildVaultTable() {
    // 대리석 원형 금고 페데스탈
    const marbleMat = new MeshStandardMaterial({
      map: createMarbleTexture({ base: "#1e293b", vein: "rgba(251,191,36,0.28)", soft: "#0f172a" }),
      roughness: 0.32,
      metalness: 0.18,
    });
    const base = new Mesh(new CylinderGeometry(4.6, 5.0, 0.42, 48), marbleMat);
    base.position.y = -0.21;
    base.receiveShadow = true;

    // 브라스 림
    const brassMat = new MeshStandardMaterial({
      color: "#f59e0b",
      metalness: 0.85,
      roughness: 0.22,
    });
    const ring = new Mesh(new TorusGeometry(4.62, 0.12, 12, 56), brassMat);
    ring.rotation.x = Math.PI / 2;
    ring.position.y = 0.02;

    const vaultGlow = new PointLight("#fbbf24", 2.0, 12);
    vaultGlow.position.set(0, 3.2, 0.8);

    this.runtime.scene.add(base, ring, vaultGlow);
  }

  applyTheme(darkMode) {
    if (this.lastDarkMode === darkMode) return;
    this.lastDarkMode = darkMode;
    this.runtime.setLightingPreset({
      bg: darkMode ? "#090b14" : "#1e1b2e",
      hemiTop: "#fef3c7",
      hemiBottom: "#0f172a",
      hemiIntensity: darkMode ? 0.8 : 0.96,
      keyColor: "#fffbeb",
      keyIntensity: 1.48,
      rimColor: "#f59e0b",
      rimIntensity: 0.65,
    });
  }

  clearGroup(group) {
    while (group.children.length > 0) {
      const child = group.children[0];
      group.remove(child);
      if (child.geometry) child.geometry.dispose();
      if (child.material) {
        const mats = Array.isArray(child.material) ? child.material : [child.material];
        mats.forEach((m) => m.dispose?.());
      }
    }
  }

  syncState({
    currentCard = null,
    potChips = 0,
    deckRemaining = 0,
    connected = false,
    isBridge = false,
    darkMode = true,
  }) {
    this.applyTheme(darkMode);

    // 1. 중앙 3D 금고 카드 슬랩
    const cardKey = `${currentCard}:${connected}:${isBridge}`;
    if (cardKey !== this.lastCardVal) {
      const wasChanged = this.lastCardVal !== null;
      this.lastCardVal = cardKey;
      this.clearGroup(this.cardGroup);

      const num = Number(currentCard || 0);
      const borderColor = isBridge ? "#fbbf24" : connected ? "#34d399" : "#d97706";
      const faceTex = createCardFaceTexture({
        topLeft: num ? `#${num}` : "",
        centerMain: num ? String(num) : "?",
        centerSub: isBridge ? "BRIDGE" : connected ? "CONNECT" : "PENALTY",
        footer: "NO THANKS",
        bg: "#111827",
        bgBottom: "#030712",
        border: borderColor,
        ink: "#fef3c7",
        accent: borderColor,
      });
      const backTex = createCardFaceTexture({
        isBack: true,
        centerMain: "VAULT",
        bg: "#1e1b4b",
        bgBottom: "#090d1e",
        border: "#fbbf24",
        accent: "#f59e0b",
        ink: "#fde68a",
      });
      const edgeMat = new MeshStandardMaterial({ color: borderColor, metalness: 0.72, roughness: 0.25 });
      const faceMat = new MeshStandardMaterial({
        map: faceTex,
        roughness: 0.24,
        emissive: isBridge ? "#f59e0b" : connected ? "#10b981" : "#000000",
        emissiveIntensity: isBridge ? 0.22 : connected ? 0.16 : 0,
      });
      const backMat = new MeshStandardMaterial({ map: backTex, roughness: 0.3 });

      const mesh = new Mesh(new BoxGeometry(2.35, 0.12, 3.25), [edgeMat, edgeMat, faceMat, backMat, edgeMat, edgeMat]);
      mesh.position.set(-0.2, 0.45, 0.12);
      mesh.rotation.x = 0.22;
      mesh.castShadow = true;
      this.cardGroup.add(mesh);
      this.heroCardMesh = mesh;

      if (wasChanged) {
        this.flipAnim = 1;
        this.vfx.emitRing({ x: -0.35, y: 0.12, z: 0.15, color: borderColor, maxScale: 3.0 });
        this.vfx.emitBurst({ x: -0.35, y: 0.6, z: 0.15, color: "#fbbf24", count: 14 });
      }
    }

    // 2. 남은 카드 덱 두께 (좌측)
    const safeDeck = Math.max(0, Number(deckRemaining || 0));
    if (safeDeck !== this.lastDeckRem) {
      this.lastDeckRem = safeDeck;
      this.clearGroup(this.deckGroup);
      if (safeDeck > 0) {
        const h = Math.max(0.12, Math.min(1.3, safeDeck * 0.048));
        const backTex = createCardFaceTexture({
          isBack: true,
          centerMain: `${safeDeck}`,
          bg: "#1e293b",
          bgBottom: "#0f172a",
          border: "#f59e0b",
          accent: "#fbbf24",
          ink: "#fef08a",
        });
        const sideMat = new MeshStandardMaterial({ color: "#cbd5e1", roughness: 0.6 });
        const topMat = new MeshStandardMaterial({ map: backTex, roughness: 0.35 });
        const deckMesh = new Mesh(new BoxGeometry(1.72, h, 2.42), [sideMat, sideMat, topMat, sideMat, sideMat, sideMat]);
        deckMesh.position.set(-2.75, h / 2, -0.25);
        deckMesh.rotation.y = 0.18;
        deckMesh.castShadow = true;
        this.deckGroup.add(deckMesh);
      }
    }

    // 3. 중앙 3D 황동 코인 무더기 (우측)
    const safePot = Math.max(0, Number(potChips || 0));
    if (safePot !== this.lastPotChips) {
      const increased = this.lastPotChips >= 0 && safePot > this.lastPotChips;
      this.lastPotChips = safePot;
      this.clearGroup(this.coinGroup);

      const coinGeo = new CylinderGeometry(0.38, 0.38, 0.12, 22);
      const coinMat = new MeshStandardMaterial({
        color: "#fbbf24",
        emissive: "#92400e",
        emissiveIntensity: 0.18,
        metalness: 0.88,
        roughness: 0.2,
      });

      const visibleCoins = Math.min(28, safePot);
      for (let i = 0; i < visibleCoins; i += 1) {
        const stack = i % 4;
        const level = Math.floor(i / 4);
        const angle = (stack / 4) * Math.PI * 2 + 0.4;
        const cx = 1.95 + Math.cos(angle) * 0.56;
        const cz = 0.15 + Math.sin(angle) * 0.52;
        const coin = new Mesh(coinGeo.clone(), coinMat);
        coin.position.set(cx, 0.06 + level * 0.105, cz);
        coin.castShadow = true;
        this.coinGroup.add(coin);
      }
      coinGeo.dispose();

      if (increased) {
        this.vfx.emitArcToken({
          from: { x: 0, y: 0.8, z: 3.4 },
          to: { x: 1.95, y: 0.45, z: 0.15 },
          color: "#fde047",
          duration: 0.42,
        });
      }
    }
  }

  update(dt, elapsed) {
    if (this.heroCardMesh) {
      if (this.flipAnim > 0) {
        this.flipAnim = Math.max(0, this.flipAnim - dt * 2.6);
        this.heroCardMesh.rotation.z = this.flipAnim * Math.PI * 2;
        this.heroCardMesh.position.y = 0.42 + Math.sin(this.flipAnim * Math.PI) * 0.9;
      } else {
        this.heroCardMesh.position.y = 0.42 + Math.sin(elapsed * 2.2) * 0.06;
        this.heroCardMesh.rotation.z = Math.sin(elapsed * 1.4) * 0.03;
      }
    }
    this.vfx.update(dt);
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
