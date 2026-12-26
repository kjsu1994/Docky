import { useCallback, useEffect, useMemo, useState } from "react";
import {
    Activity,
    Award,
    Calendar,
    Eye,
    MessageSquare,
    TrendingDown,
    TrendingUp,
    UserCheck,
    Users,
    UserX,
} from "lucide-react";
import { statsAdapter, statsErrorMessage } from "../../adapters/statsAdapter.js";
import { formatNumber } from "../../utils/helpers.js";
import { logClientError } from "../../utils/clientDiagnostics.js";
import { notifyError } from "../../utils/toast.js";
import { LoadingSpinner } from "../../components/LoadingSpinner.jsx";
import { ErrorMessage } from "../../components/ErrorMessage.jsx";
import { KpiStatCard, PageHeader, SegmentedTabs, StatusBadge } from "../../components/ui/PlatformPrimitives.jsx";
import { InteractiveAreaChart } from "../../components/ui/DataVizPrimitives.jsx";

const toChangeRate = (value) => {
    const num = Number(value);
    return Number.isNaN(num) || !Number.isFinite(num) ? 0 : num;
};

const toPercentLabel = (value) => {
    const num = toChangeRate(value);
    return `${num > 0 ? "+" : ""}${num.toFixed(2)}%`;
};

const toDateLabel = (value) => (value ? String(value).slice(5) : "-");

const CHART_METRICS = [
    { value: "visitors", label: "방문자", unit: "명", color: "#c85a32" },
    { value: "newBoards", label: "신규 게시글", unit: "건", color: "#10b981" },
    { value: "newComments", label: "신규 댓글", unit: "건", color: "#8b5cf6" },
];

