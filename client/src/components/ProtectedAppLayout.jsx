import { useCallback, useState } from "react";
import { Header } from "./Header.jsx";
import { AppSidebar } from "./AppSidebar.jsx";
import { BottomNavEntry } from "./BottomNavEntry.jsx";
import { FloatingChatEntry } from "./FloatingChatEntry.jsx";
import { PageGuideButtonEntry } from "../common/PageGuideButtonEntry.jsx";
import { GameChromeProvider, useGameChrome } from "../contexts/GameChromeContext.jsx";
import { useWorkspaceShortcuts } from "../hooks/useWorkspaceShortcuts.js";

const SIDEBAR_COLLAPSED_KEY = "docky.sidebar.collapsed_v1";

const readSidebarCollapsed = () => {
    if (typeof window === "undefined" || !window.localStorage) return false;
    try {
        return window.localStorage.getItem(SIDEBAR_COLLAPSED_KEY) === "1";
    } catch {
        return false;
    }
};

const ProtectedAppShellInner = ({ children }) => {
    const { immersivePlay } = useGameChrome();
    const [sidebarCollapsed, setSidebarCollapsed] = useState(readSidebarCollapsed);

    const toggleSidebar = useCallback(() => {
        setSidebarCollapsed((prev) => {
            const next = !prev;
            try {
                window.localStorage?.setItem(SIDEBAR_COLLAPSED_KEY, next ? "1" : "0");
            } catch {
                // Ignore storage errors
            }
            return next;
        });
    }, []);

    useWorkspaceShortcuts({ onToggleSidebar: immersivePlay ? undefined : toggleSidebar });

    return (
        <div
            className="app-shell relative min-h-screen overflow-x-clip"
            data-immersive-game={immersivePlay ? "true" : "false"}
        >
            <a
                href="#app-main"
                className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-[100] focus:rounded-xl focus:bg-slate-900 focus:px-4 focus:py-3 focus:text-sm focus:font-black focus:text-white focus:outline-none focus:ring-4 focus:ring-sky-200"
            >
                본문으로 건너뛰기
            </a>
            <div className="bg-vibe" />

            <div className={immersivePlay ? "relative z-10 min-h-screen" : "relative z-10 flex min-h-screen"}>
                {!immersivePlay && (
                    <AppSidebar collapsed={sidebarCollapsed} onToggleCollapse={toggleSidebar} />
                )}

                <div
                    className={
                        immersivePlay
                            ? "flex min-w-0 flex-1 flex-col"
                            : "flex min-w-0 flex-1 flex-col lg:my-2.5 lg:mr-2.5 lg:overflow-x-clip lg:rounded-[28px] lg:border lg:border-line/80 lg:bg-surface lg:shadow-panel"
                    }
                >
                    {!immersivePlay && <Header />}
                    <main
                        id="app-main"
                        tabIndex={-1}
                        className={
                            immersivePlay
                                ? "mx-auto w-full max-w-[1440px] px-1.5 pt-1.5 pb-[calc(env(safe-area-inset-bottom)+1rem)] sm:px-3.5 sm:py-2.5 lg:px-5 focus:outline-none"
                                : "mx-auto w-full max-w-[1320px] flex-1 px-4 py-5 pb-28 sm:px-6 sm:py-8 lg:px-10 lg:pb-12 focus:outline-none"
                        }
                    >
                        {children}
                    </main>
                </div>
            </div>

            {!immersivePlay && <PageGuideButtonEntry />}
            {!immersivePlay && <FloatingChatEntry />}
            {!immersivePlay && <BottomNavEntry />}
        </div>
    );
};

export const ProtectedAppLayout = ({ children }) => (
    <GameChromeProvider>
        <ProtectedAppShellInner>{children}</ProtectedAppShellInner>
    </GameChromeProvider>
);

export default ProtectedAppLayout;
