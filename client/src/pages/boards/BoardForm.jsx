import { useEffect, useRef, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import {
    ArrowLeft,
    Bold,
    FileText,
    Image as ImageIcon,
    Italic,
    Link as LinkIcon,
    List,
    ListOrdered,
    Quote,
    Underline,
    Upload,
    X,
} from "lucide-react";
import { useAuth } from "../../contexts/AuthContext.jsx";
import {
    BOARD_ATTACHMENT_LIMITS,
    BOARD_CONTENT_MAX_LENGTH,
    BOARD_TITLE_MAX_LENGTH,
    boardAdapter,
    boardErrorMessage,
    validateBoardAttachmentSelection,
} from "../../adapters/boardAdapter.js";
import { promptAction } from "../../common/promptAction.jsx";
import { canManageByOwnerOrAdmin } from "../../utils/authorization.js";
import { formatFileSize, isImageFile, normalizeContentImageUrls, sanitizeBoardContentHtml } from "../../utils/helpers.js";
import { logClientError } from "../../utils/clientDiagnostics.js";
import { notifyError, notifyLoading, notifySuccess } from "../../utils/toast.js";

const hasRole = (roles, roleName) => {
    if (!roles) return false;
    if (Array.isArray(roles)) return roles.includes(roleName);
    return String(roles).includes(roleName);
};

const getFileIdValue = (file) =>
    file?.file_id ??
    file?.fileId ??
    file?.upload_id ??
    file?.uploadId ??
    file?.id ??
    null;

const isHeicLikeFile = (file) => {
    const type = (file?.type || "").toLowerCase();
    const name = (file?.name || "").toLowerCase();
    return type.includes("heic") || type.includes("heif") || name.endsWith(".heic") || name.endsWith(".heif");
};

const escapeAttribute = (value) =>
    String(value)
        .replace(/&/g, "&amp;")
        .replace(/"/g, "&quot;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;");

const formatBoardLimitNumber = (value) => value.toLocaleString("ko-KR");
const BOARD_CONTENT_IMAGE_ACCEPT = "image/jpeg,image/png,image/gif,image/webp,image/bmp";
const draftStorageKey = (kind) => `docky.board.draft.${kind || "FREE_BOARD"}`;

export const BoardForm = () => {
    const { kind, boardId } = useParams();
    const navigate = useNavigate();
    const { user } = useAuth();
    const isEdit = Boolean(boardId);
    const isAdmin =
        hasRole(user?.roles, "ROLE_ADMIN") ||
        hasRole(user?.role, "ROLE_ADMIN") ||
        hasRole(user?.member?.roles, "ROLE_ADMIN");

    const [title, setTitle] = useState("");
    const [publishAsNotice, setPublishAsNotice] = useState(kind === "ADMIN_NOTICE");
    const [attachFiles, setAttachFiles] = useState([]);
    const [existingFiles, setExistingFiles] = useState([]);
    const [deletedExistingFileIds, setDeletedExistingFileIds] = useState([]);
    const [contentLength, setContentLength] = useState(0);
    const [saving, setSaving] = useState(false);
    const [loadingBoard, setLoadingBoard] = useState(isEdit);
    const [loadFailed, setLoadFailed] = useState(false);
    const [isDraggingImage, setIsDraggingImage] = useState(false);
    const [hasUnsavedDraft, setHasUnsavedDraft] = useState(false);
    const [draftRestored, setDraftRestored] = useState(false);

    const editorRef = useRef(null);
    const imageInputRef = useRef(null);
    const loadedBoardIdRef = useRef(null);
    const savedSelectionRef = useRef(null);

    useEffect(() => {
        if (kind === "ADMIN_NOTICE" && !isAdmin) {
            notifyError("공지사항은 관리자만 작성할 수 있습니다.");
            navigate(`/app/boards/${kind}`, { replace: true });
        }
    }, [kind, isAdmin, navigate]);

    useEffect(() => {
        if (!isEdit || !boardId || loadedBoardIdRef.current === boardId) return;

        let mounted = true;
        setLoadingBoard(true);
        setLoadFailed(false);

        boardAdapter.fetchBoardDetail(boardId, { trackView: false })
            .then((board) => {
                if (!mounted) return;
                const canManage = canManageByOwnerOrAdmin(user, board.member, {
                    ownerName: board.board_creator || board.boardCreator || "",
                    userName: user?.name || "",
                });
                if (!canManage) {
                    notifyError("수정 권한이 없습니다.");
                    navigate(`/app/boards/${kind}/${boardId}`, { replace: true });
                    return;
                }

                setTitle(board.title || "");
                setPublishAsNotice(Boolean(board.is_notice || board.isNotice || kind === "ADMIN_NOTICE"));
                const files = board.uploadDto || board.upload_dto || [];
                setExistingFiles(Array.isArray(files) ? files : []);
                setDeletedExistingFileIds([]);
                if (editorRef.current) {
                    const sanitizedContents = sanitizeBoardContentHtml(normalizeContentImageUrls(board.contents || board.content || ""));
                    editorRef.current.innerHTML = sanitizedContents;
                    setContentLength(sanitizedContents.length);
                }
                loadedBoardIdRef.current = boardId;
            })
            .catch((error) => {
                logClientError("boards.form.load", error);
                if (mounted) setLoadFailed(true);
                notifyError(boardErrorMessage(error, "게시글 로딩 실패"));
            })
            .finally(() => {
                if (mounted) setLoadingBoard(false);
            });

        return () => {
            mounted = false;
        };
    }, [isEdit, boardId, user, kind, navigate]);

    // 새 글 작성 시 자동 임시저장 복원
    useEffect(() => {
        if (isEdit || typeof window === "undefined") return;
        try {
            const raw = window.localStorage?.getItem(draftStorageKey(kind));
            if (!raw) return;
            const parsed = JSON.parse(raw);
            if (parsed && (parsed.title || parsed.html)) {
                setTitle(String(parsed.title || "").slice(0, BOARD_TITLE_MAX_LENGTH));
                if (editorRef.current && parsed.html) {
                    const safeHtml = sanitizeBoardContentHtml(String(parsed.html));
                    editorRef.current.innerHTML = safeHtml;
                    setContentLength(safeHtml.length);
                }
                setDraftRestored(true);
                setHasUnsavedDraft(true);
            }
        } catch {
            // Ignore malformed draft
        }
    }, [isEdit, kind]);

    // 새 글 자동 임시저장 (디바운스)
    useEffect(() => {
        if (isEdit || typeof window === "undefined") return undefined;
        const timer = window.setTimeout(() => {
            const html = sanitizeBoardContentHtml(editorRef.current?.innerHTML || "");
            const hasContent = Boolean(title.trim() || editorRef.current?.innerText.trim() || /<img\b/i.test(html));
            setHasUnsavedDraft(hasContent);
            try {
                if (hasContent) {
                    window.localStorage?.setItem(draftStorageKey(kind), JSON.stringify({ title, html }));
                } else {
                    window.localStorage?.removeItem(draftStorageKey(kind));
                }
            } catch {
                // Ignore quota errors
            }
        }, 800);
        return () => window.clearTimeout(timer);
    }, [isEdit, kind, title, contentLength]);

    useEffect(() => {
        if (!hasUnsavedDraft || saving || typeof window === "undefined") return undefined;
        const onBeforeUnload = (event) => {
            event.preventDefault();
            event.returnValue = "";
        };
        window.addEventListener("beforeunload", onBeforeUnload);
        return () => window.removeEventListener("beforeunload", onBeforeUnload);
    }, [hasUnsavedDraft, saving]);

    const focusEditor = () => {
        editorRef.current?.focus();
    };

    const updateContentLength = () => {
        setContentLength(sanitizeBoardContentHtml(editorRef.current?.innerHTML || "").length);
    };

    const runCommand = (command, value = null) => {
        focusEditor();
        document.execCommand(command, false, value);
        updateContentLength();
    };

    const insertHtml = (html) => {
        focusEditor();
        document.execCommand("insertHTML", false, html);
        updateContentLength();
    };

    const insertLink = async () => {
        const selection = window.getSelection?.();
        if (selection && selection.rangeCount > 0) {
            savedSelectionRef.current = selection.getRangeAt(0).cloneRange();
        }
        const rawUrl = await promptAction({
            title: "링크 삽입",
            label: "URL",
            placeholder: "https://example.com",
            confirmText: "삽입",
            required: true,
            maxLength: 500,
        });
        if (!rawUrl) return;

        const trimmed = rawUrl.trim();
        const href = /^https?:\/\//i.test(trimmed) ? trimmed : `https://${trimmed}`;
        focusEditor();
        if (savedSelectionRef.current && selection) {
            try {
                selection.removeAllRanges();
                selection.addRange(savedSelectionRef.current);
            } catch {
                // Fallback to insertion at caret
            }
        }
        const selectedText = selection?.toString?.() || "";
        if (selectedText) {
            runCommand("createLink", href);
        } else {
            insertHtml(`<a href="${escapeAttribute(href)}" target="_blank" rel="noopener noreferrer">${escapeAttribute(href)}</a>`);
        }
        savedSelectionRef.current = null;
    };

    const uploadImageToServer = async (file) => {
        if (isHeicLikeFile(file)) {
            notifyError("HEIC/HEIF 이미지는 JPG 또는 PNG로 변경 후 업로드해주세요.");
            return;
        }
        if (file.size > 5 * 1024 * 1024) {
            notifyError("이미지 크기는 5MB 이하여야 합니다.");
            return;
        }

        const loadingToast = await notifyLoading("이미지 업로드 중...");
        try {
            const imageUrl = await boardAdapter.uploadContentImage(file);
            if (!imageUrl) throw new Error("uploaded image url missing");

            insertHtml(`<img src="${escapeAttribute(imageUrl)}" alt="본문 이미지" />`);
            loadingToast.success("이미지 삽입 완료");
        } catch (error) {
            logClientError("boards.form.imageUpload", error);
            loadingToast.error(boardErrorMessage(error, "이미지 업로드 실패"));
        }
    };

    const handleToolbarImageChange = async (event) => {
        const files = Array.from(event.target.files || []);
        event.target.value = "";
        for (const file of files) {
            await uploadImageToServer(file);
        }
    };

    const handlePaste = async (event) => {
        const items = Array.from(event.clipboardData?.items || []);
        const imageItems = items.filter((item) => item.type.startsWith("image/"));
        if (imageItems.length === 0) return;

        event.preventDefault();
        for (const item of imageItems) {
            const file = item.getAsFile();
            if (file) await uploadImageToServer(file);
        }
    };

    const handleDrop = async (event) => {
        setIsDraggingImage(false);
        const imageFiles = Array.from(event.dataTransfer?.files || []).filter((file) => file.type.startsWith("image/"));
        if (imageFiles.length === 0) return;

        event.preventDefault();
        for (const file of imageFiles) {
            await uploadImageToServer(file);
        }
    };

    const handleFileChange = (event) => {
        const nextFiles = Array.from(event.target.files || []);
        const validation = validateBoardAttachmentSelection({
            existingFiles,
            attachFiles,
            incomingFiles: nextFiles,
        });
        if (!validation.valid) {
            notifyError(validation.message);
            event.target.value = "";
            return;
        }

        setAttachFiles((prev) => [...prev, ...nextFiles]);
        event.target.value = "";
    };

    const removeFile = (index) => {
        setAttachFiles((prev) => prev.filter((_, currentIndex) => currentIndex !== index));
    };

    const removeExistingFile = (file) => {
        const fileId = getFileIdValue(file);
        if (!fileId) return;

        setExistingFiles((prev) => prev.filter((item) => getFileIdValue(item) !== fileId));
        setDeletedExistingFileIds((prev) => (prev.includes(fileId) ? prev : [...prev, fileId]));
    };

    const buildSubmitFormData = (sanitizedContents) => {
        const formData = new FormData();
        formData.append("title", title.trim());
        formData.append("contents", sanitizedContents);
        attachFiles.forEach((file) => formData.append("files", file));

        if (isAdmin && (kind === "ADMIN_NOTICE" || publishAsNotice)) {
            formData.append("isNotice", "true");
            formData.append("notice", "true");
            formData.append("adminPost", "true");
        }
        return formData;
    };

    const clearLocalDraft = () => {
        if (typeof window === "undefined") return;
        try {
            window.localStorage?.removeItem(draftStorageKey(kind));
        } catch {
            // Ignore
        }
        setHasUnsavedDraft(false);
        setDraftRestored(false);
    };

    const handleSubmit = async (event) => {
        event.preventDefault();
        if (isEdit && loadFailed) {
            notifyError("게시글을 불러오지 못해 저장할 수 없습니다. 다시 불러와 주세요.");
            return;
        }

        if (!title.trim()) {
            notifyError("제목을 입력해주세요.");
            return;
        }
        const sanitizedContents = sanitizeBoardContentHtml(editorRef.current?.innerHTML || "");
        const hasVisibleContent = Boolean(editorRef.current?.innerText.trim() || /<img\b/i.test(sanitizedContents));
        if (!hasVisibleContent) {
            notifyError("내용 또는 이미지를 입력해주세요.");
            return;
        }
        if (sanitizedContents.length > BOARD_CONTENT_MAX_LENGTH) {
            notifyError(`본문은 ${formatBoardLimitNumber(BOARD_CONTENT_MAX_LENGTH)}자 이하로 작성해주세요.`);
            setContentLength(sanitizedContents.length);
            return;
        }

        setSaving(true);
        try {
            if (isEdit) {
                await Promise.all(deletedExistingFileIds.map((fileId) => boardAdapter.deleteBoardFile(boardId, fileId)));
                await boardAdapter.updateBoard(boardId, buildSubmitFormData(sanitizedContents));
                notifySuccess("게시글이 수정되었습니다.");
            } else {
                await boardAdapter.createBoard(kind, buildSubmitFormData(sanitizedContents));
                clearLocalDraft();
                notifySuccess("게시글이 등록되었습니다.");
            }

            setHasUnsavedDraft(false);
            navigate(`/app/boards/${kind}`);
        } catch (error) {
            logClientError("boards.form.save", error);
            notifyError(boardErrorMessage(error, "저장 실패"));
        } finally {
            setSaving(false);
        }
    };

    const editorDisabled = saving || loadingBoard || (isEdit && loadFailed);
    const attachmentCount = existingFiles.length + attachFiles.length;
    const attachmentLimitReached = attachmentCount >= BOARD_ATTACHMENT_LIMITS.maxFiles;

    return (
        <div className="space-y-6">
            <div className="flex items-center justify-between">
                <h1 className="text-2xl font-bold text-ink">
                    {isEdit ? "게시글 수정" : "게시글 작성"}
                </h1>
                <button type="button" onClick={() => navigate(`/app/boards/${kind}`)} className="btn-secondary">
                    <ArrowLeft className="mr-2 inline h-4 w-4" />
                    목록으로
                </button>
            </div>

            {draftRestored && !isEdit && (
                <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-primary-500/30 bg-primary-500/10 px-4 py-2.5 text-xs font-bold text-primary-700 dark:text-primary-300">
                    <span>임시 저장된 초안을 복원했습니다.</span>
                    <button
                        type="button"
                        onClick={() => {
                            setTitle("");
                            if (editorRef.current) editorRef.current.innerHTML = "";
                            setContentLength(0);
                            clearLocalDraft();
                        }}
                        className="underline"
                    >
                        초안 지우기
                    </button>
                </div>
            )}

            {isEdit && loadFailed && (
                <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-rose-500/30 bg-rose-500/10 px-4 py-3 text-sm font-bold text-rose-700 dark:text-rose-300">
                    <span>기존 게시글을 불러오지 못했습니다. 데이터 손실 방지를 위해 저장이 비활성화되었습니다.</span>
                    <button
                        type="button"
                        onClick={() => {
                            loadedBoardIdRef.current = null;
                            window.location.reload();
                        }}
                        className="btn-secondary py-1.5 text-xs"
                    >
                        다시 불러오기
                    </button>
                </div>
            )}

            <form onSubmit={handleSubmit} className="space-y-6">
                <div className="surface-card space-y-6 p-4 sm:p-8">
                    {isAdmin && kind !== "ADMIN_NOTICE" && (
                        <label className="inline-flex cursor-pointer items-center gap-2 rounded-xl border border-amber-500/30 bg-amber-500/10 px-3 py-2 text-xs font-bold text-amber-800 dark:text-amber-300">
                            <input
                                type="checkbox"
                                checked={publishAsNotice}
                                onChange={(event) => setPublishAsNotice(event.target.checked)}
                                className="h-4 w-4 rounded"
                            />
                            <span>관리자 공지로 등록</span>
                        </label>
                    )}
                    <div>
                        <label className="mb-2 block text-sm font-semibold text-ink-muted">제목</label>
                        <input
                            type="text"
                            value={title}
                            onChange={(event) => setTitle(event.target.value.slice(0, BOARD_TITLE_MAX_LENGTH))}
                            className="input-base"
                            placeholder="제목을 입력하세요"
                            disabled={editorDisabled}
                            maxLength={BOARD_TITLE_MAX_LENGTH}
                            required
                        />
                        <div className="mt-1 text-right text-xs font-medium text-ink-subtle">
                            제목 {title.length}/{BOARD_TITLE_MAX_LENGTH}자
                        </div>
                    </div>

                    <div>
                        <label className="mb-2 block text-sm font-semibold text-ink-muted">
                            내용
                            <span className="ml-2 text-xs font-normal text-ink-subtle">
                                이미지 복사-붙여넣기 / 드래그앤드롭 지원 (최대 5MB)
                            </span>
                        </label>

                        <div className={`overflow-hidden rounded-xl border bg-surface transition-colors ${isDraggingImage ? "border-primary-500 ring-4 ring-primary-500/20" : "border-line"}`}>
                            <div className="flex flex-wrap gap-1 border-b border-line bg-control p-2">
                                <ToolbarButton label="굵게" icon={<Bold className="h-4 w-4" />} onClick={() => runCommand("bold")} disabled={editorDisabled} />
                                <ToolbarButton label="기울임" icon={<Italic className="h-4 w-4" />} onClick={() => runCommand("italic")} disabled={editorDisabled} />
                                <ToolbarButton label="밑줄" icon={<Underline className="h-4 w-4" />} onClick={() => runCommand("underline")} disabled={editorDisabled} />
                                <ToolbarButton label="번호 목록" icon={<ListOrdered className="h-4 w-4" />} onClick={() => runCommand("insertOrderedList")} disabled={editorDisabled} />
                                <ToolbarButton label="글머리 목록" icon={<List className="h-4 w-4" />} onClick={() => runCommand("insertUnorderedList")} disabled={editorDisabled} />
                                <ToolbarButton label="인용" icon={<Quote className="h-4 w-4" />} onClick={() => runCommand("formatBlock", "blockquote")} disabled={editorDisabled} />
                                <ToolbarButton label="링크" icon={<LinkIcon className="h-4 w-4" />} onClick={insertLink} disabled={editorDisabled} />
                                <ToolbarButton label="이미지" icon={<ImageIcon className="h-4 w-4" />} onClick={() => imageInputRef.current?.click()} disabled={editorDisabled} />
                            </div>
                            <div
                                ref={editorRef}
                                contentEditable={!editorDisabled}
                                suppressContentEditableWarning
                                data-placeholder={loadingBoard ? "게시글을 불러오는 중..." : "내용을 입력하세요."}
                                className="rich-board-editor min-h-[300px] px-4 py-3 leading-7 text-ink outline-none"
                                onInput={updateContentLength}
                                onPaste={handlePaste}
                                onDrop={handleDrop}
                                onDragEnter={() => setIsDraggingImage(true)}
                                onDragLeave={() => setIsDraggingImage(false)}
                                onDragOver={(event) => event.preventDefault()}
                            />
                            <input
                                ref={imageInputRef}
                                type="file"
                                accept={BOARD_CONTENT_IMAGE_ACCEPT}
                                multiple
                                className="hidden"
                                onChange={handleToolbarImageChange}
                            />
                        </div>
                        <div className={`mt-1 text-right text-xs font-medium ${contentLength > BOARD_CONTENT_MAX_LENGTH ? "text-red-500" : "text-ink-subtle"}`}>
                            본문 {formatBoardLimitNumber(contentLength)}/{formatBoardLimitNumber(BOARD_CONTENT_MAX_LENGTH)}자
                        </div>
                    </div>

                    <div>
                        <label className="mb-2 block text-sm font-semibold text-ink-muted">
                            첨부파일
                            <span className="ml-2 text-xs font-normal text-ink-subtle">
                                (본문 외 추가 첨부, 최대 {BOARD_ATTACHMENT_LIMITS.maxFiles}개 / 파일당 20MB)
                            </span>
                        </label>
                        <div className="space-y-3">
                            {isEdit && existingFiles.length > 0 && (
                                <FileList
                                    title="기존 첨부파일"
                                    files={existingFiles}
                                    tone="amber"
                                    onRemove={removeExistingFile}
                                />
                            )}

                            <label
                                className={`flex items-center justify-center gap-2 rounded-xl border-2 border-dashed p-4 transition-all ${
                                    editorDisabled || attachmentLimitReached
                                        ? "cursor-not-allowed border-line bg-control text-ink-subtle"
                                        : "cursor-pointer border-line-strong hover:border-primary-500 hover:bg-primary-500/10"
                                }`}
                            >
                                <Upload className="h-5 w-5 text-ink-subtle" />
                                <span className="text-sm text-ink-muted">
                                    {attachmentLimitReached ? "첨부파일 최대 개수 도달" : "클릭하여 파일 선택"}
                                </span>
                                <input type="file" multiple onChange={handleFileChange} className="hidden" disabled={editorDisabled || attachmentLimitReached} />
                            </label>

                            {attachFiles.length > 0 && (
                                <FileList
                                    files={attachFiles}
                                    onRemove={(_, index) => removeFile(index)}
                                />
                            )}
                        </div>
                    </div>
                </div>

                <div className="flex justify-end gap-3">
                    <button type="button" onClick={() => navigate(`/app/boards/${kind}`)} className="btn-secondary" disabled={saving} aria-busy={saving}>
                        취소
                    </button>
                    <button type="submit" className="btn-primary min-w-[100px]" disabled={editorDisabled} aria-busy={saving}>
                        {saving ? "저장 중..." : isEdit ? "수정 완료" : "등록하기"}
                    </button>
                </div>
            </form>

            <style>{`
                .rich-board-editor:empty::before {
                    content: attr(data-placeholder);
                    color: rgb(var(--color-text-subtle));
                }
                .rich-board-editor img {
                    max-width: 320px;
                    max-height: 240px;
                    width: auto;
                    height: auto;
                    object-fit: contain;
                    border-radius: 0.5rem;
                    margin: 8px 0;
                }
                .rich-board-editor blockquote {
                    border-left: 4px solid rgb(var(--color-border-strong));
                    margin: 0.75rem 0;
                    padding-left: 1rem;
                    color: rgb(var(--color-text-muted));
                }
                .rich-board-editor ul,
                .rich-board-editor ol {
                    padding-left: 1.25rem;
                }
            `}</style>
        </div>
    );
};

const ToolbarButton = ({ label, icon, onClick, disabled }) => (
    <button
        type="button"
        className="inline-flex h-9 w-9 items-center justify-center rounded-lg text-ink-muted transition hover:bg-surface hover:text-primary-600 disabled:cursor-not-allowed disabled:opacity-40"
        onClick={onClick}
        disabled={disabled}
        aria-label={label}
        title={label}
    >
        {icon}
    </button>
);

const FileList = ({ title, files, tone = "slate", onRemove }) => (
    <div className="space-y-2">
        {title ? <div className="text-sm font-semibold text-ink-muted">{title}</div> : null}
        {files.map((file, index) => {
            const fileName = file.name || file.file_name || file.fileName || "첨부파일";
            const fileId = getFileIdValue(file);
            const isExisting = Boolean(fileId);
            const rowClass = tone === "amber"
                ? "border-amber-500/30 bg-amber-500/10"
                : "border-line bg-control";
            const iconClass = tone === "amber" ? "text-amber-600" : "text-ink-subtle";

            return (
                <div key={fileId || `${fileName}-${index}`} className={`flex items-center justify-between rounded-lg border p-3 ${rowClass}`}>
                    <div className="flex min-w-0 items-center gap-2">
                        {isImageFile(fileName)
                            ? <ImageIcon className={`h-4 w-4 flex-shrink-0 ${iconClass}`} />
                            : <FileText className={`h-4 w-4 flex-shrink-0 ${iconClass}`} />
                        }
                        <span className="truncate text-sm text-ink-muted">{fileName}</span>
                        <span className="flex-shrink-0 text-xs text-ink-subtle">
                            {isExisting ? "기존 파일" : formatFileSize(file.size || 0)}
                        </span>
                    </div>
                    <button
                        type="button"
                        onClick={() => onRemove(file, index)}
                        className="flex-shrink-0 rounded p-1 text-ink-subtle transition-colors hover:bg-red-50 hover:text-red-500"
                        aria-label={`${fileName} 제거`}
                    >
                        <X className="h-4 w-4" />
                    </button>
                </div>
            );
        })}
    </div>
);
