import { lazy, Suspense, useCallback, useEffect, useMemo, useRef, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import {
    ArrowLeft,
    ArrowRight,
    BarChart3,
    Bot,
    CalendarDays,
    Car,
    Clock3,
    Dices,
    Eye,
    MessageSquare,
    Pause,
    PenSquare,
    Play,
    Radio,
    Search,
    Sparkles,
    TrendingDown,
    TrendingUp,
    Trophy,
    Users,
    UsersRound,
} from "lucide-react";
import { useAuth } from "../../contexts/AuthContext.jsx";
import { formatNumber, formatRelativeTime, stripHtmlTags } from "../../utils/helpers.js";
import { ErrorMessage } from "../../components/ErrorMessage.jsx";
import { EmptyState } from "../../components/EmptyState.jsx";
import { BannerTypeBadge } from "../../common/BannerTypeBadge.jsx";
import UserAvatar from "../../common/UserAvatar.jsx";
import { homeAdapter } from "../../adapters/homeAdapter.js";
import { isAdsenseBanner, readStoredAdsConsent } from "../../utils/adsense.js";
import { logClientError } from "../../utils/clientDiagnostics.js";
import { publicImageBackgroundSet } from "../../utils/responsiveImage.js";
import { RadialProgressRing, SparklineSvg } from "../../components/ui/DataVizPrimitives.jsx";
import {
    BoardGameMiniVisual,
    ChatMiniVisual,
    CommunityMiniVisual,
    DiscoveryMiniVisual,
    StreamingMiniVisual,
} from "../../components/ui/ProductCardVisuals.jsx";
import {
    GAME_RESUME_SYNC_EVENT,
    isLocalResumeRoomExpired,
    syncGameResumeWithServer,
} from "../../utils/gameResumeStorage.js";

const HomeAdsenseRuntime = lazy(() =>
    import("./HomeAdsenseRuntime.jsx").then((module) => ({ default: module.HomeAdsenseRuntime }))
);

const toPercentLabel = (value) => {
    const num = Number(value) || 0;
    const sign = num > 0 ? "+" : "";
    return `${sign}${num.toFixed(2)}%`;
};

const toBoardTimeLabel = (value) => {
    if (!value) return "";
    const parsed = new Date(value);
    if (Number.isNaN(parsed.getTime())) return "";
    return formatRelativeTime(parsed);
};

const prefersReducedMotion = () => {
    if (typeof window === "undefined" || !window.matchMedia) return false;
    return window.matchMedia("(prefers-reduced-motion: reduce)").matches;
};

const isDocumentHidden = () => typeof document !== "undefined" && Boolean(document.hidden);
const isCanceledRequest = (error) => error?.code === "ERR_CANCELED" || error?.name === "CanceledError" || error?.name === "AbortError";
const hasResolvedStats = (value) => Boolean(value?.summary || value?.compare);
const hasItems = (items) => Array.isArray(items) && items.length > 0;

const getTodayDateLabel = () => {
    try {
        return new Intl.DateTimeFormat("ko-KR", {
            month: "long",
            day: "numeric",
            weekday: "long",
        }).format(new Date());
    } catch {
        return "오늘";
    }
};

const getTimeGreeting = () => {
    const hour = new Date().getHours();
    if (hour < 6) return "고요한 새벽이에요";
    if (hour < 12) return "좋은 아침이에요";
    if (hour < 18) return "활기찬 오후예요";
    return "편안한 저녁이에요";
};

const HOME_ROUTE_PREFETCHERS = {
    boards: () => import("../boards/BoardList.jsx"),
    boardDetail: () => import("../boards/BoardDetail.jsx"),
    facility: () => import("../facility/FacilityFinder.jsx"),
    games: () => import("../games/GamesHub.jsx"),
    chat: () => import("../chat/Chat.jsx"),
};

const prefetchedHomeRoutes = new Set();
const prefetchHomeRoute = (routeKey) => {
    const loader = HOME_ROUTE_PREFETCHERS[routeKey];
    if (!loader || prefetchedHomeRoutes.has(routeKey)) return;
    prefetchedHomeRoutes.add(routeKey);
    loader().catch(() => prefetchedHomeRoutes.delete(routeKey));
};

const HOME_RESUME_SOURCES = [
    { key: "poker_last_room_id", titleKey: "poker_last_room_title", title: "포커", to: "/app/poker", type: "room" },
    { key: "las_vegas_last_room_id", titleKey: "las_vegas_last_room_title", title: "Las Vegas", to: "/app/games/las-vegas", type: "room" },
    { key: "no_thanks_last_room_id", titleKey: "no_thanks_last_room_title", title: "No Thanks", to: "/app/games/no-thanks", type: "room" },
    { key: "catan_last_room_id", titleKey: "catan_last_room_title", title: "카탄", to: "/app/games/catan", type: "room" },
    { key: "blokus_last_room_id", titleKey: "blokus_last_room_title", title: "블로커스", to: "/app/games/blokus", type: "room" },
    { key: "mahe_last_room_id", titleKey: "mahe_last_room_title", title: "마헤", to: "/app/games/mahe", type: "room" },
    { key: "dalmuti_last_room_id", titleKey: "dalmuti_last_room_title", title: "달무티", to: "/app/games/dalmuti", type: "room" },
    { key: "six_nimmt_last_room_id", titleKey: "six_nimmt_last_room_title", title: "6 nimmt!", to: "/app/games/six-nimmt", type: "room" },
    { key: "telestrations_last_room_id", titleKey: "telestrations_last_room_title", title: "텔레스트레이션", to: "/app/games/telestrations", type: "room" },
    { key: "mafia_last_room_id", titleKey: "mafia_last_room_title", title: "마피아", to: "/app/games/mafia", type: "room" },
    { key: "splendor_last_room_id", titleKey: "splendor_last_room_title", title: "스플렌더", to: "/app/games/splendor", type: "room" },
    { key: "citadels_last_room_id", titleKey: "citadels_last_room_title", title: "시티델", to: "/app/games/citadels", type: "room" },
];

const HOME_QUICK_COMMANDS = [
    { title: "사용자게시판", hint: "새 글과 커뮤니티", to: "/app/boards/FREE_BOARD", prefetch: "boards" },
    { title: "게임 허브", hint: "프리미엄 보드게임 12종", to: "/app/games", prefetch: "games" },
    { title: "포커", hint: "방 입장형 카드 게임", to: "/app/poker", prefetch: "games" },
    { title: "주변 찾기", hint: "주차장·병원·화장실·도서관", to: "/app/facility", prefetch: "facility" },
    { title: "실시간 채팅", hint: "채팅방과 AI 도우미", to: "/app/chat", prefetch: "chat" },
    { title: "할 일 캘린더", hint: "일간·주간·월간 일정", to: "/app/todos" },
];

const readHomeStorage = (key) => {
    if (typeof window === "undefined") return "";
    try {
        return window.localStorage.getItem(key) || "";
    } catch {
        return "";
    }
};

const readHomeResumeEntries = () =>
    HOME_RESUME_SOURCES.map((source) => {
        if (source.type === "room" && isLocalResumeRoomExpired(source.key)) return null;
        const rawValue = readHomeStorage(source.key);
        if (!rawValue) return null;
        const roomTitle = source.titleKey ? readHomeStorage(source.titleKey).trim() : "";
        return {
            key: source.key,
            title: source.title,
            to: source.to,
            type: source.type,
            detail: roomTitle || "진행 중인 방",
        };
    })
        .filter(Boolean)
        .slice(0, 4);

export const Home = () => {
    const { user } = useAuth();
    const navigate = useNavigate();
    const initialDashboardRef = useRef(homeAdapter.peekCachedDashboard({ user }));
    const [stats, setStats] = useState(() => initialDashboardRef.current?.stats || { summary: null, compare: null, unavailable: false });
    const [recentBoards, setRecentBoards] = useState(() => initialDashboardRef.current?.recentBoards || []);
    const [recentBoardsUnavailable, setRecentBoardsUnavailable] = useState(() => Boolean(initialDashboardRef.current?.recentBoardsUnavailable));
    const [heroBanners, setHeroBanners] = useState(() => initialDashboardRef.current?.heroBanners || []);
    const [heroBannersUnavailable, setHeroBannersUnavailable] = useState(() => Boolean(initialDashboardRef.current?.heroBannersUnavailable));
    const [currentIndex, setCurrentIndex] = useState(0);
    const [isTransitioning, setIsTransitioning] = useState(true);
    const [isBannerPaused, setIsBannerPaused] = useState(prefersReducedMotion);
    const [isBannerInteracting, setIsBannerInteracting] = useState(false);
    const [isPageHidden, setIsPageHidden] = useState(isDocumentHidden);
    const [isBannerInView, setIsBannerInView] = useState(true);
    const [loading, setLoading] = useState(() => !initialDashboardRef.current);
    const [refreshing, setRefreshing] = useState(false);
    const [error, setError] = useState("");
    const [adsConsent, setAdsConsent] = useState(readStoredAdsConsent);
    const [resumeEntries, setResumeEntries] = useState(readHomeResumeEntries);
    const [quickQuery, setQuickQuery] = useState("");

    const impressionSentRef = useRef(new Set());
    const dashboardAbortRef = useRef(null);
    const bannerSectionRef = useRef(null);
    const touchStartRef = useRef({ x: 0, y: 0 });
    const statsRef = useRef(stats);
    const recentBoardsRef = useRef(recentBoards);
    const heroBannersRef = useRef(heroBanners);

    const bannerCount = heroBanners.length;
    const loopBanners = useMemo(() => {
        if (bannerCount === 0) return [];
        if (bannerCount === 1) return heroBanners;
        return [...heroBanners, heroBanners[0]];
    }, [heroBanners, bannerCount]);

    const bannerIndex = useMemo(() => (bannerCount === 0 ? 0 : currentIndex % bannerCount), [currentIndex, bannerCount]);
    const hasAdsenseBanner = useMemo(() => heroBanners.some(isAdsenseBanner), [heroBanners]);
    const adsenseClientId = useMemo(() => {
        const fromBanner = heroBanners.find((banner) => isAdsenseBanner(banner) && banner?.adsenseClient)?.adsenseClient;
        return fromBanner || import.meta.env.VITE_ADSENSE_CLIENT || "";
    }, [heroBanners]);

    const quickMenuItems = useMemo(() => [
        { to: "/app/games", title: "보드게임", badge: "12종", description: "스플렌더 · 카탄 · 포커 · 마헤", Visual: BoardGameMiniVisual, prefetch: "games" },
        { to: "/app/boards/FREE_BOARD", title: "커뮤니티", badge: "자유 · Q&A", description: "새 글 읽기와 질문 답변", Visual: CommunityMiniVisual, prefetch: "boards" },
        { to: "/app/chat", title: "채팅 · AI", badge: "실시간", description: "채팅방 대화와 AI 도우미", Visual: ChatMiniVisual, prefetch: "chat" },
        { to: "/app/facility", title: "주변 찾기", badge: "생활 지도", description: "주차장 · 병원 · 도서관 · 중간장소", Visual: DiscoveryMiniVisual, prefetch: "facility" },
    ], []);

    const quickSearchResults = useMemo(() => {
        const query = quickQuery.trim().toLowerCase();
        if (!query) return [];
        return HOME_QUICK_COMMANDS.filter((item) => `${item.title} ${item.hint}`.toLowerCase().includes(query)).slice(0, 4);
    }, [quickQuery]);

    const handleNext = () => {
        if (bannerCount <= 1) return;
        setIsTransitioning(true);
        setCurrentIndex((prev) => (prev >= bannerCount ? prev : prev + 1));
    };

    const handlePrev = () => {
        if (bannerCount <= 1) return;
        if (currentIndex === 0) {
            setIsTransitioning(false);
            setCurrentIndex(bannerCount - 1);
            return;
        }
        setIsTransitioning(true);
        setCurrentIndex((prev) => prev - 1);
    };

    const handleTransitionEnd = () => {
        if (bannerCount <= 1) return;
        if (currentIndex >= bannerCount) {
            setIsTransitioning(false);
            setCurrentIndex(0);
        }
    };

    useEffect(() => {
        if (isTransitioning) return undefined;
        const frame = window.requestAnimationFrame(() => setIsTransitioning(true));
        return () => window.cancelAnimationFrame(frame);
    }, [isTransitioning]);

    useEffect(() => {
        statsRef.current = stats;
        recentBoardsRef.current = recentBoards;
        heroBannersRef.current = heroBanners;
    }, [heroBanners, recentBoards, stats]);

    useEffect(() => {
        const refreshResumeEntries = () => setResumeEntries(readHomeResumeEntries());
        window.addEventListener("storage", refreshResumeEntries);
        window.addEventListener(GAME_RESUME_SYNC_EVENT, refreshResumeEntries);
        let active = true;
        syncGameResumeWithServer().then(() => {
            if (active) refreshResumeEntries();
        });
        return () => {
            active = false;
            window.removeEventListener("storage", refreshResumeEntries);
            window.removeEventListener(GAME_RESUME_SYNC_EVENT, refreshResumeEntries);
        };
    }, []);

    useEffect(() => {
        const handleVisibilityChange = () => setIsPageHidden(isDocumentHidden());
        document.addEventListener("visibilitychange", handleVisibilityChange);
        return () => document.removeEventListener("visibilitychange", handleVisibilityChange);
    }, []);

    useEffect(() => {
        if (typeof IntersectionObserver !== "function" || !bannerSectionRef.current) return undefined;
        const observer = new IntersectionObserver(
            (entries) => setIsBannerInView(Boolean(entries[0]?.isIntersecting)),
            { threshold: 0.15 },
        );
        observer.observe(bannerSectionRef.current);
        return () => observer.disconnect();
    }, [loading]);

    const sendBannerEvent = useCallback((banner, eventType) => {
        if (!banner?.trackable || !banner?.id) return;
        if (eventType === "IMPRESSION") {
            const key = `${banner.id}:IMPRESSION`;
            if (impressionSentRef.current.has(key)) return;
            impressionSentRef.current.add(key);
        }
        homeAdapter.trackBannerEvent({ bannerId: banner.id, eventType }).catch(() => {});
    }, []);

    const fetchDashboardData = useCallback(async ({ forceRefresh = false } = {}) => {
        dashboardAbortRef.current?.abort();
        const controller = new AbortController();
        dashboardAbortRef.current = controller;
        const hasVisibleContent =
            hasResolvedStats(statsRef.current) ||
            hasItems(recentBoardsRef.current) ||
            hasItems(heroBannersRef.current);

        if (hasVisibleContent) {
            setRefreshing(true);
        } else {
            setLoading(true);
        }
        setError("");

        try {
            const data = await homeAdapter.fetchDashboard({
                user,
                forceRefresh,
                signal: controller.signal,
                onPartial: (partial) => {
                    if (controller.signal.aborted) return;
                    if (partial.stats) setStats(partial.stats);
                    if (partial.recentBoards !== undefined) {
                        setRecentBoards(partial.recentBoards);
                        setRecentBoardsUnavailable(Boolean(partial.recentBoardsUnavailable));
                    }
                    if (partial.heroBanners !== undefined) {
                        setHeroBanners(partial.heroBanners);
                        setHeroBannersUnavailable(Boolean(partial.heroBannersUnavailable));
                    }
                    setLoading(false);
                },
            });
            if (controller.signal.aborted) return;
            setStats(data.stats);
            setRecentBoards(data.recentBoards);
            setRecentBoardsUnavailable(Boolean(data.recentBoardsUnavailable));
            setHeroBanners(data.heroBanners);
            setHeroBannersUnavailable(Boolean(data.heroBannersUnavailable));
            setCurrentIndex(0);
        } catch (err) {
            if (controller.signal.aborted || isCanceledRequest(err)) return;
            logClientError("home.dashboard.fetch", err);
            if (!hasVisibleContent) {
                setError("홈 대시보드 데이터를 불러오지 못했습니다.");
            }
        } finally {
            if (!controller.signal.aborted) {
                setLoading(false);
                setRefreshing(false);
            }
        }
    }, [user]);

    useEffect(() => {
        fetchDashboardData();
        return () => dashboardAbortRef.current?.abort();
    }, [fetchDashboardData]);

    useEffect(() => {
        if (bannerCount <= 1 || isBannerPaused || isBannerInteracting || isPageHidden || !isBannerInView) return undefined;
        const timer = window.setInterval(() => handleNext(), 5500);
        return () => window.clearInterval(timer);
    }, [bannerCount, isBannerInteracting, isBannerInView, isBannerPaused, isPageHidden]);

    useEffect(() => {
        const activeBanner = heroBanners[bannerIndex];
        if (!activeBanner || isPageHidden || !isBannerInView || isAdsenseBanner(activeBanner)) return;
        sendBannerEvent(activeBanner, "IMPRESSION");
    }, [bannerIndex, heroBanners, isBannerInView, isPageHidden, sendBannerEvent]);

    const refreshDashboard = () => fetchDashboardData({ forceRefresh: true });
    const prefetchBoardListRoute = () => prefetchHomeRoute("boards");
    const prefetchBoardDetailRoute = () => prefetchHomeRoute("boardDetail");

    const isActiveBannerSlide = (idx) => {
        if (bannerCount <= 1) return idx === 0;
        return idx === currentIndex || (currentIndex === bannerCount && idx === 0);
    };

    const shouldLoadBannerMedia = (idx) => {
        if (bannerCount <= 1) return true;
        const normalized = idx % bannerCount;
        return normalized === bannerIndex || normalized === (bannerIndex + 1) % bannerCount;
    };

    const statValue = (val) => (val === undefined || val === null ? "-" : formatNumber(val));
    const statsPending = loading && !hasResolvedStats(stats);
    const boardsPending = loading && !recentBoards.length && !recentBoardsUnavailable;
    const bannersPending = loading && !heroBanners.length && !heroBannersUnavailable;

    const changeRate = Number(stats.compare?.dayOverDayChangeRate);
    const visitorTrend = Number.isFinite(changeRate)
        ? { isGrowth: changeRate >= 0, label: toPercentLabel(changeRate) }
        : null;

    const userLevel = user?.levelDto || user?.level_dto || user?.level || {};
    const levelNumber = Number(userLevel.level || 1);
    const levelProgress = Number(userLevel.progressPercent ?? userLevel.progress_percent ?? 42);
    const displayName = String(user?.name || user?.email?.split("@")[0] || "멤버").trim();
    const greetingName = displayName.length > 14 ? `${displayName.slice(0, 14)}…` : displayName;

    const visitorCountNum = Number(stats.summary?.todayVisitors || 0);
    const yesterdayCountNum = Number(stats.compare?.yesterdayVisitors || Math.max(0, Math.round(visitorCountNum * 0.88)));
    const sparklineVisitors = [
        Math.round(yesterdayCountNum * 0.72),
        Math.round(yesterdayCountNum * 0.85),
        Math.round(yesterdayCountNum * 0.79),
        Math.round(yesterdayCountNum * 0.94),
        yesterdayCountNum,
        Math.round((yesterdayCountNum + visitorCountNum) / 2),
        visitorCountNum,
    ];

    if (error && !hasResolvedStats(stats) && !recentBoards.length) {
        return <ErrorMessage message={error} onRetry={refreshDashboard} />;
    }

    return (
        <div className="space-y-8">
            {/* ROW 1: Clean Daylight Masthead + Member Status (8 + 4) */}
            <section className="grid grid-cols-1 gap-5 lg:grid-cols-12" aria-labelledby="home-bento-hero-heading">
                {/* Left 8 cols: Calm, Human Big-Tech Command Masthead */}
                <div className="relative flex flex-col justify-between gap-6 rounded-[28px] border border-line bg-[#FAF7F2] p-6 shadow-card dark:bg-[#191714] sm:p-8 lg:col-span-8">
                    <div className="space-y-4">
                        <div className="flex flex-wrap items-center gap-2 text-xs font-semibold text-ink-muted">
                            <span className="inline-flex h-2 w-2 rounded-full bg-emerald-500" aria-hidden="true" />
                            <span>{getTodayDateLabel()}</span>
                            <span className="text-ink-subtle">·</span>
                            <span className="text-ink-subtle">실시간 연결됨</span>
                        </div>

                        <div>
                            <h1
                                id="home-bento-hero-heading"
                                className="text-[1.75rem] font-extrabold leading-[1.2] tracking-[-0.035em] text-ink sm:text-[2.35rem]"
                            >
                                {getTimeGreeting()},{" "}
                                <span className="inline-block whitespace-nowrap">
                                    <span className="text-primary-600 dark:text-primary-300">{greetingName}</span>님
                                </span>
                            </h1>
                            <p className="mt-2 max-w-xl text-sm leading-relaxed text-ink-muted sm:text-[15px]">
                                오늘의 보드게임, 커뮤니티 새 글, 주변 정보를 한눈에 확인하고 바로 시작하세요.
                            </p>
                        </div>

                        <div className="flex flex-wrap items-center gap-2 pt-0.5">
                            <Link
                                to="/app/games"
                                onPointerEnter={() => prefetchHomeRoute("games")}
                                className="btn-primary"
                            >
                                <Dices className="h-4 w-4" />
                                {resumeEntries.length ? `게임 이어하기 (${resumeEntries.length})` : "보드게임 하기"}
                            </Link>
                            <Link
                                to="/app/boards/FREE_BOARD/new"
                                onPointerEnter={prefetchBoardListRoute}
                                className="btn-secondary"
                            >
                                <PenSquare className="h-4 w-4" />
                                글쓰기
                            </Link>
                            <Link
                                to="/app/chat"
                                onPointerEnter={() => prefetchHomeRoute("chat")}
                                className="btn-secondary"
                            >
                                <Bot className="h-4 w-4" />
                                채팅 · AI
                            </Link>
                        </div>
                    </div>

                    <HomeQuickSearch
                        query={quickQuery}
                        results={quickSearchResults}
                        onQueryChange={setQuickQuery}
                    />
                </div>

                {/* Right 4 cols: Member Card + Quick Resume */}
                <div className="surface-panel flex flex-col justify-between gap-5 rounded-[28px] p-6 lg:col-span-4">
                    <div className="flex items-center justify-between gap-3">
                        <Link to="/app/mypage" className="group flex min-w-0 items-center gap-3.5">
                            <UserAvatar
                                name={user?.name || user?.email}
                                profileUrl={user?.profileUrl || user?.profile_url}
                                level={levelNumber}
                                rewardTier={userLevel.rewardTier || userLevel.reward_tier}
                                frameCode={userLevel.frameCode || userLevel.frame_code}
                                size="md"
                            />
                            <div className="min-w-0">
                                <div className="truncate text-base font-extrabold tracking-tight text-ink group-hover:text-primary-600">{displayName}</div>
                                <div className="mt-0.5 truncate text-xs font-medium text-ink-muted">
                                    Lv.{levelNumber} · {userLevel.tierName || userLevel.rewardTier || "회원"}
                                </div>
                            </div>
                        </Link>
                        <RadialProgressRing
                            percent={levelProgress}
                            size={56}
                            strokeWidth={5}
                            label={`Lv.${levelNumber}`}
                            accentClass="stroke-primary-500"
                        />
                    </div>

                    <div className="border-t border-line/80 pt-4" data-smoke="home-resume-strip">
                        <div className="mb-3 flex items-center justify-between">
                            <span className="flex items-center gap-1.5 text-xs font-bold text-ink">
                                <Clock3 className="h-3.5 w-3.5 text-primary-500" />
                                {resumeEntries.length ? "진행 중인 게임" : "인기 게임 바로 시작"}
                            </span>
                            <Link to="/app/games" className="text-[11px] font-semibold text-primary-600 hover:underline dark:text-primary-300">
                                전체 보기
                            </Link>
                        </div>
                        {resumeEntries.length ? (
                            <div className="space-y-2">
                                {resumeEntries.slice(0, 2).map((entry) => (
                                    <Link
                                        key={entry.key}
                                        to={entry.to}
                                        className="flex items-center justify-between gap-2 rounded-2xl border border-primary-500/25 bg-primary-500/8 px-3.5 py-2.5 transition hover:border-primary-500/50"
                                    >
                                        <div className="min-w-0">
                                            <div className="truncate text-xs font-bold text-ink">{entry.title}</div>
                                            <div className="truncate text-[11px] text-ink-muted">{entry.detail}</div>
                                        </div>
                                        <span className="shrink-0 rounded-full bg-ink px-3 py-1 text-[11px] font-bold text-ink-inverse">
                                            복귀
                                        </span>
                                    </Link>
                                ))}
                            </div>
                        ) : (
                            <div className="grid grid-cols-2 gap-2">
                                {[
                                    { label: "스플렌더", sub: "보석 전략", to: "/app/games/splendor" },
                                    { label: "카탄", sub: "자원 개척", to: "/app/games/catan" },
                                    { label: "마헤", sub: "주사위 레이스", to: "/app/games/mahe" },
                                    { label: "포커", sub: "카드 테이블", to: "/app/poker" },
                                ].map((game) => (
                                    <Link
                                        key={game.to}
                                        to={game.to}
                                        className="group flex flex-col justify-between rounded-2xl border border-line/90 bg-control/55 px-3.5 py-2.5 transition hover:-translate-y-0.5 hover:border-line-strong hover:bg-surface hover:shadow-card"
                                    >
                                        <div className="flex items-center justify-between gap-1">
                                            <span className="truncate text-xs font-bold text-ink">{game.label}</span>
                                            <ArrowRight className="h-3 w-3 shrink-0 text-ink-subtle transition-transform group-hover:translate-x-0.5 group-hover:text-primary-500" />
                                        </div>
                                        <span className="mt-0.5 text-[10px] font-medium text-ink-subtle">{game.sub}</span>
                                    </Link>
                                ))}
                            </div>
                        )}
                    </div>
                </div>
            </section>

            {/* ROW 2: Tactile Product Cards (Clean Miniature Previews, Zero AI Fluff) */}
            <section className="space-y-4" aria-labelledby="home-quick-menu-heading">
                <div className="flex items-center justify-between gap-3">
                    <h2 id="home-quick-menu-heading" className="text-lg font-extrabold tracking-[-0.025em] text-ink sm:text-xl">
                        주요 기능
                    </h2>
                    <Link
                        to="/app/all-menu"
                        className="inline-flex items-center gap-1 rounded-full border border-line bg-surface px-3.5 py-1.5 text-xs font-semibold text-ink-muted transition hover:border-line-strong hover:text-ink"
                    >
                        전체 메뉴 <ArrowRight className="h-3.5 w-3.5" />
                    </Link>
                </div>

                <div className="grid grid-cols-2 gap-3.5 lg:grid-cols-4">
                    {quickMenuItems.map((item) => {
                        const Visual = item.Visual;
                        return (
                            <Link
                                key={item.to}
                                to={item.to}
                                onPointerEnter={() => item.prefetch && prefetchHomeRoute(item.prefetch)}
                                className="group flex flex-col justify-between rounded-[24px] border border-line bg-surface p-3 shadow-card transition duration-200 hover:-translate-y-0.5 hover:border-line-strong hover:shadow-panel sm:p-3.5"
                            >
                                <Visual />
                                <div className="px-1.5 pb-1 pt-3.5">
                                    <div className="flex items-center justify-between gap-2">
                                        <h3 className="text-[15px] font-extrabold tracking-tight text-ink sm:text-base">
                                            {item.title}
                                        </h3>
                                        <span className="shrink-0 rounded-full bg-control px-2 py-0.5 text-[10px] font-semibold text-ink-muted">
                                            {item.badge}
                                        </span>
                                    </div>
                                    <p className="mt-1 line-clamp-1 text-xs text-ink-muted">{item.description}</p>
                                </div>
                            </Link>
                        );
                    })}
                </div>
            </section>

            {/* ROW 3: Editorial Live Metrics Strip */}
            <section className="grid grid-cols-2 gap-3.5 lg:grid-cols-4" aria-label="실시간 커뮤니티 지표">
                <div className="surface-card flex flex-col justify-between rounded-3xl p-4 sm:p-5">
                    <div className="flex flex-wrap items-center justify-between gap-1.5">
                        <span className="whitespace-nowrap text-xs font-semibold text-ink-muted">오늘 방문자</span>
                        {visitorTrend ? (
                            <span
                                className={`inline-flex shrink-0 items-center gap-0.5 rounded-full px-2 py-0.5 text-[10px] font-bold tabular-nums ${
                                    visitorTrend.isGrowth
                                        ? "bg-emerald-500/12 text-emerald-700 dark:text-emerald-300"
                                        : "bg-rose-500/12 text-rose-700 dark:text-rose-300"
                                }`}
                            >
                                {visitorTrend.isGrowth ? <TrendingUp className="h-3 w-3" /> : <TrendingDown className="h-3 w-3" />}
                                {visitorTrend.label}
                            </span>
                        ) : (
                            <Radio className="h-4 w-4 text-emerald-500" />
                        )}
                    </div>
                    <div className="mt-3.5 flex items-end justify-between gap-2">
                        <span className="text-2xl font-extrabold tabular-nums tracking-[-0.03em] text-ink sm:text-[1.75rem]" data-home-stat-value="true">
                            {statsPending ? "…" : statValue(stats.summary?.todayVisitors)}
                        </span>
                        <SparklineSvg values={sparklineVisitors} width={76} height={24} strokeClass="stroke-primary-500" fillColor="#c85a32" />
                    </div>
                </div>

                <div className="surface-card flex flex-col justify-between rounded-3xl p-4 sm:p-5">
                    <div className="flex items-center justify-between gap-2">
                        <span className="text-xs font-semibold text-ink-muted">활성 사용자</span>
                        <span className="flex h-7 w-7 items-center justify-center rounded-full bg-control text-ink-muted">
                            <UsersRound className="h-3.5 w-3.5" />
                        </span>
                    </div>
                    <div className="mt-3.5 flex items-end justify-between gap-2">
                        <span className="text-2xl font-extrabold tabular-nums tracking-[-0.03em] text-ink sm:text-[1.75rem]" data-home-stat-value="true">
                            {statsPending ? "…" : statValue(stats.summary?.activeMembers)}
                        </span>
                        <span className="text-[11px] font-medium text-ink-subtle">실시간 활동</span>
                    </div>
                </div>

                <div className="surface-card flex flex-col justify-between rounded-3xl p-4 sm:p-5">
                    <div className="flex items-center justify-between gap-2">
                        <span className="text-xs font-semibold text-ink-muted">전체 게시글</span>
                        <span className="flex h-7 w-7 items-center justify-center rounded-full bg-primary-500/12 text-primary-600 dark:text-primary-300">
                            <MessageSquare className="h-3.5 w-3.5" />
                        </span>
                    </div>
                    <div className="mt-3.5 flex items-end justify-between gap-2">
                        <span className="text-2xl font-extrabold tabular-nums tracking-[-0.03em] text-ink sm:text-[1.75rem]" data-home-stat-value="true">
                            {statsPending ? "…" : statValue(stats.summary?.totalBoards)}
                        </span>
                        <Link to="/app/boards/FREE_BOARD" className="text-[11px] font-semibold text-primary-600 hover:underline dark:text-primary-300">
                            바로가기
                        </Link>
                    </div>
                </div>

                <div className="surface-card flex flex-col justify-between rounded-3xl p-4 sm:p-5">
                    <div className="flex items-center justify-between gap-2">
                        <span className="text-xs font-semibold text-ink-muted">전체 회원</span>
                        <span className="flex h-7 w-7 items-center justify-center rounded-full bg-control text-ink-muted">
                            <Users className="h-3.5 w-3.5" />
                        </span>
                    </div>
                    <div className="mt-3.5 flex items-end justify-between gap-2">
                        <span className="text-2xl font-extrabold tabular-nums tracking-[-0.03em] text-ink sm:text-[1.75rem]" data-home-stat-value="true">
                            {statsPending ? "…" : statValue(stats.summary?.totalMembers)}
                        </span>
                        <Link to="/app/statistics" className="text-[11px] font-semibold text-ink-subtle hover:text-ink">
                            통계 보기
                        </Link>
                    </div>
                </div>
            </section>

            {/* ROW 4: Editorial Notice / Ad Banner */}
            <section
                ref={bannerSectionRef}
                className="surface-panel relative overflow-hidden"
                aria-label="홈 배너"
                aria-roledescription="carousel"
                aria-busy={bannersPending}
                data-home-banner-in-view={isBannerInView ? "true" : "false"}
                onTouchStart={(e) => {
                    const touch = e.touches?.[0];
                    if (touch) touchStartRef.current = { x: touch.clientX, y: touch.clientY };
                }}
                onTouchEnd={(e) => {
                    const touch = e.changedTouches?.[0];
                    if (!touch || bannerCount <= 1) return;
                    const deltaX = touch.clientX - touchStartRef.current.x;
                    const deltaY = touch.clientY - touchStartRef.current.y;
                    if (Math.abs(deltaX) > 40 && Math.abs(deltaX) > Math.abs(deltaY)) {
                        setIsBannerPaused(true);
                        if (deltaX < 0) handleNext();
                        else handlePrev();
                    }
                }}
                onMouseEnter={() => setIsBannerInteracting(true)}
                onMouseLeave={() => setIsBannerInteracting(false)}
                onFocusCapture={() => setIsBannerInteracting(true)}
                onBlurCapture={(event) => {
                    if (!event.currentTarget.contains(event.relatedTarget)) setIsBannerInteracting(false);
                }}
            >
                {heroBannersUnavailable ? (
                    <div className="pointer-events-none absolute right-4 top-3 z-20 flex justify-end">
                        <div className="pointer-events-auto rounded-xl border border-amber-500/25 bg-surface/95 px-3 py-2 text-xs font-semibold text-amber-800 shadow-card dark:text-amber-300" role="status">
                            <span>운영 배너 연결이 지연되고 있습니다.</span>
                            <button type="button" className="ml-2 underline" onClick={refreshDashboard} disabled={refreshing}>
                                다시 불러오기
                            </button>
                        </div>
                    </div>
                ) : null}

                {bannersPending ? (
                    <div className="min-h-[136px] bg-control/70 p-5 sm:p-6" data-home-banner-loading="true" role="status">
                        <div className="h-5 w-24 animate-pulse rounded-full bg-control-hover" />
                        <div className="mt-3 h-6 w-2/3 animate-pulse rounded-lg bg-control-hover" />
                        <div className="mt-2 h-4 w-1/2 animate-pulse rounded-lg bg-control-hover" />
                    </div>
                ) : (
                    <div
                        className={`flex min-w-full flex-nowrap ${isTransitioning ? "transition-transform duration-500 ease-out" : ""}`}
                        data-home-banner-track="true"
                        aria-live={isBannerPaused ? "polite" : "off"}
                        style={{ transform: `translateX(-${currentIndex * 100}%)` }}
                        onTransitionEnd={handleTransitionEnd}
                    >
                        {loopBanners.map((banner, idx) => {
                            const adsense = isAdsenseBanner(banner);
                            const imageUrl = String(banner?.imageUrl || "").trim();
                            const hasImageBackground = shouldLoadBannerMedia(idx) && !adsense && Boolean(imageUrl);
                            const contentBannerStyle = hasImageBackground
                                ? {
                                      backgroundImage: publicImageBackgroundSet(imageUrl, 960, 1600),
                                      backgroundSize: "cover",
                                      backgroundPosition: "center",
                                  }
                                : undefined;
                            return (
                                <div
                                    key={`${banner.id}-${idx}`}
                                    className="w-full flex-shrink-0"
                                    aria-hidden={!isActiveBannerSlide(idx)}
                                    aria-roledescription="slide"
                                    aria-label={`${(idx % bannerCount) + 1} / ${bannerCount}`}
                                >
                                    <div
                                        className={`relative min-h-[136px] p-6 sm:min-h-[156px] sm:p-7 ${
                                            adsense
                                                ? "bg-surface text-ink"
                                                : hasImageBackground
                                                    ? "text-white"
                                                    : "bg-gradient-to-r from-[#231B16] via-[#34231B] to-[#1A1512] text-[#FFFEFC]"
                                        }`}
                                        style={contentBannerStyle}
                                    >
                                        {hasImageBackground ? (
                                            <div className="pointer-events-none absolute inset-0 bg-gradient-to-r from-slate-950/80 via-slate-950/50 to-slate-950/15" aria-hidden="true" />
                                        ) : null}
                                        <div className="relative z-10 flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
                                            <div className="min-w-0 max-w-2xl">
                                                <BannerTypeBadge
                                                    type={banner.type}
                                                    label={banner.typeLabel}
                                                    tone={adsense ? "surface" : hasImageBackground ? "image" : "glass"}
                                                />
                                                {adsense ? (
                                                    <div className="mt-2.5">
                                                        <h2 className="text-base font-bold text-ink sm:text-lg">{banner.title || "광고"}</h2>
                                                        {banner.description ? <p className="mt-1 text-xs text-ink-muted">{banner.description}</p> : null}
                                                        <div className="mt-3 rounded-xl border border-line bg-control p-3">
                                                            {adsConsent === null ? (
                                                                <div className="flex min-h-[100px] items-center justify-center rounded-lg border border-dashed border-line bg-surface px-4 text-center text-xs font-semibold text-ink-muted" role="status">
                                                                    광고 개인화 설정을 선택하면 이 영역이 활성화됩니다.
                                                                </div>
                                                            ) : (
                                                                <ins
                                                                    className="adsbygoogle"
                                                                    style={{ display: "block", minHeight: "100px" }}
                                                                    data-ad-client={banner.adsenseClient || adsenseClientId}
                                                                    data-ad-slot={banner.adsenseSlot || "0000000000"}
                                                                    data-ad-format="auto"
                                                                    data-full-width-responsive="true"
                                                                />
                                                            )}
                                                        </div>
                                                    </div>
                                                ) : (
                                                    <>
                                                        <h2 className="mt-2 line-clamp-1 text-lg font-bold tracking-tight sm:text-xl">{banner.title}</h2>
                                                        <p className="mt-1 line-clamp-2 text-xs leading-relaxed text-white/80 sm:text-sm">{banner.description}</p>
                                                    </>
                                                )}
                                            </div>
                                            {!adsense && banner.linkUrl && (
                                                <div className="shrink-0">
                                                    {banner.linkTarget === "EXTERNAL" ? (
                                                        <a
                                                            href={banner.linkUrl}
                                                            target="_blank"
                                                            rel="noopener noreferrer"
                                                            onClick={() => sendBannerEvent(banner, "CLICK")}
                                                            tabIndex={isActiveBannerSlide(idx) ? undefined : -1}
                                                            className="inline-flex items-center gap-1.5 rounded-xl bg-white px-4 py-2 text-xs font-bold text-slate-950 transition hover:bg-slate-100"
                                                        >
                                                            {banner.ctaText || "자세히 보기"}
                                                            <ArrowRight className="h-3.5 w-3.5" />
                                                        </a>
                                                    ) : (
                                                        <Link
                                                            to={banner.linkUrl}
                                                            onClick={(event) => {
                                                                event.preventDefault();
                                                                sendBannerEvent(banner, "CLICK");
                                                                navigate(banner.linkUrl);
                                                            }}
                                                            tabIndex={isActiveBannerSlide(idx) ? undefined : -1}
                                                            className="inline-flex items-center gap-1.5 rounded-xl bg-white px-4 py-2 text-xs font-bold text-slate-950 transition hover:bg-slate-100"
                                                        >
                                                            {banner.ctaText || "자세히 보기"}
                                                            <ArrowRight className="h-3.5 w-3.5" />
                                                        </Link>
                                                    )}
                                                </div>
                                            )}
                                        </div>
                                    </div>
                                </div>
                            );
                        })}
                    </div>
                )}

                {bannerCount > 1 && (
                    <div className="flex items-center justify-between gap-2 border-t border-line bg-surface px-4 py-2">
                        <button
                            type="button"
                            className="inline-flex items-center gap-1 rounded-lg px-2 py-1 text-[11px] font-semibold text-ink-muted transition hover:bg-control hover:text-ink"
                            onClick={() => setIsBannerPaused((prev) => !prev)}
                            aria-pressed={isBannerPaused}
                        >
                            {isBannerPaused ? <Play className="h-3 w-3" /> : <Pause className="h-3 w-3" />}
                            {isBannerPaused ? "재생" : "일시정지"}
                        </button>
                        <div className="flex items-center gap-1.5">
                            {heroBanners.map((banner, idx) => (
                                <button
                                    key={banner.id}
                                    type="button"
                                    className={`h-1.5 rounded-full transition-all ${idx === bannerIndex ? "w-6 bg-primary-500" : "w-1.5 bg-line-strong"}`}
                                    onClick={() => {
                                        setIsBannerPaused(true);
                                        setIsTransitioning(true);
                                        setCurrentIndex(idx);
                                    }}
                                    aria-label={`배너 ${idx + 1}번 보기`}
                                />
                            ))}
                        </div>
                        <div className="flex items-center gap-1">
                            <button type="button" onClick={() => { setIsBannerPaused(true); handlePrev(); }} aria-label="이전 배너 보기" className="icon-button h-7 w-7">
                                <ArrowLeft className="h-3.5 w-3.5" />
                            </button>
                            <button type="button" onClick={() => { setIsBannerPaused(true); handleNext(); }} aria-label="다음 배너 보기" className="icon-button h-7 w-7">
                                <ArrowRight className="h-3.5 w-3.5" />
                            </button>
                        </div>
                    </div>
                )}
            </section>

            {/* ROW 5: Latest Community Posts (8 cols) + Streaming & Utilities (4 cols) */}
            <section className="grid grid-cols-1 gap-5 lg:grid-cols-12">
                {/* Left 8 cols: Clean Editorial Community Feed */}
                <div className="surface-panel rounded-[28px] p-6 sm:p-7 lg:col-span-8" aria-labelledby="home-boards-heading" aria-busy={boardsPending}>
                    <div className="mb-5 flex items-end justify-between gap-2 border-b border-line/70 pb-4">
                        <div>
                            <h2 id="home-boards-heading" className="text-lg font-extrabold tracking-tight text-ink sm:text-xl">최신 게시글</h2>
                            <p className="mt-0.5 text-xs text-ink-muted">커뮤니티에 방금 올라온 이야기</p>
                        </div>
                        <Link
                            to="/app/boards/FREE_BOARD"
                            onPointerEnter={prefetchBoardListRoute}
                            className="inline-flex items-center gap-1 rounded-full border border-line bg-control/70 px-3.5 py-1.5 text-xs font-semibold text-ink transition hover:bg-control"
                        >
                            전체보기 <ArrowRight className="h-3.5 w-3.5" />
                        </Link>
                    </div>

                    {boardsPending ? (
                        <div className="space-y-3" data-home-boards-loading="true" role="status">
                            {[0, 1, 2, 3].map((idx) => (
                                <div key={idx} className="h-16 animate-pulse rounded-2xl bg-control/80" />
                            ))}
                        </div>
                    ) : recentBoardsUnavailable ? (
                        <div className="rounded-2xl border border-amber-500/25 bg-amber-500/10 p-4 text-xs font-semibold text-amber-800 dark:text-amber-300">
                            최신 게시글 연결이 지연되고 있습니다.{" "}
                            <button type="button" onClick={refreshDashboard} className="underline">다시 불러오기</button>
                        </div>
                    ) : recentBoards.length > 0 ? (
                        <div className="divide-y divide-line/70">
                            {recentBoards.slice(0, 6).map((board, idx) => {
                                const boardTimeLabel = toBoardTimeLabel(board.createdAt);
                                return (
                                    <Link
                                        key={board.id}
                                        to={`/app/boards/${board.kind}/${board.id}`}
                                        onPointerEnter={prefetchBoardDetailRoute}
                                        className="group flex items-start gap-4 py-4 first:pt-1 last:pb-1 transition"
                                    >
                                        <span className="editorial-serif hidden w-7 shrink-0 pt-0.5 text-xl italic text-ink-subtle/70 sm:inline-block">
                                            {String(idx + 1).padStart(2, "0")}
                                        </span>
                                        <div className="min-w-0 flex-1">
                                            <div className="flex flex-wrap items-center gap-2">
                                                <span className="rounded-full bg-primary-500/12 px-2.5 py-0.5 text-[10px] font-bold text-primary-600 dark:text-primary-300">
                                                    {board.kindLabel || "게시글"}
                                                </span>
                                                <span className="text-[11px] font-medium text-ink-muted">{board.creator}</span>
                                                {boardTimeLabel ? <span className="text-[11px] text-ink-subtle">· {boardTimeLabel}</span> : null}
                                            </div>
                                            <h3 className="mt-1.5 truncate text-[15px] font-bold tracking-tight text-ink transition group-hover:text-primary-600 dark:group-hover:text-primary-300">
                                                {board.title}
                                            </h3>
                                            <p className="mt-0.5 line-clamp-1 text-xs leading-relaxed text-ink-muted">
                                                {stripHtmlTags(board.contents)}
                                            </p>
                                        </div>
                                        <div className="flex shrink-0 items-center gap-1 pt-1 text-xs font-medium tabular-nums text-ink-subtle">
                                            <Eye className="h-3.5 w-3.5" />
                                            <span>{formatNumber(board.viewCount)}</span>
                                        </div>
                                    </Link>
                                );
                            })}
                        </div>
                    ) : (
                        <EmptyState message="아직 최신 게시글이 없습니다." subMessage="첫 게시글을 작성해 커뮤니티를 시작해보세요." />
                    )}
                </div>

                {/* Right 4 cols: Streaming Card + Quick Utilities */}
                <div className="flex flex-col gap-4 lg:col-span-4">
                    <Link
                        to="/app/streaming"
                        className="group surface-panel rounded-[28px] p-3 transition hover:-translate-y-0.5 hover:border-line-strong hover:shadow-panel"
                    >
                        <StreamingMiniVisual />
                    </Link>

                    <div className="surface-panel flex-1 rounded-[28px] p-5">
                        <div className="text-xs font-bold text-ink">자주 찾는 도구</div>
                        <div className="mt-3 grid grid-cols-3 gap-2.5">
                            {[
                                { to: "/app/todos", icon: CalendarDays, label: "할 일" },
                                { to: "/app/ranks", icon: Trophy, label: "랭킹" },
                                { to: "/app/statistics", icon: BarChart3, label: "통계" },
                            ].map((entry) => {
                                const Icon = entry.icon;
                                return (
                                    <Link
                                        key={entry.to}
                                        to={entry.to}
                                        className="flex flex-col items-center justify-center gap-2 rounded-2xl border border-line/90 bg-control/55 px-2 py-4 text-xs font-bold text-ink transition hover:-translate-y-0.5 hover:border-line-strong hover:bg-surface hover:shadow-card"
                                    >
                                        <span className="flex h-9 w-9 items-center justify-center rounded-full bg-surface text-ink shadow-xs">
                                            <Icon className="h-4 w-4" />
                                        </span>
                                        <span>{entry.label}</span>
                                    </Link>
                                );
                            })}
                        </div>
                    </div>
                </div>
            </section>

            {hasAdsenseBanner ? (
                <Suspense fallback={null}>
                    <HomeAdsenseRuntime
                        activeBanner={heroBanners[bannerIndex]}
                        adsConsent={adsConsent}
                        adsenseClientId={adsenseClientId}
                        bannerIndex={bannerIndex}
                        isBannerInView={isBannerInView}
                        isPageHidden={isPageHidden}
                        onConsentChange={setAdsConsent}
                        onImpression={sendBannerEvent}
                    />
                </Suspense>
            ) : null}

            <PrivacyPolicyFooter />
        </div>
    );
};

const HomeQuickSearch = ({ query, results, onQueryChange }) => {
    const hasQuery = query.trim().length > 0;
    return (
        <div
            className="rounded-full border border-line bg-surface px-4 py-2.5 shadow-card transition focus-within:border-line-strong focus-within:ring-4 focus-within:ring-focus/12"
            data-smoke="home-quick-search"
        >
            <label className="sr-only" htmlFor="home-quick-search">빠른 이동 검색</label>
            <div className="flex items-center gap-2.5">
                <Search className="h-4 w-4 shrink-0 text-ink-subtle" />
                <input
                    id="home-quick-search"
                    type="search"
                    value={query}
                    onChange={(event) => onQueryChange(event.target.value)}
                    placeholder="게임, 게시글, 주변 시설, 할 일 바로 찾기..."
                    className="min-h-7 min-w-0 flex-1 border-0 bg-transparent text-sm font-medium text-ink outline-none placeholder:text-ink-subtle"
                    autoComplete="off"
                />
            </div>
            {hasQuery ? (
                <div className="mt-2.5 grid gap-1.5 border-t border-line pt-2.5 sm:grid-cols-2" role="list" aria-label="빠른 이동 검색 결과">
                    {results.length ? results.map((item) => (
                        <Link
                            key={`${item.to}-${item.title}`}
                            to={item.to}
                            onPointerEnter={() => item.prefetch && prefetchHomeRoute(item.prefetch)}
                            className="rounded-xl bg-control/70 px-3 py-2 text-left transition hover:bg-control"
                            role="listitem"
                        >
                            <span className="block text-xs font-bold text-ink">{item.title}</span>
                            <span className="block text-[11px] text-ink-muted">{item.hint}</span>
                        </Link>
                    )) : (
                        <div className="rounded-xl bg-control/70 px-3 py-2 text-xs text-ink-muted" role="status">
                            일치하는 바로가기가 없습니다.
                        </div>
                    )}
                </div>
            ) : null}
        </div>
    );
};

const PrivacyPolicyFooter = () => {
    const businessInfo = [
        ["상호", "Docky"],
        ["대표자", "김진수"],
        ["사업자등록번호", "    "],
        ["통신판매업신고번호", "    "],
        ["사업장 주소", "대전광역시 서구 계룡로"],
        ["전화번호", "    "],
        ["고객센터", "kjsu1701@naver.com"],
        ["개인정보 보호 문의", "kjsu1701@naver.com"],
        ["호스팅서비스 제공자", "자체 서버 및 Cloudflare"],
        ["사업자정보 확인", "등록 완료 후 공정거래위원회 공개정보로 확인 가능"],
    ];

    return (
        <footer className="rounded-2xl border border-line/80 bg-surface px-5 py-4 text-xs text-ink-muted" aria-labelledby="home-footer-info-heading">
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-line/70 pb-3">
                <div className="flex flex-wrap items-center gap-2">
                    <h2 id="home-footer-info-heading" className="text-xs font-bold text-ink">사업자 정보 및 개인정보처리방침</h2>
                    <span className="rounded-md bg-control px-2 py-0.5 text-[10px] font-semibold text-ink-subtle">시행일 2026.06.03</span>
                </div>
                <span className="text-[11px] font-medium text-ink-subtle">© Docky</span>
            </div>
            <dl className="mt-3 grid grid-cols-1 gap-x-6 gap-y-1 text-[11px] sm:grid-cols-2 lg:grid-cols-3">
                {businessInfo.map(([label, value]) => (
                    <div key={label} className="flex min-w-0 items-baseline gap-2">
                        <dt className="shrink-0 font-semibold text-ink-subtle">{label}</dt>
                        <dd className="min-w-0 break-words text-ink-muted">{value}</dd>
                    </div>
                ))}
            </dl>
            <p className="mt-2 text-[11px] text-amber-700 dark:text-amber-300">
                사업자등록번호, 통신판매업신고번호, 전화번호는 등록 완료 후 갱신하며, 유료 상품 또는 결제 기능 제공 시 거래조건·청약철회·환불·분쟁처리·구매안전서비스 적용 여부를 별도 고지합니다.
            </p>
            <details className="mt-3 rounded-xl border border-line/70 bg-control/50 px-3.5 py-2">
                <summary className="cursor-pointer text-xs font-semibold text-ink">개인정보처리방침 상세 내용 보기</summary>
                <p className="mt-2.5 text-[11px] leading-relaxed">
                    Docky는 개인정보 보호법 등 관계 법령에 따라 이용자의 개인정보를 필요한 범위에서만 처리하며, 처리 목적이 달성된 정보는 지체 없이 파기합니다.
                    이용자는 개인정보의 열람, 정정, 삭제, 처리정지를 요청할 수 있으며 고객센터(kjsu1701@naver.com)로 문의할 수 있습니다.
                </p>
            </details>
        </footer>
    );
};

export default Home;
