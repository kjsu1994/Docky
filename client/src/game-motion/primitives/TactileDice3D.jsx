import { m } from "motion/react";
import { SPRING_DICE_SETTLE } from "../motionTokens.js";

const PIP_LAYOUTS = {
  1: [[50, 50]],
  2: [[28, 28], [72, 72]],
  3: [[28, 28], [50, 50], [72, 72]],
  4: [[28, 28], [72, 28], [28, 72], [72, 72]],
  5: [[28, 28], [72, 28], [50, 50], [28, 72], [72, 72]],
  6: [[28, 25], [72, 25], [28, 50], [72, 50], [28, 75], [72, 75]],
};

// 각 주사위 눈(1~6)이 정면을 향하도록 하는 3D 큐브 목표 회전각
const FACE_ROTATIONS = {
  1: { x: 0, y: 0 },
  2: { x: 0, y: -90 },
  3: { x: -90, y: 0 },
  4: { x: 90, y: 0 },
  5: { x: 0, y: 90 },
  6: { x: 0, y: 180 },
};

const TONE_STYLES = {
  ivory: {
    faceBg: "linear-gradient(145deg, #ffffff 0%, #f1f5f9 68%, #e2e8f0 100%)",
    border: "rgba(148, 163, 184, 0.55)",
    pip: "#0f172a",
    pipOne: "#dc2626",
  },
  gold: {
    faceBg: "linear-gradient(145deg, #fef9c3 0%, #fde047 58%, #f59e0b 100%)",
    border: "rgba(180, 83, 9, 0.5)",
    pip: "#451a03",
    pipOne: "#b91c1c",
  },
  emerald: {
    faceBg: "linear-gradient(145deg, #ecfdf5 0%, #a7f3d0 65%, #34d399 100%)",
    border: "rgba(5, 150, 105, 0.45)",
    pip: "#064e3b",
    pipOne: "#047857",
  },
  crimson: {
    faceBg: "linear-gradient(145deg, #ffe4e6 0%, #fda4af 65%, #fb7185 100%)",
    border: "rgba(190, 18, 60, 0.45)",
    pip: "#4c0519",
    pipOne: "#9f1239",
  },
};

const CubeFace = ({ faceValue, transform, size, palette }) => {
  const pips = PIP_LAYOUTS[faceValue] || PIP_LAYOUTS[1];
  const pipSize = Math.max(4, Math.round(size * 0.175));
  return (
    <span
      className="game-dice-3d-face"
      style={{
        width: size,
        height: size,
        transform,
        background: palette.faceBg,
        borderColor: palette.border,
        borderRadius: Math.max(6, Math.round(size * 0.21)),
      }}
    >
      {pips.map(([cx, cy], idx) => (
        <span
          key={`${faceValue}-${idx}`}
          className="game-dice-3d-pip"
          style={{
            width: pipSize,
            height: pipSize,
            left: `${cx}%`,
            top: `${cy}%`,
            backgroundColor: faceValue === 1 ? palette.pipOne : palette.pip,
          }}
        />
      ))}
    </span>
  );
};

/**
 * 진짜 CSS 3D 6면체 주사위 프리미티브.
 * rollKey가 바뀔 때마다 3축 텀블링 회전 후 스프링 착지한다.
 */
export const TactileDice3D = ({
  value = 1,
  size = 44,
  tone = "ivory",
  rollKey = "",
  index = 0,
  className = "",
  dataSmoke = "las-vegas-dice-face",
  ariaLabel,
}) => {
  const safe = Math.max(1, Math.min(6, Number(value) || 1));
  const half = size / 2;
  const target = FACE_ROTATIONS[safe] || FACE_ROTATIONS[1];
  const palette = TONE_STYLES[tone] || TONE_STYLES.ivory;

  // rollKey 변화마다 한 바퀴 더 회전하는 3축 텀블링 시작각
  const spinOffset = ((index % 3) + 1) * 90;

  return (
    <span
      className={`game-dice-3d-scene inline-flex flex-col items-center justify-center ${className}`}
      style={{ width: size, height: size }}
      data-smoke={dataSmoke}
      role="img"
      aria-label={ariaLabel || `${safe}번 주사위`}
    >
      <m.span
        key={`${rollKey}-${safe}-${index}`}
        className="game-dice-3d-cube"
        style={{ width: size, height: size }}
        initial={{
          rotateX: target.x - 360 - spinOffset,
          rotateY: target.y + 360 + spinOffset,
          rotateZ: index % 2 === 0 ? -18 : 18,
          y: -14,
          scale: 0.86,
        }}
        animate={{
          rotateX: target.x,
          rotateY: target.y,
          rotateZ: 0,
          y: 0,
          scale: 1,
        }}
        transition={{
          ...SPRING_DICE_SETTLE,
          delay: Math.min(0.18, index * 0.035),
        }}
      >
        <CubeFace faceValue={1} transform={`translateZ(${half}px)`} size={size} palette={palette} />
        <CubeFace faceValue={6} transform={`rotateY(180deg) translateZ(${half}px)`} size={size} palette={palette} />
        <CubeFace faceValue={2} transform={`rotateY(90deg) translateZ(${half}px)`} size={size} palette={palette} />
        <CubeFace faceValue={5} transform={`rotateY(-90deg) translateZ(${half}px)`} size={size} palette={palette} />
        <CubeFace faceValue={3} transform={`rotateX(90deg) translateZ(${half}px)`} size={size} palette={palette} />
        <CubeFace faceValue={4} transform={`rotateX(-90deg) translateZ(${half}px)`} size={size} palette={palette} />
      </m.span>
      <m.span
        key={`shadow-${rollKey}-${safe}-${index}`}
        className="game-dice-3d-shadow"
        initial={{ scale: 0.55, opacity: 0.16 }}
        animate={{ scale: 1, opacity: 0.36 }}
        transition={{ duration: 0.36, delay: Math.min(0.18, index * 0.035) }}
      />
    </span>
  );
};

export default TactileDice3D;
