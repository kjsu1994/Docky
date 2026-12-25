import { useEffect, useMemo, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
    BarChart,
    CalendarDays,
    Car,
    CornerDownLeft,
    Dices,
    Film,
    Gamepad2,
    HelpCircle,
    Home,
    LifeBuoy,
    MapPin,
    MessageCircle,
    MessageSquare,
    Moon,
    Newspaper,
    PenSquare,
    Play,
    Search,
    Settings,
    ShieldAlert,
    Sun,
    Trophy,
    User,
    X,
} from "lucide-react";
import { useTheme } from "../contexts/ThemeContext.jsx";
import { trapFocus } from "../utils/focusTrap.js";
import {
    ROOM_RESUME_STORAGE_KEYS,
    isLocalResumeRoomExpired,
    resumeStatusStorageKey,
    resumeTitleStorageKey,
} from "../utils/gameResumeStorage.js";

const RESUME_KEY_META = {
    poker_last_room_id: { title: "포커", to: "/app/poker" },
    las_vegas_last_room_id: { title: "Las Vegas", to: "/app/games/las-vegas" },
    no_thanks_last_room_id: { title: "No Thanks", to: "/app/games/no-thanks" },
    catan_last_room_id: { title: "카탄", to: "/app/games/catan" },
    blokus_last_room_id: { title: "블로커스", to: "/app/games/blokus" },
    mahe_last_room_id: { title: "마헤", to: "/app/games/mahe" },
    dalmuti_last_room_id: { title: "달무티", to: "/app/games/dalmuti" },
    six_nimmt_last_room_id: { title: "6 nimmt!", to: "/app/games/six-nimmt" },
    telestrations_last_room_id: { title: "텔레스트레이션", to: "/app/games/telestrations" },
    mafia_last_room_id: { title: "마피아", to: "/app/games/mafia" },
    splendor_last_room_id: { title: "스플렌더", to: "/app/games/splendor" },
    citadels_last_room_id: { title: "시티델", to: "/app/games/citadels" },
    good_etc_video_arena_last_room_id: { title: "LAN Arena", to: "/app/games/video/arena" },
    good_etc_video_fortress_last_room_id: { title: "Fortress", to: "/app/games/video/fortress" },
    good_etc_video_defense_last_room_id: { title: "Defense", to: "/app/games/video/defense" },
    good_etc_video_kart_last_room_id: { title: "Kart Dash", to: "/app/games/video/kart" },
    good_etc_video_bomb_last_room_id: { title: "Bomb Battle", to: "/app/games/video/bomb" },
    good_etc_video_snake_last_room_id: { title: "Snake Rush", to: "/app/games/video/snake" },
    good_etc_video_coin_last_room_id: { title: "Coin Collector", to: "/app/games/video/coin" },
};

const CORE_ITEMS = [
    { id: "nav-hub", group: "이동", label: "게임 허브", keywords: "games hub 보드게임 비디오게임", to: "/app", icon: Dices },
    { id: "nav-home", group: "이동", label: "홈 대시보드", keywords: "home dashboard 최신글 요약", to: "/app/home", icon: Home },
    { id: "nav-board", group: "이동", label: "자유게시판", keywords: "community board free 커뮤니티 게시글", to: "/app/boards/FREE_BOARD", icon: MessageSquare },
    { id: "nav-board-new", group: "빠른 작업", label: "새 게시글 작성", keywords: "write post new 글쓰기 작성", to: "/app/boards/FREE_BOARD/new", icon: PenSquare },
    { id: "nav-qna", group: "이동", label: "Q&A 게시판", keywords: "question answer 질문 답변", to: "/app/boards/QUESTION_ANSWER", icon: HelpCircle },
    { id: "nav-chat", group: "이동", label: "실시간 · AI 채팅", keywords: "chat ai dm 대화 채팅방", to: "/app/chat", icon: MessageCircle },
    { id: "nav-todos", group: "이동", label: "할 일 캘린더", keywords: "todo calendar 일정 투두", to: "/app/todos", icon: CalendarDays },
    { id: "nav-facility", group: "도구", label: "주변 찾기", keywords: "facility parking restroom library medical bunker 주차장 화장실 도서관 병원 대피소", to: "/app/facility", icon: Car },
    { id: "nav-optimizer", group: "도구", label: "중간장소 추천", keywords: "optimizer meeting 중간 모임 약속", to: "/app/optimizer", icon: MapPin },
    { id: "nav-news", group: "도구", label: "뉴스 검색", keywords: "news naver 뉴스 기사", to: "/app/news", icon: Newspaper },
    { id: "nav-streaming", group: "도구", label: "스트리밍", keywords: "streaming video hls 영상 시청", to: "/app/streaming", icon: Film },
    { id: "nav-ranks", group: "도구", label: "랭킹", keywords: "ranks level board 순위 레벨", to: "/app/ranks", icon: Trophy },
    { id: "nav-stats", group: "도구", label: "통계", keywords: "statistics visitor trend 방문자 통계", to: "/app/statistics", icon: BarChart },
    { id: "nav-mypage", group: "계정", label: "마이페이지", keywords: "mypage profile 내정보 프로필", to: "/app/mypage", icon: User },
    { id: "nav-settings", group: "계정", label: "화면 · 테마 설정", keywords: "settings theme dark light 다크모드 라이트모드 설정", to: "/app/mypage?tab=settings", icon: Settings },
    { id: "nav-security", group: "계정", label: "보안 · 로그인 세션", keywords: "security session 로그인 기기 보안", to: "/app/mypage?tab=security", icon: ShieldAlert },
    { id: "nav-support", group: "계정", label: "신고 · 문의 상태", keywords: "support report 고객센터 신고", to: "/app/support", icon: LifeBuoy },
];

