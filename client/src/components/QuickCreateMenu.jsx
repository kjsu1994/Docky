import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { Bot, CalendarDays, HelpCircle, PenSquare, Plus } from "lucide-react";

const QUICK_CREATE_ITEMS = [
    {
        label: "새 게시글 작성",
        hint: "자유게시판에 이야기 남기기",
        to: "/app/boards/FREE_BOARD/new",
        icon: PenSquare,
        tone: "bg-blue-500/12 text-blue-600 dark:text-blue-300",
    },
    {
        label: "Q&A 질문 올리기",
        hint: "궁금한 점을 커뮤니티에 질문",
        to: "/app/boards/QUESTION_ANSWER/new",
        icon: HelpCircle,
        tone: "bg-emerald-500/12 text-emerald-600 dark:text-emerald-300",
    },
    {
        label: "할 일 추가하기",
        hint: "오늘 일정·투두 바로 기록",
        to: "/app/todos",
        icon: CalendarDays,
        tone: "bg-amber-500/12 text-amber-700 dark:text-amber-300",
    },
    {
        label: "AI · 실시간 채팅",
        hint: "AI 도우미 또는 채팅방 열기",
        to: "/app/chat",
        icon: Bot,
        tone: "bg-violet-500/12 text-violet-600 dark:text-violet-300",
    },
];

export const QuickCreateMenu = () => {
    const [open, setOpen] = useState(false);
    const containerRef = useRef(null);
    const navigate = useNavigate();

    useEffect(() => {
        if (!open) return undefined;
        const onPointerDown = (event) => {
            if (!containerRef.current?.contains(event.target)) setOpen(false);
        };
        const onKeyDown = (event) => {
            if (event.key === "Escape") setOpen(false);
        };
        window.addEventListener("mousedown", onPointerDown);
        window.addEventListener("keydown", onKeyDown);
        return () => {
            window.removeEventListener("mousedown", onPointerDown);
            window.removeEventListener("keydown", onKeyDown);
        };
    }, [open]);

    return (
        <div ref={containerRef} className="relative">
            <button
                type="button"
                onClick={() => setOpen((prev) => !prev)}
                aria-expanded={open}
                aria-haspopup="menu"
                aria-label="빠른 만들기"
                className="inline-flex h-8 items-center gap-1.5 rounded-full bg-ink px-3 text-xs font-semibold text-ink-inverse shadow-sm transition hover:opacity-90 sm:px-3.5"
            >
                <Plus className={`h-3.5 w-3.5 transition-transform duration-200 ${open ? "rotate-45" : ""}`} />
                <span className="hidden sm:inline">만들기</span>
            </button>

            {open && (
                <div
                    role="menu"
                    aria-label="빠른 작업 메뉴"
                    className="modal-panel motion-panel-in absolute right-0 top-10 z-[90] w-64 p-1.5"
                >
                    <div className="px-2.5 py-1.5 text-[11px] font-semibold text-ink-subtle">빠른 만들기</div>
                    <div className="space-y-0.5">
                        {QUICK_CREATE_ITEMS.map((item) => {
                            const Icon = item.icon;
                            return (
                                <button
                                    key={item.to}
                                    type="button"
                                    role="menuitem"
                                    onClick={() => {
                                        setOpen(false);
                                        navigate(item.to);
                                    }}
                                    className="flex w-full items-center gap-3 rounded-xl px-2.5 py-2 text-left transition hover:bg-control"
                                >
                                    <span className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-lg ${item.tone}`}>
                                        <Icon className="h-4 w-4" />
                                    </span>
                                    <span className="min-w-0">
                                        <span className="block truncate text-xs font-bold text-ink">{item.label}</span>
                                        <span className="block truncate text-[11px] text-ink-muted">{item.hint}</span>
                                    </span>
                                </button>
                            );
                        })}
                    </div>
                </div>
            )}
        </div>
    );
};

export default QuickCreateMenu;
