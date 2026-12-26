import { lazy, Suspense, useCallback, useEffect, useId, useMemo, useRef, useState } from "react";
import { Link, NavLink, useLocation, useNavigate } from "react-router-dom";
import {
    CalendarDays,
    ChevronRight,
    LogOut,
    Menu,
    Moon,
    Search,
    Settings,
    Sun,
} from "lucide-react";
import { useAuth } from "../contexts/AuthContext.jsx";
import { useTheme } from "../contexts/ThemeContext.jsx";
import { isAdminUser } from "../utils/authorization";
import { BrandLogo } from "../common/BrandLogo.jsx";
import UserAvatar from "../common/UserAvatar.jsx";
import { NotificationCenterEntry } from "./NotificationCenterEntry.jsx";
import { QuickCreateMenu } from "./QuickCreateMenu.jsx";
import {
    GAME_RESUME_SYNC_EVENT,
    ROOM_RESUME_STORAGE_KEYS,
    isLocalResumeRoomExpired,
    resumeStatusStorageKey,
} from "../utils/gameResumeStorage.js";

const HeaderMenuDialog = lazy(() =>
    import("./HeaderMenuDialog.jsx").then((module) => ({ default: module.HeaderMenuDialog }))
);
const CommandPalette = lazy(() =>
    import("./CommandPalette.jsx").then((module) => ({ default: module.CommandPalette }))
);

const ACTIVE_GAME_ROUTES = {
    poker_last_room_id: { label: "포커", to: "/app/poker" },
    las_vegas_last_room_id: { label: "라스베가스", to: "/app/games/las-vegas" },
    no_thanks_last_room_id: { label: "노 땡스", to: "/app/games/no-thanks" },
    catan_last_room_id: { label: "카탄", to: "/app/games/catan" },
    blokus_last_room_id: { label: "블로커스", to: "/app/games/blokus" },
    mahe_last_room_id: { label: "마헤", to: "/app/games/mahe" },
    dalmuti_last_room_id: { label: "달무티", to: "/app/games/dalmuti" },
    six_nimmt_last_room_id: { label: "6 nimmt!", to: "/app/games/six-nimmt" },
    telestrations_last_room_id: { label: "텔레스트레이션", to: "/app/games/telestrations" },
    mafia_last_room_id: { label: "마피아", to: "/app/games/mafia" },
    splendor_last_room_id: { label: "스플렌더", to: "/app/games/splendor" },
    citadels_last_room_id: { label: "시티델", to: "/app/games/citadels" },
};

const readPrimaryActiveGame = () => {
    if (typeof window === "undefined" || !window.localStorage) return null;
    let fallback = null;
    for (const key of ROOM_RESUME_STORAGE_KEYS) {
        const meta = ACTIVE_GAME_ROUTES[key];
        if (!meta) continue;
        try {
            if (isLocalResumeRoomExpired(key)) continue;
            if (!window.localStorage.getItem(key)) continue;
            const statusKey = resumeStatusStorageKey(key);
            const status = statusKey ? String(window.localStorage.getItem(statusKey) || "").toUpperCase() : "";
            if (status === "PLAYING") return { ...meta, status };
            if (!fallback) fallback = { ...meta, status };
        } catch {
            // Ignore storage errors
        }
    }
    return fallback;
};