const GAME_ITEMS = [
    { id: "game-telestrations", label: "텔레스트레이션", keywords: "telestrations 그림 그리기 AI 파티", to: "/app/games/telestrations" },
    { id: "game-splendor", label: "스플렌더 (Splendor)", keywords: "splendor 보석 귀족 카드 엔진 전략", to: "/app/games/splendor" },
    { id: "game-poker", label: "포커", keywords: "poker 홀덤 드로우 카드", to: "/app/poker" },
    { id: "game-catan", label: "카탄", keywords: "catan 전략 자원 건설", to: "/app/games/catan" },
    { id: "game-blokus", label: "블로커스", keywords: "blokus 퍼즐 타일", to: "/app/games/blokus" },
    { id: "game-las-vegas", label: "Las Vegas (라스베가스)", keywords: "las vegas 주사위 카지노", to: "/app/games/las-vegas" },
    { id: "game-no-thanks", label: "No Thanks (노 땡스)", keywords: "no thanks 카드 칩", to: "/app/games/no-thanks" },
    { id: "game-mahe", label: "마헤 (Mahe)", keywords: "mahe 거북이 주사위", to: "/app/games/mahe" },
    { id: "game-dalmuti", label: "달무티 (Dalmuti)", keywords: "dalmuti 계급 카드", to: "/app/games/dalmuti" },
    { id: "game-six-nimmt", label: "6 nimmt! (젝스님트)", keywords: "six nimmt 소머리 카드", to: "/app/games/six-nimmt" },
    { id: "game-mafia", label: "마피아 (Mafia)", keywords: "mafia 추리 투표 파티", to: "/app/games/mafia" },
    { id: "game-citadels", label: "시티델 (Citadels)", keywords: "citadels 도시 건설 캐릭터", to: "/app/games/citadels" },
    { id: "game-arena", label: "LAN Arena", keywords: "arena 슈터 비디오 액션", to: "/app/games/video/arena" },
    { id: "game-fortress", label: "Fortress", keywords: "fortress 포트리스 포격", to: "/app/games/video/fortress" },
    { id: "game-defense", label: "Defense", keywords: "defense 타워 디펜스 협동", to: "/app/games/video/defense" },
    { id: "game-kart", label: "Kart Dash", keywords: "kart 카트 레이싱", to: "/app/games/video/kart" },
    { id: "game-bomb", label: "Bomb Battle", keywords: "bomb 폭탄 배틀", to: "/app/games/video/bomb" },
    { id: "game-snake", label: "Snake Rush", keywords: "snake 스네이크", to: "/app/games/video/snake" },
    { id: "game-coin", label: "Coin Collector", keywords: "coin 코인 수집", to: "/app/games/video/coin" },
    { id: "game-rpg", label: "Good_ETC RPG", keywords: "rpg 솔로 탐험", to: "/app/games/video/rpg" },
];

const ADMIN_ITEMS = [
    { id: "admin-center", group: "관리자", label: "운영 커맨드 센터", keywords: "admin command center 관리자 대시보드", to: "/app/admin", icon: ShieldAlert },
    { id: "admin-anomalies", group: "관리자", label: "이상 징후 · 신고 · 권한", keywords: "admin anomalies reports sanctions 감사", to: "/app/admin/anomalies", icon: ShieldAlert },
    { id: "admin-operations", group: "관리자", label: "운영 관리 · 배너 · 회원", keywords: "admin operations banner moderation 배너", to: "/app/admin/operations", icon: ShieldAlert },
    { id: "admin-streaming", group: "관리자", label: "스트리밍 스튜디오", keywords: "admin streaming upload 업로드", to: "/app/admin/streaming", icon: Film },
];

