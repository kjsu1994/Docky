import {
  ACESFilmicToneMapping,
  AmbientLight,
  Color,
  DirectionalLight,
  HemisphereLight,
  PCFSoftShadowMap,
  PerspectiveCamera,
  PointLight,
  Raycaster,
  Scene,
  SRGBColorSpace,
  Vector2,
  Vector3,
  WebGLRenderer,
} from "three";
import { attachStudioEnvironment } from "../../shared/three3d/aaaStudioEnv.js";
import { computeMaheHopSequence } from "../maheTrackGeometry.js";
import {
  buildIslandDiorama,
  getMahe3DBeachSlot,
  getMahe3DTrackCoords,
  MAHE_3D_SHRINE_CENTER,
  MAHE_3D_TRACK_RADIUS,
} from "./buildIslandDiorama.js";
import { createTurtleRig3D, TURTLE_STACK_STEP_Y } from "./TurtleRig3D.js";
import { createDiceRoller3D } from "./DiceRoller3D.js";
import { createMaheVfx3D } from "./MaheVfx3D.js";

const DEFAULT_THETA = 0; // 정면(6시에서 12시 결승 아치를 바라봄)
const DEFAULT_PHI = 0.86; // ~49° 아이소메트릭 디오라마 틸트
const TOP_PHI = 0.48; // ~27° 전술 탑뷰

const shortestAngleDelta = (from, to) => {
  let diff = ((to - from + Math.PI) % (Math.PI * 2)) - Math.PI;
  if (diff < -Math.PI) diff += Math.PI * 2;
  return diff;
};

/**
 * 마헤(Mahe) Pure Three.js 3D 디오라마 씬 엔진.
 * - 마헤 보드 Props를 받아 3D 거북이 이동·업기 스태킹·3D 주사위·버스트 풍덩·황금 알 비행을 실시간 렌더링한다.
 */
