import { CheckCircle2, ShieldAlert, Skull, Sparkles } from "lucide-react";
import UserAvatar from "../../../common/UserAvatar.jsx";

const SEAT_RING_COLORS = [
  "ring-rose-400/70",
  "ring-sky-400/70",
  "ring-emerald-400/70",
  "ring-amber-400/70",
  "ring-violet-400/70",
  "ring-teal-400/70",
  "ring-pink-400/70",
  "ring-indigo-400/70",
];

const MEMO_STATES = [
  { key: "", label: "메모", cls: "border-white/15 bg-white/10 text-white/65 hover:bg-white/20" },
  { key: "SUSPECT", label: "의심", cls: "border-rose-400/60 bg-rose-500/25 text-rose-100" },
  { key: "TRUST", label: "신뢰", cls: "border-emerald-400/60 bg-emerald-500/25 text-emerald-100" },
  { key: "POLICE", label: "경찰?", cls: "border-sky-400/60 bg-sky-500/25 text-sky-100" },
  { key: "MAFIA", label: "마피아?", cls: "border-amber-400/60 bg-amber-500/25 text-amber-100" },
];

const ROLE_LABELS = {
  MAFIA: "마피아",
  POLICE: "경찰",
  DOCTOR: "의사",
  CITIZEN: "시민",
};

const get = (obj, snake, camel, fallback = undefined) => obj?.[camel] ?? obj?.[snake] ?? fallback;

