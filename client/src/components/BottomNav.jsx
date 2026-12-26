import { useEffect, useRef, useState } from "react";
import { NavLink, useLocation } from "react-router-dom";
import { Dices, Home, LayoutGrid, Menu, MessageCircle } from "lucide-react";
import { publishBottomNavVisibility } from "../hooks/useBottomNavVisibility.js";

const shouldRenderBottomNav = () => {
    if (typeof window === "undefined" || !window.matchMedia) return false;
    return window.matchMedia("(max-width: 1023px)").matches;
};

const NavItem = ({ to, icon: Icon, end = false, forceActive = false, hiddenFromA11y = false, children }) => {
    return (
        <NavLink
            to={to}
            end={end}
            tabIndex={hiddenFromA11y ? -1 : undefined}
            className={({ isActive }) => {
                const active = forceActive || isActive;
                return `relative flex h-full w-full flex-col items-center justify-center gap-1 rounded-2xl transition-all duration-200 focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-focus/25 ${
                    active
                        ? "text-primary-600 dark:text-primary-300"
                        : "text-ink-subtle hover:text-ink-muted"
                }`;
            }}
        >
            {({ isActive }) => {
                const active = forceActive || isActive;
                return (
                    <>
                        <span
                            className={`flex h-8 w-12 items-center justify-center rounded-full transition-all duration-200 ${
                                active ? "bg-primary-500/14 scale-105" : ""
                            }`}
                        >
                            <Icon className="h-5 w-5" />
                        </span>
                        <span className={`text-[11px] leading-none tracking-tight ${active ? "font-extrabold" : "font-semibold"}`}>
                            {children}
                        </span>
                    </>
                );
            }}
        </NavLink>
    );
};

export const BottomNav = () => {
    const location = useLocation();
    const [enabled, setEnabled] = useState(shouldRenderBottomNav);
    const [visible, setVisible] = useState(true);
    const lastScrollYRef = useRef(0);
    const frameRef = useRef(0);
    const isGamesPath =
        location.pathname === "/app" ||
        location.pathname === "/app/games" ||
        location.pathname.startsWith("/app/games/") ||
        location.pathname === "/app/poker";

    useEffect(() => {
        if (typeof window === "undefined") return undefined;
        const query = window.matchMedia("(max-width: 1023px)");
        const syncEnabled = () => {
            setEnabled(query.matches);
            if (!query.matches) setVisible(true);
        };

        syncEnabled();
        query.addEventListener?.("change", syncEnabled);
        return () => query.removeEventListener?.("change", syncEnabled);
    }, []);

    useEffect(() => {
        if (!enabled || typeof window === "undefined") return undefined;
        lastScrollYRef.current = window.scrollY || 0;

        const onScroll = () => {
            if (frameRef.current) return;

            frameRef.current = window.requestAnimationFrame(() => {
                frameRef.current = 0;
                const currentY = window.scrollY || 0;
                const lastY = lastScrollYRef.current;
                const delta = currentY - lastY;

                if (currentY <= 24) {
                    setVisible(true);
                } else if (Math.abs(delta) > 6) {
                    setVisible(delta < 0);
                }

                lastScrollYRef.current = currentY;
            });
        };

        window.addEventListener("scroll", onScroll, { passive: true });
        return () => {
            window.removeEventListener("scroll", onScroll);
            if (frameRef.current) {
                window.cancelAnimationFrame(frameRef.current);
                frameRef.current = 0;
            }
        };
    }, [enabled]);

    useEffect(() => {
        publishBottomNavVisibility({ enabled, visible: enabled ? visible : true });
    }, [enabled, visible]);

    useEffect(() => {
        return () => publishBottomNavVisibility({ enabled: false, visible: true });
    }, []);

    if (!enabled) return null;

    return (
        <nav
            aria-label="하단 주요 내비게이션"
            aria-hidden={!visible}
            data-bottom-nav="true"
            data-bottom-nav-visible={visible ? "true" : "false"}
            className={`fixed bottom-0 left-0 right-0 z-50 h-[4.5rem] border-t border-line bg-surface/95 px-2 pb-safe backdrop-blur-xl transition-transform duration-300 lg:hidden ${
                visible ? "translate-y-0" : "translate-y-full"
            }`}
        >
            <div className="mx-auto grid h-full max-w-lg grid-cols-5 items-center gap-1">
                <NavItem to="/app/home" icon={Home} hiddenFromA11y={!visible}>홈</NavItem>
                <NavItem to="/app" icon={Dices} end forceActive={isGamesPath} hiddenFromA11y={!visible}>게임</NavItem>
                <NavItem to="/app/boards/FREE_BOARD" icon={LayoutGrid} hiddenFromA11y={!visible}>게시판</NavItem>
                <NavItem to="/app/chat" icon={MessageCircle} hiddenFromA11y={!visible}>채팅</NavItem>
                <NavItem to="/app/all-menu" icon={Menu} hiddenFromA11y={!visible}>전체</NavItem>
            </div>
        </nav>
    );
};