export class MaheSceneEngine {
  constructor(canvas, { trackSize = 21, mood = "day", onSelectTile = null, onProjectLabels = null, onContextLost = null } = {}) {
    this.canvas = canvas;
    this.trackSize = trackSize;
    this.mood = mood;
    this.onSelectTile = onSelectTile;
    this.onProjectLabels = onProjectLabels;
    this.onContextLost = onContextLost;
    this.disposed = false;

    this.scene = new Scene();
    this.scene.background = new Color(mood === "night" ? "#061428" : "#0ea5e9");

    this.camera = new PerspectiveCamera(35, 1, 0.5, 95);
    this.cameraTarget = new Vector3(0, 0.35, -0.05);
    this.orbit = {
      theta: DEFAULT_THETA,
      phi: DEFAULT_PHI,
      targetTheta: DEFAULT_THETA,
      targetPhi: DEFAULT_PHI,
      zoomMul: 1,
      targetZoomMul: 1,
      topView: false,
    };

    this.renderer = new WebGLRenderer({
      canvas,
      antialias: true,
      alpha: false,
      powerPreference: "high-performance",
      preserveDrawingBuffer: true,
    });
    this.renderer.outputColorSpace = SRGBColorSpace;
    this.renderer.toneMapping = ACESFilmicToneMapping;
    this.renderer.toneMappingExposure = 0.92;
    this.renderer.shadowMap.enabled = true;
    this.renderer.shadowMap.type = PCFSoftShadowMap;
    this.renderer.setPixelRatio(Math.min(Math.max(window.devicePixelRatio || 1, 2), 2.5));
    this.envRT = attachStudioEnvironment(this.renderer, this.scene);
    this.scene.environmentIntensity = 0.22;

    // 3점 열대 조명 (2048x2048 고해상도 섀도우 · 과노출 방지 밸런스)
    this.hemiLight = new HemisphereLight("#e0f2fe", "#0c4a6e", 0.62);
    this.ambientLight = new AmbientLight("#ffffff", 0.16);
    this.sunLight = new DirectionalLight("#fff7e6", 1.08);
    this.sunLight.position.set(7.5, 14, 8.5);
    this.sunLight.castShadow = true;
    this.sunLight.shadow.mapSize.set(2048, 2048);
    this.sunLight.shadow.camera.near = 2;
    this.sunLight.shadow.camera.far = 34;
    const d = 8.5;
    this.sunLight.shadow.camera.left = -d;
    this.sunLight.shadow.camera.right = d;
    this.sunLight.shadow.camera.top = d;
    this.sunLight.shadow.camera.bottom = -d;
    this.sunLight.shadow.bias = -0.0008;

    this.shrineLight = new PointLight("#fbbf24", 1.4, 8.5);
    this.shrineLight.position.set(MAHE_3D_SHRINE_CENTER.x, 2.35, MAHE_3D_SHRINE_CENTER.z);

    this.scene.add(this.hemiLight, this.ambientLight, this.sunLight, this.shrineLight);

    // 디오라마 · 주사위 · 이펙트 · 거북이 컨테이너
    this.island = buildIslandDiorama({ trackSize, mood });
    this.diceRoller = createDiceRoller3D();
    this.vfx = createMaheVfx3D();
    this.turtlesGroup = new GroupProxy(this.scene);

    this.scene.add(this.island.root);
    this.scene.add(this.diceRoller.root);
    this.scene.add(this.vfx.root);

    this.turtles = new Map(); // seatNo -> { rig, anim, lastPos, lastStackIdx, curX, curY, curZ, curFacing }
    this.currentStacks = new Map();
    this.currentStartSeats = [];
    this.hasEgg = true;
    this.lastBustKey = "";
    this.lastStackPopupKey = "";
    this.lastEggFlightKey = "";
    this.lastArchGlow = false;
    this.lastLabelEmitMs = 0;

    this.raycaster = new Raycaster();
    this.pointerNdc = new Vector2();
    this.dragState = { active: false, moved: false, startX: 0, startY: 0, lastX: 0, lastY: 0 };

    this.applyLightingMood(mood);
    this.bindEvents();
    this.resize();
    this.updateCameraTransform(1);

    this.rafId = 0;
    this.lastFrameTime = performance.now();
    this.elapsed = 0;
    this.loop();
  }

  applyLightingMood(mood) {
    this.mood = mood;
    if (mood === "night") {
      this.scene.background = new Color("#051226");
      this.scene.environmentIntensity = 0.28;
      this.hemiLight.color.set("#bae6fd");
      this.hemiLight.groundColor.set("#020617");
      this.hemiLight.intensity = 0.56;
      this.sunLight.color.set("#93c5fd");
      this.sunLight.intensity = 0.85;
      this.shrineLight.intensity = 1.65;
    } else if (mood === "sunset") {
      this.scene.background = new Color("#1e2952");
      this.scene.environmentIntensity = 0.24;
      this.hemiLight.color.set("#fde68a");
      this.hemiLight.groundColor.set("#312e81");
      this.hemiLight.intensity = 0.65;
      this.sunLight.color.set("#fdba74");
      this.sunLight.intensity = 1.12;
      this.shrineLight.intensity = 1.45;
    } else {
      this.scene.background = new Color("#0c4a6e");
      this.scene.environmentIntensity = 0.2;
      this.hemiLight.color.set("#e0f2fe");
      this.hemiLight.groundColor.set("#0e7490");
      this.hemiLight.intensity = 0.62;
      this.sunLight.color.set("#fff7e6");
      this.sunLight.intensity = 1.06;
      this.shrineLight.intensity = 0.9;
    }
    this.island.setMood(mood);
  }

