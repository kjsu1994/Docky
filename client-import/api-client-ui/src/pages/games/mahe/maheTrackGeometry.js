/**
 * 마헤(Mahe) 열대 섬 디오라마 좌표계 & 원형 트랙 경로 유틸리티.
 * - 12시 정중앙은 황금 결승선 아치 전용 공간으로 두고, 1~20번 디딤돌을 시계 방향으로 균일 배치한다.
 */
export const MAHE_SVG_SIZE = 600;
export const MAHE_CENTER = 300;
export const MAHE_TRACK_RADIUS_PCT = 42.0;
export const MAHE_TRACK_RADIUS_SVG = (MAHE_TRACK_RADIUS_PCT / 100) * MAHE_SVG_SIZE;
export const MAHE_BEACH_POS = { xPct: 50, yPct: 71.5, xSvg: 300, ySvg: 429 };
export const MAHE_SHRINE_POS = { xPct: 50, yPct: 40.5, xSvg: 300, ySvg: 243 };

export const getMaheTrackPoint = (position, trackSize = 21) => {
  const safeTrack = Math.max(2, Number(trackSize) || 21);
  const pos = Number(position) || 0;
  if (pos <= 0) {
    return {
      position: 0,
      xPct: MAHE_BEACH_POS.xPct,
      yPct: MAHE_BEACH_POS.yPct,
      xSvg: MAHE_BEACH_POS.xSvg,
      ySvg: MAHE_BEACH_POS.ySvg,
      angleRad: -Math.PI / 2,
      tangentDeg: 0,
      facingLeft: false,
    };
  }
  const ringCount = safeTrack - 1;
  // +0.5 슬롯 오프셋: 12시 정중앙(-PI/2)을 결승선 아치 전용으로 비워 20번(11:30)과 1번(12:30)이 겹치지 않게 한다.
  const index = (pos - 1) % ringCount;
  const angleRad = ((index + 0.5) / ringCount) * Math.PI * 2 - Math.PI / 2;
  const cos = Math.cos(angleRad);
  const sin = Math.sin(angleRad);
  const xPct = 50 + cos * MAHE_TRACK_RADIUS_PCT;
  const yPct = 50 + sin * MAHE_TRACK_RADIUS_PCT;
  const xSvg = MAHE_CENTER + cos * MAHE_TRACK_RADIUS_SVG;
  const ySvg = MAHE_CENTER + sin * MAHE_TRACK_RADIUS_SVG;
  const tangentDeg = (Math.atan2(cos, -sin) * 180) / Math.PI;
  const facingLeft = cos < 0 && sin > 0.15;

  return {
    position: pos,
    xPct,
    yPct,
    xSvg,
    ySvg,
    angleRad,
    tangentDeg,
    facingLeft,
  };
};

export const computeMaheHopSequence = (fromPos, steps, trackSize = 21) => {
  const safeTrack = Math.max(2, Number(trackSize) || 21);
  const safeFrom = Math.max(0, Number(fromPos) || 0);
  const safeSteps = Math.max(0, Math.min(28, Number(steps) || 0));
  if (safeSteps <= 0) {
    return { hops: [], crossedFinishAt: -1, destination: safeFrom };
  }

  const hops = [];
  let crossedFinishAt = -1;
  for (let step = 1; step <= safeSteps; step += 1) {
    const raw = safeFrom + step;
    if (raw === safeTrack && crossedFinishAt < 0) {
      crossedFinishAt = step - 1;
    }
    hops.push(raw % safeTrack);
  }
  return {
    hops,
    crossedFinishAt,
    destination: (safeFrom + safeSteps) % safeTrack,
  };
};

/**
 * 현재 칸에서 예상 도착 칸까지 해안선 트랙을 따라 이어지는 SVG 점선 경로를 생성한다.
 * - 결승선(20 → 0 → 1)을 중간 경유할 때는 해변으로 꺾이지 않고 12시 결승 아치 외곽 호를 매끄럽게 통과한다.
 */
export const buildMaheProjectedArcPath = (fromPos, steps, trackSize = 21) => {
  const { hops } = computeMaheHopSequence(fromPos, steps, trackSize);
  if (!hops.length) return "";

  const startPos = Number(fromPos) || 0;
  const startPt = getMaheTrackPoint(startPos, trackSize);
  const parts = [`M ${startPt.xSvg.toFixed(1)} ${startPt.ySvg.toFixed(1)}`];

  let prevPos = startPos;
  let prevWasFinishGate = false;

  for (let idx = 0; idx < hops.length; idx += 1) {
    const nextPos = hops[idx];
    const isFinal = idx === hops.length - 1;

    // 결승선 통과 중간 지점(nextPos === 0 && !isFinal): 해변 대신 12시 결승 아치 정점(300, 300 - R)을 통과!
    if (nextPos === 0 && !isFinal) {
      const gateX = MAHE_CENTER;
      const gateY = MAHE_CENTER - MAHE_TRACK_RADIUS_SVG;
      parts.push(`A ${MAHE_TRACK_RADIUS_SVG.toFixed(1)} ${MAHE_TRACK_RADIUS_SVG.toFixed(1)} 0 0 1 ${gateX.toFixed(1)} ${gateY.toFixed(1)}`);
      prevWasFinishGate = true;
      prevPos = 0;
      continue;
    }

    const nextPt = getMaheTrackPoint(nextPos, trackSize);
    if (prevPos === 0 && !prevWasFinishGate) {
      // 출발 해변 → 1번 칸 출발 곡선
      const midX = (startPt.xSvg + nextPt.xSvg) / 2 + 22;
      const midY = (startPt.ySvg + nextPt.ySvg) / 2;
      parts.push(`Q ${midX.toFixed(1)} ${midY.toFixed(1)} ${nextPt.xSvg.toFixed(1)} ${nextPt.ySvg.toFixed(1)}`);
    } else if (nextPos === 0 && isFinal) {
      // 딱 출발 해변(0)에 도착하는 경우: 12시 아치 통과 후 부드럽게 안쪽으로 착지
      const gateX = MAHE_CENTER;
      const gateY = MAHE_CENTER - MAHE_TRACK_RADIUS_SVG;
      parts.push(`A ${MAHE_TRACK_RADIUS_SVG.toFixed(1)} ${MAHE_TRACK_RADIUS_SVG.toFixed(1)} 0 0 1 ${gateX.toFixed(1)} ${gateY.toFixed(1)}`);
    } else {
      parts.push(`A ${MAHE_TRACK_RADIUS_SVG.toFixed(1)} ${MAHE_TRACK_RADIUS_SVG.toFixed(1)} 0 0 1 ${nextPt.xSvg.toFixed(1)} ${nextPt.ySvg.toFixed(1)}`);
    }

    prevWasFinishGate = false;
    prevPos = nextPos;
  }

  return parts.join(" ");
};
