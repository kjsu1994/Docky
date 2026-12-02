import { useState } from "react";
import { MessageSquareQuote, Siren, Sparkles } from "lucide-react";
import UserAvatar from "../../../common/UserAvatar.jsx";

const get = (obj, snake, camel, fallback = undefined) => obj?.[camel] ?? obj?.[snake] ?? fallback;

const STATEMENT_META = {
  POLICE_CLAIM: {
    badge: "경찰 고발",
    badgeCls: "bg-sky-100 text-sky-800 dark:bg-sky-500/20 dark:text-sky-200",
    cardCls: "border-sky-200 bg-sky-50/70 dark:border-sky-400/30 dark:bg-sky-950/30",
  },
  POLICE_CLEAR: {
    badge: "경찰 확인",
    badgeCls: "bg-teal-100 text-teal-800 dark:bg-teal-500/20 dark:text-teal-200",
    cardCls: "border-teal-200 bg-teal-50/70 dark:border-teal-400/30 dark:bg-teal-950/30",
  },
  COUNTER_CLAIM: {
    badge: "맞경찰 주장",
    badgeCls: "bg-fuchsia-100 text-fuchsia-800 dark:bg-fuchsia-500/20 dark:text-fuchsia-200",
    cardCls: "border-fuchsia-200 bg-fuchsia-50/70 dark:border-fuchsia-400/30 dark:bg-fuchsia-950/30",
  },
  SAVE_HINT: {
    badge: "보호 단서",
    badgeCls: "bg-emerald-100 text-emerald-800 dark:bg-emerald-500/20 dark:text-emerald-200",
    cardCls: "border-emerald-200 bg-emerald-50/70 dark:border-emerald-400/30 dark:bg-emerald-950/30",
  },
  ACCUSE: {
    badge: "의심 제기",
    badgeCls: "bg-rose-100 text-rose-800 dark:bg-rose-500/20 dark:text-rose-200",
    cardCls: "border-rose-200 bg-rose-50/60 dark:border-rose-400/30 dark:bg-rose-950/25",
  },
  TRUST: {
    badge: "신뢰",
    badgeCls: "bg-emerald-100 text-emerald-800 dark:bg-emerald-500/20 dark:text-emerald-200",
    cardCls: "border-emerald-200 bg-emerald-50/50 dark:border-emerald-400/25 dark:bg-emerald-950/20",
  },
  DEFEND: {
    badge: "변론",
    badgeCls: "bg-slate-200 text-slate-700 dark:bg-white/15 dark:text-slate-200",
    cardCls: "border-line bg-control",
  },
};

const QUICK_ACTIONS = [
  { code: "ACCUSE", label: "의심 제기", needsTarget: true, tone: "border-rose-300/70 bg-rose-500/15 text-rose-700 hover:bg-rose-500/25 dark:text-rose-200" },
  { code: "TRUST", label: "신뢰 표시", needsTarget: true, tone: "border-emerald-300/70 bg-emerald-500/15 text-emerald-700 hover:bg-emerald-500/25 dark:text-emerald-200" },
  { code: "CLAIM_POLICE_MAFIA", label: "경찰 · 마피아 지목!", needsTarget: true, tone: "border-sky-400/70 bg-sky-500/15 text-sky-700 hover:bg-sky-500/25 dark:text-sky-200" },
  { code: "CLAIM_POLICE_TOWN", label: "경찰 · 시민 확인", needsTarget: true, tone: "border-teal-400/70 bg-teal-500/15 text-teal-700 hover:bg-teal-500/25 dark:text-teal-200" },
  { code: "DEFEND", label: "결백 변론", needsTarget: false, tone: "border-line bg-control text-ink hover:bg-surface-strong" },
];

