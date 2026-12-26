import { useEffect, useId, useMemo, useRef, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import {
    Activity,
    AlertTriangle,
    ArrowRight,
    BellRing,
    ClipboardList,
    Download,
    Eye,
    EyeOff,
    Flag,
    History,
    MessageSquare,
    PlusCircle,
    RefreshCw,
    RotateCcw,
    Save,
    ScrollText,
    Settings,
    ShieldAlert,
    UserCog,
    Users,
    UserX,
    X,
} from "lucide-react";
import {
    ADMIN_ANOMALY_TEXT_LIMITS,
    MEMBER_SEARCH_KEYWORD_MAX_LENGTH,
    adminAnomaliesAdapter,
    adminAnomaliesErrorMessage,
} from "../../adapters/adminAnomaliesAdapter.js";
import { useAuth } from "../../contexts/AuthContext.jsx";
import { hasRole, isAdminUser } from "../../utils/authorization.js";
import { logClientError } from "../../utils/clientDiagnostics.js";
import { notify, notifyError, notifyLoading, notifySuccess } from "../../utils/toast.js";
import { promptAction } from "../../common/promptAction.jsx";
import { AdminWorkspaceShell } from "../../components/admin/AdminWorkspaceShell.jsx";
import {
    ActionFormModal,
    KpiStatCard,
    PlatformEmptyState,
    SegmentedTabs,
    SkeletonBlock,
    SlideOverDrawer,
    StatusBadge,
} from "../../components/ui/PlatformPrimitives.jsx";

const toNumber = (value) => {
    const parsed = Number(value);
    return Number.isNaN(parsed) || !Number.isFinite(parsed) ? 0 : parsed;
};

const getMemberIdValue = (member) => {
    const raw =
        member?.memberId ??
        member?.member_id ??
        member?.id ??
        member?.memberNo ??
        member?.member_no ??
        member?.member?.memberId ??
        member?.member?.member_id ??
        null;
    const parsed = Number(raw);
    return Number.isFinite(parsed) && parsed > 0 ? parsed : null;
};

const getBoardIdValue = (board) => board?.boardId ?? board?.board_id ?? null;
const getCommentIdValue = (comment) => comment?.commentId ?? comment?.comment_id ?? null;
const getBoardCreatorValue = (board) => board?.boardCreator ?? board?.board_creator ?? "";
const getWriterNameValue = (comment) => comment?.writerName ?? comment?.writer_name ?? "";
const getHiddenYnValue = (target) => {
    const value = target?.hiddenYn ?? target?.hidden_yn;
    return value === "Y" || value === true || value === "true";
};
const toHiddenYnBoolean = (value) => {
    if (value === "Y" || value === true) return true;
    if (value === "N" || value === false) return false;
    return null;
};

const parseJsonSafe = (value) => {
    if (!value) return null;
    if (typeof value === "object") return value;
    try {
        return JSON.parse(value);
    } catch {
        return null;
    }
};

const parseReleaseRequestFromMessage = (message) => {
    const text = String(message || "");
    const sanctionMatch = text.match(/sanctionId\s*=\s*(\d+)/i);
    const memberMatch = text.match(/member\s*=\s*([^,]+)/i);
    const requestReasonMatch = text.match(/requestReason\s*=\s*(.+)$/i);
    const sanctionReasonMatch = text.match(/sanctionReason\s*=\s*([^,]+)/i);
    return {
        sanctionId: sanctionMatch ? Number(sanctionMatch[1]) : null,
        memberEmail: memberMatch ? memberMatch[1].trim() : "",
        requestReason: requestReasonMatch ? requestReasonMatch[1].trim() : "",
        sanctionReason: sanctionReasonMatch ? sanctionReasonMatch[1].trim() : "",
    };
};

const STATUS_OPTIONS = ["ALL", "NEW", "REVIEWING", "RESOLVED", "FALSE_POSITIVE"];
const EDITABLE_STATUS_OPTIONS = ["NEW", "REVIEWING", "RESOLVED", "FALSE_POSITIVE"];
const REPORT_STATUS_OPTIONS = ["ALL", "OPEN", "IN_REVIEW", "RESOLVED", "REJECTED"];
const SANCTION_STATUS_OPTIONS = ["ALL", "ACTIVE", "RELEASED"];
const AUDIT_TYPE_OPTIONS = ["ALL", "ROLE", "REPORT", "MODERATION", "SANCTION", "ANOMALY", "BANNER"];

const INCIDENT_STATUS_LABELS = {
    ALL: "전체",
    NEW: "신규",
    REVIEWING: "검토 중",
    RESOLVED: "해결",
    FALSE_POSITIVE: "오탐",
};
const REPORT_STATUS_LABELS = {
    ALL: "전체",
    OPEN: "접수",
    IN_REVIEW: "검토 중",
    RESOLVED: "해결",
    REJECTED: "반려",
};
const SANCTION_STATUS_LABELS = {
    ALL: "전체",
    ACTIVE: "진행 중",
    RELEASED: "해제됨",
};
const AUDIT_TYPE_LABELS = {
    ALL: "전체",
    ROLE: "권한",
    REPORT: "신고",
    MODERATION: "검토",
    SANCTION: "제재",
    ANOMALY: "이상징후",
    BANNER: "배너",
};
const TARGET_TYPE_LABELS = {
    BOARD: "게시글",
    COMMENT: "댓글",
};
const ROLE_LABELS = {
    ROLE_MASTER: "마스터",
    ROLE_ADMIN: "관리자",
    ROLE_USER: "회원",
};
const MEMBER_STATUS_LABELS = {
    ACTIVE: "활성",
    DORMANT: "휴면",
    WITHDRAWN: "탈퇴",
    BANNED: "차단",
};

const labelOf = (labels, value, fallback = "-") => labels?.[value] || value || fallback;
const roleLabelOf = (role) => ROLE_LABELS[role] || "알 수 없는 권한";
const roleListLabelOf = (roles) => {
    if (Array.isArray(roles)) {
        const labels = roles.map((role) => roleLabelOf(String(role || "").trim())).filter(Boolean);
        return labels.length ? labels.join(", ") : "-";
    }
    const value = String(roles || "").trim();
    if (!value) return "-";
    if (!value.includes("ROLE_") && !value.includes(",")) return value;
    return value
        .split(/[,\s]+/)
        .filter(Boolean)
        .map((role) => roleLabelOf(role.trim()))
        .join(", ");
};

const normalizeNotificationLink = (notification) => {
    const value = String(notification?.linkUrl ?? notification?.link_url ?? "").trim();
    if (!value || value.length > 300) return "";
    if (value !== "/app" && !value.startsWith("/app/")) return "";
    if (value.startsWith("//") || /[\\\r\n"'<>]/.test(value)) return "";
    return value;
};

const toIncidentActionKey = (incidentId, actionType) => `${Number(incidentId) || 0}:${actionType || ""}`;
const compactKeyPart = (value) => String(value ?? "").trim().replace(/\s+/g, " ").slice(0, 120);
const fallbackKey = (prefix, ...parts) => `${prefix}-${parts.map(compactKeyPart).join("-")}`;

const VALID_TABS = new Set(["incidents", "reports", "sanctions", "moderation", "audits", "rules"]);

export const AdminAnomalies = () => {
    const navigate = useNavigate();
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
    const initialTab = VALID_TABS.has(searchParams.get("tab")) ? searchParams.get("tab") : "incidents";
    const [activeTab, setActiveTab] = useState(initialTab);

    const handleTabChange = (nextTab) => {
        setActiveTab(nextTab);
        setSearchParams({ tab: nextTab }, { replace: true });
    };

    const [loading, setLoading] = useState(true);
    const [error, setError] = useState("");
    const [savingIncidentId, setSavingIncidentId] = useState(null);
    const [applyingIncidentActionKey, setApplyingIncidentActionKey] = useState("");
    const [savingRuleMetric, setSavingRuleMetric] = useState("");
    const [creatingRule, setCreatingRule] = useState(false);

    const [summary, setSummary] = useState(null);
    const [events, setEvents] = useState([]);
    const [kpi, setKpi] = useState(null);
    const [rules, setRules] = useState([]);
    const [notifications, setNotifications] = useState([]);
    const [releaseRequests, setReleaseRequests] = useState({ items: [], page: 1, size: 20, totalElements: 0, totalPages: 0 });
    const [releaseRequestLoading, setReleaseRequestLoading] = useState(false);
    const [releaseRequestError, setReleaseRequestError] = useState("");
    const [reportDownloading, setReportDownloading] = useState(false);
    const [notificationUnreadCount, setNotificationUnreadCount] = useState(0);
    const [realtimeOperations, setRealtimeOperations] = useState(null);
    const [realtimeOperationsError, setRealtimeOperationsError] = useState("");
    const [markingNotificationIds, setMarkingNotificationIds] = useState(() => new Set());
    const [markingAllNotifications, setMarkingAllNotifications] = useState(false);
    const [reportList, setReportList] = useState({ items: [], page: 1, size: 20, totalElements: 0, totalPages: 0 });
    const [reportStatusFilter, setReportStatusFilter] = useState("ALL");
    const [reportLoading, setReportLoading] = useState(false);
    const [reportError, setReportError] = useState("");
    const [updatingReportKey, setUpdatingReportKey] = useState("");
    const [roleMembers, setRoleMembers] = useState({ items: [], page: 1, size: 10, totalElements: 0, totalPages: 0 });
    const [roleMemberLoading, setRoleMemberLoading] = useState(false);
    const [roleMemberError, setRoleMemberError] = useState("");
    const [roleAudits, setRoleAudits] = useState({ items: [], page: 1, size: 10, totalElements: 0, totalPages: 0 });
    const [roleKeyword, setRoleKeyword] = useState("");
    const [sanctions, setSanctions] = useState({ items: [], page: 1, size: 10, totalElements: 0, totalPages: 0 });
    const [sanctionStatusFilter, setSanctionStatusFilter] = useState("ACTIVE");
    const [sanctionLoading, setSanctionLoading] = useState(false);
    const [sanctionError, setSanctionError] = useState("");
    const [sanctionKeyword, setSanctionKeyword] = useState("");
    const [sanctionMemberResults, setSanctionMemberResults] = useState([]);
    const [sanctionMemberLoading, setSanctionMemberLoading] = useState(false);
    const [sanctionSearchError, setSanctionSearchError] = useState("");
    const [selectedSanctionMember, setSelectedSanctionMember] = useState(null);
    const [sanctionReasonInput, setSanctionReasonInput] = useState("");
    const [sanctionDaysInput, setSanctionDaysInput] = useState("");
    const [creatingSanction, setCreatingSanction] = useState(false);
    const [releasingSanctionId, setReleasingSanctionId] = useState(null);
    const [releaseDialog, setReleaseDialog] = useState({ open: false, sanctionId: null, memberEmail: "", notificationId: null });
    const [releaseReasonInput, setReleaseReasonInput] = useState("");
    const releaseReasonInputId = useId();
    const [moderationBoards, setModerationBoards] = useState({ items: [], page: 1, size: 8, totalElements: 0, totalPages: 0 });
    const [moderationComments, setModerationComments] = useState({ items: [], page: 1, size: 8, totalElements: 0, totalPages: 0 });
    const [moderationHiddenFilter, setModerationHiddenFilter] = useState("ALL");
    const [moderationLoading, setModerationLoading] = useState(false);
    const [moderationError, setModerationError] = useState("");
    const [moderationActionKey, setModerationActionKey] = useState("");
    const [auditItems, setAuditItems] = useState({ items: [], page: 1, size: 10, totalElements: 0, totalPages: 0 });
    const [auditTypeFilter, setAuditTypeFilter] = useState("ALL");
    const [auditLoading, setAuditLoading] = useState(false);
    const [auditError, setAuditError] = useState("");
    const [roleAuditLoading, setRoleAuditLoading] = useState(false);
    const [roleAuditError, setRoleAuditError] = useState("");

    const [statusFilter, setStatusFilter] = useState("ALL");
    const [page, setPage] = useState(1);
    const [incidentList, setIncidentList] = useState({ items: [], page: 1, size: 20, totalElements: 0, totalPages: 0 });
    const [incidentLoading, setIncidentLoading] = useState(false);
    const [selectedDetail, setSelectedDetail] = useState(null);
    const [detailLoading, setDetailLoading] = useState(false);
    const [ruleDrafts, setRuleDrafts] = useState({});
    const [incidentDrafts, setIncidentDrafts] = useState({});
    const [newRule, setNewRule] = useState({ metric: "", hardLimitPerMinute: 60, zScoreThreshold: 3.0, enabled: true });

    const activeSanctionMemberIds = useMemo(() => {
        const ids = new Set();
        (sanctions.items || []).forEach((item) => {
            const sanctionStatus = item?.sanctionStatus ?? item?.sanction_status;
            const memberId = Number(item?.memberId ?? item?.member_id);
            if (sanctionStatus === "ACTIVE" && Number.isFinite(memberId)) {
                ids.add(memberId);
            }
        });
        return ids;
    }, [sanctions]);

    const fetchIncidents = async (nextStatus = statusFilter, nextPage = page) => {
        setIncidentLoading(true);
        try {
            const payload = await adminAnomaliesAdapter.fetchIncidents(nextStatus, nextPage, 20);
            setIncidentList(payload);
            setIncidentDrafts(
                (payload.items || []).reduce((acc, item) => {
                    acc[item.incidentId] = {
                        incidentStatus: item.incidentStatus,
                        assignee: item.assignee || "",
                        note: item.note || "",
                    };
                    return acc;
                }, {}),
            );
        } catch (err) {
            notifyError(adminAnomaliesErrorMessage(err, "이상징후 사건 목록을 불러오지 못했습니다."));
        } finally {
            setIncidentLoading(false);
        }
    };

    const fetchDetail = async (incidentId) => {
        setDetailLoading(true);
        try {
            setSelectedDetail(await adminAnomaliesAdapter.fetchIncidentDetail(incidentId));
        } catch (err) {
            notifyError(adminAnomaliesErrorMessage(err, "사건 상세 정보를 불러오지 못했습니다."));
        } finally {
            setDetailLoading(false);
        }
    };

    const fetchNotifications = async () => {
        try {
            const payload = await adminAnomaliesAdapter.fetchNotifications({ readYn: false, page: 1, size: 8 });
            setNotifications(payload?.items || []);
            setNotificationUnreadCount(payload?.unreadCount || 0);
        } catch {
            // Non-blocking refresh
        }
    };

    const fetchReports = async (status = reportStatusFilter) => {
        setReportLoading(true);
        setReportError("");
        try {
            const payload = await adminAnomaliesAdapter.fetchReports({ status, page: 1, size: 10 });
            setReportList(payload);
            return payload;
        } catch (err) {
            const message = adminAnomaliesErrorMessage(err, "신고 내역을 불러오지 못했습니다.");
            setReportError(message);
            notifyError(message);
            return null;
        } finally {
            setReportLoading(false);
        }
    };

    const fetchSanctions = async (status = sanctionStatusFilter) => {
        setSanctionLoading(true);
        setSanctionError("");
        try {
            const payload = await adminAnomaliesAdapter.fetchSanctions({ status, page: 1, size: 10 });
            setSanctions(payload);
            return payload;
        } catch (err) {
            const message = adminAnomaliesErrorMessage(err, "제재 내역을 불러오지 못했습니다.");
            setSanctionError(message);
            notifyError(message);
            return null;
        } finally {
            setSanctionLoading(false);
        }
    };

    const fetchReleaseRequests = async () => {
        setReleaseRequestLoading(true);
        setReleaseRequestError("");
        try {
            const payload = await adminAnomaliesAdapter.fetchReleaseRequests({ page: 1, size: 50 });
            setReleaseRequests(payload);
            return payload;
        } catch (err) {
            const message = adminAnomaliesErrorMessage(err, "제재 해제 요청을 불러오지 못했습니다.");
            setReleaseRequestError(message);
            notifyError(message);
            return null;
        } finally {
            setReleaseRequestLoading(false);
        }
    };

    const fetchSanctionMembers = async (keyword = sanctionKeyword) => {
        const trimmedKeyword = String(keyword || "").trim();
        if (!trimmedKeyword) {
            setSanctionMemberResults([]);
            setSanctionSearchError("");
            return;
        }
        setSanctionMemberLoading(true);
        setSanctionSearchError("");
        try {
            setSanctionMemberResults(await adminAnomaliesAdapter.searchMembers({ keyword: trimmedKeyword, page: 0, size: 20 }));
        } catch (err) {
            setSanctionMemberResults([]);
            setSanctionSearchError(adminAnomaliesErrorMessage(err, "회원을 검색하지 못했습니다."));
        } finally {
            setSanctionMemberLoading(false);
        }
    };

    const copyMemberId = async (member) => {
        const memberId = getMemberIdValue(member);
        if (!memberId) {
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

    const fetchModerationBoards = async (hidden = moderationHiddenFilter) => {
        setModerationBoards(await adminAnomaliesAdapter.fetchModerationBoards({ hidden, page: 1, size: 8 }));
    };

    const fetchModerationComments = async (hidden = moderationHiddenFilter) => {
        setModerationComments(await adminAnomaliesAdapter.fetchModerationComments({ hidden, page: 1, size: 8 }));
    };

    const refreshModerationItems = async (hidden = moderationHiddenFilter) => {
        if (moderationLoading || moderationActionKey) return null;
        setModerationLoading(true);
        setModerationError("");
        try {
            await Promise.all([fetchModerationBoards(hidden), fetchModerationComments(hidden)]);
            return true;
        } catch (err) {
            const message = adminAnomaliesErrorMessage(err, "콘텐츠 검토 목록을 불러오지 못했습니다.");
            setModerationError(message);
            notifyError(message);
            return null;
        } finally {
            setModerationLoading(false);
        }
    };

    const fetchAudits = async (type = auditTypeFilter) => {
        setAuditLoading(true);
        setAuditError("");
        try {
            const payload = await adminAnomaliesAdapter.fetchAudits({ type, page: 1, size: 10 });
            setAuditItems(payload);
            return payload;
        } catch (err) {
            const message = adminAnomaliesErrorMessage(err, "감사 로그를 불러오지 못했습니다.");
            setAuditError(message);
            notifyError(message);
            return null;
        } finally {
            setAuditLoading(false);
        }
    };

    const fetchRoleMembers = async (keyword = roleKeyword) => {
        if (!isMaster) return;
        setRoleMembers(await adminAnomaliesAdapter.fetchRoleMembers({ keyword, page: 1, size: 10 }));
    };

    const refreshRoleMembers = async () => {
        if (!isMaster || roleMemberLoading) return null;
        setRoleMemberLoading(true);
        setRoleMemberError("");
        try {
            await fetchRoleMembers(roleKeyword);
            return true;
        } catch (err) {
            const message = adminAnomaliesErrorMessage(err, "회원을 검색하지 못했습니다.");
            setRoleMemberError(message);
            notifyError(message);
            logClientError("admin.anomalies.roleMembers.refresh", err);
            return null;
        } finally {
            setRoleMemberLoading(false);
        }
    };

    const fetchRoleAudits = async () => {
        if (!isMaster) return;
        setRoleAuditLoading(true);
        setRoleAuditError("");
        try {
            const payload = await adminAnomaliesAdapter.fetchRoleAudits({ page: 1, size: 10 });
            setRoleAudits(payload);
            return payload;
        } catch (err) {
            const message = adminAnomaliesErrorMessage(err, "권한 변경 이력을 불러오지 못했습니다.");
            setRoleAuditError(message);
            notifyError(message);
            return null;
        } finally {
            setRoleAuditLoading(false);
        }
    };

    const fetchDashboard = async (nextStatus = statusFilter, nextPage = page) => {
        setLoading(true);
        setError("");
        try {
            const dashboard = await adminAnomaliesAdapter.fetchDashboard({
                isMaster,
                roleKeyword,
                reportStatus: reportStatusFilter,
                sanctionStatus: sanctionStatusFilter,
                moderationHidden: moderationHiddenFilter,
                auditType: auditTypeFilter,
                incidentStatus: nextStatus,
                incidentPage: nextPage,
            });
            const sectionError = (key) => {
                const source = dashboard.sources?.[key];
                return source && source.ok === false ? source.message : "";
            };

            const nextRules = dashboard.rules || [];
            const nextIncidents = dashboard.incidents || { items: [], page: 1, size: 20, totalElements: 0, totalPages: 0 };
            setSummary(dashboard.summary);
            setEvents(dashboard.events || []);
            setKpi(dashboard.kpi);
            setRules(nextRules);
            setIncidentList(nextIncidents);
            const nextNotifications = dashboard.notifications || { items: [], unreadCount: 0 };
            setNotifications(nextNotifications.items || []);
            setNotificationUnreadCount(nextNotifications.unreadCount || 0);
            setRealtimeOperations(dashboard.realtimeOperations || null);
            setRealtimeOperationsError(sectionError("realtimeOperations"));
            setReportList(dashboard.reports || { items: [], page: 1, size: 10, totalElements: 0, totalPages: 0 });
            setReportError(sectionError("reports"));
            setSanctions(dashboard.sanctions || { items: [], page: 1, size: 10, totalElements: 0, totalPages: 0 });
            setSanctionError(sectionError("sanctions"));
            setReleaseRequests(dashboard.releaseRequests || { items: [], page: 1, size: 50, totalElements: 0, totalPages: 0 });
            setReleaseRequestError(sectionError("releaseRequests"));
            setModerationBoards(dashboard.moderationBoards || { items: [], page: 1, size: 8, totalElements: 0, totalPages: 0 });
            setModerationComments(dashboard.moderationComments || { items: [], page: 1, size: 8, totalElements: 0, totalPages: 0 });
            setModerationError([sectionError("moderationBoards"), sectionError("moderationComments")].filter(Boolean).join(" "));
            setAuditItems(dashboard.audits || { items: [], page: 1, size: 10, totalElements: 0, totalPages: 0 });
            setAuditError(sectionError("audits"));
            if (isMaster) {
                setRoleMembers(dashboard.roleMembers || { items: [], page: 1, size: 10, totalElements: 0, totalPages: 0 });
                setRoleAudits(dashboard.roleAudits || { items: [], page: 1, size: 10, totalElements: 0, totalPages: 0 });
                setRoleMemberError(sectionError("roleMembers"));
                setRoleAuditError(sectionError("roleAudits"));
            } else {
                setRoleMemberError("");
                setRoleAuditError("");
            }
            setRuleDrafts(
                nextRules.reduce((acc, rule) => {
                    acc[rule.metric] = {
                        hardLimitPerMinute: rule.hardLimitPerMinute,
                        zScoreThreshold: rule.zScoreThreshold,
                        enabled: rule.enabled,
                    };
                    return acc;
                }, {}),
            );
            setIncidentDrafts(
                (nextIncidents.items || []).reduce((acc, item) => {
                    acc[item.incidentId] = {
                        incidentStatus: item.incidentStatus,
                        assignee: item.assignee || "",
                        note: item.note || "",
                    };
                    return acc;
                }, {}),
            );
        } catch (err) {
            setError(adminAnomaliesErrorMessage(err, "관리자 대시보드를 불러오지 못했습니다."));
        } finally {
            setLoading(false);
        }
    };

    // 버그 #7 수정: isMaster 변경 시에도 권한 섹션 정상 동기화
    useEffect(() => {
        if (!isAdmin) {
            setLoading(false);
            return;
        }
        fetchDashboard("ALL", 1);
    }, [isAdmin, isMaster]);

    useEffect(() => {
        if (!isAdmin) return undefined;
        const timer = window.setTimeout(() => {
            fetchSanctionMembers(sanctionKeyword);
        }, 250);
        return () => window.clearTimeout(timer);
    }, [isAdmin, sanctionKeyword]);

    // 버그 #6 수정: 사건 필터 변경 시 15개 전체 API 대신 사건 목록만 선택 갱신
    const changeFilter = async (nextStatus) => {
        setStatusFilter(nextStatus);
        setPage(1);
        await fetchIncidents(nextStatus, 1);
    };

    const changePage = async (nextPage) => {
        setPage(nextPage);
        await fetchIncidents(statusFilter, nextPage);
    };

    const isIncidentActionApplying = (incidentId, actionType = "") => {
        const prefix = `${Number(incidentId) || 0}:`;
        if (!applyingIncidentActionKey.startsWith(prefix)) return false;
        return !actionType || applyingIncidentActionKey === toIncidentActionKey(incidentId, actionType);
    };

    const changeReportFilter = async (nextStatus) => {
        if (reportLoading || updatingReportKey) return;
        setReportStatusFilter(nextStatus);
        await fetchReports(nextStatus);
    };

    // 버그 #6 수정: 에러 핸들링·토스트 추가 + 불필요한 15개 API 재호출 제거
    const saveIncidentInline = async (incidentId) => {
        const draft = incidentDrafts[incidentId];
        if (!draft) return;

        setSavingIncidentId(incidentId);
        try {
            await adminAnomaliesAdapter.updateIncident(incidentId, draft);
            notifySuccess(`사건 #${incidentId} 변경사항을 저장했습니다.`);
            await fetchIncidents(statusFilter, page);
            if (selectedDetail?.incident?.incidentId === incidentId) {
                await fetchDetail(incidentId);
            }
        } catch (err) {
            notifyError(adminAnomaliesErrorMessage(err, "사건 상태를 저장하지 못했습니다."));
        } finally {
            setSavingIncidentId(null);
        }
    };

    const applyAction = async (incidentId, actionType) => {
        const normalizedIncidentId = Number(incidentId);
        if (!Number.isFinite(normalizedIncidentId) || normalizedIncidentId <= 0) {
            notifyError("사건 ID가 올바르지 않습니다.");
            return false;
        }
        if (applyingIncidentActionKey) return false;

        const actionKey = toIncidentActionKey(normalizedIncidentId, actionType);
        setApplyingIncidentActionKey(actionKey);
        try {
            const description = await promptAction({
                title: "조치 설명",
                label: "설명",
                placeholder: "조치 내용을 입력하세요",
                maxLength: ADMIN_ANOMALY_TEXT_LIMITS.incidentActionDescription,
            });
            if (description === null) return false;

            const payload = { actionType, description };
            if (actionType === "BLOCK_QUEUE_USER") {
                const blockMinutesInput = await promptAction({
                    title: "큐 차단 시간",
                    label: "차단 시간(분)",
                    initialValue: "30",
                    placeholder: "1-1440",
                    inputMode: "numeric",
                    required: true,
                    maxLength: 4,
                });
                if (blockMinutesInput === null) return false;
                payload.blockMinutes = Math.max(1, Math.min(1440, Number(blockMinutesInput) || 30));
            }

            await adminAnomaliesAdapter.applyIncidentAction(normalizedIncidentId, payload);
            notifySuccess("조치를 실행했습니다.");
            await fetchIncidents(statusFilter, page);
            await fetchDetail(normalizedIncidentId);
            return true;
        } catch (err) {
            notifyError(adminAnomaliesErrorMessage(err, "이상징후 조치를 실행하지 못했습니다."));
            return false;
        } finally {
            setApplyingIncidentActionKey("");
        }
    };

    const removeNotificationLocally = (normalizedId) => {
        setNotifications((prev) =>
            (prev || []).filter((item) => Number(item?.notificationId ?? item?.notification_id) !== normalizedId),
        );
        setReleaseRequests((prev) => ({
            ...prev,
            items: (prev?.items || []).filter((item) => Number(item?.notificationId ?? item?.notification_id) !== normalizedId),
            totalElements: Math.max(0, Number(prev?.totalElements || 0) - 1),
        }));
        setNotificationUnreadCount((prev) => Math.max(0, Number(prev || 0) - 1));
    };

    const markNotificationRead = async (notificationId, { quietMissing = false } = {}) => {
        const normalizedId = Number(notificationId);
        if (!Number.isFinite(normalizedId) || normalizedId <= 0) {
            notifyError("알림 ID가 올바르지 않습니다.");
            return false;
        }
        if (markingNotificationIds.has(normalizedId)) return false;

        setMarkingNotificationIds((prev) => new Set(prev).add(normalizedId));
        try {
            await adminAnomaliesAdapter.markNotificationRead(normalizedId);
            removeNotificationLocally(normalizedId);
            return true;
        } catch (err) {
            const missingNotification =
                err?.response?.status === 404 || err?.response?.data?.code === "ADMIN_NOTIFICATION_NOT_FOUND";
            if (missingNotification) {
                removeNotificationLocally(normalizedId);
                if (!quietMissing) notify("이미 처리되었거나 삭제된 알림입니다.");
                return true;
            }
            notifyError(adminAnomaliesErrorMessage(err, "알림을 읽음 처리하지 못했습니다."));
            return false;
        } finally {
            setMarkingNotificationIds((prev) => {
                const next = new Set(prev);
                next.delete(normalizedId);
                return next;
            });
        }
    };

    const markAllNotificationsRead = async () => {
        if (markingAllNotifications || (!notifications.length && toNumber(notificationUnreadCount) <= 0)) return;
        setMarkingAllNotifications(true);
        try {
            await adminAnomaliesAdapter.markAllNotificationsRead();
            setNotifications([]);
            setNotificationUnreadCount(0);
            setReleaseRequests({ items: [], page: 1, size: 50, totalElements: 0, totalPages: 0 });
            setReleaseRequestError("");
            notifySuccess("모든 알림을 읽음 처리했습니다.");
        } catch (err) {
            notifyError(adminAnomaliesErrorMessage(err, "알림을 모두 읽음 처리하지 못했습니다."));
        } finally {
            setMarkingAllNotifications(false);
        }
    };

    const updateReportStatus = async (reportId, reportStatus) => {
        const normalizedReportId = Number(reportId);
        if (!Number.isFinite(normalizedReportId) || normalizedReportId <= 0) {
            notifyError("신고 ID가 올바르지 않습니다.");
            return;
        }
        if (reportLoading || updatingReportKey) return;

        setUpdatingReportKey(`${normalizedReportId}:${reportStatus}`);
        try {
            const adminNote = await promptAction({
                title: "신고 처리 메모",
                label: "관리자 메모",
                placeholder: "처리 내용을 입력하세요",
                maxLength: ADMIN_ANOMALY_TEXT_LIMITS.reportAdminNote,
            });
            if (adminNote === null) return;
            await adminAnomaliesAdapter.updateReportStatus(normalizedReportId, { reportStatus, adminNote });
            notifySuccess("신고 상태를 변경했습니다.");
            await fetchReports(reportStatusFilter);
            await fetchNotifications();
        } catch (err) {
            notifyError(adminAnomaliesErrorMessage(err, "신고 상태를 변경하지 못했습니다."));
        } finally {
            setUpdatingReportKey("");
        }
    };

    const createSanction = async () => {
        if (creatingSanction) return;
        const selectedMemberId = getMemberIdValue(selectedSanctionMember);
        if (!selectedMemberId) {
            notifyError("제재할 회원을 선택하세요.");
            return;
        }
        if (activeSanctionMemberIds.has(selectedMemberId)) {
            notifyError("이미 진행 중인 제재가 있는 회원입니다.");
            return;
        }
        const reason = sanctionReasonInput.trim();
        if (!reason) {
            notifyError("제재 사유를 입력하세요.");
            return;
        }

        const days = sanctionDaysInput ? Number(sanctionDaysInput) : undefined;
        setCreatingSanction(true);
        const loadingToast = await notifyLoading("제재를 등록하는 중입니다...");
        try {
            await adminAnomaliesAdapter.createSanction({ memberId: selectedMemberId, reason, days });
            loadingToast.success("제재를 등록했습니다.");
            setSanctionReasonInput("");
            setSanctionDaysInput("");
            setSanctionKeyword("");
            setSanctionMemberResults([]);
            setSelectedSanctionMember(null);
            await fetchSanctions(sanctionStatusFilter);
            await fetchNotifications();
            await fetchAudits(auditTypeFilter);
        } catch (err) {
            loadingToast.error(adminAnomaliesErrorMessage(err, "제재 등록에 실패했습니다."));
        } finally {
            setCreatingSanction(false);
        }
    };

    const releaseSanction = async (sanctionId, options = {}) => {
        const normalizedSanctionId = Number(sanctionId);
        if (!Number.isFinite(normalizedSanctionId) || normalizedSanctionId <= 0) {
            notifyError("제재 ID가 올바르지 않습니다.");
            return false;
        }
        if (releasingSanctionId !== null) return false;
        const reason = typeof options.reason === "string" ? options.reason.trim() : "";
        if (!reason) {
            notifyError("제재 해제 사유를 입력하세요.");
            return false;
        }

        setReleasingSanctionId(normalizedSanctionId);
        const loadingToast = await notifyLoading("제재를 해제하는 중입니다...");
        try {
            const notificationId = Number(options.notificationId);
            await adminAnomaliesAdapter.releaseSanction(normalizedSanctionId, { reason, notificationId });
            if (Number.isFinite(notificationId) && notificationId > 0) {
                await markNotificationRead(notificationId, { quietMissing: true });
            }
            loadingToast.success("제재를 해제했습니다.");
            await fetchSanctions(sanctionStatusFilter);
            await fetchNotifications();
            await fetchReleaseRequests();
            await fetchAudits(auditTypeFilter);
            return true;
        } catch (err) {
            loadingToast.error(adminAnomaliesErrorMessage(err, "제재 해제에 실패했습니다."));
            return false;
        } finally {
            setReleasingSanctionId(null);
        }
    };

    const openReleaseDialog = ({ sanctionId, memberEmail = "", notificationId = null }) => {
        setReleaseReasonInput("");
        setReleaseDialog({ open: true, sanctionId, memberEmail, notificationId });
    };

    const closeReleaseDialog = () => {
        if (releasingSanctionId !== null) return;
        setReleaseDialog({ open: false, sanctionId: null, memberEmail: "", notificationId: null });
        setReleaseReasonInput("");
    };

    const confirmReleaseDialog = async () => {
        if (releasingSanctionId !== null) return;
        const released = await releaseSanction(Number(releaseDialog.sanctionId), {
            reason: releaseReasonInput,
            notificationId: releaseDialog.notificationId,
        });
        if (released) closeReleaseDialog();
    };

    const updateBoardHidden = async (boardId, hiddenYn) => {
        const normalizedBoardId = Number(boardId);
        if (!Number.isFinite(normalizedBoardId) || normalizedBoardId <= 0) {
            notifyError("게시글 ID가 올바르지 않습니다.");
            return;
        }
        if (moderationLoading || moderationActionKey) return;
        const normalizedHiddenYn = toHiddenYnBoolean(hiddenYn);
        if (normalizedHiddenYn === null) return;

        setModerationActionKey(`board:${normalizedBoardId}`);
        setModerationError("");
        try {
            const reason = await promptAction({
                title: normalizedHiddenYn ? "게시글 숨김 사유" : "게시글 복구 사유",
                label: "사유",
                placeholder: normalizedHiddenYn ? "숨김 사유를 입력하세요" : "복구 사유를 입력하세요",
                maxLength: ADMIN_ANOMALY_TEXT_LIMITS.moderationReason,
            });
            if (reason === null) return;
            await adminAnomaliesAdapter.updateBoardHidden(normalizedBoardId, { hiddenYn: normalizedHiddenYn, reason });
            notifySuccess(normalizedHiddenYn ? "게시글을 숨김 처리했습니다." : "게시글을 복구했습니다.");
            await fetchModerationBoards(moderationHiddenFilter);
            await fetchAudits(auditTypeFilter);
        } catch (err) {
            const message = adminAnomaliesErrorMessage(err, "게시글 표시 상태 변경에 실패했습니다.");
            setModerationError(message);
            notifyError(message);
        } finally {
            setModerationActionKey("");
        }
    };

    const updateCommentHidden = async (commentId, hiddenYn) => {
        const normalizedCommentId = Number(commentId);
        if (!Number.isFinite(normalizedCommentId) || normalizedCommentId <= 0) {
            notifyError("댓글 ID가 올바르지 않습니다.");
            return;
        }
        if (moderationLoading || moderationActionKey) return;
        const normalizedHiddenYn = toHiddenYnBoolean(hiddenYn);
        if (normalizedHiddenYn === null) return;

        setModerationActionKey(`comment:${normalizedCommentId}`);
        setModerationError("");
        try {
            const reason = await promptAction({
                title: normalizedHiddenYn ? "댓글 숨김 사유" : "댓글 복구 사유",
                label: "사유",
                placeholder: normalizedHiddenYn ? "숨김 사유를 입력하세요" : "복구 사유를 입력하세요",
                maxLength: ADMIN_ANOMALY_TEXT_LIMITS.moderationReason,
            });
            if (reason === null) return;
            await adminAnomaliesAdapter.updateCommentHidden(normalizedCommentId, { hiddenYn: normalizedHiddenYn, reason });
            notifySuccess(normalizedHiddenYn ? "댓글을 숨김 처리했습니다." : "댓글을 복구했습니다.");
            await fetchModerationComments(moderationHiddenFilter);
            await fetchAudits(auditTypeFilter);
        } catch (err) {
            const message = adminAnomaliesErrorMessage(err, "댓글 표시 상태 변경에 실패했습니다.");
            setModerationError(message);
            notifyError(message);
        } finally {
            setModerationActionKey("");
        }
    };

    const hasAdminRole = (roles) => Array.isArray(roles) && roles.includes("ROLE_ADMIN");

    const updateMemberAdminRole = async (member) => {
        const memberId = getMemberIdValue(member);
        if (!memberId) {
            notifyError("회원 ID가 없습니다.");
            return;
        }
        const currentRoles = Array.isArray(member.roles) ? member.roles : [];
        const hasAdmin = hasAdminRole(currentRoles);
        const nextRoles = hasAdmin
            ? currentRoles.filter((role) => role !== "ROLE_ADMIN")
            : Array.from(new Set([...currentRoles, "ROLE_ADMIN"]));

        const reason = await promptAction({
            title: hasAdmin ? "관리자 권한 해제 사유" : "관리자 권한 부여 사유",
            label: "사유",
            placeholder: hasAdmin ? "권한 해제 사유를 입력하세요" : "권한 부여 사유를 입력하세요",
            maxLength: ADMIN_ANOMALY_TEXT_LIMITS.roleReason,
        });
        if (reason === null) return;

        try {
            await adminAnomaliesAdapter.updateMemberAdminRole(memberId, { roles: nextRoles, reason });
            await fetchRoleMembers(roleKeyword);
            await fetchRoleAudits();
            await fetchNotifications();
            notifySuccess(hasAdmin ? "관리자 권한을 해제했습니다." : "관리자 권한을 부여했습니다.");
        } catch (err) {
            const message = adminAnomaliesErrorMessage(err, "관리자 권한 변경에 실패했습니다.");
            notifyError(message);
            logClientError("admin.anomalies.memberRole.update", err);
        }
    };

    const refreshRules = async () => {
        const nextRules = await adminAnomaliesAdapter.fetchRules();
        setRules(nextRules);
        setRuleDrafts(
            nextRules.reduce((acc, rule) => {
                acc[rule.metric] = {
                    hardLimitPerMinute: rule.hardLimitPerMinute,
                    zScoreThreshold: rule.zScoreThreshold,
                    enabled: rule.enabled,
                };
                return acc;
            }, {}),
        );
    };

    // 버그 #6 수정: 규칙 수정/생성에 try/catch + 로딩 + 토스트 피드백 추가
    const saveRule = async (metric) => {
        const draft = ruleDrafts[metric];
        if (!draft || savingRuleMetric) return;
        setSavingRuleMetric(metric);
        try {
            await adminAnomaliesAdapter.saveRule(metric, draft);
            await refreshRules();
            notifySuccess(`탐지 규칙 '${metric}'을 저장했습니다.`);
        } catch (err) {
            notifyError(adminAnomaliesErrorMessage(err, "탐지 규칙 저장에 실패했습니다."));
        } finally {
            setSavingRuleMetric("");
        }
    };

    const createRule = async () => {
        if (creatingRule) return;
        if (!newRule.metric.trim()) {
            notifyError("지표 이름을 입력하세요.");
            return;
        }
        setCreatingRule(true);
        try {
            await adminAnomaliesAdapter.createRule({
                metric: newRule.metric.trim(),
                hardLimitPerMinute: Number(newRule.hardLimitPerMinute) || 1,
                zScoreThreshold: Number(newRule.zScoreThreshold) || 1,
                enabled: Boolean(newRule.enabled),
            });
            setNewRule({ metric: "", hardLimitPerMinute: 60, zScoreThreshold: 3.0, enabled: true });
            await refreshRules();
            notifySuccess("새 탐지 규칙을 생성했습니다.");
        } catch (err) {
            notifyError(adminAnomaliesErrorMessage(err, "탐지 규칙 생성에 실패했습니다."));
        } finally {
            setCreatingRule(false);
        }
    };

    const downloadReport = async () => {
        if (reportDownloading) return;
        setReportDownloading(true);
        const loadingToast = await notifyLoading("보고서를 준비하는 중입니다...");
        try {
            const blobData = await adminAnomaliesAdapter.downloadReport(7);
            const blob = new Blob([blobData], { type: "text/csv;charset=utf-8;" });
            const url = window.URL.createObjectURL(blob);
            const a = document.createElement("a");
            a.href = url;
            a.download = `anomaly-report-${new Date().toISOString().slice(0, 10)}.csv`;
            document.body.appendChild(a);
            a.click();
            a.remove();
            window.URL.revokeObjectURL(url);
            loadingToast.success("보고서를 다운로드했습니다.");
        } catch (err) {
            loadingToast.error(adminAnomaliesErrorMessage(err, "보고서 다운로드에 실패했습니다."));
        } finally {
            setReportDownloading(false);
        }
    };

    const realtimeCounters = Array.isArray(realtimeOperations?.counters) ? realtimeOperations.counters : [];
    const realtimeFullSyncFromCounters = realtimeCounters
        .filter((counter) => String(counter?.operation || "") === "replay_sync" && String(counter?.outcome || "") === "full_sync_required")
        .reduce((sum, counter) => sum + toNumber(counter?.count), 0);
    const realtimeFullSyncValue = realtimeOperations?.fullSyncRequiredEvents ?? realtimeOperations?.full_sync_required_events;
    const realtimeFullSyncEvents = realtimeFullSyncValue === undefined ? realtimeFullSyncFromCounters : toNumber(realtimeFullSyncValue);
    const realtimeRedisAvailable = !realtimeOperations || (realtimeOperations.redisAvailable ?? realtimeOperations.redis_available) !== false;
    const realtimeOperationsUnavailable = Boolean(realtimeOperationsError) || !realtimeRedisAvailable;
    const realtimeOperationsHint = realtimeOperationsUnavailable ? "source unavailable" : realtimeFullSyncEvents > 0 ? "needs review" : "";
    const realtimeOperationsTitle =
        realtimeOperationsError ||
        (!realtimeRedisAvailable ? "Realtime operations Redis unavailable" : "Realtime replay full-sync recoveries in the last 60 minutes");

    if (!isAdmin) {
        return (
            <div className="surface-panel mx-auto max-w-md space-y-4 p-8 text-center">
                <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-rose-500/12 text-rose-600 dark:text-rose-400">
                    <ShieldAlert className="h-6 w-6" />
                </div>
                <h1 className="text-lg font-bold text-ink">관리자 전용</h1>
                <p className="text-sm text-ink-muted">관리자 권한이 필요한 대시보드입니다.</p>
            </div>
        );
    }

    return (
        <AdminWorkspaceShell
            title="신뢰 · 안전 센터"
            description="이상징후 사건, 사용자 신고, 회원 제재, 콘텐츠 검토, 권한 및 탐지 규칙을 업무별 탭으로 집중 관리합니다."
            isMaster={isMaster}
            actions={
                <>
                    <button
                        type="button"
                        onClick={() => fetchDashboard(statusFilter, page)}
                        disabled={loading}
                        className="btn-secondary"
                    >
                        <RefreshCw className={`h-4 w-4 ${loading ? "animate-spin" : ""}`} />
                        새로고침
                    </button>
                    <button
                        type="button"
                        onClick={downloadReport}
                        disabled={reportDownloading}
                        className="btn-primary"
                    >
                        <Download className="h-4 w-4" />
                        {reportDownloading ? "준비 중..." : "보고서 다운로드"}
                    </button>
                </>
            }
        >
            {error ? (
                <div role="alert" className="surface-panel flex flex-wrap items-center justify-between gap-4 border-rose-500/25 bg-rose-500/10 p-5 text-rose-700 dark:text-rose-300">
                    <div className="flex items-center gap-3">
                        <AlertTriangle className="h-5 w-5 shrink-0" />
                        <p className="text-sm font-semibold">{error}</p>
                    </div>
                    <button type="button" onClick={() => fetchDashboard(statusFilter, page)} className="btn-primary">
                        다시 시도
                    </button>
                </div>
            ) : null}

            {/* 상단 핵심 지표 5종 */}
            {loading ? (
                <div className="grid grid-cols-2 gap-3.5 lg:grid-cols-5">
                    {[0, 1, 2, 3, 4].map((idx) => <SkeletonBlock key={idx} className="h-28" />)}
                </div>
            ) : (
                <div className="grid grid-cols-2 gap-3.5 lg:grid-cols-5">
                    <KpiStatCard icon={Users} label="전체 회원" value={toNumber(summary?.total_members ?? summary?.totalMembers).toLocaleString()} tone="blue" />
                    <KpiStatCard icon={MessageSquare} label="전체 게시글" value={toNumber(summary?.total_boards ?? summary?.totalBoards).toLocaleString()} tone="emerald" />
                    <KpiStatCard icon={Eye} label="오늘 방문자" value={toNumber(summary?.today_visitors ?? summary?.todayVisitors).toLocaleString()} tone="amber" />
                    <KpiStatCard icon={Activity} label="이상징후 이벤트" value={events.length.toLocaleString()} tone="neutral" />
                    <KpiStatCard
                        icon={RefreshCw}
                        label="Realtime resync"
                        value={realtimeFullSyncEvents.toLocaleString()}
                        tone={realtimeOperationsUnavailable ? "rose" : realtimeFullSyncEvents > 0 ? "amber" : "neutral"}
                        hint={realtimeOperationsHint}
                        title={realtimeOperationsTitle}
                    />
                </div>
            )}

            {/* 업무 집중 세그먼트 탭 (2,402줄 스크롤 벽 완전 해체!) */}
            <SegmentedTabs
                ariaLabel="신뢰 안전 센터 탭"
                value={activeTab}
                onChange={handleTabChange}
                items={[
                    { value: "incidents", label: "사건 · 이벤트", icon: Activity, count: toNumber(incidentList.totalElements) },
                    { value: "reports", label: "신고 · 알림", icon: Flag, count: toNumber(reportList.totalElements) + toNumber(notificationUnreadCount) },
                    { value: "sanctions", label: "제재 · 해제", icon: UserX, count: (releaseRequests.items?.length || 0) + (sanctions.items?.length || 0) },
                    { value: "moderation", label: "콘텐츠 검토", icon: EyeOff },
                    { value: "audits", label: "권한 · 감사", icon: ScrollText },
                    { value: "rules", label: "탐지 규칙", icon: Settings, count: rules.length },
                ]}
            />

            {loading ? (
                <SkeletonBlock className="h-96" />
            ) : (
                <>
                    {/* TAB 1: 사건함 + KPI + 실시간 이벤트 */}
                    {activeTab === "incidents" && (
                        <div className="space-y-5">
                            <div className="grid grid-cols-1 gap-5 xl:grid-cols-3">
                                <div className="surface-panel p-5">
                                    <h2 className="mb-4 flex items-center gap-2 text-base font-bold text-ink">
                                        <ClipboardList className="h-4 w-4 text-primary-600 dark:text-primary-400" />
                                        이상징후 KPI (7일)
                                    </h2>
                                    <dl className="divide-y divide-line/70 text-sm">
                                        {[
                                            { label: "전체 사건", val: toNumber(kpi?.totalIncidents), cls: "text-ink" },
                                            { label: "신규", val: toNumber(kpi?.newCount), cls: "text-primary-600 dark:text-primary-400" },
                                            { label: "검토 중", val: toNumber(kpi?.reviewingCount), cls: "text-amber-600 dark:text-amber-400" },
                                            { label: "해결", val: toNumber(kpi?.resolvedCount), cls: "text-emerald-600 dark:text-emerald-400" },
                                            { label: "오탐", val: toNumber(kpi?.falsePositiveCount), cls: "text-ink-subtle" },
                                        ].map((item) => (
                                            <div key={item.label} className="flex items-center justify-between py-2.5">
                                                <dt className="text-xs font-medium text-ink-muted">{item.label}</dt>
                                                <dd className={`text-sm font-bold tabular-nums ${item.cls}`}>{item.val}</dd>
                                            </div>
                                        ))}
                                    </dl>
                                </div>

                                <div className="surface-panel p-5 xl:col-span-2">
                                    <h2 className="mb-4 flex items-center gap-2 text-base font-bold text-ink">
                                        <BellRing className="h-4 w-4 text-primary-600 dark:text-primary-400" />
                                        실시간 이상징후 이벤트
                                    </h2>
                                    {!events.length ? (
                                        <PlatformEmptyState compact icon={Activity} title="최근 이상징후 이벤트가 없습니다" />
                                    ) : (
                                        <div className="max-h-64 overflow-auto rounded-xl border border-line">
                                            <table className="min-w-full text-xs">
                                                <thead className="sticky top-0 bg-control text-ink-muted">
                                                    <tr>
                                                        <th className="px-4 py-2.5 text-left font-semibold">감지 시각</th>
                                                        <th className="px-4 py-2.5 text-left font-semibold">지표</th>
                                                        <th className="px-4 py-2.5 text-left font-semibold">대상</th>
                                                        <th className="px-4 py-2.5 text-right font-semibold">Z 점수</th>
                                                    </tr>
                                                </thead>
                                                <tbody className="divide-y divide-line/70">
                                                    {events.map((event, idx) => (
                                                        <tr key={`${event.metric}-${event.actorId}-${event.detectedAt}-${idx}`} className="hover:bg-control/40">
                                                            <td className="px-4 py-2.5 text-ink-muted">{event.detectedAt}</td>
                                                            <td className="px-4 py-2.5"><StatusBadge tone="neutral">{event.metric}</StatusBadge></td>
                                                            <td className="px-4 py-2.5 font-semibold text-ink">{event.actorId}</td>
                                                            <td className="px-4 py-2.5 text-right font-bold tabular-nums text-primary-600 dark:text-primary-400">{toNumber(event.zScore).toFixed(2)}</td>
                                                        </tr>
                                                    ))}
                                                </tbody>
                                            </table>
                                        </div>
                                    )}
                                </div>
                            </div>

                            <div className="surface-panel space-y-4 p-5 sm:p-6">
                                <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                                    <div>
                                        <h2 className="text-base font-bold text-ink">이상징후 사건함</h2>
                                        <p className="text-xs text-ink-muted">행의 상세 버튼을 누르면 우측 드로어에서 조치 타임라인과 차단/경고를 실행할 수 있습니다.</p>
                                    </div>
                                    <div className="flex items-center gap-2">
                                        {incidentLoading ? <RefreshCw className="h-4 w-4 animate-spin text-ink-subtle" /> : null}
                                        <select
                                            value={statusFilter}
                                            onChange={(e) => changeFilter(e.target.value)}
                                            className="input-base w-auto"
                                        >
                                            {STATUS_OPTIONS.map((status) => (
                                                <option key={status} value={status}>{labelOf(INCIDENT_STATUS_LABELS, status)}</option>
                                            ))}
                                        </select>
                                    </div>
                                </div>

                                {!incidentList.items?.length ? (
                                    <PlatformEmptyState compact icon={ShieldAlert} title="조건에 해당하는 사건이 없습니다" />
                                ) : (
                                    <div className="space-y-2.5">
                                        {incidentList.items.map((item) => {
                                            const draft = incidentDrafts[item.incidentId] || {
                                                incidentStatus: item.incidentStatus,
                                                assignee: item.assignee || "",
                                                note: item.note || "",
                                            };
                                            const actionApplying = isIncidentActionApplying(item.incidentId);
                                            return (
                                                <div key={item.incidentId} className="rounded-xl border border-line bg-control/30 p-4 transition hover:border-line-strong">
                                                    <div className="grid grid-cols-1 gap-3 lg:grid-cols-[150px_140px_1fr_auto] lg:items-center">
                                                        <div className="min-w-0 space-y-1">
                                                            <div className="flex items-center gap-2">
                                                                <span className="text-xs font-bold tabular-nums text-ink">#{item.incidentId}</span>
                                                                <StatusBadge tone="rose">{item.metric}</StatusBadge>
                                                            </div>
                                                            <div className="truncate text-xs text-ink-muted">대상: {item.actorId}</div>
                                                        </div>

                                                        <select
                                                            className="input-base py-2 text-xs"
                                                            value={draft.incidentStatus}
                                                            onChange={(e) =>
                                                                setIncidentDrafts((prev) => ({
                                                                    ...prev,
                                                                    [item.incidentId]: { ...draft, incidentStatus: e.target.value },
                                                                }))
                                                            }
                                                        >
                                                            {EDITABLE_STATUS_OPTIONS.map((status) => (
                                                                <option key={status} value={status}>{labelOf(INCIDENT_STATUS_LABELS, status)}</option>
                                                            ))}
                                                        </select>

                                                        <div className="grid grid-cols-1 gap-2 sm:grid-cols-[140px_1fr]">
                                                            <input
                                                                className="input-base py-2 text-xs"
                                                                value={draft.assignee}
                                                                placeholder="담당자"
                                                                maxLength={ADMIN_ANOMALY_TEXT_LIMITS.incidentAssignee}
                                                                onChange={(e) =>
                                                                    setIncidentDrafts((prev) => ({
                                                                        ...prev,
                                                                        [item.incidentId]: { ...draft, assignee: e.target.value.slice(0, ADMIN_ANOMALY_TEXT_LIMITS.incidentAssignee) },
                                                                    }))
                                                                }
                                                            />
                                                            <input
                                                                className="input-base py-2 text-xs"
                                                                value={draft.note}
                                                                placeholder="관리자 메모"
                                                                maxLength={ADMIN_ANOMALY_TEXT_LIMITS.incidentNote}
                                                                onChange={(e) =>
                                                                    setIncidentDrafts((prev) => ({
                                                                        ...prev,
                                                                        [item.incidentId]: { ...draft, note: e.target.value.slice(0, ADMIN_ANOMALY_TEXT_LIMITS.incidentNote) },
                                                                    }))
                                                                }
                                                            />
                                                        </div>

                                                        <div className="flex flex-wrap items-center gap-1.5">
                                                            <button
                                                                type="button"
                                                                className="icon-button"
                                                                onClick={() => fetchDetail(item.incidentId)}
                                                                title="상세 보기"
                                                            >
                                                                <Activity className="h-4 w-4" />
                                                            </button>
                                                            <button
                                                                type="button"
                                                                className="icon-button hover:text-rose-600"
                                                                onClick={() => applyAction(item.incidentId, "BLOCK_QUEUE_USER")}
                                                                title={actionApplying ? "조치 처리 중" : "대기열 차단"}
                                                                disabled={isIncidentActionApplying(item.incidentId)}
                                                            >
                                                                {isIncidentActionApplying(item.incidentId, "BLOCK_QUEUE_USER") ? <RefreshCw className="h-4 w-4 animate-spin" /> : <UserX className="h-4 w-4" />}
                                                            </button>
                                                            <button
                                                                type="button"
                                                                className="icon-button hover:text-amber-600"
                                                                onClick={() => applyAction(item.incidentId, "WARN_MEMBER")}
                                                                title={actionApplying ? "조치 처리 중" : "회원 경고"}
                                                                disabled={isIncidentActionApplying(item.incidentId)}
                                                            >
                                                                {isIncidentActionApplying(item.incidentId, "WARN_MEMBER") ? <RefreshCw className="h-4 w-4 animate-spin" /> : <BellRing className="h-4 w-4" />}
                                                            </button>
                                                            <button
                                                                type="button"
                                                                className="btn-primary py-2 text-xs"
                                                                disabled={savingIncidentId === item.incidentId}
                                                                onClick={() => saveIncidentInline(item.incidentId)}
                                                            >
                                                                {savingIncidentId === item.incidentId ? <RefreshCw className="h-3.5 w-3.5 animate-spin" /> : <Save className="h-3.5 w-3.5" />}
                                                                저장
                                                            </button>
                                                        </div>
                                                    </div>
                                                </div>
                                            );
                                        })}
                                    </div>
                                )}

                                <div className="flex items-center justify-between border-t border-line pt-4">
                                    <span className="text-xs font-medium text-ink-muted">총 {toNumber(incidentList.totalElements).toLocaleString()}건</span>
                                    <div className="flex items-center gap-3">
                                        <button type="button" className="icon-button" disabled={page <= 1} onClick={() => changePage(page - 1)}>
                                            <ArrowRight className="h-4 w-4 rotate-180" />
                                        </button>
                                        <span className="text-xs font-bold tabular-nums text-ink">
                                            {page} / {Math.max(1, toNumber(incidentList.totalPages))}
                                        </span>
                                        <button type="button" className="icon-button" disabled={page >= Math.max(1, toNumber(incidentList.totalPages))} onClick={() => changePage(page + 1)}>
                                            <ArrowRight className="h-4 w-4" />
                                        </button>
                                    </div>
                                </div>
                            </div>
                        </div>
                    )}

                    {/* TAB 2: 신고 + 알림 */}
                    {activeTab === "reports" && (
                        <div className="grid grid-cols-1 gap-5 xl:grid-cols-2">
                            <div className="surface-panel space-y-4 p-5 sm:p-6">
                                <div className="flex items-center justify-between gap-2">
                                    <h2 className="text-base font-bold text-ink">사용자 신고</h2>
                                    <select
                                        value={reportStatusFilter}
                                        onChange={(e) => changeReportFilter(e.target.value)}
                                        disabled={reportLoading || Boolean(updatingReportKey)}
                                        className="input-base w-auto py-1.5 text-xs"
                                    >
                                        {REPORT_STATUS_OPTIONS.map((status) => (
                                            <option key={status} value={status}>{labelOf(REPORT_STATUS_LABELS, status)}</option>
                                        ))}
                                    </select>
                                </div>
                                {reportError ? <div role="alert" className="rounded-xl bg-rose-500/10 px-3.5 py-2.5 text-xs font-semibold text-rose-700 dark:text-rose-300">{reportError}</div> : null}
                                {!reportList.items?.length ? (
                                    <PlatformEmptyState compact icon={Flag} title={reportLoading ? "신고 내역을 불러오는 중..." : "신고 내역이 없습니다"} />
                                ) : (
                                    <div className="max-h-[540px] space-y-3 overflow-auto pr-1">
                                        {reportList.items.map((report) => {
                                            const reportId = Number(report.reportId ?? report.report_id);
                                            const disabled = reportLoading || Boolean(updatingReportKey) || !Number.isFinite(reportId) || reportId <= 0;
                                            return (
                                                <div key={report.reportId} className="rounded-xl border border-line bg-control/35 p-4">
                                                    <div className="flex items-center justify-between gap-2">
                                                        <div className="flex items-center gap-2">
                                                            <span className="text-xs font-bold tabular-nums text-ink">#{report.reportId}</span>
                                                            <StatusBadge tone="blue">{labelOf(TARGET_TYPE_LABELS, report.targetType)}</StatusBadge>
                                                            <span className="text-[11px] text-ink-subtle">대상 #{report.targetId}</span>
                                                        </div>
                                                        <StatusBadge tone={report.reportStatus === "OPEN" ? "amber" : "emerald"}>
                                                            {labelOf(REPORT_STATUS_LABELS, report.reportStatus)}
                                                        </StatusBadge>
                                                    </div>
                                                    <p className="mt-2.5 text-sm font-medium text-ink">
                                                        {report.reason}
                                                        {report.detail ? <span className="text-ink-muted"> — {report.detail}</span> : null}
                                                    </p>
                                                    <div className="mt-3 flex flex-wrap gap-2">
                                                        <button type="button" className="btn-secondary flex-1 py-1.5 text-xs" disabled={disabled} onClick={() => updateReportStatus(reportId, "IN_REVIEW")}>
                                                            {updatingReportKey === `${reportId}:IN_REVIEW` ? "처리 중..." : "검토 중"}
                                                        </button>
                                                        <button type="button" className="btn-primary flex-1 py-1.5 text-xs" disabled={disabled} onClick={() => updateReportStatus(reportId, "RESOLVED")}>
                                                            {updatingReportKey === `${reportId}:RESOLVED` ? "처리 중..." : "해결"}
                                                        </button>
                                                        <button type="button" className="btn-secondary flex-1 py-1.5 text-xs text-rose-600 dark:text-rose-400" disabled={disabled} onClick={() => updateReportStatus(reportId, "REJECTED")}>
                                                            {updatingReportKey === `${reportId}:REJECTED` ? "처리 중..." : "반려"}
                                                        </button>
                                                    </div>
                                                </div>
                                            );
                                        })}
                                    </div>
                                )}
                            </div>

                            <div className="surface-panel space-y-4 p-5 sm:p-6">
                                <div className="flex items-center justify-between gap-2">
                                    <div className="flex items-center gap-2">
                                        <h2 className="text-base font-bold text-ink">관리자 알림</h2>
                                        <StatusBadge tone={toNumber(notificationUnreadCount) > 0 ? "rose" : "neutral"}>
                                            미확인 {toNumber(notificationUnreadCount)}
                                        </StatusBadge>
                                    </div>
                                    <button
                                        type="button"
                                        className="text-xs font-semibold text-primary-600 hover:underline disabled:opacity-40 dark:text-primary-400"
                                        onClick={markAllNotificationsRead}
                                        disabled={markingAllNotifications || (!notifications.length && toNumber(notificationUnreadCount) <= 0)}
                                    >
                                        {markingAllNotifications ? "처리 중..." : "모두 읽음"}
                                    </button>
                                </div>
                                {!notifications.length ? (
                                    <PlatformEmptyState compact icon={BellRing} title="읽지 않은 알림이 없습니다" />
                                ) : (
                                    <div className="max-h-[540px] space-y-2.5 overflow-auto pr-1">
                                        {notifications.map((notification, idx) => {
                                            const notificationId = Number(notification?.notificationId ?? notification?.notification_id);
                                            const marking = Number.isFinite(notificationId) && markingNotificationIds.has(notificationId);
                                            const notificationLink = normalizeNotificationLink(notification);
                                            return (
                                                <div key={Number.isFinite(notificationId) ? notificationId : `notif-${idx}`} className="rounded-xl border border-line bg-control/35 p-4">
                                                    <div className="flex items-center justify-between gap-2">
                                                        <span className="truncate text-sm font-bold text-ink">{notification?.title}</span>
                                                        <StatusBadge tone="neutral">{notification?.severity || "알림"}</StatusBadge>
                                                    </div>
                                                    <p className="mt-1.5 text-xs leading-relaxed text-ink-muted">{notification?.message}</p>
                                                    <div className="mt-3 flex flex-wrap items-center justify-between gap-2">
                                                        <span className="text-[11px] text-ink-subtle">{notification?.createdAt ?? notification?.created_at}</span>
                                                        <div className="flex gap-2">
                                                            {notificationLink ? (
                                                                <button type="button" className="btn-secondary py-1 text-xs" onClick={() => navigate(notificationLink)}>열기</button>
                                                            ) : null}
                                                            <button
                                                                type="button"
                                                                className="btn-primary py-1 text-xs"
                                                                disabled={!Number.isFinite(notificationId) || notificationId <= 0 || marking}
                                                                onClick={() => markNotificationRead(notificationId)}
                                                            >
                                                                {marking ? "처리 중..." : "읽음 처리"}
                                                            </button>
                                                        </div>
                                                    </div>
                                                </div>
                                            );
                                        })}
                                    </div>
                                )}
                            </div>
                        </div>
                    )}

                    {/* TAB 3: 제재 & 해제 요청 */}
                    {activeTab === "sanctions" && (
                        <div className="grid grid-cols-1 gap-5 xl:grid-cols-[400px_minmax(0,1fr)]">
                            <div className="surface-panel space-y-4 p-5 sm:p-6">
                                <h2 className="text-base font-bold text-ink">회원 제재 등록</h2>
                                <div className="space-y-3">
                                    <div>
                                        <input
                                            value={sanctionKeyword}
                                            onChange={(e) => setSanctionKeyword(e.target.value.slice(0, MEMBER_SEARCH_KEYWORD_MAX_LENGTH))}
                                            maxLength={MEMBER_SEARCH_KEYWORD_MAX_LENGTH}
                                            placeholder="제재할 회원 검색 (이름/이메일)"
                                            className="input-base"
                                        />
                                        <p className="mt-1 text-right text-[11px] text-ink-subtle">
                                            검색어 {sanctionKeyword.length}/{MEMBER_SEARCH_KEYWORD_MAX_LENGTH}자
                                        </p>
                                    </div>
                                    {sanctionMemberLoading ? <p className="text-xs text-ink-muted">검색 중...</p> : null}
                                    {sanctionSearchError ? <p className="text-xs font-semibold text-rose-600 dark:text-rose-400">{sanctionSearchError}</p> : null}
                                    {sanctionMemberResults.length ? (
                                        <div className="max-h-40 space-y-1.5 overflow-auto rounded-xl border border-line bg-control/40 p-2">
                                            {sanctionMemberResults.map((member) => {
                                                const memberId = getMemberIdValue(member);
                                                const isSelected = selectedSanctionMember && getMemberIdValue(selectedSanctionMember) === memberId;
                                                return (
                                                    <div
                                                        key={memberId}
                                                        className={`flex items-center gap-2 rounded-lg px-2.5 py-2 text-xs transition ${
                                                            isSelected ? "bg-primary-500/15 text-primary-700 dark:text-primary-300" : "bg-surface text-ink hover:bg-control"
                                                        }`}
                                                    >
                                                        <button type="button" onClick={() => setSelectedSanctionMember(member)} className="min-w-0 flex-1 text-left">
                                                            <div className="truncate font-bold">{member?.name || "(이름 없음)"} ({member?.email || "-"})</div>
                                                            <div className="text-[10px] text-ink-subtle">#{memberId}</div>
                                                        </button>
                                                        <button
                                                            type="button"
                                                            onClick={() => copyMemberId(member)}
                                                            className="icon-button h-7 w-7 shrink-0"
                                                            title="회원 ID 복사"
                                                            aria-label={`회원 ID ${memberId} 복사`}
                                                        >
                                                            <ClipboardList className="h-3.5 w-3.5" />
                                                        </button>
                                                    </div>
                                                );
                                            })}
                                        </div>
                                    ) : null}

                                    <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-line bg-control/45 px-3 py-2 text-xs">
                                        <span className="truncate font-medium text-ink">
                                            선택: {selectedSanctionMember ? `${selectedSanctionMember?.name || selectedSanctionMember?.email} (#${getMemberIdValue(selectedSanctionMember)})` : "없음"}
                                        </span>
                                        {selectedSanctionMember ? (
                                            <button type="button" onClick={() => copyMemberId(selectedSanctionMember)} className="text-[11px] font-semibold text-primary-600 hover:underline dark:text-primary-400">
                                                ID 복사
                                            </button>
                                        ) : null}
                                    </div>

                                    {selectedSanctionMember && activeSanctionMemberIds.has(getMemberIdValue(selectedSanctionMember)) ? (
                                        <div className="rounded-xl border border-amber-500/25 bg-amber-500/10 px-3 py-2 text-xs font-semibold text-amber-700 dark:text-amber-300">
                                            이미 제재 중인 회원입니다. 중복 제재는 차단됩니다.
                                        </div>
                                    ) : null}

                                    <textarea
                                        value={sanctionReasonInput}
                                        onChange={(e) => setSanctionReasonInput(e.target.value.slice(0, ADMIN_ANOMALY_TEXT_LIMITS.sanctionReason))}
                                        placeholder="제재 사유 입력 (필수)"
                                        className="input-base min-h-[84px]"
                                        maxLength={ADMIN_ANOMALY_TEXT_LIMITS.sanctionReason}
                                    />
                                    <input
                                        value={sanctionDaysInput}
                                        onChange={(e) => setSanctionDaysInput(e.target.value)}
                                        placeholder="제재 일수 (비우면 영구)"
                                        inputMode="numeric"
                                        className="input-base"
                                    />
                                    <button
                                        type="button"
                                        className="btn-primary w-full bg-rose-600 hover:bg-rose-700"
                                        onClick={createSanction}
                                        disabled={sanctionLoading || creatingSanction || (selectedSanctionMember && activeSanctionMemberIds.has(getMemberIdValue(selectedSanctionMember)))}
                                    >
                                        {creatingSanction ? <RefreshCw className="h-4 w-4 animate-spin" /> : <PlusCircle className="h-4 w-4" />}
                                        {creatingSanction ? "등록 중..." : "제재 등록"}
                                    </button>
                                </div>
                            </div>

                            <div className="space-y-5">
                                <div className="surface-panel space-y-3 p-5">
                                    <div className="flex items-center justify-between gap-2">
                                        <h2 className="text-base font-bold text-ink">제재 해제 요청</h2>
                                        <StatusBadge tone={releaseRequests.items?.length ? "amber" : "neutral"}>
                                            {releaseRequests.items?.length || 0}건
                                        </StatusBadge>
                                    </div>
                                    {releaseRequestError ? <div role="alert" className="rounded-xl bg-rose-500/10 px-3 py-2 text-xs font-semibold text-rose-700 dark:text-rose-300">{releaseRequestError}</div> : null}
                                    {!releaseRequests.items?.length ? (
                                        <PlatformEmptyState compact icon={RotateCcw} title="대기 중인 해제 요청이 없습니다" />
                                    ) : (
                                        <div className="max-h-56 space-y-2.5 overflow-auto pr-1">
                                            {releaseRequests.items.map((item) => {
                                                const payload = parseJsonSafe(item?.payloadJson ?? item?.payload_json);
                                                const parsedFromMessage = parseReleaseRequestFromMessage(item?.rawMessage ?? item?.raw_message ?? item?.message);
                                                const sanctionId = Number(item?.sanctionId ?? item?.sanction_id ?? payload?.sanctionId ?? payload?.sanction_id ?? parsedFromMessage.sanctionId);
                                                const memberEmail = item?.memberEmail ?? item?.member_email ?? payload?.memberEmail ?? payload?.member_email ?? parsedFromMessage.memberEmail ?? "-";
                                                const sanctionReason = item?.sanctionReason ?? item?.sanction_reason ?? payload?.sanctionReason ?? payload?.sanction_reason ?? parsedFromMessage.sanctionReason ?? "";
                                                const requestReason = item?.requestReason ?? item?.request_reason ?? payload?.requestReason ?? payload?.request_reason ?? parsedFromMessage.requestReason ?? "";
                                                const notificationId = Number(item?.notificationId ?? item?.notification_id);
                                                return (
                                                    <div key={Number.isFinite(notificationId) ? `release-request-${notificationId}` : fallbackKey("release-request", sanctionId, memberEmail, item?.createdAt)} className="rounded-xl border border-amber-500/25 bg-amber-500/8 p-3.5 text-xs">
                                                        <div className="flex items-center justify-between gap-2">
                                                            <span className="font-bold text-ink">{memberEmail}</span>
                                                            <span className="text-[11px] text-ink-subtle">제재 #{Number.isFinite(sanctionId) ? sanctionId : "-"}</span>
                                                        </div>
                                                        <p className="mt-1 text-ink-muted">요청 사유: {requestReason || "(비어 있음)"} {sanctionReason ? `· 원사유: ${sanctionReason}` : ""}</p>
                                                        <div className="mt-2.5 flex gap-2">
                                                            <button
                                                                type="button"
                                                                className="btn-primary py-1 text-xs"
                                                                disabled={!Number.isFinite(sanctionId) || sanctionId <= 0 || releaseRequestLoading || releasingSanctionId !== null}
                                                                onClick={() => openReleaseDialog({ sanctionId, memberEmail, notificationId })}
                                                            >
                                                                {releasingSanctionId === sanctionId ? "해제 중..." : "지금 해제"}
                                                            </button>
                                                            <button
                                                                type="button"
                                                                className="btn-secondary py-1 text-xs"
                                                                disabled={!Number.isFinite(notificationId) || notificationId <= 0 || markingNotificationIds.has(notificationId)}
                                                                onClick={() => markNotificationRead(notificationId)}
                                                            >
                                                                읽음 처리
                                                            </button>
                                                        </div>
                                                    </div>
                                                );
                                            })}
                                        </div>
                                    )}
                                </div>

                                <div className="surface-panel space-y-4 p-5">
                                    <div className="flex items-center justify-between gap-2">
                                        <h2 className="text-base font-bold text-ink">회원 제재 목록</h2>
                                        <select
                                            value={sanctionStatusFilter}
                                            onChange={(e) => {
                                                setSanctionStatusFilter(e.target.value);
                                                fetchSanctions(e.target.value);
                                            }}
                                            disabled={sanctionLoading}
                                            className="input-base w-auto py-1.5 text-xs"
                                        >
                                            {SANCTION_STATUS_OPTIONS.map((status) => (
                                                <option key={status} value={status}>{labelOf(SANCTION_STATUS_LABELS, status)}</option>
                                            ))}
                                        </select>
                                    </div>
                                    {sanctionError ? <div role="alert" className="rounded-xl bg-rose-500/10 px-3 py-2 text-xs font-semibold text-rose-700 dark:text-rose-300">{sanctionError}</div> : null}
                                    {!sanctions.items?.length ? (
                                        <PlatformEmptyState compact icon={UserX} title={sanctionLoading ? "불러오는 중..." : "제재 내역이 없습니다"} />
                                    ) : (
                                        <div className="max-h-[420px] space-y-2.5 overflow-auto pr-1">
                                            {sanctions.items.map((sanction, idx) => {
                                                const sanctionId = Number(sanction?.sanctionId ?? sanction?.sanction_id);
                                                const sanctionStatus = sanction?.sanctionStatus ?? sanction?.sanction_status;
                                                const memberEmail = sanction?.memberEmail ?? sanction?.member_email ?? "-";
                                                return (
                                                    <div key={Number.isFinite(sanctionId) ? sanctionId : `sanction-${idx}`} className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-line bg-control/35 p-3.5">
                                                        <div className="min-w-0">
                                                            <div className="flex items-center gap-2">
                                                                <span className="text-xs font-bold tabular-nums text-ink">#{Number.isFinite(sanctionId) ? sanctionId : "-"}</span>
                                                                <span className="truncate text-xs font-semibold text-ink">{memberEmail}</span>
                                                                <StatusBadge tone={sanctionStatus === "ACTIVE" ? "rose" : "neutral"}>
                                                                    {labelOf(SANCTION_STATUS_LABELS, sanctionStatus)}
                                                                </StatusBadge>
                                                            </div>
                                                            <p className="mt-1 text-xs text-ink-muted">{sanction?.reason || "-"}</p>
                                                        </div>
                                                        {sanctionStatus === "ACTIVE" && (
                                                            <button
                                                                type="button"
                                                                className="btn-secondary py-1.5 text-xs"
                                                                disabled={releasingSanctionId !== null || !Number.isFinite(sanctionId)}
                                                                onClick={() => openReleaseDialog({ sanctionId, memberEmail })}
                                                            >
                                                                {releasingSanctionId === sanctionId ? "해제 중..." : "해제"}
                                                            </button>
                                                        )}
                                                    </div>
                                                );
                                            })}
                                        </div>
                                    )}
                                </div>
                            </div>
                        </div>
                    )}

                    {/* TAB 4: 콘텐츠 검토 */}
                    {activeTab === "moderation" && (
                        <div className="surface-panel space-y-4 p-5 sm:p-6">
                            <div className="flex items-center justify-between gap-3">
                                <h2 className="text-base font-bold text-ink">콘텐츠 검토 (게시글 · 댓글)</h2>
                                <select
                                    value={moderationHiddenFilter}
                                    onChange={(e) => {
                                        setModerationHiddenFilter(e.target.value);
                                        refreshModerationItems(e.target.value);
                                    }}
                                    disabled={moderationLoading || Boolean(moderationActionKey)}
                                    className="input-base w-auto py-1.5 text-xs"
                                >
                                    <option value="ALL">전체 보기</option>
                                    <option value="HIDDEN">숨김만</option>
                                    <option value="VISIBLE">공개만</option>
                                </select>
                            </div>
                            {moderationError ? <div role="alert" className="rounded-xl bg-rose-500/10 px-3.5 py-2.5 text-xs font-semibold text-rose-700 dark:text-rose-300">{moderationError}</div> : null}

                            <div className="grid grid-cols-1 gap-5 lg:grid-cols-2">
                                <div className="space-y-2.5">
                                    <h3 className="text-xs font-semibold text-ink-muted">게시글</h3>
                                    {!moderationBoards.items?.length ? (
                                        <PlatformEmptyState compact icon={EyeOff} title="게시글 검토 항목이 없습니다" />
                                    ) : moderationBoards.items.map((board) => {
                                        const boardId = Number(getBoardIdValue(board));
                                        const hidden = getHiddenYnValue(board);
                                        return (
                                            <div key={Number.isFinite(boardId) ? boardId : fallbackKey("board", board?.title)} className="flex items-center justify-between gap-3 rounded-xl border border-line bg-control/35 p-3.5">
                                                <div className="min-w-0">
                                                    <div className="truncate text-sm font-semibold text-ink">#{boardId} {board?.title || "(제목 없음)"}</div>
                                                    <div className="mt-0.5 text-xs text-ink-muted">{getBoardCreatorValue(board)}</div>
                                                </div>
                                                <div className="flex shrink-0 items-center gap-2">
                                                    <StatusBadge tone={hidden ? "rose" : "emerald"}>{hidden ? "숨김" : "공개"}</StatusBadge>
                                                    <button
                                                        type="button"
                                                        className="btn-secondary py-1.5 text-xs"
                                                        disabled={moderationLoading || Boolean(moderationActionKey)}
                                                        onClick={() => updateBoardHidden(boardId, !hidden)}
                                                    >
                                                        {hidden ? "복구" : "숨김"}
                                                    </button>
                                                </div>
                                            </div>
                                        );
                                    })}
                                </div>

                                <div className="space-y-2.5">
                                    <h3 className="text-xs font-semibold text-ink-muted">댓글</h3>
                                    {!moderationComments.items?.length ? (
                                        <PlatformEmptyState compact icon={EyeOff} title="댓글 검토 항목이 없습니다" />
                                    ) : moderationComments.items.map((comment) => {
                                        const commentId = Number(getCommentIdValue(comment));
                                        const hidden = getHiddenYnValue(comment);
                                        return (
                                            <div key={Number.isFinite(commentId) ? commentId : fallbackKey("comment", getBoardIdValue(comment))} className="flex items-center justify-between gap-3 rounded-xl border border-line bg-control/35 p-3.5">
                                                <div className="min-w-0">
                                                    <div className="truncate text-sm font-semibold text-ink">#{commentId} (게시글 #{getBoardIdValue(comment)})</div>
                                                    <div className="mt-0.5 truncate text-xs text-ink-muted">{comment?.contents || getWriterNameValue(comment)}</div>
                                                </div>
                                                <div className="flex shrink-0 items-center gap-2">
                                                    <StatusBadge tone={hidden ? "rose" : "emerald"}>{hidden ? "숨김" : "공개"}</StatusBadge>
                                                    <button
                                                        type="button"
                                                        className="btn-secondary py-1.5 text-xs"
                                                        disabled={moderationLoading || Boolean(moderationActionKey)}
                                                        onClick={() => updateCommentHidden(commentId, !hidden)}
                                                    >
                                                        {hidden ? "복구" : "숨김"}
                                                    </button>
                                                </div>
                                            </div>
                                        );
                                    })}
                                </div>
                            </div>
                        </div>
                    )}

                    {/* TAB 5: 권한 관리 + 통합 감사 로그 */}
                    {activeTab === "audits" && (
                        <div className="space-y-5">
                            <div className="grid grid-cols-1 gap-5 xl:grid-cols-2">
                                <div className="surface-panel space-y-4 p-5 sm:p-6">
                                    <div className="flex items-center justify-between gap-2">
                                        <div className="flex items-center gap-2">
                                            <UserCog className="h-4 w-4 text-primary-600 dark:text-primary-400" />
                                            <h2 className="text-base font-bold text-ink">권한 관리</h2>
                                            <StatusBadge tone={isMaster ? "emerald" : "amber"}>
                                                {isMaster ? "마스터 권한" : "관리자 권한"}
                                            </StatusBadge>
                                        </div>
                                        <button type="button" className="icon-button" disabled={!isMaster || roleMemberLoading} onClick={refreshRoleMembers} title="권한 관리 새로고침">
                                            <RefreshCw className={`h-4 w-4 ${roleMemberLoading ? "animate-spin" : ""}`} />
                                        </button>
                                    </div>
                                    {!isMaster && (
                                        <div className="rounded-xl border border-amber-500/25 bg-amber-500/10 p-3.5 text-xs font-medium text-amber-700 dark:text-amber-300">
                                            마스터 권한만 관리자 권한을 부여하거나 회수할 수 있습니다.
                                        </div>
                                    )}
                                    <div className="flex gap-2">
                                        <input
                                            value={roleKeyword}
                                            onChange={(e) => setRoleKeyword(e.target.value.slice(0, MEMBER_SEARCH_KEYWORD_MAX_LENGTH))}
                                            maxLength={MEMBER_SEARCH_KEYWORD_MAX_LENGTH}
                                            placeholder="이름 또는 이메일 검색"
                                            disabled={!isMaster || roleMemberLoading}
                                            className="input-base flex-1"
                                        />
                                        <button type="button" className="btn-primary shrink-0" onClick={refreshRoleMembers} disabled={!isMaster || roleMemberLoading}>
                                            {roleMemberLoading ? "검색 중..." : "검색"}
                                        </button>
                                    </div>
                                    {roleMemberError ? <div role="alert" className="rounded-xl bg-rose-500/10 px-3 py-2 text-xs font-semibold text-rose-700 dark:text-rose-300">{roleMemberError}</div> : null}
                                    {!roleMembers.items?.length ? (
                                        <PlatformEmptyState compact icon={UserCog} title="표시할 회원이 없습니다" />
                                    ) : (
                                        <div className="max-h-[420px] space-y-2.5 overflow-auto pr-1">
                                            {roleMembers.items.map((member) => (
                                                <div key={getMemberIdValue(member) || member.email} className="rounded-xl border border-line bg-control/35 p-3.5">
                                                    <div className="flex items-center justify-between gap-2">
                                                        <div className="min-w-0">
                                                            <div className="truncate text-sm font-bold text-ink">{member.name || "(이름 없음)"}</div>
                                                            <div className="truncate text-xs text-ink-muted">{member.email} · #{getMemberIdValue(member)}</div>
                                                        </div>
                                                        <StatusBadge tone={member.memberStatus === "ACTIVE" ? "emerald" : "neutral"}>
                                                            {labelOf(MEMBER_STATUS_LABELS, member.memberStatus)}
                                                        </StatusBadge>
                                                    </div>
                                                    <div className="mt-2.5 flex flex-wrap items-center justify-between gap-2">
                                                        <div className="flex flex-wrap gap-1">
                                                            {(member.roles || []).map((role) => (
                                                                <StatusBadge key={`${getMemberIdValue(member)}-${role}`} tone="blue">{roleLabelOf(role)}</StatusBadge>
                                                            ))}
                                                        </div>
                                                        <button
                                                            type="button"
                                                            className={hasAdminRole(member.roles) ? "btn-secondary py-1.5 text-xs text-rose-600 dark:text-rose-400" : "btn-primary py-1.5 text-xs"}
                                                            onClick={() => updateMemberAdminRole(member)}
                                                            disabled={!isMaster}
                                                        >
                                                            {hasAdminRole(member.roles) ? "관리자 해제" : "관리자 부여"}
                                                        </button>
                                                    </div>
                                                </div>
                                            ))}
                                        </div>
                                    )}
                                </div>

                                <div className="surface-panel space-y-4 p-5 sm:p-6">
                                    <div className="flex items-center justify-between gap-2">
                                        <h2 className="flex items-center gap-2 text-base font-bold text-ink">
                                            <History className="h-4 w-4 text-primary-600 dark:text-primary-400" />
                                            권한 변경 이력
                                        </h2>
                                        <button type="button" className="icon-button" disabled={roleAuditLoading} onClick={fetchRoleAudits} title="권한 변경 이력 새로고침">
                                            <RefreshCw className={`h-4 w-4 ${roleAuditLoading ? "animate-spin" : ""}`} />
                                        </button>
                                    </div>
                                    {roleAuditError ? <div role="alert" className="rounded-xl bg-rose-500/10 px-3 py-2 text-xs font-semibold text-rose-700 dark:text-rose-300">{roleAuditError}</div> : null}
                                    {!roleAudits.items?.length ? (
                                        <PlatformEmptyState compact icon={History} title="권한 변경 이력이 없습니다" />
                                    ) : (
                                        <div className="max-h-[460px] space-y-2.5 overflow-auto pr-1">
                                            {roleAudits.items.map((audit) => (
                                                <div key={audit.roleAuditId} className="rounded-xl border border-line bg-control/35 p-3.5 text-xs">
                                                    <div className="flex items-center justify-between text-ink-subtle">
                                                        <span>#{audit.roleAuditId}</span>
                                                        <span>{audit.createdAt}</span>
                                                    </div>
                                                    <div className="mt-1.5 font-semibold text-ink">
                                                        {audit.targetEmail} (#{audit.targetMemberId}) → <span className="text-primary-600 dark:text-primary-400">{roleListLabelOf(audit.afterRoles)}</span>
                                                    </div>
                                                    <div className="mt-1 text-ink-muted">처리자: {audit.changedByEmail} · 사유: {audit.changeReason || "(없음)"}</div>
                                                </div>
                                            ))}
                                        </div>
                                    )}
                                </div>
                            </div>

                            <div className="surface-panel space-y-4 p-5 sm:p-6">
                                <div className="flex items-center justify-between gap-2">
                                    <h2 className="flex items-center gap-2 text-base font-bold text-ink">
                                        <ScrollText className="h-4 w-4 text-primary-600 dark:text-primary-400" />
                                        통합 감사 로그
                                    </h2>
                                    <select
                                        value={auditTypeFilter}
                                        onChange={(e) => {
                                            setAuditTypeFilter(e.target.value);
                                            fetchAudits(e.target.value);
                                        }}
                                        disabled={auditLoading}
                                        className="input-base w-auto py-1.5 text-xs"
                                    >
                                        {AUDIT_TYPE_OPTIONS.map((type) => (
                                            <option key={type} value={type}>{labelOf(AUDIT_TYPE_LABELS, type)}</option>
                                        ))}
                                    </select>
                                </div>
                                {auditError ? <div role="alert" className="rounded-xl bg-rose-500/10 px-3 py-2 text-xs font-semibold text-rose-700 dark:text-rose-300">{auditError}</div> : null}
                                {!auditItems.items?.length ? (
                                    <PlatformEmptyState compact icon={ScrollText} title={auditLoading ? "감사 이력을 불러오는 중..." : "감사 이력이 없습니다"} />
                                ) : (
                                    <div className="space-y-2">
                                        {auditItems.items.map((audit, idx) => (
                                            <div key={`${audit.auditType}-${audit.createdAt}-${idx}`} className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-line bg-control/35 px-4 py-3">
                                                <div className="min-w-0 space-y-0.5">
                                                    <div className="flex items-center gap-2">
                                                        <StatusBadge tone="blue">{audit.auditType}</StatusBadge>
                                                        <span className="text-xs font-bold text-ink">{audit.actionType}</span>
                                                    </div>
                                                    <p className="text-xs text-ink-muted">{audit.summary}</p>
                                                </div>
                                                <div className="text-right text-[11px]">
                                                    <div className="font-semibold text-ink">{audit.actor}</div>
                                                    <div className="text-ink-subtle">{audit.createdAt}</div>
                                                </div>
                                            </div>
                                        ))}
                                    </div>
                                )}
                            </div>
                        </div>
                    )}

                    {/* TAB 6: 탐지 규칙 관리 */}
                    {activeTab === "rules" && (
                        <div className="surface-panel space-y-5 p-5 sm:p-6">
                            <div>
                                <h2 className="text-base font-bold text-ink">탐지 규칙 관리</h2>
                                <p className="text-xs text-ink-muted">이상징후 감지 지표별 분당 상한과 Z-Score 임계값을 즉시 조정합니다.</p>
                            </div>

                            <div className="grid grid-cols-1 gap-3 rounded-xl border border-dashed border-line-strong bg-control/45 p-4 sm:grid-cols-5 sm:items-end">
                                <label className="space-y-1">
                                    <span className="text-[11px] font-semibold text-ink-muted">지표 이름</span>
                                    <input
                                        className="input-base bg-surface"
                                        placeholder="예: login.attempt"
                                        value={newRule.metric}
                                        onChange={(e) => setNewRule((prev) => ({ ...prev, metric: e.target.value.slice(0, ADMIN_ANOMALY_TEXT_LIMITS.ruleMetric) }))}
                                        maxLength={ADMIN_ANOMALY_TEXT_LIMITS.ruleMetric}
                                    />
                                </label>
                                <label className="space-y-1">
                                    <span className="text-[11px] font-semibold text-ink-muted">분당 상한</span>
                                    <input
                                        type="number"
                                        min={1}
                                        className="input-base bg-surface"
                                        value={newRule.hardLimitPerMinute}
                                        onChange={(e) => setNewRule((prev) => ({ ...prev, hardLimitPerMinute: e.target.value }))}
                                    />
                                </label>
                                <label className="space-y-1">
                                    <span className="text-[11px] font-semibold text-ink-muted">Z 임계값</span>
                                    <input
                                        type="number"
                                        min={0.1}
                                        step="0.1"
                                        className="input-base bg-surface"
                                        value={newRule.zScoreThreshold}
                                        onChange={(e) => setNewRule((prev) => ({ ...prev, zScoreThreshold: e.target.value }))}
                                    />
                                </label>
                                <label className="flex h-10 cursor-pointer items-center gap-2 text-xs font-semibold text-ink">
                                    <input
                                        type="checkbox"
                                        checked={Boolean(newRule.enabled)}
                                        onChange={(e) => setNewRule((prev) => ({ ...prev, enabled: e.target.checked }))}
                                        className="h-4 w-4 rounded border-line text-primary-600"
                                    />
                                    활성화 사용
                                </label>
                                <button type="button" className="btn-primary w-full" onClick={createRule} disabled={creatingRule}>
                                    <PlusCircle className="h-4 w-4" />
                                    {creatingRule ? "생성 중..." : "규칙 생성"}
                                </button>
                            </div>

                            {!rules.length ? (
                                <PlatformEmptyState compact icon={Settings} title="등록된 탐지 규칙이 없습니다" />
                            ) : (
                                <div className="space-y-2.5">
                                    {rules.map((rule) => {
                                        const draft = ruleDrafts[rule.metric] || {
                                            hardLimitPerMinute: rule.hardLimitPerMinute,
                                            zScoreThreshold: rule.zScoreThreshold,
                                            enabled: rule.enabled,
                                        };
                                        const saving = savingRuleMetric === rule.metric;
                                        return (
                                            <div key={rule.metric} className="grid grid-cols-1 gap-3 rounded-xl border border-line bg-control/35 p-4 sm:grid-cols-5 sm:items-end">
                                                <div className="flex items-center gap-2 self-center">
                                                    <span className={`h-2 w-2 rounded-full ${draft.enabled ? "bg-emerald-500" : "bg-ink-subtle"}`} />
                                                    <span className="truncate text-sm font-bold text-ink">{rule.metric}</span>
                                                </div>
                                                <label className="space-y-1">
                                                    <span className="text-[11px] font-medium text-ink-muted">분당 상한</span>
                                                    <input
                                                        type="number"
                                                        min={1}
                                                        className="input-base bg-surface py-2 text-xs"
                                                        value={draft.hardLimitPerMinute}
                                                        onChange={(e) => setRuleDrafts((prev) => ({ ...prev, [rule.metric]: { ...draft, hardLimitPerMinute: e.target.value } }))}
                                                    />
                                                </label>
                                                <label className="space-y-1">
                                                    <span className="text-[11px] font-medium text-ink-muted">Z 임계값</span>
                                                    <input
                                                        type="number"
                                                        min={0.1}
                                                        step="0.1"
                                                        className="input-base bg-surface py-2 text-xs"
                                                        value={draft.zScoreThreshold}
                                                        onChange={(e) => setRuleDrafts((prev) => ({ ...prev, [rule.metric]: { ...draft, zScoreThreshold: e.target.value } }))}
                                                    />
                                                </label>
                                                <label className="flex h-9 cursor-pointer items-center gap-2 text-xs font-semibold text-ink">
                                                    <input
                                                        type="checkbox"
                                                        checked={Boolean(draft.enabled)}
                                                        onChange={(e) => setRuleDrafts((prev) => ({ ...prev, [rule.metric]: { ...draft, enabled: e.target.checked } }))}
                                                        className="h-4 w-4 rounded border-line text-primary-600"
                                                    />
                                                    {draft.enabled ? "활성" : "비활성"}
                                                </label>
                                                <button type="button" className="btn-secondary w-full py-2 text-xs" disabled={saving} onClick={() => saveRule(rule.metric)}>
                                                    {saving ? "저장 중..." : "변경 저장"}
                                                </button>
                                            </div>
                                        );
                                    })}
                                </div>
                            )}
                        </div>
                    )}
                </>
            )}

            {/* 사건 상세 슬라이드오버 드로어 (Linear 스타일 우측 드로어 / 모바일 바텀시트) */}
            <SlideOverDrawer
                open={Boolean(selectedDetail?.incident) || detailLoading}
                onClose={() => setSelectedDetail(null)}
                title={selectedDetail?.incident ? `사건 상세 #${selectedDetail.incident.incidentId}` : "사건 상세 불러오는 중..."}
                subtitle="사건 지표, 대상, 조치 타임라인을 확인하고 즉시 대응합니다."
                badge={
                    selectedDetail?.incident ? (
                        <StatusBadge tone="amber">
                            {labelOf(INCIDENT_STATUS_LABELS, selectedDetail.incident.incidentStatus)}
                        </StatusBadge>
                    ) : null
                }
            >
                {detailLoading && !selectedDetail?.incident ? (
                    <SkeletonBlock className="h-64" />
                ) : selectedDetail?.incident ? (
                    <div className="space-y-6">
                        <div className="grid grid-cols-2 gap-3">
                            {[
                                { label: "감지 지표", val: selectedDetail.incident.metric },
                                { label: "대상", val: selectedDetail.incident.actorId },
                                { label: "현재 상태", val: labelOf(INCIDENT_STATUS_LABELS, selectedDetail.incident.incidentStatus) },
                                { label: "Z-Score", val: selectedDetail.incident.zScore },
                            ].map((stat) => (
                                <div key={stat.label} className="rounded-xl border border-line bg-control/45 p-3.5">
                                    <div className="text-[11px] font-medium text-ink-muted">{stat.label}</div>
                                    <div className="mt-1 truncate text-sm font-bold text-ink">{stat.val}</div>
                                </div>
                            ))}
                        </div>

                        <div className="space-y-2.5">
                            <h3 className="text-xs font-semibold text-ink-muted">즉시 대응 조치</h3>
                            <div className="grid grid-cols-1 gap-2 sm:grid-cols-3">
                                <button
                                    type="button"
                                    className="btn-primary bg-rose-600 py-2.5 text-xs hover:bg-rose-700"
                                    onClick={() => applyAction(selectedDetail.incident.incidentId, "BLOCK_QUEUE_USER")}
                                    disabled={isIncidentActionApplying(selectedDetail.incident.incidentId)}
                                >
                                    {isIncidentActionApplying(selectedDetail.incident.incidentId, "BLOCK_QUEUE_USER") ? "처리 중..." : "대기열 차단"}
                                </button>
                                <button
                                    type="button"
                                    className="btn-secondary py-2.5 text-xs"
                                    onClick={() => applyAction(selectedDetail.incident.incidentId, "WARN_MEMBER")}
                                    disabled={isIncidentActionApplying(selectedDetail.incident.incidentId)}
                                >
                                    {isIncidentActionApplying(selectedDetail.incident.incidentId, "WARN_MEMBER") ? "처리 중..." : "회원 경고"}
                                </button>
                                <button
                                    type="button"
                                    className="btn-secondary py-2.5 text-xs"
                                    onClick={() => applyAction(selectedDetail.incident.incidentId, "CLEAR_QUEUE_BLOCK")}
                                    disabled={isIncidentActionApplying(selectedDetail.incident.incidentId)}
                                >
                                    {isIncidentActionApplying(selectedDetail.incident.incidentId, "CLEAR_QUEUE_BLOCK") ? "처리 중..." : "접근 복구"}
                                </button>
                            </div>
                        </div>

                        <div className="space-y-3">
                            <h3 className="flex items-center gap-2 text-xs font-semibold text-ink-muted">
                                <History className="h-3.5 w-3.5" />
                                조치 타임라인
                            </h3>
                            {!selectedDetail.actions?.length ? (
                                <PlatformEmptyState compact icon={History} title="이 사건의 조치 기록이 없습니다" />
                            ) : (
                                <div className="space-y-2.5">
                                    {selectedDetail.actions.map((action) => (
                                        <div key={action.actionLogId} className="rounded-xl border border-line bg-control/40 p-3.5 text-xs">
                                            <div className="flex items-center justify-between gap-2">
                                                <span className="font-bold text-ink">{action.actor}</span>
                                                <span className="text-[11px] text-ink-subtle">{action.createdAt}</span>
                                            </div>
                                            <p className="mt-1.5 leading-relaxed text-ink-muted">{action.description}</p>
                                        </div>
                                    ))}
                                </div>
                            )}
                        </div>
                    </div>
                ) : null}
            </SlideOverDrawer>

            {/* 제재 해제 모달 */}
            <ActionFormModal
                open={releaseDialog.open}
                onClose={closeReleaseDialog}
                title="제재 해제"
                description={`대상: ${releaseDialog.memberEmail || `#${releaseDialog.sanctionId}`}`}
                footer={
                    <>
                        <button type="button" className="btn-secondary" onClick={closeReleaseDialog} disabled={releasingSanctionId !== null}>취소</button>
                        <button type="button" className="btn-primary" onClick={confirmReleaseDialog} disabled={releasingSanctionId !== null}>
                            {releasingSanctionId !== null ? "해제 중..." : "지금 해제"}
                        </button>
                    </>
                }
            >
                <label htmlFor={releaseReasonInputId} className="mb-1.5 block text-xs font-semibold text-ink-muted">
                    제재 해제 사유
                </label>
                <textarea
                    id={releaseReasonInputId}
                    className="input-base min-h-[110px]"
                    value={releaseReasonInput}
                    onChange={(e) => setReleaseReasonInput(e.target.value.slice(0, ADMIN_ANOMALY_TEXT_LIMITS.sanctionReason))}
                    placeholder="해제 사유를 입력하세요"
                    disabled={releasingSanctionId !== null}
                    maxLength={ADMIN_ANOMALY_TEXT_LIMITS.sanctionReason}
                />
            </ActionFormModal>
        </AdminWorkspaceShell>
    );
};

export default AdminAnomalies;
