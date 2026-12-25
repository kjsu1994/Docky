import {
  BoxGeometry,
  CanvasTexture,
  ConeGeometry,
  CylinderGeometry,
  Group,
  Mesh,
  MeshStandardMaterial,
  SRGBColorSpace,
  TorusGeometry,
} from "three";
import {
  createThreeStageRuntime,
  createThreeVfxKit,
  createWoodTexture,
} from "../../shared/three3d/index.js";

const buildPageTexture = ({ header = "", bodyText = "", footer = "", accent = "#d97706" }) => {
  const canvas = document.createElement("canvas");
  canvas.width = 360;
  canvas.height = 460;
  const ctx = canvas.getContext("2d");
  if (ctx) {
    ctx.fillStyle = "#fdfbf5";
    ctx.fillRect(0, 0, 360, 460);

    // 스케치북 줄선 느낌
    ctx.strokeStyle = "rgba(180, 148, 102, 0.16)";
    ctx.lineWidth = 2;
    for (let y = 78; y < 420; y += 34) {
      ctx.beginPath();
      ctx.moveTo(22, y);
      ctx.lineTo(338, y);
      ctx.stroke();
    }

    ctx.fillStyle = accent;
    ctx.font = "900 28px sans-serif";
    ctx.fillText(header, 24, 46);

    ctx.fillStyle = "#1e293b";
    ctx.font = "900 38px sans-serif";
    const text = String(bodyText || "").trim() || "스케치북 준비 완료";
    const lines = [];
    for (let i = 0; i < text.length; i += 8) {
      lines.push(text.slice(i, i + 8));
    }
    lines.slice(0, 5).forEach((line, idx) => {
      ctx.fillText(line, 24, 132 + idx * 54);
    });

    if (footer) {
      ctx.fillStyle = "#64748b";
      ctx.font = "800 18px sans-serif";
      ctx.fillText(footer, 24, 424);
    }
  }
  const tex = new CanvasTexture(canvas);
  tex.colorSpace = SRGBColorSpace;
  tex.needsUpdate = true;
  return tex;
};

/**
 * 텔레스트레이션(Telestrations) Pure Three.js 3D 아티스트 데스크 & 스프링 스케치북 엔진.
 */
export class TelestrationsSceneEngine {
  constructor(canvas, { onContextLost = null } = {}) {
    this.bookGroup = new Group();
    this.statusNotebooksGroup = new Group();
    this.vfx = createThreeVfxKit();

    this.lastPageSig = "";
    this.lastPlayersSig = "";
    this.lastDarkMode = null;
    this.flipProgress = 0;
    this.rightPageMat = null;
    this.leftPageMat = null;
    this.turningPagePivot = null;

    this.runtime = createThreeStageRuntime(canvas, {
      fov: 34,
      fitWidth: 3.5,
      fitDepth: 2.7,
      fitHeight: 0.65,
      minDistance: 5.8,
      defaultTheta: 0,
      defaultPhi: 0.64,
      topPhi: 0.22,
      target: [0, 0.2, -0.2],
      shadowExtent: 8,
      onUpdate: (dt, elapsed) => this.update(dt, elapsed),
      onContextLost,
    });

    this.buildArtistDesk();
    this.runtime.scene.add(this.bookGroup, this.statusNotebooksGroup, this.vfx.root);
    this.applyTheme(false);
  }