const resolveBreadcrumb = (pathname) => {
    if (pathname === "/app" || pathname === "/app/home") return [{ label: "홈 대시보드" }];
    if (pathname === "/app/games") return [{ label: "보드게임 라운지" }];
    if (pathname.startsWith("/app/games/") || pathname === "/app/poker") return [{ label: "보드게임 라운지", to: "/app/games" }, { label: "인게임" }];
    if (pathname.startsWith("/app/boards/QUESTION_ANSWER")) return [{ label: "커뮤니티", to: "/app/boards/FREE_BOARD" }, { label: "Q&A 게시판" }];
    if (pathname.startsWith("/app/boards")) return [{ label: "커뮤니티", to: "/app/boards/FREE_BOARD" }, { label: "자유게시판" }];
    if (pathname === "/app/chat") return [{ label: "소통" }, { label: "실시간 · AI 채팅" }];
    if (pathname === "/app/todos") return [{ label: "생산성" }, { label: "할 일 캘린더" }];
    if (pathname === "/app/facility") return [{ label: "생활 탐색" }, { label: "주변 찾기" }];
    if (pathname === "/app/optimizer") return [{ label: "생활 탐색" }, { label: "중간장소 추천" }];
    if (pathname === "/app/streaming") return [{ label: "미디어" }, { label: "스트리밍 허브" }];
    if (pathname === "/app/ranks") return [{ label: "인사이트" }, { label: "커뮤니티 랭킹" }];
    if (pathname === "/app/statistics") return [{ label: "인사이트" }, { label: "통계 대시보드" }];
    if (pathname === "/app/support") return [{ label: "계정" }, { label: "신고 · 문의" }];
    if (pathname.startsWith("/app/mypage")) return [{ label: "계정" }, { label: "마이페이지" }];
    if (pathname === "/app/all-menu") return [{ label: "전체 메뉴" }];
    if (pathname === "/app/admin") return [{ label: "관리자 콘솔" }, { label: "운영 인박스" }];
    if (pathname === "/app/admin/anomalies") return [{ label: "관리자 콘솔", to: "/app/admin" }, { label: "신뢰 · 안전 센터" }];
    if (pathname === "/app/admin/operations") return [{ label: "관리자 콘솔", to: "/app/admin" }, { label: "운영 관리" }];
    if (pathname === "/app/admin/streaming") return [{ label: "관리자 콘솔", to: "/app/admin" }, { label: "스트리밍 스튜디오" }];
    return [{ label: "Docky" }];
};

