import { useEffect, useMemo, useState } from "react";
import { Link, useNavigate, useParams, useSearchParams } from "react-router-dom";
import {
    ExternalLink,
    Eye,
    Filter,
    Heart,
    Image as ImageIcon,
    LayoutGrid,
    List,
    Megaphone,
    PlusCircle,
    Search,
    X,
} from "lucide-react";
import { SlideOverDrawer } from "../../components/ui/PlatformPrimitives.jsx";
import { useAuth } from "../../contexts/AuthContext.jsx";
import { useBoards } from "../../hooks/useBoards.js";
import { BOARD_SEARCH_MAX_LENGTH, boardAdapter, normalizeBoardSearchValue } from "../../adapters/boardAdapter.js";
import { EmptyState } from "../../components/EmptyState.jsx";
import { ErrorMessage } from "../../components/ErrorMessage.jsx";
import { Pagination } from "../../components/Pagination.jsx";
import { ListSkeleton } from "../../components/Skeleton.jsx";
import { confirmAction } from "../../common/confirmAction.jsx";
import { canManageByOwnerOrAdmin, isAdminUser } from "../../utils/authorization.js";
import {
    formatNumber,
    formatRelativeTime,
    getBoardKindLabel,
    isSafeBoardContentImageUrl,
    resolveAssetUrl,
    stripHtmlTags,
    truncateText,
} from "../../utils/helpers.js";
import { logClientError } from "../../utils/clientDiagnostics.js";
import { publicImageSrcSet } from "../../utils/responsiveImage.js";
import { notifyError, notifySuccess } from "../../utils/toast.js";

const isBoardNotice = (board) => {
    const kind = board.kind_of_board || board.kindOfBoard;
    return kind === "ADMIN_NOTICE" || board.is_notice === true || board.isNotice === true;
};

