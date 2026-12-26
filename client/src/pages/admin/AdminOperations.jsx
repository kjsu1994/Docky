import { useEffect, useMemo, useState } from "react";
import { useSearchParams } from "react-router-dom";
import {
    ClipboardList,
    EyeOff,
    Megaphone,
    RefreshCw,
    RotateCcw,
    Search,
    ShieldAlert,
    Trash2,
    UploadCloud,
    UserSearch,
} from "lucide-react";
import { useAuth } from "../../contexts/AuthContext.jsx";
import { hasRole, isAdminUser } from "../../utils/authorization.js";
import { confirmAction } from "../../common/confirmAction.jsx";
import { notifyError, notifyLoading, notifySuccess } from "../../utils/toast.js";
import {
    ADMIN_BANNER_LIMITS,
    ADMIN_MODERATION_REASON_MAX_LENGTH,
    MEMBER_SEARCH_KEYWORD_MAX_LENGTH,
    adminOperationsAdapter,
    adminOperationsErrorMessage,
} from "../../adapters/adminOperationsAdapter.js";
import { AdminWorkspaceShell } from "../../components/admin/AdminWorkspaceShell.jsx";
import {
    PlatformEmptyState,
    SegmentedTabs,
    SkeletonBlock,
    StatusBadge,
} from "../../components/ui/PlatformPrimitives.jsx";

const BANNER_PLACEMENTS = [
    { value: "HOME_HERO", label: "홈 히어로 (HOME_HERO)" },
    { value: "HOME_MID", label: "홈 중단 (HOME_MID)" },
    { value: "BOARD_TOP", label: "게시판 상단 (BOARD_TOP)" },
    { value: "GAMES_TOP", label: "게임 허브 상단 (GAMES_TOP)" },
];

const VALID_TABS = new Set(["moderation", "members", "banners"]);

