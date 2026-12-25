import {
  ACESFilmicToneMapping,
  AmbientLight,
  DirectionalLight,
  HemisphereLight,
  PCFSoftShadowMap,
  PerspectiveCamera,
  PMREMGenerator,
  Scene,
  SRGBColorSpace,
  TextureLoader,
  WebGLRenderer,
} from "three";
import { RoomEnvironment } from "three/examples/jsm/environments/RoomEnvironment.js";

const loadedImageTextures = new Map();
const textureLoader = new TextureLoader();

/**
 * 스튜디오 일러스트(/images/...)를 SRGB PBR 텍스처로 캐싱 로드한다.
 */
export const loadStudioTexture = (url) => {
  if (!url) return null;
  if (loadedImageTextures.has(url)) return loadedImageTextures.get(url);
  const tex = textureLoader.load(url);
  tex.colorSpace = SRGBColorSpace;
  tex.anisotropy = 4;
  tex.userData = { sharedCache: true };
  loadedImageTextures.set(url, tex);
  return tex;
};

/**
 * Three.js 내장 RoomEnvironment + PMREMGenerator로 실사 스튜디오 IBL 반사맵을 생성해 씬에 부착한다.
 * - 금속(금화·왕관), 세라믹(포커 칩·주사위), 크리스탈, 목재에 AAA급 스튜디오 하이라이트를 즉시 부여한다.
 */
export const attachStudioEnvironment = (renderer, scene) => {
  if (!renderer || !scene) return null;
  const pmrem = new PMREMGenerator(renderer);
  const roomEnv = new RoomEnvironment();
  const envRT = pmrem.fromScene(roomEnv, 0.04);
  scene.environment = envRT.texture;
  roomEnv.dispose();
  pmrem.dispose();
  return envRT;
};

/**
 * 2.5D 고해상도 일러스트 무대 위에 핵심 PBR 3D 히어로 애셋(황동 주화·세라믹 칩·보석 왕관)만
 * 투명 배경(alpha: true)으로 정교하게 합성하는 초경량 AAA 히어로 오버레이 런타임.
 */
export const createHeroOverlayRuntime = (
  canvas,
  {
    fov = 32,
    cameraPos = [0, 2.8, 5.2],
    lookAt = [0, 0.35, 0],
    onUpdate = null,
  } = {},
) => {
  const scene = new Scene();
  const camera = new PerspectiveCamera(fov, 1, 0.2, 40);
  camera.position.set(cameraPos[0], cameraPos[1], cameraPos[2]);
  camera.lookAt(lookAt[0], lookAt[1], lookAt[2]);

  const renderer = new WebGLRenderer({
    canvas,
    antialias: true,
    alpha: true,
    powerPreference: "high-performance",
    preserveDrawingBuffer: true,
  });
  renderer.outputColorSpace = SRGBColorSpace;
  renderer.toneMapping = ACESFilmicToneMapping;
  renderer.toneMappingExposure = 1.18;
  renderer.shadowMap.enabled = true;
  renderer.shadowMap.type = PCFSoftShadowMap;
  renderer.setClearColor(0x000000, 0);
  renderer.setPixelRatio(Math.min(Math.max(window.devicePixelRatio || 1, 1.5), 2.5));

  const envRT = attachStudioEnvironment(renderer, scene);

  const hemi = new HemisphereLight("#fffbeb", "#1e293b", 0.75);
  const amb = new AmbientLight("#ffffff", 0.22);
  const key = new DirectionalLight("#fff7e6", 1.85);
  key.position.set(4.5, 8.5, 6.2);
  key.castShadow = true;
  key.shadow.mapSize.set(512, 512);
  const rim = new DirectionalLight("#fbbf24", 0.95);
  rim.position.set(-5.2, 4.0, -4.5);

  scene.add(hemi, amb, key, rim);

  let disposed = false;
  let rafId = 0;
  let lastTs = performance.now();
  let elapsed = 0;

  const resize = () => {
    if (disposed) return;
    const parent = canvas.parentElement;
    if (!parent) return;
    const w = Math.max(80, parent.clientWidth);
    const h = Math.max(80, parent.clientHeight);
    camera.aspect = w / h;
    camera.updateProjectionMatrix();
    renderer.setSize(w, h, false);
    renderer.render(scene, camera);
  };

  const ro = typeof ResizeObserver !== "undefined" ? new ResizeObserver(() => resize()) : null;
  if (ro && canvas.parentElement) ro.observe(canvas.parentElement);
  resize();

  const loop = () => {
    if (disposed) return;
    rafId = requestAnimationFrame(loop);
    const now = performance.now();
    const dt = Math.min(0.05, Math.max(0.001, (now - lastTs) / 1000));
    lastTs = now;
    if (typeof document !== "undefined" && document.hidden) return;
    elapsed += dt;
    onUpdate?.(dt, elapsed);
    renderer.render(scene, camera);
  };
  rafId = requestAnimationFrame(loop);

  const dispose = () => {
    if (disposed) return;
    disposed = true;
    cancelAnimationFrame(rafId);
    ro?.disconnect();
    envRT?.dispose();
    scene.traverse((obj) => {
      if (obj.geometry) obj.geometry.dispose();
      if (obj.material) {
        const mats = Array.isArray(obj.material) ? obj.material : [obj.material];
        mats.forEach((m) => {
          if (m.map && !m.map.userData?.sharedCache) m.map.dispose();
          m.dispose?.();
        });
      }
    });
    renderer.dispose();
  };

  return { scene, camera, renderer, resize, dispose };
};
