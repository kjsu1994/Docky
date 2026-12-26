import { lazy, Suspense, useEffect, useState } from "react";
import { MessageCircle } from "lucide-react";
import { useAuth } from "../contexts/AuthContext";

const FloatingChat = lazy(() => import("./FloatingChat.jsx").then((module) => ({ default: module.FloatingChat })));

const isMobileViewport = () => {
    if (typeof window === "undefined" || !window.matchMedia) return false;
    return window.matchMedia("(max-width: 1023px)").matches;
};

export const FloatingChatEntry = () => {
    const { isAuthenticated } = useAuth();
    const [activated, setActivated] = useState(false);
    const [mobileViewport, setMobileViewport] = useState(isMobileViewport);

    useEffect(() => {
        if (typeof window === "undefined" || !window.matchMedia) return undefined;
        const query = window.matchMedia("(max-width: 1023px)");
        const syncViewport = () => setMobileViewport(query.matches);

        syncViewport();
        query.addEventListener?.("change", syncViewport);
        return () => query.removeEventListener?.("change", syncViewport);
    }, []);

    if (!isAuthenticated || mobileViewport) return null;

    if (activated) {
        return (
            <Suspense fallback={null}>
                <FloatingChat initialOpen />
            </Suspense>
        );
    }

    return (
        <button
            type="button"
            onClick={() => setActivated(true)}
            className="fixed bottom-6 right-6 z-[100] flex h-12 w-12 items-center justify-center rounded-2xl border border-line bg-surface text-ink shadow-panel transition-all duration-200 hover:-translate-y-0.5 hover:border-line-strong hover:bg-control active:scale-95"
            aria-label="채팅창 열기"
            data-floating-chat-launcher="true"
        >
            <MessageCircle className="h-5 w-5 text-primary-600 dark:text-primary-400" />
        </button>
    );
};

export default FloatingChatEntry;
