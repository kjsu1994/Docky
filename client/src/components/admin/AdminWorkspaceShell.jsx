import { NavLink } from "react-router-dom";
import {
    Film,
    Inbox,
    ShieldAlert,
    ShieldCheck,
    SlidersHorizontal,
} from "lucide-react";
import { StatusBadge } from "../ui/PlatformPrimitives.jsx";

const ADMIN_NAV_ITEMS = [
    {
        to: "/app/admin",
        end: true,
        label: "운영 인박스",
        hint: "긴급 처리 큐 · 요약",
        icon: Inbox,
    },
    {
        to: "/app/admin/anomalies",
        end: false,
        label: "신뢰 · 안전 센터",
        hint: "사건 · 신고 · 제재 · 규칙 · 감사",
        icon: ShieldAlert,
    },
    {
        to: "/app/admin/operations",
        end: false,
        label: "운영 관리",
        hint: "회원 360 · 일괄 검토 · 배너",
        icon: SlidersHorizontal,
    },
    {
        to: "/app/admin/streaming",
        end: false,
        label: "스트리밍 스튜디오",
        hint: "업로드 · 인박스 · 변환 큐",
        icon: Film,
    },
];

export const AdminWorkspaceShell = ({
    title,
    description,
    isMaster = false,
    metaBadge,
    actions,
    children,
}) => {
    return (
        <div className="mx-auto w-full max-w-[1440px] pb-14">
            {/* Mobile / Tablet horizontal workspace nav */}
            <nav
                aria-label="관리자 워크스페이스 전환"
                className="mb-4 flex items-center gap-1.5 overflow-x-auto rounded-2xl border border-line bg-surface p-1.5 shadow-card lg:hidden"
            >
                {ADMIN_NAV_ITEMS.map((item) => {
                    const Icon = item.icon;
                    return (
                        <NavLink
                            key={item.to}
                            to={item.to}
                            end={item.end}
                            className={({ isActive }) =>
                                `inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-xl px-3 py-2 text-xs font-semibold transition-all ${
                                    isActive
                                        ? "bg-primary-500/12 text-primary-600 dark:text-primary-300 font-bold"
                                        : "text-ink-muted hover:bg-control hover:text-ink"
                                }`
                            }
                        >
                            <Icon className="h-3.5 w-3.5 shrink-0" />
                            <span>{item.label}</span>
                        </NavLink>
                    );
                })}
            </nav>

            <div className="grid grid-cols-1 gap-6 lg:grid-cols-[232px_minmax(0,1fr)] lg:items-start">
                {/* Desktop Linear-style sticky left sidebar */}
                <aside
                    aria-label="관리자 콘솔 내비게이션"
                    className="hidden lg:sticky lg:top-20 lg:flex lg:flex-col lg:gap-4"
                >
                    <div className="rounded-2xl border border-line bg-surface p-3 shadow-card">
                        <div className="flex items-center justify-between gap-2 px-2 pb-3 pt-1">
                            <div className="flex min-w-0 items-center gap-2">
                                <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg bg-primary-500/12 text-primary-600 dark:text-primary-300">
                                    <ShieldCheck className="h-4 w-4" />
                                </span>
                                <div className="min-w-0">
                                    <div className="truncate text-xs font-bold text-ink">Docky Admin</div>
                                    <div className="text-[10px] font-medium text-ink-subtle">
                                        {isMaster ? "마스터 콘솔" : "관리자 콘솔"}
                                    </div>
                                </div>
                            </div>
                            <StatusBadge tone={isMaster ? "emerald" : "blue"}>
                                {isMaster ? "마스터" : "관리자"}
                            </StatusBadge>
                        </div>

                        <nav className="space-y-1 border-t border-line/80 pt-2.5">
                            {ADMIN_NAV_ITEMS.map((item) => {
                                const Icon = item.icon;
                                return (
                                    <NavLink
                                        key={item.to}
                                        to={item.to}
                                        end={item.end}
                                        className={({ isActive }) =>
                                            `group flex items-start gap-2.5 rounded-xl px-2.5 py-2.5 transition-all ${
                                                isActive
                                                    ? "bg-control text-ink shadow-sm ring-1 ring-line/80"
                                                    : "text-ink-muted hover:bg-control/60 hover:text-ink"
                                            }`
                                        }
                                    >
                                        {({ isActive }) => (
                                            <>
                                                <Icon
                                                    className={`mt-0.5 h-4 w-4 shrink-0 ${
                                                        isActive
                                                            ? "text-primary-600 dark:text-primary-400"
                                                            : "text-ink-subtle group-hover:text-ink-muted"
                                                    }`}
                                                />
                                                <div className="min-w-0">
                                                    <div className={`truncate text-[13px] ${isActive ? "font-bold text-ink" : "font-semibold"}`}>
                                                        {item.label}
                                                    </div>
                                                    <div className="truncate text-[11px] font-normal text-ink-subtle">
                                                        {item.hint}
                                                    </div>
                                                </div>
                                            </>
                                        )}
                                    </NavLink>
                                );
                            })}
                        </nav>
                    </div>
                </aside>

                {/* Main workspace canvas */}
                <div className="min-w-0 space-y-5">
                    <header className="rounded-2xl border border-line bg-surface p-5 shadow-card sm:p-6">
                        <div className="flex flex-col gap-4 md:flex-row md:items-center md:justify-between">
                            <div className="min-w-0 space-y-1">
                                <div className="flex flex-wrap items-center gap-2">
                                    <StatusBadge tone={isMaster ? "emerald" : "blue"} dot>
                                        {isMaster ? "마스터" : "관리자"}
                                    </StatusBadge>
                                    {metaBadge}
                                </div>
                                <h1 className="truncate text-2xl font-bold tracking-[-0.025em] text-ink">
                                    {title}
                                </h1>
                                {description ? (
                                    <p className="text-sm font-normal text-ink-muted">{description}</p>
                                ) : null}
                            </div>
                            {actions ? (
                                <div className="flex shrink-0 flex-wrap items-center gap-2">{actions}</div>
                            ) : null}
                        </div>
                    </header>

                    {children}
                </div>
            </div>
        </div>
    );
};

export default AdminWorkspaceShell;
