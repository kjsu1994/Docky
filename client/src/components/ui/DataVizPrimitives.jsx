import { useId, useMemo, useState } from "react";

export const RadialProgressRing = ({
    percent = 0,
    size = 64,
    strokeWidth = 6,
    label = "",
    sublabel = "",
    accentClass = "stroke-primary-500",
}) => {
    const safePercent = Math.max(0, Math.min(100, Number(percent) || 0));
    const radius = (size - strokeWidth) / 2;
    const circumference = 2 * Math.PI * radius;
    const dashOffset = circumference * (1 - safePercent / 100);

    return (
        <div className="relative inline-flex shrink-0 items-center justify-center" style={{ width: size, height: size }}>
            <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`} className="-rotate-90" aria-hidden="true">
                <circle
                    cx={size / 2}
                    cy={size / 2}
                    r={radius}
                    fill="none"
                    strokeWidth={strokeWidth}
                    className="stroke-control"
                />
                <circle
                    cx={size / 2}
                    cy={size / 2}
                    r={radius}
                    fill="none"
                    strokeWidth={strokeWidth}
                    strokeLinecap="round"
                    strokeDasharray={circumference}
                    strokeDashoffset={dashOffset}
                    className={`${accentClass} transition-all duration-700 ease-out`}
                />
            </svg>
            {(label || sublabel) && (
                <div className="absolute inset-0 flex flex-col items-center justify-center text-center leading-none">
                    {label ? <span className="text-xs font-bold tabular-nums text-ink">{label}</span> : null}
                    {sublabel ? <span className="mt-0.5 text-[9px] font-semibold text-ink-subtle">{sublabel}</span> : null}
                </div>
            )}
        </div>
    );
};

export const SparklineSvg = ({
    values = [],
    width = 92,
    height = 28,
    strokeClass = "stroke-primary-500",
    fillColor = "#c85a32",
}) => {
    const gradId = useId();
    const safeValues = useMemo(() => {
        const nums = (Array.isArray(values) ? values : []).map((v) => (Number.isFinite(Number(v)) ? Number(v) : 0));
        return nums.length >= 2 ? nums : [0, 0, 0, 0];
    }, [values]);

    const min = Math.min(...safeValues);
    const max = Math.max(...safeValues);
    const span = max - min || 1;
    const padY = 4;

    const points = safeValues.map((v, idx) => {
        const x = (idx / (safeValues.length - 1)) * width;
        const y = height - padY - ((v - min) / span) * (height - padY * 2);
        return [x, y];
    });

    const linePath = points
        .map(([x, y], i) => `${i === 0 ? "M" : "L"} ${x.toFixed(1)} ${y.toFixed(1)}`)
        .join(" ");
    const areaPath = `${linePath} L ${width} ${height} L 0 ${height} Z`;

    return (
        <svg width={width} height={height} viewBox={`0 0 ${width} ${height}`} className="overflow-visible" aria-hidden="true">
            <defs>
                <linearGradient id={gradId} x1="0" y1="0" x2="0" y2="1">
                    <stop offset="0%" stopColor={fillColor} stopOpacity="0.24" />
                    <stop offset="100%" stopColor={fillColor} stopOpacity="0" />
                </linearGradient>
            </defs>
            <path d={areaPath} fill={`url(#${gradId})`} />
            <path d={linePath} fill="none" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round" className={strokeClass} />
        </svg>
    );
};

export const InteractiveAreaChart = ({
    data = [],
    valueKey = "visitors",
    labelKey = "label",
    unit = "",
    color = "#c85a32",
    height = 230,
}) => {
    const gradId = useId();
    const [hoverIndex, setHoverIndex] = useState(null);

    const safeData = useMemo(() => (Array.isArray(data) ? data : []), [data]);
    if (!safeData.length) return null;

    const viewW = 680;
    const viewH = height;
    const padL = 12;
    const padR = 12;
    const padT = 18;
    const padB = 28;
    const innerW = viewW - padL - padR;
    const innerH = viewH - padT - padB;

    const values = safeData.map((d) => Math.max(0, Number(d?.[valueKey] || 0)));
    const maxVal = Math.max(1, ...values);

    const coords = safeData.map((item, idx) => {
        const x = safeData.length === 1 ? padL + innerW / 2 : padL + (idx / (safeData.length - 1)) * innerW;
        const y = padT + innerH - (values[idx] / maxVal) * innerH;
        return { x, y, value: values[idx], label: item?.[labelKey] || "" };
    });

    const linePath = coords.reduce((acc, pt, idx) => {
        if (idx === 0) return `M ${pt.x.toFixed(1)} ${pt.y.toFixed(1)}`;
        const prev = coords[idx - 1];
        const midX = ((prev.x + pt.x) / 2).toFixed(1);
        return `${acc} C ${midX} ${prev.y.toFixed(1)}, ${midX} ${pt.y.toFixed(1)}, ${pt.x.toFixed(1)} ${pt.y.toFixed(1)}`;
    }, "");

    const baselineY = (padT + innerH).toFixed(1);
    const areaPath = `${linePath} L ${coords[coords.length - 1].x.toFixed(1)} ${baselineY} L ${coords[0].x.toFixed(1)} ${baselineY} Z`;

    const activeIdx = hoverIndex !== null ? hoverIndex : coords.length - 1;
    const activePoint = coords[activeIdx];
    const gridRatios = [0, 0.5, 1];
    const labelStep = Math.max(1, Math.ceil(coords.length / 7));

    return (
        <div className="relative w-full select-none">
            <div className="mb-3 flex flex-wrap items-baseline justify-between gap-2">
                <div className="flex items-baseline gap-2">
                    <span className="text-2xl font-bold tabular-nums tracking-tight text-ink">
                        {activePoint.value.toLocaleString("ko-KR")}
                        {unit ? <span className="ml-0.5 text-sm font-semibold text-ink-muted">{unit}</span> : null}
                    </span>
                    <span className="text-xs font-medium text-ink-subtle">
                        {activePoint.label} {hoverIndex !== null ? "선택 지점" : "최근 기준"}
                    </span>
                </div>
                <span className="text-[11px] font-medium text-ink-subtle">
                    최고 {maxVal.toLocaleString("ko-KR")}{unit}
                </span>
            </div>

            <svg
                viewBox={`0 0 ${viewW} ${viewH}`}
                className="h-auto w-full overflow-visible"
                onMouseLeave={() => setHoverIndex(null)}
            >
                <defs>
                    <linearGradient id={gradId} x1="0" y1="0" x2="0" y2="1">
                        <stop offset="0%" stopColor={color} stopOpacity="0.25" />
                        <stop offset="100%" stopColor={color} stopOpacity="0.01" />
                    </linearGradient>
                </defs>

                {gridRatios.map((ratio) => {
                    const y = padT + innerH * ratio;
                    return (
                        <line
                            key={ratio}
                            x1={padL}
                            y1={y}
                            x2={viewW - padR}
                            y2={y}
                            stroke="currentColor"
                            strokeDasharray="3 4"
                            className="text-line"
                            strokeWidth="1"
                        />
                    );
                })}

                <path d={areaPath} fill={`url(#${gradId})`} />
                <path d={linePath} fill="none" stroke={color} strokeWidth="2.4" strokeLinecap="round" />

                {activePoint && (
                    <>
                        <line
                            x1={activePoint.x}
                            y1={padT}
                            x2={activePoint.x}
                            y2={padT + innerH}
                            stroke={color}
                            strokeOpacity="0.35"
                            strokeDasharray="3 3"
                            strokeWidth="1.2"
                        />
                        <circle cx={activePoint.x} cy={activePoint.y} r="5.5" fill={color} fillOpacity="0.2" />
                        <circle cx={activePoint.x} cy={activePoint.y} r="3.2" fill={color} />
                    </>
                )}

                {coords.map((pt, idx) => (
                    <g key={`${pt.label}-${idx}`}>
                        {idx % labelStep === 0 || idx === coords.length - 1 ? (
                            <text
                                x={pt.x}
                                y={viewH - 6}
                                textAnchor="middle"
                                className="fill-ink-subtle text-[10px] font-medium"
                            >
                                {pt.label}
                            </text>
                        ) : null}
                        <rect
                            x={Math.max(0, pt.x - innerW / Math.max(coords.length * 2, 2))}
                            y={padT}
                            width={innerW / Math.max(coords.length, 1)}
                            height={innerH}
                            fill="transparent"
                            className="cursor-crosshair"
                            onMouseEnter={() => setHoverIndex(idx)}
                            onClick={() => setHoverIndex(idx)}
                        />
                    </g>
                ))}
            </svg>
        </div>
    );
};
