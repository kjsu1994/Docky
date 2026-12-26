import { useEffect, useMemo, useRef, useState } from "react";
import {
    AlertTriangle,
    CheckSquare,
    Clapperboard,
    Film,
    FolderSearch,
    LoaderCircle,
    RefreshCw,
    Server,
    Trash2,
    Upload,
    WandSparkles,
} from "lucide-react";
import { useAuth } from "../../contexts/AuthContext.jsx";
import { hasRole, isAdminUser } from "../../utils/authorization.js";
import { confirmAction } from "../../common/confirmAction.jsx";
import { streamingAdapter, streamingErrorMessage } from "../../adapters/streamingAdapter.js";
import { loadToast, notifyError, notifySuccess } from "../../utils/toast.js";
import { AdminWorkspaceShell } from "../../components/admin/AdminWorkspaceShell.jsx";
import {
    PlatformEmptyState,
    SegmentedTabs,
    SkeletonBlock,
    StatusBadge,
} from "../../components/ui/PlatformPrimitives.jsx";

const statusBadgeTone = {
    READY: "emerald",
    PROCESSING: "amber",
    FAILED: "rose",
    UPLOADING: "blue",
};

const phaseMeta = {
    uploading: {
        title: "파일 업로드 중",
        description: "브라우저에서 서버로 영상을 전송하고 있습니다.",
        tone: "border-blue-500/25 bg-blue-500/10 text-blue-700 dark:text-blue-300",
        icon: Upload,
    },
    server: {
        title: "서버 처리 중",
        description: "대용량 파일은 퍼센트가 잠시 멈춰 보여도 서버가 수신 중일 수 있습니다.",
        tone: "border-violet-500/25 bg-violet-500/10 text-violet-700 dark:text-violet-300",
        icon: Server,
    },
    processing: {
        title: "HLS 변환 중",
        description: "업로드가 완료되어 ffmpeg가 스트리밍 세그먼트와 썸네일을 생성하고 있습니다.",
        tone: "border-amber-500/25 bg-amber-500/10 text-amber-700 dark:text-amber-300",
        icon: WandSparkles,
    },
};

const formatFileSizeInMb = (size) => `${Math.max(1, Math.round(size / 1024 / 1024))}MB`;
const ADMIN_LIST_PAGE_SIZE = 50;
const MAX_STREAMING_BATCH_FILES = 8;

