import { Link } from "react-router-dom";
import {
    BarChart,
    CalendarDays,
    Car,
    ChevronRight,
    Dices,
    Film,
    HelpCircle,
    Home,
    LifeBuoy,
    LogOut,
    MapPin,
    MessageSquare,
    Newspaper,
    Settings,
    ShieldAlert,
    ShieldCheck,
    Trophy,
    User,
} from "lucide-react";
import { useAuth } from "../../contexts/AuthContext.jsx";
import { isAdminUser } from "../../utils/authorization.js";
import UserAvatar from "../../common/UserAvatar.jsx";

const MenuSection = ({ title, items }) => (
    <section className="space-y-2.5">
        <h2 className="px-1 text-xs font-semibold text-ink-muted">{title}</h2>
        <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
            {items.map((item) => (
                <Link
                    key={item.to}
                    to={item.to}
                    className="surface-card group flex items-center justify-between px-4 py-3.5 transition-all hover:border-line-strong hover:shadow-panel active:scale-[0.99]"
                >
                    <div className="flex min-w-0 items-center gap-3.5">
                        <span className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-xl ${item.color || "bg-control text-ink-muted"}`}>
                            <item.icon className="h-5 w-5" />
                        </span>
                        <span className="truncate text-sm font-semibold text-ink">{item.title}</span>
                    </div>
                    <ChevronRight className="h-4 w-4 shrink-0 text-ink-subtle transition-transform group-hover:translate-x-0.5" />
                </Link>
            ))}
        </div>
    </section>
);

export const AllMenu = () => {
    const { user, logout } = useAuth();
    const isAdmin = isAdminUser(user);
    const userLevel = user?.levelDto || user?.level_dto || user?.level || {};

    const mainServices = [
        { title: "게임 허브", to: "/app", icon: Dices, color: "bg-amber-500/12 text-amber-700 dark:text-amber-300" },
        { title: "홈 대시보드", to: "/app/home", icon: Home, color: "bg-blue-500/12 text-blue-600 dark:text-blue-300" },
        { title: "할 일", to: "/app/todos", icon: CalendarDays, color: "bg-emerald-500/12 text-emerald-700 dark:text-emerald-300" },
        { title: "통계", to: "/app/statistics", icon: BarChart, color: "bg-indigo-500/12 text-indigo-600 dark:text-indigo-300" },
        { title: "스트리밍", to: "/app/streaming", icon: Film, color: "bg-fuchsia-500/12 text-fuchsia-700 dark:text-fuchsia-300" },
        { title: "사용자게시판", to: "/app/boards/FREE_BOARD", icon: MessageSquare, color: "bg-sky-500/12 text-sky-600 dark:text-sky-300" },
        { title: "Q&A", to: "/app/boards/QUESTION_ANSWER", icon: HelpCircle, color: "bg-emerald-500/12 text-emerald-600 dark:text-emerald-300" },
    ];

    const tools = [
        { title: "중간장소 찾기", to: "/app/optimizer", icon: MapPin, color: "bg-rose-500/12 text-rose-600 dark:text-rose-300" },
        { title: "주변 찾기", to: "/app/facility", icon: Car, color: "bg-cyan-500/12 text-cyan-700 dark:text-cyan-300" },
        { title: "순위", to: "/app/ranks", icon: Trophy, color: "bg-amber-500/12 text-amber-600 dark:text-amber-300" },
        { title: "뉴스", to: "/app/news", icon: Newspaper, color: "bg-control text-ink-muted" },
    ];

    const account = [
        { title: "마이페이지", to: "/app/mypage", icon: User, color: "bg-control text-ink-muted" },
        { title: "화면 · 테마 설정", to: "/app/mypage?tab=settings", icon: Settings, color: "bg-control text-ink-muted" },
        { title: "신고/문의 상태", to: "/app/support", icon: LifeBuoy, color: "bg-sky-500/12 text-sky-700 dark:text-sky-300" },
        { title: "프로필 수정", to: "/app/mypage/edit", icon: Settings, color: "bg-control text-ink-muted" },
    ];

    const admin = [
        { title: "운영 커맨드 센터", to: "/app/admin", icon: ShieldCheck, color: "bg-emerald-500/12 text-emerald-700 dark:text-emerald-300" },
        { title: "신뢰 · 안전 센터", to: "/app/admin/anomalies", icon: ShieldAlert, color: "bg-rose-500/12 text-rose-600 dark:text-rose-300" },
        { title: "운영 관리", to: "/app/admin/operations", icon: ShieldAlert, color: "bg-blue-500/12 text-blue-600 dark:text-blue-300" },
        { title: "스트리밍 스튜디오", to: "/app/admin/streaming", icon: Film, color: "bg-violet-500/12 text-violet-600 dark:text-violet-300" },
    ];

    return (
        <div className="mx-auto max-w-3xl space-y-6 pb-20">
            <div className="surface-panel flex items-center justify-between gap-4 p-5 sm:p-6">
                <Link to="/app/mypage" className="flex min-w-0 items-center gap-4">
                    <UserAvatar
                        name={user?.name || user?.email}
                        profileUrl={user?.profileUrl || user?.profile_url}
                        level={userLevel.level}
                        rewardTier={userLevel.rewardTier || userLevel.reward_tier}
                        frameCode={userLevel.frameCode || userLevel.frame_code}
                        size="xl"
                        className="rounded-2xl border border-line"
                        showLevelBadge
                    />
                    <div className="min-w-0">
                        <div className="truncate text-lg font-bold text-ink">{user?.name || "사용자"}</div>
                        <div className="truncate text-xs font-medium text-ink-muted">{user?.email}</div>
                    </div>
                </Link>
                <button
                    type="button"
                    onClick={logout}
                    aria-label="로그아웃"
                    className="inline-flex h-10 shrink-0 items-center gap-1.5 rounded-xl border border-rose-500/25 bg-rose-500/10 px-3.5 text-xs font-semibold text-rose-600 transition hover:bg-rose-500/15 dark:text-rose-300"
                >
                    <LogOut className="h-4 w-4" />
                    <span className="hidden sm:inline">로그아웃</span>
                </button>
            </div>

            <MenuSection title="핵심 서비스" items={mainServices} />
            <MenuSection title="편의 도구" items={tools} />
            <MenuSection title="계정 및 설정" items={account} />
            {isAdmin && <MenuSection title="관리자 콘솔" items={admin} />}
        </div>
    );
};

export default AllMenu;
