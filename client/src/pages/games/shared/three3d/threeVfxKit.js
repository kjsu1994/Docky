import {
  CylinderGeometry,
  DoubleSide,
  Group,
  Mesh,
  MeshBasicMaterial,
  MeshStandardMaterial,
  RingGeometry,
  SphereGeometry,
} from "three";

/**
 * 공용 3D 테이블탑 VFX 엔진.
 * - 충격파 링, 스파클/폭죽 파티클, 포물선 토큰(코인/칩/자원 오브) 비행, 스포트라이트 빔을 제공한다.
 */
export const createThreeVfxKit = () => {
  const root = new Group();
  const particleGeo = new SphereGeometry(0.11, 8, 6);
  const ringGeo = new RingGeometry(0.28, 0.44, 28);
  ringGeo.rotateX(-Math.PI / 2);
  const discGeo = new CylinderGeometry(0.26, 0.26, 0.08, 18);
  const beamGeo = new CylinderGeometry(0.18, 0.65, 1, 20, 1, true);

  const particles = [];
  const rings = [];
  const arcs = [];
  const beams = [];

  const emitRing = ({ x = 0, y = 0.08, z = 0, color = "#fbbf24", maxScale = 2.6, life = 0.55, delay = 0 } = {}) => {
    const mat = new MeshBasicMaterial({ color, transparent: true, opacity: 0.9, side: DoubleSide });
    const mesh = new Mesh(ringGeo, mat);
    mesh.position.set(x, y, z);
    mesh.scale.setScalar(0.32);
    mesh.visible = delay <= 0;
    root.add(mesh);
    rings.push({ mesh, mat, age: -delay, life, maxScale });
  };

  const emitBurst = ({
    x = 0,
    y = 0.2,
    z = 0,
    color = "#fbbf24",
    colors = null,
    count = 14,
    speed = 2.0,
    upSpeed = 2.6,
    gravity = 9.2,
    scale = 0.78,
    life = 0.6,
  } = {}) => {
    const palette = Array.isArray(colors) && colors.length > 0 ? colors : [color, "#ffffff"];
    for (let i = 0; i < count; i += 1) {
      const a = (i / count) * Math.PI * 2 + Math.random() * 0.45;
      const spd = speed * (0.65 + Math.random() * 0.75);
      const mat = new MeshBasicMaterial({
        color: palette[i % palette.length],
        transparent: true,
        opacity: 1,
      });
      const mesh = new Mesh(particleGeo, mat);
      mesh.position.set(x, y, z);
      mesh.scale.setScalar(scale);
      root.add(mesh);
      particles.push({
        mesh,
        mat,
        vx: Math.cos(a) * spd,
        vy: upSpeed * (0.65 + Math.random() * 0.7),
        vz: Math.sin(a) * spd,
        age: 0,
        life: life * (0.8 + Math.random() * 0.35),
        gravity,
        baseScale: scale,
      });
    }
  };

  const emitFireworks = ({ x = 0, y = 1.0, z = 0 } = {}) => {
    const colors = ["#fbbf24", "#fde047", "#34d399", "#38bdf8", "#fb7185", "#ffffff"];
    emitRing({ x, y: Math.max(0.12, y - 0.5), z, color: "#fde047", maxScale: 4.0, life: 0.72 });
    emitBurst({ x, y, z, colors, count: 24, speed: 2.6, upSpeed: 3.1, gravity: 6.4, scale: 0.9, life: 0.9 });
  };

  const emitArcToken = ({
    from = { x: 0, y: 0.5, z: 3 },
    to = { x: 0, y: 0.5, z: 0 },
    color = "#f59e0b",
    duration = 0.52,
    arcHeight = 1.9,
    scale = 1,
    metallic = true,
  } = {}) => {
    const mat = new MeshStandardMaterial({
      color,
      emissive: color,
      emissiveIntensity: 0.25,
      metalness: metallic ? 0.78 : 0.15,
      roughness: metallic ? 0.22 : 0.4,
    });
    const mesh = new Mesh(discGeo, mat);
    mesh.scale.setScalar(scale);
    mesh.position.set(from.x, from.y, from.z);
    mesh.castShadow = true;
    root.add(mesh);
    arcs.push({ mesh, mat, from: { ...from }, to: { ...to }, age: 0, duration, arcHeight });
  };

  const emitBeam = ({ x = 0, y = 0, z = 0, color = "#38bdf8", height = 4.6, radius = 1.0, life = 0.9 } = {}) => {
    const mat = new MeshBasicMaterial({
      color,
      transparent: true,
      opacity: 0.36,
      side: DoubleSide,
      depthWrite: false,
    });
    const mesh = new Mesh(beamGeo, mat);
    mesh.scale.set(radius, height, radius);
    mesh.position.set(x, y + height / 2, z);
    root.add(mesh);
    beams.push({ mesh, mat, age: 0, life });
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
      const eased = 1 - Math.pow(1 - t, 2.4);
      r.mesh.scale.setScalar(0.32 + (r.maxScale - 0.32) * eased);
      r.mat.opacity = (1 - t) * 0.88;
    }

    for (let i = arcs.length - 1; i >= 0; i -= 1) {
      const a = arcs[i];
      a.age += dt;
      const t = Math.min(1, a.age / a.duration);
      const ease = 1 - Math.pow(1 - t, 2.3);
      const arc = Math.sin(t * Math.PI) * a.arcHeight;
      a.mesh.position.set(
        a.from.x + (a.to.x - a.from.x) * ease,
        a.from.y + (a.to.y - a.from.y) * ease + arc,
        a.from.z + (a.to.z - a.from.z) * ease,
      );
      a.mesh.rotation.x += dt * 7.5;
      a.mesh.rotation.z += dt * 5.2;
      if (t >= 1) {
        emitRing({ x: a.to.x, y: a.to.y + 0.05, z: a.to.z, color: a.mat.color.getStyle(), maxScale: 1.6, life: 0.35 });
        root.remove(a.mesh);
        a.mat.dispose();
        arcs.splice(i, 1);
      }
    }

    for (let i = beams.length - 1; i >= 0; i -= 1) {
      const b = beams[i];
      b.age += dt;
      if (b.age >= b.life) {
        root.remove(b.mesh);
        b.mat.dispose();
        beams.splice(i, 1);
        continue;
      }
      const t = b.age / b.life;
      b.mat.opacity = Math.sin(t * Math.PI) * 0.42;
      b.mesh.rotation.y += dt * 1.4;
    }
  };

  const dispose = () => {
    particleGeo.dispose();
    ringGeo.dispose();
    discGeo.dispose();
    beamGeo.dispose();
    [...particles, ...rings, ...arcs, ...beams].forEach((item) => {
      root.remove(item.mesh);
      item.mat.dispose();
    });
    particles.length = 0;
    rings.length = 0;
    arcs.length = 0;
    beams.length = 0;
  };

  return {
    root,
    emitRing,
    emitBurst,
    emitFireworks,
    emitArcToken,
    emitBeam,
    update,
    dispose,
  };
};
