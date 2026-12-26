import { useEffect, useId, useRef, useState } from "react";
import { Link, useLocation } from "react-router-dom";
import { Mail, Lock, Eye, EyeOff, Sparkles } from "lucide-react";
import { useAuth } from "../../contexts/AuthContext.jsx";
import { BrandMark } from "../../common/BrandLogo.jsx";
import { BoardGameMiniVisual, ChatMiniVisual } from "../../components/ui/ProductCardVisuals.jsx";
import { extractNextRedirectFromSearch, savePostAuthRedirect } from "../../utils/authRedirect.js";
import { trapFocus } from "../../utils/focusTrap.js";
import { logClientError } from "../../utils/clientDiagnostics.js";
import { notifyError, notifyLoading, notifySuccess } from "../../utils/toast.js";

const loadAuthAdapter = () => import("../../adapters/authAdapter.js");

const SAVED_LOGIN_EMAIL_KEY = "ctfmon.savedLoginEmail";
const AUTO_LOGIN_KEY = "ctfmon.autoLogin";
const OAUTH_REMEMBER_KEY = "ctfmon.pendingOauthRemember";

const readLocalValue = (key) => {
    if (typeof window === "undefined") return "";
    try {
        return window.localStorage?.getItem(key) || "";
    } catch {
        return "";
    }
};

const writeLocalValue = (key, value) => {
    if (typeof window === "undefined") return;
    try {
        if (value) {
            window.localStorage?.setItem(key, value);
        } else {
            window.localStorage?.removeItem(key);
        }
    } catch {
        // Ignore storage failures in private or restricted browser modes.
    }
};

const writeBooleanPreference = (key, value) => {
    writeLocalValue(key, value ? "true" : "false");
};

const readAutoLoginPreference = () => readLocalValue(AUTO_LOGIN_KEY) === "true";

const persistLoginPreferences = ({ email, rememberEmail, autoLogin }) => {
    const normalizedEmail = String(email || "").trim();
    writeLocalValue(SAVED_LOGIN_EMAIL_KEY, rememberEmail && normalizedEmail ? normalizedEmail : "");
    writeBooleanPreference(AUTO_LOGIN_KEY, Boolean(autoLogin));
};

const writePendingOauthRemember = (remember) => {
    writeBooleanPreference(AUTO_LOGIN_KEY, Boolean(remember));
    if (typeof window === "undefined") return;
    try {
        window.sessionStorage?.setItem(OAUTH_REMEMBER_KEY, remember ? "true" : "false");
    } catch {
        // Ignore storage failures in private or restricted browser modes.
    }
};

const readPendingOauthRemember = () => {
    if (typeof window !== "undefined") {
        try {
            const pending = window.sessionStorage?.getItem(OAUTH_REMEMBER_KEY);
            if (pending === "true" || pending === "false") {
                return pending === "true";
            }
        } catch {
            // Fall back to the saved preference below.
        }
    }
    return readAutoLoginPreference();
};

const clearPendingOauthRemember = () => {
    if (typeof window === "undefined") return;
    try {
        window.sessionStorage?.removeItem(OAUTH_REMEMBER_KEY);
    } catch {
        // Ignore storage failures in private or restricted browser modes.
    }
};

const oauthAuthorizationUrl = (provider, remember) => (
    `/api/oauth2/authorization/${provider}?remember=${remember ? "true" : "false"}`
);

const readOauthRedirectParams = () => {
    const searchParams = new URLSearchParams(window.location.search);
    const rawHash = window.location.hash?.startsWith("#")
        ? window.location.hash.slice(1)
        : "";
    const hashParams = new URLSearchParams(rawHash.startsWith("?") ? rawHash.slice(1) : rawHash);
    const value = (camelKey, snakeKey) => (
        searchParams.get(camelKey) ||
        searchParams.get(snakeKey) ||
        hashParams.get(camelKey) ||
        hashParams.get(snakeKey)
    );

    return {
        accessToken: value("accessToken", "access_token"),
        refreshToken: value("refreshToken", "refresh_token"),
        error: searchParams.has("error") || hashParams.has("error"),
    };
};

