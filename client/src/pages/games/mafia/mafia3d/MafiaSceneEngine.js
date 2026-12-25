import {
  BoxGeometry,
  ConeGeometry,
  CylinderGeometry,
  Group,
  Mesh,
  MeshBasicMaterial,
  MeshStandardMaterial,
  PointLight,
  RingGeometry,
  SphereGeometry,
} from "three";
import {
  createMarbleTexture,
  createThreeStageRuntime,
  createThreeVfxKit,
} from "../../shared/three3d/index.js";

const get = (obj, snake, camel, fallback = undefined) => obj?.[camel] ?? obj?.[snake] ?? fallback;

/**
 * 마피아(Mafia) Pure Three.js 3D 느와르 마을 광장 디오라마 엔진.
 */
export class MafiaSceneEngine {
  constructor(canvas, { onSelectSeat = null, onProjectLabels = null, onContextLost = null } = {}) {
    this.onSelectSeat = onSelectSeat;
    this.onProjectLabels = onProjectLabels;

    this.villagersGroup = new Group();
    this.vfx = createThreeVfxKit();

    this.lastPhase = "";
    this.lastSig = "";
    this.lastSelectedSeat = 0;
    this.lastLabelEmitMs = 0;
    this.seatAnchors = [];
    this.selectableRings = [];

    this.runtime = createThreeStageRuntime(canvas, {
      fov: 34,
      fitWidth: 4.9,
      fitDepth: 4.6,
      fitHeight: 1.0,
      minDistance: 8.8,
      defaultTheta: 0,
      defaultPhi: 0.72,
      topPhi: 0.26,
      target: [0, 0.38, 0],
      shadowExtent: 10,
      onUpdate: (dt, elapsed) => this.update(dt, elapsed),
      onPick: (hits) => this.handlePick(hits),
      onContextLost,
    });

    this.buildVillagePlaza();
    this.runtime.scene.add(this.villagersGroup, this.vfx.root);
    this.applyPhaseLighting("DISCUSSION");
  }

  buildVillagePlaza() {
    // 광장 석재 바닥 (풀블리드 지평선)
    const plaza = new Mesh(
      new CylinderGeometry(18, 18, 0.34, 48),
      new MeshStandardMaterial({
        map: createMarbleTexture({ base: "#1e293b", vein: "rgba(148,163,184,0.18)", soft: "#0f172a" }),
        roughness: 0.85,
      }),
    );
    plaza.position.y = -0.17;
    plaza.receiveShadow = true;

    // 중앙 모닥불 화로
    const pit = new Mesh(
      new CylinderGeometry(0.65, 0.82, 0.22, 12),
      new MeshStandardMaterial({ color: "#334155", roughness: 0.9 }),
    );
    pit.position.y = 0.11;

    this.flameMesh = new Mesh(
      new ConeGeometry(0.32, 0.78, 7),
      new MeshStandardMaterial({
        color: "#fb923c",
        emissive: "#f97316",
        emissiveIntensity: 1.4,
        roughness: 0.4,
      }),
    );
    this.flameMesh.position.y = 0.56;

    this.fireLight = new PointLight("#fb923c", 2.2, 11);
    this.fireLight.position.set(0, 1.4, 0);

    // 외곽 마을 가옥 실루엣 8채
    const houseMat = new MeshStandardMaterial({ color: "#1e293b", roughness: 0.9 });
    const roofMat = new MeshStandardMaterial({ color: "#0f172a", roughness: 0.85 });
    for (let i = 0; i < 8; i += 1) {
      const a = (i / 8) * Math.PI * 2 + 0.25;
      const hx = Math.cos(a) * 5.8;
      const hz = Math.sin(a) * 5.8;
      const house = new Group();
      const body = new Mesh(new BoxGeometry(1.1, 1.15, 0.95), houseMat);
      body.position.y = 0.57;
      const roof = new Mesh(new ConeGeometry(0.86, 0.65, 4), roofMat);
      roof.position.y = 1.45;
      roof.rotation.y = Math.PI / 4;
      house.add(body, roof);
      house.position.set(hx, 0, hz);
      house.rotation.y = -a + Math.PI / 2;
      this.runtime.scene.add(house);
    }

    this.runtime.scene.add(plaza, pit, this.flameMesh, this.fireLight);
  }

