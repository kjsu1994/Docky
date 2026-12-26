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
                return `relative flex h-12 w-full flex-col items-center justify-center gap-0.5 rounded-full transition-all duration-200 focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-focus/25 ${
                    active
                        ? "bg-[#F6F3EE] text-[#181614] shadow-sm dark:bg-[#F6F3EE] dark:text-[#181614]"
                        : "text-ink-subtle hover:text-white dark:text-ink-subtle dark:hover:text-ink"
                }`;
            }}
        >
            {({ isActive }) => {
                const active = forceActive || isActive;
                return (
                    <>
                        <Icon className={`h-[18px] w-[18px] transition-transform duration-200 ${active ? "scale-105 text-[#181614]" : "text-white/70"}`} />
                        <span className={`text-[10px] leading-none tracking-tight ${active ? "font-extrabold text-[#181614]" : "font-medium text-white/65"}`}>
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
        location.pathname === "/app/games" ||
        location.pathname.startsWith("/app/games/") ||
        location.pathname === "/app/poker";
    const isHomePath = location.pathname === "/app" || location.pathname === "/app/home";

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
            className={`fixed bottom-3.5 left-3.5 right-3.5 z-50 mx-auto max-w-md rounded-full border border-line/20 bg-[#181614]/95 px-2 py-1.5 pb-[max(0.375rem,env(safe-area-inset-bottom))] shadow-modal backdrop-blur-2xl transition-transform duration-300 dark:border-line/80 dark:bg-[#1E1B18]/95 lg:hidden ${
                visible ? "translate-y-0" : "translate-y-28"
            }`}
        >
            <div className="grid grid-cols-5 items-center gap-1">
                <NavItem to="/app" icon={Home} end forceActive={isHomePath} hiddenFromA11y={!visible}>홈</NavItem>
                <NavItem to="/app/games" icon={Dices} forceActive={isGamesPath} hiddenFromA11y={!visible}>게임</NavItem>
                <NavItem to="/app/boards/FREE_BOARD" icon={LayoutGrid} hiddenFromA11y={!visible}>게시판</NavItem>
                <NavItem to="/app/chat" icon={MessageCircle} hiddenFromA11y={!visible}>채팅</NavItem>
                <NavItem to="/app/all-menu" icon={Menu} hiddenFromA11y={!visible}>전체</NavItem>
            </div>
        </nav>
    );
};
