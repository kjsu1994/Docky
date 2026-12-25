import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { Bell, CheckCheck, RefreshCw } from "lucide-react";
import { notificationAdapter, notificationErrorMessage } from "../adapters/notificationAdapter.js";
import { formatRelativeTime } from "../utils/helpers.js";
import { notifyError } from "../utils/toast.js";

const NOTIFICATION_PAGE_SIZE = 12;

const SEVERITY_LABELS = {
    INFO: "안내",
    WARN: "주의",
    WARNING: "주의",
    CRITICAL: "긴급",
    HIGH: "중요",
    ERROR: "오류",
};

const normalizeNotification = (item) => ({
    id: Number(item?.notificationId ?? item?.notification_id ?? item?.id),
    type: item?.notificationType ?? item?.notification_type ?? "SYSTEM",
    severity: String(item?.severity ?? "INFO").toUpperCase(),
    title: item?.title ?? "알림",
    message: item?.message ?? "",
    linkUrl: item?.linkUrl ?? item?.link_url ?? "",
    read: Boolean(item?.readYn ?? item?.read_yn),
    createdAt: item?.createdAt ?? item?.created_at ?? null,
});

const isInternalAppLink = (value) => typeof value === "string" && value.startsWith("/app");

export const NotificationCenter = ({ initialOpen = false }) => {
    const [open, setOpen] = useState(initialOpen);
    const [filterMode, setFilterMode] = useState("all");
    const [items, setItems] = useState([]);
    const [page, setPage] = useState(1);
    const [totalPages, setTotalPages] = useState(1);
    const [unreadCount, setUnreadCount] = useState(0);
    const [loading, setLoading] = useState(false);
    const [loadingMore, setLoadingMore] = useState(false);
    const [busyKey, setBusyKey] = useState("");
    const panelRef = useRef(null);
    const buttonRef = useRef(null);
    const navigate = useNavigate();
    const location = useLocation();

    const visibleCount = useMemo(() => (unreadCount > 99 ? "99+" : unreadCount), [unreadCount]);

    const fetchUnreadCount = useCallback(async () => {
        if (typeof document !== "undefined" && document.visibilityState === "hidden") return;
        try {
            setUnreadCount(await notificationAdapter.fetchUnreadCount());
        } catch {
            setUnreadCount(0);
        }
    }, []);

    const fetchNotifications = useCallback(async ({ nextPage = 1, append = false, mode = filterMode } = {}) => {
        if (append) {
            setLoadingMore(true);
        } else {
            setLoading(true);
        }
        try {
            const payload = await notificationAdapter.fetchNotifications({
                readYn: mode === "unread" ? false : undefined,
                page: nextPage,
                size: NOTIFICATION_PAGE_SIZE,
            });
            const normalized = (payload?.items || []).map(normalizeNotification);
            setItems((prev) => {
                if (!append) return normalized;
                const seen = new Set(prev.map((entry) => entry.id));
                return [...prev, ...normalized.filter((entry) => !seen.has(entry.id))];
            });
            setPage(Number(payload?.page ?? nextPage));
            setTotalPages(Math.max(1, Number(payload?.totalPages ?? payload?.total_pages ?? 1)));
            setUnreadCount(Number(payload?.unreadCount ?? payload?.unread_count ?? 0));
        } catch (error) {
            notifyError(notificationErrorMessage(error, "알림을 불러오지 못했습니다."));
            if (!append) setItems([]);
        } finally {
            setLoading(false);
            setLoadingMore(false);
        }
    }, [filterMode]);

    useEffect(() => {
        fetchUnreadCount();
        const intervalId = window.setInterval(fetchUnreadCount, 60000);
        const onFocus = () => fetchUnreadCount();
        window.addEventListener("focus", onFocus);
        return () => {
            window.clearInterval(intervalId);
            window.removeEventListener("focus", onFocus);
        };
    }, [fetchUnreadCount]);

    useEffect(() => {
        if (open) {
            fetchNotifications({ nextPage: 1, append: false, mode: filterMode });
        }
    }, [fetchNotifications, open, filterMode]);

    useEffect(() => {
        setOpen(false);
    }, [location.pathname]);

    useEffect(() => {
        if (!open) return undefined;
        const handlePointerDown = (event) => {
            if (
                panelRef.current?.contains(event.target) ||
                buttonRef.current?.contains(event.target)
            ) {
                return;
            }
            setOpen(false);
        };
        const handleKeyDown = (event) => {
            if (event.key === "Escape") {
                setOpen(false);
                buttonRef.current?.focus();
            }
        };
        window.addEventListener("pointerdown", handlePointerDown);
        window.addEventListener("keydown", handleKeyDown);
        return () => {
            window.removeEventListener("pointerdown", handlePointerDown);
            window.removeEventListener("keydown", handleKeyDown);
        };
    }, [open]);

    const toggleRead = async (item, nextRead) => {
        const notificationId = item?.id;
        if (!notificationId || busyKey) return;
        setBusyKey(`read:${notificationId}`);
        try {
            await notificationAdapter.markRead(notificationId, nextRead);
            setItems((prev) => {
                if (filterMode === "unread" && nextRead) {
                    return prev.filter((entry) => entry.id !== notificationId);
                }
                return prev.map((entry) => (entry.id === notificationId ? { ...entry, read: nextRead } : entry));
            });
            setUnreadCount((prev) => Math.max(0, prev + (nextRead ? -1 : 1)));
        } catch (error) {
            notifyError(notificationErrorMessage(error, "알림 상태를 변경하지 못했습니다."));
        } finally {
            setBusyKey("");
        }
    };

    const markAllRead = async () => {
        if (busyKey || unreadCount <= 0) return;
        setBusyKey("all");
        try {
            await notificationAdapter.markAllRead();
            setItems((prev) => (filterMode === "unread" ? [] : prev.map((item) => ({ ...item, read: true }))));
            setUnreadCount(0);
        } catch (error) {
            notifyError(notificationErrorMessage(error, "알림을 모두 읽음 처리하지 못했습니다."));
        } finally {
            setBusyKey("");
        }
    };

    const openLink = async (item) => {
        if (!item.read) {
            await toggleRead(item, true);
        }
        if (isInternalAppLink(item.linkUrl)) {
            navigate(item.linkUrl);
            setOpen(false);
        }
    };

    return (
        <div className="relative">
            <button
                ref={buttonRef}
                type="button"
                onClick={() => setOpen((prev) => !prev)}
                className="relative inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-ink-muted transition hover:bg-surface hover:text-ink"
                title="알림"
                aria-label="알림"
                aria-haspopup="dialog"
                aria-expanded={open}
            >
                <Bell className="h-4 w-4" />
                {unreadCount > 0 ? (
                    <span className="absolute -right-0.5 -top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-rose-500 px-1 text-[10px] font-black leading-none text-white shadow-sm">
                        {visibleCount}
                    </span>
                ) : null}
            </button>

            {open ? (
                <section
                    ref={panelRef}
                    className="surface-panel motion-panel-in absolute right-0 top-12 z-[70] w-[min(23rem,calc(100vw-2rem))] overflow-hidden"
                    role="dialog"
                    aria-label="알림 센터"
                >
                    <div className="border-b border-line p-4">
                        <div className="flex items-center justify-between gap-3">
                            <div>
                                <h2 className="text-sm font-black text-ink">알림</h2>
                                <p className="text-xs font-semibold text-ink-muted">{unreadCount}개 미확인</p>
                            </div>
                            <div className="flex gap-2">
                                <button
                                    type="button"
                                    onClick={() => fetchNotifications({ nextPage: 1, append: false })}
                                    disabled={loading || Boolean(busyKey)}
                                    className="icon-button h-9 w-9 disabled:opacity-60"
                                    title="새로고침"
                                    aria-label="새로고침"
                                >
                                    <RefreshCw className={`h-4 w-4 ${loading ? "animate-spin" : ""}`} />
                                </button>
                                <button
                                    type="button"
                                    onClick={markAllRead}
                                    disabled={unreadCount <= 0 || loading || Boolean(busyKey)}
                                    className="inline-flex h-9 w-9 items-center justify-center rounded-control bg-ink text-ink-inverse transition hover:bg-primary-700 disabled:opacity-60"
                                    title="모두 읽음"
                                    aria-label="모두 읽음"
                                >
                                    <CheckCheck className="h-4 w-4" />
                                </button>
                            </div>
                        </div>

                        <div className="mt-3 grid grid-cols-2 gap-1 rounded-xl border border-line bg-control p-1" role="tablist" aria-label="알림 필터">
                            {[
                                { id: "all", label: "전체" },
                                { id: "unread", label: `미확인 (${unreadCount})` },
                            ].map((tab) => (
                                <button
                                    key={tab.id}
                                    type="button"
                                    role="tab"
                                    aria-selected={filterMode === tab.id}
                                    onClick={() => setFilterMode(tab.id)}
                                    className={`rounded-lg py-1.5 text-xs font-black transition ${
                                        filterMode === tab.id
                                            ? "bg-surface text-ink shadow-sm"
                                            : "text-ink-muted hover:text-ink"
                                    }`}
                                >
                                    {tab.label}
                                </button>
                            ))}
                        </div>
                    </div>

                    <div className="max-h-[65vh] overflow-y-auto p-2">
                        {loading ? (
                            <div className="p-6 text-center text-sm font-bold text-ink-muted">알림을 불러오는 중입니다...</div>
                        ) : !items.length ? (
                            <div className="p-6 text-center text-sm font-bold text-ink-muted">
                                {filterMode === "unread" ? "미확인 알림이 없습니다." : "표시할 알림이 없습니다."}
                            </div>
                        ) : (
                            <div className="space-y-2">
                                {items.map((item) => (
                                    <article
                                        key={item.id || `${item.type}-${item.createdAt}`}
                                        className={`rounded-card border p-3 ${
                                            item.read
                                                ? "border-line bg-control"
                                                : "border-primary-500/30 bg-primary-500/10"
                                        }`}
                                    >
                                        <div className="flex items-start justify-between gap-3">
                                            <div className="min-w-0">
                                                <div className="flex flex-wrap items-center gap-2">
                                                    <span className="text-sm font-black text-ink">{item.title}</span>
                                                    <span className="rounded-full border border-line bg-surface px-2 py-0.5 text-[11px] font-black text-ink-muted">
                                                        {SEVERITY_LABELS[item.severity] || item.severity}
                                                    </span>
                                                </div>
                                                {item.message ? (
                                                    <p className="mt-1 break-words text-xs font-semibold leading-5 text-ink-muted">
                                                        {item.message}
                                                    </p>
                                                ) : null}
                                                <p className="mt-2 text-xs font-semibold text-ink-subtle">
                                                    {formatRelativeTime(item.createdAt) || "-"}
                                                </p>
                                            </div>
                                            <button
                                                type="button"
                                                onClick={() => toggleRead(item, !item.read)}
                                                disabled={Boolean(busyKey)}
                                                className="shrink-0 rounded-lg border border-line bg-surface px-2 py-1 text-xs font-black text-ink-muted hover:bg-control-hover disabled:opacity-60"
                                            >
                                                {item.read ? "안읽음" : "읽음"}
                                            </button>
                                        </div>
                                        {isInternalAppLink(item.linkUrl) ? (
                                            <button
                                                type="button"
                                                onClick={() => openLink(item)}
                                                className="mt-3 w-full rounded-lg border border-primary-500/25 bg-surface px-3 py-2 text-left text-xs font-black text-primary-700 transition hover:bg-primary-500/10 dark:text-primary-300"
                                            >
                                                관련 화면 열기
                                            </button>
                                        ) : null}
                                    </article>
                                ))}
                                {page < totalPages && (
                                    <button
                                        type="button"
                                        onClick={() => fetchNotifications({ nextPage: page + 1, append: true })}
                                        disabled={loadingMore}
                                        className="w-full rounded-xl border border-line bg-surface py-2.5 text-xs font-black text-ink-muted transition hover:bg-control hover:text-ink disabled:opacity-60"
                                    >
                                        {loadingMore ? "불러오는 중..." : `알림 더 보기 (${page}/${totalPages})`}
                                    </button>
                                )}
                            </div>
                        )}
                    </div>
                </section>
            ) : null}
        </div>
    );
};

export default NotificationCenter;
