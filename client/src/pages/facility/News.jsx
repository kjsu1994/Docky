import { useCallback, useEffect, useRef, useState } from "react";
import { Search, Newspaper, ExternalLink, Calendar, TrendingUp } from "lucide-react";
import { LoadingSpinner } from "../../components/LoadingSpinner.jsx";
import { ErrorMessage } from "../../components/ErrorMessage.jsx";
import { formatRelativeTime } from "../../utils/helpers.js";
import { logClientError } from "../../utils/clientDiagnostics.js";
import { NEWS_DEFAULT_DISPLAY, NEWS_DEFAULT_QUERY, NEWS_DEFAULT_SORT, NEWS_QUERY_MAX_LENGTH, newsAdapter, newsErrorMessage, normalizeNewsQuery } from "../../adapters/newsAdapter.js";

const quickKeywords = ["기후위기", "탄소중립", "재생에너지", "전기차", "미세먼지"];

export const News = () => {
    const [query, setQuery] = useState(NEWS_DEFAULT_QUERY);
    const [searchInput, setSearchInput] = useState(NEWS_DEFAULT_QUERY);
    const [news, setNews] = useState([]);
    const [total, setTotal] = useState(0);
    const [loading, setLoading] = useState(true);
    const [loadingMore, setLoadingMore] = useState(false);
    const [error, setError] = useState("");
    const [sortBy, setSortBy] = useState(NEWS_DEFAULT_SORT);
    const [display, setDisplay] = useState(NEWS_DEFAULT_DISPLAY);
    const requestSeqRef = useRef(0);
    const initialLoadRef = useRef(false);

    const fetchNews = useCallback(async ({ nextQuery = query, nextSort = sortBy, nextDisplay = display, start = 1, append = false } = {}) => {
        const requestId = requestSeqRef.current + 1;
        requestSeqRef.current = requestId;
        if (append) {
            setLoadingMore(true);
        } else {
            setLoading(true);
        }
        setError("");
        try {
            const result = await newsAdapter.search({
                query: nextQuery,
                sort: nextSort,
                display: nextDisplay,
                start,
            });
            if (requestSeqRef.current !== requestId) return;
            setNews((prev) => {
                if (!append) return result.items;
                const seen = new Set(prev.map((item) => item.id));
                return [...prev, ...result.items.filter((item) => !seen.has(item.id))];
            });
            setTotal(result.total);
        } catch (err) {
            if (requestSeqRef.current !== requestId) return;
            logClientError("news.search.fetch", err);
            if (!append) {
                setNews([]);
                setTotal(0);
            }
            setError(newsErrorMessage(err, "뉴스를 불러오지 못했습니다."));
        } finally {
            if (requestSeqRef.current === requestId) {
                setLoading(false);
                setLoadingMore(false);
            }
        }
    }, [display, query, sortBy]);

    useEffect(() => {
        if (initialLoadRef.current) return;
        initialLoadRef.current = true;
        fetchNews({
            nextQuery: NEWS_DEFAULT_QUERY,
            nextSort: NEWS_DEFAULT_SORT,
            nextDisplay: NEWS_DEFAULT_DISPLAY,
        });
    }, [fetchNews]);

    const handleSearch = (event) => {
        event.preventDefault();
        const nextQuery = normalizeNewsQuery(searchInput);
        setSearchInput(nextQuery);
        setQuery(nextQuery);
        fetchNews({ nextQuery, nextSort: sortBy, nextDisplay: display });
    };

    const handleSortChange = (nextSort) => {
        setSortBy(nextSort);
        fetchNews({ nextQuery: query, nextSort, nextDisplay: display });
    };

    const handleDisplayChange = (nextDisplay) => {
        setDisplay(nextDisplay);
        fetchNews({ nextQuery: query, nextSort: sortBy, nextDisplay });
    };

    const handleKeywordClick = (keyword) => {
        setSearchInput(keyword);
        setQuery(keyword);
        fetchNews({ nextQuery: keyword, nextSort: sortBy, nextDisplay: display });
    };

    const retry = () => fetchNews({ nextQuery: query, nextSort: sortBy, nextDisplay: display });

    return (
        <div className="space-y-6">
            <div className="surface-card p-6">
                <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
                    <div>
                        <div className="flex items-center gap-3">
                            <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-emerald-500/12 text-emerald-600 dark:text-emerald-300">
                                <Newspaper className="h-6 w-6" />
                            </div>
                            <div>
                                <h1 className="text-2xl font-bold tracking-tight text-ink">환경 뉴스</h1>
                                <p className="text-sm font-normal text-ink-muted">환경, 에너지, 지속가능성 이슈를 빠르게 확인하세요.</p>
                            </div>
                        </div>
                    </div>
                    <div className="inline-flex items-center gap-2 rounded-xl bg-control px-3 py-2 text-sm font-bold text-ink-muted">
                        <TrendingUp className="h-4 w-4 text-emerald-500" />
                        {total ? `검색 결과 ${Math.min(news.length, total).toLocaleString()} / ${total.toLocaleString()}건` : "실시간 뉴스 검색"}
                    </div>
                </div>
            </div>

            <div className="surface-card space-y-4 p-6">
                <form onSubmit={handleSearch} className="flex flex-col gap-2 sm:flex-row">
                    <div className="relative flex-1">
                        <Search className="absolute left-3 top-1/2 h-5 w-5 -translate-y-1/2 text-ink-subtle" />
                        <input
                            type="search"
                            value={searchInput}
                            onChange={(event) => setSearchInput(event.target.value.slice(0, NEWS_QUERY_MAX_LENGTH))}
                            placeholder="예: 탄소중립, 재생에너지, 미세먼지"
                            className="input-base w-full pl-11"
                            maxLength={NEWS_QUERY_MAX_LENGTH}
                        />
                    </div>
                    <button type="submit" className="btn-primary px-6" disabled={loading}>
                        검색
                    </button>
                </form>

                <div className="flex flex-wrap items-center gap-3">
                    <label className="flex items-center gap-2">
                        <span className="text-sm font-semibold text-ink-muted">정렬</span>
                        <select
                            value={sortBy}
                            onChange={(event) => handleSortChange(event.target.value)}
                            className="input-base w-auto px-3 py-2"
                            disabled={loading}
                        >
                            <option value="sim">정확도순</option>
                            <option value="date">최신순</option>
                        </select>
                    </label>

                    <label className="flex items-center gap-2">
                        <span className="text-sm font-semibold text-ink-muted">결과 수</span>
                        <select
                            value={display}
                            onChange={(event) => handleDisplayChange(Number(event.target.value))}
                            className="input-base w-auto px-3 py-2"
                            disabled={loading}
                        >
                            <option value={10}>10개</option>
                            <option value={20}>20개</option>
                            <option value={30}>30개</option>
                            <option value={50}>50개</option>
                        </select>
                    </label>
                </div>

                <div>
                    <div className="mb-2 text-sm font-semibold text-ink-muted">빠른 검색어</div>
                    <div className="flex flex-wrap gap-2">
                        {quickKeywords.map((keyword) => {
                            const active = query === keyword;
                            return (
                                <button
                                    key={keyword}
                                    type="button"
                                    onClick={() => handleKeywordClick(keyword)}
                                    disabled={loading}
                                    aria-pressed={active}
                                    className={`rounded-full px-3 py-1.5 text-sm font-bold transition-colors disabled:cursor-not-allowed disabled:opacity-60 ${
                                        active
                                            ? "bg-emerald-600 text-white shadow-sm"
                                            : "bg-emerald-500/12 text-emerald-700 hover:bg-emerald-500/20 dark:text-emerald-300"
                                    }`}
                                >
                                    #{keyword}
                                </button>
                            );
                        })}
                    </div>
                </div>
            </div>

            {loading ? <LoadingSpinner text="뉴스를 검색하는 중..." /> : null}
            {!loading && error ? <ErrorMessage message={error} onRetry={retry} /> : null}

            {!loading && !error && news.length > 0 ? (
                <div className="space-y-4">
                    {news.map((item) => (
                        <NewsCard key={item.id} item={item} />
                    ))}
                    {news.length < Math.min(total, 1000) && (
                        <div className="flex justify-center pt-2">
                            <button
                                type="button"
                                disabled={loadingMore}
                                onClick={() =>
                                    fetchNews({
                                        nextQuery: query,
                                        nextSort: sortBy,
                                        nextDisplay: display,
                                        start: news.length + 1,
                                        append: true,
                                    })
                                }
                                className="btn-secondary"
                            >
                                {loadingMore ? "불러오는 중..." : `뉴스 더 보기 (${news.length.toLocaleString()} / ${total.toLocaleString()})`}
                            </button>
                        </div>
                    )}
                </div>
            ) : null}

            {!loading && !error && news.length === 0 ? (
                <div className="surface-card p-12 text-center">
                    <Newspaper className="mx-auto mb-4 h-16 w-16 text-ink-subtle" />
                    <h3 className="mb-2 text-lg font-semibold text-ink">검색 결과가 없습니다</h3>
                    <p className="text-ink-muted">&quot;{query}&quot;에 대한 기사를 찾지 못했습니다. 다른 키워드로 검색해 보세요.</p>
                </div>
            ) : null}
        </div>
    );
};

