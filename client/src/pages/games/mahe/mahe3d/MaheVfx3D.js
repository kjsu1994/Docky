import {
  Group,
  LatheGeometry,
  Mesh,
  MeshBasicMaterial,
  MeshStandardMaterial,
  RingGeometry,
  SphereGeometry,
  Vector2,
} from "three";

/**
 * 마헤 3D 파티클·파동·황금 알 비행 이펙트 엔진.
 * - 버스트 3D 물기둥 + 3중 파동 링, 착지 리플, 업기 골드 스파크, 결승 폭죽, 황금 알 비행.
 */
export const createMaheVfx3D = () => {
  const root = new Group();
  const particleGeo = new SphereGeometry(0.11, 8, 6);
  const ringGeo = new RingGeometry(0.28, 0.42, 24);
  ringGeo.rotateX(-Math.PI / 2);

  // 비행용 미니 황금 알 지오메트리
  const eggPts = [];
  for (let i = 0; i <= 14; i += 1) {
    const a = (i / 14) * Math.PI;
    eggPts.push(new Vector2(Math.max(0.001, Math.sin(a) * (0.28 - 0.05 * Math.cos(a))), -Math.cos(a) * 0.36));
  }
  const flyingEggGeo = new LatheGeometry(eggPts, 16);
  const flyingEggMat = new MeshStandardMaterial({
    color: "#fde047",
    emissive: "#f59e0b",
    emissiveIntensity: 0.75,
    metalness: 0.8,
    roughness: 0.2,
  });

  const particles = [];
  const rings = [];
  const flyingEggs = [];

  const spawnParticle = ({ x, y, z, vx, vy, vz, color = "#ffffff", scale = 1, life = 0.7, gravity = 9.5 }) => {
    const mat = new MeshBasicMaterial({ color, transparent: true, opacity: 1 });
    const mesh = new Mesh(particleGeo, mat);
    mesh.position.set(x, y, z);
    mesh.scale.setScalar(scale);
    root.add(mesh);
    particles.push({ mesh, mat, vx, vy, vz, age: 0, life, gravity, baseScale: scale });
  };

  const spawnRing = ({ x, y, z, color = "#38bdf8", maxScale = 3.2, life = 0.65, delay = 0 }) => {
    const mat = new MeshBasicMaterial({ color, transparent: true, opacity: 0.9, side: 2 });
    const mesh = new Mesh(ringGeo, mat);
    mesh.position.set(x, y, z);
    mesh.scale.setScalar(0.35);
    mesh.visible = delay <= 0;
    root.add(mesh);
    rings.push({ mesh, mat, age: -delay, life, maxScale });
  };

  const emitHopRipple = (x, y, z, color = "#34d399") => {
    spawnRing({ x, y: y + 0.03, z, color, maxScale: 2.2, life: 0.45 });
    for (let i = 0; i < 6; i += 1) {
      const a = (i / 6) * Math.PI * 2 + Math.random() * 0.4;
      spawnParticle({
        x,
        y: y + 0.08,
        z,
        vx: Math.cos(a) * (1.2 + Math.random() * 0.8),
        vy: 1.8 + Math.random() * 1.1,
        vz: Math.sin(a) * (1.2 + Math.random() * 0.8),
        color,
        scale: 0.65,
        life: 0.42,
      });
    }
  };

  const emitStackBurst = (x, y, z) => {
    spawnRing({ x, y: y + 0.05, z, color: "#fbbf24", maxScale: 2.8, life: 0.55 });
    spawnRing({ x, y: y + 0.08, z, color: "#fde047", maxScale: 2.1, life: 0.48, delay: 0.08 });
    for (let i = 0; i < 14; i += 1) {
      const a = (i / 14) * Math.PI * 2;
      spawnParticle({
        x,
        y: y + 0.18,
        z,
        vx: Math.cos(a) * (1.8 + Math.random() * 1.2),
        vy: 2.6 + Math.random() * 1.4,
        vz: Math.sin(a) * (1.8 + Math.random() * 1.2),
        color: i % 2 === 0 ? "#fbbf24" : "#ffffff",
        scale: 0.78,
        life: 0.58,
      });
    }
  };

  const emitBustSplash = (x, z) => {
    // 3중 확장 수면 파동 링
    spawnRing({ x, y: 0.08, z, color: "#ecfeff", maxScale: 4.5, life: 0.82, delay: 0 });
    spawnRing({ x, y: 0.07, z, color: "#38bdf8", maxScale: 5.2, life: 0.92, delay: 0.1 });
    spawnRing({ x, y: 0.06, z, color: "#0ea5e9", maxScale: 6.0, life: 1.0, delay: 0.22 });

    // 22개 물기둥 포물선 물방울
    for (let i = 0; i < 22; i += 1) {
      const a = (i / 22) * Math.PI * 2 + Math.random() * 0.35;
      const spd = 1.4 + Math.random() * 2.4;
      spawnParticle({
        x,
        y: 0.18,
        z,
        vx: Math.cos(a) * spd,
        vy: 3.6 + Math.random() * 3.0,
        vz: Math.sin(a) * spd,
        color: i % 3 === 0 ? "#ffffff" : i % 3 === 1 ? "#67e8f9" : "#38bdf8",
        scale: 0.75 + Math.random() * 0.65,
        life: 0.75 + Math.random() * 0.25,
        gravity: 11.5,
      });
    }
  };

  const emitFinishFireworks = (x, y, z) => {
    const palette = ["#fbbf24", "#fde047", "#34d399", "#38bdf8", "#fb7185", "#ffffff"];
    spawnRing({ x, y: y + 0.3, z, color: "#fde047", maxScale: 4.2, life: 0.75 });
    for (let i = 0; i < 26; i += 1) {
      const a = Math.random() * Math.PI * 2;
      const spd = 1.5 + Math.random() * 2.8;
      spawnParticle({
        x,
        y: y + 1.2,
        z,
        vx: Math.cos(a) * spd,
        vy: 2.5 + Math.random() * 3.2,
        vz: Math.sin(a) * spd,
        color: palette[i % palette.length],
        scale: 0.8 + Math.random() * 0.5,
        life: 0.85 + Math.random() * 0.3,
        gravity: 6.8,
      });
    }
  };

  const launchFlyingEgg = (fromPos, toPos) => {
    const mesh = new Mesh(flyingEggGeo, flyingEggMat);
    mesh.position.set(fromPos.x, fromPos.y, fromPos.z);
    mesh.castShadow = true;
    root.add(mesh);
    flyingEggs.push({
      mesh,
      from: { ...fromPos },
      to: { ...toPos },
      age: 0,
      duration: 0.82,
    });
  };

  const update = (dt) => {
    for (let i = particles.length - 1; i >= 0; i -= 1) {
      const p = particles[i];
      p.age += dt;
      if (p.age >= p.life) {
        root.remove(p.mesh);
        p.mat.dispose();
        particles.splice(i, 1);
        continue;
      }
      const ratio = 1 - p.age / p.life;
      p.vy -= p.gravity * dt;
      p.mesh.position.x += p.vx * dt;
      p.mesh.position.y = Math.max(0.04, p.mesh.position.y + p.vy * dt);
      p.mesh.position.z += p.vz * dt;
      p.mesh.scale.setScalar(Math.max(0.05, p.baseScale * ratio));
      p.mat.opacity = ratio;
    }

    for (let i = rings.length - 1; i >= 0; i -= 1) {
      const r = rings[i];
      r.age += dt;
      if (r.age < 0) continue;
      r.mesh.visible = true;
      if (r.age >= r.life) {
        root.remove(r.mesh);
        r.mat.dispose();
        rings.splice(i, 1);
        continue;
      }
      const t = r.age / r.life;
      const eased = 1 - Math.pow(1 - t, 2.5);
      r.mesh.scale.setScalar(0.35 + (r.maxScale - 0.35) * eased);
      r.mat.opacity = (1 - t) * 0.88;
    }

    for (let i = flyingEggs.length - 1; i >= 0; i -= 1) {
      const egg = flyingEggs[i];
      egg.age += dt;
      const t = Math.min(1, egg.age / egg.duration);
      const ease = 1 - Math.pow(1 - t, 2.4);
      const arc = Math.sin(t * Math.PI) * 2.4;
      egg.mesh.position.set(
        egg.from.x + (egg.to.x - egg.from.x) * ease,
        egg.from.y + (egg.to.y - egg.from.y) * ease + arc,
        egg.from.z + (egg.to.z - egg.from.z) * ease,
      );
      egg.mesh.rotation.y += dt * 7.5;
      egg.mesh.scale.setScalar(1 + Math.sin(t * Math.PI) * 0.25);
      if (t >= 1) {
        emitStackBurst(egg.to.x, egg.to.y, egg.to.z);
        root.remove(egg.mesh);
        flyingEggs.splice(i, 1);
      }
    }

    return particles.length > 0 || rings.length > 0 || flyingEggs.length > 0;
  };

  const dispose = () => {
    particles.forEach((p) => { root.remove(p.mesh); p.mat.dispose(); });
    rings.forEach((r) => { root.remove(r.mesh); r.mat.dispose(); });
    flyingEggs.forEach((e) => root.remove(e.mesh));
    particles.length = 0;
    rings.length = 0;
    flyingEggs.length = 0;
    particleGeo.dispose();
    ringGeo.dispose();
    flyingEggGeo.dispose();
    flyingEggMat.dispose();
  };

  return {
    root,
    emitHopRipple,
    emitStackBurst,
    emitBustSplash,
    emitFinishFireworks,
    launchFlyingEgg,
    update,
    dispose,
  };
};
