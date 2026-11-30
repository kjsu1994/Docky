import { lazy, Suspense, useCallback, useEffect, useId, useRef, useState } from "react";
import { Link, NavLink, useLocation } from "react-router-dom";
import {
    CalendarDays,
    LogOut,
    Menu,
    Settings,
} from "lucide-react";
import { useAuth } from "../contexts/AuthContext.jsx";
import { isAdminUser } from "../utils/authorization";
import { BrandLogo } from "../common/BrandLogo.jsx";
import UserAvatar from "../common/UserAvatar.jsx";
import { NotificationCenterEntry } from "./NotificationCenterEntry.jsx";

const HeaderMenuDialog = lazy(() =>
    import("./HeaderMenuDialog.jsx").then((module) => ({ default: module.HeaderMenuDialog }))
);

const DESKTOP_NAV_ITEMS = [
    { to: "/app/home", label: "홈" },
    { to: "/app", label: "게임", end: true },
    { to: "/app/boards/FREE_BOARD", label: "커뮤니티" },
    { to: "/app/facility", label: "주변 찾기" },
    { to: "/app/chat", label: "채팅" },
];

export const Header = () => {
    const { user, logout } = useAuth();
    const isAdmin = isAdminUser(user);
    const userLevel = user?.levelDto || user?.level_dto || user?.level || {};
    const [menuOpen, setMenuOpen] = useState(false);
    const menuButtonRef = useRef(null);
    const menuPanelId = useId();
    const menuTitleId = useId();
    const menuDescriptionId = useId();
    const location = useLocation();

    const closeMenu = useCallback(() => setMenuOpen(false), []);

    useEffect(() => {
        closeMenu();
    }, [closeMenu, location.pathname]);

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

                        <Link to="/app" className="group flex items-center gap-2.5" aria-label="홈 대시보드로 이동">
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
                        {DESKTOP_NAV_ITEMS.map((item) => (
                            <NavLink
                                key={item.to}
                                to={item.to}
                                end={item.end}
                                className={({ isActive }) =>
                                    `rounded-full px-4 py-1.5 text-[13px] font-bold transition-all ${
                                        isActive
                                            ? "bg-surface text-ink shadow-sm"
                                            : "text-ink-muted hover:text-ink"
                                    }`
                                }
                            >
                                {item.label}
                            </NavLink>
                        ))}
                    </nav>

                    <div className="flex items-center gap-1.5 sm:gap-2">
                        <NavLink
                            to="/app/mypage?tab=settings"
                            className="icon-button"
                            title="설정"
                            aria-label="설정으로 이동"
                        >
                            <Settings className="h-[18px] w-[18px]" />
                        </NavLink>
                        <NotificationCenterEntry />
                        <Link
                            to="/app/todos"
                            className="icon-button sm:hidden"
                            title="할 일"
                            aria-label="할 일로 이동"
                            data-smoke="header-todos-link"
                        >
                            <CalendarDays className="h-[18px] w-[18px]" />
                        </Link>
                        <div className="hidden items-center gap-1.5 sm:flex">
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
                                className="flex items-center gap-2 rounded-full border border-transparent px-2.5 py-1.5 text-[13px] font-bold text-ink-muted transition-all hover:border-line/80 hover:bg-control hover:text-ink"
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
                                className="inline-flex h-9 w-9 items-center justify-center rounded-full text-ink-subtle transition-all hover:bg-rose-500/10 hover:text-rose-500"
                                title="로그아웃"
                                aria-label="로그아웃"
                            >
                                <LogOut className="h-[18px] w-[18px]" />
                            </button>
                        </div>
                    </div>
                </div>
            </div>
        </header>
    );
};
