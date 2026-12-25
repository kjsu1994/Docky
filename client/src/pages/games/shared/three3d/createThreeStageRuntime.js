import {
  ACESFilmicToneMapping,
  AmbientLight,
  Color,
  DirectionalLight,
  FogExp2,
  HemisphereLight,
  PCFSoftShadowMap,
  PerspectiveCamera,
  Raycaster,
  Scene,
  SRGBColorSpace,
  Vector2,
  Vector3,
  WebGLRenderer,
} from "three";

let cachedWebGLSupport = null;

export const supportsWebGL = () => {
  if (cachedWebGLSupport !== null) return cachedWebGLSupport;
  if (typeof document === "undefined") {
    cachedWebGLSupport = false;
    return false;
  }
  try {
    const testCanvas = document.createElement("canvas");
    cachedWebGLSupport = Boolean(
      testCanvas.getContext("webgl2") || testCanvas.getContext("webgl"),
    );
  } catch {
    cachedWebGLSupport = false;
  }
  return cachedWebGLSupport;
};

/**
 * Docky 공용 Pure Three.js 3D 스테이지 런타임.
 * - 가로(fitWidth)·세로(fitDepth)·틸트각(phi) 기반 타이트 오토-프레이밍 (화면 85~92% 밀착 채움)
 * - Orbit/Tilt 드래그, 두 손가락 모바일 핀치 줌, + / - 확대·축소(최대 2.2배), 전체화면 휠 줌 지원
 * - Raycaster 클릭/호버, 3D->2D 투영, 3점 조명 프리셋, WebGL 손실 폴백, 완전한 GPU 리소스 해제
 */