  bindEvents() {
    this._onPointerDown = (e) => {
      if (e.button !== undefined && e.button !== 0) return;
      this.dragState = {
        active: true,
        moved: false,
        startX: e.clientX,
        startY: e.clientY,
        lastX: e.clientX,
        lastY: e.clientY,
      };
    };
    this._onPointerMove = (e) => {
      if (!this.dragState.active) return;
      const dx = e.clientX - this.dragState.lastX;
      const dy = e.clientY - this.dragState.lastY;
      this.dragState.lastX = e.clientX;
      this.dragState.lastY = e.clientY;
      if (Math.hypot(e.clientX - this.dragState.startX, e.clientY - this.dragState.startY) > 6) {
        this.dragState.moved = true;
      }
      if (this.dragState.moved) {
        this.orbit.targetTheta = Math.max(-0.95, Math.min(0.95, this.orbit.targetTheta - dx * 0.0055));
        this.orbit.targetPhi = Math.max(0.42, Math.min(1.12, this.orbit.targetPhi - dy * 0.004));
      }
    };
    this._onPointerUp = (e) => {
      if (!this.dragState.active) return;
      const wasClick = !this.dragState.moved;
      this.dragState.active = false;
      if (wasClick) {
        this.handleCanvasTap(e.clientX, e.clientY);
      }
    };
    this._onContextLost = (e) => {
      e.preventDefault();
      this.onContextLost?.();
    };

    this.canvas.addEventListener("pointerdown", this._onPointerDown);
    window.addEventListener("pointermove", this._onPointerMove);
    window.addEventListener("pointerup", this._onPointerUp);
    this.canvas.addEventListener("webglcontextlost", this._onContextLost);
  }

  handleCanvasTap(clientX, clientY) {
    if (!this.onSelectTile) return;
    const rect = this.canvas.getBoundingClientRect();
    if (!rect.width || !rect.height) return;
    this.pointerNdc.x = ((clientX - rect.left) / rect.width) * 2 - 1;
    this.pointerNdc.y = -((clientY - rect.top) / rect.height) * 2 + 1;
    this.raycaster.setFromCamera(this.pointerNdc, this.camera);

    // 거북이 우선, 다음 디딤돌/해변 순으로 피킹
    const turtleObjects = [...this.turtles.values()].map((t) => t.rig.root);
    const turtleHits = this.raycaster.intersectObjects(turtleObjects, true);
    if (turtleHits.length > 0) {
      const seatNo = Number(turtleHits[0].object?.userData?.seatNo || 0);
      if (seatNo) {
        const entry = this.turtles.get(seatNo);
        if (entry) {
          this.onSelectTile(entry.lastPos);
          return;
        }
      }
    }

    const tileObjects = [...this.island.tiles.map((t) => t.group), this.island.beachPad];
    const tileHits = this.raycaster.intersectObjects(tileObjects, true);
    if (tileHits.length > 0) {
      const pos = tileHits[0].object?.userData?.trackPos;
      if (pos !== undefined) {
        this.onSelectTile(Number(pos));
        return;
      }
    }
    this.onSelectTile(null);
  }

  resetCamera() {
    this.orbit.topView = false;
    this.orbit.targetTheta = DEFAULT_THETA;
    this.orbit.targetPhi = DEFAULT_PHI;
    this.orbit.targetZoomMul = 1;
  }

  toggleTopView() {
    this.orbit.topView = !this.orbit.topView;
    this.orbit.targetPhi = this.orbit.topView ? TOP_PHI : DEFAULT_PHI;
    this.orbit.targetTheta = DEFAULT_THETA;
    return this.orbit.topView;
  }

  resize() {
    if (this.disposed) return;
    const parent = this.canvas.parentElement;
    if (!parent) return;
    const width = Math.max(240, parent.clientWidth);
    const height = Math.max(240, parent.clientHeight);
    this.camera.aspect = width / height;
    this.camera.updateProjectionMatrix();
    this.renderer.setSize(width, height, false);
    this.updateCameraTransform(1);
    this.emitProjectedLabels(true);
  }

