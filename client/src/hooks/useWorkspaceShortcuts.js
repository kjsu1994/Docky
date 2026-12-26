import { useEffect, useRef } from "react";
import { useNavigate } from "react-router-dom";

const isEditableTarget = (target) => {
    if (!(target instanceof HTMLElement)) return false;
    const tag = target.tagName;
    if (tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT") return true;
    return target.isContentEditable;
};

export const useWorkspaceShortcuts = ({ onToggleSidebar }) => {
    const navigate = useNavigate();
    const pendingKeyRef = useRef({ key: "", at: 0 });

    useEffect(() => {
        const onKeyDown = (event) => {
            if (event.metaKey || event.ctrlKey || event.altKey) return;
            if (isEditableTarget(event.target)) return;

            const key = String(event.key || "").toLowerCase();
            if (key === "[" && typeof onToggleSidebar === "function") {
                event.preventDefault();
                onToggleSidebar();
                return;
            }

            const now = Date.now();
            if (pendingKeyRef.current.key === "g" && now - pendingKeyRef.current.at < 800) {
                pendingKeyRef.current = { key: "", at: 0 };
                if (key === "h") {
                    event.preventDefault();
                    navigate("/app");
                } else if (key === "g") {
                    event.preventDefault();
                    navigate("/app/games");
                } else if (key === "b") {
                    event.preventDefault();
                    navigate("/app/boards/FREE_BOARD");
                } else if (key === "c") {
                    event.preventDefault();
                    navigate("/app/chat");
                } else if (key === "t") {
                    event.preventDefault();
                    navigate("/app/todos");
                }
                return;
            }

            if (key === "g") {
                pendingKeyRef.current = { key: "g", at: now };
            }
        };

        window.addEventListener("keydown", onKeyDown);
        return () => window.removeEventListener("keydown", onKeyDown);
    }, [navigate, onToggleSidebar]);
};