const readActiveResumeCommands = () => {
    if (typeof window === "undefined" || !window.localStorage) return [];
    const results = [];
    for (const key of ROOM_RESUME_STORAGE_KEYS) {
        const meta = RESUME_KEY_META[key];
        if (!meta) continue;
        try {
            if (isLocalResumeRoomExpired(key)) continue;
            const roomId = window.localStorage.getItem(key);
            if (!roomId) continue;
            const titleKey = resumeTitleStorageKey(key);
            const statusKey = resumeStatusStorageKey(key);
            const roomTitle = (titleKey && window.localStorage.getItem(titleKey)) || "최근 방";
            const status = (statusKey && window.localStorage.getItem(statusKey)) || "";
            results.push({
                id: `resume-${key}`,
                group: "진행 중인 게임 이어하기",
                label: `${meta.title} · ${roomTitle}`,
                badge: status === "PLAYING" ? "진행 중" : "대기 중",
                keywords: `${meta.title} ${roomTitle} 이어하기 resume`,
                to: meta.to,
                icon: Play,
            });
        } catch {
            // Ignore storage errors
        }
    }
    return results;
};

export const CommandPalette = ({ open, onClose, isAdmin = false }) => {
    const [query, setQuery] = useState("");
    const [activeIndex, setActiveIndex] = useState(0);
    const inputRef = useRef(null);
    const dialogRef = useRef(null);
    const navigate = useNavigate();
    const { resolvedTheme, setPreference } = useTheme();

    const allItems = useMemo(() => {
        if (!open) return [];
        const resumeItems = readActiveResumeCommands();
        const nextTheme = resolvedTheme === "dark" ? "light" : "dark";
        const quickThemeAction = {
            id: "action-toggle-theme",
            group: "빠른 작업",
            label: resolvedTheme === "dark" ? "라이트 모드로 전환" : "다크 모드로 전환",
            keywords: "theme dark light mode 테마 다크 라이트 전환",
            icon: resolvedTheme === "dark" ? Sun : Moon,
            onRun: () => setPreference(nextTheme),
        };
        const gameEntries = GAME_ITEMS.map((item) => ({
            ...item,
            group: "게임 바로가기",
            icon: Gamepad2,
        }));
        return [
            ...resumeItems,
            quickThemeAction,
            ...CORE_ITEMS,
            ...gameEntries,
            ...(isAdmin ? ADMIN_ITEMS : []),
        ];
    }, [open, isAdmin, resolvedTheme, setPreference]);

    const filteredItems = useMemo(() => {
        const normalized = query.trim().toLowerCase();
        if (!normalized) return allItems.slice(0, 14);
        const tokens = normalized.split(/\s+/).filter(Boolean);
        return allItems.filter((item) => {
            const haystack = `${item.label} ${item.group} ${item.keywords || ""}`.toLowerCase();
            return tokens.every((token) => haystack.includes(token));
        });
    }, [allItems, query]);

    useEffect(() => {
        setActiveIndex(0);
    }, [query, open]);

    useEffect(() => {
        if (!open) {
            setQuery("");
            return undefined;
        }
        const previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;
        const previousOverflow = document.body.style.overflow;
        document.body.style.overflow = "hidden";
        const focusTimer = window.setTimeout(() => inputRef.current?.focus(), 0);

        const onKeyDown = (event) => {
            if (event.key === "Escape") {
                event.preventDefault();
                onClose();
                return;
            }
            trapFocus(event, dialogRef.current);
        };
        window.addEventListener("keydown", onKeyDown);

        return () => {
            window.clearTimeout(focusTimer);
            document.body.style.overflow = previousOverflow;
            window.removeEventListener("keydown", onKeyDown);
            if (previousFocus?.isConnected) {
                previousFocus.focus();
            }
        };
    }, [open, onClose]);

    const runItem = (item) => {
        if (!item) return;
        onClose();
        if (typeof item.onRun === "function") {
            item.onRun();
            return;
        }
        if (item.to) {
            navigate(item.to);
        }
    };

    if (!open) return null;

    return (
        <div
            className="fixed inset-0 z-[115] flex items-start justify-center bg-slate-950/60 px-3 pt-[10vh] backdrop-blur-sm sm:px-6"
            role="presentation"
            onMouseDown={(event) => {
                if (event.target === event.currentTarget) onClose();
            }}
        >
            <section
                ref={dialogRef}
                role="dialog"
                aria-modal="true"
                aria-label="빠른 검색 및 이동"
                className="modal-panel motion-panel-in flex max-h-[75dvh] w-full max-w-xl flex-col overflow-hidden"
            >
                <div className="flex items-center gap-3 border-b border-line px-4 py-3.5">
                    <Search className="h-5 w-5 shrink-0 text-primary-600 dark:text-primary-400" />
                    <input
                        ref={inputRef}
                        type="text"
                        value={query}
                        onChange={(event) => setQuery(event.target.value)}
                        onKeyDown={(event) => {
                            if (event.nativeEvent.isComposing || event.keyCode === 229) return;
                            if (event.key === "ArrowDown") {
                                event.preventDefault();
                                setActiveIndex((prev) => (filteredItems.length ? (prev + 1) % filteredItems.length : 0));
                            } else if (event.key === "ArrowUp") {
                                event.preventDefault();
                                setActiveIndex((prev) => (filteredItems.length ? (prev - 1 + filteredItems.length) % filteredItems.length : 0));
                            } else if (event.key === "Enter" && filteredItems[activeIndex]) {
                                event.preventDefault();
                                runItem(filteredItems[activeIndex]);
                            }
                        }}
                        placeholder="게임, 메뉴, 빠른 작업 검색 (예: 텔레스트레이션, 다크모드, 글쓰기)"
                        className="w-full border-0 bg-transparent text-sm font-bold text-ink placeholder:text-ink-subtle focus:outline-none"
                    />
                    <button
                        type="button"
                        onClick={onClose}
                        aria-label="빠른 검색 닫기"
                        className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-control text-ink-muted transition hover:bg-control-hover hover:text-ink"
                    >
                        <X className="h-4 w-4" />
                    </button>
                </div>

                <div className="flex-1 overflow-y-auto p-2">
                    {filteredItems.length === 0 ? (
                        <div className="py-10 text-center text-sm font-bold text-ink-muted">
                            일치하는 메뉴나 게임이 없습니다.
                        </div>
                    ) : (
                        <ul role="listbox" aria-label="검색 결과" className="space-y-1">
                            {filteredItems.map((item, index) => {
                                const Icon = item.icon || Dices;
                                const active = index === activeIndex;
                                return (
                                    <li key={item.id} role="option" aria-selected={active}>
                                        <button
                                            type="button"
                                            onMouseEnter={() => setActiveIndex(index)}
                                            onClick={() => runItem(item)}
                                            className={`flex w-full items-center justify-between gap-3 rounded-xl px-3 py-2.5 text-left transition ${
                                                active
                                                    ? "bg-primary-500/12 text-ink"
                                                    : "text-ink-muted hover:bg-control hover:text-ink"
                                            }`}
                                        >
                                            <div className="flex min-w-0 items-center gap-3">
                                                <span
                                                    className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-lg border ${
                                                        active
                                                            ? "border-primary-500/30 bg-primary-600 text-white"
                                                            : "border-line bg-control text-ink-muted"
                                                    }`}
                                                >
                                                    <Icon className="h-4 w-4" />
                                                </span>
                                                <div className="min-w-0">
                                                    <div className="flex items-center gap-2">
                                                        <span className="truncate text-sm font-extrabold text-ink">{item.label}</span>
                                                        {item.badge && (
                                                            <span className="shrink-0 rounded-full bg-emerald-500/15 px-2 py-0.5 text-[10px] font-black text-emerald-700 dark:text-emerald-300">
                                                                {item.badge}
                                                            </span>
                                                        )}
                                                    </div>
                                                    <span className="block text-[11px] font-semibold text-ink-subtle">{item.group}</span>
                                                </div>
                                            </div>
                                            {active && <CornerDownLeft className="h-4 w-4 shrink-0 text-primary-600 dark:text-primary-400" />}
                                        </button>
                                    </li>
                                );
                            })}
                        </ul>
                    )}
                </div>

                <div className="flex items-center justify-between border-t border-line bg-control/60 px-4 py-2 text-[11px] font-bold text-ink-subtle">
                    <span>↑↓ 이동 · Enter 실행 · Esc 닫기</span>
                    <span className="hidden sm:inline">Ctrl / ⌘ + K</span>
                </div>
            </section>
        </div>
    );
};

export default CommandPalette;