  applyPhaseLighting(phase) {
    const p = String(phase || "").toUpperCase();
    if (p === this.lastPhase) return;
    this.lastPhase = p;
    const isNight = p.startsWith("NIGHT");
    const isDawn = p === "DAWN" || p === "TRIAL_RESULT";
    const isVote = p === "VOTING";

    if (isNight) {
      this.runtime.setLightingPreset({
        bg: "#07030e",
        hemiTop: "#c084fc",
        hemiBottom: "#090412",
        hemiIntensity: 0.48,
        keyColor: p === "NIGHT_MAFIA" ? "#fda4af" : p === "NIGHT_POLICE" ? "#7dd3fc" : "#6ee7b7",
        keyIntensity: 0.88,
        rimColor: "#be123c",
        rimIntensity: 0.8,
        fogColor: "#0a0414",
        fogDensity: 0.025,
      });
    } else if (isDawn || isVote) {
      this.runtime.setLightingPreset({
        bg: "#1e1024",
        hemiTop: "#fed7aa",
        hemiBottom: "#31102f",
        hemiIntensity: 0.78,
        keyColor: "#fb923c",
        keyIntensity: 1.32,
        rimColor: "#f43f5e",
        rimIntensity: 0.65,
        fogColor: null,
      });
    } else {
      this.runtime.setLightingPreset({
        bg: "#0f172a",
        hemiTop: "#e0f2fe",
        hemiBottom: "#1e293b",
        hemiIntensity: 0.96,
        keyColor: "#fff7ed",
        keyIntensity: 1.4,
        rimColor: "#38bdf8",
        rimIntensity: 0.5,
        fogColor: null,
      });
    }
  }

