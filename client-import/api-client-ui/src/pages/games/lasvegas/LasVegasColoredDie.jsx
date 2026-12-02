import { getLasVegasPlayerPalette } from "./lasVegasPalette.js";

const PIP_POSITIONS = {
    1: [[50, 50]],
    2: [[31, 31], [69, 69]],
    3: [[31, 31], [50, 50], [69, 69]],
    4: [[31, 31], [69, 31], [31, 69], [69, 69]],
    5: [[31, 31], [69, 31], [50, 50], [31, 69], [69, 69]],
    6: [[31, 27], [69, 27], [31, 50], [69, 50], [31, 73], [69, 73]],
};

/**
 * 고시인성 좌석 컬러 카지노 주사위 SVG.
 * - 흰색 고대비 윤곽선 + 입체 하이라이트 + 선명한 피프(눈)로 다크 벨벳 위에서도 0.1초 만에 식별된다.
 * - `!max-w-none`으로 상위 레이아웃 SVG 축소 규칙에 영향을 받지 않는다.
 */
export const LasVegasColoredDie = ({
    face = 1,
    seatNo = 1,
    size = 28,
    tiedOut = false,
    className = "",
}) => {
    const safeFace = Math.max(1, Math.min(6, Number(face) || 1));
    const palette = getLasVegasPlayerPalette(seatNo);
    const pips = PIP_POSITIONS[safeFace] || PIP_POSITIONS[1];

    return (
        <svg
            viewBox="0 0 100 100"
            width={size}
            height={size}
            className={`!max-w-none shrink-0 overflow-visible drop-shadow-[0_3px_5px_rgba(0,0,0,0.45)] ${
                tiedOut ? "opacity-60 grayscale-[35%]" : ""
            } ${className}`}
            aria-label={`${seatNo}번 좌석 ${safeFace}번 주사위`}
            role="img"
        >
            {/* 흰색 외곽 대비 테두리 */}
            <rect x="6" y="6" width="88" height="88" rx="22" fill="#ffffff" />
            {/* 주사위 본체 */}
            <rect
                x="11"
                y="11"
                width="78"
                height="78"
                rx="18"
                fill={palette.fill}
                stroke={palette.stroke}
                strokeWidth="4"
            />
            {/* 상단 유리 광택 */}
            <path
                d="M22 22 H74 C76 22 78 24 78 26 V32 C60 28 36 30 18 38 V26 C18 24 20 22 22 22 Z"
                fill="rgba(255,255,255,0.28)"
            />
            {/* 주사위 눈(피프) */}
            {pips.map(([cx, cy], idx) => (
                <circle
                    key={`${safeFace}-${idx}`}
                    cx={cx}
                    cy={cy}
                    r="8.2"
                    fill={palette.pip}
                    stroke="rgba(15,23,42,0.35)"
                    strokeWidth="2"
                />
            ))}
            {/* 동점 상쇄 X 오버레이 */}
            {tiedOut && (
                <g stroke="#fb7185" strokeWidth="10" strokeLinecap="round">
                    <line x1="20" y1="20" x2="80" y2="80" />
                    <line x1="80" y1="20" x2="20" y2="80" />
                </g>
            )}
        </svg>
    );
};

export default LasVegasColoredDie;
