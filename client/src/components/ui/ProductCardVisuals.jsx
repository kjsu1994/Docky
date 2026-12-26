/**
 * Tactile Miniature Product Previews (Apple / Airbnb / Toss Craft)
 * Clean, understated visual scenes that communicate each product area in 0.2s
 * without dark glowing AI blobs or decorative noise.
 */

export const BoardGameMiniVisual = () => (
    <div className="relative flex h-28 w-full items-center justify-center overflow-hidden rounded-2xl bg-[#F4ECE1] dark:bg-[#231E18]">
        {/* Tactile layered board cards & warm wooden/gem tokens */}
        <div className="relative flex items-center gap-2.5">
            <div className="flex h-16 w-12 -rotate-6 flex-col justify-between rounded-xl border border-[#E3D5C3] bg-[#FFFEFC] p-2 shadow-sm transition-transform duration-300 group-hover:-rotate-12 group-hover:-translate-y-0.5 dark:border-[#3A3229] dark:bg-[#1A1714]">
                <span className="h-2.5 w-2.5 rounded-full bg-[#C85A32]" />
                <div className="space-y-1">
                    <span className="block h-1.5 w-6 rounded-full bg-[#E5DDD2] dark:bg-[#342E27]" />
                    <span className="block h-1.5 w-4 rounded-full bg-[#EFE8DF] dark:bg-[#2A2520]" />
                </div>
            </div>
            <div className="z-10 flex h-[4.5rem] w-14 flex-col items-center justify-center rounded-xl border border-[#DFCBB3] bg-[#181614] text-[#F6F3EE] shadow-md transition-transform duration-300 group-hover:-translate-y-1 dark:border-[#4A3F33] dark:bg-[#F6F3EE] dark:text-[#181614]">
                <div className="grid grid-cols-2 gap-1.5">
                    <span className="h-2 w-2 rounded-full bg-[#F4C495] dark:bg-[#C85A32]" />
                    <span className="h-2 w-2 rounded-full bg-current opacity-85" />
                    <span className="h-2 w-2 rounded-full bg-current opacity-85" />
                    <span className="h-2 w-2 rounded-full bg-[#F4C495] dark:bg-[#C85A32]" />
                </div>
            </div>
            <div className="flex h-16 w-12 rotate-6 flex-col justify-between rounded-xl border border-[#E3D5C3] bg-[#FFFEFC] p-2 shadow-sm transition-transform duration-300 group-hover:rotate-12 group-hover:-translate-y-0.5 dark:border-[#3A3229] dark:bg-[#1A1714]">
                <span className="ml-auto h-2.5 w-2.5 rounded-full bg-emerald-600/80" />
                <div className="space-y-1">
                    <span className="block h-1.5 w-6 rounded-full bg-[#E5DDD2] dark:bg-[#342E27]" />
                    <span className="block h-1.5 w-5 rounded-full bg-[#EFE8DF] dark:bg-[#2A2520]" />
                </div>
            </div>
        </div>
    </div>
);

export const CommunityMiniVisual = () => (
    <div className="relative flex h-28 w-full items-center justify-center overflow-hidden rounded-2xl bg-[#F3EBE7] dark:bg-[#221B18]">
        <div className="w-[78%] space-y-2 transition-transform duration-300 group-hover:-translate-y-0.5">
            <div className="flex items-center gap-2 rounded-xl border border-[#E5D8D1] bg-[#FFFEFC] px-3 py-2 shadow-xs dark:border-[#3A2F2A] dark:bg-[#191614]">
                <span className="h-5 w-5 shrink-0 rounded-full bg-[#C85A32]/15 text-[10px] font-bold text-[#C85A32] flex items-center justify-center">Q</span>
                <div className="min-w-0 flex-1 space-y-1">
                    <span className="block h-1.5 w-4/5 rounded-full bg-[#2C2824]/75 dark:bg-[#E7E0D7]/80" />
                    <span className="block h-1.5 w-1/2 rounded-full bg-[#CFC6BA] dark:bg-[#49423B]" />
                </div>
            </div>
            <div className="flex items-center gap-2 rounded-xl border border-[#E5D8D1]/80 bg-[#FFFEFC]/85 px-3 py-2 dark:border-[#3A2F2A]/80 dark:bg-[#191614]/80">
                <span className="h-5 w-5 shrink-0 rounded-full bg-[#181614]/10 dark:bg-white/15" />
                <div className="min-w-0 flex-1 space-y-1">
                    <span className="block h-1.5 w-3/4 rounded-full bg-[#2C2824]/55 dark:bg-[#E7E0D7]/55" />
                    <span className="block h-1.5 w-2/5 rounded-full bg-[#DDD5CA] dark:bg-[#3A342E]" />
                </div>
            </div>
        </div>
    </div>
);