export const BoardList = () => {
    const { kind = "FREE_BOARD" } = useParams();
    const navigate = useNavigate();
    const [searchParams, setSearchParams] = useSearchParams();
    const { user } = useAuth();
    const isAdmin = isAdminUser(user);

    const initialTab = ["all", "notice", "normal"].includes(searchParams.get("tab")) ? searchParams.get("tab") : "all";
    const initialSort = ["latest", "popular", "likes"].includes(searchParams.get("sort")) ? searchParams.get("sort") : "latest";
    const initialSearchType = ["ALL", "TITLE", "CONTENTS", "NAME"].includes(searchParams.get("searchType")) ? searchParams.get("searchType") : "ALL";
    const initialSearch = (searchParams.get("q") || "").slice(0, BOARD_SEARCH_MAX_LENGTH);
    const initialPage = Math.max(1, Number(searchParams.get("page")) || 1);
    const initialSize = [10, 20, 50].includes(Number(searchParams.get("size"))) ? Number(searchParams.get("size")) : 10;

    const [subTab, setSubTab] = useState(initialTab);
    const [searchType, setSearchType] = useState(initialSearchType);
    const [searchTerm, setSearchTerm] = useState(initialSearch);
    const [debouncedSearchTerm, setDebouncedSearchTerm] = useState(() => normalizeBoardSearchValue(initialSearch));
    const [sortBy, setSortBy] = useState(initialSort);
    const [refreshKey, setRefreshKey] = useState(0);
    const [paging, setPaging] = useState({ page: initialPage, size: initialSize });

    const isFreeBoard = kind === "FREE_BOARD";
    const activeKind = isFreeBoard && subTab === "notice" ? "ADMIN_NOTICE" : kind;
    const shouldFetchPinnedNotices = isFreeBoard && subTab === "all";
    const boardQuery = useMemo(() => ({
        searchType,
        searchValue: debouncedSearchTerm,
        sortBy,
    }), [searchType, debouncedSearchTerm, sortBy]);

    const { boards, loading, error, pageInfo } = useBoards(activeKind, paging.page, paging.size, refreshKey, boardQuery);
    const { boards: pinnedNotices, pageInfo: pinnedNoticePageInfo } = useBoards("ADMIN_NOTICE", 1, 5, refreshKey, {
        ...boardQuery,
        enabled: shouldFetchPinnedNotices,
    });

    useEffect(() => {
        const timer = window.setTimeout(() => {
            setDebouncedSearchTerm(normalizeBoardSearchValue(searchTerm));
        }, 300);
        return () => window.clearTimeout(timer);
    }, [searchTerm]);

    useEffect(() => {
        const nextParams = new URLSearchParams();
        if (isFreeBoard && subTab !== "all") nextParams.set("tab", subTab);
        if (searchType !== "ALL") nextParams.set("searchType", searchType);
        if (debouncedSearchTerm) nextParams.set("q", debouncedSearchTerm);
        if (sortBy !== "latest") nextParams.set("sort", sortBy);
        if (paging.page > 1) nextParams.set("page", String(paging.page));
        if (paging.size !== 10) nextParams.set("size", String(paging.size));
        if (nextParams.toString() !== searchParams.toString()) {
            setSearchParams(nextParams, { replace: true });
        }
    }, [isFreeBoard, subTab, searchType, debouncedSearchTerm, sortBy, paging.page, paging.size, searchParams, setSearchParams]);

    const handleSubTabChange = (nextTab) => {
        setSubTab(nextTab);
        setPaging((prev) => ({ ...prev, page: 1 }));
    };

    const handleSortChange = (nextSort) => {
        setSortBy(nextSort);
        setPaging((prev) => ({ ...prev, page: 1 }));
    };

    const handleSearchTypeChange = (nextType) => {
        setSearchType(nextType);
        setPaging((prev) => ({ ...prev, page: 1 }));
    };

    const handleSearchInputChange = (value) => {
        setSearchTerm(value.slice(0, BOARD_SEARCH_MAX_LENGTH));
        setPaging((prev) => (prev.page === 1 ? prev : { ...prev, page: 1 }));
    };

    const { noticeBoards, regularBoards, filteredCount } = useMemo(() => {
        const activePageNotices = activeKind === "ADMIN_NOTICE" ? boards : [];
        const activePageRegulars = activeKind === "ADMIN_NOTICE" ? [] : boards.filter((board) => !isBoardNotice(board));
        const visibleNotices = shouldFetchPinnedNotices ? pinnedNotices : activePageNotices;
        const totalNotices = shouldFetchPinnedNotices
            ? (pinnedNoticePageInfo?.totalElements || visibleNotices.length)
            : visibleNotices.length;
        const totalRegulars = activeKind === "ADMIN_NOTICE"
            ? 0
            : (pageInfo?.totalElements || activePageRegulars.length);

        return {
            noticeBoards: visibleNotices,
            regularBoards: activePageRegulars,
            filteredCount: activeKind === "ADMIN_NOTICE"
                ? (pageInfo?.totalElements || visibleNotices.length)
                : totalRegulars + totalNotices,
        };
    }, [activeKind, boards, pageInfo?.totalElements, pinnedNoticePageInfo?.totalElements, pinnedNotices, shouldFetchPinnedNotices]);

    const handlePageChange = (newPage) => {
        setPaging((prev) => ({ ...prev, page: newPage }));
        window.scrollTo({ top: 0, behavior: "smooth" });
    };

    const handleSizeChange = (newSize) => {
        setPaging({ page: 1, size: newSize });
    };

    const handleDeleteBoard = async (boardId) => {
        const confirmed = await confirmAction({
            title: "게시글을 삭제할까요?",
            description: "목록에서 즉시 제거되며 되돌릴 수 없습니다.",
            confirmText: "삭제",
        });
        if (!confirmed) return;

        try {
            await boardAdapter.deleteBoard(boardId);
            notifySuccess("삭제되었습니다.");
            setRefreshKey((prev) => prev + 1);
        } catch (error) {
            logClientError("boards.list.delete", error);
            notifyError("게시글 삭제에 실패했습니다.");
        }
    };

    const [viewMode, setViewMode] = useState("grid");
    const [previewBoard, setPreviewBoard] = useState(null);
    const canWrite = kind !== "ADMIN_NOTICE" || isAdmin;
    const newBoardKind = isFreeBoard && subTab === "notice" && isAdmin ? "ADMIN_NOTICE" : kind;

    return (
        <div className="space-y-6">
            <header className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
                <div>
                    <h1 className="text-2xl font-bold tracking-[-0.025em] text-ink sm:text-[1.75rem]">{getBoardKindLabel(kind)}</h1>
                    <p className="mt-1 text-sm font-medium text-ink-muted">총 <span className="font-bold tabular-nums text-ink">{formatNumber(filteredCount)}</span>개의 게시글</p>
                </div>
                {canWrite && (
                    <button
                        type="button"
                        onClick={() => navigate(`/app/boards/${newBoardKind}/new`)}
                        className="btn-primary self-start sm:self-auto"
                    >
                        <PlusCircle className="h-4 w-4" />
                        글쓰기
                    </button>
                )}
            </header>

            <div className="surface-panel space-y-4 p-4 sm:p-5">
                {isFreeBoard && (
                    <div className="inline-flex items-center gap-1 rounded-xl border border-line bg-control p-1" role="tablist" aria-label="게시글 분류">
                        {[["all", "전체"], ["notice", "공지"], ["normal", "일반"]].map(([id, label]) => (
                            <button
                                key={id}
                                type="button"
                                role="tab"
                                aria-selected={subTab === id}
                                onClick={() => handleSubTabChange(id)}
                                className={`rounded-lg px-3.5 py-1.5 text-xs font-semibold transition-all sm:text-[13px] ${
                                    subTab === id
                                        ? "bg-surface text-ink shadow-sm ring-1 ring-line/70"
                                        : "text-ink-muted hover:text-ink"
                                }`}
                            >
                                {label}
                            </button>
                        ))}
                    </div>
                )}

                <div className="flex flex-col gap-3 lg:flex-row lg:items-start">
                    <div className="flex flex-1 flex-col gap-1">
                        <div className="flex gap-2">
                            <select
                                aria-label="검색 대상"
                                value={searchType}
                                onChange={(event) => handleSearchTypeChange(event.target.value)}
                                className="input-base w-auto shrink-0 text-sm"
                            >
                                <option value="ALL">전체</option>
                                <option value="TITLE">제목</option>
                                <option value="CONTENTS">내용</option>
                                <option value="NAME">작성자</option>
                            </select>
                            <div className="relative flex-1">
                                <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-subtle" />
                                <input
                                    type="text"
                                    placeholder="검색어 입력"
                                    value={searchTerm}
                                    onChange={(event) => handleSearchInputChange(event.target.value)}
                                    maxLength={BOARD_SEARCH_MAX_LENGTH}
                                    className="input-base w-full pl-9 pr-9"
                                />
                                {searchTerm && (
                                    <button
                                        type="button"
                                        onClick={() => handleSearchInputChange("")}
                                        aria-label="검색어 지우기"
                                        className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded-full p-1 text-ink-subtle transition hover:bg-surface hover:text-ink"
                                    >
                                        <X className="h-3.5 w-3.5" />
                                    </button>
                                )}
                            </div>
                        </div>
                        <div className="text-right text-[11px] font-medium text-ink-subtle">
                            검색어 {searchTerm.length}/{BOARD_SEARCH_MAX_LENGTH}자
                        </div>
                    </div>
                    <div className="flex flex-wrap items-center gap-2">
                        <Filter className="hidden h-4 w-4 text-ink-subtle sm:block" />
                        <select aria-label="정렬 기준" value={sortBy} onChange={(event) => handleSortChange(event.target.value)} className="input-base w-auto text-sm">
                            <option value="latest">최신순</option>
                            <option value="popular">조회순</option>
                            <option value="likes">좋아요순</option>
                        </select>
                        <select aria-label="페이지 크기" value={paging.size} onChange={(event) => handleSizeChange(Number(event.target.value))} className="input-base w-auto text-sm">
                            {[10, 20, 50].map((size) => <option key={size} value={size}>{size}개씩</option>)}
                        </select>
                        <div className="hidden items-center gap-0.5 rounded-xl border border-line bg-control p-1 sm:inline-flex" role="group" aria-label="보기 형식">
                            <button
                                type="button"
                                onClick={() => setViewMode("grid")}
                                aria-pressed={viewMode === "grid"}
                                title="카드 그리드 보기"
                                className={`inline-flex h-8 w-8 items-center justify-center rounded-lg transition ${viewMode === "grid" ? "bg-surface text-ink shadow-sm" : "text-ink-subtle hover:text-ink"}`}
                            >
                                <LayoutGrid className="h-4 w-4" />
                            </button>
                            <button
                                type="button"
                                onClick={() => setViewMode("list")}
                                aria-pressed={viewMode === "list"}
                                title="리스트 보기"
                                className={`inline-flex h-8 w-8 items-center justify-center rounded-lg transition ${viewMode === "list" ? "bg-surface text-ink shadow-sm" : "text-ink-subtle hover:text-ink"}`}
                            >
                                <List className="h-4 w-4" />
                            </button>
                        </div>
                    </div>
                </div>
            </div>

            {loading ? (
                <ListSkeleton count={5} />
            ) : error ? (
                <div className="space-y-3">
                    <ErrorMessage message={error} />
                    <button type="button" className="btn-secondary" onClick={() => setRefreshKey((prev) => prev + 1)}>
                        다시 시도
                    </button>
                </div>
            ) : filteredCount === 0 ? (
                <div className="space-y-4">
                    <EmptyState message="게시글이 없습니다." subMessage="새로운 이야기를 시작해 보세요." />
                    {canWrite && (
                        <button type="button" className="btn-primary" onClick={() => navigate(`/app/boards/${newBoardKind}/new`)}>
                            첫 글 작성하기
                        </button>
                    )}
                </div>
            ) : (
                <>
                    {noticeBoards.length > 0 && (
                        <div className="space-y-2">
                            <div className="flex items-center gap-2 text-sm font-semibold text-amber-700">
                                <Megaphone className="h-4 w-4" />
                                필독 공지사항
                            </div>
                            <div className="grid grid-cols-1 gap-3 md:grid-cols-2">
                                {noticeBoards.map((board, index) => (
                                    <div key={board.board_id || board.boardId} className="animate-slide-up" style={{ animationDelay: `${index * 50}ms` }}>
                                        <NoticeBoardCard
                                            board={board}
                                            user={user}
                                            to={`/app/boards/${board.kind_of_board || board.kindOfBoard || kind}/${board.board_id || board.boardId}`}
                                            editTo={`/app/boards/${board.kind_of_board || board.kindOfBoard || kind}/${board.board_id || board.boardId}/edit`}
                                            onDelete={handleDeleteBoard}
                                        />
                                    </div>
                                ))}
                            </div>
                        </div>
                    )}

                    {regularBoards.length > 0 && (
                        <div className="mt-4 space-y-3">
                            {subTab === "all" && noticeBoards.length > 0 && (
                                <div className="mb-2 flex items-center gap-2 border-t border-line pt-4 text-sm font-semibold text-ink-muted">
                                    <ImageIcon className="h-4 w-4" />
                                    일반 게시글
                                </div>
                            )}
                            <div className={viewMode === "grid" ? "grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-3" : "space-y-3"}>
                                {regularBoards.map((board, index) => (
                                    <div key={board.board_id || board.boardId} className="animate-slide-up" style={{ animationDelay: `${Math.min(index, 8) * 35}ms` }}>
                                        <BoardCard
                                            board={board}
                                            user={user}
                                            viewMode={viewMode}
                                            to={`/app/boards/${board.kind_of_board || board.kindOfBoard || kind}/${board.board_id || board.boardId}`}
                                            editTo={`/app/boards/${board.kind_of_board || board.kindOfBoard || kind}/${board.board_id || board.boardId}/edit`}
                                            onPreview={() => setPreviewBoard(board)}
                                            onDelete={handleDeleteBoard}
                                        />
                                    </div>
                                ))}
                            </div>
                        </div>
                    )}

                    {pageInfo?.totalPages > 1 && (
                        <div className="py-4">
                            <Pagination currentPage={paging.page} totalPages={pageInfo.totalPages} onPageChange={handlePageChange} />
                        </div>
                    )}
                </>
            )}

            <SlideOverDrawer
                open={Boolean(previewBoard)}
                onClose={() => setPreviewBoard(null)}
                title={previewBoard?.title || "게시글 미리보기"}
                subtitle={
                    previewBoard
                        ? `${previewBoard.board_creator || previewBoard.boardCreator || "익명"} · ${formatRelativeTime(new Date(previewBoard.created_at || previewBoard.createdAt))}`
                        : ""
                }
                footer={
                    previewBoard ? (
                        <div className="flex items-center justify-between gap-2">
                            <div className="flex items-center gap-3 text-xs font-semibold tabular-nums text-ink-muted">
                                <span className="flex items-center gap-1"><Eye className="h-3.5 w-3.5" /> {formatNumber(previewBoard.view_count || previewBoard.viewCount || 0)}</span>
                                <span className="flex items-center gap-1"><Heart className="h-3.5 w-3.5 text-rose-500" /> {formatNumber(previewBoard.like_count || previewBoard.likeCount || 0)}</span>
                            </div>
                            <Link
                                to={`/app/boards/${previewBoard.kind_of_board || previewBoard.kindOfBoard || kind}/${previewBoard.board_id || previewBoard.boardId}`}
                                onClick={() => setPreviewBoard(null)}
                                className="btn-primary py-2 text-xs"
                            >
                                전체 페이지로 보기 <ExternalLink className="h-3.5 w-3.5" />
                            </Link>
                        </div>
                    ) : null
                }
            >
                {previewBoard ? (
                    <div className="space-y-4">
                        <p className="whitespace-pre-wrap text-sm leading-7 text-ink">
                            {stripHtmlTags(previewBoard.contents || previewBoard.content || "") || "본문 내용이 없습니다."}
                        </p>
                    </div>
                ) : null}
            </SlideOverDrawer>
        </div>
    );
};

