import { useCallback, useEffect, useId, useMemo, useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import {
    Award,
    BarChart3,
    Calendar,
    CheckCircle2,
    Download,
    Edit,
    FileText,
    Heart,
    LogOut,
    Mail,
    MessageSquare,
    MonitorSmartphone,
    Moon,
    Phone,
    RefreshCw,
    ShieldCheck,
    Sun,
    TrendingUp,
    Trash2,
    User,
} from "lucide-react";
import { useAuth } from "../../contexts/AuthContext.jsx";
import { useTheme } from "../../contexts/ThemeContext.jsx";
import { LoadingSpinner } from "../../components/LoadingSpinner.jsx";
import { RadialProgressRing } from "../../components/ui/DataVizPrimitives.jsx";
import { ErrorMessage } from "../../components/ErrorMessage.jsx";
import { EmptyState } from "../../components/EmptyState.jsx";
import { confirmAction } from "../../common/confirmAction.jsx";
import UserAvatar from "../../common/UserAvatar.jsx";
import { formatNumber, formatRelativeTime } from "../../utils/helpers.js";
import { trapFocus } from "../../utils/focusTrap.js";
import { notifyError, notifySuccess } from "../../utils/toast.js";
import { writeStoredAdsConsent } from "../../utils/adsense.js";
import { authAdapter, extractAuthErrorMessage } from "../../adapters/authAdapter.js";
import { extractMypageErrorMessage, isAccountReauthRequiredError, isGoogleMember, mypageAdapter } from "../../adapters/mypageAdapter.js";

const toDisplayDate = (value) => {
    if (!value) return "";
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return "";
    return formatRelativeTime(date);
};

const formatSignedExp = (value) => {
    const numeric = Number(value) || 0;
    const sign = numeric >= 0 ? "+" : "-";
    return `${sign}${formatNumber(Math.abs(numeric))}`;
};

const themePreferenceLabels = {
    system: "시스템",
    light: "라이트",
    dark: "다크",
};

const themePreferenceOptions = [
    {
        value: "system",
        label: "시스템",
        description: "브라우저와 기기 설정에 맞춰 자동으로 전환합니다.",
        icon: MonitorSmartphone,
    },
    {
        value: "light",
        label: "라이트",
        description: "항상 밝은 배경을 사용합니다.",
        icon: Sun,
    },
    {
        value: "dark",
        label: "다크",
        description: "항상 어두운 배경을 사용합니다.",
        icon: Moon,
    },
];

const mypageTabKeys = new Set(["profile", "posts", "stats", "security", "privacy", "settings"]);

const getMypageTabFromSearch = (search) => {
    const tab = new URLSearchParams(search || "").get("tab");
    return mypageTabKeys.has(tab) ? tab : "";
};

export const Mypage = () => {
    const { user, logout } = useAuth();
    const { preference: themePreference, resolvedTheme, setPreference: setThemePreference } = useTheme();
    const navigate = useNavigate();
    const location = useLocation();
    const [member, setMember] = useState(null);
    const [myBoards, setMyBoards] = useState([]);
    const [levelHistory, setLevelHistory] = useState([]);
    const [loading, setLoading] = useState(true);
    const [boardsLoading, setBoardsLoading] = useState(false);
    const [historyLoading, setHistoryLoading] = useState(false);
    const [error, setError] = useState("");
    const [activeTab, setActiveTab] = useState(() => getMypageTabFromSearch(location.search) || "profile");
    const [deleteModalOpen, setDeleteModalOpen] = useState(false);
    const [deletePassword, setDeletePassword] = useState("");
    const [deleteBusy, setDeleteBusy] = useState(false);
    const [passwordChecking, setPasswordChecking] = useState(false);
    const [oauthWithdrawVerified, setOauthWithdrawVerified] = useState(false);
    const [oauthReauthLoading, setOauthReauthLoading] = useState(false);
    const [sessions, setSessions] = useState([]);
    const [sessionsLoading, setSessionsLoading] = useState(false);
    const [sessionBusyKey, setSessionBusyKey] = useState("");
    const [privacySummary, setPrivacySummary] = useState(null);
    const [privacyLoading, setPrivacyLoading] = useState(false);
    const [privacyBusyKey, setPrivacyBusyKey] = useState("");
    const [privacyExporting, setPrivacyExporting] = useState(false);

    const level = member?.level || {};
    const tierLabel = level.tierName || level.frameLabel || level.rewardTier || "아이언";
    const googleMember = useMemo(() => isGoogleMember(member), [member]);

    const fetchMember = useCallback(async () => {
        setLoading(true);
        setError("");
        try {
            setMember(await mypageAdapter.fetchMember());
        } catch (err) {
            setError(extractMypageErrorMessage(err, "회원 정보를 불러오지 못했습니다."));
        } finally {
            setLoading(false);
        }
    }, []);

    const fetchMyBoards = useCallback(async () => {
        setBoardsLoading(true);
        try {
            setMyBoards(await mypageAdapter.fetchMyBoards());
        } catch (err) {
            notifyError(extractMypageErrorMessage(err, "작성한 게시글을 불러오지 못했습니다."));
            setMyBoards([]);
        } finally {
            setBoardsLoading(false);
        }
    }, []);

    const fetchLevelHistory = useCallback(async () => {
        setHistoryLoading(true);
        try {
            setLevelHistory(await mypageAdapter.fetchLevelHistory());
        } catch (err) {
            notifyError(extractMypageErrorMessage(err, "경험치 이력을 불러오지 못했습니다."));
            setLevelHistory([]);
        } finally {
            setHistoryLoading(false);
        }
    }, []);

    const fetchSessions = useCallback(async () => {
        setSessionsLoading(true);
        try {
            setSessions(await authAdapter.fetchLoginSessions());
        } catch (err) {
            notifyError(extractAuthErrorMessage(err, "로그인 세션을 불러오지 못했습니다."));
            setSessions([]);
        } finally {
            setSessionsLoading(false);
        }
    }, []);

    const fetchPrivacySummary = useCallback(async () => {
        setPrivacyLoading(true);
        try {
            setPrivacySummary(await mypageAdapter.fetchPrivacySummary());
        } catch (err) {
            notifyError(extractMypageErrorMessage(err, "개인정보 설정을 불러오지 못했습니다."));
            setPrivacySummary(null);
        } finally {
            setPrivacyLoading(false);
        }
    }, []);

    useEffect(() => {
        fetchMember();
    }, [fetchMember]);

    useEffect(() => {
        const nextTab = getMypageTabFromSearch(location.search);
        if (!nextTab) return;
        setActiveTab((previous) => (previous === nextTab ? previous : nextTab));
    }, [location.search]);

    useEffect(() => {
        if (activeTab === "posts") {
            fetchMyBoards();
        } else if (activeTab === "stats") {
            fetchLevelHistory();
        } else if (activeTab === "security") {
            fetchSessions();
        } else if (activeTab === "privacy") {
            fetchPrivacySummary();
        }
    }, [activeTab, fetchLevelHistory, fetchMyBoards, fetchPrivacySummary, fetchSessions]);

    useEffect(() => {
        const params = new URLSearchParams(window.location.search);
        if (params.get("withdraw_reauth") !== "1") return;

        const verify = async () => {
            try {
                await mypageAdapter.grantWithdrawReauth();
                setOauthWithdrawVerified(true);
                setDeleteModalOpen(true);
                notifySuccess("Google 재인증이 확인되었습니다. 이제 탈퇴를 진행할 수 있습니다.");
            } catch (err) {
                setOauthWithdrawVerified(false);
                notifyError(extractMypageErrorMessage(err, "Google 재인증 확인에 실패했습니다."));
            } finally {
                params.delete("withdraw_reauth");
                const nextUrl = `${window.location.pathname}${params.toString() ? `?${params.toString()}` : ""}`;
                window.history.replaceState({}, document.title, nextUrl);
                setOauthReauthLoading(false);
            }
        };

        verify();
    }, []);

    const openDeleteModal = useCallback(() => {
        if (deleteBusy || passwordChecking || oauthReauthLoading) return;
        setDeletePassword("");
        setDeleteModalOpen(true);
    }, [deleteBusy, oauthReauthLoading, passwordChecking]);

    const closeDeleteModal = useCallback(() => {
        if (deleteBusy || passwordChecking || oauthReauthLoading) return;
        setDeletePassword("");
        setDeleteModalOpen(false);
    }, [deleteBusy, oauthReauthLoading, passwordChecking]);

    const startGoogleWithdrawReauth = () => {
        if (oauthReauthLoading || deleteBusy) return;
        setOauthReauthLoading(true);
        setOauthWithdrawVerified(false);
        localStorage.setItem("postOauthRedirect", "/app/mypage?withdraw_reauth=1");
        window.location.href = "/api/oauth2/authorization/google?prompt=select_account";
    };

    const handleDeleteAccount = async () => {
        if (!member || deleteBusy || passwordChecking || oauthReauthLoading) return;

        if (googleMember) {
            if (!oauthWithdrawVerified) {
                notifyError("Google 계정은 재인증 후 탈퇴할 수 있습니다.");
                return;
            }
        } else {
            const email = member.email || user?.email || "";
            if (!email) {
                notifyError("이메일 정보를 찾을 수 없습니다.");
                return;
            }
            if (!deletePassword.trim()) {
                notifyError("현재 비밀번호를 입력해 주세요.");
                return;
            }
            try {
                setPasswordChecking(true);
                await mypageAdapter.verifyPassword(email, deletePassword.trim());
            } catch (err) {
                notifyError(extractMypageErrorMessage(err, "현재 비밀번호가 일치하지 않습니다."));
                return;
            } finally {
                setPasswordChecking(false);
            }
        }

        try {
            setDeleteBusy(true);
            await mypageAdapter.deleteAccount();
            notifySuccess("회원 탈퇴가 완료되었습니다.");
            await logout({ skipApi: true, silent: true });
        } catch (err) {
            if (isAccountReauthRequiredError(err)) {
                setOauthWithdrawVerified(false);
                notifyError("Google 재인증이 만료되었습니다. 다시 인증해 주세요.");
                return;
            }
            notifyError(extractMypageErrorMessage(err, "회원 탈퇴에 실패했습니다."));
        } finally {
            setDeleteBusy(false);
        }
    };

    const handleLogoutOtherSessions = async () => {
        if (sessionBusyKey) return;
        const confirmed = await confirmAction({
            title: "다른 기기의 로그인 세션을 모두 종료할까요?",
            description: "현재 기기를 제외한 모든 로그인 세션이 즉시 로그아웃됩니다.",
            confirmText: "모두 로그아웃",
        });
        if (!confirmed) return;
        setSessionBusyKey("others");
        try {
            const response = await authAdapter.logoutOtherSessions();
            const revokedCount = Number(response?.revoked_count ?? response?.revokedCount ?? 0);
            notifySuccess(revokedCount > 0 ? `다른 기기 ${revokedCount}개를 로그아웃했습니다.` : "종료할 다른 활성 세션이 없습니다.");
            await fetchSessions();
        } catch (err) {
            notifyError(extractAuthErrorMessage(err, "다른 세션을 로그아웃하지 못했습니다."));
        } finally {
            setSessionBusyKey("");
        }
    };

    const handleRevokeSession = async (sessionId) => {
        if (!sessionId || sessionBusyKey) return;
        const confirmed = await confirmAction({
            title: "선택한 세션을 로그아웃할까요?",
            description: "해당 기기에서 다시 로그인해야 서비스를 이용할 수 있습니다.",
            confirmText: "로그아웃",
        });
        if (!confirmed) return;
        setSessionBusyKey(sessionId);
        try {
            await authAdapter.revokeLoginSession(sessionId);
            notifySuccess("선택한 세션을 로그아웃했습니다.");
            await fetchSessions();
        } catch (err) {
            notifyError(extractAuthErrorMessage(err, "세션을 로그아웃하지 못했습니다."));
        } finally {
            setSessionBusyKey("");
        }
    };

    const handleSelectTab = (nextTab) => {
        setActiveTab(nextTab);
        const params = new URLSearchParams(location.search);
        if (nextTab === "profile") {
            params.delete("tab");
        } else {
            params.set("tab", nextTab);
        }
        const query = params.toString();
        navigate(`/app/mypage${query ? `?${query}` : ""}`, { replace: true });
    };

    const handleUpdatePrivacyConsent = async (consentType, granted) => {
        if (!consentType || privacyBusyKey) return;
        setPrivacyBusyKey(consentType);
        try {
            const response = await mypageAdapter.updatePrivacyConsent(consentType, granted);
            const updatedConsent = response.consent;
            setPrivacySummary((previous) => {
                if (!previous || !updatedConsent?.consentType) return previous;
                return {
                    ...previous,
                    consents: previous.consents.map((consent) => (
                        consent.consentType === updatedConsent.consentType ? updatedConsent : consent
                    )),
                };
            });
            if (consentType === "ADS_PERSONALIZATION") {
                writeStoredAdsConsent(granted ? "personalized" : "non_personalized");
            }
            notifySuccess("동의 설정이 저장되었습니다.");
        } catch (err) {
            notifyError(extractMypageErrorMessage(err, "동의 설정을 저장하지 못했습니다."));
        } finally {
            setPrivacyBusyKey("");
        }
    };

    const handleDownloadPrivacyExport = async () => {
        if (privacyExporting) return;
        setPrivacyExporting(true);
        try {
            await mypageAdapter.downloadPrivacyExport();
            notifySuccess("내 데이터 파일을 내려받았습니다.");
        } catch (err) {
            notifyError(extractMypageErrorMessage(err, "내 데이터 내보내기에 실패했습니다."));
        } finally {
            setPrivacyExporting(false);
        }
    };

    const handleThemePreferenceChange = useCallback((nextPreference) => {
        if (nextPreference === themePreference) return;
        setThemePreference(nextPreference);
        notifySuccess(`화면 테마를 ${themePreferenceLabels[nextPreference] || "시스템"} 모드로 설정했습니다.`);
    }, [setThemePreference, themePreference]);

    if (loading) {
        return <LoadingSpinner text="회원 정보를 불러오는 중입니다..." />;
    }

    if (error) {
        return <ErrorMessage message={error} onRetry={fetchMember} />;
    }

    if (!member) {
        return <EmptyState message="회원 정보를 찾을 수 없습니다." subMessage="다시 로그인한 뒤 확인해 주세요." />;
    }

    return (
        <div className="space-y-6">
            <section className="overflow-hidden rounded-[28px] border border-line bg-surface shadow-card">
                <div
                    className="relative h-24 overflow-hidden border-b border-line bg-[#EFE9E0] dark:bg-[#1B1815]"
                    aria-hidden="true"
                >
                    <div className="absolute inset-0 bg-[radial-gradient(60%_120%_at_85%_0%,rgba(200,90,50,0.14),transparent_65%)]" />
                </div>
                <div className="relative z-10 px-5 pb-6 sm:px-6">
                    <div className="flex flex-col gap-4 sm:flex-row sm:items-end">
                        <div className="-mt-12 shrink-0">
                            <UserAvatar
                                name={member.name}
                                profileUrl={member.profileUrl}
                                level={level.level}
                                rewardTier={level.rewardTier}
                                frameCode={level.frameCode}
                                size="3xl"
                                className="rounded-2xl border-4 border-surface shadow-xl"
                                showLevelBadge
                            />
                        </div>

                        <div className="min-w-0 flex-1 pt-2 sm:pt-3">
                            <div className="flex flex-wrap items-center gap-2">
                                <h1 className="truncate text-2xl font-extrabold tracking-tight text-ink">{member.name}</h1>
                                <span className="rounded-full bg-primary-500/12 px-3 py-1 text-xs font-bold text-primary-600 dark:text-primary-300">레벨 {level.level || 1}</span>
                                <span className="rounded-full bg-amber-500/12 px-3 py-1 text-xs font-bold text-amber-700 dark:text-amber-300">{tierLabel}</span>
                                <span className="rounded-full bg-emerald-500/12 px-3 py-1 text-xs font-bold text-emerald-700 dark:text-emerald-300">{member.statusLabel}</span>
                            </div>
                            <div className="mt-2 space-y-1 text-sm font-medium text-ink-muted">
                                <div className="flex items-center gap-2"><Mail className="h-4 w-4" />{member.email || "-"}</div>
                                {member.phone ? <div className="flex items-center gap-2"><Phone className="h-4 w-4" />{member.phone}</div> : null}
                            </div>
                        </div>

                        <div className="flex items-center gap-4">
                            <RadialProgressRing
                                percent={level.progressPercent || 0}
                                size={62}
                                strokeWidth={5}
                                label={`Lv.${level.level || 1}`}
                                sublabel={`${Math.round(level.progressPercent || 0)}%`}
                            />
                            <button
                                type="button"
                                onClick={() => navigate("/app/mypage/edit")}
                                className="btn-secondary min-h-10"
                            >
                                <Edit className="h-4 w-4" />
                                프로필 수정
                            </button>
                        </div>
                    </div>

                    <div className="mt-6 grid grid-cols-3 gap-3">
                        <SummaryCard icon={Award} label="누적 경험치" value={formatNumber(level.totalExp)} tone="sky" />
                        <SummaryCard icon={TrendingUp} label="보유 포인트" value={`${formatNumber(member.point)}P`} tone="emerald" />
                        <SummaryCard icon={MessageSquare} label="작성 게시글" value={`${formatNumber(member.boardCount)}개`} tone="amber" />
                    </div>
                </div>
            </section>

            <div className="grid grid-cols-1 gap-6 lg:grid-cols-[204px_minmax(0,1fr)] lg:items-start">
                <div className="rounded-2xl border border-line bg-surface p-2 shadow-card lg:sticky lg:top-20">
                    <div className="grid grid-cols-3 gap-1.5 sm:grid-cols-6 lg:grid-cols-1" role="tablist" aria-label="마이페이지 탭">
                        <TabButton active={activeTab === "profile"} onClick={() => handleSelectTab("profile")}>프로필</TabButton>
                        <TabButton active={activeTab === "posts"} onClick={() => handleSelectTab("posts")}>작성 글</TabButton>
                        <TabButton active={activeTab === "stats"} onClick={() => handleSelectTab("stats")}>활동 통계</TabButton>
                        <TabButton active={activeTab === "security"} onClick={() => handleSelectTab("security")}>보안</TabButton>
                        <TabButton active={activeTab === "privacy"} onClick={() => handleSelectTab("privacy")}>개인정보</TabButton>
                        <TabButton active={activeTab === "settings"} onClick={() => handleSelectTab("settings")}>화면 · 테마</TabButton>
                    </div>
                </div>

                <div className="min-w-0">
                    {activeTab === "profile" ? (
                        <ProfileTab member={member} level={level} onDeleteAccount={openDeleteModal} deleteBusy={deleteBusy} />
                    ) : null}
                    {activeTab === "posts" ? (
                        <PostsTab boards={myBoards} loading={boardsLoading} navigate={navigate} />
                    ) : null}
                    {activeTab === "stats" ? (
                        <StatsTab member={member} level={level} history={levelHistory} historyLoading={historyLoading} />
                    ) : null}
                    {activeTab === "security" ? (
                        <SecurityTab
                            sessions={sessions}
                            loading={sessionsLoading}
                            busyKey={sessionBusyKey}
                            onRefresh={fetchSessions}
                            onLogoutOtherSessions={handleLogoutOtherSessions}
                            onRevokeSession={handleRevokeSession}
                        />
                    ) : null}
                    {activeTab === "privacy" ? (
                        <PrivacyTab
                            summary={privacySummary}
                            loading={privacyLoading}
                            busyKey={privacyBusyKey}
                            exporting={privacyExporting}
                            onRefresh={fetchPrivacySummary}
                            onUpdateConsent={handleUpdatePrivacyConsent}
                            onExport={handleDownloadPrivacyExport}
                            onDeleteAccount={openDeleteModal}
                            deleteBusy={deleteBusy}
                        />
                    ) : null}
                    {activeTab === "settings" ? (
                        <SettingsTab
                            themePreference={themePreference}
                            resolvedTheme={resolvedTheme}
                            onThemePreferenceChange={handleThemePreferenceChange}
                        />
                    ) : null}
                </div>
            </div>

            {deleteModalOpen ? (
                <DeleteAccountModal
                    googleMember={googleMember}
                    oauthWithdrawVerified={oauthWithdrawVerified}
                    oauthReauthLoading={oauthReauthLoading}
                    deleteBusy={deleteBusy}
                    passwordChecking={passwordChecking}
                    deletePassword={deletePassword}
                    setDeletePassword={setDeletePassword}
                    onClose={closeDeleteModal}
                    onStartGoogleReauth={startGoogleWithdrawReauth}
                    onDelete={handleDeleteAccount}
                />
            ) : null}
        </div>
    );
};

const toneClasses = {
    sky: "bg-sky-500/12 text-sky-600 dark:text-sky-300",
    emerald: "bg-emerald-500/12 text-emerald-600 dark:text-emerald-300",
    green: "bg-green-500/12 text-green-600 dark:text-green-300",
    amber: "bg-amber-500/12 text-amber-700 dark:text-amber-300",
};

const SummaryCard = ({ icon: Icon, label, value, tone }) => (
    <div className="rounded-xl border border-line bg-control/45 p-4">
        <div className={`mb-2.5 flex h-9 w-9 items-center justify-center rounded-xl ${toneClasses[tone] || toneClasses.sky}`}>
            <Icon className="h-4 w-4" />
        </div>
        <div className="text-xs font-medium text-ink-muted">{label}</div>
        <div className="mt-1 text-lg font-bold tabular-nums text-ink sm:text-xl">{value}</div>
    </div>
);

const TabButton = ({ active, onClick, children }) => (
    <button
        type="button"
        onClick={onClick}
        className={`min-h-10 rounded-xl px-3 py-2 text-xs font-semibold transition-all sm:text-[13px] lg:w-full lg:text-left ${
            active
                ? "bg-primary-500/12 text-primary-600 font-bold dark:text-primary-300"
                : "text-ink-muted hover:bg-control hover:text-ink"
        }`}
    >
        {children}
    </button>
);

const SettingsTab = ({ themePreference, resolvedTheme, onThemePreferenceChange }) => (
    <section className="rounded-2xl border border-line bg-surface p-5 shadow-card sm:p-6">
        <div className="mb-5 flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
            <div>
                <h2 className="flex items-center gap-2 text-base font-bold text-ink">
                    <MonitorSmartphone className="h-4 w-4 text-primary-500" />
                    화면 · 테마 설정
                </h2>
                <p className="mt-1 text-xs leading-relaxed text-ink-muted">
                    기본값은 시스템 설정을 따르고, 필요할 때만 라이트 또는 다크 테마를 고정할 수 있습니다.
                </p>
            </div>
            <span className="inline-flex w-fit items-center rounded-full border border-line bg-control px-3 py-1 text-xs font-semibold text-ink-muted" role="status">
                현재 적용: {resolvedTheme === "dark" ? "다크" : "라이트"}
            </span>
        </div>

        <div className="grid grid-cols-1 gap-3.5 sm:grid-cols-3" role="radiogroup" aria-label="화면 테마 선택">
            {themePreferenceOptions.map((option) => {
                const Icon = option.icon;
                const active = themePreference === option.value;
                const isDarkPreview = option.value === "dark";
                const isSplitPreview = option.value === "system";
                return (
                    <button
                        key={option.value}
                        type="button"
                        role="radio"
                        aria-checked={active}
                        onClick={() => onThemePreferenceChange(option.value)}
                        className={`group rounded-2xl border p-3.5 text-left transition-all focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-focus/25 ${
                            active
                                ? "border-primary-500 bg-primary-500/8 text-ink ring-1 ring-primary-500/30"
                                : "border-line bg-control/35 text-ink-muted hover:border-line-strong hover:bg-control/60"
                        }`}
                    >
                        {/* Mini UI Theme Preview */}
                        <div className={`mb-3.5 h-16 overflow-hidden rounded-xl border border-line/80 p-2 ${isDarkPreview ? "bg-[#0d0c0b]" : isSplitPreview ? "bg-gradient-to-r from-[#f6f3ee] via-[#f6f3ee] to-[#0d0c0b]" : "bg-[#f6f3ee]"}`}>
                            <div className="flex h-full gap-1.5">
                                <div className={`w-6 rounded-md ${isDarkPreview ? "bg-[#1a1816]" : "bg-[#ede8e0] shadow-xs"}`} />
                                <div className="flex flex-1 flex-col gap-1.5">
                                    <div className={`h-3 w-2/3 rounded ${isDarkPreview ? "bg-[#e07752]/80" : "bg-[#181614]/85"}`} />
                                    <div className={`flex-1 rounded-md ${isDarkPreview ? "bg-[#161412]" : "bg-[#fffefc]"}`} />
                                </div>
                            </div>
                        </div>
                        <div className="flex items-center gap-2">
                            <Icon className={`h-4 w-4 ${active ? "text-primary-500" : "text-ink-subtle"}`} />
                            <span className="text-sm font-bold text-ink">{option.label}</span>
                        </div>
                        <span className="mt-1 block text-xs leading-relaxed text-ink-muted">{option.description}</span>
                    </button>
                );
            })}
        </div>
    </section>
);

const SecurityTab = ({
    sessions,
    loading,
    busyKey,
    onRefresh,
    onLogoutOtherSessions,
    onRevokeSession,
}) => {
    const hasOtherSessions = sessions.some((session) => !Boolean(session.current));

    return (
        <section className="surface-card p-5 sm:p-6">
            <div className="mb-5 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                <div className="min-w-0">
                    <h2 className="flex items-center gap-2 text-lg font-black text-ink">
                        <ShieldCheck className="h-5 w-5 text-sky-600" />
                        로그인 기기 관리
                    </h2>
                    <p className="mt-1 text-sm font-semibold leading-6 text-ink-muted">
                        현재 로그인된 기기를 확인하고 사용하지 않는 세션을 종료할 수 있습니다.
                    </p>
                </div>
                <div className="flex flex-wrap gap-2">
                    <button
                        type="button"
                        onClick={onRefresh}
                        disabled={loading || Boolean(busyKey)}
                        className="btn-secondary min-h-10 px-3 py-2"
                    >
                        <RefreshCw className={`h-4 w-4 ${loading ? "animate-spin" : ""}`} />
                        새로고침
                    </button>
                    <button
                        type="button"
                        onClick={onLogoutOtherSessions}
                        disabled={loading || Boolean(busyKey) || !hasOtherSessions}
                        className="btn-primary min-h-10 px-3 py-2"
                    >
                        <LogOut className="h-4 w-4" />
                        다른 기기 로그아웃
                    </button>
                </div>
            </div>

            {loading ? (
                <LoadingSpinner text="로그인 기기 목록을 불러오는 중입니다..." />
            ) : !sessions.length ? (
                <EmptyState message="활성 로그인 기기가 없습니다." subMessage="다시 로그인하면 현재 기기가 표시됩니다." />
            ) : (
                <div className="space-y-3">
                    {sessions.map((session) => {
                        const sessionId = session.session_id || session.sessionId;
                        const current = Boolean(session.current);
                        const busy = busyKey === sessionId;
                        return (
                            <div
                                key={sessionId}
                                className="flex flex-col gap-3 rounded-xl border border-line bg-control/70 p-4 sm:flex-row sm:items-center sm:justify-between"
                            >
                                <div className="min-w-0">
                                    <div className="flex flex-wrap items-center gap-2">
                                        <MonitorSmartphone className="h-4 w-4 shrink-0 text-ink-muted" />
                                        <span className="break-words text-sm font-black text-ink">
                                            {session.device_label || session.deviceLabel || "Unknown device"}
                                        </span>
                                        {current ? (
                                            <span className="rounded-full bg-emerald-100 px-2.5 py-1 text-xs font-black text-emerald-700">
                                                현재 기기
                                            </span>
                                        ) : null}
                                    </div>
                                    <div className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-xs font-semibold text-ink-muted">
                                        <span>마지막 사용 {toDisplayDate(session.last_used_at || session.lastUsedAt) || "-"}</span>
                                        <span>만료 {toDisplayDate(session.expires_at || session.expiresAt) || "-"}</span>
                                        <span>{session.remember ? "자동 로그인" : "일반 로그인"}</span>
                                    </div>
                                </div>
                                {current ? null : (
                                    <button
                                        type="button"
                                        onClick={() => onRevokeSession(sessionId)}
                                        disabled={Boolean(busyKey)}
                                        className="inline-flex min-h-10 items-center justify-center gap-2 rounded-xl border border-rose-200 bg-surface px-3 py-2 text-sm font-black text-rose-700 hover:bg-rose-50 disabled:opacity-60"
                                    >
                                        {busy ? <RefreshCw className="h-4 w-4 animate-spin" /> : <Trash2 className="h-4 w-4" />}
                                        로그아웃
                                    </button>
                                )}
                            </div>
                        );
                    })}
                </div>
            )}
        </section>
    );
};

const exportIncludeLabels = {
    profile: "프로필",
    consents: "동의 설정",
    boards: "게시글",
    comments: "댓글",
    retentionPolicy: "보관 정책",
};

const consentSourceLabels = {
    LEGACY_ACCOUNT: "기존 계정 기준",
    DEFAULT: "기본값",
    USER_SETTING: "직접 설정",
};

const PrivacyTab = ({
    summary,
    loading,
    busyKey,
    exporting,
    onRefresh,
    onUpdateConsent,
    onExport,
    onDeleteAccount,
    deleteBusy,
}) => {
    const consents = summary?.consents || [];
    const retentionPolicy = summary?.retentionPolicy || [];
    const exportIncludes = summary?.exportIncludes || [];

    if (loading) {
        return <LoadingSpinner text="개인정보 설정을 불러오는 중입니다..." />;
    }

    if (!summary) {
        return (
            <section className="surface-card p-6">
                <EmptyState message="개인정보 설정을 불러오지 못했습니다." subMessage="잠시 후 다시 시도해 주세요." />
                <div className="flex justify-center">
                    <button type="button" onClick={onRefresh} className="btn-secondary">
                        다시 불러오기
                    </button>
                </div>
            </section>
        );
    }

    return (
        <div className="space-y-6">
            <section className="surface-card p-5 sm:p-6">
                <div className="mb-5 flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
                    <div className="min-w-0">
                        <h2 className="flex items-center gap-2 text-lg font-black text-ink">
                            <FileText className="h-5 w-5 text-sky-600" />
                            내 데이터와 동의 설정
                        </h2>
                        <p className="mt-1 text-sm font-semibold leading-6 text-ink-muted">
                            저장된 계정 정보와 작성 콘텐츠 범위를 확인하고, 선택 동의를 변경할 수 있습니다.
                        </p>
                    </div>
                    <div className="flex flex-wrap gap-2">
                        <button
                            type="button"
                            onClick={onRefresh}
                            disabled={loading || Boolean(busyKey) || exporting}
                            className="btn-secondary min-h-10 px-3 py-2"
                        >
                            <RefreshCw className={`h-4 w-4 ${loading ? "animate-spin" : ""}`} />
                            새로고침
                        </button>
                        <button
                            type="button"
                            onClick={onExport}
                            disabled={exporting || Boolean(busyKey)}
                            className="btn-primary min-h-10 px-3 py-2"
                        >
                            {exporting ? <RefreshCw className="h-4 w-4 animate-spin" /> : <Download className="h-4 w-4" />}
                            내 데이터 받기
                        </button>
                    </div>
                </div>

                <div className="grid grid-cols-1 gap-3 lg:grid-cols-3">
                    {consents.map((consent) => {
                        const busy = busyKey === consent.consentType;
                        const disabled = consent.required || Boolean(busyKey);
                        return (
                            <div key={consent.consentType} className="rounded-xl border border-line bg-control/70 p-4">
                                <div className="flex items-start justify-between gap-3">
                                    <div className="min-w-0">
                                        <div className="flex flex-wrap items-center gap-2">
                                            <span className="break-words text-sm font-black text-ink">{consent.label}</span>
                                            <span className={`rounded-full px-2.5 py-1 text-xs font-black ${
                                                consent.required ? "bg-control-hover text-ink-muted" : "bg-sky-100 text-sky-700"
                                            }`}>
                                                {consent.required ? "필수" : "선택"}
                                            </span>
                                        </div>
                                        <p className="mt-2 text-xs font-semibold leading-5 text-ink-muted">
                                            {consent.required
                                                ? "서비스 이용을 위해 유지되는 필수 동의입니다."
                                                : "원하면 언제든지 켜거나 끌 수 있습니다."}
                                        </p>
                                    </div>
                                    <button
                                        type="button"
                                        role="switch"
                                        aria-checked={consent.granted}
                                        aria-label={`${consent.label} ${consent.granted ? "동의함" : "동의하지 않음"}`}
                                        onClick={() => onUpdateConsent(consent.consentType, !consent.granted)}
                                        disabled={disabled}
                                        className={`relative inline-flex h-7 w-12 shrink-0 items-center rounded-full transition ${
                                            consent.granted ? "bg-emerald-500" : "bg-control-hover"
                                        } disabled:cursor-not-allowed disabled:opacity-70`}
                                    >
                                        <span
                                            className={`inline-block h-5 w-5 rounded-full bg-surface shadow transition ${
                                                consent.granted ? "translate-x-6" : "translate-x-1"
                                            }`}
                                        />
                                    </button>
                                </div>
                                <div className="mt-4 flex flex-wrap items-center gap-2 text-xs font-bold text-ink-muted">
                                    {busy ? (
                                        <span className="inline-flex items-center gap-1 text-sky-700">
                                            <RefreshCw className="h-3.5 w-3.5 animate-spin" />
                                            저장 중
                                        </span>
                                    ) : (
                                        <span className="inline-flex items-center gap-1">
                                            <CheckCircle2 className={`h-3.5 w-3.5 ${consent.granted ? "text-emerald-600" : "text-ink-subtle"}`} />
                                            {consent.granted ? "동의" : "미동의"}
                                        </span>
                                    )}
                                    <span>{consentSourceLabels[consent.source] || consent.source || "기록 없음"}</span>
                                    {consent.updatedAt ? <span>{toDisplayDate(consent.updatedAt)}</span> : null}
                                </div>
                            </div>
                        );
                    })}
                </div>

                <div className="mt-5 rounded-xl border border-line bg-control/70 p-4">
                    <div className="text-sm font-black text-ink">내보내기 포함 항목</div>
                    <div className="mt-3 flex flex-wrap gap-2">
                        {exportIncludes.map((item) => (
                            <span key={item} className="rounded-full bg-surface px-3 py-1.5 text-xs font-black text-ink-muted">
                                {exportIncludeLabels[item] || item}
                            </span>
                        ))}
                    </div>
                </div>
            </section>

            <section className="surface-card p-5 sm:p-6">
                <h2 className="mb-4 flex items-center gap-2 text-lg font-black text-ink">
                    <ShieldCheck className="h-5 w-5 text-emerald-600" />
                    보관 및 삭제 기준
                </h2>
                <div className="grid grid-cols-1 gap-3 lg:grid-cols-2">
                    {retentionPolicy.map((item) => (
                        <div key={item.title} className="rounded-xl border border-line bg-control/70 p-4">
                            <div className="text-sm font-black text-ink">{item.title}</div>
                            <div className="mt-2 text-xs font-black text-emerald-700">{item.period}</div>
                            <p className="mt-2 text-sm font-semibold leading-6 text-ink-muted">{item.description}</p>
                        </div>
                    ))}
                </div>
            </section>

            <section className="surface-card border-rose-200/70 p-5 sm:p-6">
                <h2 className="mb-3 flex items-center gap-2 text-lg font-black text-ink">
                    <Trash2 className="h-5 w-5 text-rose-600" />
                    계정 삭제 요청
                </h2>
                <p className="mb-4 text-sm font-semibold leading-6 text-ink-muted">
                    탈퇴하면 계정은 비활성화되며, 법령과 서비스 운영상 필요한 보관 기간이 끝난 정보는 삭제 대상이 됩니다.
                </p>
                <button
                    type="button"
                    onClick={onDeleteAccount}
                    disabled={deleteBusy}
                    className="inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm font-black text-rose-700 hover:bg-rose-100 disabled:opacity-60 sm:w-auto"
                >
                    <Trash2 className="h-4 w-4" />
                    {deleteBusy ? "탈퇴 처리 중..." : "회원 탈퇴 진행"}
                </button>
            </section>
        </div>
    );
};

const ProfileTab = ({ member, level, onDeleteAccount, deleteBusy }) => (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <section className="surface-card p-6">
            <h2 className="mb-4 flex items-center gap-2 text-lg font-black text-ink">
                <User className="h-5 w-5 text-sky-600" />
                기본 정보
            </h2>
            <InfoRow label="이름" value={member.name} />
            <InfoRow label="이메일" value={member.email || "-"} />
            <InfoRow label="전화번호" value={member.phone || "-"} />
            <InfoRow label="로그인 방식" value={member.authProviderLabel} />
            <InfoRow label="회원 상태" value={member.statusLabel} />
        </section>

        <section className="surface-card p-6">
            <h2 className="mb-4 flex items-center gap-2 text-lg font-black text-ink">
                <Award className="h-5 w-5 text-amber-600" />
                레벨 정보
            </h2>
            <div className="mb-4 flex items-center justify-between">
                <span className="text-sm font-bold text-ink-muted">현재 레벨</span>
                <span className="text-2xl font-black text-ink">레벨 {level.level || 1}</span>
            </div>
            <InfoRow label="현재 티어" value={level.tierName || level.frameLabel || level.rewardTier || "-"} />
            <div className="mb-2 flex items-center justify-between text-sm">
                <span className="font-bold text-ink-muted">다음 레벨까지</span>
                <span className="font-black text-sky-700">{formatNumber(level.currentExp)} / {formatNumber(level.nextLevelExp)}</span>
            </div>
            <div className="h-3 overflow-hidden rounded-full bg-control">
                <div className="h-full rounded-full bg-sky-500" style={{ width: `${level.progressPercent || 0}%` }} />
            </div>
            <p className="mt-3 rounded-xl bg-control/70 p-3 text-xs font-semibold text-ink-muted">
                게시글, 댓글, 좋아요, 게임 참여로 경험치를 얻고 레벨을 올릴 수 있습니다.
            </p>
        </section>

        <section className="surface-card p-6">
            <h2 className="mb-4 flex items-center gap-2 text-lg font-black text-ink">
                <BarChart3 className="h-5 w-5 text-emerald-600" />
                활동 요약
            </h2>
            <InfoRow label="보유 포인트" value={`${formatNumber(member.point)}P`} />
            <InfoRow label="작성 게시글" value={`${formatNumber(member.boardCount)}개`} />
            <InfoRow label="작성 댓글" value={`${formatNumber(member.commentCount)}개`} />
        </section>

        <section className="surface-card border-rose-200/70 p-6">
            <h2 className="mb-4 flex items-center gap-2 text-lg font-black text-ink">
                <ShieldCheck className="h-5 w-5 text-rose-600" />
                계정 관리
            </h2>
            <p className="mb-4 text-sm font-medium leading-6 text-ink-muted">
                탈퇴하면 계정 상태가 비활성화되며, 다시 이용하려면 같은 이메일로 재가입 절차를 진행해야 합니다.
            </p>
            <button
                type="button"
                onClick={onDeleteAccount}
                disabled={deleteBusy}
                className="w-full rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-left text-sm font-black text-rose-700 transition hover:bg-rose-100 disabled:opacity-60"
            >
                {deleteBusy ? "탈퇴 처리 중..." : "회원 탈퇴"}
            </button>
        </section>
    </div>
);

const PostsTab = ({ boards, loading, navigate }) => {
    if (loading) {
        return <LoadingSpinner text="작성한 게시글을 불러오는 중입니다..." />;
    }
    if (!boards.length) {
        return (
            <div className="surface-card p-6">
                <EmptyState message="작성한 게시글이 없습니다." subMessage="첫 번째 게시글을 작성해 보세요." />
                <div className="flex justify-center">
                    <button type="button" onClick={() => navigate("/app/boards/FREE_BOARD")} className="btn-primary">
                        게시글 작성하기
                    </button>
                </div>
            </div>
        );
    }

    return (
        <div className="space-y-4">
            {boards.map((board) => (
                <button
                    key={board.id}
                    type="button"
                    className="surface-card block w-full p-5 text-left transition hover:border-sky-200 hover:shadow-panel"
                    onClick={() => navigate(`/app/boards/${board.kind}/${board.id}`)}
                >
                    <h3 className="line-clamp-1 text-lg font-black text-ink">{board.title}</h3>
                    <p className="mt-2 line-clamp-2 text-sm leading-6 text-ink-muted">{board.preview || "본문 미리보기가 없습니다."}</p>
                    <div className="mt-4 flex flex-wrap items-center gap-4 text-sm font-semibold text-ink-muted">
                        <span className="inline-flex items-center gap-1"><Heart className="h-4 w-4 text-rose-500" />좋아요 {formatNumber(board.likeCount)}</span>
                        <span className="inline-flex items-center gap-1"><TrendingUp className="h-4 w-4 text-sky-500" />조회 {formatNumber(board.viewCount)}</span>
                        <span className="ml-auto inline-flex items-center gap-1"><Calendar className="h-4 w-4" />{toDisplayDate(board.createdAt) || "-"}</span>
                    </div>
                </button>
            ))}
        </div>
    );
};

const StatsTab = ({ member, level, history, historyLoading }) => (
    <div className="space-y-6">
        <section className="surface-card p-6">
            <h2 className="mb-4 flex items-center gap-2 text-lg font-black text-ink">
                <BarChart3 className="h-5 w-5 text-sky-600" />
                활동 통계
            </h2>
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
                <SummaryCard icon={Award} label="레벨" value={`레벨 ${level.level || 1}`} tone="sky" />
                <SummaryCard icon={TrendingUp} label="누적 경험치" value={formatNumber(level.totalExp)} tone="emerald" />
                <SummaryCard icon={TrendingUp} label="보유 포인트" value={`${formatNumber(member.point)}P`} tone="green" />
                <SummaryCard icon={MessageSquare} label="작성 게시글" value={`${formatNumber(member.boardCount)}개`} tone="amber" />
            </div>
        </section>

        <section className="surface-card p-6">
            <h2 className="mb-4 text-lg font-black text-ink">레벨 진행도</h2>
            <div className="mb-2 flex items-center justify-between text-sm">
                <span className="font-black text-ink">레벨 {level.level || 1} → 레벨 {(level.level || 1) + 1}</span>
                <span className="font-bold text-ink-muted">{formatNumber(level.currentExp)} / {formatNumber(level.nextLevelExp)}</span>
            </div>
            <div className="h-4 overflow-hidden rounded-full bg-control">
                <div className="h-full rounded-full bg-emerald-500" style={{ width: `${level.progressPercent || 0}%` }} />
            </div>
            <p className="mt-3 text-sm font-semibold text-ink-muted">다음 레벨까지 {formatNumber(level.remainingExp)} 경험치가 필요합니다.</p>
        </section>

        <section className="surface-card p-6">
            <h2 className="mb-4 text-lg font-black text-ink">경험치 이력</h2>
            {historyLoading ? (
                <LoadingSpinner text="경험치 이력을 불러오는 중입니다..." />
            ) : !history.length ? (
                <EmptyState message="아직 경험치 이력이 없습니다." subMessage="게시글과 댓글 활동을 시작하면 이력이 표시됩니다." />
            ) : (
                <div className="space-y-2">
                    {history.map((item) => (
                        <div key={item.id} className="rounded-xl border border-line bg-control/70 p-4">
                            <div className="flex items-center justify-between gap-3">
                                <div className="text-sm font-black text-ink">{item.label}</div>
                                <div className={`text-sm font-black ${Number(item.grantedExp) < 0 ? "text-rose-600" : "text-emerald-600"}`}>
                                    {formatSignedExp(item.grantedExp)} 경험치
                                </div>
                            </div>
                            <div className="mt-1 text-xs font-semibold text-ink-muted">
                                기준 {formatNumber(item.baseExp)} · 차감 {formatNumber(item.penaltyExp)} · {toDisplayDate(item.createdAt) || "-"}
                            </div>
                        </div>
                    ))}
                </div>
            )}
        </section>
    </div>
);

const InfoRow = ({ label, value }) => (
    <div className="flex items-center justify-between gap-3 border-b border-line py-3 last:border-0">
        <span className="text-sm font-bold text-ink-muted">{label}</span>
        <span className="text-right text-sm font-black text-ink">{value}</span>
    </div>
);

const DeleteAccountModal = ({
    googleMember,
    oauthWithdrawVerified,
    oauthReauthLoading,
    deleteBusy,
    passwordChecking,
    deletePassword,
    setDeletePassword,
    onClose,
    onStartGoogleReauth,
    onDelete,
}) => {
    const titleId = useId();
    const descriptionId = useId();
    const passwordId = useId();
    const dialogRef = useRef(null);
    const cancelButtonRef = useRef(null);
    const passwordInputRef = useRef(null);
    const closeDisabled = deleteBusy || passwordChecking || oauthReauthLoading;

    useEffect(() => {
        const previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;
        const previousOverflow = document.body.style.overflow;
        document.body.style.overflow = "hidden";
        const focusTimer = window.setTimeout(() => {
            if (googleMember) {
                cancelButtonRef.current?.focus();
                return;
            }
            passwordInputRef.current?.focus();
        }, 0);

        return () => {
            window.clearTimeout(focusTimer);
            document.body.style.overflow = previousOverflow;
            if (previousFocus?.isConnected) previousFocus.focus();
        };
    }, [googleMember]);

    useEffect(() => {
        const handleKeyDown = (event) => {
            if (event.key === "Escape" && !closeDisabled) {
                event.preventDefault();
                onClose();
                return;
            }
            trapFocus(event, dialogRef.current);
        };

        window.addEventListener("keydown", handleKeyDown);
        return () => window.removeEventListener("keydown", handleKeyDown);
    }, [closeDisabled, onClose]);

    return (
    <div
        className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/55 p-4"
        role="presentation"
        onMouseDown={(event) => {
            if (event.target === event.currentTarget && !closeDisabled) onClose();
        }}
    >
        <div
            ref={dialogRef}
            className="relative w-full max-w-md rounded-2xl border border-line bg-surface p-6 shadow-2xl"
            role="dialog"
            aria-modal="true"
            aria-labelledby={titleId}
            aria-describedby={descriptionId}
        >
            <h3 id={titleId} className="text-lg font-black text-ink">회원 탈퇴 확인</h3>
            <p id={descriptionId} className="mt-2 text-sm font-medium leading-6 text-ink-muted">
                {googleMember
                    ? "Google 계정은 재인증 후 최종 탈퇴할 수 있습니다."
                    : "탈퇴를 진행하려면 현재 비밀번호를 입력해 주세요."}
            </p>

            {!googleMember ? (
                <div className="mt-4 space-y-2">
                    <label htmlFor={passwordId} className="block text-sm font-bold text-ink-muted">
                        현재 비밀번호
                    </label>
                    <input
                        ref={passwordInputRef}
                        id={passwordId}
                        type="password"
                        className="input-base"
                        value={deletePassword}
                        onChange={(event) => setDeletePassword(event.target.value)}
                        placeholder="현재 비밀번호 입력"
                        disabled={deleteBusy || passwordChecking}
                    />
                </div>
            ) : (
                <div className="mt-4 rounded-xl border border-line bg-control p-3 text-sm font-semibold text-ink-muted">
                    {oauthWithdrawVerified
                        ? "재인증이 완료되었습니다. 최종 탈퇴를 진행할 수 있습니다."
                        : "먼저 Google 재인증을 진행해 주세요."}
                </div>
            )}

            <div className="mt-6 flex justify-end gap-2">
                <button ref={cancelButtonRef} type="button" className="btn-secondary" onClick={onClose} disabled={closeDisabled}>
                    취소
                </button>
                {googleMember ? (
                    <button
                        type="button"
                        className="rounded-xl bg-rose-600 px-4 py-2 text-sm font-black text-white transition hover:bg-rose-700 disabled:opacity-60"
                        onClick={oauthWithdrawVerified ? onDelete : onStartGoogleReauth}
                        disabled={deleteBusy || oauthReauthLoading}
                    >
                        {oauthReauthLoading ? "Google 재인증 이동 중..." : oauthWithdrawVerified ? (deleteBusy ? "탈퇴 처리 중..." : "최종 탈퇴") : "Google 재인증 시작"}
                    </button>
                ) : (
                    <button
                        type="button"
                        className="rounded-xl bg-rose-600 px-4 py-2 text-sm font-black text-white transition hover:bg-rose-700 disabled:opacity-60"
                        onClick={onDelete}
                        disabled={deleteBusy || passwordChecking || !deletePassword.trim()}
                    >
                        {passwordChecking ? "비밀번호 확인 중..." : deleteBusy ? "탈퇴 처리 중..." : "최종 탈퇴"}
                    </button>
                )}
            </div>
        </div>
    </div>
    );
};

export default Mypage;
