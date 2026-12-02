import { useCallback, useEffect, useRef, useState } from "react";
import { Eraser, Highlighter, PaintBucket, PenTool, Redo2, Send, Trash2, Undo2 } from "lucide-react";
import { BRUSH_PRESETS, GOUACHE_PALETTE } from "./telestrationsPromptBank.js";
import { playFoleySound } from "../../../hooks/useGameSound.js";

const CANVAS_W = 640;
const CANVAS_H = 420;
const MAX_HISTORY = 16;

const hexToRgba = (hex) => {
  const clean = String(hex || "#1e293b").replace("#", "");
  const num = parseInt(clean.length === 3 ? clean.split("").map((c) => c + c).join("") : clean, 16);
  return [(num >> 16) & 255, (num >> 8) & 255, num & 255, 255];
};

const scanlineFloodFill = (ctx, startX, startY, fillHex) => {
  const w = ctx.canvas.width;
  const h = ctx.canvas.height;
  const sx = Math.max(0, Math.min(w - 1, Math.floor(startX)));
  const sy = Math.max(0, Math.min(h - 1, Math.floor(startY)));
  const img = ctx.getImageData(0, 0, w, h);
  const data = img.data;
  const idx0 = (sy * w + sx) * 4;
  const tr = data[idx0];
  const tg = data[idx0 + 1];
  const tb = data[idx0 + 2];
  const [fr, fg, fb, fa] = hexToRgba(fillHex);

  const tolerance = 34;
  if (Math.abs(tr - fr) <= 6 && Math.abs(tg - fg) <= 6 && Math.abs(tb - fb) <= 6) {
    return false;
  }

  const matches = (i) =>
    Math.abs(data[i] - tr) <= tolerance &&
    Math.abs(data[i + 1] - tg) <= tolerance &&
    Math.abs(data[i + 2] - tb) <= tolerance;

  const visited = new Uint8Array(w * h);
  const stack = [sx, sy];
  let painted = 0;

  while (stack.length > 0) {
    const y = stack.pop();
    let x = stack.pop();
    while (x >= 0 && !visited[y * w + x] && matches((y * w + x) * 4)) {
      x -= 1;
    }
    x += 1;
    let spanAbove = false;
    let spanBelow = false;
    while (x < w && !visited[y * w + x] && matches((y * w + x) * 4)) {
      const p = y * w + x;
      visited[p] = 1;
      const off = p * 4;
      data[off] = fr;
      data[off + 1] = fg;
      data[off + 2] = fb;
      data[off + 3] = fa;
      painted += 1;

      if (y > 0) {
        const up = (y - 1) * w + x;
        const upMatch = !visited[up] && matches(up * 4);
        if (!spanAbove && upMatch) {
          stack.push(x, y - 1);
          spanAbove = true;
        } else if (spanAbove && !upMatch) {
          spanAbove = false;
        }
      }
      if (y < h - 1) {
        const dn = (y + 1) * w + x;
        const dnMatch = !visited[dn] && matches(dn * 4);
        if (!spanBelow && dnMatch) {
          stack.push(x, y + 1);
          spanBelow = true;
        } else if (spanBelow && !dnMatch) {
          spanBelow = false;
        }
      }
      x += 1;
    }
  }

  if (painted > 0) {
    ctx.putImageData(img, 0, 0);
    return true;
  }
  return false;
};

