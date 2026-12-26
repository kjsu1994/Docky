import { lazy, Suspense, useCallback, useEffect, useId, useRef, useState } from "react";
import { Link, NavLink, useLocation, useNavigate } from "react-router-dom";
import {
    CalendarDays,
    LogOut,
    Menu,
    Moon,
    Search,
    Settings,
    ShieldCheck,
    Sun,
} from "lucide-react";
import { useAuth } from "../contexts/AuthContext.jsx";
import { useTheme } from "../contexts/ThemeContext.jsx";
import { isAdminUser } from "../utils/authorization";
import { BrandLogo } from "../common/BrandLogo.jsx";
import UserAvatar from "../common/UserAvatar.jsx";
import { NotificationCenterEntry } from "./NotificationCenterEntry.jsx";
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

const DESKTOP_NAV_ITEMS = [
    { to: "/app/home", label: "홈" },
    { to: "/app", label: "게임", end: true },
    { to: "/app/boards/FREE_BOARD", label: "커뮤니티" },
    { to: "/app/facility", label: "주변 찾기" },
    { to: "/app/chat", label: "채팅" },
];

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
        setPreference(resolvedTheme === "dark" ? "light" : "dark");
    };

    const isGamesPath =
        location.pathname === "/app" ||
        location.pathname === "/app/games" ||
        location.pathname.startsWith("/app/games/") ||
        location.pathname === "/app/poker";

    return (
        <header className="sticky top-0 z-50 border-b border-line/80 bg-surface/90 backdrop-blur-xl transition-colors duration-200">
            <div className="mx-auto max-w-7xl px-3 sm:px-5 lg:px-6">
                <div className="flex h-14 items-center justify-between gap-2 sm:gap-3">
                    {/* Left: Menu Drawer Trigger + Brand */}
                    <div className="relative flex shrink-0 items-center gap-2">
                        <button
                            ref={menuButtonRef}
                            type="button"
                            onClick={() => setMenuOpen((prev) => !prev)}
                            className={`hidden h-9 w-9 shrink-0 items-center justify-center rounded-xl border transition-all lg:inline-flex ${
                                menuOpen
                                    ? "border-primary-500/40 bg-primary-500/10 text-primary-600 dark:text-primary-300"
                                    : "border-transparent bg-transparent text-ink-muted hover:border-line hover:bg-control hover:text-ink"
                            }`}
                            title="전체 메뉴"
                            aria-label="전체 메뉴 펼치기"
                            aria-haspopup="dialog"
                            aria-controls={menuOpen ? menuPanelId : undefined}
                            aria-expanded={menuOpen}
                        >
                            <Menu className={`h-4 w-4 transition-transform duration-200 ${menuOpen ? "rotate-90" : ""}`} />
                        </button>

                        <Link
                            to="/app"
                            className="group flex shrink-0 items-center gap-2 whitespace-nowrap"
                            aria-label="보드게임 라운지로 이동"
                        >
                            <BrandLogo
                                className="transition-transform duration-200 group-hover:scale-[1.02]"
                                markClassName="h-8 max-w-[7rem] sm:h-9"
                            />
                        </Link>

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

                    {/* Center: Clean Toss/Linear Inline Navigation */}
                    <nav
                        className="hidden shrink-0 items-center gap-1 lg:flex"
                        aria-label="주요 메뉴"
                    >
                        {DESKTOP_NAV_ITEMS.map((item) => {
                            const isGamesNav = item.to === "/app";
                            return (
                                <NavLink
                                    key={item.to}
                                    to={item.to}
                                    end={item.end}
                                    className={({ isActive }) => {
                                        const active = isGamesNav ? isGamesPath : isActive;
                                        return `inline-flex shrink-0 items-center whitespace-nowrap rounded-xl px-3.5 py-1.5 text-[13px] font-semibold tracking-tight transition-all duration-150 ${
                                            active
                                                ? "bg-control text-ink font-bold"
                                                : "text-ink-muted hover:bg-control/60 hover:text-ink"
                                        }`;
                                    }}
                                >
                                    {item.label}
                                </NavLink>
                            );
                        })}
                        {isAdmin && (
                            <NavLink
                                to="/app/admin"
                                className={({ isActive }) => {
                                    const active = isActive || location.pathname.startsWith("/app/admin");
                                    return `inline-flex shrink-0 items-center gap-1 whitespace-nowrap rounded-xl px-3 py-1.5 text-[13px] font-semibold tracking-tight transition-all duration-150 ${
                                        active
                                            ? "bg-primary-500/12 text-primary-600 dark:text-primary-300 font-bold"
                                            : "text-ink-muted hover:bg-control/60 hover:text-ink"
                                    }`;
                                }}
                            >
                                <ShieldCheck className="h-3.5 w-3.5 shrink-0" />
                                관리자
                            </NavLink>
                        )}
                    </nav>

                    {/* Right: Compact Action Cluster + Account Pill */}
                    <div className="flex shrink-0 items-center gap-1.5">
                        {activeGame && !isOnActiveGameRoute && (
                            <button
                                type="button"
                                onClick={() => navigate(activeGame.to)}
                                className="hidden h-8 shrink-0 items-center gap-1.5 whitespace-nowrap rounded-xl border border-emerald-500/30 bg-emerald-500/10 px-2.5 text-xs font-bold text-emerald-700 transition hover:bg-emerald-500/15 dark:text-emerald-300 xl:inline-flex"
                                title={`${activeGame.label} 방으로 바로 복귀`}
                            >
                                <span className="h-1.5 w-1.5 shrink-0 rounded-full bg-emerald-500" />
                                <span className="max-w-[6.5rem] truncate">{activeGame.label}</span>
                            </button>
                        )}

                        <button
                            type="button"
                            onClick={() => setPaletteOpen(true)}
                            className="inline-flex h-8 shrink-0 items-center justify-center gap-1.5 whitespace-nowrap rounded-xl border border-line bg-control/75 px-2.5 text-xs font-semibold text-ink-muted transition-all hover:border-line-strong hover:bg-surface hover:text-ink xl:px-3"
                            title="빠른 이동 (Ctrl+K)"
                            aria-label="빠른 이동 열기"
                            data-smoke="header-command-palette-btn"
                        >
                            <Search className="h-3.5 w-3.5 shrink-0" />
                            <span className="hidden 2xl:inline">검색</span>
                            <kbd className="hidden whitespace-nowrap rounded border border-line bg-surface px-1 py-0.5 font-sans text-[10px] font-semibold text-ink-subtle xl:inline-flex">
                                ⌘K
                            </kbd>
                        </button>

                        <div className="flex shrink-0 items-center gap-0.5">
                            <button
                                type="button"
                                onClick={toggleQuickTheme}
                                className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-xl text-ink-subtle transition hover:bg-control hover:text-ink"
                                title={resolvedTheme === "dark" ? "라이트 모드로 전환" : "다크 모드로 전환"}
                                aria-label={resolvedTheme === "dark" ? "라이트 모드로 전환" : "다크 모드로 전환"}
                                data-smoke="header-theme-toggle"
                            >
                                {resolvedTheme === "dark" ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
                            </button>
                            <NavLink
                                to="/app/mypage?tab=settings"
                                className="hidden h-8 w-8 shrink-0 items-center justify-center rounded-xl text-ink-subtle transition hover:bg-control hover:text-ink 2xl:inline-flex"
                                title="설정"
                                aria-label="설정으로 이동"
                            >
                                <Settings className="h-4 w-4" />
                            </NavLink>
                            <NotificationCenterEntry />
                            <Link
                                to="/app/todos"
                                className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-xl text-ink-subtle transition hover:bg-control hover:text-ink"
                                title="할 일"
                                aria-label="할 일로 이동"
                                data-smoke="header-todos-link"
                            >
                                <CalendarDays className="h-4 w-4" />
                            </Link>
                        </div>

                        <NavLink
                            to="/app/mypage"
                            className="inline-flex h-8 shrink-0 items-center gap-2 whitespace-nowrap rounded-xl border border-line bg-surface p-0.5 text-xs font-semibold text-ink transition-all hover:border-line-strong hover:bg-control md:pl-1 md:pr-2.5"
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
                            <span className="hidden max-w-[6.5rem] truncate md:inline">
                                {user?.name || user?.email || "내 정보"}
                            </span>
                        </NavLink>

                        <button
                            type="button"
                            onClick={logout}
                            className="hidden h-8 w-8 shrink-0 items-center justify-center rounded-xl text-ink-subtle transition-all hover:bg-rose-500/10 hover:text-rose-500 sm:inline-flex"
                            title="로그아웃"
                            aria-label="로그아웃"
                        >
                            <LogOut className="h-4 w-4" />
                        </button>
                    </div>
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
