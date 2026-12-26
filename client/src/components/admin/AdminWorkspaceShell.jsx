import { NavLink } from "react-router-dom";
import {
    Film,
    Inbox,
    ShieldAlert,
    SlidersHorizontal,
} from "lucide-react";
import { StatusBadge } from "../ui/PlatformPrimitives.jsx";

const ADMIN_NAV_ITEMS = [
    { to: "/app/admin", end: true, label: "운영 인박스", icon: Inbox },
    { to: "/app/admin/anomalies", end: false, label: "신뢰 · 안전 센터", icon: ShieldAlert },
    { to: "/app/admin/operations", end: false, label: "운영 관리", icon: SlidersHorizontal },
    { to: "/app/admin/streaming", end: false, label: "스트리밍 스튜디오", icon: Film },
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
        <div className="w-full space-y-5 pb-12">
            {/* Compact horizontal workspace tabs (global sidebar handles desktop rail without duplication) */}
            <div className="flex flex-col gap-4 rounded-2xl border border-line bg-surface p-5 shadow-card sm:p-6">
                <div className="flex flex-col gap-4 md:flex-row md:items-center md:justify-between">
                    <div className="min-w-0 space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                            <StatusBadge tone={isMaster ? "emerald" : "blue"} dot>
                                {isMaster ? "마스터 콘솔" : "관리자 콘솔"}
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

                <nav
                    aria-label="관리자 워크스페이스 전환"
                    className="flex items-center gap-1 overflow-x-auto border-t border-line/80 pt-3"
                >
                    {ADMIN_NAV_ITEMS.map((item) => {
                        const Icon = item.icon;
                        return (
                            <NavLink
                                key={item.to}
                                to={item.to}
                                end={item.end}
                                className={({ isActive }) =>
                                    `inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-xl px-3 py-1.5 text-xs font-semibold transition-all ${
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
            </div>

            {children}
        </div>
    );
};

export default AdminWorkspaceShell;