const BoardCard = ({ board, user, viewMode = "grid", to, editTo, onPreview, onDelete }) => {
    const canManage = canManageByOwnerOrAdmin(user, board.member, {
        ownerName: board.board_creator || board.boardCreator,
        userName: user?.name,
    });
    const contentHtml = board.contents || board.content || "";
    const imgMatch = contentHtml.match(/<img[^>]+src=["']([^"']+)["']/i);
    const resolvedThumbnailUrl = imgMatch ? resolveAssetUrl(imgMatch[1]) : null;
    const thumbnailUrl = resolvedThumbnailUrl && isSafeBoardContentImageUrl(resolvedThumbnailUrl) ? resolvedThumbnailUrl : null;
    const thumbnailSrcSet = publicImageSrcSet(thumbnailUrl, [160, 320, 480]);
    const [imgError, setImgError] = useState(false);

    if (viewMode === "grid") {
        return (
            <article className="surface-card group flex h-full flex-col overflow-hidden transition-all duration-200 hover:-translate-y-0.5 hover:border-line-strong hover:shadow-panel">
                <Link to={to} className="flex flex-1 flex-col focus-visible:outline-none">
                    {thumbnailUrl && !imgError && (
                        <div className="relative aspect-[16/9] w-full overflow-hidden border-b border-line bg-control">
                            <img
                                src={thumbnailUrl}
                                srcSet={thumbnailSrcSet || undefined}
                                sizes="(max-width: 768px) 100vw, 33vw"
                                alt="게시글 이미지"
                                className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-[1.03]"
                                loading="lazy"
                                decoding="async"
                                onError={() => setImgError(true)}
                            />
                        </div>
                    )}
                    <div className="flex flex-1 flex-col justify-between p-5 pb-3">
                        <div>
                            <h3 className="mb-2 line-clamp-2 text-base font-bold leading-snug text-ink transition-colors group-hover:text-primary-600">
                                {board.title}
                            </h3>
                            <p className="mb-3 line-clamp-2 text-sm leading-relaxed text-ink-muted">
                                {truncateText(stripHtmlTags(contentHtml), 110)}
                            </p>
                        </div>
                        <div className="flex items-center gap-2 text-xs text-ink-subtle">
                            <span className="truncate font-semibold text-ink-muted">{board.board_creator || board.boardCreator || "익명"}</span>
                            <span className="shrink-0">· {formatRelativeTime(new Date(board.created_at || board.createdAt))}</span>
                        </div>
                    </div>
                </Link>
                <div className="flex items-center justify-between gap-2 border-t border-line/70 bg-control/30 px-4 py-2.5 text-xs text-ink-subtle">
                    <div className="flex shrink-0 items-center gap-2.5 tabular-nums">
                        <span className="flex items-center gap-1"><Eye className="h-3.5 w-3.5" />{formatNumber(board.view_count || board.viewCount || 0)}</span>
                        <span className="flex items-center gap-1"><Heart className="h-3.5 w-3.5" />{formatNumber(board.like_count || board.likeCount || 0)}</span>
                    </div>
                    <div className="flex shrink-0 items-center gap-1">
                        {onPreview && (
                            <button
                                type="button"
                                onClick={onPreview}
                                title="미리보기"
                                className="rounded-lg border border-line bg-surface px-2 py-1 text-[11px] font-semibold text-ink-muted transition hover:border-line-strong hover:text-ink"
                            >
                                미리보기
                            </button>
                        )}
                        {canManage && (
                            <>
                                <Link to={editTo} className="rounded-lg border border-blue-500/30 bg-surface px-2 py-1 text-[11px] font-semibold text-blue-600 hover:bg-blue-500/10 dark:text-blue-300">수정</Link>
                                <button type="button" onClick={() => onDelete(board.board_id || board.boardId)} className="rounded-lg border border-rose-500/30 bg-surface px-2 py-1 text-[11px] font-semibold text-rose-600 hover:bg-rose-500/10 dark:text-rose-300">삭제</button>
                            </>
                        )}
                    </div>
                </div>
            </article>
        );
    }

    return (
        <article className="surface-card group relative flex min-h-[112px] items-stretch overflow-hidden transition-all hover:border-line-strong hover:shadow-panel">
            <Link to={to} className="flex min-w-0 flex-1 items-stretch focus-visible:outline-none">
                {thumbnailUrl && !imgError && (
                    <div className="relative w-28 flex-shrink-0 border-r border-line bg-control sm:w-40">
                        <img
                            src={thumbnailUrl}
                            srcSet={thumbnailSrcSet || undefined}
                            sizes="(max-width: 640px) 7rem, 10rem"
                            alt="게시글 이미지"
                            className="h-full w-full object-cover"
                            loading="lazy"
                            decoding="async"
                            onError={() => setImgError(true)}
                        />
                    </div>
                )}
                <div className="flex min-w-0 flex-1 flex-col justify-between p-4 sm:p-5">
                    <div>
                        <h3 className={`mb-1 line-clamp-1 text-base font-bold text-ink transition-colors group-hover:text-primary-600 ${canManage ? "pr-24" : ""}`}>
                            {board.title}
                        </h3>
                        <p className="mb-3 line-clamp-2 text-sm text-ink-muted">{truncateText(stripHtmlTags(contentHtml), 150)}</p>
                    </div>
                    <div className="flex items-center gap-4 text-xs text-ink-subtle">
                        <span className="font-semibold text-ink-muted">{board.board_creator || board.boardCreator || "익명"}</span>
                        <span>{formatRelativeTime(new Date(board.created_at || board.createdAt))}</span>
                        <div className="ml-auto flex gap-3 tabular-nums">
                            <span className="flex items-center gap-1"><Eye className="h-3.5 w-3.5" />{formatNumber(board.view_count || board.viewCount || 0)}</span>
                            <span className="flex items-center gap-1"><Heart className="h-3.5 w-3.5" />{formatNumber(board.like_count || board.likeCount || 0)}</span>
                        </div>
                    </div>
                </div>
            </Link>
            {canManage && (
                <div className="absolute right-4 top-4 z-10 flex shrink-0 gap-1">
                    <Link to={editTo} className="rounded-lg border border-blue-500/30 bg-surface/90 px-2 py-1 text-xs font-semibold text-blue-600 hover:bg-blue-500/10 dark:text-blue-300">수정</Link>
                    <button type="button" onClick={() => onDelete(board.board_id || board.boardId)} className="rounded-lg border border-rose-500/30 bg-surface/90 px-2 py-1 text-xs font-semibold text-rose-600 hover:bg-rose-500/10 dark:text-rose-300">삭제</button>
                </div>
            )}
        </article>
    );
};