const formatDate = (dateString) => {
    if (!dateString) return "날짜 정보 없음";
    const date = new Date(dateString);
    if (Number.isNaN(date.getTime())) return dateString;
    return formatRelativeTime(date);
};

const NewsCard = ({ item }) => (
    <article className="surface-card p-6 transition-all hover:shadow-panel">
        <div className="flex flex-col gap-4 sm:flex-row">
            <div className="min-w-0 flex-1">
                <h3 className="mb-2 line-clamp-2 text-lg font-bold text-ink transition-colors hover:text-emerald-700">
                    <a href={item.link} target="_blank" rel="noopener noreferrer">
                        {item.title}
                    </a>
                </h3>
                <p className="mb-3 line-clamp-3 text-sm leading-relaxed text-ink-muted">{item.description}</p>
                <div className="flex flex-wrap items-center gap-4 text-xs text-ink-muted">
                    <span className="flex items-center gap-1">
                        <Calendar className="h-3.5 w-3.5" />
                        {formatDate(item.pubDate)}
                    </span>
                    {item.originalLink ? (
                        <a
                            href={item.originalLink}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="flex items-center gap-1 text-emerald-700 hover:underline"
                        >
                            <ExternalLink className="h-3.5 w-3.5" />
                            원문 보기
                        </a>
                    ) : null}
                </div>
            </div>

            <a
                href={item.link}
                target="_blank"
                rel="noopener noreferrer"
                className="btn-primary inline-flex h-10 items-center justify-center whitespace-nowrap px-4 text-sm"
            >
                <ExternalLink className="mr-1 h-4 w-4" />
                읽기
            </a>
        </div>
    </article>
);

export default News;