  buildArtistDesk() {
    // 풀블리드 따뜻한 원목 아티스트 책상
    const desk = new Mesh(
      new BoxGeometry(22, 0.4, 16),
      new MeshStandardMaterial({
        map: createWoodTexture({ base: "#7c4e2d", grain: "#563218", highlight: "#9c6740", repeatX: 4, repeatY: 4 }),
        roughness: 0.62,
      }),
    );
    desk.position.y = -0.2;
    desk.receiveShadow = true;

    // 3D 색연필 장식 3자루
    const pencilColors = ["#ef4444", "#0ea5e9", "#f59e0b"];
    pencilColors.forEach((col, i) => {
      const pGroup = new Group();
      const shaft = new Mesh(
        new CylinderGeometry(0.08, 0.08, 2.2, 8),
        new MeshStandardMaterial({ color: col, roughness: 0.4 }),
      );
      shaft.rotation.z = Math.PI / 2;
      const tip = new Mesh(
        new ConeGeometry(0.08, 0.28, 8),
        new MeshStandardMaterial({ color: "#fde68a", roughness: 0.7 }),
      );
      tip.rotation.z = -Math.PI / 2;
      tip.position.x = 1.24;
      pGroup.add(shaft, tip);
      pGroup.position.set(3.45, 0.08, -1.6 + i * 0.45);
      pGroup.rotation.y = 0.28 - i * 0.14;
      pGroup.castShadow = true;
      this.runtime.scene.add(pGroup);
    });

    // 중앙 펼쳐진 3D 스프링 스케치북
    const coverMat = new MeshStandardMaterial({ color: "#1e293b", roughness: 0.55 });
    const cover = new Mesh(new BoxGeometry(5.2, 0.14, 3.65), coverMat);
    cover.position.y = 0.07;
    cover.castShadow = true;
    cover.receiveShadow = true;

    this.leftPageMat = new MeshStandardMaterial({
      map: buildPageTexture({ header: "ATELIER", bodyText: "릴레이 스케치북", footer: "DOCKY STUDIO" }),
      roughness: 0.72,
    });
    this.rightPageMat = new MeshStandardMaterial({
      map: buildPageTexture({ header: "STEP", bodyText: "이야기가 이어집니다", footer: "3D SKETCHBOOK" }),
      roughness: 0.72,
    });

    const leftPage = new Mesh(new BoxGeometry(2.38, 0.08, 3.32), this.leftPageMat);
    leftPage.position.set(-1.24, 0.18, 0);
    const rightPage = new Mesh(new BoxGeometry(2.38, 0.08, 3.32), this.rightPageMat);
    rightPage.position.set(1.24, 0.18, 0);

    // 페이지 넘김용 피벗 시트
    this.turningPagePivot = new Group();
    this.turningPagePivot.position.set(0, 0.23, 0);
    const turnSheet = new Mesh(
      new BoxGeometry(2.34, 0.02, 3.28),
      new MeshStandardMaterial({ color: "#fffdf7", roughness: 0.7 }),
    );
    turnSheet.position.x = 1.18;
    this.turningPagePivot.add(turnSheet);
    this.turningPagePivot.visible = false;

    // 중앙 금속 스프링 링 9개
    const ringMat = new MeshStandardMaterial({ color: "#cbd5e1", metalness: 0.85, roughness: 0.2 });
    const ringGeo = new TorusGeometry(0.14, 0.032, 8, 16);
    for (let i = 0; i < 9; i += 1) {
      const r = new Mesh(ringGeo, ringMat);
      r.position.set(0, 0.22, -1.45 + i * 0.36);
      r.rotation.y = Math.PI / 2;
      this.bookGroup.add(r);
    }

    this.bookGroup.add(cover, leftPage, rightPage, this.turningPagePivot);
    this.bookGroup.scale.setScalar(1.14);
    this.runtime.scene.add(desk);
  }

  applyTheme(darkMode) {
    if (this.lastDarkMode === darkMode) return;
    this.lastDarkMode = darkMode;
    this.runtime.setLightingPreset({
      bg: darkMode ? "#120d0a" : "#2e2118",
      hemiTop: "#fffbeb",
      hemiBottom: "#3b2416",
      hemiIntensity: darkMode ? 0.85 : 1.05,
      keyColor: "#fff7ed",
      keyIntensity: 1.44,
      rimColor: "#fbbf24",
      rimIntensity: 0.45,
    });
  }

  clearNotebooks() {
    while (this.statusNotebooksGroup.children.length > 0) {
      const child = this.statusNotebooksGroup.children[0];
      this.statusNotebooksGroup.remove(child);
      if (child.geometry) child.geometry.dispose();
      if (child.material) child.material.dispose?.();
    }
  }

