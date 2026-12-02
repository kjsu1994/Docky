import React from "react";

const pipMap = {
    1: [[50, 50]],
    2: [[30, 30], [70, 70]],
    3: [[30, 30], [50, 50], [70, 70]],
    4: [[30, 30], [70, 30], [30, 70], [70, 70]],
    5: [[30, 30], [70, 30], [50, 50], [30, 70], [70, 70]],
    6: [[30, 28], [70, 28], [30, 50], [70, 50], [30, 72], [70, 72]],
};

const moneyPalette = {
    10000: { bg: "from-cyan-500 to-blue-700", border: "border-cyan-200/50", text: "text-white", sub: "text-cyan-100" },
    20000: { bg: "from-emerald-500 to-teal-700", border: "border-emerald-200/50", text: "text-white", sub: "text-emerald-100" },
    30000: { bg: "from-violet-500 to-indigo-700", border: "border-violet-200/50", text: "text-white", sub: "text-violet-100" },
    40000: { bg: "from-amber-500 to-orange-600", border: "border-amber-200/50", text: "text-white", sub: "text-amber-100" },
    50000: { bg: "from-rose-500 to-red-700", border: "border-rose-200/50", text: "text-white", sub: "text-rose-100" },
    60000: { bg: "from-slate-600 to-slate-800", border: "border-slate-300/40", text: "text-white", sub: "text-slate-200" },
    70000: { bg: "from-fuchsia-500 to-pink-700", border: "border-fuchsia-200/50", text: "text-white", sub: "text-fuchsia-100" },
    80000: { bg: "from-lime-500 to-emerald-700", border: "border-lime-200/50", text: "text-white", sub: "text-lime-100" },
    90000: { bg: "from-yellow-300 via-amber-400 to-amber-500", border: "border-yellow-100/80", text: "text-slate-950", sub: "text-amber-950/80" },
};

export const DiceFace = ({ value = 1, size = 48, className = "" }) => {
    const safe = Math.max(1, Math.min(6, Number(value) || 1));
    return (
        <svg viewBox="0 0 100 100" width={size} height={size} className={className} data-smoke="las-vegas-dice-face" aria-label={`${safe}번 주사위`}>
            <defs>
                <linearGradient id={`dice-grad-${safe}`} x1="0%" y1="0%" x2="100%" y2="100%">
                    <stop offset="0%" stopColor="#ffffff" />
                    <stop offset="100%" stopColor="#f3f4f6" />
                </linearGradient>
            </defs>
            <rect x="8" y="8" width="84" height="84" rx="18" fill={`url(#dice-grad-${safe})`} stroke="#cbd5e1" strokeWidth="4" />
            {(pipMap[safe] || []).map((pip, idx) => (
                <circle key={`${safe}-${idx}`} cx={pip[0]} cy={pip[1]} r="7" fill="#0f172a" />
            ))}
        </svg>
    );
};

export const MoneyCard = ({ amount = 10000, compact = false, rankLabel = "", className = "" }) => {
    const numeric = Number(amount || 10000);
    const palette = moneyPalette[numeric] || (numeric >= 90000 ? moneyPalette[90000] : moneyPalette[10000]);
    const shortWon = numeric >= 10000 && numeric % 10000 === 0 ? `${numeric / 10000}만원` : `${numeric.toLocaleString("ko-KR")}원`;

    return (
        <div
            className={`relative overflow-hidden rounded-xl border ${palette.border} bg-gradient-to-br ${palette.bg} ${
                compact ? "min-w-[64px] px-2 py-1.5 sm:min-w-[82px] sm:px-2.5 sm:py-2" : "w-24 p-2"
            } shadow-lg ${className}`}
            data-smoke="las-vegas-money-card"
        >
            {/* 지폐 모서리 미세 장식 */}
            <div className="pointer-events-none absolute -right-2 -top-2 h-6 w-6 rounded-full border border-white/25 bg-white/10" aria-hidden="true" />
            <div className="flex items-center justify-between gap-1">
                <span className={`text-[8px] font-black tracking-tight ${palette.sub}`}>라스베가스</span>
                {rankLabel && (
                    <span className="rounded bg-black/25 px-1 py-0.5 text-[8px] font-black leading-none text-white">
                        {rankLabel}
                    </span>
                )}
            </div>
            <div className={`mt-0.5 whitespace-nowrap text-xs font-black tabular-nums sm:text-sm ${palette.text}`}>
                {compact ? shortWon : `${numeric.toLocaleString("ko-KR")}원`}
            </div>
            <div className="mt-1 h-1 w-full rounded-full bg-white/30" />
        </div>
    );
};

export const DiceCountBadge = ({ value = 1, count = 0 }) => {
    return (
        <div className="inline-flex items-center gap-1 rounded-full bg-white/85 px-2 py-1 text-[11px] font-black text-slate-800 shadow-sm" data-smoke="las-vegas-dice-count-badge">
            <DiceFace value={value} size={18} />
            <span>{count}개</span>
        </div>
    );
};

