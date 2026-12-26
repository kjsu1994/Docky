import { useCallback, useEffect, useState } from "react";
import { Mail, RefreshCw, ShieldCheck } from "lucide-react";
import { authAdapter, extractAuthErrorMessage } from "../adapters/authAdapter.js";
import { useAuth } from "../contexts/AuthContext.jsx";
import { isAdminUser } from "../utils/authorization.js";
import { notifyError, notifySuccess } from "../utils/toast.js";
import { LoadingSpinner } from "./LoadingSpinner.jsx";

// 관리자 워크스페이스 간 이동 시 매번 MFA 상태를 재조회해 로딩 화면이 깜빡이는 버그 방지용 세션 캐시
let cachedAdminMfa = {
    userKey: "",
    status: null,
    expiresAt: 0,
};

const getUserKey = (user) => String(user?.email || user?.memberId || user?.id || "");

const readCachedMfaStatus = (userKey) => {
    if (!userKey || cachedAdminMfa.userKey !== userKey) return null;
    if (!cachedAdminMfa.status) return null;
    if (Date.now() >= cachedAdminMfa.expiresAt) return null;
    return cachedAdminMfa.status;
};

const writeCachedMfaStatus = (userKey, status) => {
    if (!userKey || !status) return;
    const ttlSeconds = Number(status.ttl_seconds ?? status.ttlSeconds ?? 0);
    // 비필수이거나 인증 완료된 상태는 최소 60초, TTL이 있으면 만료 15초 전까지 캐시
    const cacheMs = !status.required
        ? 5 * 60_000
        : status.verified
            ? Math.max(60_000, Math.min(15 * 60_000, Math.max(0, ttlSeconds - 15) * 1000 || 5 * 60_000))
            : 0;
    cachedAdminMfa = {
        userKey,
        status,
        expiresAt: cacheMs > 0 ? Date.now() + cacheMs : 0,
    };
};

export const AdminMfaGate = ({ children }) => {
    const { user } = useAuth();
    const admin = isAdminUser(user);
    const userKey = getUserKey(user);
    const initialCached = admin ? readCachedMfaStatus(userKey) : null;

    const [status, setStatus] = useState(initialCached);
    const [code, setCode] = useState("");
    const [loading, setLoading] = useState(() => admin && !initialCached);
    const [sending, setSending] = useState(false);
    const [confirming, setConfirming] = useState(false);
    const [cooldown, setCooldown] = useState(0);

    const fetchStatus = useCallback(async () => {
        if (!admin) {
            setLoading(false);
            return;
        }
        const cached = readCachedMfaStatus(userKey);
        if (cached) {
            setStatus(cached);
            setLoading(false);
            return;
        }
        setLoading(true);
        try {
            const nextStatus = await authAdapter.fetchAdminMfaStatus();
            writeCachedMfaStatus(userKey, nextStatus);
            setStatus(nextStatus);
        } catch (error) {
            notifyError(extractAuthErrorMessage(error, "관리자 인증 상태를 확인하지 못했습니다."));
            setStatus({ required: true, verified: false });
        } finally {
            setLoading(false);
        }
    }, [admin, userKey]);

    useEffect(() => {
        fetchStatus();
    }, [fetchStatus]);

    useEffect(() => {
        if (cooldown <= 0) return undefined;
        const timer = window.setInterval(() => {
            setCooldown((prev) => (prev <= 1 ? 0 : prev - 1));
        }, 1000);
        return () => window.clearInterval(timer);
    }, [cooldown]);

    const handleSend = async () => {
        if (sending || cooldown > 0) return;
        setSending(true);
        try {
            await authAdapter.sendAdminMfaCode();
            setCooldown(30);
            notifySuccess("인증 코드를 이메일로 전송했습니다.");
        } catch (error) {
            notifyError(extractAuthErrorMessage(error, "인증 코드를 전송하지 못했습니다."));
        } finally {
            setSending(false);
        }
    };

    const handleConfirm = async (event) => {
        event.preventDefault();
        if (confirming) return;
        const normalizedCode = code.trim();
        if (!/^\d{6}$/.test(normalizedCode)) {
            notifyError("6자리 인증 코드를 입력해 주세요.");
            return;
        }
        setConfirming(true);
        try {
            const response = await authAdapter.confirmAdminMfaCode(normalizedCode);
            const nextStatus = {
                required: true,
                verified: Boolean(response?.verified),
                ttl_seconds: response?.ttl_seconds || 0,
            };
            writeCachedMfaStatus(userKey, nextStatus);
            setStatus(nextStatus);
            setCode("");
            notifySuccess("관리자 추가 인증이 완료되었습니다.");
        } catch (error) {
            notifyError(extractAuthErrorMessage(error, "인증 코드 확인에 실패했습니다."));
        } finally {
            setConfirming(false);
        }
    };

    if (!admin) return children;
    if (loading) return <LoadingSpinner text="관리자 인증 상태 확인 중..." />;
    if (!status?.required || status?.verified) return children;

    return (
        <div className="mx-auto flex min-h-[62vh] w-full max-w-md items-center justify-center px-4 py-10">
            <section className="w-full rounded-2xl border border-line bg-surface p-6 shadow-panel sm:p-8">
                <div className="mb-6 flex items-start gap-3.5">
                    <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-primary-500/12 text-primary-600 dark:text-primary-300">
                        <ShieldCheck className="h-5 w-5" />
                    </div>
                    <div className="min-w-0">
                        <span className="text-[11px] font-semibold text-primary-600 dark:text-primary-400">보안 확인</span>
                        <h1 className="mt-0.5 text-lg font-bold tracking-tight text-ink">관리자 2차 인증</h1>
                        <p className="mt-1 text-xs font-medium leading-relaxed text-ink-muted">
                            관리자 콘솔에 접근하기 전 로그인된 이메일로 받은 6자리 코드를 입력해 주세요.
                        </p>
                    </div>
                </div>

                <form className="space-y-4" onSubmit={handleConfirm}>
                    <button
                        type="button"
                        onClick={handleSend}
                        disabled={sending || confirming || cooldown > 0}
                        className="btn-secondary min-h-11 w-full"
                    >
                        {sending ? <RefreshCw className="h-4 w-4 animate-spin" /> : <Mail className="h-4 w-4" />}
                        {sending ? "전송 중..." : cooldown > 0 ? `재전송 가능 (${cooldown}초)` : "이메일 인증 코드 받기"}
                    </button>

                    <label className="block space-y-1.5">
                        <span className="block text-xs font-semibold text-ink-muted">6자리 인증 코드</span>
                        <input
                            type="text"
                            inputMode="numeric"
                            autoComplete="one-time-code"
                            maxLength={6}
                            value={code}
                            onChange={(event) => setCode(event.target.value.replace(/\D/g, "").slice(0, 6))}
                            className="h-12 w-full rounded-xl border border-line bg-control px-4 text-center text-xl font-bold tabular-nums tracking-[0.35em] text-ink outline-none transition focus:border-focus focus:bg-surface focus:ring-4 focus:ring-focus/20"
                            placeholder="000000"
                        />
                    </label>

                    <button
                        type="submit"
                        disabled={confirming || code.length !== 6}
                        className="btn-primary min-h-11 w-full"
                    >
                        {confirming ? "확인 중..." : "인증 완료"}
                    </button>
                </form>
            </section>
        </div>
    );
};

export default AdminMfaGate;