  syncState({
    phaseLabel = "",
    stepNo = 1,
    totalSteps = 4,
    leftText = "",
    rightText = "",
    imageData = "",
    completedCount = 0,
    totalPlayers = 4,
    darkMode = false,
  }) {
    this.applyTheme(darkMode);

    const pageSig = `${phaseLabel}:${stepNo}:${leftText}:${rightText}:${imageData ? imageData.length : 0}`;
    if (pageSig !== this.lastPageSig) {
      const hadPrev = this.lastPageSig !== "";
      this.lastPageSig = pageSig;

      const nextLeft = buildPageTexture({
        header: `STEP ${stepNo}/${totalSteps}`,
        bodyText: leftText || phaseLabel || "릴레이 진행 중",
        footer: `제출 ${completedCount}/${totalPlayers}명`,
        accent: "#d97706",
      });
      this.leftPageMat.map?.dispose();
      this.leftPageMat.map = nextLeft;
      this.leftPageMat.needsUpdate = true;

      if (imageData && imageData.startsWith("data:image")) {
        const img = new Image();
        img.onload = () => {
          const canvas = document.createElement("canvas");
          canvas.width = 360;
          canvas.height = 460;
          const ctx = canvas.getContext("2d");
          if (ctx) {
            ctx.fillStyle = "#ffffff";
            ctx.fillRect(0, 0, 360, 460);
            ctx.drawImage(img, 18, 48, 324, 340);
          }
          const tex = new CanvasTexture(canvas);
          tex.colorSpace = SRGBColorSpace;
          tex.needsUpdate = true;
          this.rightPageMat.map?.dispose();
          this.rightPageMat.map = tex;
          this.rightPageMat.needsUpdate = true;
        };
        img.src = imageData;
      } else {
        const nextRight = buildPageTexture({
          header: phaseLabel || "SKETCHBOOK",
          bodyText: rightText || "다음 참가자에게 스케치북이 전달됩니다",
          footer: "DOCKY ATELIER 3D",
          accent: "#0ea5e9",
        });
        this.rightPageMat.map?.dispose();
        this.rightPageMat.map = nextRight;
        this.rightPageMat.needsUpdate = true;
      }

      if (hadPrev) {
        this.flipProgress = 1;
        this.turningPagePivot.visible = true;
        this.vfx.emitBurst({ x: 0, y: 0.8, z: 0, color: "#fbbf24", count: 10, speed: 1.5 });
      }
    }

    // 상단 미니 스케치북 제출 현황
    const pSig = `${completedCount}:${totalPlayers}`;
    if (pSig !== this.lastPlayersSig) {
      this.lastPlayersSig = pSig;
      this.clearNotebooks();
      const count = Math.min(8, Math.max(1, Number(totalPlayers || 1)));
      const geo = new BoxGeometry(0.68, 0.12, 0.86);
      for (let i = 0; i < count; i += 1) {
        const done = i < completedCount;
        const mat = new MeshStandardMaterial({
          color: done ? "#10b981" : "#64748b",
          emissive: done ? "#059669" : "#000000",
          emissiveIntensity: done ? 0.35 : 0,
          roughness: 0.45,
        });
        const nb = new Mesh(geo.clone(), mat);
        nb.position.set((i - (count - 1) / 2) * 0.92, 0.06, -2.65);
        nb.castShadow = true;
        this.statusNotebooksGroup.add(nb);
      }
      geo.dispose();
    }
  }

  update(dt, elapsed) {
    this.bookGroup.position.y = Math.sin(elapsed * 1.8) * 0.03;
    if (this.flipProgress > 0 && this.turningPagePivot) {
      this.flipProgress = Math.max(0, this.flipProgress - dt * 2.2);
      const t = 1 - this.flipProgress;
      this.turningPagePivot.rotation.z = t * Math.PI;
      if (this.flipProgress <= 0) {
        this.turningPagePivot.visible = false;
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