  updateCameraTransform(lerpAlpha = 0.14) {
    this.orbit.theta += (this.orbit.targetTheta - this.orbit.theta) * lerpAlpha;
    this.orbit.phi += (this.orbit.targetPhi - this.orbit.phi) * lerpAlpha;
    this.orbit.zoomMul += (this.orbit.targetZoomMul - this.orbit.zoomMul) * lerpAlpha;

    // 어떤 화면 비율(모바일 세로·정사각·16:9·울트라와이드)에서도 20칸 트랙과 거북이 타워가
    // 상하좌우 잘리지 않고 바다가 프레임 전체를 가득 채우도록 FOV 기반 거리 자동 보정
    const vFovRad = (this.camera.fov * Math.PI) / 180;
    const hFovRad = 2 * Math.atan(Math.tan(vFovRad / 2) * Math.max(0.55, this.camera.aspect));
    const islandHalfExtent = 6.95;
    const distForHeight = islandHalfExtent / Math.tan(vFovRad / 2);
    const distForWidth = islandHalfExtent / Math.tan(hFovRad / 2);
    const baseRadius = Math.max(distForHeight * 0.92, distForWidth * 0.96, 18.6);
    const radius = baseRadius * this.orbit.zoomMul;
    const sinPhi = Math.sin(this.orbit.phi);
    const cosPhi = Math.cos(this.orbit.phi);

    this.camera.position.set(
      this.cameraTarget.x + Math.sin(this.orbit.theta) * sinPhi * radius,
      this.cameraTarget.y + cosPhi * radius,
      this.cameraTarget.z + Math.cos(this.orbit.theta) * sinPhi * radius,
    );
    this.camera.lookAt(this.cameraTarget);
  }

  getOrCreateTurtle(seatNo) {
    const key = Number(seatNo);
    if (this.turtles.has(key)) return this.turtles.get(key);
    const rig = createTurtleRig3D(key);
    this.turtlesGroup.add(rig.root);
    const entry = {
      rig,
      anim: null,
      lastPos: 0,
      lastStackIdx: 0,
      curX: 0,
      curY: 0.34,
      curZ: 2.75,
      curFacing: Math.PI,
      initialized: false,
    };
    this.turtles.set(key, entry);
    return entry;
  }

