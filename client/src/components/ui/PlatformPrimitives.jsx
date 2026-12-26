import { useEffect, useId, useRef } from "react";
import { createPortal } from "react-dom";
import { X } from "lucide-react";
import { trapFocus } from "../../utils/focusTrap.js";

const TONE_MAP = {
    neutral: {
        badge: "bg-control text-ink-muted border-line",
        icon: "bg-control text-ink-muted",
        dot: "bg-ink-subtle",
    },
    blue: {
        badge: "bg-blue-500/10 text-blue-600 dark:text-blue-300 border-blue-500/20",
        icon: "bg-blue-500/12 text-blue-600 dark:text-blue-300",
        dot: "bg-blue-500",
    },
    emerald: {
        badge: "bg-emerald-500/10 text-emerald-700 dark:text-emerald-300 border-emerald-500/20",
        icon: "bg-emerald-500/12 text-emerald-600 dark:text-emerald-300",
        dot: "bg-emerald-500",
    },
    amber: {
        badge: "bg-amber-500/12 text-amber-700 dark:text-amber-300 border-amber-500/25",
        icon: "bg-amber-500/14 text-amber-700 dark:text-amber-300",
        dot: "bg-amber-500",
    },
    rose: {
        badge: "bg-rose-500/10 text-rose-700 dark:text-rose-300 border-rose-500/20",
        icon: "bg-rose-500/12 text-rose-600 dark:text-rose-300",
        dot: "bg-rose-500",
    },
    violet: {
        badge: "bg-violet-500/10 text-violet-700 dark:text-violet-300 border-violet-500/20",
        icon: "bg-violet-500/12 text-violet-600 dark:text-violet-300",
        dot: "bg-violet-500",
    },
};