const NoticeBoardCard = ({ board, to, editTo, onDelete, user }) => {
    const canManage = canManageByOwnerOrAdmin(user, board.member, {
        ownerName: board.board_creator || board.boardCreator,
        userName: user?.name,
    });

    return (
        <article className="relative overflow-hidden rounded-2xl border border-amber-500/30 bg-gradient-to-r from-amber-500/10 to-orange-500/10 transition-all hover:shadow-md">
            <Link to={to} className="block p-4 focus-visible:outline-none">
                <div className="mb-1 flex items-center justify-between text-[10px] font-black uppercase tracking-widest text-amber-600 dark:text-amber-300">
                    <span className="flex items-center gap-1"><Megaphone className="h-3 w-3" />공지</span>
                </div>
                <h3 className={`line-clamp-1 text-sm font-bold text-ink ${canManage ? "pr-24" : ""}`}>{board.title}</h3>
                <p className="mt-1 line-clamp-1 text-xs text-ink-muted opacity-80">{truncateText(stripHtmlTags(board.contents || board.content || ""), 80)}</p>
            </Link>
            {canManage && (
                <div className="absolute right-3 top-3 z-10 flex gap-1">
                    <Link to={editTo} className="rounded-md border border-blue-500/30 bg-surface/90 px-2 py-0.5 text-[11px] font-bold text-blue-600 hover:bg-blue-500/10 dark:text-blue-300">수정</Link>
                    <button type="button" onClick={() => onDelete(board.board_id || board.boardId)} className="rounded-md border border-red-500/30 bg-surface/90 px-2 py-0.5 text-[11px] font-bold text-red-600 hover:bg-red-500/10 dark:text-red-300">삭제</button>
                </div>
            )}
        </article>
    );
};