export const Login = () => {
    const [oauthProcessing, setOauthProcessing] = useState(() => {
        const params = readOauthRedirectParams();
        return Boolean(
            params.accessToken ||
            params.error
        );
    });
    const [email, setEmail] = useState(() => readLocalValue(SAVED_LOGIN_EMAIL_KEY));
    const [password, setPassword] = useState("");
    const [showPassword, setShowPassword] = useState(false);
    const [rememberEmail, setRememberEmail] = useState(() => Boolean(readLocalValue(SAVED_LOGIN_EMAIL_KEY)));
    const [autoLogin, setAutoLogin] = useState(() => readAutoLoginPreference());
    const [loading, setLoading] = useState(false);
    const [googleLoading, setGoogleLoading] = useState(false);
    const [naverLoading, setNaverLoading] = useState(false);
    const [oauthErrorMessage, setOauthErrorMessage] = useState("");
    const [lockInfo, setLockInfo] = useState(null);
    const [releaseReason, setReleaseReason] = useState("");
    const [releaseLoading, setReleaseLoading] = useState(false);
    const { login, loginWithTokens } = useAuth();
    const location = useLocation();
    const oauthHandledRef = useRef(false);
    const releaseLoadingRef = useRef(false);
    const lockDialogRef = useRef(null);
    const lockCloseBtnRef = useRef(null);
    const lockDialogTitleId = useId();
    const lockDialogDescriptionId = useId();
    const lockReleaseReasonId = useId();

    const formatDateTime = (value) => {
        if (!value) return "종료일 없음";
        const date = new Date(value);
        if (Number.isNaN(date.getTime())) return String(value);
        return date.toLocaleString();
    };

    useEffect(() => {
        const nextTarget = extractNextRedirectFromSearch(location.search);
        if (nextTarget) {
            savePostAuthRedirect(nextTarget);
        }
    }, [location.search]);

    useEffect(() => {
        if (oauthHandledRef.current) return;

        const {
            accessToken,
            refreshToken,
            error: oauthError,
        } = readOauthRedirectParams();

        if (oauthError) {
            const message = "소셜 로그인에 실패했습니다. 다시 시도해주세요.";
            clearPendingOauthRemember();
            window.history.replaceState({}, document.title, window.location.pathname);
            setOauthErrorMessage(message);
            notifyError(message);
            oauthHandledRef.current = true;
            setOauthProcessing(false);
            return;
        }

        if (!accessToken) {
            setOauthProcessing(false);
            return;
        }
        oauthHandledRef.current = true;
        const remember = readPendingOauthRemember();
        clearPendingOauthRemember();
        window.history.replaceState({}, document.title, window.location.pathname);
        setOauthProcessing(true);

        const run = async () => {
            setGoogleLoading(true);
            setNaverLoading(true);
            try {
                await loginWithTokens({ accessToken, refreshToken, remember });
                notifySuccess("소셜 로그인 성공!");
            } catch (error) {
                const { extractAuthErrorMessage } = await loadAuthAdapter();
                notifyError(extractAuthErrorMessage(error, "소셜 로그인 처리에 실패했습니다."));
                oauthHandledRef.current = false;
                setOauthProcessing(false);
            } finally {
                setGoogleLoading(false);
                setNaverLoading(false);
            }
        };

        run();
    }, [loginWithTokens]);

    useEffect(() => {
        releaseLoadingRef.current = releaseLoading;
    }, [releaseLoading]);

    useEffect(() => {
        if (!lockInfo) return undefined;
        const previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;
        const previousOverflow = document.body.style.overflow;
        const closeLockDialog = () => {
            if (releaseLoadingRef.current) return;
            setLockInfo(null);
        };
        const onKeyDown = (event) => {
            if (event.key === "Escape") {
                closeLockDialog();
                return;
            }
            trapFocus(event, lockDialogRef.current);
        };

        document.body.style.overflow = "hidden";
        window.addEventListener("keydown", onKeyDown);
        window.setTimeout(() => lockCloseBtnRef.current?.focus(), 0);

        return () => {
            document.body.style.overflow = previousOverflow;
            window.removeEventListener("keydown", onKeyDown);
            if (previousFocus?.isConnected && typeof previousFocus.focus === "function") {
                previousFocus.focus();
            }
        };
    }, [lockInfo]);

    const handleGoogleLogin = () => {
        setGoogleLoading(true);
        setOauthErrorMessage("");
        persistLoginPreferences({ email, rememberEmail, autoLogin });
        writePendingOauthRemember(autoLogin);
        window.location.href = oauthAuthorizationUrl("google", autoLogin);
    };

    const handleNaverLogin = () => {
        setNaverLoading(true);
        setOauthErrorMessage("");
        persistLoginPreferences({ email, rememberEmail, autoLogin });
        writePendingOauthRemember(autoLogin);
        window.location.href = oauthAuthorizationUrl("naver", autoLogin);
    };

    const closeLockDialog = () => {
        if (releaseLoadingRef.current) return;
        setLockInfo(null);
    };

    if (oauthProcessing) {
        return (
            <div className="min-h-screen bg-transparent flex items-center justify-center p-6 relative overflow-hidden">
                <div className="bg-vibe" />
                <div className="surface-panel motion-panel-in p-8 w-full max-w-md text-center space-y-4 relative z-10">
                    <div className="inline-flex h-14 w-14 items-center justify-center rounded-2xl bg-primary-600/10 text-primary-600 mx-auto">
                        <Sparkles className="h-7 w-7 animate-pulse" />
                    </div>
                    <h1 className="text-xl font-black text-ink">소셜 로그인 처리중</h1>
                    <p className="text-sm text-ink-muted">잠시만 기다려주세요. 자동으로 이동합니다.</p>
                    <div className="flex items-center justify-center gap-2 text-primary-600 font-bold text-sm">
                        <div className="loading-spinner !w-4 !h-4 !border-2 border-primary-200 border-t-primary-600" />
                        인증 확인중...
                    </div>
                </div>
            </div>
        );
    }

    const handleSubmit = async (e) => {
        e.preventDefault();
        setLoading(true);
        setOauthErrorMessage("");
        const normalizedEmail = email.trim();
        try {
            await login(normalizedEmail, password, { remember: autoLogin });
            persistLoginPreferences({ email: normalizedEmail, rememberEmail, autoLogin });
        } catch (error) {
            const { extractAccountLockInfo } = await loadAuthAdapter();
            const nextLockInfo = extractAccountLockInfo(error, normalizedEmail);
            if (nextLockInfo) {
                setLockInfo(nextLockInfo);
            }
            logClientError("login.submit", error);
        } finally {
            setLoading(false);
        }
    };

    const handleReleaseRequest = async () => {
        if (!lockInfo?.email || releaseLoading) return;

        setReleaseLoading(true);
        const loadingToast = await notifyLoading("해제 요청을 제출하는 중입니다...");
        try {
            const { authAdapter } = await loadAuthAdapter();
            await authAdapter.requestSanctionRelease({ email: lockInfo.email, reason: releaseReason });
            loadingToast.success("해제 요청이 제출되었습니다.");
            setReleaseReason("");
        } catch (error) {
            const { extractAuthErrorMessage } = await loadAuthAdapter();
            const message = extractAuthErrorMessage(error, "해제 요청 제출에 실패했습니다.");
            loadingToast.error(message);
        } finally {
            setReleaseLoading(false);
        }
    };

    return (
        <div className="relative flex min-h-screen items-center justify-center overflow-hidden bg-transparent p-4 sm:p-6">
            <div className="bg-vibe" />
            <div className="relative z-10 grid w-full max-w-5xl overflow-hidden rounded-[32px] border border-line bg-surface shadow-modal lg:grid-cols-[1.08fr_0.92fr]">
                {/* Left Product Showcase (Warm Stone Editorial Panel) */}
                <aside className="relative flex flex-col justify-between overflow-hidden border-b border-line bg-[#F3EEE6] p-7 text-ink dark:bg-[#161411] sm:p-10 lg:border-b-0 lg:border-r lg:p-11">
                    <div className="space-y-4">
                        <div className="inline-flex items-center gap-2 rounded-full border border-line bg-surface px-3 py-1 text-xs font-semibold text-ink-muted shadow-xs">
                            <span className="h-2 w-2 rounded-full bg-emerald-500" />
                            <span>실시간 커뮤니티 · 보드게임</span>
                        </div>
                        <div className="space-y-2.5">
                            <h2 className="text-2xl font-extrabold leading-[1.22] tracking-[-0.03em] text-ink sm:text-[2rem]">
                                보드게임과 커뮤니티,
                                <br />
                                일상의 도구를 한곳에서
                            </h2>
                            <p className="hidden text-sm leading-relaxed text-ink-muted sm:block">
                                12종 멀티플레이 보드게임부터 자유게시판, 실시간 채팅, 주변 시설 찾기까지
                                하나의 계정으로 간편하게 이용해 보세요.
                            </p>
                        </div>
                    </div>

                    <div className="hidden grid-cols-2 gap-3.5 pt-8 lg:grid">
                        <div className="group rounded-2xl border border-line bg-surface p-2.5 shadow-card">
                            <BoardGameMiniVisual />
                            <div className="px-1.5 pt-2.5 pb-1">
                                <div className="text-xs font-bold text-ink">보드게임 12종</div>
                                <div className="mt-0.5 text-[11px] text-ink-muted">스플렌더 · 카탄 · 포커</div>
                            </div>
                        </div>
                        <div className="group rounded-2xl border border-line bg-surface p-2.5 shadow-card">
                            <ChatMiniVisual />
                            <div className="px-1.5 pt-2.5 pb-1">
                                <div className="text-xs font-bold text-ink">채팅 · AI 도우미</div>
                                <div className="mt-0.5 text-[11px] text-ink-muted">실시간 대화방과 빠른 검색</div>
                            </div>
                        </div>
                    </div>
                </aside>

                {/* Right Clean Porcelain Auth Studio */}
                <div className="flex flex-col justify-center p-6 sm:p-10 lg:p-11">
                    <div className="mb-7 text-center lg:text-left">
                        <BrandMark className="mx-auto mb-5 h-12 max-w-[11rem] lg:mx-0" />
                        <h1 className="text-2xl font-extrabold tracking-[-0.03em] text-ink">
                            다시 만나서 반가워요
                        </h1>
                        <p className="mt-1.5 text-sm text-ink-muted">
                            계정으로 로그인하고 바로 이용해 보세요.
                        </p>
                    </div>

                    <div className="motion-panel-in">
                    {oauthErrorMessage && (
                        <div
                            role="alert"
                            className="mb-5 rounded-xl border border-rose-500/25 bg-rose-500/10 px-4 py-3 text-sm font-semibold text-rose-700 dark:text-rose-300"
                        >
                            {oauthErrorMessage}
                        </div>
                    )}
                    <form onSubmit={handleSubmit} className="space-y-5">
                        <div className="space-y-1.5">
                            <label className="text-xs font-semibold text-ink-muted ml-0.5">
                                이메일
                            </label>
                            <div className="relative group">
                                <Mail className="absolute left-3.5 top-1/2 -translate-y-1/2 h-4 w-4 text-ink-subtle group-focus-within:text-primary-500 transition-colors" />
                                <input
                                    type="email"
                                    value={email}
                                    onChange={(e) => setEmail(e.target.value)}
                                    className="input-base pl-10 h-12 font-medium"
                                    placeholder="name@example.com"
                                    autoComplete="email"
                                    spellCheck={false}
                                    required
                                />
                            </div>
                        </div>

                        <div className="space-y-2">
                            <label className="text-[11px] font-black text-ink-subtle uppercase tracking-widest ml-1">
                                비밀번호
                            </label>
                            <div className="relative group">
                                <Lock className="absolute left-4 top-1/2 -translate-y-1/2 h-5 w-5 text-ink-subtle group-focus-within:text-primary-500 transition-colors" />
                                <input
                                    type={showPassword ? "text" : "password"}
                                    value={password}
                                    onChange={(e) => setPassword(e.target.value)}
                                    className="input-base pl-12 pr-12 h-14 font-bold"
                                    placeholder="••••••••"
                                    autoComplete="current-password"
                                    required
                                />
                                <button
                                    type="button"
                                    onClick={() => setShowPassword((prev) => !prev)}
                                    aria-label={showPassword ? "비밀번호 숨기기" : "비밀번호 표시"}
                                    className="absolute right-3 top-1/2 -translate-y-1/2 inline-flex h-9 w-9 items-center justify-center rounded-xl text-ink-subtle transition hover:bg-control hover:text-ink"
                                >
                                    {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                                </button>
                            </div>
                        </div>

                        <div className="flex flex-wrap items-center justify-between gap-3 pt-1 text-sm font-bold text-ink-muted">
                            <label className="inline-flex cursor-pointer items-center gap-2">
                                <input
                                    type="checkbox"
                                    checked={rememberEmail}
                                    onChange={(event) => setRememberEmail(event.target.checked)}
                                    className="h-4 w-4 rounded border-slate-300 text-primary-600 focus:ring-primary-500"
                                />
                                <span>아이디 저장</span>
                            </label>
                            <label className="inline-flex cursor-pointer items-center gap-2">
                                <input
                                    type="checkbox"
                                    checked={autoLogin}
                                    onChange={(event) => setAutoLogin(event.target.checked)}
                                    className="h-4 w-4 rounded border-slate-300 text-primary-600 focus:ring-primary-500"
                                />
                                <span>자동 로그인</span>
                            </label>
                        </div>

                        <div className="pt-2 space-y-4">
                            <button
                                type="submit"
                                disabled={loading}
                                aria-busy={loading}
                                className="btn-primary w-full h-14 text-base tracking-tight"
                            >
                                {loading ? (
                                    <span className="flex items-center justify-center gap-3">
                                        <div className="loading-spinner border-white/30 border-t-white" />
                                        인증 확인 중...
                                    </span>
                                ) : (
                                    "로그인"
                                )}
                            </button>

                            <button
                                type="button"
                                onClick={handleGoogleLogin}
                                disabled={googleLoading}
                                aria-busy={googleLoading}
                                data-busy-indicator="true"
                                className="btn-secondary w-full h-14 flex items-center justify-center gap-3 border-line hover:border-line-strong"
                            >
                                <svg className="h-5 w-5 shrink-0" viewBox="0 0 24 24" aria-hidden="true">
                                    <path fill="#4285F4" d="M23.49 12.27c0-.79-.07-1.55-.2-2.27H12v4.3h6.44a5.5 5.5 0 0 1-2.39 3.61v3h3.87c2.26-2.08 3.57-5.15 3.57-8.64Z" />
                                    <path fill="#34A853" d="M12 24c3.24 0 5.95-1.07 7.93-2.91l-3.87-3c-1.07.72-2.44 1.15-4.06 1.15-3.12 0-5.77-2.11-6.72-4.95H1.28v3.1A12 12 0 0 0 12 24Z" />
                                    <path fill="#FBBC05" d="M5.28 14.29A7.2 7.2 0 0 1 4.9 12c0-.8.14-1.57.38-2.29v-3.1H1.28A12 12 0 0 0 0 12c0 1.94.46 3.77 1.28 5.39l4-3.1Z" />
                                    <path fill="#EA4335" d="M12 4.76c1.76 0 3.34.61 4.59 1.8l3.44-3.44C17.95 1.19 15.24 0 12 0A12 12 0 0 0 1.28 6.61l4 3.1c.95-2.84 3.6-4.95 6.72-4.95Z" />
                                </svg>
                                <span className="tracking-tight">{googleLoading ? "이동 중..." : "구글로 로그인"}</span>
                            </button>
                            <button
                                type="button"
                                onClick={handleNaverLogin}
                                disabled={naverLoading}
                                aria-busy={naverLoading}
                                data-busy-indicator="true"
                                className="w-full h-14 flex items-center justify-center gap-3 rounded-2xl border border-[#03c75a] bg-[#03c75a] px-4 font-black text-white shadow-sm transition-all hover:bg-[#02b351] disabled:cursor-wait disabled:opacity-70"
                            >
                                <span className="flex h-5 w-5 items-center justify-center rounded bg-white text-sm font-black text-[#03c75a]">N</span>
                                <span className="tracking-tight">{naverLoading ? "이동 중..." : "네이버로 로그인"}</span>
                            </button>
                        </div>
                    </form>

                        <div className="mt-10 pt-8 border-t border-line text-center">
                        <div className="mb-6 grid grid-cols-1 sm:grid-cols-2 gap-2">
                            <Link
                                to="/account-recovery/find-id"
                                className="inline-flex h-12 items-center justify-center rounded-control bg-control px-4 text-sm font-black text-ink-muted hover:bg-control-hover"
                            >
                                아이디 찾기
                            </Link>
                            <Link
                                to="/account-recovery/password-reset"
                                className="inline-flex h-12 items-center justify-center rounded-control bg-control px-4 text-sm font-black text-ink-muted hover:bg-control-hover"
                            >
                                비밀번호 찾기
                            </Link>
                        </div>
                        <p className="text-sm font-medium text-ink-subtle">
                            처음이신가요?{" "}
                            <Link
                                to="/register"
                                className="font-bold text-primary-600 hover:text-primary-700 underline underline-offset-4 decoration-primary-200"
                            >
                                회원가입
                            </Link>
                        </p>
                    </div>
                </div>
                </div>
            </div>

            {lockInfo && (
                <div
                    className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 backdrop-blur-sm"
                    role="presentation"
                    onMouseDown={(event) => {
                        if (event.target === event.currentTarget) closeLockDialog();
                    }}
                >
                    <div
                        ref={lockDialogRef}
                        className="modal-panel w-full max-w-md p-6"
                        role="dialog"
                        aria-modal="true"
                        aria-labelledby={lockDialogTitleId}
                        aria-describedby={lockDialogDescriptionId}
                    >
                        <h2 id={lockDialogTitleId} className="text-xl font-black text-ink">계정 이용 제한</h2>
                        <p id={lockDialogDescriptionId} className="mt-2 text-sm text-ink-muted">
                            현재 이 계정은 제재 상태입니다. 아래 내용을 확인하고 필요하면 해제를 요청하세요.
                        </p>

                        <div className="mt-4 space-y-2 rounded-panel bg-control p-4 text-sm text-ink-muted">
                            <div><b>이메일:</b> {lockInfo.email}</div>
                            <div><b>사유:</b> {lockInfo.reason}</div>
                            <div><b>시작:</b> {formatDateTime(lockInfo.startsAt)}</div>
                            <div><b>종료:</b> {formatDateTime(lockInfo.endsAt)}</div>
                        </div>

                        <label htmlFor={lockReleaseReasonId} className="sr-only">해제 요청 사유</label>
                        <textarea
                            id={lockReleaseReasonId}
                            className="input-base mt-4 min-h-[88px] w-full"
                            value={releaseReason}
                            onChange={(e) => setReleaseReason(e.target.value)}
                            placeholder="해제 검토에 필요한 내용을 입력하세요. (선택)"
                            maxLength={500}
                        />

                        <div className="mt-4 flex gap-2">
                            <button
                                ref={lockCloseBtnRef}
                                type="button"
                                autoFocus
                                className="btn-secondary flex-1"
                                onClick={closeLockDialog}
                                disabled={releaseLoading}
                            >
                                닫기
                            </button>
                            <button
                                type="button"
                                className="btn-primary flex-1"
                                onClick={handleReleaseRequest}
                                disabled={releaseLoading}
                                aria-busy={releaseLoading}
                                data-busy-indicator="true"
                            >
                                {releaseLoading ? "제출 중..." : "해제 요청"}
                            </button>
                        </div>
                    </div>
                </div>
            )}
        </div>
    );
};
