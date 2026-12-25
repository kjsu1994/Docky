import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { Timer, Users, Loader2, AlertCircle, LogOut } from "lucide-react";
import { consumePostAuthRedirect } from "../../utils/authRedirect.js";
import { logClientError } from "../../utils/clientDiagnostics.js";
import { notifySuccess } from "../../utils/toast.js";

const loadQueueAdapter = () => import("../../adapters/queueAdapter.js");

const WAITING_UI_DELAY_MS = 700;
const FALLBACK_POLL_INTERVAL_MS = 3000;
const MAX_POLL_INTERVAL_MS = 10000;
const POLL_JITTER_MS = 500;

const toNumber = (value, fallback = 0) => {
    const parsed = Number(value);
    return Number.isFinite(parsed) ? parsed : fallback;
};

const resolvePollIntervalMs = (data) => {
    const seconds = toNumber(data?.poll_interval_seconds ?? data?.pollIntervalSeconds);
    if (seconds <= 0) return FALLBACK_POLL_INTERVAL_MS;
    return Math.min(Math.max(seconds * 1000, FALLBACK_POLL_INTERVAL_MS), MAX_POLL_INTERVAL_MS);
};

export const Queue = () => {
    const [queueInfo, setQueueInfo] = useState({
        rank: 0,
        total_waiting: 0,
        expected_time: 0,
        status: "WAITING",
    });
    const [loading, setLoading] = useState(true);
    const [leaving, setLeaving] = useState(false);
    const [error, setError] = useState("");
    const [showWaitingUi, setShowWaitingUi] = useState(false);
    const navigate = useNavigate();
    const pollTimerRef = useRef(null);
    const waitingUiTimerRef = useRef(null);
    const mountedRef = useRef(false);
    const initialRankRef = useRef(0);

    const clearTimers = () => {
        if (pollTimerRef.current) {
            clearTimeout(pollTimerRef.current);
            pollTimerRef.current = null;
        }
        if (waitingUiTimerRef.current) {
            clearTimeout(waitingUiTimerRef.current);
            waitingUiTimerRef.current = null;
        }
    };

    const scheduleNextPoll = (data) => {
        if (!mountedRef.current) return;
        if (pollTimerRef.current) {
            clearTimeout(pollTimerRef.current);
        }
        const hidden = typeof document !== "undefined" && document.hidden;
        const interval = hidden ? MAX_POLL_INTERVAL_MS : resolvePollIntervalMs(data);
        const jitter = Math.floor(Math.random() * POLL_JITTER_MS);
        pollTimerRef.current = setTimeout(fetchQueueStatus, interval + jitter);
    };

    const startWaitingUiDelay = () => {
        if (!mountedRef.current) return;
        if (showWaitingUi || waitingUiTimerRef.current) return;
        waitingUiTimerRef.current = setTimeout(() => {
            setShowWaitingUi(true);
            waitingUiTimerRef.current = null;
        }, WAITING_UI_DELAY_MS);
    };

    const fetchQueueStatus = async () => {
        try {
            const { queueAdapter } = await loadQueueAdapter();
            const data = await queueAdapter.fetchStatus();
            if (data.rank > 0 && initialRankRef.current <= 0) {
                initialRankRef.current = Math.max(data.rank, data.total_waiting || data.rank);
            }
            setQueueInfo(data);
            setLoading(false);
            setError("");

            if (data.status === "ALLOWED") {
                clearTimers();
                notifySuccess("입장 가능합니다. 이동 중...");
                const redirectTarget = consumePostAuthRedirect();
                navigate(redirectTarget || "/app", { replace: true });
                return;
            }

            if (data.status === "BLOCKED") {
                clearTimers();
                setShowWaitingUi(true);
                setError("현재 접속 대기열 이용이 제한되었습니다. 잠시 후 다시 시도해 주세요.");
                return;
            }

            // WAITING일 때도 잠깐 지속되는 경우에만 대기 UI 노출
            startWaitingUiDelay();
            scheduleNextPoll(data);
        } catch (err) {
            logClientError("queue.status.fetch", err);
            setLoading(false);
            const { extractQueueErrorMessage, isQueueUnauthorizedError } = await loadQueueAdapter();
            setError(extractQueueErrorMessage(err, "대기열 정보를 가져오는데 실패했습니다."));
            if (isQueueUnauthorizedError(err)) {
                clearTimers();
                navigate("/login", { replace: true });
                return;
            }
            scheduleNextPoll({ poll_interval_seconds: 5 });
        }
    };

    useEffect(() => {
        mountedRef.current = true;
        fetchQueueStatus();
        return () => {
            mountedRef.current = false;
            clearTimers();
        };
    }, [navigate]);

    useEffect(() => {
        if (typeof document === "undefined") return undefined;
        const prevTitle = document.title;
        if (showWaitingUi && !error && queueInfo.rank > 0) {
            document.title = `대기 ${queueInfo.rank}번 · Docky`;
        }
        return () => {
            document.title = prevTitle;
        };
    }, [showWaitingUi, error, queueInfo.rank]);

    const handleLeaveQueue = async () => {
        if (leaving) return;
        setLeaving(true);
        clearTimers();
        try {
            const { queueAdapter } = await loadQueueAdapter();
            await queueAdapter.leave();
            notifySuccess("대기열에서 나왔습니다.");
        } catch (err) {
            logClientError("queue.leave", err);
        } finally {
            setLeaving(false);
            navigate("/login", { replace: true });
        }
    };

    const formatTime = (seconds) => {
        const safe = Number(seconds || 0);
        if (safe <= 0) return "잠시 후 입장";
        if (safe < 60) return `${safe}초`;
        const mins = Math.floor(safe / 60);
        const secs = safe % 60;
        return `${mins}분 ${secs}초`;
    };

    const progressDenominator = Math.max(initialRankRef.current, queueInfo.total_waiting || 0, queueInfo.rank || 0);
    const progress = progressDenominator > 0
        ? Math.min(98, Math.max(5, ((progressDenominator - Math.max(0, (queueInfo.rank || 1) - 1)) / progressDenominator) * 100))
        : 0;

    // 대기열이 아닌 경우는 최소한의 로딩 화면만 짧게 표시
    if (!showWaitingUi && !error) {
        return (
            <div className="min-h-screen bg-transparent flex items-center justify-center p-6 relative overflow-hidden">
                <div className="bg-vibe" />
                <div className="surface-panel motion-panel-in relative z-10 flex items-center gap-3 px-5 py-4 text-primary-600 font-bold">
                    <Loader2 className="h-5 w-5 animate-spin" />
                    <span>{loading ? "로그인 상태 확인 중..." : "입장 가능 여부 확인 중..."}</span>
                </div>
            </div>
        );
    }

    return (
        <div className="min-h-screen bg-transparent flex items-center justify-center p-4 relative overflow-hidden">
            <div className="bg-vibe" />
            <div className="w-full max-w-md relative z-10">
                <div className="text-center mb-8">
                    <div className="inline-flex h-16 w-16 items-center justify-center rounded-2xl bg-primary-600 text-white mb-4 shadow-lg animate-pulse">
                        <Timer className="h-8 w-8" />
                    </div>
                    <h1 className="text-3xl font-bold text-ink mb-2">접속 대기 중입니다</h1>
                    <p className="text-ink-muted">현재 접속량이 많습니다. 잠시만 기다려주세요.</p>
                </div>

                <div className="surface-panel p-8 space-y-8 border-t-4 border-primary-500">
                    {error ? (
                        <div className="bg-rose-500/10 p-4 rounded-xl border border-rose-500/25 flex items-start gap-3 text-rose-700 dark:text-rose-300">
                            <AlertCircle className="h-5 w-5 shrink-0 mt-0.5" />
                            <div className="text-sm">
                                <p className="font-bold">오류 발생</p>
                                <p>{error}</p>
                                <div className="mt-3 flex flex-wrap gap-3">
                                    <button type="button" onClick={fetchQueueStatus} className="font-bold underline">
                                        다시 시도
                                    </button>
                                    <button
                                        type="button"
                                        onClick={handleLeaveQueue}
                                        disabled={leaving}
                                        className="font-bold text-ink-muted underline"
                                    >
                                        로그인 화면으로
                                    </button>
                                </div>
                            </div>
                        </div>
                    ) : (
                        <>
                            <div className="grid grid-cols-2 gap-4">
                                <div className="surface-card p-4">
                                    <div className="flex items-center gap-2 text-ink-muted text-sm mb-1">
                                        <Users className="h-4 w-4" />
                                        <span>대기 순번</span>
                                    </div>
                                    <div className="text-2xl font-black text-primary-600">
                                        {loading ? "..." : `${queueInfo.rank.toLocaleString()}번`}
                                    </div>
                                </div>
                                <div className="surface-card p-4">
                                    <div className="flex items-center gap-2 text-ink-muted text-sm mb-1">
                                        <Timer className="h-4 w-4" />
                                        <span>예상 시간</span>
                                    </div>
                                    <div className="text-2xl font-black text-ink">
                                        {loading ? "..." : formatTime(queueInfo.expected_time)}
                                    </div>
                                </div>
                            </div>

                            <div className="space-y-3">
                                <div className="flex justify-between text-xs font-bold text-ink-muted uppercase tracking-wider">
                                    <span>진행률</span>
                                    <span>{loading ? "계산 중..." : `${Math.floor(progress)}%`}</span>
                                </div>
                                <div className="h-3 bg-control rounded-full overflow-hidden border border-line p-0.5">
                                    <div
                                        className="h-full bg-gradient-to-r from-primary-400 to-primary-600 rounded-full transition-all duration-1000 ease-out shadow-sm"
                                        style={{ width: `${progress}%` }}
                                    />
                                </div>
                                <p className="text-[10px] text-center text-ink-subtle">
                                    같은 브라우저에서는 새로고침해도 대기 정보가 유지됩니다.
                                </p>
                            </div>

                            <div className="flex items-center justify-center gap-2 text-primary-600 font-bold">
                                <Loader2 className="h-5 w-5 animate-spin" />
                                <span>서버 연결 대기 중...</span>
                            </div>
                        </>
                    )}
                </div>

                <div className="mt-6 flex flex-col items-center gap-3 text-center text-sm text-ink-muted">
                    <span className="flex items-center gap-1">
                        <Users className="h-4 w-4" />
                        총 대기 {queueInfo.total_waiting.toLocaleString()}명
                    </span>
                    <button
                        type="button"
                        onClick={handleLeaveQueue}
                        disabled={leaving}
                        className="inline-flex items-center gap-1.5 rounded-xl border border-line bg-surface/80 px-4 py-2 text-xs font-bold text-ink-muted transition hover:bg-control hover:text-ink"
                    >
                        <LogOut className="h-3.5 w-3.5" />
                        <span>{leaving ? "나가는 중..." : "대기 취소하고 로그인으로 돌아가기"}</span>
                    </button>
                </div>
            </div>
        </div>
    );
};