export const CasinoTableSign = ({ value = 1, hot = false, className = "" }) => {
    const safe = Math.max(1, Math.min(6, Number(value) || 1));
    const accent = hot ? "#facc15" : "#34d399";
    return (
        <svg viewBox="0 0 96 96" className={className} data-smoke="las-vegas-casino-sign-art" role="img" aria-label={`${safe}번 카지노 표지`}>
            <defs>
                <linearGradient id={`casino-sign-${safe}-${hot ? "hot" : "base"}`} x1="0%" y1="0%" x2="100%" y2="100%">
                    <stop offset="0%" stopColor={hot ? "#92400e" : "#065f46"} />
                    <stop offset="55%" stopColor={hot ? "#451a03" : "#0f172a"} />
                    <stop offset="100%" stopColor="#020617" />
                </linearGradient>
            </defs>
            <rect x="6" y="8" width="84" height="78" rx="22" fill={`url(#casino-sign-${safe}-${hot ? "hot" : "base"})`} stroke={accent} strokeWidth="4.5" />
            <rect x="13" y="15" width="70" height="64" rx="16" fill="none" stroke="rgba(255,255,255,0.22)" strokeWidth="1.5" strokeDasharray="4 4" />
            <circle cx="22" cy="24" r="3.6" fill={accent} />
            <circle cx="74" cy="24" r="3.6" fill={accent} />
            <circle cx="22" cy="70" r="2.8" fill={accent} opacity="0.7" />
            <circle cx="74" cy="70" r="2.8" fill={accent} opacity="0.7" />
            <text
                x="48"
                y="57"
                textAnchor="middle"
                fontSize="36"
                fontWeight="900"
                fill="#ffffff"
                stroke="rgba(0,0,0,0.45)"
                strokeWidth="3"
                paintOrder="stroke"
            >
                {safe}
            </text>
            <text x="48" y="74" textAnchor="middle" fontSize="9.5" fontWeight="900" fill={hot ? "#fde68a" : "rgba(255,255,255,0.8)"}>
                카지노
            </text>
        </svg>
    );
};

export const CasinoEmptyLaneArt = ({ lane = "dice", casinoNo = 0, className = "" }) => {
    const isMoney = lane === "money";
    const title = isMoney ? "머니 대기" : "주사위 대기";
    const detail = isMoney ? "정산 카드가 들어오면 보상 총액이 표시됩니다." : "첫 배팅이 놓이면 경쟁 주사위가 표시됩니다.";
    const accent = isMoney ? "#fbbf24" : "#38bdf8";
    const dark = isMoney ? "#78350f" : "#075985";

    return (
        <div
            className={`flex min-h-[48px] w-full items-center gap-2 rounded-xl border border-white/10 bg-white/5 px-2.5 py-2 text-slate-200 ${className}`}
            data-smoke="las-vegas-casino-empty-lane"
            data-lane={lane}
        >
            <svg
                viewBox="0 0 96 56"
                className="h-10 w-16 shrink-0 sm:h-12 sm:w-20"
                role="img"
                aria-label={`${casinoNo || ""}번 카지노 ${title}`}
                data-smoke="las-vegas-casino-empty-lane-art"
            >
                <rect x="4" y="6" width="88" height="44" rx="14" fill="#0f172a" stroke={accent} strokeWidth="3" />
                <path d="M16 40h64" stroke="rgba(255,255,255,.22)" strokeWidth="3" strokeLinecap="round" />
                {isMoney ? (
                    <>
                        <rect x="21" y="17" width="24" height="18" rx="5" fill={dark} stroke="#fde68a" strokeWidth="2" data-smoke="las-vegas-casino-empty-lane-node" />
                        <rect x="38" y="14" width="24" height="18" rx="5" fill="#92400e" stroke="#fde68a" strokeWidth="2" data-smoke="las-vegas-casino-empty-lane-node" />
                        <path d="M27 26h10M44 23h11" stroke="#fde68a" strokeWidth="2.5" strokeLinecap="round" />
                    </>
                ) : (
                    <>
                        <rect x="22" y="15" width="22" height="22" rx="7" fill="#f8fafc" stroke={accent} strokeWidth="2" data-smoke="las-vegas-casino-empty-lane-node" />
                        <circle cx="33" cy="26" r="3" fill="#0f172a" />
                        <rect x="52" y="15" width="22" height="22" rx="7" fill="#e0f2fe" stroke={accent} strokeWidth="2" data-smoke="las-vegas-casino-empty-lane-node" />
                        <circle cx="59" cy="22" r="2.5" fill="#0f172a" />
                        <circle cx="67" cy="30" r="2.5" fill="#0f172a" />
                    </>
                )}
                <text x="48" y="49" textAnchor="middle" fontSize="8" fontWeight="900" fill="#f8fafc">
                    {casinoNo ? `${casinoNo}번` : "카지노"}
                </text>
            </svg>
            <div className="min-w-0">
                <div className="text-[11px] font-black text-white">{title}</div>
                <div className="mt-0.5 line-clamp-2 text-[10px] font-bold leading-snug text-slate-300">{detail}</div>
            </div>
        </div>
    );
};
