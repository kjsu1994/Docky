import {
  CanvasTexture,
  ConeGeometry,
  CylinderGeometry,
  Group,
  Mesh,
  MeshStandardMaterial,
  RingGeometry,
  SphereGeometry,
  SRGBColorSpace,
  TorusGeometry,
} from "three";
import { getMaheTurtlePalette } from "../MaheAnimatedTurtle.jsx";

export const TURTLE_STACK_STEP_Y = 0.56;

const createShellTexture = (seatNo, palette) => {
  const canvas = document.createElement("canvas");
  canvas.width = 512;
  canvas.height = 512;
  const ctx = canvas.getContext("2d");
  ctx.scale(2, 2);

  const grad = ctx.createRadialGradient(112, 92, 18, 128, 128, 130);
  grad.addColorStop(0, palette.shellHi);
  grad.addColorStop(0.58, palette.shell);
  grad.addColorStop(1, palette.shellStroke);
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, 256, 256);

  // 등껍질 육각 모자이크 무늬
  ctx.strokeStyle = "rgba(255,255,255,0.42)";
  ctx.lineWidth = 6;
  ctx.beginPath();
  for (let i = 0; i < 6; i += 1) {
    const a = (i / 6) * Math.PI * 2 - Math.PI / 6;
    const x = 128 + Math.cos(a) * 62;
    const y = 128 + Math.sin(a) * 62;
    if (i === 0) ctx.moveTo(x, y);
    else ctx.lineTo(x, y);
  }
  ctx.closePath();
  ctx.stroke();

  // 방사형 세그먼트 선
  for (let i = 0; i < 6; i += 1) {
    const a = (i / 6) * Math.PI * 2 - Math.PI / 6;
    ctx.beginPath();
    ctx.moveTo(128 + Math.cos(a) * 62, 128 + Math.sin(a) * 62);
    ctx.lineTo(128 + Math.cos(a) * 124, 128 + Math.sin(a) * 124);
    ctx.stroke();
  }

  // 등껍질 중앙 고대비 좌석 번호
  ctx.font = "900 72px 'Pretendard', system-ui, sans-serif";
  ctx.textAlign = "center";
  ctx.textBaseline = "middle";
  ctx.lineWidth = 12;
  ctx.strokeStyle = palette.shellStroke;
  ctx.strokeText(String(seatNo), 128, 132);
  ctx.fillStyle = "#ffffff";
  ctx.fillText(String(seatNo), 128, 132);

  const tex = new CanvasTexture(canvas);
  tex.colorSpace = SRGBColorSpace;
  tex.anisotropy = 8;
  tex.needsUpdate = true;
  return tex;
};

/**
 * 닌텐도 피규어 스타일의 3D 마헤 거북이 리그.
 * - 기본 정면 방향은 +Z 축.
 * - 등껍질 6각 패턴 + 좌석 번호, 4개 지느러미 교차 패들링, 눈 깜빡임, 1위 왕관, 내 거북이 오라 링 포함.
 */