export const ChatMiniVisual = () => (
    <div className="relative flex h-28 w-full items-center justify-center overflow-hidden rounded-2xl bg-[#EBF1EE] dark:bg-[#18211D]">
        <div className="w-[78%] space-y-2 transition-transform duration-300 group-hover:-translate-y-0.5">
            <div className="w-4/5 rounded-2xl rounded-tl-md border border-[#D4E2DA] bg-[#FFFEFC] px-3 py-2 shadow-xs dark:border-[#2B3D34] dark:bg-[#151B18]">
                <span className="block h-1.5 w-full rounded-full bg-[#2C2824]/65 dark:bg-[#E7E0D7]/70" />
                <span className="mt-1.5 block h-1.5 w-2/3 rounded-full bg-[#D1CBC2] dark:bg-[#3E4C45]" />
            </div>
            <div className="ml-auto w-3/4 rounded-2xl rounded-tr-md bg-[#181614] px-3 py-2 shadow-sm dark:bg-[#F6F3EE]">
                <span className="block h-1.5 w-5/6 rounded-full bg-white/85 dark:bg-[#181614]/80" />
                <span className="mt-1.5 block h-1.5 w-1/2 rounded-full bg-white/45 dark:bg-[#181614]/45" />
            </div>
        </div>
    </div>
);

export const DiscoveryMiniVisual = () => (
    <div className="relative flex h-28 w-full items-center justify-center overflow-hidden rounded-2xl bg-[#EAEFF3] dark:bg-[#181E24]">
        {/* Crisp architectural street grid + clean location pin */}
        <svg viewBox="0 0 240 112" fill="none" className="absolute inset-0 h-full w-full opacity-55">
            <path d="M0 32 H240 M0 74 H240 M64 0 V112 M168 0 V112" stroke="currentColor" strokeWidth="1" className="text-[#B8C4CE] dark:text-[#33404C]" />
            <path d="M22 96 Q 94 64 128 54 T 222 22" stroke="#C85A32" strokeWidth="2" strokeDasharray="4 4" strokeOpacity="0.65" />
        </svg>
        <div className="relative z-10 flex items-center gap-2 rounded-full border border-white/80 bg-[#FFFEFC] px-3.5 py-2 shadow-md transition-transform duration-300 group-hover:scale-105 dark:border-[#34404C] dark:bg-[#181D22]">
            <span className="h-2.5 w-2.5 rounded-full bg-[#C85A32]" />
            <span className="text-[11px] font-bold tracking-tight text-[#181614] dark:text-[#F6F3EE]">내 주변 탐색</span>
        </div>
    </div>
);

export const StreamingMiniVisual = () => (
    <div className="relative flex h-24 w-full items-center justify-between overflow-hidden rounded-2xl bg-[#181614] px-5 text-[#F6F3EE] dark:bg-[#1E1B18]">
        <div className="space-y-1.5">
            <div className="flex items-center gap-1.5">
                <span className="h-1.5 w-1.5 rounded-full bg-[#E07752]" />
                <span className="text-[11px] font-semibold text-white/70">고화질 스트리밍</span>
            </div>
            <div className="text-base font-extrabold tracking-tight text-white">영상 아카이브</div>
            <div className="text-xs text-white/60">업로드된 영상 바로 시청</div>
        </div>
        <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-white text-[#181614] shadow-md transition-transform duration-300 group-hover:scale-105">
            <svg viewBox="0 0 20 20" fill="currentColor" className="ml-0.5 h-4 w-4">
                <path d="M6.5 4.8a1 1 0 0 1 1.52-.85l7.4 4.7a1 1 0 0 1 0 1.7l-7.4 4.7a1 1 0 0 1-1.52-.85V4.8Z" />
            </svg>
        </span>
    </div>
);