export const StatusBadge = ({ tone = "neutral", dot = false, children, className = "", title }) => {
    const style = TONE_MAP[tone] || TONE_MAP.neutral;
    return (
        <span
            title={title}
            className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-[11px] font-semibold tracking-tight ${style.badge} ${className}`}
        >
            {dot ? <span className={`h-1.5 w-1.5 shrink-0 rounded-full ${style.dot}`} aria-hidden="true" /> : null}
            {children}
        </span>
    );
};

export const PageHeader = ({ eyebrow, title, description, badge, actions, className = "" }) => (
    <header className={`flex flex-col gap-4 border-b border-line/70 pb-5 sm:flex-row sm:items-end sm:justify-between ${className}`}>
        <div className="min-w-0 space-y-1.5">
            {eyebrow ? (
                <div className="flex flex-wrap items-center gap-2">
                    <span className="editorial-kicker">{eyebrow}</span>
                    {badge}
                </div>
            ) : badge ? (
                <div className="mb-1 flex flex-wrap items-center gap-2">{badge}</div>
            ) : null}
            <h1 className="truncate text-[1.7rem] font-extrabold tracking-[-0.035em] text-ink sm:text-[2.1rem] sm:leading-[1.15]">
                {title}
            </h1>
            {description ? (
                <p className="max-w-2xl text-sm font-normal leading-relaxed text-ink-muted">{description}</p>
            ) : null}
        </div>
        {actions ? (
            <div className="flex shrink-0 flex-wrap items-center gap-2">{actions}</div>
        ) : null}
    </header>
);

export const KpiStatCard = ({ icon: Icon, label, value, hint, tone = "neutral", title, onClick }) => {
    const style = TONE_MAP[tone] || TONE_MAP.neutral;
    const Component = onClick ? "button" : "div";
    return (
        <Component
            type={onClick ? "button" : undefined}
            onClick={onClick}
            title={title || label}
            className={`group flex w-full flex-col justify-between rounded-3xl border border-line/90 bg-surface p-5 text-left shadow-card transition-all duration-200 ${
                onClick ? "cursor-pointer hover:-translate-y-0.5 hover:border-line-strong hover:shadow-panel" : ""
            }`}
        >
            <div className="flex items-center justify-between gap-2">
                <span className="truncate text-xs font-semibold tracking-tight text-ink-muted">{label}</span>
                {Icon ? (
                    <span className={`inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full ${style.icon}`}>
                        <Icon className="h-4 w-4" />
                    </span>
                ) : null}
            </div>
            <div className="mt-3.5 text-2xl font-extrabold tabular-nums tracking-[-0.03em] text-ink sm:text-[1.85rem]">
                {value}
            </div>
            {hint ? (
                <div className="mt-1 truncate text-[11px] font-medium text-ink-subtle">{hint}</div>
            ) : null}
        </Component>
    );
};

export const SegmentedTabs = ({ items, value, onChange, ariaLabel = "섹션 탭", className = "" }) => (
    <div
        role="tablist"
        aria-label={ariaLabel}
        className={`inline-flex max-w-full items-center gap-1 overflow-x-auto rounded-full border border-line/90 bg-control p-1 ${className}`}
    >
        {items.map((item) => {
            const active = item.value === value;
            const Icon = item.icon;
            return (
                <button
                    key={item.value}
                    type="button"
                    role="tab"
                    aria-selected={active}
                    onClick={() => onChange(item.value)}
                    className={`inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-full px-4 py-2 text-xs font-semibold transition-all sm:text-[13px] ${
                        active
                            ? "bg-ink text-ink-inverse shadow-sm"
                            : "text-ink-muted hover:text-ink"
                    }`}
                >
                    {Icon ? <Icon className="h-3.5 w-3.5 shrink-0" /> : null}
                    <span>{item.label}</span>
                    {item.count !== undefined && item.count !== null ? (
                        <span
                            className={`rounded-full px-1.5 py-0.5 text-[10px] font-bold tabular-nums ${
                                active
                                    ? "bg-white/20 text-ink-inverse dark:bg-black/20"
                                    : "bg-surface/90 text-ink-subtle"
                            }`}
                        >
                            {item.count}
                        </span>
                    ) : null}
                </button>
            );
        })}
    </div>
);

export const SlideOverDrawer = ({ open, onClose, title, subtitle, badge, footer, children, widthClass = "max-w-xl" }) => {
    const panelRef = useRef(null);
    const closeRef = useRef(null);
    const titleId = useId();

    useEffect(() => {
        if (!open) return undefined;
        const previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;
        const previousOverflow = document.body.style.overflow;
        document.body.style.overflow = "hidden";
        const timer = window.setTimeout(() => closeRef.current?.focus(), 0);
        const onKeyDown = (event) => {
            if (event.key === "Escape") {
                event.preventDefault();
                onClose();
                return;
            }
            trapFocus(event, panelRef.current);
        };
        window.addEventListener("keydown", onKeyDown);
        return () => {
            window.clearTimeout(timer);
            document.body.style.overflow = previousOverflow;
            window.removeEventListener("keydown", onKeyDown);
            if (previousFocus?.isConnected) previousFocus.focus();
        };
    }, [open, onClose]);

    if (!open || typeof document === "undefined") return null;

    return createPortal(
        <div
            className="fixed inset-0 z-[130] flex items-end justify-end bg-slate-950/50 backdrop-blur-[2px] sm:items-stretch"
            role="presentation"
            onMouseDown={(event) => {
                if (event.target === event.currentTarget) onClose();
            }}
        >
            <section
                ref={panelRef}
                role="dialog"
                aria-modal="true"
                aria-labelledby={titleId}
                className={`motion-panel-in flex max-h-[88dvh] w-full flex-col rounded-t-3xl border border-line bg-surface text-ink shadow-modal sm:max-h-none sm:h-full sm:rounded-none sm:border-y-0 sm:border-r-0 ${widthClass}`}
            >
                <div className="mx-auto mt-2.5 h-1 w-10 rounded-full bg-line-strong sm:hidden" aria-hidden="true" />
                <div className="flex items-start justify-between gap-4 border-b border-line px-5 py-4 sm:px-6 sm:py-5">
                    <div className="min-w-0">
                        {badge ? <div className="mb-1.5 flex flex-wrap items-center gap-1.5">{badge}</div> : null}
                        <h2 id={titleId} className="truncate text-lg font-bold tracking-tight text-ink">
                            {title}
                        </h2>
                        {subtitle ? (
                            <p className="mt-0.5 text-xs font-medium text-ink-muted">{subtitle}</p>
                        ) : null}
                    </div>
                    <button
                        ref={closeRef}
                        type="button"
                        onClick={onClose}
                        className="icon-button shrink-0"
                        aria-label="상세 패널 닫기"
                    >
                        <X className="h-4 w-4" />
                    </button>
                </div>
                <div className="min-h-0 flex-1 overflow-y-auto px-5 py-5 sm:px-6">{children}</div>
                {footer ? (
                    <div className="border-t border-line bg-surface px-5 py-3.5 pb-[max(1rem,env(safe-area-inset-bottom))] sm:px-6">
                        {footer}
                    </div>
                ) : null}
            </section>
        </div>,
        document.body,
    );
};

export const ActionFormModal = ({ open, onClose, title, description, footer, children, maxWidthClass = "max-w-lg" }) => {
    const dialogRef = useRef(null);
    const closeRef = useRef(null);
    const titleId = useId();
    const descId = useId();

    useEffect(() => {
        if (!open) return undefined;
        const previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;
        const previousOverflow = document.body.style.overflow;
        document.body.style.overflow = "hidden";
        const timer = window.setTimeout(() => closeRef.current?.focus(), 0);
        const onKeyDown = (event) => {
            if (event.key === "Escape") {
                event.preventDefault();
                onClose();
                return;
            }
            trapFocus(event, dialogRef.current);
        };
        window.addEventListener("keydown", onKeyDown);
        return () => {
            window.clearTimeout(timer);
            document.body.style.overflow = previousOverflow;
            window.removeEventListener("keydown", onKeyDown);
            if (previousFocus?.isConnected) previousFocus.focus();
        };
    }, [open, onClose]);

    if (!open || typeof document === "undefined") return null;

    return createPortal(
        <div
            className="fixed inset-0 z-[135] flex items-end justify-center bg-slate-950/50 p-0 backdrop-blur-[2px] sm:items-center sm:p-4"
            role="presentation"
            onMouseDown={(event) => {
                if (event.target === event.currentTarget) onClose();
            }}
        >
            <section
                ref={dialogRef}
                role="dialog"
                aria-modal="true"
                aria-labelledby={titleId}
                aria-describedby={description ? descId : undefined}
                className={`modal-panel motion-panel-in w-full rounded-b-none sm:rounded-modal ${maxWidthClass}`}
            >
                <div className="flex items-start justify-between gap-4 border-b border-line px-5 py-4 sm:px-6">
                    <div className="min-w-0">
                        <h3 id={titleId} className="text-base font-bold text-ink">{title}</h3>
                        {description ? (
                            <p id={descId} className="mt-1 text-xs font-medium text-ink-muted">{description}</p>
                        ) : null}
                    </div>
                    <button
                        ref={closeRef}
                        type="button"
                        onClick={onClose}
                        className="icon-button shrink-0"
                        aria-label="창 닫기"
                    >
                        <X className="h-4 w-4" />
                    </button>
                </div>
                <div className="max-h-[70dvh] overflow-y-auto px-5 py-5 sm:px-6">{children}</div>
                {footer ? (
                    <div className="flex flex-wrap items-center justify-end gap-2 border-t border-line px-5 py-3.5 pb-[max(1rem,env(safe-area-inset-bottom))] sm:px-6">
                        {footer}
                    </div>
                ) : null}
            </section>
        </div>,
        document.body,
    );
};

export const SkeletonBlock = ({ className = "h-24 w-full" }) => (
    <div className={`animate-pulse rounded-2xl border border-line/60 bg-control/80 ${className}`} aria-hidden="true" />
);

export const PlatformEmptyState = ({ icon: Icon, title, description, action, compact = false }) => (
    <div
        className={`flex flex-col items-center justify-center rounded-2xl border border-dashed border-line bg-control/45 text-center ${
            compact ? "px-4 py-8" : "px-6 py-14"
        }`}
    >
        {Icon ? (
            <div className="mb-3 flex h-11 w-11 items-center justify-center rounded-2xl bg-surface text-ink-subtle shadow-card ring-1 ring-line/80">
                <Icon className="h-5 w-5" />
            </div>
        ) : null}
        <p className="text-sm font-bold text-ink">{title}</p>
        {description ? (
            <p className="mt-1 max-w-sm text-xs font-medium leading-relaxed text-ink-muted">{description}</p>
        ) : null}
        {action ? <div className="mt-4">{action}</div> : null}
    </div>
);