export const AdminOperations = () => {
    const { user } = useAuth();
    const isAdmin = useMemo(() => isAdminUser(user), [user]);
    const isMaster = useMemo(() => {
        if (!user) return false;
        return (
            hasRole(user.roles, "ROLE_MASTER") ||
            hasRole(user.role, "ROLE_MASTER") ||
            hasRole(user.member?.roles, "ROLE_MASTER") ||
            hasRole(user.member?.role, "ROLE_MASTER")
        );
    }, [user]);

    const [searchParams, setSearchParams] = useSearchParams();
    const initialTab = VALID_TABS.has(searchParams.get("tab")) ? searchParams.get("tab") : "moderation";
    const [activeTab, setActiveTab] = useState(initialTab);

    const handleTabChange = (nextTab) => {
        setActiveTab(nextTab);
        setSearchParams({ tab: nextTab }, { replace: true });
    };

    const [targetType, setTargetType] = useState("BOARD");
    const [bulkKeyword, setBulkKeyword] = useState("");
    const [bulkHiddenFilter, setBulkHiddenFilter] = useState("ALL");
    const [reason, setReason] = useState("");
    const [moderationItems, setModerationItems] = useState([]);
    const [moderationLoading, setModerationLoading] = useState(false);
    const [moderationError, setModerationError] = useState("");
    const [selectedIds, setSelectedIds] = useState([]);
    const [batchLoading, setBatchLoading] = useState(false);
    const [batchError, setBatchError] = useState("");
    const [batchResult, setBatchResult] = useState(null);

    const [memberIdInput, setMemberIdInput] = useState("");
    const [memberKeyword, setMemberKeyword] = useState("");
    const [memberCandidates, setMemberCandidates] = useState([]);
    const [memberSearchLoading, setMemberSearchLoading] = useState(false);
    const [memberSearchError, setMemberSearchError] = useState("");
    const [memberLoading, setMemberLoading] = useState(false);
    const [memberError, setMemberError] = useState("");
    const [memberDetail, setMemberDetail] = useState(null);

    const [bannerLoading, setBannerLoading] = useState(false);
    const [bannerSaving, setBannerSaving] = useState(false);
    const [bannerImageUploading, setBannerImageUploading] = useState(false);
    const [bannerError, setBannerError] = useState("");
    const [banners, setBanners] = useState([]);
    const [editingBannerId, setEditingBannerId] = useState(null);
    const [bannerForm, setBannerForm] = useState({
        bannerType: "NOTICE",
        placement: "HOME_HERO",
        title: "",
        description: "",
        imageUrl: "",
        linkUrl: "",
        ctaText: "",
        renderMode: "CONTENT",
        adProvider: "",
        adsenseClient: "",
        adsenseSlot: "",
        priority: 100,
        startAt: "",
        endAt: "",
        targetAudience: "ALL",
        activeYn: true,
    });

    const updateBannerTextField = (field, value, maxLength) => {
        setBannerForm((prev) => ({
            ...prev,
            [field]: String(value || "").slice(0, maxLength),
        }));
    };

    const updateBannerPriority = (value) => {
        const text = String(value ?? "");
        if (!text) {
            setBannerForm((prev) => ({ ...prev, priority: "" }));
            return;
        }
        const parsed = Number(text);
        if (!Number.isFinite(parsed)) return;
        const clamped = Math.min(
            ADMIN_BANNER_LIMITS.priorityMax,
            Math.max(ADMIN_BANNER_LIMITS.priorityMin, Math.trunc(parsed)),
        );
        setBannerForm((prev) => ({ ...prev, priority: String(clamped) }));
    };

    const uploadBannerImageFile = async (event) => {
        const file = event.target.files?.[0];
        event.target.value = "";
        if (!file) return;

        setBannerImageUploading(true);
        try {
            const result = await adminOperationsAdapter.uploadBannerImage(file);
            const imageUrl = String(result?.imageUrl || "").trim();
            if (!imageUrl) {
                notifyError("배너 이미지 업로드 응답을 확인할 수 없습니다.");
                return;
            }
            if (imageUrl.length > ADMIN_BANNER_LIMITS.imageUrl) {
                notifyError("업로드된 이미지 URL이 허용 길이를 초과했습니다.");
                return;
            }
            setBannerForm((prev) => ({ ...prev, imageUrl }));
            notifySuccess("배너 이미지를 업로드했습니다.");
        } catch (err) {
            notifyError(adminOperationsErrorMessage(err, "배너 이미지 업로드에 실패했습니다."));
        } finally {
            setBannerImageUploading(false);
        }
    };

    const filteredModerationItems = useMemo(() => {
        const keyword = String(bulkKeyword || "").trim().toLowerCase();
        return (moderationItems || []).filter((item) => {
            const hidden = Boolean(item.hiddenYn);
            if (bulkHiddenFilter === "HIDDEN" && !hidden) return false;
            if (bulkHiddenFilter === "VISIBLE" && hidden) return false;

            if (!keyword) return true;
            const id = item.id;
            const primary = String(item.primaryText || "").toLowerCase();
            const secondary = String(item.secondaryText || "").toLowerCase();
            return String(id || "").includes(keyword) || primary.includes(keyword) || secondary.includes(keyword);
        });
    }, [bulkHiddenFilter, bulkKeyword, moderationItems]);

    const selectedIdSet = useMemo(() => new Set(selectedIds), [selectedIds]);

    const fetchModerationItems = async (nextTargetType = targetType) => {
        if (!isAdmin) return;
        setModerationLoading(true);
        setModerationError("");
        try {
            const items = await adminOperationsAdapter.fetchModerationItems(nextTargetType);
            setModerationItems(items);
        } catch (err) {
            setModerationItems([]);
            setModerationError(adminOperationsErrorMessage(err, "검토 목록을 불러오지 못했습니다."));
        } finally {
            setModerationLoading(false);
        }
    };

    const fetchAdminBanners = async () => {
        if (!isAdmin) return;
        setBannerLoading(true);
        setBannerError("");
        try {
            const items = await adminOperationsAdapter.fetchBanners();
            setBanners(items);
        } catch (err) {
            setBanners([]);
            setBannerError(adminOperationsErrorMessage(err, "배너 목록을 불러오지 못했습니다."));
        } finally {
            setBannerLoading(false);
        }
    };

    const fetchMemberCandidates = async (keyword) => {
        if (!isAdmin) return;
        const trimmed = String(keyword || "").trim();
        if (!trimmed) {
            setMemberCandidates([]);
            setMemberSearchError("");
            return;
        }
        setMemberSearchLoading(true);
        setMemberSearchError("");
        try {
            const items = await adminOperationsAdapter.fetchMemberCandidates(trimmed);
            setMemberCandidates(items);
        } catch (err) {
            setMemberCandidates([]);
            setMemberSearchError(adminOperationsErrorMessage(err, "회원을 검색하지 못했습니다."));
        } finally {
            setMemberSearchLoading(false);
        }
    };

    // 버그 #5 수정: isAdmin 가드 적용 후에만 API 호출
    useEffect(() => {
        if (!isAdmin) return;
        setSelectedIds([]);
        setBatchResult(null);
        fetchModerationItems();
    }, [isAdmin, targetType]);

    useEffect(() => {
        if (!isAdmin) return undefined;
        const timer = window.setTimeout(() => {
            fetchMemberCandidates(memberKeyword);
        }, 250);
        return () => window.clearTimeout(timer);
    }, [isAdmin, memberKeyword]);

    useEffect(() => {
        if (!isAdmin) return;
        fetchAdminBanners();
    }, [isAdmin]);

    const submitBatchModeration = async (actionType) => {
        const ids = [...new Set(selectedIds)].filter((value) => Number.isFinite(Number(value)) && Number(value) > 0);
        if (!ids.length) {
            notifyError("항목을 하나 이상 선택하세요.");
            return;
        }
        const confirmed = await confirmAction({
            title: `선택한 ${ids.length}건을 ${actionType === "HIDE" ? "숨김" : "공개"} 처리할까요?`,
            description: "선택된 모든 게시글/댓글의 노출 상태가 즉시 변경됩니다.",
            confirmText: actionType === "HIDE" ? "일괄 숨김" : "일괄 공개",
            tone: actionType === "HIDE" ? "danger" : "primary",
        });
        if (!confirmed) return;

        setBatchLoading(true);
        setBatchError("");
        try {
            const data = await adminOperationsAdapter.updateModerationBatch({
                targetType,
                ids,
                hiddenYn: actionType === "HIDE",
                reason,
            });
            setBatchResult(data);
            await fetchModerationItems(targetType);
            setSelectedIds([]);
            notifySuccess(actionType === "HIDE" ? "선택 항목을 숨김 처리했습니다." : "선택 항목을 공개 처리했습니다.");
        } catch (err) {
            const message = adminOperationsErrorMessage(err, "일괄 처리에 실패했습니다.");
            setBatchError(message);
            notifyError(message);
        } finally {
            setBatchLoading(false);
        }
    };

    const toggleSelectId = (id) => {
        const normalized = Number(id);
        if (!Number.isFinite(normalized) || normalized <= 0) return;
        setSelectedIds((prev) =>
            prev.includes(normalized) ? prev.filter((item) => item !== normalized) : [...prev, normalized],
        );
    };

    const selectAllFiltered = () => {
        const allIds = filteredModerationItems.map((item) => item.id).filter((id) => Number.isFinite(id) && id > 0);
        setSelectedIds((prev) => [...new Set([...prev, ...allIds])]);
    };

    const clearSelected = () => setSelectedIds([]);

    const resetBannerForm = () => {
        setEditingBannerId(null);
        setBannerForm({
            bannerType: "NOTICE",
            placement: "HOME_HERO",
            title: "",
            description: "",
            imageUrl: "",
            linkUrl: "",
            ctaText: "",
            renderMode: "CONTENT",
            adProvider: "",
            adsenseClient: "",
            adsenseSlot: "",
            priority: 100,
            startAt: "",
            endAt: "",
            targetAudience: "ALL",
            activeYn: true,
        });
    };

    const submitBannerForm = async () => {
        const title = String(bannerForm.title || "").trim();
        if (!title) {
            notifyError("배너 제목을 입력하세요.");
            return;
        }
        const isAdsense = String(bannerForm.renderMode || "").toUpperCase() === "ADSENSE";
        if (isAdsense) {
            if (!String(bannerForm.adProvider || "").trim()) {
                notifyError("애드센스 모드에서는 광고 제공자를 입력해야 합니다.");
                return;
            }
            if (!String(bannerForm.adsenseClient || "").trim() || !String(bannerForm.adsenseSlot || "").trim()) {
                notifyError("애드센스 클라이언트 ID와 슬롯 ID를 모두 입력해야 합니다.");
                return;
            }
        }
        setBannerSaving(true);
        try {
            await adminOperationsAdapter.saveBanner({ bannerId: editingBannerId, form: bannerForm });
            notifySuccess(editingBannerId ? "배너를 수정했습니다." : "배너를 생성했습니다.");
            await fetchAdminBanners();
            resetBannerForm();
        } catch (err) {
            notifyError(adminOperationsErrorMessage(err, "배너 저장에 실패했습니다."));
        } finally {
            setBannerSaving(false);
        }
    };

    const toggleBannerActive = async (banner) => {
        const bannerId = Number(banner.bannerId || 0);
        if (!bannerId) return;
        const nextActive = !Boolean(banner.activeYn);
        const loadingToast = await notifyLoading("배너 상태를 변경하는 중입니다...");
        try {
            await adminOperationsAdapter.updateBannerActive({ bannerId, activeYn: nextActive });
            await fetchAdminBanners();
            loadingToast.success(nextActive ? "배너를 활성화했습니다." : "배너를 비활성화했습니다.");
        } catch (err) {
            loadingToast.error(adminOperationsErrorMessage(err, "배너 상태 변경에 실패했습니다."));
        }
    };

    const removeBanner = async (banner) => {
        const bannerId = Number(banner.bannerId || 0);
        if (!bannerId) return;
        const confirmed = await confirmAction({
            title: "배너를 삭제할까요?",
            description: "운영 노출 목록에서 즉시 제거됩니다.",
            confirmText: "삭제",
        });
        if (!confirmed) return;
        const loadingToast = await notifyLoading("배너를 삭제하는 중입니다...");
        try {
            await adminOperationsAdapter.deleteBanner(bannerId);
            await fetchAdminBanners();
            if (editingBannerId === bannerId) resetBannerForm();
            loadingToast.success("배너를 삭제했습니다.");
        } catch (err) {
            loadingToast.error(adminOperationsErrorMessage(err, "배너 삭제에 실패했습니다."));
        }
    };

    const startEditBanner = (banner) => {
        const bannerId = Number(banner.bannerId || 0);
        if (!bannerId) return;
        setEditingBannerId(bannerId);
        setBannerForm({
            bannerType: banner.bannerType || "NOTICE",
            placement: banner.placement || "HOME_HERO",
            title: banner.title || "",
            description: banner.description || "",
            imageUrl: banner.imageUrl || "",
            linkUrl: banner.linkUrl || "",
            ctaText: banner.ctaText || "",
            renderMode: banner.renderMode || "CONTENT",
            adProvider: banner.adProvider || "",
            adsenseClient: banner.adsenseClient || "",
            adsenseSlot: banner.adsenseSlot || "",
            priority: Number(banner.priority) || 100,
            startAt: String(banner.startAt || "").slice(0, 16),
            endAt: String(banner.endAt || "").slice(0, 16),
            targetAudience: banner.targetAudience || "ALL",
            activeYn: Boolean(banner.activeYn),
        });
    };

    // 버그 #1 수정: SyntheticEvent가 memberIdOverride로 들어오는 사고 방지 + 숫자/문자열만 override로 수용
    const fetchMemberDetail = async (memberIdOverride) => {
        const candidateOverride =
            typeof memberIdOverride === "number" || typeof memberIdOverride === "string"
                ? memberIdOverride
                : undefined;
        const memberId = Number(candidateOverride ?? memberIdInput);
        if (!Number.isFinite(memberId) || memberId <= 0) {
            notifyError("올바른 회원 ID를 입력하세요.");
            return;
        }

        setMemberLoading(true);
        setMemberError("");
        try {
            const data = await adminOperationsAdapter.fetchMemberDetail(memberId);
            setMemberDetail(data);
        } catch (err) {
            const message = adminOperationsErrorMessage(err, "회원 상세 정보를 불러오지 못했습니다.");
            setMemberError(message);
            setMemberDetail(null);
            notifyError(message);
        } finally {
            setMemberLoading(false);
        }
    };

    const selectCandidate = async (member) => {
        const memberId = member.memberId;
        if (!memberId) {
            notifyError("선택한 회원 정보를 확인할 수 없습니다.");
            return;
        }
        setMemberIdInput(String(memberId));
        setMemberKeyword(`${member.name || ""} (${member.email || ""})`);
        setMemberCandidates([]);
        await fetchMemberDetail(memberId);
    };

    const copyMemberId = async (memberIdValue) => {
        const memberId = Number(memberIdValue);
        if (!Number.isFinite(memberId) || memberId <= 0) {
            notifyError("회원 ID를 확인할 수 없습니다.");
            return;
        }
        try {
            await navigator.clipboard.writeText(String(memberId));
            notifySuccess(`회원 ID #${memberId}를 복사했습니다.`);
        } catch {
            notifyError("회원 ID를 복사하지 못했습니다.");
        }
    };

    if (!isAdmin) {
        return (
            <section className="surface-panel mx-auto max-w-md space-y-4 p-8 text-center">
                <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-rose-500/12 text-rose-600 dark:text-rose-400">
                    <ShieldAlert className="h-6 w-6" />
                </div>
                <h1 className="text-lg font-bold text-ink">관리자 전용 페이지</h1>
                <p className="text-sm text-ink-muted">관리자 또는 마스터 권한이 필요합니다.</p>
            </section>
        );
    }

    const memberInfo = memberDetail?.memberInfo || {};
    const recentBoards = memberDetail?.recentBoards || [];
    const recentComments = memberDetail?.recentComments || [];
    const sanctions = memberDetail?.sanctions || [];
    const receivedReports = memberDetail?.receivedReports || [];
    const madeReports = memberDetail?.madeReports || [];
    const isAdsenseMode = String(bannerForm.renderMode || "").toUpperCase() === "ADSENSE";

    return (
        <AdminWorkspaceShell
            title="관리자 운영 도구"
            description="콘텐츠 일괄 검토, 회원 360 상세 조회, 배너 운영을 탭별로 깔끔하게 처리합니다."
            isMaster={isMaster}
            actions={
                <button
                    type="button"
                    className="btn-secondary"
                    onClick={() => {
                        fetchModerationItems();
                        fetchAdminBanners();
                    }}
                    disabled={moderationLoading || bannerLoading}
                >
                    <RefreshCw className={`h-4 w-4 ${moderationLoading || bannerLoading ? "animate-spin" : ""}`} />
                    새로고침
                </button>
            }
        >
            <div className="flex flex-wrap items-center justify-between gap-3">
                <SegmentedTabs
                    ariaLabel="운영 도구 작업 탭"
                    value={activeTab}
                    onChange={handleTabChange}
                    items={[
                        { value: "moderation", label: "콘텐츠 일괄 검토", icon: EyeOff, count: moderationItems.length },
                        { value: "members", label: "회원 360 상세", icon: UserSearch },
                        { value: "banners", label: "배너 관리", icon: Megaphone, count: banners.length },
                    ]}
                />
                <span className="text-xs font-medium text-ink-subtle">모든 관리자 조치는 감사 로그에 자동 기록됩니다.</span>
            </div>

            {/* Tab 1: 콘텐츠 일괄 검토 */}
            {activeTab === "moderation" && (
                <div className="surface-panel space-y-5 p-5 sm:p-6">
                    <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
                        <div className="flex flex-wrap items-center gap-2">
                            <select className="input-base w-auto" value={targetType} onChange={(e) => setTargetType(e.target.value)}>
                                <option value="BOARD">게시글</option>
                                <option value="COMMENT">댓글</option>
                            </select>
                            <select className="input-base w-auto" value={bulkHiddenFilter} onChange={(e) => setBulkHiddenFilter(e.target.value)}>
                                <option value="ALL">전체 상태</option>
                                <option value="VISIBLE">공개 항목만</option>
                                <option value="HIDDEN">숨김 항목만</option>
                            </select>
                            <div className="relative min-w-[220px] flex-1 sm:flex-none">
                                <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-subtle" />
                                <input
                                    className="input-base pl-9"
                                    value={bulkKeyword}
                                    onChange={(e) => setBulkKeyword(e.target.value)}
                                    placeholder="ID, 제목, 내용, 작성자 검색"
                                />
                            </div>
                        </div>

                        <div className="flex flex-wrap items-center gap-2">
                            <button
                                type="button"
                                className="btn-secondary py-2 text-xs"
                                onClick={selectAllFiltered}
                                disabled={!filteredModerationItems.length}
                            >
                                필터 결과 전체 선택
                            </button>
                            <button
                                type="button"
                                className="btn-secondary py-2 text-xs"
                                onClick={clearSelected}
                                disabled={!selectedIds.length}
                            >
                                선택 해제 ({selectedIds.length})
                            </button>
                        </div>
                    </div>

                    {moderationLoading ? (
                        <div className="space-y-2.5">
                            {[0, 1, 2, 3].map((idx) => <SkeletonBlock key={idx} className="h-16" />)}
                        </div>
                    ) : moderationError ? (
                        <div role="alert" className="rounded-xl border border-rose-500/25 bg-rose-500/10 px-4 py-3 text-sm font-semibold text-rose-700 dark:text-rose-300">
                            {moderationError}
                        </div>
                    ) : !filteredModerationItems.length ? (
                        <PlatformEmptyState
                            compact
                            icon={EyeOff}
                            title="조건에 맞는 항목이 없습니다"
                            description="검색어 또는 상태 필터를 변경해 보세요."
                        />
                    ) : (
                        <div className="max-h-[420px] space-y-2 overflow-auto pr-1">
                            {filteredModerationItems.map((item, idx) => {
                                const id = item.id;
                                if (!id) return null;
                                const checked = selectedIdSet.has(id);
                                const hidden = Boolean(item.hiddenYn);
                                return (
                                    <label
                                        key={`${targetType}-${id}-${idx}`}
                                        className={`flex cursor-pointer items-start justify-between gap-3 rounded-xl border px-4 py-3 transition ${
                                            checked
                                                ? "border-primary-500/45 bg-primary-500/8"
                                                : "border-line bg-control/35 hover:border-line-strong hover:bg-control/60"
                                        }`}
                                    >
                                        <div className="flex min-w-0 items-start gap-3">
                                            <input
                                                type="checkbox"
                                                checked={checked}
                                                onChange={() => toggleSelectId(id)}
                                                className="mt-1 h-4 w-4 rounded border-line text-primary-600"
                                            />
                                            <div className="min-w-0">
                                                <div className="truncate text-sm font-semibold text-ink">
                                                    <span className="mr-1.5 font-bold tabular-nums text-ink-subtle">#{id}</span>
                                                    {item.primaryText}
                                                </div>
                                                <div className="mt-0.5 truncate text-xs text-ink-muted">{item.secondaryText}</div>
                                            </div>
                                        </div>
                                        <StatusBadge tone={hidden ? "rose" : "emerald"}>
                                            {hidden ? "숨김" : "공개"}
                                        </StatusBadge>
                                    </label>
                                );
                            })}
                        </div>
                    )}

                    {/* 하단 일괄 실행 바 */}
                    <div className="flex flex-col gap-3 rounded-xl border border-line bg-control/60 p-4 lg:flex-row lg:items-center">
                        <input
                            className="input-base flex-1 bg-surface"
                            value={reason}
                            onChange={(e) => setReason(e.target.value.slice(0, ADMIN_MODERATION_REASON_MAX_LENGTH))}
                            placeholder="처리 사유 입력 (선택, 최대 500자)"
                            maxLength={ADMIN_MODERATION_REASON_MAX_LENGTH}
                        />
                        <div className="flex shrink-0 flex-wrap gap-2">
                            <button
                                type="button"
                                className="btn-primary bg-rose-600 hover:bg-rose-700"
                                disabled={batchLoading || !selectedIds.length}
                                onClick={() => submitBatchModeration("HIDE")}
                            >
                                {batchLoading ? <RefreshCw className="h-4 w-4 animate-spin" /> : <EyeOff className="h-4 w-4" />}
                                선택 숨김 ({selectedIds.length})
                            </button>
                            <button
                                type="button"
                                className="btn-secondary"
                                disabled={batchLoading || !selectedIds.length}
                                onClick={() => submitBatchModeration("RECOVER")}
                            >
                                {batchLoading ? <RefreshCw className="h-4 w-4 animate-spin" /> : <RotateCcw className="h-4 w-4" />}
                                선택 복구
                            </button>
                        </div>
                    </div>

                    {batchError ? (
                        <div role="alert" className="rounded-xl border border-rose-500/25 bg-rose-500/10 px-4 py-3 text-sm font-semibold text-rose-700 dark:text-rose-300">
                            {batchError}
                        </div>
                    ) : null}

                    {batchResult ? (
                        <div className="grid grid-cols-3 gap-3 rounded-xl border border-line bg-control/40 p-4 text-sm">
                            <div>
                                <div className="text-xs text-ink-muted">요청</div>
                                <div className="mt-0.5 text-lg font-bold tabular-nums text-ink">{batchResult.totalRequested}건</div>
                            </div>
                            <div>
                                <div className="text-xs text-ink-muted">처리 완료</div>
                                <div className="mt-0.5 text-lg font-bold tabular-nums text-emerald-600 dark:text-emerald-400">{batchResult.processedCount}건</div>
                            </div>
                            <div>
                                <div className="text-xs text-ink-muted">실패 ID</div>
                                <div className="mt-0.5 text-sm font-semibold text-ink">{(batchResult.failedIds || []).join(", ") || "없음"}</div>
                            </div>
                        </div>
                    ) : null}
                </div>
            )}

            {/* Tab 2: 회원 360 상세 */}
            {activeTab === "members" && (
                <div className="space-y-5">
                    <div className="surface-panel space-y-4 p-5 sm:p-6">
                        <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
                            <div className="space-y-2">
                                <label className="text-xs font-semibold text-ink-muted">이름 또는 이메일로 검색</label>
                                <div className="relative">
                                    <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-subtle" />
                                    <input
                                        className="input-base pl-9"
                                        value={memberKeyword}
                                        onChange={(e) => setMemberKeyword(e.target.value.slice(0, MEMBER_SEARCH_KEYWORD_MAX_LENGTH))}
                                        maxLength={MEMBER_SEARCH_KEYWORD_MAX_LENGTH}
                                        placeholder="이름 또는 이메일 입력"
                                    />
                                </div>
                                <p className="text-right text-[11px] text-ink-subtle">
                                    검색어 {memberKeyword.length}/{MEMBER_SEARCH_KEYWORD_MAX_LENGTH}자
                                </p>
                            </div>

                            <form
                                className="space-y-2"
                                onSubmit={(e) => {
                                    e.preventDefault();
                                    fetchMemberDetail();
                                }}
                            >
                                <label className="text-xs font-semibold text-ink-muted">회원 ID 직접 조회</label>
                                <div className="flex gap-2">
                                    <input
                                        className="input-base flex-1"
                                        inputMode="numeric"
                                        value={memberIdInput}
                                        onChange={(e) => setMemberIdInput(e.target.value)}
                                        placeholder="숫자 회원 ID 입력 (예: 12)"
                                    />
                                    {/* 버그 #1 해결: () => fetchMemberDetail()로 이벤트 객체 전달 차단 */}
                                    <button
                                        type="submit"
                                        className="btn-primary shrink-0"
                                        disabled={memberLoading}
                                        aria-busy={memberLoading}
                                    >
                                        {memberLoading ? <RefreshCw className="h-4 w-4 animate-spin" /> : <UserSearch className="h-4 w-4" />}
                                        조회
                                    </button>
                                </div>
                            </form>
                        </div>

                        {memberSearchLoading ? (
                            <p className="text-xs font-medium text-ink-muted">회원을 검색하는 중입니다...</p>
                        ) : null}
                        {memberSearchError ? (
                            <div role="alert" className="rounded-xl border border-rose-500/25 bg-rose-500/10 px-4 py-2.5 text-xs font-semibold text-rose-700 dark:text-rose-300">
                                {memberSearchError}
                            </div>
                        ) : null}
                        {memberCandidates.length ? (
                            <div className="grid max-h-48 grid-cols-1 gap-2 overflow-auto sm:grid-cols-2 lg:grid-cols-3">
                                {memberCandidates.map((member) => (
                                    <button
                                        key={member.memberId}
                                        type="button"
                                        onClick={() => selectCandidate(member)}
                                        className="rounded-xl border border-line bg-control/45 px-3.5 py-2.5 text-left transition hover:border-primary-500/40 hover:bg-control"
                                    >
                                        <div className="truncate text-xs font-bold text-ink">{member.name || "(이름 없음)"}</div>
                                        <div className="truncate text-[11px] text-ink-muted">{member.email || "-"} · #{member.memberId}</div>
                                    </button>
                                ))}
                            </div>
                        ) : String(memberKeyword || "").trim() && !memberSearchLoading && !memberDetail ? (
                            <p className="text-xs text-ink-muted">검색 결과가 없습니다.</p>
                        ) : null}

                        {memberError ? (
                            <div role="alert" className="rounded-xl border border-rose-500/25 bg-rose-500/10 px-4 py-3 text-sm font-semibold text-rose-700 dark:text-rose-300">
                                {memberError}
                            </div>
                        ) : null}
                    </div>

                    {memberLoading ? (
                        <div className="grid grid-cols-1 gap-5 xl:grid-cols-3">
                            <SkeletonBlock className="h-64" />
                            <SkeletonBlock className="h-64 xl:col-span-2" />
                        </div>
                    ) : memberDetail ? (
                        <div className="grid grid-cols-1 gap-5 xl:grid-cols-3">
                            <div className="surface-panel space-y-3 p-5 sm:p-6">
                                <div className="flex items-center justify-between gap-2">
                                    <h3 className="text-base font-bold text-ink">기본 정보</h3>
                                    {memberInfo.memberId ? (
                                        <button
                                            type="button"
                                            onClick={() => copyMemberId(memberInfo.memberId)}
                                            className="inline-flex items-center gap-1 rounded-lg border border-line bg-control px-2.5 py-1 text-[11px] font-semibold text-ink-muted transition hover:text-ink"
                                        >
                                            <ClipboardList className="h-3.5 w-3.5" />
                                            ID 복사
                                        </button>
                                    ) : null}
                                </div>
                                <dl className="divide-y divide-line/70 text-sm">
                                    {[
                                        ["회원 ID", `#${memberInfo.memberId || "-"}`],
                                        ["이름", memberInfo.name || "-"],
                                        ["이메일", memberInfo.email || "-"],
                                        ["상태", memberInfo.memberStatusLabel || "-"],
                                        ["권한", (memberInfo.roleLabels || []).join(", ") || "-"],
                                        ["포인트", `${Number(memberInfo.point || 0).toLocaleString()}P`],
                                        ["게시글 / 댓글", `${memberInfo.boardCount || 0} / ${memberInfo.commentCount || 0}`],
                                    ].map(([k, v]) => (
                                        <div key={k} className="flex items-center justify-between gap-3 py-2.5">
                                            <dt className="text-xs font-medium text-ink-muted">{k}</dt>
                                            <dd className="truncate text-right text-xs font-bold text-ink">{v}</dd>
                                        </div>
                                    ))}
                                </dl>
                            </div>

                            <div className="surface-panel space-y-4 p-5 sm:p-6 xl:col-span-2">
                                <h3 className="text-base font-bold text-ink">최근 게시글 / 댓글</h3>
                                <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
                                    <div className="rounded-xl border border-line bg-control/35 p-4">
                                        <div className="mb-2.5 text-xs font-semibold text-ink-muted">최근 게시글 ({recentBoards.length})</div>
                                        {!recentBoards.length ? (
                                            <p className="text-xs text-ink-subtle">작성한 게시글이 없습니다.</p>
                                        ) : (
                                            <ul className="space-y-2 text-xs">
                                                {recentBoards.map((board) => (
                                                    <li key={board.boardId} className="flex items-center justify-between gap-2">
                                                        <span className="truncate text-ink">#{board.boardId} {board.title}</span>
                                                        <StatusBadge tone={board.hiddenYn ? "rose" : "emerald"}>{board.hiddenYn ? "숨김" : "공개"}</StatusBadge>
                                                    </li>
                                                ))}
                                            </ul>
                                        )}
                                    </div>
                                    <div className="rounded-xl border border-line bg-control/35 p-4">
                                        <div className="mb-2.5 text-xs font-semibold text-ink-muted">최근 댓글 ({recentComments.length})</div>
                                        {!recentComments.length ? (
                                            <p className="text-xs text-ink-subtle">작성한 댓글이 없습니다.</p>
                                        ) : (
                                            <ul className="space-y-2 text-xs">
                                                {recentComments.map((comment) => (
                                                    <li key={comment.commentId} className="flex items-center justify-between gap-2">
                                                        <span className="truncate text-ink">#{comment.commentId} {comment.contents}</span>
                                                        <StatusBadge tone={comment.hiddenYn ? "rose" : "emerald"}>{comment.hiddenYn ? "숨김" : "공개"}</StatusBadge>
                                                    </li>
                                                ))}
                                            </ul>
                                        )}
                                    </div>
                                </div>

                                <div className="grid grid-cols-1 gap-4 pt-2 lg:grid-cols-3">
                                    <div className="rounded-xl border border-line bg-control/35 p-4">
                                        <div className="mb-2 text-xs font-semibold text-ink-muted">제재 이력 ({sanctions.length})</div>
                                        {!sanctions.length ? <p className="text-xs text-ink-subtle">없음</p> : (
                                            <ul className="space-y-1.5 text-xs text-ink">
                                                {sanctions.map((item) => (
                                                    <li key={item.sanctionId} className="flex items-center justify-between gap-2">
                                                        <span>#{item.sanctionId}</span>
                                                        <StatusBadge tone={item.sanctionStatus === "ACTIVE" ? "rose" : "neutral"}>{item.sanctionStatusLabel}</StatusBadge>
                                                    </li>
                                                ))}
                                            </ul>
                                        )}
                                    </div>
                                    <div className="rounded-xl border border-line bg-control/35 p-4">
                                        <div className="mb-2 text-xs font-semibold text-ink-muted">받은 신고 ({receivedReports.length})</div>
                                        {!receivedReports.length ? <p className="text-xs text-ink-subtle">없음</p> : (
                                            <ul className="space-y-1.5 text-xs text-ink">
                                                {receivedReports.map((item) => (
                                                    <li key={item.reportId} className="flex items-center justify-between gap-2">
                                                        <span>#{item.reportId}</span>
                                                        <StatusBadge tone="amber">{item.reportStatusLabel}</StatusBadge>
                                                    </li>
                                                ))}
                                            </ul>
                                        )}
                                    </div>
                                    <div className="rounded-xl border border-line bg-control/35 p-4">
                                        <div className="mb-2 text-xs font-semibold text-ink-muted">작성한 신고 ({madeReports.length})</div>
                                        {!madeReports.length ? <p className="text-xs text-ink-subtle">없음</p> : (
                                            <ul className="space-y-1.5 text-xs text-ink">
                                                {madeReports.map((item) => (
                                                    <li key={item.reportId} className="flex items-center justify-between gap-2">
                                                        <span>#{item.reportId}</span>
                                                        <StatusBadge tone="neutral">{item.reportStatusLabel}</StatusBadge>
                                                    </li>
                                                ))}
                                            </ul>
                                        )}
                                    </div>
                                </div>
                            </div>
                        </div>
                    ) : (
                        <PlatformEmptyState
                            icon={UserSearch}
                            title="조회할 회원을 선택하거나 ID를 입력하세요"
                            description="프로필, 게시글/댓글, 제재 및 신고 이력을 한눈에 확인할 수 있습니다."
                        />
                    )}
                </div>
            )}

            {/* Tab 3: 배너 관리 */}
            {activeTab === "banners" && (
                <div className="grid grid-cols-1 gap-5 xl:grid-cols-[minmax(0,1.05fr)_minmax(0,0.95fr)]">
                    {/* 좌측: 배너 작성 / 수정 폼 */}
                    <div className="surface-panel space-y-5 p-5 sm:p-6">
                        <div className="flex items-center justify-between gap-2">
                            <div>
                                <h2 className="text-base font-bold text-ink">
                                    {editingBannerId ? `배너 수정 (#${editingBannerId})` : "새 배너 등록"}
                                </h2>
                                <p className="text-xs text-ink-muted">노출 위치와 렌더링 모드를 선택하고 실시간으로 반영합니다.</p>
                            </div>
                            {editingBannerId ? (
                                <button type="button" className="btn-secondary py-1.5 text-xs" onClick={resetBannerForm}>
                                    새 배너로 전환
                                </button>
                            ) : null}
                        </div>

                        <label className={`flex min-h-11 cursor-pointer items-center justify-center gap-2 rounded-xl border border-dashed border-line-strong bg-control/60 px-4 py-3 text-xs font-bold text-ink transition hover:bg-control ${bannerImageUploading ? "opacity-60" : ""}`}>
                            {bannerImageUploading ? <RefreshCw className="h-4 w-4 animate-spin" /> : <UploadCloud className="h-4 w-4 text-primary-600 dark:text-primary-400" />}
                            <span>{bannerImageUploading ? "배너 이미지 업로드 중..." : "내 기기에서 배너 이미지 업로드"}</span>
                            <input
                                type="file"
                                className="sr-only"
                                accept="image/jpeg,image/png,image/gif,image/webp,image/bmp"
                                disabled={bannerImageUploading || bannerSaving}
                                onChange={uploadBannerImageFile}
                                data-banner-image-upload="true"
                            />
                        </label>

                        <div className="grid grid-cols-1 gap-3.5 sm:grid-cols-2">
                            <label className="space-y-1">
                                <span className="text-xs font-semibold text-ink-muted">배너 유형</span>
                                <select className="input-base" value={bannerForm.bannerType} onChange={(e) => setBannerForm((prev) => ({ ...prev, bannerType: e.target.value }))}>
                                    <option value="NOTICE">공지</option>
                                    <option value="AD">광고</option>
                                </select>
                            </label>
                            {/* 버그 #4 해결: 누락되어 있던 노출 위치(placement) 드롭다운 추가 */}
                            <label className="space-y-1">
                                <span className="text-xs font-semibold text-ink-muted">노출 위치</span>
                                <select className="input-base" value={bannerForm.placement} onChange={(e) => setBannerForm((prev) => ({ ...prev, placement: e.target.value }))}>
                                    {BANNER_PLACEMENTS.map((opt) => (
                                        <option key={opt.value} value={opt.value}>{opt.label}</option>
                                    ))}
                                </select>
                            </label>
                            <label className="space-y-1">
                                <span className="text-xs font-semibold text-ink-muted">렌더링 모드</span>
                                <select className="input-base" value={bannerForm.renderMode} onChange={(e) => setBannerForm((prev) => ({ ...prev, renderMode: e.target.value }))}>
                                    <option value="CONTENT">콘텐츠 배너</option>
                                    <option value="ADSENSE">애드센스 광고</option>
                                </select>
                            </label>
                            <label className="space-y-1">
                                <span className="text-xs font-semibold text-ink-muted">노출 대상</span>
                                <select className="input-base" value={bannerForm.targetAudience} onChange={(e) => setBannerForm((prev) => ({ ...prev, targetAudience: e.target.value }))}>
                                    <option value="ALL">전체</option>
                                    <option value="GUEST">방문자</option>
                                    <option value="USER">회원</option>
                                    <option value="ADMIN">관리자</option>
                                </select>
                            </label>

                            <label className="space-y-1 sm:col-span-2">
                                <span className="text-xs font-semibold text-ink-muted">배너 제목 (필수)</span>
                                <input
                                    className="input-base"
                                    value={bannerForm.title}
                                    onChange={(e) => updateBannerTextField("title", e.target.value, ADMIN_BANNER_LIMITS.title)}
                                    maxLength={ADMIN_BANNER_LIMITS.title}
                                    placeholder="배너 제목을 입력하세요"
                                />
                            </label>

                            <label className="space-y-1 sm:col-span-2">
                                <span className="text-xs font-semibold text-ink-muted">배너 설명</span>
                                <textarea
                                    className="input-base min-h-[80px]"
                                    value={bannerForm.description}
                                    onChange={(e) => updateBannerTextField("description", e.target.value, ADMIN_BANNER_LIMITS.description)}
                                    maxLength={ADMIN_BANNER_LIMITS.description}
                                    placeholder="배너 보조 설명 (선택)"
                                />
                            </label>

                            <label className="space-y-1 sm:col-span-2">
                                <span className="text-xs font-semibold text-ink-muted">이미지 URL (선택)</span>
                                <input
                                    className="input-base"
                                    value={bannerForm.imageUrl}
                                    onChange={(e) => updateBannerTextField("imageUrl", e.target.value, ADMIN_BANNER_LIMITS.imageUrl)}
                                    maxLength={ADMIN_BANNER_LIMITS.imageUrl}
                                    placeholder="https://... 또는 업로드 자동 입력"
                                />
                            </label>

                            <label className="space-y-1">
                                <span className="text-xs font-semibold text-ink-muted">연결 URL (선택)</span>
                                <input
                                    className="input-base"
                                    value={bannerForm.linkUrl}
                                    onChange={(e) => updateBannerTextField("linkUrl", e.target.value, ADMIN_BANNER_LIMITS.linkUrl)}
                                    maxLength={ADMIN_BANNER_LIMITS.linkUrl}
                                    placeholder="/app/boards/FREE_BOARD"
                                />
                            </label>
                            <label className="space-y-1">
                                <span className="text-xs font-semibold text-ink-muted">버튼 문구 (선택)</span>
                                <input
                                    className="input-base"
                                    value={bannerForm.ctaText}
                                    onChange={(e) => updateBannerTextField("ctaText", e.target.value, ADMIN_BANNER_LIMITS.ctaText)}
                                    maxLength={ADMIN_BANNER_LIMITS.ctaText}
                                    placeholder="자세히 보기"
                                />
                            </label>

                            {/* 버그 #4 해결: 애드센스 모드일 때만 관련 3개 필드 조건부 노출 */}
                            {isAdsenseMode && (
                                <div className="grid grid-cols-1 gap-3 rounded-xl border border-amber-500/25 bg-amber-500/8 p-3.5 sm:col-span-2 sm:grid-cols-3">
                                    <label className="space-y-1">
                                        <span className="text-[11px] font-semibold text-ink-muted">광고 제공자</span>
                                        <input
                                            className="input-base bg-surface"
                                            value={bannerForm.adProvider}
                                            onChange={(e) => updateBannerTextField("adProvider", e.target.value, ADMIN_BANNER_LIMITS.adProvider)}
                                            maxLength={ADMIN_BANNER_LIMITS.adProvider}
                                            placeholder="ADSENSE"
                                        />
                                    </label>
                                    <label className="space-y-1">
                                        <span className="text-[11px] font-semibold text-ink-muted">애드센스 클라이언트</span>
                                        <input
                                            className="input-base bg-surface"
                                            value={bannerForm.adsenseClient}
                                            onChange={(e) => updateBannerTextField("adsenseClient", e.target.value, ADMIN_BANNER_LIMITS.adsenseClient)}
                                            maxLength={ADMIN_BANNER_LIMITS.adsenseClient}
                                            placeholder="ca-pub-..."
                                        />
                                    </label>
                                    <label className="space-y-1">
                                        <span className="text-[11px] font-semibold text-ink-muted">애드센스 슬롯 ID</span>
                                        <input
                                            className="input-base bg-surface"
                                            value={bannerForm.adsenseSlot}
                                            onChange={(e) => updateBannerTextField("adsenseSlot", e.target.value, ADMIN_BANNER_LIMITS.adsenseSlot)}
                                            maxLength={ADMIN_BANNER_LIMITS.adsenseSlot}
                                            placeholder="슬롯 ID"
                                        />
                                    </label>
                                </div>
                            )}

                            <label className="space-y-1">
                                <span className="text-xs font-semibold text-ink-muted">우선순위 (0–1000)</span>
                                <input
                                    className="input-base"
                                    type="number"
                                    min={ADMIN_BANNER_LIMITS.priorityMin}
                                    max={ADMIN_BANNER_LIMITS.priorityMax}
                                    value={bannerForm.priority}
                                    onChange={(e) => updateBannerPriority(e.target.value)}
                                />
                            </label>
                            <div className="flex items-end pb-2">
                                <label className="inline-flex cursor-pointer items-center gap-2 text-sm font-semibold text-ink">
                                    <input
                                        type="checkbox"
                                        checked={bannerForm.activeYn}
                                        onChange={(e) => setBannerForm((prev) => ({ ...prev, activeYn: e.target.checked }))}
                                        className="h-4 w-4 rounded border-line text-primary-600"
                                    />
                                    즉시 노출 활성화
                                </label>
                            </div>
                            <label className="space-y-1">
                                <span className="text-xs font-semibold text-ink-muted">노출 시작 시각</span>
                                <input className="input-base" type="datetime-local" value={bannerForm.startAt} onChange={(e) => setBannerForm((prev) => ({ ...prev, startAt: e.target.value }))} />
                            </label>
                            <label className="space-y-1">
                                <span className="text-xs font-semibold text-ink-muted">노출 종료 시각</span>
                                <input className="input-base" type="datetime-local" value={bannerForm.endAt} onChange={(e) => setBannerForm((prev) => ({ ...prev, endAt: e.target.value }))} />
                            </label>
                        </div>

                        <div className="flex flex-wrap gap-2 pt-1">
                            <button
                                type="button"
                                className="btn-primary"
                                onClick={submitBannerForm}
                                disabled={bannerSaving || bannerImageUploading}
                                aria-busy={bannerSaving || bannerImageUploading}
                                data-busy-indicator="true"
                            >
                                {bannerSaving ? "저장 중..." : editingBannerId ? "배너 수정 저장" : "배너 생성"}
                            </button>
                            {editingBannerId ? (
                                <button type="button" className="btn-secondary" onClick={resetBannerForm} disabled={bannerSaving}>
                                    수정 취소
                                </button>
                            ) : null}
                        </div>
                    </div>

                    {/* 우측: 등록된 배너 목록 */}
                    <div className="surface-panel space-y-4 p-5 sm:p-6">
                        <div className="flex items-center justify-between gap-2">
                            <div className="flex items-center gap-2">
                                <h2 className="text-base font-bold text-ink">등록된 배너</h2>
                                <StatusBadge tone="neutral">{banners.length}</StatusBadge>
                            </div>
                            <button
                                type="button"
                                className="btn-secondary py-1.5 text-xs"
                                onClick={fetchAdminBanners}
                                disabled={bannerLoading}
                                aria-busy={bannerLoading}
                                data-busy-indicator="true"
                            >
                                {bannerLoading ? "불러오는 중..." : "새로고침"}
                            </button>
                        </div>

                        {bannerError ? (
                            <div role="alert" className="rounded-xl border border-rose-500/25 bg-rose-500/10 px-4 py-3 text-sm font-semibold text-rose-700 dark:text-rose-300">
                                {bannerError}
                            </div>
                        ) : null}

                        {bannerLoading ? (
                            <div className="space-y-2.5">
                                {[0, 1, 2].map((idx) => <SkeletonBlock key={idx} className="h-24" />)}
                            </div>
                        ) : !banners.length ? (
                            <PlatformEmptyState
                                compact
                                icon={Megaphone}
                                title="등록된 배너가 없습니다"
                                description="왼쪽 폼에서 첫 번째 공지 또는 홍보 배너를 등록해 보세요."
                            />
                        ) : (
                            <div className="max-h-[640px] space-y-2.5 overflow-auto pr-1">
                                {banners.map((banner, idx) => {
                                    const bannerId = Number(banner.bannerId || 0);
                                    const activeYn = Boolean(banner.activeYn);
                                    const selected = editingBannerId === bannerId;
                                    return (
                                        <div
                                            key={bannerId || `banner-${idx}`}
                                            onClick={() => startEditBanner(banner)}
                                            className={`cursor-pointer rounded-xl border p-4 transition ${
                                                selected
                                                    ? "border-primary-500/50 bg-primary-500/8"
                                                    : "border-line bg-control/35 hover:border-line-strong"
                                            }`}
                                        >
                                            <div className="flex items-start justify-between gap-3">
                                                <div className="min-w-0">
                                                    <div className="truncate text-sm font-bold text-ink">
                                                        <span className="mr-1.5 tabular-nums text-ink-subtle">#{bannerId}</span>
                                                        {banner.title || "-"}
                                                    </div>
                                                    <div className="mt-1 flex flex-wrap items-center gap-1.5 text-[11px] text-ink-muted">
                                                        <span>{banner.bannerTypeLabel || "-"}</span>
                                                        <span>·</span>
                                                        <span>{banner.placement || "HOME_HERO"}</span>
                                                        <span>·</span>
                                                        <span>{banner.renderModeLabel || "-"}</span>
                                                        <span>·</span>
                                                        <span>{banner.targetAudienceLabel || "-"}</span>
                                                        <span>·</span>
                                                        <span>우선순위 {banner.priority || 0}</span>
                                                    </div>
                                                </div>
                                                <StatusBadge tone={activeYn ? "emerald" : "neutral"} dot>
                                                    {activeYn ? "활성" : "비활성"}
                                                </StatusBadge>
                                            </div>
                                            {banner.description ? (
                                                <p className="mt-2 line-clamp-2 text-xs text-ink-muted">{banner.description}</p>
                                            ) : null}
                                            <div className="mt-3 flex flex-wrap gap-2">
                                                <button
                                                    type="button"
                                                    className="btn-secondary py-1.5 text-xs"
                                                    onClick={(e) => {
                                                        e.stopPropagation();
                                                        startEditBanner(banner);
                                                    }}
                                                >
                                                    수정
                                                </button>
                                                <button
                                                    type="button"
                                                    className="btn-secondary py-1.5 text-xs"
                                                    onClick={(e) => {
                                                        e.stopPropagation();
                                                        toggleBannerActive(banner);
                                                    }}
                                                >
                                                    {activeYn ? "비활성화" : "활성화"}
                                                </button>
                                                <button
                                                    type="button"
                                                    className="inline-flex items-center gap-1 rounded-xl border border-rose-500/25 bg-rose-500/10 px-3 py-1.5 text-xs font-semibold text-rose-700 transition hover:bg-rose-500/15 dark:text-rose-300"
                                                    onClick={(e) => {
                                                        e.stopPropagation();
                                                        removeBanner(banner);
                                                    }}
                                                >
                                                    <Trash2 className="h-3.5 w-3.5" />
                                                    삭제
                                                </button>
                                            </div>
                                        </div>
                                    );
                                })}
                            </div>
                        )}
                    </div>
                </div>
            )}
        </AdminWorkspaceShell>
    );
};

export default AdminOperations;
