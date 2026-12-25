import { lazy, Suspense, useEffect, useState } from "react";
import { Bell } from "lucide-react";

const NotificationCenter = lazy(() =>
    import("./NotificationCenter.jsx").then((module) => ({ default: module.NotificationCenter }))
);

const launcherClass =
    "relative inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-ink-muted transition hover:bg-surface hover:text-ink";

const PlaceholderButton = ({ onClick }) => (
    <button
        type="button"
        onClick={onClick}
        className={launcherClass}
        title="알림"
        aria-label="알림"
    >
        <Bell className="h-4 w-4" />
    </button>
);

export const NotificationCenterEntry = () => {
    const [active, setActive] = useState(false);
    const [initialOpen, setInitialOpen] = useState(false);

    useEffect(() => {
        if (typeof window === "undefined" || active) return undefined;

        if ("requestIdleCallback" in window) {
            const idleId = window.requestIdleCallback(() => setActive(true), { timeout: 2500 });
            return () => window.cancelIdleCallback?.(idleId);
        }

        const timerId = window.setTimeout(() => setActive(true), 1200);
        return () => window.clearTimeout(timerId);
    }, [active]);

    if (!active) {
        return <PlaceholderButton onClick={() => {
            setInitialOpen(true);
            setActive(true);
        }} />;
    }

    return (
        <Suspense fallback={<PlaceholderButton />}>
            <NotificationCenter initialOpen={initialOpen} />
        </Suspense>
    );
};

export default NotificationCenterEntry;
