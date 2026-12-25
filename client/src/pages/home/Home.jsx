import { lazy, Suspense, useCallback, useEffect, useMemo, useRef, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import {
    ArrowLeft,
    ArrowRight,
    BarChart3,
    Sparkles,
    MessageSquare,
    Eye,
    TrendingUp,
    TrendingDown,
    Car,
    Dices,
    Bot,
    Pause,
    Play,
    Clock3,
    Search,
    Radio,
    UsersRound,
} from "lucide-react";
import { useAuth } from "../../contexts/AuthContext.jsx";
import { formatNumber, formatRelativeTime, stripHtmlTags } from "../../utils/helpers.js";
import { ErrorMessage } from "../../components/ErrorMessage.jsx";
import { EmptyState } from "../../components/EmptyState.jsx";
import { BannerTypeBadge } from "../../common/BannerTypeBadge.jsx";
import { homeAdapter } from "../../adapters/homeAdapter.js";
import { isAdsenseBanner, readStoredAdsConsent } from "../../utils/adsense.js";
import { logClientError } from "../../utils/clientDiagnostics.js";
import { publicImageBackgroundSet } from "../../utils/responsiveImage.js";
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

const isDocumentHidden = () => {
    return typeof document !== "undefined" && Boolean(document.hidden);
};

const isCanceledRequest = (error) => {
    return error?.code === "ERR_CANCELED" || error?.name === "CanceledError" || error?.name === "AbortError";
};

const hasResolvedStats = (value) => Boolean(value?.summary || value?.compare);
const hasItems = (items) => Array.isArray(items) && items.length > 0;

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
    { title: "주변 찾기", hint: "시설 검색", to: "/app/facility", prefetch: "facility" },
    { title: "실시간 채팅", hint: "채팅방과 AI 도우미", to: "/app/chat", prefetch: "chat" },
    { title: "최신 게시글", hint: "최근 커뮤니티 글", to: "/app/boards/FREE_BOARD", prefetch: "boards" },
];

const HOME_BRAND_POINTS = [
    "커뮤니티",
    "게임",
    "생활 탐색",
    "데이터 분석",
];

const readHomeStorage = (key) => {
    if (typeof window === "undefined") return "";
    try {
        return window.localStorage.getItem(key) || "";
    } catch {
        return "";
    }
};

const summarizeProgressSave = (rawValue) => {
    try {
        const parsed = JSON.parse(rawValue);
        const level = parsed?.level || parsed?.player?.level;
        const chapter = parsed?.chapter || parsed?.currentChapter;
        if (level) return `Lv.${level} 저장됨`;
        if (chapter) return `${chapter} 진행 중`;
    } catch {
        // 저장 포맷은 게임 쪽 소유이므로 홈에서는 실패 시 일반 문구만 표시한다.
    }
    return "저장된 진행";
};

