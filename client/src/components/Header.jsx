import { lazy, Suspense, useCallback, useEffect, useId, useRef, useState } from "react";
import { Link, NavLink, useLocation, useNavigate } from "react-router-dom";
import {
    CalendarDays,
    LogOut,
    Menu,
    Moon,
    Play,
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
    good_etc_video_arena_last_room_id: { label: "LAN Arena", to: "/app/games/video/arena" },
    good_etc_video_fortress_last_room_id: { label: "Fortress", to: "/app/games/video/fortress" },
    good_etc_video_defense_last_room_id: { label: "Defense", to: "/app/games/video/defense" },
    good_etc_video_kart_last_room_id: { label: "Kart Dash", to: "/app/games/video/kart" },
    good_etc_video_bomb_last_room_id: { label: "Bomb Battle", to: "/app/games/video/bomb" },
    good_etc_video_snake_last_room_id: { label: "Snake Rush", to: "/app/games/video/snake" },
    good_etc_video_coin_last_room_id: { label: "Coin Collector", to: "/app/games/video/coin" },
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

    return (
        <header className="sticky top-0 z-50 border-b border-line/70 bg-surface/82 backdrop-blur-2xl transition-all duration-300">
            <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
                <div className="flex h-16 items-center justify-between gap-4 sm:h-[68px]">
                    <div className="relative flex items-center gap-2.5">
                        <button
                            ref={menuButtonRef}
                            type="button"
                            onClick={() => setMenuOpen((prev) => !prev)}
                            className={`hidden h-9 w-9 items-center justify-center rounded-xl border transition-all lg:inline-flex ${
                                menuOpen
                                    ? "border-primary-300 bg-primary-500/10 text-primary-600"
                                    : "border-line/80 bg-surface text-ink-muted hover:border-line-strong hover:bg-control hover:text-ink"
                            }`}
                            title="전체 메뉴 펼치기"
                            aria-label="전체 메뉴 펼치기"
                            aria-haspopup="dialog"
                            aria-controls={menuOpen ? menuPanelId : undefined}
                            aria-expanded={menuOpen}
                        >
                            <Menu className={`h-4 w-4 transition-transform duration-300 ${menuOpen ? "rotate-90 scale-105" : ""}`} />
                        </button>

                        <Link to="/app" className="group flex items-center gap-2.5" aria-label="게임 허브로 이동">
                            <BrandLogo
                                className="transition-transform duration-300 group-hover:scale-[1.03]"
                                markClassName="h-10 max-w-[8.5rem] sm:h-11"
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

                    {/* 데스크톱 에디토리얼 중앙 내비게이션 필 */}
                    <nav className="hidden items-center gap-1 rounded-full border border-line/75 bg-control/75 p-1 lg:flex" aria-label="주요 메뉴">
                        {DESKTOP_NAV_ITEMS.map((item) => {
                            const isGamesNav = item.to === "/app";
                            const isGamesPath =
                                location.pathname === "/app" ||
                                location.pathname === "/app/games" ||
                                location.pathname.startsWith("/app/games/") ||
                                location.pathname === "/app/poker";
                            return (
                                <NavLink
                                    key={item.to}
                                    to={item.to}
                                    end={item.end}
                                    className={({ isActive }) =>
                                        `rounded-full px-4 py-1.5 text-[13px] font-bold transition-all ${
                                            (isGamesNav ? isGamesPath : isActive)
                                                ? "bg-surface text-ink shadow-sm"
                                                : "text-ink-muted hover:text-ink"
                                        }`
                                    }
                                >
                                    {item.label}
                                </NavLink>
                            );
                        })}
                    </nav>

                    <div className="flex items-center gap-1.5 sm:gap-2">
                        {activeGame && !isOnActiveGameRoute && (
                            <button
                                type="button"
                                onClick={() => navigate(activeGame.to)}
                                className="hidden items-center gap-1.5 rounded-full border border-emerald-500/35 bg-emerald-500/12 px-3 py-1.5 text-xs font-black text-emerald-700 transition hover:bg-emerald-500/20 dark:text-emerald-300 xl:inline-flex"
                                title={`${activeGame.label} 방으로 바로 복귀`}
                            >
                                <Play className="h-3 w-3 fill-current" />
                                <span className="max-w-[7rem] truncate">{activeGame.label}</span>
                            </button>
                        )}
                        <button
                            type="button"
                            onClick={() => setPaletteOpen(true)}
                            className="inline-flex h-10 items-center justify-center gap-2 rounded-control border border-line bg-surface/80 px-2.5 text-xs font-bold text-ink-subtle shadow-card transition-all hover:border-primary-200 hover:bg-control hover:text-ink sm:px-3"
                            title="빠른 이동 (Ctrl+K)"
                            aria-label="빠른 이동 열기"
                            data-smoke="header-command-palette-btn"
                        >
                            <Search className="h-[17px] w-[17px]" />
                            <span className="hidden xl:inline">바로가기</span>
                            <kbd className="hidden rounded border border-line bg-control px-1.5 py-0.5 font-sans text-[10px] font-black text-ink-subtle xl:inline">
                                Ctrl K
                            </kbd>
                        </button>
                        <button
                            type="button"
                            onClick={toggleQuickTheme}
                            className="icon-button"
                            title={resolvedTheme === "dark" ? "라이트 모드로 전환" : "다크 모드로 전환"}
                            aria-label={resolvedTheme === "dark" ? "라이트 모드로 전환" : "다크 모드로 전환"}
                            data-smoke="header-theme-toggle"
                        >
                            {resolvedTheme === "dark" ? <Sun className="h-[18px] w-[18px]" /> : <Moon className="h-[18px] w-[18px]" />}
                        </button>
                        <NavLink
                            to="/app/mypage?tab=settings"
                            className="icon-button hidden sm:inline-flex"
                            title="설정"
                            aria-label="설정으로 이동"
                        >
                            <Settings className="h-[18px] w-[18px]" />
                        </NavLink>
                        <NotificationCenterEntry />
                        <Link
                            to="/app/todos"
                            className="icon-button"
                            title="할 일"
                            aria-label="할 일로 이동"
                            data-smoke="header-todos-link"
                        >
                            <CalendarDays className="h-[18px] w-[18px]" />
                        </Link>
                        <NavLink
                            to="/app/mypage"
                            className="flex items-center gap-2 rounded-full border border-transparent p-1 text-[13px] font-bold text-ink-muted transition-all hover:border-line/80 hover:bg-control hover:text-ink sm:px-2.5 sm:py-1.5"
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
                            <span className="hidden md:inline">{user?.name || user?.email || "내 정보"}</span>
                            {isAdmin && (
                                <span className="hidden rounded-full bg-primary-500/12 px-2 py-0.5 text-[10px] font-extrabold text-primary-600 dark:text-primary-300 md:inline-block">
                                    관리자
                                </span>
                            )}
                        </NavLink>
                        <button
                            type="button"
                            onClick={logout}
                            className="hidden h-9 w-9 items-center justify-center rounded-full text-ink-subtle transition-all hover:bg-rose-500/10 hover:text-rose-500 sm:inline-flex"
                            title="로그아웃"
                            aria-label="로그아웃"
                        >
                            <LogOut className="h-[18px] w-[18px]" />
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
