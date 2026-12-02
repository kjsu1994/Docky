/**
 * 라스베가스 좌석별 컬러 주사위 팔레트 및 6대 그랜드 스트립 카지노 테마.
 * - 마헤 거북이와 동일하게 각 플레이어에게 강렬한 고유 색상 + 흰색 외곽선 대비를 부여해
 *   모바일/데스크톱·라이트/다크 어디서나 0.1초 만에 소유자를 구분할 수 있게 한다.
 */
export const LAS_VEGAS_PLAYER_PALETTES = [
    { name: "루비", fill: "#e11d48", hi: "#fda4af", stroke: "#881337", pip: "#ffffff", ring: "ring-rose-400/70", badge: "bg-rose-600 text-white" },
    { name: "사파이어", fill: "#0284c7", hi: "#7dd3fc", stroke: "#0c4a6e", pip: "#ffffff", ring: "ring-sky-400/70", badge: "bg-sky-600 text-white" },
    { name: "에메랄드", fill: "#059669", hi: "#6ee7b7", stroke: "#064e3b", pip: "#ffffff", ring: "ring-emerald-400/70", badge: "bg-emerald-600 text-white" },
    { name: "골드", fill: "#d97706", hi: "#fde68a", stroke: "#78350f", pip: "#ffffff", ring: "ring-amber-400/70", badge: "bg-amber-600 text-white" },
    { name: "아메시스트", fill: "#7c3aed", hi: "#ddd6fe", stroke: "#4c1d95", pip: "#ffffff", ring: "ring-violet-400/70", badge: "bg-violet-600 text-white" },
    { name: "시안", fill: "#0891b2", hi: "#a5f3fc", stroke: "#164e63", pip: "#ffffff", ring: "ring-cyan-400/70", badge: "bg-cyan-600 text-white" },
];

export const getLasVegasPlayerPalette = (seatNo = 1) => (
    LAS_VEGAS_PLAYER_PALETTES[(Math.max(1, Number(seatNo) || 1) - 1) % LAS_VEGAS_PLAYER_PALETTES.length]
    || LAS_VEGAS_PLAYER_PALETTES[0]
);

export const LAS_VEGAS_CASINO_THEMES = {
    1: {
        name: "벨라지오",
        subtitle: "분수 골드 살롱",
        accent: "#facc15",
        felt: "from-[#0b3b34] via-[#0a2c2c] to-[#0b1726]",
        border: "border-amber-400/35",
    },
    2: {
        name: "시저스 팰리스",
        subtitle: "임페리얼 로즈 홀",
        accent: "#fb7185",
        felt: "from-[#35162a] via-[#221226] to-[#0f1628]",
        border: "border-rose-400/35",
    },
    3: {
        name: "베네시안",
        subtitle: "라군 사파이어 데크",
        accent: "#38bdf8",
        felt: "from-[#0b3047] via-[#0c233a] to-[#0b1526]",
        border: "border-sky-400/35",
    },
    4: {
        name: "MGM 그랜드",
        subtitle: "에메랄드 VIP 벨벳",
        accent: "#34d399",
        felt: "from-[#0a3c2d] via-[#082c24] to-[#0b1726]",
        border: "border-emerald-400/35",
    },
    5: {
        name: "윈 라스베가스",
        subtitle: "앰버 버건디 라운지",
        accent: "#fb923c",
        felt: "from-[#3a2013] via-[#261614] to-[#101626]",
        border: "border-orange-400/35",
    },
    6: {
        name: "아리아",
        subtitle: "미드나잇 아메시스트",
        accent: "#c084fc",
        felt: "from-[#281845] via-[#1c1434] to-[#0e1526]",
        border: "border-violet-400/35",
    },
};

export const LAS_VEGAS_AI_SEAT_NAMES = {
    2: "AI Nora",
    3: "AI Rook",
    4: "AI Sia",
    5: "AI Leo",
    6: "AI Mira",
};

export const formatCompactWon = (amount) => {
    const num = Number(amount || 0);
    if (num >= 10000 && num % 10000 === 0) {
        return `${num / 10000}만`;
    }
    return `${num.toLocaleString("ko-KR")}원`;
};