export const TelestrationsCanvasStudio = ({
  promptText = "",
  promptAuthor = "",
  awaitingPreviousEntry = false,
  mySubmitted = false,
  stepResetKey = "",
  onInkChange,
  onSubmitDrawing,
}) => {
  const canvasRef = useRef(null);
  const strokeRef = useRef({ active: false, lastX: 0, lastY: 0, midX: 0, midY: 0 });
  const historyRef = useRef([]);
  const historyIdxRef = useRef(-1);

  const [tool, setTool] = useState("pen"); // pen | highlighter | fill | eraser
  const [brushColor, setBrushColor] = useState(GOUACHE_PALETTE[0].hex);
  const [brushSize, setBrushSize] = useState(6);
  const [hasInk, setHasInk] = useState(false);
  const [canUndo, setCanUndo] = useState(false);
  const [canRedo, setCanRedo] = useState(false);

  const syncHistoryFlags = useCallback(() => {
    setCanUndo(historyIdxRef.current > 0);
    setCanRedo(historyIdxRef.current >= 0 && historyIdxRef.current < historyRef.current.length - 1);
  }, []);

  const pushSnapshot = useCallback(
    (inkState) => {
      const canvas = canvasRef.current;
      const ctx = canvas?.getContext("2d", { willReadFrequently: true });
      if (!canvas || !ctx) return;
      const snap = ctx.getImageData(0, 0, canvas.width, canvas.height);
      const nextStack = historyRef.current.slice(0, historyIdxRef.current + 1);
      nextStack.push({ data: snap, hasInk: inkState });
      if (nextStack.length > MAX_HISTORY) {
        nextStack.shift();
      }
      historyRef.current = nextStack;
      historyIdxRef.current = nextStack.length - 1;
      setHasInk(inkState);
      onInkChange?.(inkState);
      syncHistoryFlags();
    },
    [onInkChange, syncHistoryFlags]
  );

  const resetPaper = useCallback(() => {
    const canvas = canvasRef.current;
    const ctx = canvas?.getContext("2d", { willReadFrequently: true });
    if (!canvas || !ctx) return;
    ctx.globalAlpha = 1;
    ctx.fillStyle = "#fffdf7";
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    historyRef.current = [];
    historyIdxRef.current = -1;
    pushSnapshot(false);
  }, [pushSnapshot]);

  useEffect(() => {
    resetPaper();
  }, [stepResetKey, resetPaper]);

  const applyHistoryIndex = useCallback(
    (nextIdx) => {
      const canvas = canvasRef.current;
      const ctx = canvas?.getContext("2d", { willReadFrequently: true });
      const entry = historyRef.current[nextIdx];
      if (!canvas || !ctx || !entry) return;
      ctx.putImageData(entry.data, 0, 0);
      historyIdxRef.current = nextIdx;
      setHasInk(entry.hasInk);
      onInkChange?.(entry.hasInk);
      syncHistoryFlags();
      playFoleySound("brushDip");
    },
    [onInkChange, syncHistoryFlags]
  );

  const handleUndo = useCallback(() => {
    if (mySubmitted || historyIdxRef.current <= 0) return;
    applyHistoryIndex(historyIdxRef.current - 1);
  }, [applyHistoryIndex, mySubmitted]);

  const handleRedo = useCallback(() => {
    if (mySubmitted || historyIdxRef.current >= historyRef.current.length - 1) return;
    applyHistoryIndex(historyIdxRef.current + 1);
  }, [applyHistoryIndex, mySubmitted]);

  useEffect(() => {
    const onKeyDown = (event) => {
      if (mySubmitted) return;
      if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === "z") {
        event.preventDefault();
        if (event.shiftKey) handleRedo();
        else handleUndo();
      } else if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === "y") {
        event.preventDefault();
        handleRedo();
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [handleRedo, handleUndo, mySubmitted]);

  const pointOf = (event) => {
    const canvas = canvasRef.current;
    const rect = canvas.getBoundingClientRect();
    return {
      x: ((event.clientX - rect.left) / Math.max(1, rect.width)) * canvas.width,
      y: ((event.clientY - rect.top) / Math.max(1, rect.height)) * canvas.height,
    };
  };

  const activeStrokeColor = tool === "eraser" ? "#fffdf7" : brushColor;
  const activeStrokeAlpha = tool === "highlighter" ? 0.32 : 1;
  const activeStrokeWidth = tool === "eraser" ? Math.max(14, brushSize * 1.9) : tool === "highlighter" ? Math.max(16, brushSize * 2) : brushSize;

  const beginDraw = (event) => {
    if (mySubmitted || awaitingPreviousEntry) return;
    event.preventDefault();
    const canvas = canvasRef.current;
    const ctx = canvas?.getContext("2d", { willReadFrequently: true });
    if (!canvas || !ctx) return;

    const pt = pointOf(event);
    if (tool === "fill") {
      const filled = scanlineFloodFill(ctx, pt.x, pt.y, brushColor);
      if (filled) {
        playFoleySound("brushDip");
        pushSnapshot(true);
      }
      return;
    }

    event.currentTarget.setPointerCapture?.(event.pointerId);
    strokeRef.current = { active: true, lastX: pt.x, lastY: pt.y, midX: pt.x, midY: pt.y };

    ctx.save();
    ctx.globalAlpha = activeStrokeAlpha;
    ctx.fillStyle = activeStrokeColor;
    ctx.beginPath();
    ctx.arc(pt.x, pt.y, Math.max(1.5, activeStrokeWidth / 2), 0, Math.PI * 2);
    ctx.fill();
    ctx.restore();
    if (!hasInk && tool !== "eraser") {
      setHasInk(true);
      onInkChange?.(true);
    }
  };

  const moveDraw = (event) => {
    if (!strokeRef.current.active || mySubmitted || awaitingPreviousEntry) return;
    event.preventDefault();
    const canvas = canvasRef.current;
    const ctx = canvas?.getContext("2d", { willReadFrequently: true });
    if (!canvas || !ctx) return;

    const pt = pointOf(event);
    const { lastX, lastY, midX, midY } = strokeRef.current;
    const nextMidX = (lastX + pt.x) / 2;
    const nextMidY = (lastY + pt.y) / 2;

    ctx.save();
    ctx.globalAlpha = activeStrokeAlpha;
    ctx.strokeStyle = activeStrokeColor;
    ctx.lineWidth = activeStrokeWidth;
    ctx.lineCap = "round";
    ctx.lineJoin = "round";
    ctx.beginPath();
    ctx.moveTo(midX, midY);
    ctx.quadraticCurveTo(lastX, lastY, nextMidX, nextMidY);
    ctx.stroke();
    ctx.restore();

    strokeRef.current = { active: true, lastX: pt.x, lastY: pt.y, midX: nextMidX, midY: nextMidY };
  };

  const endDraw = () => {
    if (!strokeRef.current.active) return;
    strokeRef.current.active = false;
    pushSnapshot(hasInk || tool !== "eraser");
  };

  const handleClear = () => {
    if (mySubmitted) return;
    const canvas = canvasRef.current;
    const ctx = canvas?.getContext("2d", { willReadFrequently: true });
    if (!canvas || !ctx) return;
    ctx.globalAlpha = 1;
    ctx.fillStyle = "#fffdf7";
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    playFoleySound("paperFlip");
    pushSnapshot(false);
  };

  const exportImage = () => {
    const canvas = canvasRef.current;
    if (!canvas) return "";
    const targetLength = 150000;
    const candidates = [
      { width: canvas.width, height: canvas.height, quality: 0.76 },
      { width: 560, height: 368, quality: 0.68 },
      { width: 480, height: 315, quality: 0.6 },
      { width: 400, height: 263, quality: 0.52 },
      { width: 320, height: 210, quality: 0.46 },
    ];
    let best = "";
    for (const c of candidates) {
      const target = c.width === canvas.width ? canvas : document.createElement("canvas");
      if (target !== canvas) {
        target.width = c.width;
        target.height = c.height;
        const ctx = target.getContext("2d");
        ctx.fillStyle = "#fffdf7";
        ctx.fillRect(0, 0, target.width, target.height);
        ctx.drawImage(canvas, 0, 0, target.width, target.height);
      }
      const dataUrl = target.toDataURL("image/jpeg", c.quality);
      best = dataUrl;
      if (dataUrl.length <= targetLength) return dataUrl;
    }
    return best;
  };

  const handleSubmit = () => {
    if (!hasInk || mySubmitted || awaitingPreviousEntry) return;
    onSubmitDrawing?.(exportImage(), brushColor);
  };

  return (
    <div className="space-y-2.5" data-smoke="telestrations-canvas-studio">
      {/* Compact Sticky Prompt Strip (Always visible right above canvas on Mobile & PC!) */}
      <div className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-amber-500/30 bg-amber-500/10 px-3.5 py-2.5">
        <div className="min-w-0 flex-1">
          <div className="flex items-center gap-1.5 text-[10px] font-black uppercase tracking-wider text-amber-700 dark:text-amber-300">
            <span>보고 그릴 문장</span>
            {promptAuthor && <span className="opacity-75">· {promptAuthor}</span>}
          </div>
          <div className="mt-0.5 break-keep text-base font-black leading-snug text-ink sm:text-lg">
            {awaitingPreviousEntry ? "이전 단서를 불러오는 중..." : promptText || "제시어 대기 중"}
          </div>
        </div>
        <button
          type="button"
          onClick={handleSubmit}
          disabled={mySubmitted || !hasInk || awaitingPreviousEntry}
          className="hidden min-h-11 shrink-0 items-center gap-1.5 rounded-xl bg-emerald-600 px-4 text-sm font-black text-white shadow-sm transition hover:bg-emerald-500 active:scale-[0.98] disabled:opacity-45 sm:inline-flex"
        >
          <Send className="h-4 w-4" />
          <span>{mySubmitted ? "제출 완료" : "그림 제출"}</span>
        </button>
      </div>

      {/* Spiral-Bound Sketchbook Frame */}
      <div className="mx-auto max-w-[820px] overflow-hidden rounded-[22px] border border-amber-900/20 bg-[#f6efe1] shadow-panel dark:border-amber-400/20 dark:bg-slate-900/90">
        {/* Brass Spiral Binding Header */}
        <div className="tele-spiral-binding h-3.5 w-full border-b border-amber-900/15 bg-amber-100/80 dark:border-amber-500/20 dark:bg-slate-800/90" aria-hidden="true" />

        {/* Canvas Workspace */}
        <div className="flex justify-center p-2 sm:p-3">
          <canvas
            ref={canvasRef}
            width={CANVAS_W}
            height={CANVAS_H}
            className={`tele-paper-surface h-auto w-full max-w-[740px] touch-none rounded-2xl border border-amber-900/15 shadow-inner ${
              tool === "fill" ? "cursor-cell" : tool === "eraser" ? "cursor-grab" : "cursor-crosshair"
            } ${awaitingPreviousEntry || mySubmitted ? "pointer-events-none opacity-65" : ""}`}
            aria-label="텔레스트레이션 스케치북 캔버스"
            aria-disabled={awaitingPreviousEntry || mySubmitted ? "true" : undefined}
            onPointerDown={beginDraw}
            onPointerMove={moveDraw}
            onPointerUp={endDraw}
            onPointerLeave={endDraw}
            onPointerCancel={endDraw}
          />
        </div>

        {/* Studio Tool Dock (Touch-First 44px Targets) */}
        <div className="space-y-2.5 border-t border-line bg-surface/95 px-3 py-2.5 sm:px-4">
          {/* Row 1: Tools + Brush Sizes + Undo/Redo/Clear */}
          <div className="flex flex-wrap items-center justify-between gap-2">
            {/* Drawing Modes */}
            <div className="inline-flex items-center gap-1 rounded-xl border border-line bg-control p-1">
              {[
                { id: "pen", label: "펜", Icon: PenTool },
                { id: "highlighter", label: "형광", Icon: Highlighter },
                { id: "fill", label: "채우기", Icon: PaintBucket },
                { id: "eraser", label: "지우개", Icon: Eraser },
              ].map(({ id, label, Icon }) => {
                const active = tool === id;
                return (
                  <button
                    key={id}
                    type="button"
                    disabled={mySubmitted}
                    onClick={() => {
                      setTool(id);
                      playFoleySound("brushDip");
                    }}
                    aria-label={label}
                    title={label}
                    className={`inline-flex h-9 items-center gap-1 rounded-lg px-2.5 text-xs font-black transition touch-manipulation ${
                      active
                        ? "bg-ink text-ink-inverse shadow-sm"
                        : "text-ink-muted hover:bg-surface hover:text-ink"
                    }`}
                  >
                    <Icon className="h-3.5 w-3.5" />
                    <span className="hidden xs:inline sm:inline">{label}</span>
                  </button>
                );
              })}
            </div>

            {/* Brush Size Circles */}
            <div className="inline-flex items-center gap-1 rounded-xl border border-line bg-control p-1">
              {BRUSH_PRESETS.map((preset) => {
                const active = brushSize === preset.size;
                return (
                  <button
                    key={preset.size}
                    type="button"
                    disabled={mySubmitted}
                    onClick={() => {
                      setBrushSize(preset.size);
                      if (tool === "fill") setTool("pen");
                      playFoleySound("brushDip");
                    }}
                    aria-label={`브러시 ${preset.label}`}
                    title={`${preset.label} (${preset.size}px)`}
                    className={`inline-flex h-9 w-9 items-center justify-center rounded-lg transition touch-manipulation ${
                      active ? "bg-surface ring-2 ring-primary-500/60" : "hover:bg-surface/70"
                    }`}
                  >
                    <span
                      className="rounded-full bg-ink"
                      style={{
                        width: Math.min(20, Math.max(5, preset.size * 0.85)),
                        height: Math.min(20, Math.max(5, preset.size * 0.85)),
                      }}
                    />
                  </button>
                );
              })}
            </div>

            {/* Undo / Redo / Clear */}
            <div className="inline-flex items-center gap-1">
              <button
                type="button"
                onClick={handleUndo}
                disabled={mySubmitted || !canUndo}
                aria-label="실행 취소"
                title="실행 취소 (Ctrl+Z)"
                className="inline-flex h-9 w-9 items-center justify-center rounded-xl border border-line bg-control text-ink transition hover:bg-surface touch-manipulation disabled:opacity-35"
              >
                <Undo2 className="h-4 w-4" />
              </button>
              <button
                type="button"
                onClick={handleRedo}
                disabled={mySubmitted || !canRedo}
                aria-label="다시 실행"
                title="다시 실행 (Ctrl+Y)"
                className="inline-flex h-9 w-9 items-center justify-center rounded-xl border border-line bg-control text-ink transition hover:bg-surface touch-manipulation disabled:opacity-35"
              >
                <Redo2 className="h-4 w-4" />
              </button>
              <button
                type="button"
                onClick={handleClear}
                disabled={mySubmitted || !hasInk}
                aria-label="캔버스 전체 지우기"
                title="전체 지우기"
                className="inline-flex h-9 items-center gap-1 rounded-xl border border-rose-500/25 bg-rose-500/10 px-2.5 text-xs font-black text-rose-700 transition hover:bg-rose-500/20 dark:text-rose-300 touch-manipulation disabled:opacity-35"
              >
                <Trash2 className="h-3.5 w-3.5" />
                <span className="hidden sm:inline">초기화</span>
              </button>
            </div>
          </div>

          {/* Row 2: 12-Color Gouache Swatches */}
          <div className="grid grid-cols-6 gap-1.5 sm:grid-cols-12">
            {GOUACHE_PALETTE.map((swatch) => {
              const selected = tool !== "eraser" && brushColor.toLowerCase() === swatch.hex.toLowerCase();
              return (
                <button
                  key={swatch.hex}
                  type="button"
                  disabled={mySubmitted}
                  aria-label={`색상 ${swatch.name}`}
                  title={swatch.name}
                  onClick={() => {
                    setBrushColor(swatch.hex);
                    if (tool === "eraser") setTool("pen");
                    playFoleySound("brushDip");
                  }}
                  className={`flex h-9 w-full items-center justify-center rounded-xl border transition touch-manipulation ${
                    selected
                      ? "scale-105 border-primary-500 ring-2 ring-primary-500/40"
                      : "border-line hover:scale-105"
                  }`}
                  style={{ backgroundColor: swatch.hex }}
                >
                  {selected && (
                    <span
                      className={`h-2.5 w-2.5 rounded-full ${
                        swatch.hex === "#ffffff" || swatch.hex === "#eab308" || swatch.hex === "#fdba74"
                          ? "bg-slate-900"
                          : "bg-white"
                      }`}
                    />
                  )}
                </button>
              );
            })}
          </div>

          {/* Mobile Full-Width Submit CTA */}
          <button
            type="button"
            onClick={handleSubmit}
            disabled={mySubmitted || !hasInk || awaitingPreviousEntry}
            className="inline-flex min-h-12 w-full items-center justify-center gap-2 rounded-2xl bg-emerald-600 px-4 text-sm font-black text-white shadow-md transition hover:bg-emerald-500 active:scale-[0.98] touch-manipulation disabled:opacity-45 sm:hidden"
          >
            <Send className="h-4 w-4" />
            <span>{mySubmitted ? "제출 완료" : "그림 제출"}</span>
          </button>
        </div>
      </div>
    </div>
  );
};

export default TelestrationsCanvasStudio;