  syncState(props) {
    if (this.disposed) return;
    const {
      trackSize = 21,
      activePosition = 0,
      activeSeatNo = 0,
      mySeatNo = 0,
      highlightedSeatNo = null,
      projectedSteps = 0,
      projectedDestination = 0,
      projectedScores = false,
      currentEgg = null,
      finalEggRound = false,
      dice = [],
      isBust = false,
      phase = "ROLLING",
      winnerSeats = [],
      startSeatNos = [],
      visualStacks = new Map(),
      isPlayingChoreography = false,
      hoppingSeats = [],
      stackPopup = null,
      bustEffect = null,
      eggFlight = null,
      finishArchGlow = false,
      dizzySeats = [],
      celebratingSeats = [],
      darkMode = false,
    } = props;

    // 1. 무드 동기화
    const nextMood = finalEggRound ? "sunset" : darkMode ? "night" : "day";
    if (nextMood !== this.mood) {
      this.applyLightingMood(nextMood);
    }
    this.hasEgg = Boolean(currentEgg);

    // 2. 예상 경로 & 디딤돌 하이라이트
    const projectedHops =
      projectedSteps && !isBust && phase !== "FINISHED" && !isPlayingChoreography
        ? computeMaheHopSequence(activePosition, projectedSteps, trackSize).hops.filter((p) => p > 0)
        : [];
    this.island.setTileHighlights({
      activePos: activePosition,
      projectedDest: !isBust && phase !== "FINISHED" && !isPlayingChoreography ? projectedDestination : 0,
      projectedScores,
      archHot: Boolean(projectedScores || finishArchGlow || finalEggRound),
      projectedHops,
    });

    // 3. 3D 주사위 동기화
    this.diceRoller.syncDice(dice, { isBust });

    // 4. 거북이 위치 및 스태킹 동기화
    this.currentStacks = visualStacks;
    this.currentStartSeats = startSeatNos;

    const hoppingSet = new Set((hoppingSeats || []).map(Number));
    const dizzySet = new Set((dizzySeats || []).map(Number));
    const celebratingSet = new Set([...(winnerSeats || []), ...(celebratingSeats || [])].map(Number));
    const seenSeats = new Set();

    // 출발 해변(0번) 거북이 배치
    startSeatNos.forEach((rawSeat, idx) => {
      const seatNo = Number(rawSeat);
      if (!seatNo) return;
      seenSeats.add(seatNo);
      const slot = getMahe3DBeachSlot(idx, startSeatNos.length);
      this.moveTurtleTo(seatNo, {
        pos: 0,
        stackIndex: 0,
        x: slot.x,
        y: slot.y,
        z: slot.z,
        facingY: slot.facingY,
        isHopping: hoppingSet.has(seatNo),
        isMe: seatNo === Number(mySeatNo),
        isActive: seatNo === Number(activeSeatNo),
        isHighlighted: seatNo === Number(highlightedSeatNo),
        isLeader: celebratingSet.has(seatNo),
        isDizzy: dizzySet.has(seatNo),
        isCelebrating: celebratingSet.has(seatNo),
      });
    });

    // 1~20번 트랙 스택 배치
    visualStacks.forEach((seatList, rawPos) => {
      const pos = Number(rawPos);
      const coord = getMahe3DTrackCoords(pos, trackSize);
      (seatList || []).forEach((rawSeat, stackIndex) => {
        const seatNo = Number(rawSeat);
        if (!seatNo) return;
        seenSeats.add(seatNo);
        const isTop = stackIndex === seatList.length - 1;
        this.moveTurtleTo(seatNo, {
          pos,
          stackIndex,
          x: coord.x,
          y: coord.y + stackIndex * TURTLE_STACK_STEP_Y,
          z: coord.z,
          facingY: coord.facingY,
          isHopping: hoppingSet.has(seatNo),
          isMe: seatNo === Number(mySeatNo),
          isActive: seatNo === Number(activeSeatNo) && isTop,
          isHighlighted: seatNo === Number(highlightedSeatNo),
          isLeader: celebratingSet.has(seatNo),
          isDizzy: dizzySet.has(seatNo),
          isCelebrating: celebratingSet.has(seatNo),
        });
      });
    });

    // 사라진 거북이 숨김
    this.turtles.forEach((entry, seatNo) => {
      entry.rig.root.visible = seenSeats.has(seatNo);
    });

    // 5. 단발성 3D VFX 트리거 (중복 방지 키)
    if (stackPopup?.key && stackPopup.key !== this.lastStackPopupKey) {
      this.lastStackPopupKey = stackPopup.key;
      const pt = getMahe3DTrackCoords(stackPopup.pos, trackSize);
      const stackLen = (visualStacks.get(Number(stackPopup.pos)) || []).length;
      this.vfx.emitStackBurst(pt.x, pt.y + Math.max(0, stackLen - 1) * TURTLE_STACK_STEP_Y, pt.z);
    }

    if (bustEffect?.key && bustEffect.key !== this.lastBustKey) {
      this.lastBustKey = bustEffect.key;
      const fromCoord = getMahe3DTrackCoords(bustEffect.fromPos || 1, trackSize);
      // 외곽 바다 방향으로 물보라
      const splashX = fromCoord.x * 1.28;
      const splashZ = fromCoord.z * 1.28;
      this.vfx.emitBustSplash(splashX, splashZ);
    }

    if (finishArchGlow && !this.lastArchGlow) {
      this.vfx.emitFinishFireworks(0, 0.4, -MAHE_3D_TRACK_RADIUS - 0.15);
    }
    this.lastArchGlow = Boolean(finishArchGlow);

    if (eggFlight?.key && eggFlight.key !== this.lastEggFlightKey) {
      this.lastEggFlightKey = eggFlight.key;
      const scorer = this.turtles.get(Number(eggFlight.scorerSeatNo));
      const toPt = scorer
        ? { x: scorer.curX, y: scorer.curY + 0.9, z: scorer.curZ }
        : { x: 0, y: 1.5, z: -MAHE_3D_TRACK_RADIUS };
      this.vfx.launchFlyingEgg(
        { x: MAHE_3D_SHRINE_CENTER.x, y: 1.8, z: MAHE_3D_SHRINE_CENTER.z },
        toPt,
      );
      this.vfx.emitFinishFireworks(0, 0.4, -MAHE_3D_TRACK_RADIUS - 0.15);
    }

    this.emitProjectedLabels(true);
  }

