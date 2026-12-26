import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { AlertTriangle, ArrowLeft, Clock3, Film, PlayCircle, RefreshCw } from "lucide-react";
import { LoadingSpinner } from "../../components/LoadingSpinner.jsx";
import { ErrorMessage } from "../../components/ErrorMessage.jsx";
import { EmptyState } from "../../components/EmptyState.jsx";
import { formatDuration, streamingAdapter, streamingErrorMessage } from "../../adapters/streamingAdapter.js";

const statusTone = {
    READY: "bg-emerald-500/15 text-emerald-700 dark:text-emerald-300",
    PROCESSING: "bg-amber-500/15 text-amber-700 dark:text-amber-300",
    FAILED: "bg-rose-500/15 text-rose-700 dark:text-rose-300",
    UPLOADING: "bg-sky-500/15 text-sky-700 dark:text-sky-300",
};

const LIST_PAGE_SIZE = 24;
const PLAYBACK_RATES = [0.75, 1, 1.25, 1.5, 2];
const progressStorageKey = (videoId) => `docky.streaming.progress.${videoId}`;

export const StreamingHub = () => {
    const [searchParams, setSearchParams] = useSearchParams();
    const initialVideoParam = searchParams.get("v");
    const parsedInitialVideoId = initialVideoParam && /^\d+$/.test(initialVideoParam) ? Number(initialVideoParam) : null;

    const [videos, setVideos] = useState([]);
    const [selectedVideoId, setSelectedVideoId] = useState(parsedInitialVideoId);
    const [playInfo, setPlayInfo] = useState(null);
    const [playbackRate, setPlaybackRate] = useState(1);
    const [loading, setLoading] = useState(true);
    const [loadingMore, setLoadingMore] = useState(false);
    const [playLoading, setPlayLoading] = useState(false);
    const [error, setError] = useState("");
    const [playError, setPlayError] = useState("");
    const [playbackUnsupported, setPlaybackUnsupported] = useState(false);
    const [videoPage, setVideoPage] = useState(1);
    const [hasMoreVideos, setHasMoreVideos] = useState(false);
    const listRequestSeqRef = useRef(0);
    const playRequestSeqRef = useRef(0);
    const videoRef = useRef(null);

    const selectVideo = useCallback((videoId) => {
        setSelectedVideoId(videoId);
        const next = new URLSearchParams(searchParams);
        if (videoId) {
            next.set("v", String(videoId));
        } else {
            next.delete("v");
        }
        setSearchParams(next, { replace: false });
    }, [searchParams, setSearchParams]);

    useEffect(() => {
        const param = searchParams.get("v");
        const nextId = param && /^\d+$/.test(param) ? Number(param) : null;
        setSelectedVideoId((prev) => (prev === nextId ? prev : nextId));
    }, [searchParams]);

    const nativeHlsSupported = useMemo(() => {
        if (typeof document === "undefined") return false;
        const video = document.createElement("video");
        return Boolean(video.canPlayType("application/vnd.apple.mpegurl"));
    }, []);

    const selectedVideo = videos.find((video) => video.videoId === selectedVideoId) || null;

    const fetchVideos = useCallback(async ({ page = 1, append = false } = {}) => {
        const requestId = listRequestSeqRef.current + 1;
        listRequestSeqRef.current = requestId;
        if (append) {
            setLoadingMore(true);
        } else {
            setLoading(true);
        }
        setError("");
        try {
            const result = await streamingAdapter.fetchVideos({ page, size: LIST_PAGE_SIZE });
            if (listRequestSeqRef.current !== requestId) return;
            setVideos((currentVideos) => {
                if (!append) return result.items;
                const merged = new Map(currentVideos.map((video) => [video.videoId, video]));
                result.items.forEach((video) => merged.set(video.videoId, video));
                return Array.from(merged.values());
            });
            setVideoPage(result.page);
            setHasMoreVideos(result.hasMore);
            if (!append) {
                setSelectedVideoId((currentId) => (result.items.some((item) => item.videoId === currentId) ? currentId : null));
            }
        } catch (err) {
            if (listRequestSeqRef.current !== requestId) return;
            if (!append) {
                setVideos([]);
                setHasMoreVideos(false);
            }
            setError(streamingErrorMessage(err, "스트리밍 목록을 불러오지 못했습니다."));
        } finally {
            if (listRequestSeqRef.current === requestId) {
                setLoading(false);
                setLoadingMore(false);
            }
        }
    }, []);

    const fetchPlayInfo = useCallback(async (videoId) => {
        const requestId = playRequestSeqRef.current + 1;
        playRequestSeqRef.current = requestId;
        setPlayError("");
        setPlaybackUnsupported(false);
        if (!videoId) {
            setPlayInfo(null);
            setPlayLoading(false);
            return;
        }

        setPlayLoading(true);
        try {
            const nextPlayInfo = await streamingAdapter.fetchPlayInfo(videoId);
            if (playRequestSeqRef.current === requestId) {
                setPlayInfo(nextPlayInfo);
            }
        } catch (err) {
            if (playRequestSeqRef.current !== requestId) return;
            setPlayInfo(null);
            setPlayError(streamingErrorMessage(err, "재생 정보를 불러오지 못했습니다."));
        } finally {
            if (playRequestSeqRef.current === requestId) {
                setPlayLoading(false);
            }
        }
    }, []);

    useEffect(() => {
        fetchVideos();
    }, [fetchVideos]);

    useEffect(() => {
        fetchPlayInfo(selectedVideoId);
    }, [fetchPlayInfo, selectedVideoId]);

    useEffect(() => {
        const video = videoRef.current;
        if (!video || !playInfo?.playlistUrl) {
            return undefined;
        }

        let cancelled = false;
        let hlsInstance = null;
        setPlaybackUnsupported(false);
        video.pause();
        video.removeAttribute("src");
        video.load();

        if (nativeHlsSupported) {
            video.src = playInfo.playlistUrl;
            video.load();
            return undefined;
        }

        import("hls.js/light")
            .then((module) => {
                if (cancelled) return;
                const Hls = module.default;
                if (!Hls?.isSupported?.()) {
                    setPlaybackUnsupported(true);
                    video.src = playInfo.playlistUrl;
                    video.load();
                    return;
                }

                hlsInstance = new Hls({ enableWorker: true });
                let mediaRecoveryAttempts = 0;
                hlsInstance.loadSource(playInfo.playlistUrl);
                hlsInstance.attachMedia(video);
                hlsInstance.on(Hls.Events.ERROR, (_event, data) => {
                    if (!data?.fatal) return;
                    if (data.type === Hls.ErrorTypes.NETWORK_ERROR) {
                        hlsInstance.startLoad();
                        return;
                    }
                    if (data.type === Hls.ErrorTypes.MEDIA_ERROR && mediaRecoveryAttempts < 2) {
                        mediaRecoveryAttempts += 1;
                        hlsInstance.recoverMediaError();
                        return;
                    }
                    setPlayError("스트리밍 재생 중 오류가 발생했습니다. 잠시 후 다시 시도해주세요.");
                });
            })
            .catch(() => {
                if (cancelled) return;
                setPlaybackUnsupported(true);
                video.src = playInfo.playlistUrl;
                video.load();
            });

        return () => {
            cancelled = true;
            hlsInstance?.destroy();
        };
    }, [nativeHlsSupported, playInfo?.playlistUrl]);

    const renderThumbnail = (video, className) => {
        if (video?.thumbnailUrl) {
            return <img src={video.thumbnailUrl} alt="" className={className} loading="lazy" decoding="async" />;
        }
        return (
            <div className="flex h-full w-full items-center justify-center rounded-xl bg-control text-ink-subtle">
                <Film className="h-8 w-8" />
            </div>
        );
    };

    return (
        <section className="space-y-6 pb-10">
            <div className="surface-panel p-5 sm:p-6">
                <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
                    <div>
                        <p className="text-[11px] font-black text-primary-600 dark:text-primary-400">스트리밍</p>
                        <h1 className="mt-2 text-2xl font-black tracking-tight text-ink sm:text-3xl">영상 스트리밍 허브</h1>
                        <p className="mt-2 text-sm font-medium text-ink-muted">변환이 완료된 영상을 빠르게 찾고 바로 재생합니다.</p>
                    </div>
                    <button
                        type="button"
                        onClick={() => fetchVideos()}
                        disabled={loading}
                        className="btn-secondary w-full sm:w-auto"
                    >
                        <RefreshCw className={`h-4 w-4 ${loading ? "animate-spin" : ""}`} />
                        새로고침
                    </button>
                </div>
            </div>

            {playbackUnsupported ? (
                <div className="rounded-card border border-amber-500/30 bg-amber-500/10 p-5 text-sm font-semibold text-amber-800 dark:text-amber-300 shadow-card">
                    <div className="flex items-start gap-3">
                        <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0" />
                        <div>이 브라우저에서 전용 재생 엔진을 사용할 수 없어 내장 플레이어로 재생을 시도합니다.</div>
                    </div>
                </div>
            ) : null}

            {!selectedVideoId ? (
                <div className="surface-panel p-4 sm:p-5">
                    <div className="mb-5 flex items-center justify-between gap-4">
                        <div>
                            <h2 className="text-lg font-black text-ink">재생 목록</h2>
                            <p className="mt-1 text-sm font-medium text-ink-muted">썸네일, 제목, 설명, 재생시간을 확인하고 영상을 선택하세요.</p>
                        </div>
                        <span className="rounded-full bg-control px-3 py-1 text-xs font-black text-ink-muted">{videos.length}개</span>
                    </div>

                    {loading ? (
                        <LoadingSpinner text="영상 목록을 불러오는 중입니다..." />
                    ) : error ? (
                        <ErrorMessage message={error} onRetry={fetchVideos} />
                    ) : !videos.length ? (
                        <EmptyState message="재생 가능한 영상이 없습니다." subMessage="관리자 화면에서 변환 완료된 영상을 등록하면 여기에 표시됩니다." />
                    ) : (
                        <>
                            {/* Featured Hero Media Banner */}
                            {videos[0] && (
                                <button
                                    type="button"
                                    onClick={() => selectVideo(videos[0].videoId)}
                                    className="group mb-5 grid w-full overflow-hidden rounded-2xl border border-line bg-control/45 text-left transition hover:border-line-strong hover:shadow-panel lg:grid-cols-[1.2fr_1fr]"
                                >
                                    <div className="relative aspect-video w-full overflow-hidden bg-slate-950">
                                        {renderThumbnail(videos[0], "h-full w-full object-cover transition-transform duration-500 group-hover:scale-[1.03]")}
                                        <span className="absolute bottom-3 right-3 rounded-lg bg-slate-950/85 px-2.5 py-1 text-xs font-bold tabular-nums text-white backdrop-blur">
                                            {formatDuration(videos[0].durationSeconds)}
                                        </span>
                                    </div>
                                    <div className="flex flex-col justify-between p-5 sm:p-7">
                                        <div>
                                            <span className="inline-flex items-center gap-1 rounded-full bg-primary-500/12 px-2.5 py-0.5 text-[11px] font-bold text-primary-600 dark:text-primary-300">
                                                최신 추천 영상
                                            </span>
                                            <h3 className="mt-3 line-clamp-2 text-xl font-bold text-ink sm:text-2xl">{videos[0].title}</h3>
                                            <p className="mt-2 line-clamp-3 text-sm leading-relaxed text-ink-muted">
                                                {videos[0].description || "등록된 영상 설명이 없습니다."}
                                            </p>
                                        </div>
                                        <div className="mt-5 flex items-center justify-between border-t border-line/70 pt-4">
                                            <span className={`rounded-full px-2.5 py-1 text-[11px] font-bold ${statusTone[videos[0].status] || "bg-control text-ink-muted"}`}>
                                                {videos[0].statusLabel}
                                            </span>
                                            <span className="inline-flex items-center gap-1.5 rounded-full bg-ink px-4 py-2 text-xs font-bold text-ink-inverse transition group-hover:opacity-90">
                                                <PlayCircle className="h-4 w-4" /> 지금 재생
                                            </span>
                                        </div>
                                    </div>
                                </button>
                            )}

                            <div className="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3">
                                {videos.map((video) => (
                                    <button
                                        key={video.videoId}
                                        type="button"
                                        onClick={() => selectVideo(video.videoId)}
                                        className="surface-card group overflow-hidden text-left transition-all hover:-translate-y-0.5 hover:border-line-strong hover:shadow-panel"
                                    >
                                        <div className="relative aspect-video w-full overflow-hidden bg-slate-950">
                                            {renderThumbnail(video, "h-full w-full object-cover transition-transform duration-300 group-hover:scale-[1.03]")}
                                            <span className="absolute bottom-2 right-2 rounded-md bg-slate-950/85 px-2 py-0.5 text-[11px] font-bold tabular-nums text-white">
                                                {formatDuration(video.durationSeconds)}
                                            </span>
                                        </div>
                                        <div className="space-y-2.5 p-4">
                                            <div className="flex items-start justify-between gap-2">
                                                <div className="line-clamp-2 text-sm font-bold text-ink group-hover:text-primary-600 dark:group-hover:text-primary-300">{video.title}</div>
                                                <span className={`shrink-0 rounded-full px-2 py-0.5 text-[10px] font-bold ${statusTone[video.status] || "bg-control text-ink-muted"}`}>{video.statusLabel}</span>
                                            </div>
                                            <p className="line-clamp-2 text-xs leading-relaxed text-ink-muted">{video.description || "등록된 영상 설명이 없습니다."}</p>
                                        </div>
                                    </button>
                                ))}
                            </div>
                            {hasMoreVideos ? (
                                <div className="mt-6 flex justify-center">
                                    <button
                                        type="button"
                                        onClick={() => fetchVideos({ page: videoPage + 1, append: true })}
                                        disabled={loadingMore}
                                        className="btn-secondary"
                                    >
                                        <RefreshCw className={`h-4 w-4 ${loadingMore ? "animate-spin" : ""}`} />
                                        {loadingMore ? "불러오는 중..." : "더 보기"}
                                    </button>
                                </div>
                            ) : null}
                        </>
                    )}
                </div>
            ) : (
                <div className="surface-panel space-y-6 p-4 sm:p-5">
                    <div className="flex flex-wrap items-center justify-between gap-4">
                        <button
                            type="button"
                            onClick={() => selectVideo(null)}
                            className="btn-secondary"
                        >
                            <ArrowLeft className="h-4 w-4" />
                            목록으로 돌아가기
                        </button>
                        <div className="flex flex-wrap items-center gap-2">
                            <div className="inline-flex items-center gap-1 rounded-xl border border-line bg-control p-1" role="group" aria-label="재생 속도">
                                {PLAYBACK_RATES.map((rate) => (
                                    <button
                                        key={rate}
                                        type="button"
                                        onClick={() => {
                                            setPlaybackRate(rate);
                                            if (videoRef.current) videoRef.current.playbackRate = rate;
                                        }}
                                        className={`rounded-lg px-2 py-1 text-[11px] font-black transition ${
                                            playbackRate === rate ? "bg-surface text-ink shadow-sm" : "text-ink-muted hover:text-ink"
                                        }`}
                                    >
                                        {rate}x
                                    </button>
                                ))}
                            </div>
                            {selectedVideo ? (
                                <span className={`rounded-full px-3 py-1 text-xs font-black ${statusTone[selectedVideo.status] || "bg-control text-ink-muted"}`}>{selectedVideo.statusLabel}</span>
                            ) : null}
                        </div>
                    </div>

                    <div className="space-y-5">
                        <div>
                            <p className="text-[11px] font-black text-primary-600 dark:text-primary-400">현재 재생</p>
                            <h2 className="mt-2 text-2xl font-black text-ink sm:text-3xl">{selectedVideo?.title || playInfo?.title || "선택한 영상"}</h2>
                        </div>

                        <div className="overflow-hidden rounded-card bg-slate-950 shadow-panel">
                            {playLoading ? (
                                <div className="flex aspect-video min-h-[220px] items-center justify-center px-4 text-center text-sm font-bold text-white/70 sm:min-h-[260px]">플레이어를 준비하는 중입니다...</div>
                            ) : playInfo ? (
                                <video
                                    key={playInfo.playlistUrl}
                                    ref={videoRef}
                                    className="aspect-video max-h-[70vh] w-full bg-black object-contain"
                                    controls
                                    playsInline
                                    preload="metadata"
                                    poster={playInfo.thumbnailUrl || selectedVideo?.thumbnailUrl || undefined}
                                    onLoadedMetadata={(event) => {
                                        event.currentTarget.playbackRate = playbackRate;
                                        try {
                                            const saved = Number(window.localStorage?.getItem(progressStorageKey(selectedVideoId)) || 0);
                                            if (saved > 5 && Number.isFinite(event.currentTarget.duration) && saved < event.currentTarget.duration - 10) {
                                                event.currentTarget.currentTime = saved;
                                            }
                                        } catch {
                                            // Ignore storage errors
                                        }
                                    }}
                                    onTimeUpdate={(event) => {
                                        const current = Math.floor(event.currentTarget.currentTime || 0);
                                        if (current > 0 && current % 5 === 0) {
                                            try {
                                                window.localStorage?.setItem(progressStorageKey(selectedVideoId), String(current));
                                            } catch {
                                                // Ignore storage errors
                                            }
                                        }
                                    }}
                                >
                                    브라우저가 영상 재생을 지원하지 않습니다.
                                </video>
                            ) : (
                                <div className="flex aspect-video min-h-[220px] items-center justify-center px-4 text-center text-sm font-bold text-white/70 sm:min-h-[260px]">재생 정보를 불러오지 못했습니다.</div>
                            )}
                        </div>

                        {playError ? (
                            <ErrorMessage message={playError} onRetry={() => fetchPlayInfo(selectedVideoId)} />
                        ) : null}

                        <div className="surface-card bg-control/60 p-5 text-sm text-ink-muted">
                            <div className="flex items-center gap-2 font-black text-ink">
                                <PlayCircle className="h-4 w-4 text-primary-600 dark:text-primary-400" />
                                재생 정보
                            </div>
                            <div className="mt-3 space-y-2">
                                <div><span className="font-bold text-ink">재생시간:</span> {formatDuration(playInfo?.durationSeconds || selectedVideo?.durationSeconds)}</div>
                                <p className="whitespace-pre-wrap leading-relaxed text-ink-muted">
                                    {selectedVideo?.description || playInfo?.description || "등록된 영상 설명이 없습니다."}
                                </p>
                                <div className="break-all text-xs text-ink-subtle"><span className="font-bold text-ink-muted">플레이리스트:</span> {playInfo?.playlistUrl ? <a className="text-primary-600 underline dark:text-primary-400" href={playInfo.playlistUrl} target="_blank" rel="noopener noreferrer">{playInfo.playlistUrl}</a> : "없음"}</div>
                            </div>
                        </div>
                    </div>
                </div>
            )}
        </section>
    );
};

export default StreamingHub;