  handlePick(hits) {
    if (!hits || !hits.length) return;
    const seatNo = Number(hits[0].object?.userData?.seatNo || 0);
    if (seatNo > 0 && this.selectableSet.has(seatNo)) {
      this.onSelectSeat?.(seatNo);
    }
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
    mafiaPlayers = [],
    phase = "DISCUSSION",
    mySeatNo = 0,
    selectableSeatNos = [],
    selectedTargetSeatNo = 0,
    voteCounts = {},
  }) {
    this.applyPhaseLighting(phase);
    this.selectableSet = new Set(Array.from(selectableSeatNos || []).map(Number));

    const sig = [
      phase,
      selectedTargetSeatNo,
      [...this.selectableSet].sort().join(","),
      mafiaPlayers.map((p) => `${get(p, "seat_no", "seatNo", 0)}:${get(p, "alive", "alive", true)}`).join("|"),
      Object.entries(voteCounts || {})
        .map(([k, v]) => `${k}=${v}`)
        .sort()
        .join(","),
    ].join("#");

    if (sig === this.lastSig) return;
    this.lastSig = sig;

    this.clearGroup(this.villagersGroup);
    this.seatAnchors = [];
    this.selectableRings = [];
    const pickables = [];

    const count = Math.max(1, mafiaPlayers.length);
    const ringRadius = 3.65;

    mafiaPlayers.forEach((player, idx) => {
      const seatNo = Number(get(player, "seat_no", "seatNo", idx + 1));
      const alive = Boolean(get(player, "alive", "alive", true));
      const isMe = seatNo === Number(mySeatNo);
      const isSelectable = this.selectableSet.has(seatNo);
      const isSelected = Number(selectedTargetSeatNo) === seatNo;
      const votes = Number(voteCounts?.[seatNo] || voteCounts?.[String(seatNo)] || 0);

      const angle = Math.PI / 2 + (idx / count) * Math.PI * 2;
      const sx = Math.cos(angle) * ringRadius;
      const sz = Math.sin(angle) * ringRadius;

      const pedestal = new Mesh(
        new CylinderGeometry(0.46, 0.54, 0.22, 16),
        new MeshStandardMaterial({
          color: isSelected ? "#f43f5e" : isMe ? "#38bdf8" : alive ? "#475569" : "#1e293b",
          emissive: isSelected ? "#e11d48" : isSelectable ? "#f59e0b" : "#000000",
          emissiveIntensity: isSelected ? 0.65 : isSelectable ? 0.22 : 0,
          roughness: 0.45,
        }),
      );
      pedestal.position.set(sx, 0.11, sz);
      pedestal.userData = { seatNo };
      this.villagersGroup.add(pedestal);
      pickables.push(pedestal);

      if (alive) {
        const cloakMat = new MeshStandardMaterial({
          color: isSelected ? "#fb7185" : isMe ? "#0ea5e9" : "#94a3b8",
          roughness: 0.5,
        });
        const body = new Mesh(new CylinderGeometry(0.22, 0.36, 0.94, 12), cloakMat);
        body.position.set(sx, 0.68, sz);
        body.castShadow = true;
        body.userData = { seatNo };

        const head = new Mesh(new SphereGeometry(0.24, 12, 10), cloakMat);
        head.position.set(sx, 1.32, sz);
        head.castShadow = true;
        head.userData = { seatNo };

        // 따뜻한 생존 랜턴
        const lantern = new Mesh(
          new SphereGeometry(0.1, 8, 8),
          new MeshStandardMaterial({
            color: "#fef08a",
            emissive: "#fbbf24",
            emissiveIntensity: 1.2,
          }),
        );
        lantern.position.set(sx * 0.84, 0.52, sz * 0.84);

        this.villagersGroup.add(body, head, lantern);
        pickables.push(body, head);
      } else {
        // 탈락자 묘비 실루엣
        const stone = new Mesh(
          new BoxGeometry(0.38, 0.54, 0.14),
          new MeshStandardMaterial({ color: "#334155", roughness: 0.9 }),
        );
        stone.position.set(sx, 0.46, sz);
        stone.rotation.y = -angle;
        this.villagersGroup.add(stone);
      }

      if (isSelectable || isSelected) {
        const ringColor = isSelected
          ? "#fb7185"
          : String(phase).includes("POLICE")
            ? "#38bdf8"
            : String(phase).includes("DOCTOR")
              ? "#34d399"
              : "#fbbf24";
        const ring = new Mesh(
          new RingGeometry(0.56, 0.72, 24),
          new MeshBasicMaterial({ color: ringColor, transparent: true, opacity: 0.9, side: 2 }),
        );
        ring.rotation.x = -Math.PI / 2;
        ring.position.set(sx, 0.04, sz);
        this.villagersGroup.add(ring);
        this.selectableRings.push(ring);
      }

      if (isSelected && seatNo !== this.lastSelectedSeat) {
        this.lastSelectedSeat = seatNo;
        const beamColor = String(phase).includes("POLICE")
          ? "#38bdf8"
          : String(phase).includes("DOCTOR")
            ? "#34d399"
            : "#f43f5e";
        this.vfx.emitBeam({ x: sx, y: 0.2, z: sz, color: beamColor, height: 4.2, radius: 0.85, life: 1.0 });
      }

      this.seatAnchors.push({ seatNo, x: sx, z: sz, alive, isMe, isSelectable, isSelected, votes });
    });

    if (!selectedTargetSeatNo) this.lastSelectedSeat = 0;
    this.runtime.setPickTargets(pickables);
  }

  update(dt, elapsed) {
    if (this.flameMesh) {
      this.flameMesh.scale.set(
        1 + Math.sin(elapsed * 11) * 0.12,
        1 + Math.cos(elapsed * 9) * 0.18,
        1 + Math.sin(elapsed * 11) * 0.12,
      );
      this.fireLight.intensity = 2.0 + Math.sin(elapsed * 13) * 0.45;
    }
    this.selectableRings.forEach((r) => r.scale.setScalar(1 + Math.sin(elapsed * 5) * 0.12));
    this.vfx.update(dt);

    const now = performance.now();
    if (this.onProjectLabels && now - this.lastLabelEmitMs > 95) {
      this.lastLabelEmitMs = now;
      const seats = this.seatAnchors.map((s) => ({
        ...s,
        ...this.runtime.projectWorldToPct(s.x, 1.38, s.z),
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
