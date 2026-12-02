import { Header } from "./Header.jsx";
import { BottomNavEntry } from "./BottomNavEntry.jsx";
import { FloatingChatEntry } from "./FloatingChatEntry.jsx";
import { PageGuideButtonEntry } from "../common/PageGuideButtonEntry.jsx";
import { GameChromeProvider, useGameChrome } from "../contexts/GameChromeContext.jsx";

const ProtectedAppShellInner = ({ children }) => {
    const { immersivePlay } = useGameChrome();

    return (
        <div
            className="app-shell min-h-screen relative overflow-x-clip"
            data-immersive-game={immersivePlay ? "true" : "false"}
        >
            <a
                href="#app-main"
                className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-[100] focus:rounded-xl focus:bg-slate-900 focus:px-4 focus:py-3 focus:text-sm focus:font-black focus:text-white focus:outline-none focus:ring-4 focus:ring-sky-200"
            >
                본문으로 건너뛰기
            </a>
            <div className="bg-vibe" />

            {!immersivePlay && <Header />}
            <main
                id="app-main"
                tabIndex={-1}
                className={
                    immersivePlay
                        ? "mx-auto w-full max-w-[1440px] px-1.5 pt-1.5 pb-[calc(env(safe-area-inset-bottom)+1rem)] sm:px-3.5 sm:py-2.5 lg:px-5 relative z-10 focus:outline-none"
                        : "mx-auto max-w-7xl px-4 py-6 pb-28 sm:px-6 sm:py-8 lg:px-8 lg:pb-8 relative z-10 focus:outline-none"
                }
            >
                {children}
            </main>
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