const MafiaDiscussionFeed = ({
  discussionLog = [],
  phase = "",
  roundNo = 0,
  mySeatNo = 0,
  myAlive = true,
  botSeatNos = new Set(),
  aliveOthers = [],
  playerNameBySeat = (seatNo) => `${seatNo}번`,
  playerProfileBySeat = () => "",
  playerLevelMetaBySeat = () => ({}),
  onSubmitStatement = async () => {},
}) => {
  const [targetSeatNo, setTargetSeatNo] = useState(0);
  const [submitting, setSubmitting] = useState(false);

  const canSpeak = myAlive && (phase === "DISCUSSION" || phase === "VOTING");
  const myRoundCount = discussionLog.filter(
    (stmt) =>
      Number(get(stmt, "round_no", "roundNo", 0)) === Number(roundNo) &&
      Number(get(stmt, "seat_no", "seatNo", 0)) === Number(mySeatNo),
  ).length;
  const remainingSpeeches = Math.max(0, 3 - myRoundCount);

  const effectiveTargetSeat = aliveOthers.some((p) => Number(get(p, "seat_no", "seatNo", 0)) === Number(targetSeatNo))
    ? Number(targetSeatNo)
    : Number(get(aliveOthers[0], "seat_no", "seatNo", 0)) || 0;

  const handleSpeak = async (action) => {
    if (submitting || !canSpeak || remainingSpeeches <= 0) return;
    if (action.needsTarget && !effectiveTargetSeat) return;
    setSubmitting(true);
    try {
      await onSubmitStatement({
        pieceCode: action.code,
        targetSeatNo: action.needsTarget ? effectiveTargetSeat : null,
      });
    } finally {
      setSubmitting(false);
    }
  };

  const recentStatements = [...discussionLog].slice(-12).reverse();

  return (
    <section
      data-smoke="mafia-discussion-feed"
      className="rounded-[1.5rem] border border-line bg-surface p-4 shadow-lg"
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <MessageSquareQuote className="h-4 w-4 text-sky-600 dark:text-sky-400" />
          <h3 className="text-sm font-black text-ink">마을 토론 · 실시간 증언</h3>
        </div>
        <span className="rounded-full border border-line bg-control px-2.5 py-0.5 text-[11px] font-black text-ink-muted">
          {recentStatements.length > 0 ? `총 ${discussionLog.length}건` : "낮 토론 시작 시 AI·참가자 증언 표시"}
        </span>
      </div>

      {canSpeak && (
        <div className="mt-3 rounded-2xl border border-line bg-control p-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-1.5 text-xs font-black text-ink">
              <Siren className="h-3.5 w-3.5 text-rose-500" />
              원터치 발언 · 블러핑
            </div>
            <span className="text-[11px] font-bold text-ink-muted">
              이번 라운드 {remainingSpeeches}/3회 남음
            </span>
          </div>

          {aliveOthers.length > 0 && (
            <div className="mt-2 flex flex-wrap items-center gap-1.5">
              <span className="text-[11px] font-black text-ink-muted">대상:</span>
              {aliveOthers.map((player) => {
                const sNo = Number(get(player, "seat_no", "seatNo", 0));
                const active = sNo === effectiveTargetSeat;
                return (
                  <button
                    key={sNo}
                    type="button"
                    onClick={() => setTargetSeatNo(sNo)}
                    className={`min-h-8 rounded-full border px-2.5 py-1 text-xs font-black transition ${
                      active
                        ? "border-slate-900 bg-slate-900 text-white dark:border-amber-300 dark:bg-amber-300 dark:text-zinc-950"
                        : "border-line bg-surface text-ink hover:border-sky-400/60"
                    }`}
                  >
                    {playerNameBySeat(sNo)}
                  </button>
                );
              })}
            </div>
          )}

          <div className="mt-2.5 flex flex-wrap gap-1.5">
            {QUICK_ACTIONS.map((act) => {
              const disabled = submitting || remainingSpeeches <= 0 || (act.needsTarget && !effectiveTargetSeat);
              return (
                <button
                  key={act.code}
                  type="button"
                  disabled={disabled}
                  onClick={() => handleSpeak(act)}
                  className={`min-h-10 rounded-xl border px-3 py-1.5 text-xs font-black transition disabled:cursor-not-allowed disabled:opacity-40 ${act.tone}`}
                >
                  {act.label}
                </button>
              );
            })}
          </div>
          <p className="mt-2 text-[11px] font-bold text-ink-muted">
            발언하면 AI 플레이어들이 즉시 반응하거나 맞경찰 블러핑으로 대응합니다!
          </p>
        </div>
      )}

      {recentStatements.length > 0 ? (
        <div className="mt-3 max-h-72 space-y-2 overflow-y-auto pr-1">
          {recentStatements.map((stmt, idx) => {
            const stmtId = get(stmt, "id", "id", idx);
            const stmtRound = Number(get(stmt, "round_no", "roundNo", 0));
            const speakerSeat = Number(get(stmt, "seat_no", "seatNo", 0));
            const targetSeat = Number(get(stmt, "target_seat_no", "targetSeatNo", 0));
            const kind = String(get(stmt, "kind", "kind", "ACCUSE") || "ACCUSE");
            const message = String(get(stmt, "message", "message", "") || "");
            const meta = STATEMENT_META[kind] || STATEMENT_META.ACCUSE;
            const isMe = speakerSeat === Number(mySeatNo);
            const isBot = botSeatNos.has(speakerSeat);
            const levelMeta = playerLevelMetaBySeat(speakerSeat);

            return (
              <div
                key={`${stmtId}-${idx}`}
                className={`rounded-2xl border px-3 py-2.5 transition ${meta.cardCls}`}
              >
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex min-w-0 items-center gap-2">
                    <UserAvatar
                      name={playerNameBySeat(speakerSeat)}
                      profileUrl={playerProfileBySeat(speakerSeat)}
                      level={levelMeta.level}
                      rewardTier={levelMeta.rewardTier}
                      frameCode={levelMeta.frameCode}
                      size="xs"
                    />
                    <span className="truncate text-xs font-black text-ink">
                      {playerNameBySeat(speakerSeat)}
                    </span>
                    {isMe && (
                      <span className="rounded-full bg-amber-300 px-1.5 py-0.5 text-[9px] font-black text-zinc-950">
                        나
                      </span>
                    )}
                    {isBot && (
                      <span className="rounded-full bg-control px-1.5 py-0.5 text-[9px] font-black text-ink-muted border border-line">
                        AI
                      </span>
                    )}
                    <span className={`rounded-full px-2 py-0.5 text-[10px] font-black ${meta.badgeCls}`}>
                      {meta.badge}
                    </span>
                  </div>
                  <div className="flex items-center gap-1.5 text-[10px] font-black text-ink-muted">
                    {targetSeat > 0 && (
                      <span className="rounded-full bg-surface px-2 py-0.5 text-ink border border-line">
                        → {playerNameBySeat(targetSeat)}
                      </span>
                    )}
                    {stmtRound > 0 && <span>R{stmtRound}</span>}
                  </div>
                </div>
                <p className="mt-1.5 text-xs font-bold leading-relaxed text-ink">
                  {message}
                </p>
              </div>
            );
          })}
        </div>
      ) : (
        <div className="mt-3 flex items-center gap-2 rounded-2xl border border-dashed border-line bg-control px-3 py-3 text-xs font-bold text-ink-muted">
          <Sparkles className="h-4 w-4 shrink-0 text-amber-500" />
          낮 토론 단계가 시작되면 경찰의 고발, 마피아의 맞경찰 블러핑, 시민들의 추리 발언이 이곳에 실시간으로 기록됩니다.
        </div>
      )}
    </section>
  );
};

export default MafiaDiscussionFeed;