const readHomeResumeEntries = () => {
    return HOME_RESUME_SOURCES.map((source) => {
        if (source.type === "room" && isLocalResumeRoomExpired(source.key)) return null;
        const rawValue = readHomeStorage(source.key);
        if (!rawValue) return null;
        const roomTitle = source.titleKey ? readHomeStorage(source.titleKey).trim() : "";
        return {
            key: source.key,
            title: source.title,
            to: source.to,
            type: source.type,
            detail: source.type === "progress" ? summarizeProgressSave(rawValue) : roomTitle || "최근 방",
        };
    }).filter(Boolean).slice(0, 4);
};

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

    const bannerIndex = useMemo(() => {
        if (bannerCount === 0) return 0;
        return currentIndex % bannerCount;
    }, [currentIndex, bannerCount]);

    const hasAdsenseBanner = useMemo(() => {
        return heroBanners.some(isAdsenseBanner);
    }, [heroBanners]);

    const adsenseClientId = useMemo(() => {
        const fromBanner = heroBanners.find((banner) => isAdsenseBanner(banner) && banner?.adsenseClient)?.adsenseClient;
        return fromBanner || import.meta.env.VITE_ADSENSE_CLIENT || "";
    }, [heroBanners]);

    const quickMenuItems = useMemo(() => {
        const items = [
            { to: "/app/boards/FREE_BOARD", icon: MessageSquare, tag: "커뮤니티", title: "사용자게시판", description: "새 글, 공지, 댓글 흐름을 한눈에 따라갑니다.", color: "red", prefetch: "boards" },
            { to: "/app/facility", icon: Car, tag: "생활 탐색", title: "주변 찾기", description: "주차장, 병원, 도서관 등 오늘 필요한 장소를 찾습니다.", color: "sky", prefetch: "facility" },
            { to: "/app/games", icon: Dices, tag: "멀티플레이", title: "게임 허브", description: "12종 프리미엄 보드게임 방과 진행 상태를 이어갑니다.", color: "amber", prefetch: "games" },
            { to: "/app/chat", icon: Bot, tag: "실시간 · AI", title: "실시간 채팅", description: "일반 채팅방과 AI 도우미 대화를 바로 이어갑니다.", color: "blue", prefetch: "chat" },
        ];
        if (!resumeEntries.length) return items;
        return [items[2], items[0], items[1], items[3]];
    }, [resumeEntries.length]);

    const quickSearchResults = useMemo(() => {
        const query = quickQuery.trim().toLowerCase();
        if (!query) return [];
        return HOME_QUICK_COMMANDS.filter((item) => {
            return `${item.title} ${item.hint}`.toLowerCase().includes(query);
        }).slice(0, 4);
    }, [quickQuery]);

    const handleNext = () => {
        if (bannerCount <= 1) return;
        setIsTransitioning(true);
        setCurrentIndex((prev) => {
            // 복제 슬라이드(마지막 index)에서 transition reset 전에 추가 이동이 겹치면
            // index overflow로 빈 화면이 보일 수 있어 상한을 고정한다.
            if (prev >= bannerCount) return prev;
            return prev + 1;
        });
    };

    const handlePrev = () => {
        if (bannerCount <= 1) return;
        // 첫 배너에서 이전 스와이프 시 끝 배너로 자연스럽게 이동시키기 위한 보정.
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
        if (isTransitioning) return;
        const frame = window.requestAnimationFrame(() => setIsTransitioning(true));
        return () => window.cancelAnimationFrame(frame);
    }, [isTransitioning]);

    useEffect(() => {
        if (typeof window === "undefined" || !window.matchMedia) return;
        const query = window.matchMedia("(prefers-reduced-motion: reduce)");
        const handleChange = (event) => {
            if (event.matches) setIsBannerPaused(true);
        };
        handleChange(query);
        query.addEventListener?.("change", handleChange);
        return () => query.removeEventListener?.("change", handleChange);
    }, []);

    useEffect(() => {
        if (typeof document === "undefined") return;
        const handleVisibilityChange = () => setIsPageHidden(isDocumentHidden());
        handleVisibilityChange();
        document.addEventListener("visibilitychange", handleVisibilityChange);
        return () => document.removeEventListener("visibilitychange", handleVisibilityChange);
    }, []);

    useEffect(() => {
        if (typeof window === "undefined") return;
        const refreshResumeEntries = () => setResumeEntries(readHomeResumeEntries());
        const syncAndRefresh = () => {
            refreshResumeEntries();
            syncGameResumeWithServer().then((changed) => {
                if (changed) refreshResumeEntries();
            });
        };
        syncAndRefresh();
        window.addEventListener("storage", refreshResumeEntries);
        window.addEventListener(GAME_RESUME_SYNC_EVENT, refreshResumeEntries);
        window.addEventListener("focus", syncAndRefresh);
        return () => {
            window.removeEventListener("storage", refreshResumeEntries);
            window.removeEventListener(GAME_RESUME_SYNC_EVENT, refreshResumeEntries);
            window.removeEventListener("focus", syncAndRefresh);
        };
    }, [user]);

    useEffect(() => {
        const bannerSection = bannerSectionRef.current;
        if (!bannerSection || typeof IntersectionObserver === "undefined") {
            setIsBannerInView(true);
            return;
        }

        const observer = new IntersectionObserver(
            ([entry]) => {
                setIsBannerInView(Boolean(entry?.isIntersecting && entry.intersectionRatio >= 0.15));
            },
            { threshold: [0, 0.15] }
        );
        observer.observe(bannerSection);
        return () => observer.disconnect();
    }, [bannerCount]);

    useEffect(() => {
        if (bannerCount <= 1 || isBannerPaused || isBannerInteracting || isPageHidden || !isBannerInView) return;
        const timer = setInterval(() => {
            setIsTransitioning(true);
            setCurrentIndex((prev) => {
                if (prev >= bannerCount) return prev;
                return prev + 1;
            });
        }, 4500);
        return () => clearInterval(timer);
    }, [bannerCount, isBannerInView, isBannerInteracting, isBannerPaused, isPageHidden]);

    const updateStats = useCallback((nextStats) => {
        statsRef.current = nextStats;
        setStats(nextStats);
    }, []);

    const updateRecentBoards = useCallback((nextBoards, unavailable) => {
        recentBoardsRef.current = nextBoards;
        setRecentBoards(nextBoards);
        setRecentBoardsUnavailable(Boolean(unavailable));
    }, []);

    const updateHeroBanners = useCallback((nextBanners, unavailable) => {
        heroBannersRef.current = nextBanners;
        setHeroBanners(nextBanners);
        setHeroBannersUnavailable(Boolean(unavailable));
        setCurrentIndex(0);
        setIsTransitioning(true);
        impressionSentRef.current = new Set();
    }, []);

    const applyDashboard = useCallback((result, { preserveExistingOnUnavailable = false } = {}) => {
        if (!(preserveExistingOnUnavailable && result.stats?.unavailable && hasResolvedStats(statsRef.current))) {
            updateStats(result.stats);
        }

        const nextRecentBoards = result.recentBoards || [];
        const preserveRecentBoards = preserveExistingOnUnavailable &&
            result.recentBoardsUnavailable &&
            !hasItems(nextRecentBoards) &&
            hasItems(recentBoardsRef.current);
        if (!preserveRecentBoards) {
            updateRecentBoards(nextRecentBoards, result.recentBoardsUnavailable);
        }

        const nextHeroBanners = result.heroBanners || [];
        const preserveHeroBanners = preserveExistingOnUnavailable &&
            result.heroBannersUnavailable &&
            hasItems(heroBannersRef.current);
        if (!preserveHeroBanners) {
            updateHeroBanners(nextHeroBanners, result.heroBannersUnavailable);
        }
    }, [updateHeroBanners, updateRecentBoards, updateStats]);

    const applyDashboardSection = useCallback((section, { preserveExistingOnUnavailable = false } = {}) => {
        if (Object.prototype.hasOwnProperty.call(section, "stats")) {
            if (!(preserveExistingOnUnavailable && section.stats?.unavailable && hasResolvedStats(statsRef.current))) {
                updateStats(section.stats);
            }
        }
        if (Object.prototype.hasOwnProperty.call(section, "recentBoards")) {
            const nextRecentBoards = section.recentBoards || [];
            const preserveRecentBoards = preserveExistingOnUnavailable &&
                section.recentBoardsUnavailable &&
                !hasItems(nextRecentBoards) &&
                hasItems(recentBoardsRef.current);
            if (!preserveRecentBoards) {
                updateRecentBoards(nextRecentBoards, section.recentBoardsUnavailable);
            }
        }
        if (Object.prototype.hasOwnProperty.call(section, "heroBanners")) {
            const nextHeroBanners = section.heroBanners || [];
            const preserveHeroBanners = preserveExistingOnUnavailable &&
                section.heroBannersUnavailable &&
                hasItems(heroBannersRef.current);
            if (!preserveHeroBanners) {
                updateHeroBanners(nextHeroBanners, section.heroBannersUnavailable);
            }
        }
    }, [updateHeroBanners, updateRecentBoards, updateStats]);

    const fetchData = useCallback(async ({ background = false } = {}) => {
        if (background && dashboardAbortRef.current) return;
        if (dashboardAbortRef.current) {
            dashboardAbortRef.current.abort();
            dashboardAbortRef.current = null;
        }

        const cachedDashboard = background ? null : homeAdapter.peekCachedDashboard({ user });
        if (cachedDashboard) {
            applyDashboard(cachedDashboard);
            setRefreshing(false);
            setLoading(false);
            setError("");
            return;
        }

        const controller = new AbortController();
        dashboardAbortRef.current = controller;

        if (background) {
            setRefreshing(true);
        } else {
            setRefreshing(false);
            setLoading(true);
            setError("");
        }
        try {
            const result = await homeAdapter.fetchDashboard({
                user,
                signal: controller.signal,
                force: background,
                onSection: (section) => {
                    if (controller.signal.aborted || dashboardAbortRef.current !== controller) return;
                    applyDashboardSection(section, { preserveExistingOnUnavailable: background });
                },
            });
            if (controller.signal.aborted || dashboardAbortRef.current !== controller) return;
            applyDashboard(result, { preserveExistingOnUnavailable: background });
        } catch (fetchError) {
            if (isCanceledRequest(fetchError) || controller.signal.aborted || dashboardAbortRef.current !== controller) {
                return;
            }
            logClientError("home.dashboard.fetch", fetchError);
            if (!background) {
                setError("데이터를 불러오는 중 문제가 발생했습니다.");
            }
        } finally {
            if (dashboardAbortRef.current === controller) {
                dashboardAbortRef.current = null;
                if (background) {
                    setRefreshing(false);
                }
                if (!controller.signal.aborted) {
                    setLoading(false);
                }
            }
        }
    }, [applyDashboard, applyDashboardSection, user]);

    const refreshDashboard = useCallback(() => {
        fetchData({ background: true });
    }, [fetchData]);

    const prefetchBoardListRoute = useCallback(() => prefetchHomeRoute("boards"), []);
    const prefetchBoardDetailRoute = useCallback(() => prefetchHomeRoute("boardDetail"), []);

    useEffect(() => {
        fetchData();
        return () => {
            if (dashboardAbortRef.current) {
                dashboardAbortRef.current.abort();
                dashboardAbortRef.current = null;
            }
        };
    }, [fetchData]);

    const sendBannerEvent = useCallback(async (banner, eventType) => {
        try {
            await homeAdapter.trackBannerEvent(banner, eventType);
        } catch {
            // Ignore logging errors on client.
        }
    }, []);

    useEffect(() => {
        const banner = heroBanners[bannerIndex];
        if (!banner?.id) return;
        if (isAdsenseBanner(banner)) return;
        if (isPageHidden || !isBannerInView) return;
        const key = String(banner.id);
        if (impressionSentRef.current.has(key)) return;
        impressionSentRef.current.add(key);
        sendBannerEvent(banner, "IMPRESSION");
    }, [bannerIndex, heroBanners, isBannerInView, isPageHidden, sendBannerEvent]);

    const shouldLoadBannerMedia = (slideIndex) => {
        if (bannerCount <= 1) return true;
        const normalizedSlideIndex = slideIndex % bannerCount;
        const normalizedCurrentIndex = currentIndex % bannerCount;
        const distance = Math.abs(normalizedSlideIndex - normalizedCurrentIndex);
        return distance <= 1 || distance === bannerCount - 1;
    };

    const isActiveBannerSlide = (slideIndex) => {
        if (bannerCount <= 1) return true;
        if (currentIndex >= bannerCount) return slideIndex === bannerCount;
        return slideIndex === currentIndex;
    };

    if (error) return <ErrorMessage message={error} onRetry={fetchData} />;

    const changeRate = Number(stats.compare?.dayOverDayChangeRate) || 0;
    const statsPending = !stats.summary && !stats.unavailable;
    const boardsPending = loading && recentBoards.length === 0 && !recentBoardsUnavailable;
    const bannersPending = bannerCount === 0 && !heroBannersUnavailable;
    const statsUnavailable = Boolean(stats.unavailable);
    const statValue = (value) => (statsPending || statsUnavailable) ? "-" : formatNumber(value || 0);

    return (
        <div className="space-y-4 animate-fade-in pb-10 sm:space-y-6 lg:space-y-7">
            {/* 상단 라이브 텔레메트리 스트립 */}
            <section
                className="surface-panel max-w-full rounded-2xl border border-line/75 bg-surface/92 px-3.5 py-2.5 backdrop-blur-xl sm:rounded-3xl sm:px-5 sm:py-3"
                aria-label="홈 통계 요약"
                aria-busy={statsPending}
            >
                <div className="flex flex-col gap-2 lg:flex-row lg:items-center lg:justify-between lg:gap-3">
                    <div className="flex flex-wrap items-center gap-x-4 gap-y-1 sm:gap-x-6 sm:gap-y-2">
                        <HeaderStat label="전체 회원" value={statValue(stats.summary?.totalMembers)} />
                        <span className="hidden h-4 w-px bg-line sm:inline-block" aria-hidden="true" />
                        <HeaderStat label="전체 게시글" value={statValue(stats.summary?.totalBoards)} />
                        <span className="hidden h-4 w-px bg-line sm:inline-block" aria-hidden="true" />
                        <HeaderStat
                            label="오늘 방문자"
                            value={statValue(stats.summary?.todayVisitors)}
                            trend={!statsUnavailable && stats.compare ? { isGrowth: changeRate >= 0, label: toPercentLabel(changeRate) } : null}
                        />
                        <span className="hidden h-4 w-px bg-line sm:inline-block" aria-hidden="true" />
                        <HeaderStat label="활성 사용자" value={statValue(stats.summary?.activeMembers)} live />
                    </div>
                    <div className="flex flex-wrap items-center gap-1.5 text-xs font-bold sm:gap-2" aria-label="홈 빠른 상태">
                        <Link
                            to="/app/games"
                            className="inline-flex min-h-8 items-center gap-1.5 rounded-full border border-amber-500/20 bg-amber-500/10 px-3 py-1 text-amber-700 transition hover:bg-amber-500/15 dark:text-amber-300 sm:min-h-9 sm:px-3.5 sm:py-1.5"
                        >
                            <Dices className="h-3.5 w-3.5" />
                            {resumeEntries.length ? `이어하기 ${resumeEntries.length}` : "게임 라운지"}
                        </Link>
                        <Link
                            to="/app/boards/FREE_BOARD"
                            className="inline-flex min-h-8 items-center gap-1.5 rounded-full border border-blue-500/20 bg-blue-500/10 px-3 py-1 text-blue-700 transition hover:bg-blue-500/15 dark:text-blue-300 sm:min-h-9 sm:px-3.5 sm:py-1.5"
                        >
                            <MessageSquare className="h-3.5 w-3.5" />
                            최신 글 {recentBoards.length || "-"}
                        </Link>
                    </div>
                </div>
                {statsPending ? (
                    <div className="mt-3 flex flex-wrap items-center gap-2 rounded-xl bg-control px-3 py-2 text-xs font-bold text-ink-muted" role="status" aria-live="polite">
                        <span>통계를 불러오는 중입니다.</span>
                    </div>
                ) : statsUnavailable ? (
                    <div className="mt-3 flex flex-wrap items-center gap-2 rounded-xl border border-amber-500/20 bg-amber-500/10 px-3 py-2 text-xs font-bold text-amber-700 dark:text-amber-300" role="status" aria-live="polite">
                        <span>통계 연결이 지연되고 있습니다.</span>
                        <button
                            type="button"
                            className="rounded-full bg-surface px-3 py-1 font-black text-amber-700 shadow-sm transition hover:bg-control disabled:opacity-60 dark:text-amber-300"
                            onClick={refreshDashboard}
                            disabled={refreshing}
                            aria-label="통계 다시 불러오기"
                        >
                            {refreshing ? "다시 불러오는 중" : "다시 불러오기"}
                        </button>
                    </div>
                ) : null}
            </section>

            <HomeBrandHero
                userName={user?.name || user?.email?.split("@")[0]}
                totalMembers={statValue(stats.summary?.totalMembers)}
                todayVisitors={statValue(stats.summary?.todayVisitors)}
                activeMembers={statValue(stats.summary?.activeMembers)}
                totalBoards={statValue(stats.summary?.totalBoards)}
                boardCount={recentBoards.length}
                resumeCount={resumeEntries.length}
                onBoardsPrefetch={prefetchBoardListRoute}
            />

            <HomeResumeStrip entries={resumeEntries} />

            {/* 운영 배너 캐러셀 (이미지 가독성 스크림 + 정돈된 컨트롤 독) */}
            <section
                ref={bannerSectionRef}
                className="surface-panel relative overflow-hidden rounded-2xl border border-line/80 shadow-panel sm:rounded-[1.75rem]"
                aria-label="홈 배너"
                aria-roledescription="carousel"
                aria-busy={bannersPending}
                data-home-banner-in-view={isBannerInView ? "true" : "false"}
                onTouchStart={(e) => {
                    const touch = e.touches?.[0];
                    if (!touch) return;
                    touchStartRef.current = { x: touch.clientX, y: touch.clientY };
                }}
                onTouchEnd={(e) => {
                    const touch = e.changedTouches?.[0];
                    if (!touch || bannerCount <= 1) return;
                    const deltaX = touch.clientX - touchStartRef.current.x;
                    const deltaY = touch.clientY - touchStartRef.current.y;
                    const minSwipeDistance = 40;
                    const isHorizontalSwipe = Math.abs(deltaX) > minSwipeDistance && Math.abs(deltaX) > Math.abs(deltaY);
                    if (!isHorizontalSwipe) return;
                    setIsBannerPaused(true);
                    if (deltaX < 0) handleNext();
                    if (deltaX > 0) handlePrev();
                }}
                onMouseEnter={() => setIsBannerInteracting(true)}
                onMouseLeave={() => setIsBannerInteracting(false)}
                onFocusCapture={() => setIsBannerInteracting(true)}
                onBlurCapture={(event) => {
                    if (!event.currentTarget.contains(event.relatedTarget)) {
                        setIsBannerInteracting(false);
                    }
                }}
            >
                {heroBannersUnavailable ? (
                    <div className="pointer-events-none absolute left-4 right-4 top-4 z-20 flex justify-end sm:left-auto sm:right-6">
                        <div className="pointer-events-auto max-w-full rounded-2xl border border-amber-500/25 bg-surface/95 px-4 py-3 text-xs font-bold text-amber-800 shadow-xl backdrop-blur dark:text-amber-300" role="status" aria-live="polite">
                            <div className="flex flex-wrap items-center justify-end gap-2">
                                <span>운영 배너 연결이 지연되고 있습니다.</span>
                                <button
                                    type="button"
                                    className="rounded-full bg-amber-500/15 px-3 py-1 font-black text-amber-700 hover:bg-amber-500/25 disabled:opacity-60 dark:text-amber-200"
                                    onClick={refreshDashboard}
                                    disabled={refreshing}
                                    aria-label="운영 배너 다시 불러오기"
                                >
                                    {refreshing ? "다시 불러오는 중" : "다시 불러오기"}
                                </button>
                            </div>
                        </div>
                    </div>
                ) : null}
                {bannersPending ? (
                    <div className="min-h-[168px] bg-gradient-to-br from-slate-950 via-slate-900 to-slate-800 p-5 text-white sm:min-h-[224px] sm:p-8 lg:min-h-[244px]" data-home-banner-loading="true" role="status" aria-live="polite" aria-label="운영 배너를 불러오는 중입니다.">
                        <div className="inline-flex items-center gap-2 rounded-full border border-white/15 bg-white/10 px-3.5 py-1 text-xs font-bold text-white/90 backdrop-blur-md">
                            <Sparkles className="h-3.5 w-3.5 text-amber-300" />
                            운영 배너 불러오는 중
                        </div>
                        <div className="mt-5 max-w-2xl space-y-3 sm:mt-7">
                            <div className="h-7 w-3/4 animate-pulse rounded-xl bg-white/15 sm:h-9" />
                            <div className="h-4 w-full animate-pulse rounded-full bg-white/10" />
                            <div className="h-4 w-2/3 animate-pulse rounded-full bg-white/10" />
                        </div>
                    </div>
                ) : (
                    <div
                        className={`flex min-w-full flex-nowrap ${isTransitioning ? "transition-transform duration-700 ease-out" : ""}`}
                        data-home-banner-track="true"
                        aria-live={isBannerPaused ? "polite" : "off"}
                        style={{
                            transform: `translateX(-${currentIndex * 100}%)`
                        }}
                        onTransitionEnd={handleTransitionEnd}
                    >
                        {loopBanners.map((banner, idx) => (
                            <div
                                key={`${banner.id}-${idx}`}
                                className="w-full flex-shrink-0"
                                aria-hidden={!isActiveBannerSlide(idx)}
                                aria-roledescription="slide"
                                aria-label={`${(idx % bannerCount) + 1} / ${bannerCount}`}
                            >
                                {(() => {
                                    const adsense = isAdsenseBanner(banner);
                                    const imageUrl = String(banner?.imageUrl || "").trim();
                                    const shouldLoadMedia = shouldLoadBannerMedia(idx);
                                    const hasImageBackground = shouldLoadMedia && !adsense && Boolean(imageUrl);
                                    // 운영 배너 규칙/ops rule: CONTENT + image_url는 배너 전체 배경으로 사용.
                                    const contentBannerStyle = hasImageBackground
                                        ? {
                                            backgroundImage: publicImageBackgroundSet(imageUrl, 960, 1600),
                                            backgroundSize: "cover",
                                            backgroundPosition: "center",
                                        }
                                        : undefined;

                                    return (
                                        <div
                                            className={`relative min-h-[168px] p-5 sm:min-h-[224px] sm:p-8 lg:min-h-[244px] ${adsense ? "bg-surface text-ink" : "text-white"} ${!adsense && !hasImageBackground ? "bg-[radial-gradient(circle_at_82%_18%,rgba(56,189,248,0.28),transparent_42%),radial-gradient(circle_at_14%_86%,rgba(239,68,68,0.26),transparent_48%),linear-gradient(135deg,#0f172a_0%,#1e293b_55%,#0f172a_100%)]" : ""}`}
                                            style={contentBannerStyle}
                                        >
                                            {hasImageBackground ? (
                                                <div className="pointer-events-none absolute inset-0 bg-gradient-to-r from-slate-950/78 via-slate-950/42 to-slate-950/15" aria-hidden="true" />
                                            ) : null}
                                            <div className={`relative z-10 ${hasImageBackground ? "max-w-3xl [text-shadow:0_2px_12px_rgba(15,23,42,0.72)]" : ""}`}>
                                                <BannerTypeBadge
                                                    type={banner.type}
                                                    label={banner.typeLabel}
                                                    tone={adsense ? "surface" : hasImageBackground ? "image" : "glass"}
                                                />

                                                {adsense ? (
                                                    <div className="mt-3">
                                                        <h1 className="text-lg font-black tracking-tight text-ink sm:text-2xl">{banner.title || "광고"}</h1>
                                                        {banner.description ? (
                                                            <p className="mt-2 line-clamp-2 max-w-3xl text-sm font-medium text-ink-muted">{banner.description}</p>
                                                        ) : null}
                                                        <div className="mt-4 rounded-2xl border border-line bg-control p-3">
                                                            {adsConsent === null ? (
                                                                <div className="flex min-h-[130px] items-center justify-center rounded-xl border border-dashed border-line bg-surface px-4 text-center text-xs font-bold text-ink-muted" role="status" aria-live="polite">
                                                                    광고 개인화 설정을 선택하면 이 영역이 활성화됩니다.
                                                                </div>
                                                            ) : (
                                                                <ins
                                                                    className="adsbygoogle"
                                                                    style={{ display: "block", minHeight: "130px" }}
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
                                                        <h1 className="mt-3 line-clamp-2 text-xl font-black tracking-tight sm:text-3xl lg:text-4xl">{banner.title}</h1>
                                                        <p className="mt-2 line-clamp-2 max-w-2xl text-sm font-medium leading-relaxed text-white/90 sm:text-base">
                                                            {banner.description}
                                                        </p>
                                                        <div className="mt-5 flex flex-wrap items-center gap-3">
                                                            {banner.linkUrl && banner.linkTarget === "EXTERNAL" ? (
                                                                <a
                                                                    href={banner.linkUrl}
                                                                    target="_blank"
                                                                    rel="noopener noreferrer"
                                                                    className="inline-flex min-h-10 items-center gap-2 rounded-full bg-white px-5 py-2 text-sm font-bold text-slate-950 shadow-sm transition hover:bg-slate-100"
                                                                    onClick={() => sendBannerEvent(banner, "CLICK")}
                                                                    tabIndex={isActiveBannerSlide(idx) ? undefined : -1}
                                                                >
                                                                    {banner.ctaText || "자세히 보기"}
                                                                    <ArrowRight className="h-4 w-4" />
                                                                </a>
                                                            ) : null}
                                                            {banner.linkUrl && banner.linkTarget === "INTERNAL" ? (
                                                                <Link
                                                                    to={banner.linkUrl}
                                                                    className="inline-flex min-h-10 items-center gap-2 rounded-full bg-white px-5 py-2 text-sm font-bold text-slate-950 shadow-sm transition hover:bg-slate-100"
                                                                    onClick={(event) => {
                                                                        event.preventDefault();
                                                                        sendBannerEvent(banner, "CLICK");
                                                                        navigate(banner.linkUrl);
                                                                    }}
                                                                    tabIndex={isActiveBannerSlide(idx) ? undefined : -1}
                                                                >
                                                                    {banner.ctaText || "자세히 보기"}
                                                                    <ArrowRight className="h-4 w-4" />
                                                                </Link>
                                                            ) : null}
                                                        </div>
                                                    </>
                                                )}
                                            </div>
                                        </div>
                                    );
                                })()}
                            </div>
                        ))}
                    </div>
                )}

                {bannerCount > 1 && (
                    <div className="flex flex-wrap items-center justify-between gap-2 border-t border-line bg-surface/95 px-4 py-2.5 backdrop-blur sm:px-6">
                        <button
                            type="button"
                            className="inline-flex min-h-9 items-center gap-1.5 rounded-full border border-line bg-surface px-3.5 py-1.5 text-xs font-bold text-ink-muted transition hover:bg-control hover:text-ink"
                            onClick={() => setIsBannerPaused((prev) => !prev)}
                            aria-pressed={isBannerPaused}
                            aria-label={isBannerPaused ? "배너 자동 전환 재생" : "배너 자동 전환 일시정지"}
                        >
                            {isBannerPaused ? <Play className="h-3.5 w-3.5" /> : <Pause className="h-3.5 w-3.5" />}
                            {isBannerPaused ? "배너 재생" : "배너 일시정지"}
                        </button>
                        <div className="flex items-center gap-1.5">
                            {heroBanners.map((banner, idx) => (
                                <button
                                    key={banner.id}
                                    type="button"
                                    className={`h-2 rounded-full transition-all duration-300 ${idx === bannerIndex ? "w-7 bg-primary-500" : "w-2 bg-control-hover hover:bg-ink-subtle/40"}`}
                                    onClick={() => {
                                        setIsBannerPaused(true);
                                        setIsTransitioning(true);
                                        setCurrentIndex(idx);
                                    }}
                                    aria-label={`배너 ${idx + 1}번 보기`}
                                    aria-current={idx === bannerIndex ? "true" : undefined}
                                />
                            ))}
                        </div>
                        <div className="flex items-center gap-1.5">
                            <button
                                type="button"
                                className="inline-flex h-9 w-9 items-center justify-center rounded-full border border-line bg-surface text-ink-muted transition hover:bg-control hover:text-ink"
                                onClick={() => {
                                    setIsBannerPaused(true);
                                    handlePrev();
                                }}
                                aria-label="이전 배너 보기"
                                title="이전 배너 보기"
                            >
                                <ArrowLeft className="h-4 w-4" />
                            </button>
                            <button
                                type="button"
                                className="inline-flex h-9 w-9 items-center justify-center rounded-full border border-line bg-surface text-ink-muted transition hover:bg-control hover:text-ink"
                                onClick={() => {
                                    setIsBannerPaused(true);
                                    handleNext();
                                }}
                                aria-label="다음 배너 보기"
                                title="다음 배너 보기"
                            >
                                <ArrowRight className="h-4 w-4" />
                            </button>
                        </div>
                    </div>
                )}
            </section>

            {/* 주요 서비스 섹션 */}
            <section className="space-y-4" aria-labelledby="home-quick-menu-heading">
                <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
                    <div className="space-y-1 px-1">
                        <h2 id="home-quick-menu-heading" className="text-xl font-black tracking-tight text-ink sm:text-2xl">주요 서비스</h2>
                        <p className="text-sm font-medium text-ink-muted">커뮤니티, 보드게임, 생활 탐색, 실시간 채팅을 한 곳에서 바로 시작하세요.</p>
                    </div>
                    <div className="w-full sm:max-w-xs lg:max-w-sm">
                        <HomeQuickSearch
                            query={quickQuery}
                            results={quickSearchResults}
                            onQueryChange={setQuickQuery}
                        />
                    </div>
                </div>
                <div className="grid grid-cols-2 gap-3 sm:grid-cols-2 sm:gap-4 lg:grid-cols-4">
                    {quickMenuItems.map((item) => (
                        <QuickMenuLink key={item.to} {...item} />
                    ))}
                </div>
            </section>

            {/* 최신 게시글 섹션 */}
            <section className="space-y-4" aria-labelledby="home-boards-heading" aria-busy={boardsPending}>
                <div className="flex items-end justify-between px-1">
                    <div className="space-y-1">
                        <h2 id="home-boards-heading" className="text-xl font-black tracking-tight text-ink sm:text-2xl">최신 게시글</h2>
                        <p className="text-sm font-medium text-ink-muted">방금 올라온 커뮤니티 소식과 이야기를 빠르게 확인하세요.</p>
                    </div>
                    <Link
                        to="/app/boards/FREE_BOARD"
                        className="group inline-flex min-h-10 items-center gap-1.5 rounded-full border border-line bg-surface px-4 py-1.5 text-xs font-bold text-ink transition hover:border-primary-500/40 hover:text-primary-600 sm:text-sm"
                        onPointerEnter={prefetchBoardListRoute}
                        onFocus={prefetchBoardListRoute}
                        onTouchStart={prefetchBoardListRoute}
                        aria-label="최신 게시글 전체보기"
                    >
                        전체보기 <ArrowRight className="h-3.5 w-3.5 transition-transform group-hover:translate-x-0.5" />
                    </Link>
                </div>
                {boardsPending ? (
                    <div className="grid grid-cols-1 gap-3.5 md:grid-cols-2 lg:grid-cols-3" data-home-boards-loading="true" role="status" aria-live="polite" aria-label="최신 게시글을 불러오는 중입니다.">
                        {[0, 1, 2].map((item) => (
                            <div key={item} className="surface-card rounded-2xl p-5">
                                <div className="mb-3 h-4 w-28 animate-pulse rounded-lg bg-control" />
                                <div className="mb-3 h-5 w-3/4 animate-pulse rounded-xl bg-control" />
                                <div className="space-y-2">
                                    <div className="h-4 w-full animate-pulse rounded-full bg-control" />
                                    <div className="h-4 w-2/3 animate-pulse rounded-full bg-control" />
                                </div>
                                <div className="mt-4 border-t border-line pt-3">
                                    <div className="h-4 w-20 animate-pulse rounded-full bg-control" />
                                </div>
                            </div>
                        ))}
                    </div>
                ) : recentBoardsUnavailable ? (
                    <div className="rounded-2xl border border-amber-500/25 bg-amber-500/10 p-5 shadow-sm" role="status" aria-live="polite">
                        <div className="flex flex-wrap items-center justify-between gap-3">
                            <div>
                                <p className="text-sm font-black text-amber-800 dark:text-amber-200">최신 게시글 연결이 지연되고 있습니다.</p>
                                <p className="mt-1 text-xs font-medium text-amber-700 dark:text-amber-300">잠시 후 다시 불러오면 새 글 목록을 확인할 수 있습니다.</p>
                            </div>
                            <button
                                type="button"
                                className="rounded-full bg-surface px-4 py-2 text-xs font-black text-amber-700 shadow-sm hover:bg-control disabled:opacity-60 dark:text-amber-200"
                                onClick={refreshDashboard}
                                disabled={refreshing}
                                aria-label="최신 게시글 다시 불러오기"
                            >
                                {refreshing ? "다시 불러오는 중" : "다시 불러오기"}
                            </button>
                        </div>
                    </div>
                ) : recentBoards.length > 0 ? (
                    <div className="grid grid-cols-1 gap-3.5 md:grid-cols-2 lg:grid-cols-3">
                        {recentBoards.map((board) => {
                            const boardTimeLabel = toBoardTimeLabel(board.createdAt);
                            return (
                                <Link
                                    key={board.id}
                                    to={`/app/boards/${board.kind}/${board.id}`}
                                    className="surface-card group flex flex-col justify-between rounded-2xl border border-line/80 bg-surface p-5 transition-all duration-200 hover:-translate-y-0.5 hover:border-primary-500/35 hover:shadow-panel"
                                    onPointerEnter={prefetchBoardDetailRoute}
                                    onFocus={prefetchBoardDetailRoute}
                                    onTouchStart={prefetchBoardDetailRoute}
                                    aria-label={`최신 게시글 ${board.title || "제목 없음"} 자세히 보기`}
                                >
                                    <div>
                                        <div className="mb-3 flex flex-wrap items-center gap-2">
                                            <span className="rounded-full bg-primary-500/10 px-2.5 py-0.5 text-[11px] font-bold text-primary-700 dark:text-primary-300">
                                                {board.kindLabel || "게시글"}
                                            </span>
                                            <span className="text-[11px] font-semibold text-ink-muted">{board.creator}</span>
                                            {boardTimeLabel ? (
                                                <>
                                                    <span className="h-1 w-1 rounded-full bg-line" aria-hidden="true" />
                                                    <span className="text-[11px] font-medium text-ink-subtle">{boardTimeLabel}</span>
                                                </>
                                            ) : null}
                                        </div>
                                        <h3 className="mb-2 line-clamp-1 text-base font-bold tracking-tight text-ink transition-colors group-hover:text-primary-600 sm:text-[17px]">
                                            {board.title}
                                        </h3>
                                        <p className="mb-4 line-clamp-2 text-sm font-normal leading-relaxed text-ink-muted">
                                            {stripHtmlTags(board.contents)}
                                        </p>
                                    </div>
                                    <div className="flex items-center justify-between border-t border-line/70 pt-3">
                                        <div className="flex items-center gap-1.5 text-xs font-semibold tabular-nums text-ink-subtle">
                                            <Eye className="h-3.5 w-3.5" />
                                            <span>{formatNumber(board.viewCount)}</span>
                                        </div>
                                        <span className="inline-flex h-8 w-8 items-center justify-center rounded-full bg-control text-ink-muted transition-all duration-200 group-hover:bg-primary-600 group-hover:text-white">
                                            <ArrowRight className="h-3.5 w-3.5" />
                                        </span>
                                    </div>
                                </Link>
                            );
                        })}
                    </div>
                ) : (
                    <div className="surface-panel rounded-2xl border-dashed">
                        <EmptyState message="아직 최신 게시글이 없습니다." subMessage="첫 게시글을 작성해 커뮤니티를 시작해보세요." />
                    </div>
                )}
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

const HomeBrandHero = ({
    userName,
    totalMembers,
    todayVisitors,
    activeMembers,
    totalBoards,
    boardCount,
    resumeCount,
    onBoardsPrefetch,
}) => {
    const displayName = String(userName || "").trim();
    const greetingName = displayName.length > 14 ? `${displayName.slice(0, 14)}...` : displayName;
    const statCards = [
        { label: "오늘 방문자", value: todayVisitors, icon: Radio, accent: "text-emerald-600 dark:text-emerald-300", chipBg: "bg-emerald-500/10" },
        { label: "활성 사용자", value: activeMembers, icon: UsersRound, accent: "text-blue-600 dark:text-sky-300", chipBg: "bg-blue-500/10" },
        { label: "전체 게시글", value: totalBoards, icon: BarChart3, accent: "text-amber-600 dark:text-amber-300", chipBg: "bg-amber-500/10" },
    ];

    return (
        <section
            className="relative isolate overflow-hidden rounded-[1.5rem] border border-line/80 bg-surface text-ink shadow-panel sm:rounded-[2rem]"
            aria-labelledby="home-brand-hero-heading"
        >
            {/* 밝은 알라바스터 펄 광원 & 다크 옵시디언 은은한 조명 */}
            <div
                className="pointer-events-none absolute -right-24 -top-28 h-80 w-80 rounded-full bg-blue-500/[0.09] blur-3xl dark:bg-sky-500/[0.16]"
                aria-hidden="true"
            />
            <div
                className="pointer-events-none absolute -bottom-28 left-1/4 h-72 w-72 rounded-full bg-amber-400/[0.08] blur-3xl dark:bg-indigo-500/[0.14]"
                aria-hidden="true"
            />
            <div
                className="pointer-events-none absolute inset-x-0 top-0 h-px bg-gradient-to-r from-transparent via-blue-500/25 to-transparent dark:via-white/20"
                aria-hidden="true"
            />

            <div className="relative grid gap-4 px-4 py-4 sm:gap-6 sm:px-7 sm:py-6 lg:grid-cols-[1.06fr_0.94fr] lg:items-center lg:gap-8 lg:px-9 lg:py-8">
                <div className="flex min-w-0 flex-col justify-between gap-3.5 sm:gap-5">
                    <div>
                        <div className="flex items-start justify-between gap-3">
                            <div className="min-w-0 flex-1">
                                <div className="inline-flex max-w-full items-center gap-2 rounded-full border border-line/80 bg-control/85 px-3 py-1 text-[11px] font-bold text-ink-muted backdrop-blur-md sm:text-xs">
                                    <span className="relative flex h-2 w-2 shrink-0">
                                        <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-emerald-500 opacity-55" />
                                        <span className="relative inline-flex h-2 w-2 rounded-full bg-emerald-500" />
                                    </span>
                                    <span className="truncate">
                                        {greetingName ? `${greetingName}님, 환영합니다 · Docky 허브` : "일상과 플레이의 프리미엄 허브 · Docky"}
                                    </span>
                                </div>

                                <h1
                                    id="home-brand-hero-heading"
                                    className="mt-2.5 break-keep text-[1.42rem] font-black leading-[1.18] tracking-[-0.03em] text-ink sm:mt-3.5 sm:text-4xl lg:text-[2.85rem]"
                                >
                                    <span className="block">재미가 모이는 항구,</span>
                                    <span className="mt-0.5 block bg-gradient-to-r from-blue-600 via-indigo-600 to-rose-500 bg-clip-text pb-1 leading-[1.16] text-transparent dark:from-white dark:via-sky-300 dark:to-indigo-300">
                                        Docky
                                    </span>
                                </h1>
                            </div>

                            {/* 모바일/태블릿 전용 컴팩트 3D 스튜디오 아트워크 피크 (세로 높이 증가 없이 시각 임팩트 제공) */}
                            <div className="relative mt-1 h-16 w-24 shrink-0 overflow-hidden rounded-2xl border border-line/80 bg-control shadow-card sm:h-20 sm:w-32 lg:hidden">
                                <img
                                    src="/images/studio/docky-home-hero.jpg"
                                    alt="Docky 스튜디오 등대와 서비스 허브 아트워크"
                                    className="h-full w-full object-cover"
                                    loading="eager"
                                    decoding="async"
                                />
                                <div className="pointer-events-none absolute inset-0 ring-1 ring-inset ring-black/5 dark:ring-white/10" aria-hidden="true" />
                            </div>
                        </div>

                        <p className="mt-1.5 line-clamp-2 max-w-xl text-xs font-medium leading-5 text-ink-muted sm:mt-2.5 sm:line-clamp-none sm:text-[15px] sm:leading-6">
                            커뮤니티 소통부터 스튜디오 퀄리티 멀티플레이 보드게임, 주변 시설 탐색, AI 도우미까지
                            일상의 모든 즐거움을 밝고 매끄러운 경험으로 연결합니다.
                        </p>
                    </div>

                    <div className="grid grid-cols-2 gap-2 sm:flex sm:flex-wrap sm:items-center sm:gap-2.5">
                        <Link
                            to="/app/games"
                            className="inline-flex min-h-11 items-center justify-center gap-1.5 rounded-full bg-ink px-4 py-2 text-xs font-extrabold text-surface shadow-panel transition hover:opacity-92 active:scale-[0.985] sm:px-5 sm:py-2.5 sm:text-sm"
                            onPointerEnter={() => prefetchHomeRoute("games")}
                            onFocus={() => prefetchHomeRoute("games")}
                            onTouchStart={() => prefetchHomeRoute("games")}
                        >
                            <Dices className="h-3.5 w-3.5 text-amber-400 sm:h-4 sm:w-4" />
                            {resumeCount ? `이어하기 ${resumeCount}` : "게임 라운지"}
                            <ArrowRight className="h-3.5 w-3.5 sm:h-4 sm:w-4" />
                        </Link>
                        <Link
                            to="/app/boards/FREE_BOARD"
                            className="inline-flex min-h-11 items-center justify-center gap-1.5 rounded-full border border-line bg-control/80 px-4 py-2 text-xs font-bold text-ink transition hover:border-blue-500/35 hover:bg-surface active:scale-[0.985] sm:px-5 sm:py-2.5 sm:text-sm"
                            onPointerEnter={onBoardsPrefetch}
                            onFocus={onBoardsPrefetch}
                            onTouchStart={onBoardsPrefetch}
                        >
                            새 글 보러가기
                            <ArrowRight className="h-3.5 w-3.5 text-ink-muted sm:h-4 sm:w-4" />
                        </Link>
                    </div>

                    <dl className="grid grid-cols-3 gap-2 sm:gap-2.5">
                        {statCards.map((item) => {
                            const Icon = item.icon;
                            return (
                                <div
                                    key={item.label}
                                    className="min-w-0 rounded-2xl border border-line/70 bg-control/65 px-2.5 py-2 backdrop-blur-md transition hover:border-line sm:px-3.5 sm:py-3"
                                >
                                    <dt className="flex items-center gap-1.5 text-[10px] font-bold text-ink-muted sm:text-[11px]">
                                        <span className={`inline-flex h-4 w-4 shrink-0 items-center justify-center rounded-md sm:h-5 sm:w-5 ${item.chipBg}`}>
                                            <Icon className={`h-2.5 w-2.5 sm:h-3 sm:w-3 ${item.accent}`} />
                                        </span>
                                        <span className="truncate">{item.label}</span>
                                    </dt>
                                    <dd className="mt-1 truncate text-base font-black tabular-nums tracking-tight text-ink sm:text-xl">
                                        {item.value}
                                    </dd>
                                </div>
                            );
                        })}
                    </dl>
                </div>

                {/* 데스크톱 스튜디오 3D 쇼케이스 프레임 */}
                <div className="hidden min-w-0 lg:block">
                    <DockySignalArtwork boardCount={boardCount} totalMembers={totalMembers} resumeCount={resumeCount} />
                </div>
            </div>

            <div className="relative hidden border-t border-line/70 bg-control/45 sm:grid sm:grid-cols-4">
                {HOME_BRAND_POINTS.map((point, index) => (
                    <div
                        key={point}
                        className="flex items-center gap-2 border-line/70 px-5 py-2.5 text-xs font-bold text-ink-muted sm:border-r sm:text-[13px] last:sm:border-r-0"
                    >
                        <span
                            className={`h-2 w-2 shrink-0 rounded-full ${
                                ["bg-rose-500", "bg-amber-500", "bg-blue-500", "bg-emerald-500"][index % 4]
                            }`}
                            aria-hidden="true"
                        />
                        <span>{point}</span>
                    </div>
                ))}
            </div>
        </section>
    );
};

const DockySignalArtwork = ({ boardCount, totalMembers, resumeCount = 0 }) => {
    return (
        <div className="group relative overflow-hidden rounded-[1.5rem] border border-line/80 bg-control shadow-panel">
            <div className="relative aspect-[16/10] w-full overflow-hidden">
                <img
                    src="/images/studio/docky-home-hero.jpg"
                    alt="Docky 서비스 흐름을 표현한 시각 자산"
                    aria-label="Docky 서비스 흐름을 표현한 시각 자산"
                    className="studio-hero-float h-full w-full object-cover"
                    loading="eager"
                    decoding="async"
                />
                <div
                    className="pointer-events-none absolute inset-0 bg-gradient-to-t from-slate-950/65 via-slate-950/12 to-transparent"
                    aria-hidden="true"
                />

                {/* 상단 좌측 플로팅 글래스 상태 필 */}
                <div className="absolute left-4 top-4 inline-flex items-center gap-2 rounded-full border border-white/60 bg-white/95 px-3 py-1.5 text-[11px] font-extrabold text-slate-900 shadow-lg backdrop-blur-xl dark:border-white/15 dark:bg-slate-950/90 dark:text-white">
                    <span className="h-2 w-2 rounded-full bg-emerald-500" aria-hidden="true" />
                    <span>Docky 스튜디오 플랫폼</span>
                </div>

                {/* 하단 에디토리얼 라이브 오버레이 카드 */}
                <div className="absolute inset-x-3.5 bottom-3.5 flex items-center justify-between gap-3 rounded-2xl border border-white/50 bg-white/95 px-4 py-3 text-slate-900 shadow-xl backdrop-blur-xl dark:border-white/15 dark:bg-slate-950/90 dark:text-white">
                    <div className="min-w-0">
                        <p className="text-[11px] font-bold text-slate-500 dark:text-slate-400">실시간 연결 커뮤니티</p>
                        <p className="mt-0.5 truncate text-sm font-black tabular-nums">
                            {totalMembers}명 연결 · 최신 글 {boardCount || 0}건
                        </p>
                    </div>
                    <span className="shrink-0 rounded-full bg-blue-600 px-3 py-1 text-[11px] font-black text-white shadow-sm">
                        {resumeCount ? `진행 중 ${resumeCount}` : "11종 보드게임"}
                    </span>
                </div>
            </div>
        </div>
    );
};

const HomeResumeStrip = ({ entries }) => {
    if (!entries.length) return null;

    return (
        <section
            className="rounded-2xl border border-amber-500/25 bg-amber-500/[0.07] p-4 shadow-card backdrop-blur-sm sm:p-5"
            aria-label="최근 이어하기"
            data-smoke="home-resume-strip"
        >
            <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2.5">
                    <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-amber-500/15 text-amber-600 dark:text-amber-300">
                        <Clock3 className="h-4 w-4" />
                    </span>
                    <div>
                        <h2 className="text-sm font-black text-ink">최근 이어하기</h2>
                        <p className="text-xs font-medium text-ink-muted">진행 중인 방과 저장된 게임만 표시합니다.</p>
                    </div>
                </div>
                <Link
                    to="/app/games"
                    className="inline-flex min-h-9 items-center rounded-full border border-line bg-surface px-3.5 py-1.5 text-xs font-bold text-ink transition hover:border-amber-500/40 hover:text-amber-700 dark:hover:text-amber-300"
                >
                    전체 게임
                </Link>
            </div>
            <div className="mt-3.5 grid gap-2.5 sm:grid-cols-2 lg:grid-cols-4">
                {entries.map((entry) => (
                    <Link
                        key={entry.key}
                        to={entry.to}
                        className="group flex min-h-14 min-w-0 items-center justify-between gap-3 rounded-xl border border-line/80 bg-surface px-3.5 py-2.5 shadow-sm transition hover:-translate-y-0.5 hover:border-amber-500/40 hover:shadow-md"
                    >
                        <span className="min-w-0">
                            <span className="block truncate text-sm font-bold text-ink">{entry.title}</span>
                            <span className="block truncate text-xs font-medium text-ink-muted">{entry.detail}</span>
                        </span>
                        <span className="shrink-0 rounded-full bg-amber-500/15 px-2.5 py-1 text-[11px] font-bold text-amber-700 transition group-hover:bg-amber-500 group-hover:text-slate-950 dark:text-amber-300">
                            이어하기
                        </span>
                    </Link>
                ))}
            </div>
        </section>
    );
};

const HomeQuickSearch = ({ query, results, onQueryChange }) => {
    const hasQuery = query.trim().length > 0;

    return (
        <div
            className="rounded-2xl border border-line bg-surface px-3.5 py-2.5 shadow-card transition focus-within:border-primary-500/60 focus-within:ring-4 focus-within:ring-focus/15"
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
                    placeholder="게임, 게시판, 주변 찾기 검색"
                    className="min-h-7 min-w-0 flex-1 bg-transparent text-sm font-semibold text-ink outline-none placeholder:text-ink-subtle"
                    autoComplete="off"
                />
            </div>
            {hasQuery ? (
                <div className="mt-2.5 grid gap-2 border-t border-line pt-2.5 sm:grid-cols-2" role="list" aria-label="빠른 이동 검색 결과">
                    {results.length ? results.map((item) => {
                        const handlePrefetch = () => {
                            if (item.prefetch) prefetchHomeRoute(item.prefetch);
                        };
                        return (
                            <Link
                                key={`${item.to}-${item.title}`}
                                to={item.to}
                                className="rounded-xl bg-control px-3 py-2 text-left transition hover:bg-primary-500/10"
                                onPointerEnter={handlePrefetch}
                                onFocus={handlePrefetch}
                                onFocusCapture={handlePrefetch}
                                onTouchStart={handlePrefetch}
                                aria-label={`${item.title} 바로 이동`}
                                role="listitem"
                            >
                                <span className="block text-sm font-bold text-ink">{item.title}</span>
                                <span className="block text-xs font-medium text-ink-muted">{item.hint}</span>
                            </Link>
                        );
                    }) : (
                        <div className="rounded-xl bg-control px-3 py-2 text-xs font-semibold text-ink-muted" role="status">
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
    const privacyItems = [
        {
            title: "처리 목적",
            body: "회원가입과 로그인, 게시판·채팅·게임·알림 등 서비스 제공, 부정 이용 방지, 보안 사고 대응, 이용 통계 개선을 위해 필요한 범위에서 개인정보를 처리합니다.",
        },
        {
            title: "처리 항목",
            body: "계정 식별정보, 이름 또는 닉네임, 이메일, 휴대전화번호, 프로필 이미지, 서비스 이용기록, 접속 로그, IP 주소, 쿠키 및 인증 토큰 등 서비스 이용 과정에서 필요한 정보가 처리될 수 있습니다.",
        },
        {
            title: "보유 기간",
            body: "개인정보는 처리 목적 달성 또는 회원 탈퇴 시 지체 없이 파기합니다. 다만 관계 법령에 따라 보존이 필요한 경우 해당 법령에서 정한 기간 동안 분리 보관합니다.",
        },
        {
            title: "제3자 제공 및 위탁",
            body: "법령에 근거가 있거나 이용자의 동의가 있는 경우를 제외하고 개인정보를 제3자에게 제공하지 않습니다. 서비스 운영에 필요한 외부 처리위탁이 발생하는 경우 수탁자와 업무 내용을 공개하고 필요한 보호조치를 적용합니다.",
        },
        {
            title: "정보주체 권리",
            body: "이용자는 개인정보의 열람, 정정, 삭제, 처리정지, 동의 철회를 요청할 수 있으며, 서비스는 본인 확인 후 관련 법령이 정한 절차에 따라 처리합니다.",
        },
        {
            title: "안전성 확보조치",
            body: "접근권한 관리, 인증정보 보호, 전송구간 암호화, 접속기록 관리, 파일 업로드 제한, 개인정보 접근 최소화 등 기술적·관리적 보호조치를 적용합니다.",
        },
    ];

    return (
        <footer className="rounded-2xl border border-line/80 bg-surface/85 px-4 py-5 text-xs text-ink-muted shadow-card sm:px-6" aria-labelledby="home-footer-info-heading">
            <div className="space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2 border-b border-line/70 pb-3">
                    <div className="flex flex-wrap items-center gap-2.5">
                        <h2 id="home-footer-info-heading" className="text-xs font-black text-ink sm:text-sm">사업자 정보 및 개인정보처리방침</h2>
                        <span className="rounded-full bg-control px-2.5 py-0.5 text-[11px] font-bold text-ink-muted">시행일 2026.06.03</span>
                    </div>
                    <span className="text-[11px] font-bold text-ink-subtle">© Docky</span>
                </div>
                <p className="text-[11px] font-medium leading-relaxed text-ink-muted">
                    전자상거래 등에서의 소비자보호에 관한 법률 및 개인정보 보호법에 따라 Docky 운영자 정보와 개인정보 처리 기준을 고지합니다.
                </p>
                <dl className="grid grid-cols-1 gap-x-6 gap-y-1.5 text-[11px] leading-relaxed sm:grid-cols-2 lg:grid-cols-3">
                    {businessInfo.map(([label, value]) => (
                        <div key={label} className="flex min-w-0 items-baseline gap-2">
                            <dt className="shrink-0 font-bold text-ink-subtle">{label}</dt>
                            <dd className="min-w-0 break-words font-semibold text-ink-muted">{value}</dd>
                        </div>
                    ))}
                </dl>
                <p className="text-[11px] font-semibold leading-relaxed text-amber-700 dark:text-amber-300">
                    사업자등록번호, 통신판매업신고번호, 전화번호는 등록 완료 후 갱신하며, 유료 상품 또는 결제 기능 제공 시 거래조건·청약철회·환불·분쟁처리·구매안전서비스 적용 여부를 별도 고지합니다.
                </p>
            </div>

            <details className="mt-3.5 rounded-xl border border-line/70 bg-control/70 px-3.5 py-2.5">
                <summary className="cursor-pointer text-xs font-bold text-ink sm:text-[13px]">개인정보처리방침 상세 내용 보기</summary>
                <p className="mt-3 text-[11px] font-medium leading-relaxed">
                    Docky는 개인정보 보호법 등 관계 법령에 따라 이용자의 개인정보를 필요한 범위에서만 처리하며, 처리 목적이 달성된 정보는 지체 없이 파기합니다.
                </p>
                <div className="mt-3 grid gap-2.5 sm:grid-cols-2">
                    {privacyItems.map((item) => (
                        <section key={item.title} className="rounded-xl border border-line bg-surface p-3">
                            <h3 className="text-xs font-black text-ink">{item.title}</h3>
                            <p className="mt-1 text-[11px] leading-relaxed">{item.body}</p>
                        </section>
                    ))}
                </div>
                <div className="mt-2.5 rounded-xl border border-line bg-surface p-3 text-[11px] leading-relaxed">
                    개인정보 보호 관련 문의, 권리 행사, 불만 처리는 사이트 내 문의 기능 또는 관리자 연락 채널로 접수할 수 있습니다. 방침 변경 시 변경 내용과 시행일을 서비스 화면에 공지합니다.
                </div>
            </details>
        </footer>
    );
};

const HeaderStat = ({ label, value, trend, live = false }) => {
    return (
        <div className="inline-flex items-center gap-1.5 whitespace-nowrap sm:gap-2">
            {live ? <span className="h-2 w-2 shrink-0 rounded-full bg-emerald-500" aria-hidden="true" /> : null}
            <span className="text-[11px] font-semibold text-ink-subtle sm:text-xs">{label}</span>
            <span className="text-xs font-black tabular-nums text-ink sm:text-sm" data-home-stat-value="true">{value}</span>
            {trend ? (
                <span
                    className={`inline-flex items-center gap-0.5 rounded-full px-1.5 py-0.5 text-[10px] font-extrabold tabular-nums ${
                        trend.isGrowth
                            ? "bg-emerald-500/10 text-emerald-700 dark:text-emerald-300"
                            : "bg-rose-500/10 text-rose-700 dark:text-rose-300"
                    }`}
                >
                    {trend.isGrowth ? <TrendingUp className="h-3 w-3" /> : <TrendingDown className="h-3 w-3" />}
                    {trend.label}
                </span>
            ) : null}
        </div>
    );
};

const QuickMenuLink = ({ to, icon: Icon, tag = "서비스", title, description, color, prefetch }) => {
    const linkRef = useRef(null);
    const colors = {
        blue: {
            shell: "border-line/75 bg-surface hover:border-blue-500/35",
            glow: "from-blue-500/[0.08] via-transparent to-transparent",
            icon: "bg-blue-500/12 text-blue-600 ring-1 ring-blue-500/20 dark:text-blue-300",
            tag: "text-blue-600 dark:text-blue-300",
            arrow: "group-hover:bg-blue-600 group-hover:text-white",
        },
        red: {
            shell: "border-line/75 bg-surface hover:border-rose-500/35",
            glow: "from-rose-500/[0.08] via-transparent to-transparent",
            icon: "bg-rose-500/12 text-rose-600 ring-1 ring-rose-500/20 dark:text-rose-300",
            tag: "text-rose-600 dark:text-rose-300",
            arrow: "group-hover:bg-rose-600 group-hover:text-white",
        },
        sky: {
            shell: "border-line/75 bg-surface hover:border-sky-500/35",
            glow: "from-sky-500/[0.08] via-transparent to-transparent",
            icon: "bg-sky-500/12 text-sky-600 ring-1 ring-sky-500/20 dark:text-sky-300",
            tag: "text-sky-600 dark:text-sky-300",
            arrow: "group-hover:bg-sky-600 group-hover:text-white",
        },
        amber: {
            shell: "border-line/75 bg-surface hover:border-amber-500/35",
            glow: "from-amber-500/[0.10] via-transparent to-transparent",
            icon: "bg-amber-500/15 text-amber-700 ring-1 ring-amber-500/25 dark:text-amber-300",
            tag: "text-amber-700 dark:text-amber-300",
            arrow: "group-hover:bg-amber-500 group-hover:text-slate-950",
        },
    };
    const tone = colors[color] || colors.blue;

    const handlePrefetch = () => {
        if (prefetch) prefetchHomeRoute(prefetch);
    };

    useEffect(() => {
        const node = linkRef.current;
        if (!node) return undefined;
        node.addEventListener("focus", handlePrefetch);
        return () => node.removeEventListener("focus", handlePrefetch);
    }, [handlePrefetch]);

    return (
        <Link
            ref={linkRef}
            to={to}
            className={`group relative flex min-h-[164px] flex-col justify-between overflow-hidden rounded-[1.45rem] border p-4 shadow-card transition-all duration-300 hover:-translate-y-1 hover:shadow-panel active:scale-[0.985] sm:min-h-[192px] sm:rounded-[1.65rem] sm:p-5 ${tone.shell}`}
            onPointerEnter={handlePrefetch}
            onFocus={handlePrefetch}
            onFocusCapture={handlePrefetch}
            onTouchStart={handlePrefetch}
            aria-label={`${title} 바로가기`}
        >
            <div className={`pointer-events-none absolute inset-0 bg-gradient-to-br opacity-75 transition-opacity duration-300 group-hover:opacity-100 ${tone.glow}`} aria-hidden="true" />
            <div className="relative flex items-start justify-between gap-2">
                <div className={`flex h-11 w-11 items-center justify-center rounded-2xl transition-transform duration-300 group-hover:scale-105 ${tone.icon}`}>
                    <Icon className="h-5 w-5" />
                </div>
                <span className={`inline-flex h-8 w-8 items-center justify-center rounded-full bg-control text-ink-muted transition-all duration-200 ${tone.arrow}`}>
                    <ArrowRight className="h-3.5 w-3.5 transition-transform group-hover:translate-x-0.5" />
                </span>
            </div>
            <div className="relative mt-4 min-w-0">
                <span className={`block text-[11px] font-bold tracking-wide ${tone.tag}`}>{tag}</span>
                <span className="mt-1 block text-base font-black tracking-tight text-ink sm:text-lg">{title}</span>
                <span className="mt-1.5 line-clamp-2 block text-xs font-medium leading-relaxed text-ink-muted sm:text-[13px]">{description}</span>
            </div>
        </Link>
    );
};

export default Home;