export const createThreeStageRuntime = (
  canvas,
  {
    fov = 34,
    near = 0.4,
    far = 140,
    fitRadius = 6.2,
    fitWidth = null,
    fitDepth = null,
    fitHeight = 0.85,
    minDistance = 8.5,
    heightFitMul = 0.88,
    widthFitMul = 0.9,
    defaultTheta = 0,
    defaultPhi = 0.74,
    topPhi = 0.28,
    minTheta = -1.25,
    maxTheta = 1.25,
    minPhi = 0.16,
    maxPhi = 1.16,
    target = [0, 0.2, 0],
    background = "#09111f",
    shadowExtent = 12,
    enableOrbit = true,
    enableWheelZoom = false,
    onUpdate = null,
    onPick = null,
    onHover = null,
    onContextLost = null,
    onResize = null,
  } = {},
) => {
  const scene = new Scene();
  scene.background = new Color(background);

  const camera = new PerspectiveCamera(fov, 1, near, far);
  const cameraTarget = new Vector3(target[0], target[1], target[2]);

  const resolvedFitW = fitWidth ?? fitRadius;
  const resolvedFitD = fitDepth ?? fitRadius;

  const orbit = {
    theta: defaultTheta,
    phi: defaultPhi,
    targetTheta: defaultTheta,
    targetPhi: defaultPhi,
    zoomMul: 1,
    targetZoomMul: 1,
    topView: false,
  };

  let dynamicWheelZoom = Boolean(enableWheelZoom);

  const renderer = new WebGLRenderer({
    canvas,
    antialias: true,
    alpha: false,
    powerPreference: "high-performance",
    preserveDrawingBuffer: true,
  });
  renderer.outputColorSpace = SRGBColorSpace;
  renderer.toneMapping = ACESFilmicToneMapping;
  renderer.toneMappingExposure = 1.1;
  renderer.shadowMap.enabled = true;
  renderer.shadowMap.type = PCFSoftShadowMap;
  renderer.setPixelRatio(Math.min(Math.max(window.devicePixelRatio || 1, 1.5), 2.5));

  // 공용 3점 테이블탑 조명
  const hemiLight = new HemisphereLight("#e2e8f0", "#0f172a", 0.95);
  const ambientLight = new AmbientLight("#ffffff", 0.36);
  const keyLight = new DirectionalLight("#fff7e6", 1.42);
  keyLight.position.set(7.5, 14.5, 8.5);
  keyLight.castShadow = true;
  keyLight.shadow.mapSize.set(2048, 2048);
  keyLight.shadow.camera.near = 1.5;
  keyLight.shadow.camera.far = 46;
  keyLight.shadow.camera.left = -shadowExtent;
  keyLight.shadow.camera.right = shadowExtent;
  keyLight.shadow.camera.top = shadowExtent;
  keyLight.shadow.camera.bottom = -shadowExtent;
  keyLight.shadow.bias = -0.0007;

  const rimLight = new DirectionalLight("#38bdf8", 0.48);
  rimLight.position.set(-9, 7, -8);

  scene.add(hemiLight, ambientLight, keyLight, rimLight);

  const raycaster = new Raycaster();
  const pointerNdc = new Vector2();
  const tmpProj = new Vector3();

  let disposed = false;
  let rafId = 0;
  let lastFrameTime = performance.now();
  let elapsed = 0;
  let pickTargets = [];

  const activePointers = new Map();
  let pinchStartDist = 0;
  let pinchStartZoom = 1;

  const drag = {
    active: false,
    moved: false,
    startX: 0,
    startY: 0,
    lastX: 0,
    lastY: 0,
  };

  const setLightingPreset = ({
    bg,
    hemiTop,
    hemiBottom,
    hemiIntensity,
    ambientIntensity,
    keyColor,
    keyIntensity,
    keyPos,
    rimColor,
    rimIntensity,
    fogColor = null,
    fogDensity = 0,
    exposure = 1.08,
  } = {}) => {
    if (bg) scene.background = new Color(bg);
    if (hemiTop) hemiLight.color.set(hemiTop);
    if (hemiBottom) hemiLight.groundColor.set(hemiBottom);
    if (typeof hemiIntensity === "number") hemiLight.intensity = hemiIntensity;
    if (typeof ambientIntensity === "number") ambientLight.intensity = ambientIntensity;
    if (keyColor) keyLight.color.set(keyColor);
    if (typeof keyIntensity === "number") keyLight.intensity = keyIntensity;
    if (Array.isArray(keyPos) && keyPos.length === 3) keyLight.position.set(keyPos[0], keyPos[1], keyPos[2]);
    if (rimColor) rimLight.color.set(rimColor);
    if (typeof rimIntensity === "number") rimLight.intensity = rimIntensity;
    if (fogColor && fogDensity > 0) {
      scene.fog = new FogExp2(fogColor, fogDensity);
    } else if (fogColor === null) {
      scene.fog = null;
    }
    renderer.toneMappingExposure = exposure;
  };

  const updateCameraTransform = (lerpAlpha = 0.14) => {
    orbit.theta += (orbit.targetTheta - orbit.theta) * lerpAlpha;
    orbit.phi += (orbit.targetPhi - orbit.phi) * lerpAlpha;
    orbit.zoomMul += (orbit.targetZoomMul - orbit.zoomMul) * lerpAlpha;

    const vFovRad = (camera.fov * Math.PI) / 180;
    const hFovRad = 2 * Math.atan(Math.tan(vFovRad / 2) * Math.max(0.5, camera.aspect));

    // 카메라 틸트각(phi)에 따른 Z축 원근 단축을 반영해 보드가 화면을 85~92% 꽉 채우도록 계산
    const cosPhi = Math.cos(orbit.phi);
    const sinPhi = Math.sin(orbit.phi);
    const projectedVertHalf = resolvedFitD * Math.max(0.45, cosPhi) + fitHeight * sinPhi;
    const distForHeight = (projectedVertHalf / Math.tan(vFovRad / 2)) * heightFitMul + resolvedFitD * sinPhi * 0.42;
    const distForWidth = (resolvedFitW / Math.tan(hFovRad / 2)) * widthFitMul;

    const baseRadius = Math.max(distForHeight, distForWidth, minDistance);
    const radius = baseRadius * orbit.zoomMul;

    camera.position.set(
      cameraTarget.x + Math.sin(orbit.theta) * sinPhi * radius,
      cameraTarget.y + cosPhi * radius,
      cameraTarget.z + Math.cos(orbit.theta) * sinPhi * radius,
    );
    camera.lookAt(cameraTarget);
  };

  const resize = () => {
    if (disposed) return;
    const parent = canvas.parentElement;
    if (!parent) return;
    const width = Math.max(220, parent.clientWidth);
    const height = Math.max(200, parent.clientHeight);
    camera.aspect = width / height;
    camera.updateProjectionMatrix();
    renderer.setSize(width, height, false);
    updateCameraTransform(1);
    renderer.render(scene, camera);
    onResize?.(width, height);
  };

  const raycastClient = (clientX, clientY, customTargets = null) => {
    const rect = canvas.getBoundingClientRect();
    if (!rect.width || !rect.height) return [];
    pointerNdc.x = ((clientX - rect.left) / rect.width) * 2 - 1;
    pointerNdc.y = -((clientY - rect.top) / rect.height) * 2 + 1;
    raycaster.setFromCamera(pointerNdc, camera);
    const targets = customTargets || pickTargets;
    if (!targets || targets.length === 0) return [];
    return raycaster.intersectObjects(targets, true);
  };

  const projectWorldToPct = (x, y, z) => {
    tmpProj.set(x, y, z).project(camera);
    const visible = tmpProj.z >= -1 && tmpProj.z <= 1;
    return {
      xPct: (tmpProj.x * 0.5 + 0.5) * 100,
      yPct: (-tmpProj.y * 0.5 + 0.5) * 100,
      visible,
    };
  };

  const clampZoom = (z) => Math.max(0.45, Math.min(1.45, Number(z) || 1));

  const handlePointerDown = (e) => {
    if (e.button !== undefined && e.button !== 0) return;
    activePointers.set(e.pointerId, { x: e.clientX, y: e.clientY });

    if (activePointers.size === 2) {
      const pts = [...activePointers.values()];
      pinchStartDist = Math.hypot(pts[1].x - pts[0].x, pts[1].y - pts[0].y);
      pinchStartZoom = orbit.targetZoomMul;
      drag.active = false;
      drag.moved = true;
      return;
    }

    drag.active = true;
    drag.moved = false;
    drag.startX = e.clientX;
    drag.startY = e.clientY;
    drag.lastX = e.clientX;
    drag.lastY = e.clientY;
  };

  const handlePointerMove = (e) => {
    if (activePointers.has(e.pointerId)) {
      activePointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
    }

    if (activePointers.size === 2 && pinchStartDist > 8) {
      const pts = [...activePointers.values()];
      const curDist = Math.hypot(pts[1].x - pts[0].x, pts[1].y - pts[0].y);
      if (curDist > 8) {
        orbit.targetZoomMul = clampZoom(pinchStartZoom * (pinchStartDist / curDist));
      }
      return;
    }

    if (drag.active && enableOrbit) {
      const dx = e.clientX - drag.lastX;
      const dy = e.clientY - drag.lastY;
      drag.lastX = e.clientX;
      drag.lastY = e.clientY;
      if (Math.hypot(e.clientX - drag.startX, e.clientY - drag.startY) > 6) {
        drag.moved = true;
      }
      if (drag.moved) {
        orbit.targetTheta = Math.max(minTheta, Math.min(maxTheta, orbit.targetTheta - dx * 0.0055));
        orbit.targetPhi = Math.max(minPhi, Math.min(maxPhi, orbit.targetPhi - dy * 0.0042));
      }
      return;
    }
    if (onHover && e.target === canvas) {
      const hits = raycastClient(e.clientX, e.clientY);
      onHover(hits, e);
    }
  };

  const handlePointerUp = (e) => {
    activePointers.delete(e.pointerId);
    if (activePointers.size < 2) {
      pinchStartDist = 0;
    }
    if (!drag.active) return;
    const wasClick = !drag.moved;
    drag.active = false;
    if (wasClick && onPick) {
      const hits = raycastClient(e.clientX, e.clientY);
      onPick(hits, e);
    }
  };

  const handleWheel = (e) => {
    if (!dynamicWheelZoom && !e.ctrlKey && !e.metaKey) return;
    e.preventDefault();
    const delta = Math.sign(e.deltaY) * 0.1;
    orbit.targetZoomMul = clampZoom(orbit.targetZoomMul + delta);
  };

  const handleContextLost = (e) => {
    e.preventDefault();
    onContextLost?.();
  };

  canvas.addEventListener("pointerdown", handlePointerDown);
  window.addEventListener("pointermove", handlePointerMove);
  window.addEventListener("pointerup", handlePointerUp);
  window.addEventListener("pointercancel", handlePointerUp);
  canvas.addEventListener("wheel", handleWheel, { passive: false });
  canvas.addEventListener("webglcontextlost", handleContextLost);

  const ro = typeof ResizeObserver !== "undefined" ? new ResizeObserver(() => resize()) : null;
  if (ro && canvas.parentElement) {
    ro.observe(canvas.parentElement);
  }

  resize();

  const loop = () => {
    if (disposed) return;
    rafId = requestAnimationFrame(loop);
    const now = performance.now();
    const dt = Math.min(0.05, Math.max(0.001, (now - lastFrameTime) / 1000));
    lastFrameTime = now;
    if (typeof document !== "undefined" && document.hidden) return;
    elapsed += dt;
    updateCameraTransform(0.14);
    onUpdate?.(dt, elapsed);
    renderer.render(scene, camera);
  };
  rafId = requestAnimationFrame(loop);

  const toggleTopView = () => {
    orbit.topView = !orbit.topView;
    orbit.targetPhi = orbit.topView ? topPhi : defaultPhi;
    orbit.targetTheta = defaultTheta;
    return orbit.topView;
  };

  const resetCamera = () => {
    orbit.topView = false;
    orbit.targetTheta = defaultTheta;
    orbit.targetPhi = defaultPhi;
    orbit.targetZoomMul = 1;
  };

  const setZoom = (zoomMul) => {
    orbit.targetZoomMul = clampZoom(zoomMul);
  };

  const zoomIn = () => {
    orbit.targetZoomMul = clampZoom(orbit.targetZoomMul - 0.18);
    return Math.round((1 / orbit.targetZoomMul) * 100);
  };

  const zoomOut = () => {
    orbit.targetZoomMul = clampZoom(orbit.targetZoomMul + 0.18);
    return Math.round((1 / orbit.targetZoomMul) * 100);
  };

  const setWheelZoomEnabled = (enabled) => {
    dynamicWheelZoom = Boolean(enabled);
  };

  const setPickTargets = (targets) => {
    pickTargets = Array.isArray(targets) ? targets : [];
  };

  const dispose = () => {
    if (disposed) return;
    disposed = true;
    cancelAnimationFrame(rafId);
    ro?.disconnect();
    canvas.removeEventListener("pointerdown", handlePointerDown);
    window.removeEventListener("pointermove", handlePointerMove);
    window.removeEventListener("pointerup", handlePointerUp);
    window.removeEventListener("pointercancel", handlePointerUp);
    canvas.removeEventListener("wheel", handleWheel);
    canvas.removeEventListener("webglcontextlost", handleContextLost);

    scene.traverse((obj) => {
      if (obj.geometry) obj.geometry.dispose();
      if (obj.material) {
        const mats = Array.isArray(obj.material) ? obj.material : [obj.material];
        mats.forEach((m) => {
          if (m.map && !m.map.userData?.sharedCache) m.map.dispose();
          if (m.roughnessMap && !m.roughnessMap.userData?.sharedCache) m.roughnessMap.dispose();
          m.dispose?.();
        });
      }
    });
    renderer.dispose();
  };

  return {
    scene,
    camera,
    cameraTarget,
    renderer,
    orbit,
    lights: { hemiLight, ambientLight, keyLight, rimLight },
    setLightingPreset,
    setPickTargets,
    raycastClient,
    projectWorldToPct,
    toggleTopView,
    resetCamera,
    setZoom,
    zoomIn,
    zoomOut,
    setWheelZoomEnabled,
    resize,
    dispose,
  };
};