export const Statistics = () => {
    const [summary, setSummary] = useState(null);
    const [visitorsCompare, setVisitorsCompare] = useState(null);
    const [trend, setTrend] = useState({ days: 7, items: [] });
    const [days, setDays] = useState(7);
    const [chartMetric, setChartMetric] = useState("visitors");
    const [loading, setLoading] = useState(true);
    const [trendLoading, setTrendLoading] = useState(false);
    const [error, setError] = useState("");
    const [trendError, setTrendError] = useState("");

    const fetchTrend = useCallback(async (selectedDays) => {
        setTrendLoading(true);
        setTrendError("");
        try {
            setTrend(await statsAdapter.fetchTrend(selectedDays));
        } catch (err) {
            logClientError("statistics.trend.fetch", err);
            const message = statsErrorMessage(err, "추이 데이터를 불러오지 못했습니다.");
            setTrendError(message);
            notifyError(message);
        } finally {
            setTrendLoading(false);
        }
    }, []);

    const fetchData = useCallback(async () => {
        setLoading(true);
        setError("");
        setTrendError("");
        try {
            const result = await statsAdapter.fetchDashboard({ days: 7 });
            setSummary(result.summary);
            setVisitorsCompare(result.visitorsCompare);
            setTrend(result.trend);
            setDays(result.trend.days || 7);
        } catch (fetchError) {
            logClientError("statistics.dashboard.fetch", fetchError);
            setError(statsErrorMessage(fetchError, "통계 데이터를 불러오지 못했습니다."));
        } finally {
            setLoading(false);
        }
    }, []);

    useEffect(() => {
        fetchData();
    }, [fetchData]);

    useEffect(() => {
        if (days === trend.days) return;
        fetchTrend(days);
    }, [days, fetchTrend, trend.days]);

    const changeRate = toChangeRate(visitorsCompare?.dayOverDayChangeRate);
    const isGrowth = changeRate >= 0;

    const chartData = useMemo(
        () =>
            (trend.items || []).map((item) => ({
                label: toDateLabel(item.date),
                date: item.date,
                visitors: Number(item.visitors || 0),
                newBoards: Number(item.newBoards || 0),
                newComments: Number(item.newComments || 0),
            })),
        [trend.items],
    );

    const activeMetricMeta = CHART_METRICS.find((m) => m.value === chartMetric) || CHART_METRICS[0];

    if (loading) return <LoadingSpinner text="통계 데이터 로딩 중..." />;
    if (error) return <ErrorMessage message={error} onRetry={fetchData} />;

    return (
        <div className="space-y-6 pb-10">
            <PageHeader
                eyebrow="인사이트"
                title="커뮤니티 통계"
                description="방문자 증감과 기간별 게시글·댓글 활동 추이를 인터랙티브 차트로 확인합니다."
                badge={
                    visitorsCompare ? (
                        <StatusBadge tone={isGrowth ? "emerald" : "rose"}>
                            {isGrowth ? <TrendingUp className="h-3 w-3" /> : <TrendingDown className="h-3 w-3" />}
                            전일 대비 {toPercentLabel(changeRate)}
                        </StatusBadge>
                    ) : null
                }
            />

            {summary && (
                <section className="grid grid-cols-2 gap-3.5 lg:grid-cols-3 xl:grid-cols-6">
                    <KpiStatCard icon={Users} label="전체 회원" value={formatNumber(summary.totalMembers)} tone="blue" />
                    <KpiStatCard icon={UserCheck} label="활성 회원" value={formatNumber(summary.activeMembers)} tone="emerald" />
                    <KpiStatCard icon={UserX} label="탈퇴 회원" value={formatNumber(summary.quitMembers)} tone="rose" />
                    <KpiStatCard icon={MessageSquare} label="전체 게시글" value={formatNumber(summary.totalBoards)} tone="emerald" />
                    <KpiStatCard icon={Award} label="전체 댓글" value={formatNumber(summary.totalComments)} tone="violet" />
                    <KpiStatCard icon={Eye} label="오늘 방문자" value={formatNumber(summary.todayVisitors)} tone="amber" />
                </section>
            )}

            {/* Vercel Analytics Style Interactive Area Chart */}
            <section className="surface-panel space-y-5 p-5 sm:p-6">
                <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                    <div className="flex items-center gap-2">
                        <Activity className="h-4 w-4 text-primary-500" />
                        <h2 className="text-base font-bold text-ink">기간별 활동 추이</h2>
                    </div>
                    <div className="flex flex-wrap items-center gap-2">
                        <SegmentedTabs
                            ariaLabel="차트 지표 선택"
                            value={chartMetric}
                            onChange={setChartMetric}
                            items={CHART_METRICS.map((m) => ({ value: m.value, label: m.label }))}
                        />
                        <SegmentedTabs
                            ariaLabel="조회 기간"
                            value={String(days)}
                            onChange={(v) => setDays(Number(v))}
                            items={[
                                { value: "7", label: "7일" },
                                { value: "14", label: "14일" },
                                { value: "30", label: "30일" },
                            ]}
                        />
                    </div>
                </div>

                {trendLoading ? (
                    <LoadingSpinner size="sm" text="추이 데이터 로딩 중..." />
                ) : trendError ? (
                    <ErrorMessage message={trendError} onRetry={() => fetchTrend(days)} />
                ) : chartData.length === 0 ? (
                    <div className="py-10 text-center text-sm text-ink-muted">표시할 추이 데이터가 없습니다.</div>
                ) : (
                    <>
                        <div className="rounded-2xl border border-line bg-control/35 p-4 sm:p-5">
                            <InteractiveAreaChart
                                data={chartData}
                                valueKey={activeMetricMeta.value}
                                labelKey="label"
                                unit={activeMetricMeta.unit}
                                color={activeMetricMeta.color}
                            />
                        </div>

                        {/* Compact Daily Breakdown Table */}
                        <div className="overflow-x-auto rounded-xl border border-line">
                            <table className="min-w-full text-xs">
                                <thead className="bg-control text-ink-muted">
                                    <tr>
                                        <th className="px-4 py-2.5 text-left font-semibold">날짜</th>
                                        <th className="px-4 py-2.5 text-right font-semibold">방문자</th>
                                        <th className="px-4 py-2.5 text-right font-semibold">신규 게시글</th>
                                        <th className="px-4 py-2.5 text-right font-semibold">신규 댓글</th>
                                    </tr>
                                </thead>
                                <tbody className="divide-y divide-line/70 tabular-nums">
                                    {chartData.slice(-10).reverse().map((row) => (
                                        <tr key={row.date} className="hover:bg-control/40">
                                            <td className="px-4 py-2.5 font-semibold text-ink">{row.label}</td>
                                            <td className="px-4 py-2.5 text-right text-ink-muted">{formatNumber(row.visitors)}</td>
                                            <td className="px-4 py-2.5 text-right text-emerald-600 dark:text-emerald-400">{formatNumber(row.newBoards)}</td>
                                            <td className="px-4 py-2.5 text-right text-violet-600 dark:text-violet-400">{formatNumber(row.newComments)}</td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        </div>
                    </>
                )}
            </section>

            {visitorsCompare && (
                <section className="surface-panel p-5 sm:p-6">
                    <div className="mb-4 flex items-center justify-between gap-2">
                        <h2 className="flex items-center gap-2 text-base font-bold text-ink">
                            <Calendar className="h-4 w-4 text-primary-500" />
                            방문자 비교 (오늘 vs 어제)
                        </h2>
                        <StatusBadge tone={isGrowth ? "emerald" : "rose"}>{toPercentLabel(changeRate)}</StatusBadge>
                    </div>
                    <div className="grid grid-cols-1 gap-3.5 sm:grid-cols-2">
                        <div className="rounded-xl border border-line bg-control/45 px-4 py-3.5">
                            <div className="text-xs font-medium text-ink-muted">오늘 방문자</div>
                            <div className="mt-1 text-2xl font-bold tabular-nums text-ink">{formatNumber(visitorsCompare.todayVisitors)}</div>
                        </div>
                        <div className="rounded-xl border border-line bg-control/45 px-4 py-3.5">
                            <div className="text-xs font-medium text-ink-muted">어제 방문자</div>
                            <div className="mt-1 text-2xl font-bold tabular-nums text-ink">{formatNumber(visitorsCompare.yesterdayVisitors)}</div>
                        </div>
                    </div>
                </section>
            )}
        </div>
    );
};

export default Statistics;
