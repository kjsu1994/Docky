import { Link, NavLink, useLocation } from "react-router-dom";
import {
    BarChart3,
    CalendarDays,
    Car,
    Dices,
    Film,
    HelpCircle,
    Home,
    Inbox,
    LifeBuoy,
    LogOut,
    MapPin,
    MessageCircle,
    MessageSquare,
    PanelLeftClose,
    PanelLeftOpen,
    Settings,
    ShieldAlert,
    SlidersHorizontal,
    Trophy,
    User,
} from "lucide-react";
import { useAuth } from "../contexts/AuthContext.jsx";
import { isAdminUser } from "../utils/authorization.js";
import { BrandLogo } from "../common/BrandLogo.jsx";
import UserAvatar from "../common/UserAvatar.jsx";

const NAV_GROUPS = [
    {
        id: "main",
        label: "워크스페이스",
        items: [
            { to: "/app", end: true, matchHome: true, label: "홈 대시보드", icon: Home, shortcut: "G H" },
            { to: "/app/games", matchGames: true, label: "보드게임 라운지", icon: Dices, badge: "12" },
        ],
    },
    {
        id: "social",
        label: "커뮤니티 · 소통",
        items: [
            { to: "/app/boards/FREE_BOARD", label: "자유게시판", icon: MessageSquare },
            { to: "/app/boards/QUESTION_ANSWER", label: "Q&A 게시판", icon: HelpCircle },
            { to: "/app/chat", label: "실시간 · AI 채팅", icon: MessageCircle },
        ],
    },
    {
        id: "lifestyle",
        label: "생산성 · 생활",
        items: [
            { to: "/app/todos", label: "할 일 캘린더", icon: CalendarDays },
            { to: "/app/facility", label: "주변 찾기", icon: Car },
            { to: "/app/optimizer", label: "중간장소 추천", icon: MapPin },
            { to: "/app/streaming", label: "스트리밍 허브", icon: Film },
        ],
    },
    {
        id: "insights",
        label: "인사이트",
        items: [
            { to: "/app/ranks", label: "커뮤니티 랭킹", icon: Trophy },
            { to: "/app/statistics", label: "통계 대시보드", icon: BarChart3 },
            { to: "/app/support", label: "신고 · 문의", icon: LifeBuoy },
        ],
    },
];

const ADMIN_GROUP = {
    id: "admin",
    label: "관리자 콘솔",
    items: [
        { to: "/app/admin", end: true, label: "운영 인박스", icon: Inbox },
        { to: "/app/admin/anomalies", label: "신뢰 · 안전 센터", icon: ShieldAlert },
        { to: "/app/admin/operations", label: "운영 관리", icon: SlidersHorizontal },
        { to: "/app/admin/streaming", label: "스트리밍 스튜디오", icon: Film },
    ],
};

