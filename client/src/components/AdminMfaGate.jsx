import { useCallback, useEffect, useState } from "react";
import { Mail, RefreshCw, ShieldCheck } from "lucide-react";
import { authAdapter, extractAuthErrorMessage } from "../adapters/authAdapter.js";
import { useAuth } from "../contexts/AuthContext.jsx";
import { isAdminUser } from "../utils/authorization.js";
import { notifyError, notifySuccess } from "../utils/toast.js";
import { LoadingSpinner } from "./LoadingSpinner.jsx";

export const AdminMfaGate = ({ children }) => {
    const { user } = useAuth();
    const [status, setStatus] = useState(null);
    const [code, setCode] = useState("");
    const [loading, setLoading] = useState(true);
    const [sending, setSending] = useState(false);
    const [confirming, setConfirming] = useState(false);

    const admin = isAdminUser(user);

    const fetchStatus = useCallback(async () => {
        if (!admin) {
            setLoading(false);
            return;
        }
        setLoading(true);
        try {
            setStatus(await authAdapter.fetchAdminMfaStatus());
        } catch (error) {
            notifyError(extractAuthErrorMessage(error, "관리자 인증 상태를 확인하지 못했습니다."));
            setStatus({ required: true, verified: false });
        } finally {
            setLoading(false);
        }
    }, [admin]);

    useEffect(() => {
        fetchStatus();
    }, [fetchStatus]);

    const handleSend = async () => {
        if (sending) return;
        setSending(true);
        try {
            await authAdapter.sendAdminMfaCode();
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
            setStatus({ required: true, verified: Boolean(response?.verified), ttl_seconds: response?.ttl_seconds || 0 });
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
        <div className="mx-auto flex min-h-[60vh] w-full max-w-xl items-center justify-center px-4 py-10">
            <section className="w-full rounded-2xl border border-line bg-surface p-6 shadow-sm">
                <div className="mb-5 flex items-start gap-3">
                    <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-ink text-ink-inverse">
                        <ShieldCheck className="h-5 w-5" />
                    </div>
                    <div className="min-w-0">
                        <h1 className="text-lg font-black text-ink">관리자 2차 인증</h1>
                        <p className="mt-1 text-sm font-semibold leading-6 text-ink-muted">
                            관리자 도구를 열기 전에 현재 로그인 세션의 이메일 추가 인증을 완료해 주세요.
                        </p>
                    </div>
                </div>

                <form className="space-y-4" onSubmit={handleConfirm}>
                    <button
                        type="button"
                        onClick={handleSend}
                        disabled={sending || confirming}
                        className="inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-xl border border-line bg-control px-4 py-3 text-sm font-black text-ink-muted transition hover:bg-control-hover disabled:opacity-60"
                    >
                        {sending ? <RefreshCw className="h-4 w-4 animate-spin" /> : <Mail className="h-4 w-4" />}
                        {sending ? "전송 중..." : "이메일 인증 코드 받기"}
                    </button>

                    <label className="block">
                        <span className="mb-2 block text-sm font-black text-ink-muted">6자리 인증 코드</span>
                        <input
                            type="text"
                            inputMode="numeric"
                            autoComplete="one-time-code"
                            maxLength={6}
                            value={code}
                            onChange={(event) => setCode(event.target.value.replace(/\D/g, "").slice(0, 6))}
                            className="h-12 w-full rounded-xl border border-line bg-control px-4 text-center text-lg font-black text-ink outline-none focus:border-focus focus:ring-4 focus:ring-focus/20"
                            placeholder="000000"
                        />
                    </label>

                    <button
                        type="submit"
                        disabled={confirming || code.length !== 6}
                        className="inline-flex min-h-11 w-full items-center justify-center rounded-xl bg-ink px-4 py-3 text-sm font-black text-ink-inverse transition hover:opacity-90 disabled:opacity-60"
                    >
                        {confirming ? "확인 중..." : "인증 완료"}
                    </button>
                </form>
            </section>
        </div>
    );
};

export default AdminMfaGate;