  moveTurtleTo(seatNo, target) {
    const entry = this.getOrCreateTurtle(seatNo);
    const { rig } = entry;
    rig.setFlags(target);

    const posChanged = entry.lastPos !== target.pos || entry.lastStackIdx !== target.stackIndex;
    const dist = Math.hypot(target.x - entry.curX, target.z - entry.curZ);

    if (!entry.initialized) {
      entry.initialized = true;
      entry.curX = target.x;
      entry.curY = target.y;
      entry.curZ = target.z;
      entry.curFacing = target.facingY;
      rig.root.position.set(target.x, target.y, target.z);
      rig.root.rotation.y = target.facingY;
    } else if (posChanged && dist > 0.05) {
      const isBustReturn = target.pos === 0 && entry.lastPos > 0;
      entry.anim = {
        elapsed: 0,
        duration: isBustReturn ? 0.56 : 0.24,
        fromX: entry.curX,
        fromY: entry.curY,
        fromZ: entry.curZ,
        toX: target.x,
        toY: target.y,
        toZ: target.z,
        fromFacing: entry.curFacing,
        toFacing: target.facingY,
        arcHeight: isBustReturn ? 2.2 : 0.88 + target.stackIndex * 0.18,
        spinFull: isBustReturn,
        squashOnLand: true,
      };
    } else if (!entry.anim) {
      entry.curX = target.x;
      entry.curY = target.y;
      entry.curZ = target.z;
      entry.curFacing = target.facingY;
      rig.root.position.set(target.x, target.y, target.z);
      rig.root.rotation.y = target.facingY;
    }

    entry.lastPos = target.pos;
    entry.lastStackIdx = target.stackIndex;
  }

  emitProjectedLabels(force = false) {
    if (!this.onProjectLabels || this.disposed) return;
    const now = performance.now();
    if (!force && now - this.lastLabelEmitMs < 90) return;
    this.lastLabelEmitMs = now;

    const projectToPct = (x, y, z) => {
      const v = new Vector3(x, y, z).project(this.camera);
      return {
        xPct: (v.x * 0.5 + 0.5) * 100,
        yPct: (-v.y * 0.5 + 0.5) * 100,
        visible: v.z < 1,
      };
    };

    const stacksOut = [];
    this.currentStacks.forEach((seatList, rawPos) => {
      const pos = Number(rawPos);
      if (!seatList?.length) return;
      const topSeat = Number(seatList[seatList.length - 1]);
      const entry = this.turtles.get(topSeat);
      const coord = getMahe3DTrackCoords(pos, this.trackSize);
      const lx = entry ? entry.curX : coord.x;
      const ly = (entry ? entry.curY : coord.y + (seatList.length - 1) * TURTLE_STACK_STEP_Y) + 0.72;
      const lz = entry ? entry.curZ : coord.z;
      const pt = projectToPct(lx, ly, lz);
      stacksOut.push({
        pos,
        seats: seatList.map(Number),
        topSeat,
        xPct: pt.xPct,
        yPct: pt.yPct,
      });
    });

    const shrinePt = projectToPct(MAHE_3D_SHRINE_CENTER.x, 2.75, MAHE_3D_SHRINE_CENTER.z);
    const beachPt = projectToPct(0, 0.95, 3.35);

    this.onProjectLabels({
      stacks: stacksOut,
      shrine: shrinePt,
      beach: beachPt,
      beachCount: this.currentStartSeats.length,
    });
  }