export const AppSidebar = ({ collapsed = false, onToggleCollapse }) => {
    const { user, logout } = useAuth();
    const location = useLocation();
    const isAdmin = isAdminUser(user);
    const userLevel = user?.levelDto || user?.level_dto || user?.level || {};

    const isGamesPath =
        location.pathname === "/app/games" ||
        location.pathname.startsWith("/app/games/") ||
        location.pathname === "/app/poker";
    const isHomePath = location.pathname === "/app" || location.pathname === "/app/home";

    const groups = isAdmin ? [...NAV_GROUPS, ADMIN_GROUP] : NAV_GROUPS;

    return (
        <aside
            aria-label="주 워크스페이스 사이드바"
            data-sidebar-collapsed={collapsed ? "true" : "false"}
            className={`hidden shrink-0 bg-transparent lg:sticky lg:top-0 lg:flex lg:h-screen lg:flex-col transition-[width] duration-200 ease-out ${
                collapsed ? "w-[74px]" : "w-[244px]"
            }`}
        >
            {/* Brand + Collapse Toggle */}
            <div className={`flex h-16 shrink-0 items-center ${collapsed ? "justify-center px-2" : "justify-between px-4"}`}>
                {!collapsed && (
                    <Link to="/app" className="flex min-w-0 items-center gap-2" aria-label="Docky 홈으로 이동">
                        <BrandLogo markClassName="h-9 max-w-[7.25rem]" />
                    </Link>
                )}
                <button
                    type="button"
                    onClick={onToggleCollapse}
                    title={collapsed ? "사이드바 펼치기 ([)" : "사이드바 접기 ([)"}
                    aria-label={collapsed ? "사이드바 펼치기" : "사이드바 접기"}
                    className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-ink-subtle transition hover:bg-surface/80 hover:text-ink"
                >
                    {collapsed ? <PanelLeftOpen className="h-4 w-4" /> : <PanelLeftClose className="h-4 w-4" />}
                </button>
            </div>

            {/* Scrollable Workspace Navigation */}
            <nav className="min-h-0 flex-1 space-y-5 overflow-y-auto px-3 py-2">
                {groups.map((group) => (
                    <div key={group.id} className="space-y-1">
                        {!collapsed ? (
                            <div className="px-3 pb-1 text-[10px] font-bold uppercase tracking-[0.14em] text-ink-subtle">
                                {group.label}
                            </div>
                        ) : (
                            <div className="mx-auto my-2 h-px w-6 bg-line" aria-hidden="true" />
                        )}
                        {group.items.map((item) => {
                            const Icon = item.icon;
                            return (
                                <NavLink
                                    key={item.to}
                                    to={item.to}
                                    end={item.end}
                                    title={collapsed ? item.label : undefined}
                                    className={({ isActive }) => {
                                        const active = item.matchHome
                                            ? isHomePath
                                            : item.matchGames
                                                ? isGamesPath
                                                : isActive;
                                        return `group relative flex items-center rounded-full transition-all duration-150 ${
                                            collapsed ? "h-10 justify-center px-0" : "gap-2.5 px-3 py-2"
                                        } ${
                                            active
                                                ? "bg-ink text-ink-inverse font-semibold shadow-card"
                                                : "text-ink-muted font-medium hover:bg-surface/75 hover:text-ink"
                                        }`;
                                    }}
                                >
                                    {({ isActive }) => {
                                        const active = item.matchHome
                                            ? isHomePath
                                            : item.matchGames
                                                ? isGamesPath
                                                : isActive;
                                        return (
                                            <>
                                                <Icon
                                                    className={`h-[16px] w-[16px] shrink-0 ${
                                                        active
                                                            ? "text-ink-inverse"
                                                            : "text-ink-subtle group-hover:text-ink"
                                                    }`}
                                                />
                                                {!collapsed && (
                                                    <>
                                                        <span className="min-w-0 flex-1 truncate text-[13px]">{item.label}</span>
                                                        {item.badge ? (
                                                            <span
                                                                className={`rounded-full px-1.5 py-0.5 text-[10px] font-bold tabular-nums ${
                                                                    active
                                                                        ? "bg-white/20 text-ink-inverse dark:bg-black/20"
                                                                        : "bg-surface/90 text-ink-subtle"
                                                                }`}
                                                            >
                                                                {item.badge}
                                                            </span>
                                                        ) : null}
                                                    </>
                                                )}
                                            </>
                                        );
                                    }}
                                </NavLink>
                            );
                        })}
                    </div>
                ))}
            </nav>

            {/* Bottom Account Card */}
            <div className="shrink-0 p-3">
                {collapsed ? (
                    <div className="flex flex-col items-center gap-1.5">
                        <Link
                            to="/app/mypage"
                            title={user?.name || "마이페이지"}
                            className="flex h-10 w-10 items-center justify-center rounded-full transition hover:bg-surface/80"
                        >
                            <UserAvatar
                                name={user?.name || user?.email}
                                profileUrl={user?.profileUrl || user?.profile_url}
                                level={userLevel.level}
                                rewardTier={userLevel.rewardTier || userLevel.reward_tier}
                                frameCode={userLevel.frameCode || userLevel.frame_code}
                                size="sm"
                            />
                        </Link>
                        <button
                            type="button"
                            onClick={logout}
                            title="로그아웃"
                            aria-label="로그아웃"
                            className="inline-flex h-8 w-8 items-center justify-center rounded-full text-ink-subtle transition hover:bg-rose-500/10 hover:text-rose-500"
                        >
                            <LogOut className="h-4 w-4" />
                        </button>
                    </div>
                ) : (
                    <div className="flex items-center gap-2 rounded-2xl border border-line/80 bg-surface/85 p-2 shadow-card backdrop-blur-md">
                        <Link to="/app/mypage" className="flex min-w-0 flex-1 items-center gap-2.5 rounded-xl p-0.5 transition hover:opacity-90">
                            <UserAvatar
                                name={user?.name || user?.email}
                                profileUrl={user?.profileUrl || user?.profile_url}
                                level={userLevel.level}
                                rewardTier={userLevel.rewardTier || userLevel.reward_tier}
                                frameCode={userLevel.frameCode || userLevel.frame_code}
                                size="sm"
                            />
                            <div className="min-w-0">
                                <div className="truncate text-xs font-bold text-ink">{user?.name || "사용자"}</div>
                                <div className="truncate text-[10px] font-medium text-ink-subtle">
                                    Lv.{userLevel.level || 1} · {isAdmin ? "관리자" : "회원"}
                                </div>
                            </div>
                        </Link>
                        <Link
                            to="/app/mypage?tab=settings"
                            title="환경 설정"
                            className="inline-flex h-7 w-7 shrink-0 items-center justify-center rounded-full text-ink-subtle transition hover:bg-control hover:text-ink"
                        >
                            <Settings className="h-3.5 w-3.5" />
                        </Link>
                        <button
                            type="button"
                            onClick={logout}
                            title="로그아웃"
                            aria-label="로그아웃"
                            className="inline-flex h-7 w-7 shrink-0 items-center justify-center rounded-full text-ink-subtle transition hover:bg-rose-500/10 hover:text-rose-500"
                        >
                            <LogOut className="h-3.5 w-3.5" />
                        </button>
                    </div>
                )}
            </div>
        </aside>
    );
};

export default AppSidebar;