export const AdminStreamingStudio = () => {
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

    const [sourceTab, setSourceTab] = useState("upload");
    const [statusFilter, setStatusFilter] = useState("ALL");
    const [title, setTitle] = useState("");
    const [description, setDescription] = useState("");
    const [selectedFiles, setSelectedFiles] = useState([]);
    const [videos, setVideos] = useState([]);
    const [videoPage, setVideoPage] = useState(1);
    const [totalVideoCount, setTotalVideoCount] = useState(0);
    const [hasMoreVideos, setHasMoreVideos] = useState(false);
    const [loadingMoreVideos, setLoadingMoreVideos] = useState(false);
    const [inboxFiles, setInboxFiles] = useState([]);
    const [selectedInboxFiles, setSelectedInboxFiles] = useState([]);
    const [loading, setLoading] = useState(true);
    const [inboxLoading, setInboxLoading] = useState(false);
    const [uploading, setUploading] = useState(false);
    const [importingInbox, setImportingInbox] = useState(false);
    const [uploadProgress, setUploadProgress] = useState(0);
    const [uploadPhase, setUploadPhase] = useState("idle");
    const [error, setError] = useState("");

    const lastProgressAtRef = useRef(0);
    const videoRequestSeqRef = useRef(0);
    // 버그 #8 해결: stale closure 방지를 위한 ref 동기화 + 폴링 시 기존 페이지 보존
    const uploadPhaseRef = useRef("idle");
    const updateUploadPhase = (nextPhase) => {
        uploadPhaseRef.current = nextPhase;
        setUploadPhase(nextPhase);
    };

    const isSingleUpload = selectedFiles.length <= 1;
    const hasQueueWork = useMemo(
        () => videos.some((video) => video.status === "UPLOADING" || video.status === "PROCESSING"),
        [videos],
    );
    const readyInboxFiles = useMemo(
        () => inboxFiles.filter((file) => file.ready),
        [inboxFiles],
    );

    const filteredVideos = useMemo(() => {
        if (statusFilter === "ALL") return videos;
        if (statusFilter === "WORKING") {
            return videos.filter((v) => v.status === "UPLOADING" || v.status === "PROCESSING");
        }
        return videos.filter((v) => v.status === statusFilter);
    }, [statusFilter, videos]);

    const fetchVideos = async ({ silent = false, page = 1, append = false, preserveLoaded = false } = {}) => {
        const requestId = videoRequestSeqRef.current + 1;
        videoRequestSeqRef.current = requestId;
        if (append) {
            setLoadingMoreVideos(true);
        } else if (!silent) {
            setLoading(true);
        }
        setError("");
        try {
            const result = await streamingAdapter.fetchAdminVideos({ silent, page, size: ADMIN_LIST_PAGE_SIZE });
            if (videoRequestSeqRef.current !== requestId) return;
            setVideos((currentVideos) => {
                if (append) {
                    const merged = new Map(currentVideos.map((video) => [video.videoId, video]));
                    result.items.forEach((video) => merged.set(video.videoId, video));
                    return Array.from(merged.values());
                }
                if (preserveLoaded && currentVideos.length > result.items.length) {
                    // 백그라운드 폴링 시 1페이지 최신 상태를 반영하면서도 더보기로 로드한 항목 보존
                    const freshById = new Map(result.items.map((video) => [video.videoId, video]));
                    const rest = currentVideos.filter((video) => !freshById.has(video.videoId));
                    return [...result.items, ...rest];
                }
                return result.items;
            });
            if (!preserveLoaded) {
                setVideoPage(result.page);
                setHasMoreVideos(result.hasMore);
            }
            setTotalVideoCount(result.totalElements);
        } catch (err) {
            if (videoRequestSeqRef.current !== requestId) return;
            if (!append && !preserveLoaded) {
                setVideos([]);
                setTotalVideoCount(0);
                setHasMoreVideos(false);
            }
            setError(streamingErrorMessage(err, "스트리밍 관리 목록을 불러오지 못했습니다."));
        } finally {
            if (videoRequestSeqRef.current === requestId && !silent) {
                setLoading(false);
            }
            if (videoRequestSeqRef.current === requestId) {
                setLoadingMoreVideos(false);
            }
        }
    };

    const fetchInboxFiles = async ({ silent = false } = {}) => {
        if (!silent) setInboxLoading(true);
        try {
            const items = await streamingAdapter.fetchAdminInboxFiles({ silent });
            setInboxFiles(items);
            setSelectedInboxFiles((prev) => prev.filter((fileName) => items.some((item) => item.fileName === fileName && item.ready)));
        } catch (err) {
            if (!silent) {
                notifyError(streamingErrorMessage(err, "inbox 파일 목록을 불러오지 못했습니다."));
            }
            setInboxFiles([]);
            setSelectedInboxFiles([]);
        } finally {
            if (!silent) setInboxLoading(false);
        }
    };

    useEffect(() => {
        if (isAdmin) {
            fetchVideos();
            fetchInboxFiles();
        } else {
            setLoading(false);
        }
    }, [isAdmin]);

    useEffect(() => {
        if (!isAdmin || (!hasQueueWork && uploadPhase !== "processing")) {
            return undefined;
        }
        const intervalId = window.setInterval(() => {
            fetchVideos({ silent: true, preserveLoaded: true });
        }, 5000);
        return () => window.clearInterval(intervalId);
    }, [hasQueueWork, isAdmin, uploadPhase]);

    useEffect(() => {
        if (!uploading || uploadPhase !== "uploading") {
            return undefined;
        }
        const intervalId = window.setInterval(() => {
            if (!lastProgressAtRef.current) return;
            if (Date.now() - lastProgressAtRef.current > 4000) {
                updateUploadPhase("server");
            }
        }, 1000);
        return () => window.clearInterval(intervalId);
    }, [uploadPhase, uploading]);

    useEffect(() => {
        if (!uploading && !importingInbox && uploadPhase === "processing" && !hasQueueWork) {
            const timeoutId = window.setTimeout(() => {
                updateUploadPhase("idle");
                setUploadProgress(0);
            }, 1500);
            return () => window.clearTimeout(timeoutId);
        }
        return undefined;
    }, [hasQueueWork, importingInbox, uploadPhase, uploading]);

    const resetForm = () => {
        setTitle("");
        setDescription("");
        setSelectedFiles([]);
        const fileInput = document.getElementById("streaming-file-input");
        if (fileInput) fileInput.value = "";
    };

    const handleFileSelection = (event) => {
        const files = Array.from(event.target.files || []);
        if (files.length > MAX_STREAMING_BATCH_FILES) {
            notifyError(`한 번에 최대 ${MAX_STREAMING_BATCH_FILES}개 영상만 등록할 수 있습니다.`);
            setSelectedFiles(files.slice(0, MAX_STREAMING_BATCH_FILES));
            return;
        }
        setSelectedFiles(files);
    };

    const handleUpload = async (e) => {
        e.preventDefault();
        if (!selectedFiles.length) {
            notifyError("업로드할 영상 파일을 선택해주세요.");
            return;
        }
        if (selectedFiles.length > MAX_STREAMING_BATCH_FILES) {
            notifyError(`한 번에 최대 ${MAX_STREAMING_BATCH_FILES}개 영상만 등록할 수 있습니다.`);
            return;
        }

        setUploading(true);
        setUploadProgress(0);
        updateUploadPhase("uploading");
        lastProgressAtRef.current = Date.now();

        try {
            const items = await streamingAdapter.uploadAdminVideos({
                title,
                description,
                files: selectedFiles,
                onUploadProgress: (event) => {
                    lastProgressAtRef.current = Date.now();
                    if (uploadPhaseRef.current !== "uploading") {
                        updateUploadPhase("uploading");
                    }
                    if (!event?.total) return;
                    setUploadProgress(Math.min(100, Math.round((event.loaded / event.total) * 100)));
                },
            });
            const createdCount = items.length || selectedFiles.length;
            updateUploadPhase("processing");
            setUploadProgress(100);
            notifySuccess(`${createdCount}개 영상 업로드가 등록되었습니다. 서버에서 변환을 시작합니다.`);
            resetForm();
            await fetchVideos({ silent: true, preserveLoaded: true });
        } catch (err) {
            updateUploadPhase("idle");
            setUploadProgress(0);
            notifyError(streamingErrorMessage(err, "영상 업로드에 실패했습니다."));
        } finally {
            setUploading(false);
        }
    };

    const handleImportInbox = async () => {
        if (!selectedInboxFiles.length) {
            notifyError("가져올 inbox 파일을 선택해주세요.");
            return;
        }

        setImportingInbox(true);
        updateUploadPhase("processing");
        setUploadProgress(100);
        try {
            const items = await streamingAdapter.importAdminInboxFiles({
                fileNames: selectedInboxFiles,
                description,
            });
            const importedCount = items.length || selectedInboxFiles.length;
            notifySuccess(`${importedCount}개 inbox 영상 가져오기가 시작되었습니다.`);
            setSelectedInboxFiles([]);
            await Promise.all([
                fetchVideos({ silent: true, preserveLoaded: true }),
                fetchInboxFiles({ silent: true }),
            ]);
        } catch (err) {
            updateUploadPhase("idle");
            setUploadProgress(0);
            notifyError(streamingErrorMessage(err, "inbox 파일 가져오기에 실패했습니다."));
        } finally {
            setImportingInbox(false);
        }
    };

    const toggleInboxSelection = (fileName) => {
        setSelectedInboxFiles((prev) => {
            if (prev.includes(fileName)) {
                return prev.filter((item) => item !== fileName);
            }
            if (prev.length >= MAX_STREAMING_BATCH_FILES) {
                notifyError(`한 번에 최대 ${MAX_STREAMING_BATCH_FILES}개 영상만 가져올 수 있습니다.`);
                return prev;
            }
            return [...prev, fileName];
        });
    };

    const handleDelete = async (videoId) => {
        const confirmed = await confirmAction({
            title: "영상을 삭제할까요?",
            description: "원본, HLS 파일, 썸네일이 함께 제거됩니다.",
            confirmText: "삭제",
        });
        if (!confirmed) return;
        let toastApi = null;
        let toastId = null;
        try {
            toastApi = await loadToast();
            toastId = toastApi.loading("영상을 삭제하는 중입니다...");
        } catch {
            // Ignore toast runtime fallback
        }
        try {
            await streamingAdapter.deleteAdminVideo(videoId);
            await fetchVideos({ silent: true });
            if (toastApi && toastId) {
                toastApi.success("영상이 삭제되었습니다.", { id: toastId });
            } else {
                notifySuccess("영상이 삭제되었습니다.");
            }
        } catch (err) {
            const message = streamingErrorMessage(err, "영상 삭제에 실패했습니다.");
            if (toastApi && toastId) {
                toastApi.error(message, { id: toastId });
            } else {
                notifyError(message);
            }
        }
    };

    if (!isAdmin) {
        return (
            <section className="surface-panel mx-auto max-w-md space-y-4 p-8 text-center">
                <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-rose-500/12 text-rose-600 dark:text-rose-400">
                    <AlertTriangle className="h-6 w-6" />
                </div>
                <h1 className="text-lg font-bold text-ink">관리자 전용 페이지</h1>
                <p className="text-sm text-ink-muted">관리자 또는 마스터 권한이 필요합니다.</p>
            </section>
        );
    }

    const currentPhaseMeta = uploadPhase !== "idle" ? phaseMeta[uploadPhase] : null;
    const CurrentPhaseIcon = currentPhaseMeta?.icon || LoaderCircle;

    return (
        <AdminWorkspaceShell
            title="스트리밍 스튜디오"
            description="웹 직접 업로드와 서버 inbox 반입, HLS 변환 현황을 한 곳에서 관리합니다."
            isMaster={isMaster}
            actions={
                <button
                    type="button"
                    onClick={() => {
                        fetchVideos();
                        fetchInboxFiles();
                    }}
                    disabled={loading || inboxLoading}
                    className="btn-secondary"
                >
                    <RefreshCw className={`h-4 w-4 ${loading || inboxLoading ? "animate-spin" : ""}`} />
                    전체 새로고침
                </button>
            }
        >
            {currentPhaseMeta ? (
                <div className={`rounded-2xl border p-4 sm:p-5 ${currentPhaseMeta.tone}`}>
                    <div className="flex flex-wrap items-start justify-between gap-3">
                        <div className="flex items-start gap-3">
                            <span className="mt-0.5 flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-surface/80">
                                <CurrentPhaseIcon className={`h-4 w-4 ${uploadPhase === "processing" ? "animate-pulse" : ""}`} />
                            </span>
                            <div>
                                <div className="text-sm font-bold">{currentPhaseMeta.title}</div>
                                <div className="mt-0.5 text-xs opacity-85">{currentPhaseMeta.description}</div>
                            </div>
                        </div>
                        <span className="rounded-lg bg-surface/80 px-3 py-1 text-xs font-bold tabular-nums">
                            {uploadPhase === "processing" ? (hasQueueWork ? "변환 진행 중" : "완료 반영 중") : `${uploadProgress}%`}
                        </span>
                    </div>
                    {uploadPhase !== "processing" ? (
                        <div className="mt-3.5 h-1.5 overflow-hidden rounded-full bg-surface/60">
                            <div className="h-full rounded-full bg-current transition-all duration-300" style={{ width: `${Math.max(uploadProgress, 2)}%` }} />
                        </div>
                    ) : null}
                </div>
            ) : null}

            <div className="grid grid-cols-1 gap-5 xl:grid-cols-[380px_minmax(0,1fr)]">
                {/* Left: Upload / Inbox switcher */}
                <div className="surface-panel space-y-5 p-5 sm:p-6">
                    <SegmentedTabs
                        ariaLabel="영상 등록 방식"
                        value={sourceTab}
                        onChange={setSourceTab}
                        className="w-full"
                        items={[
                            { value: "upload", label: "직접 업로드", icon: Upload },
                            { value: "inbox", label: "inbox 반입", icon: FolderSearch, count: readyInboxFiles.length },
                        ]}
                    />

                    {sourceTab === "upload" ? (
                        <form onSubmit={handleUpload} className="space-y-4">
                            <p className="text-xs leading-relaxed text-ink-muted">
                                지원 형식: MP4, MOV, MKV, WEBM (최대 3GB, 1회 최대 {MAX_STREAMING_BATCH_FILES}개). 여러 파일 선택 시 제목을 비워두면 파일명으로 자동 등록됩니다.
                            </p>
                            <input
                                className="input-base"
                                value={title}
                                onChange={(e) => setTitle(e.target.value)}
                                placeholder={isSingleUpload ? "영상 제목 (선택)" : "일괄 업로드 시 비워두면 파일명으로 자동 생성"}
                                maxLength={200}
                            />
                            <textarea
                                className="input-base min-h-[100px]"
                                value={description}
                                onChange={(e) => setDescription(e.target.value)}
                                placeholder="영상 설명 (선택)"
                                maxLength={1000}
                            />
                            <div className="rounded-xl border border-dashed border-line-strong bg-control/50 p-4">
                                <input
                                    id="streaming-file-input"
                                    type="file"
                                    multiple
                                    accept=".mp4,.mov,.mkv,.webm,video/mp4,video/quicktime,video/x-matroska,video/webm"
                                    onChange={handleFileSelection}
                                    className="block w-full text-xs font-medium text-ink-muted file:mr-3 file:rounded-lg file:border-0 file:bg-[#3182f6] file:px-3.5 file:py-2 file:text-xs file:font-semibold file:text-white hover:file:bg-[#1b64da]"
                                />
                                {selectedFiles.length ? (
                                    <div className="mt-3.5 space-y-1.5">
                                        <div className="text-[11px] font-semibold text-ink-muted">선택된 파일 {selectedFiles.length}개</div>
                                        <div className="max-h-36 space-y-1.5 overflow-auto pr-1">
                                            {selectedFiles.map((file) => (
                                                <div key={`${file.name}-${file.size}`} className="flex items-center justify-between rounded-lg border border-line bg-surface px-3 py-1.5 text-xs text-ink">
                                                    <span className="truncate pr-2 font-medium">{file.name}</span>
                                                    <span className="shrink-0 tabular-nums text-ink-subtle">{formatFileSizeInMb(file.size)}</span>
                                                </div>
                                            ))}
                                        </div>
                                    </div>
                                ) : null}
                            </div>

                            <button type="submit" disabled={uploading || importingInbox} className="btn-primary w-full py-3">
                                <Upload className="h-4 w-4" />
                                {uploading ? "업로드 처리 중..." : `영상 ${selectedFiles.length > 1 ? "일괄 업로드 시작" : "업로드 시작"}`}
                            </button>
                        </form>
                    ) : (
                        <div className="space-y-4">
                            <div className="flex items-center justify-between gap-2">
                                <p className="text-xs text-ink-muted">`/data/streaming/inbox` 폴더 스캔</p>
                                <button
                                    type="button"
                                    onClick={() => fetchInboxFiles()}
                                    disabled={inboxLoading}
                                    className="btn-secondary py-1.5 text-xs"
                                >
                                    <FolderSearch className={`h-3.5 w-3.5 ${inboxLoading ? "animate-spin" : ""}`} />
                                    스캔
                                </button>
                            </div>

                            <div className="rounded-xl border border-line bg-control/50 px-3.5 py-2.5 text-xs leading-relaxed text-ink-muted">
                                대용량 파일은 inbox 폴더에 직접 복사한 뒤 선택 반입하세요. 복사 중인 파일(최근 10초 수정)은 자동 제외됩니다.
                            </div>

                            {!inboxFiles.length ? (
                                <PlatformEmptyState compact icon={FolderSearch} title="스캔된 inbox 파일이 없습니다" />
                            ) : (
                                <div className="max-h-[300px] space-y-2 overflow-auto pr-1">
                                    {inboxFiles.map((file) => {
                                        const selected = selectedInboxFiles.includes(file.fileName);
                                        return (
                                            <label
                                                key={file.fileName}
                                                className={`block cursor-pointer rounded-xl border p-3 transition ${
                                                    selected
                                                        ? "border-primary-500/45 bg-primary-500/8"
                                                        : "border-line bg-control/35 hover:border-line-strong"
                                                }`}
                                            >
                                                <div className="flex items-start justify-between gap-2.5">
                                                    <div className="flex min-w-0 items-start gap-2.5">
                                                        <input
                                                            type="checkbox"
                                                            className="mt-1 h-4 w-4 rounded border-line text-primary-600"
                                                            checked={selected}
                                                            disabled={!file.ready}
                                                            onChange={() => toggleInboxSelection(file.fileName)}
                                                        />
                                                        <div className="min-w-0">
                                                            <div className="truncate text-xs font-bold text-ink">{file.fileName}</div>
                                                            <div className="mt-0.5 text-[11px] text-ink-muted">
                                                                {file.sourceExtension?.toUpperCase() || "-"} · {file.fileSize ? formatFileSizeInMb(file.fileSize) : "-"}
                                                            </div>
                                                            {!file.ready ? (
                                                                <p className="mt-1.5 text-[11px] font-semibold text-amber-700 dark:text-amber-300">
                                                                    {file.blockedReason || "현재 가져올 수 없는 파일입니다."}
                                                                </p>
                                                            ) : null}
                                                        </div>
                                                    </div>
                                                    <StatusBadge tone={file.ready ? "emerald" : "neutral"}>
                                                        {file.ready ? "반입 가능" : "대기"}
                                                    </StatusBadge>
                                                </div>
                                            </label>
                                        );
                                    })}
                                </div>
                            )}

                            <div className="flex items-center justify-between gap-2 border-t border-line pt-3">
                                <span className="text-xs text-ink-muted">
                                    선택 <b className="tabular-nums text-ink">{selectedInboxFiles.length}</b> / {MAX_STREAMING_BATCH_FILES}
                                </span>
                                <button
                                    type="button"
                                    onClick={handleImportInbox}
                                    disabled={importingInbox || !selectedInboxFiles.length}
                                    className="btn-primary py-2 text-xs"
                                >
                                    <CheckSquare className="h-3.5 w-3.5" />
                                    {importingInbox ? "가져오는 중..." : "선택 파일 가져오기"}
                                </button>
                            </div>
                        </div>
                    )}
                </div>

                {/* Right: Video Status & Conversion Queue */}
                <div className="surface-panel space-y-4 p-5 sm:p-6">
                    <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                        <div>
                            <div className="flex items-center gap-2">
                                <h2 className="text-base font-bold text-ink">업로드 · 변환 현황</h2>
                                <StatusBadge tone="neutral">
                                    {totalVideoCount > videos.length ? `${videos.length}/${totalVideoCount}개` : `${videos.length}개`}
                                </StatusBadge>
                            </div>
                            <p className="mt-0.5 text-xs text-ink-muted">원본 보관, HLS 변환, 썸네일 생성 상태를 확인합니다.</p>
                        </div>

                        <SegmentedTabs
                            ariaLabel="영상 상태 필터"
                            value={statusFilter}
                            onChange={setStatusFilter}
                            items={[
                                { value: "ALL", label: "전체", count: videos.length },
                                { value: "READY", label: "준비 완료", count: videos.filter((v) => v.status === "READY").length },
                                { value: "WORKING", label: "변환 중", count: videos.filter((v) => v.status === "PROCESSING" || v.status === "UPLOADING").length },
                                { value: "FAILED", label: "실패", count: videos.filter((v) => v.status === "FAILED").length },
                            ]}
                        />
                    </div>

                    {loading ? (
                        <div className="space-y-3">
                            {[0, 1, 2].map((idx) => <SkeletonBlock key={idx} className="h-28" />)}
                        </div>
                    ) : error ? (
                        <div role="alert" className="rounded-xl border border-rose-500/25 bg-rose-500/10 p-5 text-sm font-semibold text-rose-700 dark:text-rose-300">
                            {error}
                        </div>
                    ) : !filteredVideos.length ? (
                        <PlatformEmptyState
                            icon={Clapperboard}
                            title={videos.length ? "선택한 상태의 영상이 없습니다" : "업로드된 영상이 없습니다"}
                            description={videos.length ? "필터를 전체로 변경해 보세요." : "왼쪽에서 첫 영상을 업로드하거나 inbox에서 반입하세요."}
                        />
                    ) : (
                        <>
                            <div className="max-h-[760px] space-y-2.5 overflow-auto pr-1">
                                {filteredVideos.map((video) => (
                                    <div key={video.videoId} className="rounded-xl border border-line bg-control/35 p-3.5 transition hover:border-line-strong">
                                        <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
                                            <div className="flex min-w-0 items-start gap-3.5">
                                                {video.thumbnailUrl ? (
                                                    <img
                                                        src={video.thumbnailUrl}
                                                        alt={video.title}
                                                        className="h-20 w-32 shrink-0 rounded-lg border border-line bg-control object-cover"
                                                        loading="lazy"
                                                        decoding="async"
                                                    />
                                                ) : (
                                                    <div className="flex h-20 w-32 shrink-0 items-center justify-center rounded-lg border border-line bg-control text-ink-subtle">
                                                        <Film className="h-5 w-5" />
                                                    </div>
                                                )}
                                                <div className="min-w-0">
                                                    <div className="line-clamp-2 text-sm font-bold text-ink">{video.title}</div>
                                                    <div className="mt-2 flex flex-wrap items-center gap-2 text-[11px] text-ink-muted">
                                                        <StatusBadge tone={statusBadgeTone[video.status] || "neutral"} dot>
                                                            {video.statusLabel}
                                                        </StatusBadge>
                                                        <span>{video.sourceExtension?.toUpperCase() || "-"}</span>
                                                        <span>{video.fileSize ? formatFileSizeInMb(video.fileSize) : "-"}</span>
                                                        <span>{video.durationSeconds ? `${video.durationSeconds}초` : "재생시간 미확정"}</span>
                                                    </div>
                                                    {video.failureReason ? (
                                                        <div className="mt-2 rounded-lg border border-rose-500/25 bg-rose-500/10 px-2.5 py-1.5 text-xs font-medium text-rose-700 dark:text-rose-300">
                                                            실패 사유: {video.failureReason}
                                                        </div>
                                                    ) : null}
                                                </div>
                                            </div>
                                            <button
                                                type="button"
                                                onClick={() => handleDelete(video.videoId)}
                                                className="inline-flex shrink-0 items-center gap-1.5 rounded-lg border border-rose-500/25 bg-rose-500/10 px-3 py-1.5 text-xs font-semibold text-rose-700 transition hover:bg-rose-500/15 dark:text-rose-300"
                                            >
                                                <Trash2 className="h-3.5 w-3.5" />
                                                삭제
                                            </button>
                                        </div>
                                    </div>
                                ))}
                            </div>
                            {hasMoreVideos ? (
                                <div className="flex justify-center pt-2">
                                    <button
                                        type="button"
                                        onClick={() => fetchVideos({ silent: true, page: videoPage + 1, append: true })}
                                        disabled={loadingMoreVideos}
                                        className="btn-secondary"
                                    >
                                        <RefreshCw className={`h-4 w-4 ${loadingMoreVideos ? "animate-spin" : ""}`} />
                                        {loadingMoreVideos ? "불러오는 중..." : "더 보기"}
                                    </button>
                                </div>
                            ) : null}
                        </>
                    )}
                </div>
            </div>
        </AdminWorkspaceShell>
    );
};

export default AdminStreamingStudio;