const MafiaVillageGrid = ({
  mafiaPlayers = [],
  mySeatNo = 0,
  botSeatNos = new Set(),
  completedSeatNos = new Set(),
  votedSeatNos = new Set(),
  publicRoleClaims = {},
  discussionLog = [],
  voteCounts = {},
  phase = "",
  selectableSeatNos = new Set(),
  selectedTargetSeatNo = 0,
  memosBySeat = {},
  onCycleMemo = () => {},
  onSelectTarget = () => {},
  playerNameBySeat = (seatNo) => `${seatNo}번`,
  playerProfileBySeat = () => "",
  playerLevelMetaBySeat = () => ({}),
  renderRoleSigil = null,
}) => {
  const latestStatementBySeat = new Map();
  for (const stmt of discussionLog) {
    const sNo = Number(get(stmt, "seat_no", "seatNo", 0));
    if (sNo > 0) latestStatementBySeat.set(sNo, stmt);
  }

  return (
    <div data-smoke="mafia-village-grid" className="mt-4">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-1.5 text-[11px] font-black uppercase tracking-[0.14em] text-indigo-200/90">
          <Sparkles className="h-3.5 w-3.5 text-amber-300" />
          마을 용의자 보드
        </div>
        <div className="text-[11px] font-bold text-white/60">
          {selectableSeatNos.size > 0
            ? "카드를 눌러 대상을 바로 선택하거나 우측 메모 핀으로 추리를 기록하세요."
            : "각 카드의 메모 핀을 눌러 나만의 추리(의심·신뢰·경찰?·마피아?)를 기록할 수 있습니다."}
        </div>
      </div>

      <div className="grid grid-cols-2 gap-2 sm:grid-cols-3 lg:grid-cols-4">
        {mafiaPlayers.map((player) => {
          const seatNo = Number(get(player, "seat_no", "seatNo", 0));
          const alive = Boolean(get(player, "alive", "alive", true));
          const role = String(
            get(player, "role", "role", "") || get(player, "revealed_role", "revealedRole", "") || "",
          );
          const isMe = seatNo === Number(mySeatNo);
          const isBot = botSeatNos.has(seatNo);
          const isSelectable = selectableSeatNos.has(seatNo);
          const isSelected = Number(selectedTargetSeatNo) === seatNo && isSelectable;
          const isDone = completedSeatNos.has(seatNo) || votedSeatNos.has(seatNo);
          const claimedRole = publicRoleClaims?.[seatNo] || publicRoleClaims?.[String(seatNo)] || "";
          const lastStmt = latestStatementBySeat.get(seatNo) || null;
          const lastStmtMsg = lastStmt ? String(get(lastStmt, "message", "message", "") || "") : "";
          const voteCount = Number(voteCounts?.[seatNo] ?? voteCounts?.[String(seatNo)] ?? 0);
          const memoKey = memosBySeat[seatNo] || "";
          const memoMeta = MEMO_STATES.find((m) => m.key === memoKey) || MEMO_STATES[0];
          const levelMeta = playerLevelMetaBySeat(seatNo);
          const ringClass = SEAT_RING_COLORS[(Math.max(1, seatNo) - 1) % SEAT_RING_COLORS.length];

          return (
            <div
              key={seatNo}
              role={isSelectable ? "button" : undefined}
              tabIndex={isSelectable ? 0 : undefined}
              onClick={isSelectable ? () => onSelectTarget(seatNo) : undefined}
              onKeyDown={
                isSelectable
                  ? (e) => {
                      if (e.key === "Enter" || e.key === " ") {
                        e.preventDefault();
                        onSelectTarget(seatNo);
                      }
                    }
                  : undefined
              }
              className={`group relative flex flex-col justify-between rounded-2xl border p-2.5 text-left transition ${
                !alive
                  ? "border-white/10 bg-zinc-950/60 opacity-70"
                  : isSelected
                    ? "cursor-pointer border-rose-400 bg-rose-500/20 ring-2 ring-rose-400/80 shadow-lg shadow-rose-950/40"
                    : isSelectable
                      ? "cursor-pointer border-white/15 bg-white/10 hover:border-amber-300/70 hover:bg-white/15"
                      : isMe
                        ? "border-indigo-300/45 bg-indigo-500/15"
                        : "border-white/10 bg-white/10"
              }`}
            >
              <div className="flex items-start justify-between gap-1.5">
                <div className="flex min-w-0 items-center gap-2">
                  <div className={`relative shrink-0 rounded-full ring-2 ${alive ? ringClass : "ring-zinc-600/60 grayscale"}`}>
                    <UserAvatar
                      name={playerNameBySeat(seatNo)}
                      profileUrl={playerProfileBySeat(seatNo)}
                      level={levelMeta.level}
                      rewardTier={levelMeta.rewardTier}
                      frameCode={levelMeta.frameCode}
                      size="xs"
                    />
                    {!alive && (
                      <span className="absolute -bottom-1 -right-1 flex h-4 w-4 items-center justify-center rounded-full bg-zinc-900 text-rose-400 ring-1 ring-rose-400/50">
                        <Skull className="h-2.5 w-2.5" />
                      </span>
                    )}
                  </div>
                  <div className="min-w-0">
                    <div className="flex items-center gap-1">
                      <span className="truncate text-xs font-black text-white">
                        {playerNameBySeat(seatNo)}
                      </span>
                      {isMe && (
                        <span className="shrink-0 rounded-full bg-amber-300 px-1.5 py-0.5 text-[9px] font-black text-zinc-950">
                          나
                        </span>
                      )}
                      {isBot && (
                        <span className="shrink-0 rounded-full bg-white/15 px-1.5 py-0.5 text-[9px] font-black text-indigo-100">
                          AI
                        </span>
                      )}
                    </div>
                    <div className="text-[10px] font-bold text-white/60">
                      {seatNo}번 · {alive ? "생존" : "탈락"}
                    </div>
                  </div>
                </div>

                {!isMe && alive && (
                  <button
                    type="button"
                    onClick={(e) => {
                      e.stopPropagation();
                      onCycleMemo(seatNo);
                    }}
                    title="나만의 추리 메모 전환"
                    className={`shrink-0 rounded-full border px-2 py-0.5 text-[10px] font-black transition ${memoMeta.cls}`}
                  >
                    {memoMeta.label}
                  </button>
                )}
              </div>

              <div className="mt-2 flex flex-wrap items-center gap-1">
                {claimedRole === "POLICE" && (
                  <span className="inline-flex items-center gap-0.5 rounded-full bg-sky-400/25 px-2 py-0.5 text-[10px] font-black text-sky-100 ring-1 ring-sky-300/40">
                    <ShieldAlert className="h-2.5 w-2.5" />
                    경찰 주장
                  </span>
                )}
                {role && (
                  <span className="inline-flex items-center gap-1 rounded-full bg-zinc-950/80 py-0.5 pl-1 pr-2 text-[10px] font-black text-white ring-1 ring-white/20">
                    {renderRoleSigil ? renderRoleSigil(role) : null}
                    {ROLE_LABELS[role] || role}
                  </span>
                )}
                {isDone && alive && (
                  <span className="inline-flex items-center gap-0.5 rounded-full bg-emerald-400/25 px-1.5 py-0.5 text-[10px] font-black text-emerald-100">
                    <CheckCircle2 className="h-2.5 w-2.5" />
                    완료
                  </span>
                )}
                {isSelected && (
                  <span className="rounded-full bg-rose-500 px-1.5 py-0.5 text-[10px] font-black text-white">
                    선택됨
                  </span>
                )}
                {phase === "TRIAL_RESULT" && voteCount > 0 && (
                  <span className="rounded-full bg-amber-400/25 px-1.5 py-0.5 text-[10px] font-black text-amber-100">
                    득표 {voteCount}
                  </span>
                )}
              </div>

              {lastStmtMsg && (
                <p className="mt-2 line-clamp-2 rounded-xl bg-black/30 px-2 py-1 text-[10px] font-bold leading-snug text-indigo-50/85">
                  “{lastStmtMsg}”
                </p>
              )}
            </div>
          );
        })}
      </div>
    </div>
  );
};

export default MafiaVillageGrid;