export const createTurtleRig3D = (seatNo) => {
  const palette = getMaheTurtlePalette(seatNo);
  const root = new Group();
  root.userData.seatNo = Number(seatNo);

  const bodyPivot = new Group();
  root.add(bodyPivot);

  const shellTex = createShellTexture(seatNo, palette);
  const shellMat = new MeshStandardMaterial({
    map: shellTex,
    roughness: 0.32,
    metalness: 0.08,
  });
  const rimMat = new MeshStandardMaterial({
    color: palette.shellStroke,
    roughness: 0.55,
    metalness: 0.06,
  });
  const bellyMat = new MeshStandardMaterial({
    color: "#fef3c7",
    roughness: 0.72,
  });
  const skinMat = new MeshStandardMaterial({
    color: palette.body,
    roughness: 0.52,
    metalness: 0.04,
  });
  const eyeWhiteMat = new MeshStandardMaterial({ color: "#ffffff", roughness: 0.2 });
  const pupilMat = new MeshStandardMaterial({ color: "#0f172a", roughness: 0.15 });
  const blushMat = new MeshStandardMaterial({ color: "#fb7185", roughness: 0.6 });
  const crownMat = new MeshStandardMaterial({
    color: "#fbbf24",
    emissive: "#d97706",
    emissiveIntensity: 0.35,
    metalness: 0.8,
    roughness: 0.22,
  });

  // 1. 입체 돔 등껍질 (살짝 타원형)
  const shellGeo = new SphereGeometry(0.42, 22, 14, 0, Math.PI * 2, 0, Math.PI * 0.54);
  const shellMesh = new Mesh(shellGeo, shellMat);
  shellMesh.scale.set(0.95, 0.84, 1.12);
  shellMesh.position.y = 0.13;
  shellMesh.rotation.y = Math.PI;
  shellMesh.castShadow = true;
  shellMesh.receiveShadow = true;
  bodyPivot.add(shellMesh);

  // 등껍질 외곽 림 + 크림색 배
  const rimGeo = new TorusGeometry(0.41, 0.055, 8, 24);
  rimGeo.rotateX(Math.PI / 2);
  const rimMesh = new Mesh(rimGeo, rimMat);
  rimMesh.scale.set(0.95, 1, 1.12);
  rimMesh.position.y = 0.14;
  rimMesh.castShadow = true;
  bodyPivot.add(rimMesh);

  const bellyGeo = new CylinderGeometry(0.36, 0.34, 0.11, 18);
  const bellyMesh = new Mesh(bellyGeo, bellyMat);
  bellyMesh.scale.set(0.94, 1, 1.1);
  bellyMesh.position.y = 0.09;
  bodyPivot.add(bellyMesh);

  // 2. 머리 + 눈 + 볼터치
  const headGroup = new Group();
  headGroup.position.set(0, 0.22, 0.52);
  bodyPivot.add(headGroup);

  const headMesh = new Mesh(new SphereGeometry(0.19, 16, 14), skinMat);
  headMesh.scale.set(1.02, 0.92, 1.12);
  headMesh.castShadow = true;
  headGroup.add(headMesh);

  const eyeGroup = new Group();
  headGroup.add(eyeGroup);

  [-0.095, 0.095].forEach((xSide) => {
    const white = new Mesh(new SphereGeometry(0.056, 10, 8), eyeWhiteMat);
    white.position.set(xSide, 0.055, 0.155);
    const pupil = new Mesh(new SphereGeometry(0.032, 8, 8), pupilMat);
    pupil.position.set(xSide * 1.04, 0.058, 0.198);
    const blush = new Mesh(new SphereGeometry(0.035, 8, 6), blushMat);
    blush.scale.set(1.2, 0.65, 0.45);
    blush.position.set(xSide * 1.38, -0.025, 0.12);
    eyeGroup.add(white, pupil);
    headGroup.add(blush);
  });

  // 3. 4개 지느러미 (관절 피벗 포함)
  const flipperGeo = new SphereGeometry(0.14, 10, 8);
  flipperGeo.scale(1.35, 0.36, 0.72);
  const flippers = [
    { name: "fl", x: -0.36, z: 0.24, rotY: 0.35 },
    { name: "fr", x: 0.36, z: 0.24, rotY: -0.35 },
    { name: "bl", x: -0.32, z: -0.26, rotY: -0.3 },
    { name: "br", x: 0.32, z: -0.26, rotY: 0.3 },
  ].map((spec) => {
    const pivot = new Group();
    pivot.position.set(spec.x, 0.1, spec.z);
    pivot.rotation.y = spec.rotY;
    const mesh = new Mesh(flipperGeo, skinMat);
    mesh.position.x = spec.x < 0 ? -0.06 : 0.06;
    mesh.castShadow = true;
    pivot.add(mesh);
    bodyPivot.add(pivot);
    return { pivot, spec };
  });

  // 4. 짧은 꼬리
  const tailGeo = new ConeGeometry(0.07, 0.22, 7);
  tailGeo.rotateX(-Math.PI / 2);
  const tailMesh = new Mesh(tailGeo, skinMat);
  tailMesh.position.set(0, 0.12, -0.5);
  bodyPivot.add(tailMesh);

  // 5. 1위 / 승자 황금 왕관
  const crownGroup = new Group();
  crownGroup.position.set(0, 0.51, 0.02);
  crownGroup.visible = false;
  const crownBand = new Mesh(new CylinderGeometry(0.16, 0.13, 0.11, 8), crownMat);
  crownGroup.add(crownBand);
  for (let i = 0; i < 4; i += 1) {
    const a = (i / 4) * Math.PI * 2;
    const tip = new Mesh(new ConeGeometry(0.055, 0.12, 5), crownMat);
    tip.position.set(Math.cos(a) * 0.11, 0.09, Math.sin(a) * 0.11);
    crownGroup.add(tip);
  }
  bodyPivot.add(crownGroup);

  // 6. 바닥 오라 링 (내 거북이 = 스카이, 강조 = 골드, 현재 차례 = 에메랄드)
  const auraGeo = new RingGeometry(0.5, 0.64, 24);
  auraGeo.rotateX(-Math.PI / 2);
  const auraMat = new MeshStandardMaterial({
    color: "#38bdf8",
    emissive: "#0284c7",
    emissiveIntensity: 0.85,
    transparent: true,
    opacity: 0,
    roughness: 0.3,
  });
  const auraRing = new Mesh(auraGeo, auraMat);
  auraRing.position.y = 0.025;
  root.add(auraRing);

  // Raycaster 클릭 시 좌석 번호 탐색 지원
  root.traverse((obj) => {
    obj.userData.seatNo = Number(seatNo);
  });

  const state = {
    isHopping: false,
    isDizzy: false,
    isCelebrating: false,
    isMe: false,
    isActive: false,
    isHighlighted: false,
    stackIndex: 0,
    phaseOffset: Number(seatNo) * 1.37,
  };

  const setFlags = ({
    isMe = false,
    isActive = false,
    isHighlighted = false,
    isLeader = false,
    isHopping = false,
    isDizzy = false,
    isCelebrating = false,
    stackIndex = 0,
  }) => {
    state.isMe = isMe;
    state.isActive = isActive;
    state.isHighlighted = isHighlighted;
    state.isHopping = isHopping;
    state.isDizzy = isDizzy;
    state.isCelebrating = isCelebrating;
    state.stackIndex = stackIndex;

    crownGroup.visible = Boolean(isLeader || isCelebrating);

    if (isHighlighted) {
      auraMat.color.set("#fde047");
      auraMat.emissive.set("#f59e0b");
      auraMat.opacity = 0.95;
    } else if (isActive) {
      auraMat.color.set("#34d399");
      auraMat.emissive.set("#10b981");
      auraMat.opacity = 0.8;
    } else if (isMe) {
      auraMat.color.set("#38bdf8");
      auraMat.emissive.set("#0284c7");
      auraMat.opacity = 0.72;
    } else {
      auraMat.opacity = 0;
    }
  };

  const update = (elapsed) => {
    const t = elapsed + state.phaseOffset;

    // 지느러미 패들링 (점프 시 고속, 대기 시 여유롭게)
    const speed = state.isHopping ? 18 : state.isCelebrating ? 13 : 3.2;
    const amp = state.isHopping ? 0.42 : state.isCelebrating ? 0.3 : 0.12;
    flippers.forEach((f, idx) => {
      const sign = idx % 2 === 0 ? 1 : -1;
      f.pivot.rotation.z = Math.sin(t * speed) * amp * sign;
      f.pivot.rotation.y = f.spec.rotY + Math.cos(t * speed) * (amp * 0.45) * sign;
    });

    // 꼬리 살랑임
    tailMesh.rotation.y = Math.sin(t * 4.5) * 0.25;

    // 머리 까딱임 / 어지러움 / 눈 깜빡임
    if (state.isDizzy) {
      headGroup.rotation.z = Math.sin(t * 14) * 0.28;
      headGroup.rotation.y = Math.cos(t * 11) * 0.24;
    } else {
      headGroup.rotation.z = Math.sin(t * 2.1) * 0.05;
      headGroup.rotation.y = Math.sin(t * 1.4) * 0.08;
    }

    const blinkCycle = t % 3.6;
    eyeGroup.scale.y = blinkCycle > 3.46 ? 0.12 : 1;

    // 왕관 회전 & 우승 바운스
    if (crownGroup.visible) {
      crownGroup.rotation.y = elapsed * 1.4;
    }

    // 오라 링 숨쉬기
    if (auraMat.opacity > 0.01) {
      const pulse = 1 + Math.sin(elapsed * 4.2) * 0.07;
      auraRing.scale.set(pulse, pulse, 1);
    }
  };

  const dispose = () => {
    shellTex.dispose();
    root.traverse((obj) => {
      if (obj.isMesh) {
        obj.geometry?.dispose?.();
        if (Array.isArray(obj.material)) obj.material.forEach((m) => m?.dispose?.());
        else obj.material?.dispose?.();
      }
    });
  };

  return {
    seatNo: Number(seatNo),
    root,
    bodyPivot,
    crownGroup,
    state,
    setFlags,
    update,
    dispose,
  };
};