  loop() {
    if (this.disposed) return;
    this.rafId = window.requestAnimationFrame(() => this.loop());

    const now = performance.now();
    const dt = Math.min(0.05, Math.max(0.001, (now - this.lastFrameTime) / 1000));
    this.lastFrameTime = now;
    this.elapsed += dt;

    this.updateCameraTransform(0.12);
    this.island.update(this.elapsed, this.hasEgg);
    this.diceRoller.update(dt);
    this.vfx.update(dt);

    let anyTurtleMoving = false;
    this.turtles.forEach((entry) => {
      const { rig } = entry;
      if (!rig.root.visible) return;

      if (entry.anim) {
        anyTurtleMoving = true;
        const a = entry.anim;
        a.elapsed += dt;
        const p = Math.min(1, a.elapsed / a.duration);
        const ease = 1 - Math.pow(1 - p, 2.4);
        const arcY = Math.sin(p * Math.PI) * a.arcHeight;

        entry.curX = a.fromX + (a.toX - a.fromX) * ease;
        entry.curY = a.fromY + (a.toY - a.fromY) * ease + arcY;
        entry.curZ = a.fromZ + (a.toZ - a.fromZ) * ease;
        entry.curFacing = a.fromFacing + shortestAngleDelta(a.fromFacing, a.toFacing) * ease;

        rig.root.position.set(entry.curX, entry.curY, entry.curZ);
        rig.root.rotation.y = entry.curFacing + (a.spinFull ? p * Math.PI * 2 : 0);

        // 공중 스트레치 -> 착지 스쿼시
        if (p < 0.78) {
          const stretch = Math.sin((p / 0.78) * Math.PI) * 0.16;
          rig.bodyPivot.scale.set(1 - stretch * 0.4, 1 + stretch, 1 - stretch * 0.4);
        } else {
          const sq = Math.sin(((p - 0.78) / 0.22) * Math.PI);
          rig.bodyPivot.scale.set(1 + sq * 0.18, 1 - sq * 0.22, 1 + sq * 0.18);
        }

        if (p >= 1) {
          entry.curX = a.toX;
          entry.curY = a.toY;
          entry.curZ = a.toZ;
          entry.curFacing = a.toFacing;
          rig.root.position.set(a.toX, a.toY, a.toZ);
          rig.root.rotation.y = a.toFacing;
          rig.bodyPivot.scale.set(1, 1, 1);
          if (a.squashOnLand && !a.spinFull) {
            this.vfx.emitHopRipple(a.toX, a.toY, a.toZ, "#34d399");
          }
          entry.anim = null;
        }
      } else {
        // 우승 세리머니 점프 / 미세 숨쉬기
        if (rig.state.isCelebrating) {
          const hop = Math.abs(Math.sin(this.elapsed * 5.2 + rig.state.phaseOffset)) * 0.26;
          rig.root.position.y = entry.curY + hop;
        } else {
          rig.root.position.y = entry.curY;
        }
      }

      rig.update(this.elapsed);
    });

    if (anyTurtleMoving || this.dragState.active) {
      this.emitProjectedLabels(false);
    }

    this.renderer.render(this.scene, this.camera);
  }

  dispose() {
    this.disposed = true;
    if (this.rafId) window.cancelAnimationFrame(this.rafId);
    this.canvas.removeEventListener("pointerdown", this._onPointerDown);
    window.removeEventListener("pointermove", this._onPointerMove);
    window.removeEventListener("pointerup", this._onPointerUp);
    this.canvas.removeEventListener("webglcontextlost", this._onContextLost);

    this.island.dispose();
    this.diceRoller.dispose();
    this.vfx.dispose();
    this.envRT?.dispose();
    this.turtles.forEach((entry) => entry.rig.dispose());
    this.turtles.clear();
    this.renderer.dispose();
  }
}

class GroupProxy {
  constructor(scene) {
    this.scene = scene;
  }
  add(obj) {
    this.scene.add(obj);
  }
}