export const Header = () => {
    const { user, logout } = useAuth();
    const { resolvedTheme, setPreference } = useTheme();
    const isAdmin = isAdminUser(user);
    const userLevel = user?.levelDto || user?.level_dto || user?.level || {};
    const [menuOpen, setMenuOpen] = useState(false);
    const [paletteOpen, setPaletteOpen] = useState(false);
    const [activeGame, setActiveGame] = useState(() => readPrimaryActiveGame());
    const menuButtonRef = useRef(null);
    const menuPanelId = useId();
    const menuTitleId = useId();
    const menuDescriptionId = useId();
    const location = useLocation();
    const navigate = useNavigate();

    const breadcrumbs = useMemo(() => resolveBreadcrumb(location.pathname), [location.pathname]);

    const closeMenu = useCallback(() => setMenuOpen(false), []);
    const closePalette = useCallback(() => setPaletteOpen(false), []);

    useEffect(() => {
        closeMenu();
        closePalette();
        setActiveGame(readPrimaryActiveGame());
    }, [closeMenu, closePalette, location.pathname]);

    useEffect(() => {
        const refreshActiveGame = () => setActiveGame(readPrimaryActiveGame());
        window.addEventListener("storage", refreshActiveGame);
        window.addEventListener(GAME_RESUME_SYNC_EVENT, refreshActiveGame);
        return () => {
            window.removeEventListener("storage", refreshActiveGame);
            window.removeEventListener(GAME_RESUME_SYNC_EVENT, refreshActiveGame);
        };
    }, []);

    useEffect(() => {
        const onKeyDown = (event) => {
            if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k") {
                event.preventDefault();
                setMenuOpen(false);
                setPaletteOpen((prev) => !prev);
            }
        };
        window.addEventListener("keydown", onKeyDown);
        return () => window.removeEventListener("keydown", onKeyDown);
    }, []);

    const isOnActiveGameRoute = Boolean(activeGame && location.pathname === activeGame.to);
    const toggleQuickTheme = () => {
        const nextTheme = resolvedTheme === "dark" ? "light" : "dark";
        if (typeof document !== "undefined" && typeof document.startViewTransition === "function") {
            document.startViewTransition(() => setPreference(nextTheme));
        } else {
            setPreference(nextTheme);
        }
    };

    return (
        <header className="sticky top-0 z-40 border-b border-line/70 bg-surface/85 backdrop-blur-2xl transition-colors duration-200 lg:rounded-t-[28px]">
            <div className="flex h-14 items-center justify-between gap-2 px-3.5 sm:px-6 lg:px-8">
                {/* Left: Mobile Brand / Desktop Dynamic Breadcrumb */}
                <div className="relative flex min-w-0 items-center gap-2">
                    <Link
                        to="/app"
                        className="flex shrink-0 items-center gap-2 lg:hidden"
                        aria-label="Docky 홈으로 이동"
                    >
                        <BrandLogo markClassName="h-9 max-w-[7.25rem]" />
                    </Link>

                    <button
                        ref={menuButtonRef}
                        type="button"
                        onClick={() => setMenuOpen((prev) => !prev)}
                        className="hidden h-8 w-8 shrink-0 items-center justify-center rounded-full text-ink-subtle transition hover:bg-control hover:text-ink lg:inline-flex"
                        title="전체 메뉴 모달"
                        aria-label="전체 메뉴 펼치기"
                        aria-haspopup="dialog"
                        aria-controls={menuOpen ? menuPanelId : undefined}
                        aria-expanded={menuOpen}
                    >
                        <Menu className="h-4 w-4" />
                    </button>

                    <nav aria-label="현재 위치" className="hidden min-w-0 items-center gap-1 text-xs lg:flex">
                        <Link to="/app" className="font-medium text-ink-subtle transition hover:text-ink">
                            Docky
                        </Link>
                        {breadcrumbs.map((crumb, idx) => {
                            const isLast = idx === breadcrumbs.length - 1;
                            return (
                                <span key={`${crumb.label}-${idx}`} className="flex min-w-0 items-center gap-1">
                                    <ChevronRight className="h-3.5 w-3.5 shrink-0 text-ink-subtle/70" />
                                    {crumb.to && !isLast ? (
                                        <Link to={crumb.to} className="truncate font-medium text-ink-subtle transition hover:text-ink">
                                            {crumb.label}
                                        </Link>
                                    ) : (
                                        <span className="truncate font-bold text-ink">{crumb.label}</span>
                                    )}
                                </span>
                            );
                        })}
                    </nav>

                    <Suspense fallback={null}>
                        {menuOpen && (
                            <HeaderMenuDialog
                                panelId={menuPanelId}
                                titleId={menuTitleId}
                                descriptionId={menuDescriptionId}
                                isAdmin={isAdmin}
                                onClose={closeMenu}
                                launcherRef={menuButtonRef}
                            />
                        )}
                    </Suspense>
                </div>

                {/* Center: Spotlight Command Bar */}
                <div className="hidden max-w-md flex-1 justify-center md:flex">
                    <button
                        type="button"
                        onClick={() => setPaletteOpen(true)}
                        className="flex h-9 w-full max-w-sm items-center justify-between gap-2 rounded-full border border-line bg-control/80 px-4 text-xs font-medium text-ink-subtle transition hover:border-line-strong hover:bg-surface hover:text-ink"
                        title="빠른 검색 및 이동 (Ctrl+K)"
                        aria-label="빠른 이동 열기"
                        data-smoke="header-command-palette-btn"
                    >
                        <span className="flex items-center gap-2 truncate">
                            <Search className="h-3.5 w-3.5 shrink-0" />
                            <span className="truncate">메뉴, 게임, 빠른 작업 검색...</span>
                        </span>
                        <kbd className="shrink-0 rounded-full border border-line bg-surface px-2 py-0.5 font-sans text-[10px] font-semibold text-ink-subtle">
                            ⌘K
                        </kbd>
                    </button>
                </div>

                {/* Right: Utility Action Cluster */}
                <div className="flex shrink-0 items-center gap-1.5">
                    {activeGame && !isOnActiveGameRoute && (
                        <button
                            type="button"
                            onClick={() => navigate(activeGame.to)}
                            className="hidden h-8 shrink-0 items-center gap-1.5 whitespace-nowrap rounded-full border border-emerald-500/30 bg-emerald-500/10 px-3 text-xs font-bold text-emerald-700 transition hover:bg-emerald-500/15 dark:text-emerald-300 xl:inline-flex"
                            title={`${activeGame.label} 방으로 바로 복귀`}
                        >
                            <span className="h-1.5 w-1.5 shrink-0 rounded-full bg-emerald-500" />
                            <span className="max-w-[6rem] truncate">{activeGame.label}</span>
                        </button>
                    )}

                    <button
                        type="button"
                        onClick={() => setPaletteOpen(true)}
                        className="inline-flex h-8 w-8 items-center justify-center rounded-full border border-line bg-control/80 text-ink-muted transition hover:bg-control hover:text-ink md:hidden"
                        title="빠른 검색"
                        aria-label="빠른 이동 열기"
                    >
                        <Search className="h-4 w-4" />
                    </button>

                    <QuickCreateMenu />

                    <div className="flex items-center gap-0.5">
                        <button
                            type="button"
                            onClick={toggleQuickTheme}
                            className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-ink-subtle transition hover:bg-control hover:text-ink"
                            title={resolvedTheme === "dark" ? "라이트 모드로 전환" : "다크 모드로 전환"}
                            aria-label={resolvedTheme === "dark" ? "라이트 모드로 전환" : "다크 모드로 전환"}
                            data-smoke="header-theme-toggle"
                        >
                            {resolvedTheme === "dark" ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
                        </button>
                        <NavLink
                            to="/app/mypage?tab=settings"
                            className="hidden h-8 w-8 shrink-0 items-center justify-center rounded-full text-ink-subtle transition hover:bg-control hover:text-ink sm:inline-flex"
                            title="설정"
                            aria-label="설정으로 이동"
                        >
                            <Settings className="h-4 w-4" />
                        </NavLink>
                        <NotificationCenterEntry />
                        <Link
                            to="/app/todos"
                            className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-ink-subtle transition hover:bg-control hover:text-ink"
                            title="할 일"
                            aria-label="할 일로 이동"
                            data-smoke="header-todos-link"
                        >
                            <CalendarDays className="h-4 w-4" />
                        </Link>
                    </div>

                    <NavLink
                        to="/app/mypage"
                        className="inline-flex h-8 shrink-0 items-center gap-1.5 rounded-full border border-line bg-surface p-0.5 text-xs font-semibold text-ink transition hover:border-line-strong hover:bg-control lg:hidden"
                        aria-label="마이페이지로 이동"
                    >
                        <UserAvatar
                            name={user?.name || user?.email}
                            profileUrl={user?.profileUrl || user?.profile_url}
                            level={userLevel.level}
                            rewardTier={userLevel.rewardTier || userLevel.reward_tier}
                            frameCode={userLevel.frameCode || userLevel.frame_code}
                            size="sm"
                        />
                    </NavLink>

                    <button
                        type="button"
                        onClick={logout}
                        className="hidden h-8 w-8 shrink-0 items-center justify-center rounded-lg text-ink-subtle transition hover:bg-rose-500/10 hover:text-rose-500 sm:inline-flex lg:hidden"
                        title="로그아웃"
                        aria-label="로그아웃"
                    >
                        <LogOut className="h-4 w-4" />
                    </button>
                </div>
            </div>

            <Suspense fallback={null}>
                {paletteOpen && (
                    <CommandPalette
                        open={paletteOpen}
                        onClose={closePalette}
                        isAdmin={isAdmin}
                    />
                )}
            </Suspense>
        </header>
    );
};

export default Header;
