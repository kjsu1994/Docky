import { Bot, CheckCircle2, Crown, Trophy, UserRound } from "lucide-react";
import UserAvatar from "./UserAvatar.jsx";

const pick = (source, ...keys) => {
  if (!source) return undefined;
  for (const key of keys) {
    if (source[key] !== undefined && source[key] !== null) return source[key];
  }
  return undefined;
};

const toNumber = (value, fallback = 0) => {
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : fallback;
};

const defaultMemberId = (player) => toNumber(pick(player, "memberId", "member_id", "userId", "user_id", "id"), 0);
const defaultSeatNo = (player, index) => toNumber(pick(player, "seatNo", "seat_no", "seat"), index + 1);
const defaultNickname = (player, seatNo) => pick(player, "nickname", "name", "displayName", "display_name") || `좌석 ${seatNo}`;
const defaultProfileUrl = (player) => pick(player, "profileUrl", "profile_url", "profileImageUrl", "profile_image_url") || "";
const defaultLevel = (player) => pick(player, "level", "creatorLevel", "creator_level");
const defaultRewardTier = (player) => pick(player, "rewardTier", "reward_tier");
const defaultFrameCode = (player) => pick(player, "frameCode", "frame_code");
const defaultReady = (player) => Boolean(pick(player, "ready", "isReady", "is_ready"));

const readyBadgeClass = (ready) =>
  ready
    ? "bg-emerald-500/15 text-emerald-700 dark:text-emerald-300"
    : "bg-control text-ink-muted";

const badgeClass = {
  host: "bg-amber-500/15 text-amber-700 dark:text-amber-300",
  me: "bg-sky-500/15 text-sky-700 dark:text-sky-300",
  current: "bg-primary-500/15 text-primary-700 dark:text-primary-300",
  winner: "bg-emerald-600 text-white",
  botPreview: "bg-violet-500/15 text-violet-700 dark:text-violet-300",
};

const DEFAULT_AI_PREVIEW_NAMES = ["AI Rook", "AI Lyra", "AI Kael", "AI Nova", "AI Milo", "AI Sora", "AI Echo", "AI Juno", "AI Theo"];

const statusLabel = (status) => {
  const normalized = String(status || "WAITING").toUpperCase();
  if (normalized === "PLAYING") return "진행 중";
  if (normalized === "FINISHED") return "종료";
  if (normalized === "CANCELLED") return "취소";
  return "대기 중";
};

const GameRoomPlayersPanel = ({
  players = [],
  selectedRoom = null,
  roomStatus = "WAITING",
  myMemberId = 0,
  hostMemberId,
  maxPlayers,
  title = "플레이어",
  getMemberId = defaultMemberId,
  getSeatNo = defaultSeatNo,
  getNickname = defaultNickname,
  getProfileUrl = defaultProfileUrl,
  getLevel = defaultLevel,
  getRewardTier = defaultRewardTier,
  getFrameCode = defaultFrameCode,
  getReady = defaultReady,
  getDetail,
  currentMemberId = 0,
  currentSeatNo = 0,
  winnerMemberId = 0,
  winnerSeatNos = [],
  previewBotCount = 0,
  compact = false,
  dataSmoke = "game-room-players-panel",
  className = "",
}) => {
  const safePlayers = Array.isArray(players) ? players : [];
  const normalizedStatus = String(roomStatus || selectedRoom?.roomStatus || "WAITING").toUpperCase();
  const waiting = normalizedStatus === "WAITING";
  const resolvedHostMemberId = toNumber(hostMemberId ?? pick(selectedRoom, "hostMemberId", "host_member_id"), 0);
  const resolvedMaxPlayers = toNumber(maxPlayers ?? pick(selectedRoom, "maxPlayers", "max_players"), safePlayers.length || 0);
  const winnerSeatSet = new Set((Array.isArray(winnerSeatNos) ? winnerSeatNos : []).map((seatNo) => toNumber(seatNo, 0)).filter(Boolean));
  const rows = safePlayers
    .map((player, index) => {
      const memberId = toNumber(getMemberId(player), 0);
      const rawSeatNo = toNumber(getSeatNo(player, index), 0);
      const seatNo = rawSeatNo > 0 ? rawSeatNo : index + 1;
      return {
        player,
        index,
        memberId,
        seatNo,
        nickname: getNickname(player, seatNo),
        profileUrl: getProfileUrl(player),
        level: getLevel(player),
        rewardTier: getRewardTier(player),
        frameCode: getFrameCode(player),
        ready: Boolean(getReady(player)),
      };
    })
    .sort((left, right) => left.seatNo - right.seatNo);
  const safeBotPreviewCount = waiting ? Math.max(0, Math.min(9, toNumber(previewBotCount, 0))) : 0;
  const occupiedSeats = new Set(rows.map((r) => r.seatNo));
  const botPreviewSlots = [];
  if (safeBotPreviewCount > 0) {
    let seatCursor = 1;
    while (botPreviewSlots.length < safeBotPreviewCount && seatCursor <= Math.max(resolvedMaxPlayers || 12, 12)) {
      if (!occupiedSeats.has(seatCursor)) {
        botPreviewSlots.push({
          seatNo: seatCursor,
          name: DEFAULT_AI_PREVIEW_NAMES[(seatCursor - 1) % DEFAULT_AI_PREVIEW_NAMES.length],
        });
      }
      seatCursor += 1;
    }
  }
  const guests = rows.filter((row) => row.memberId !== resolvedHostMemberId);
  const readyGuestCount = guests.filter((row) => row.ready).length;
  const rosterSummary = waiting
    ? (guests.length
      ? `준비 ${readyGuestCount}/${guests.length}`
      : safeBotPreviewCount > 0
        ? `AI ${safeBotPreviewCount}명 합류 예정`
        : "방장 대기")
    : statusLabel(normalizedStatus);

  return (
    <section className={`${compact ? "space-y-2" : "surface-panel bg-surface/90 p-3.5 sm:p-4"} ${className}`} data-smoke={dataSmoke} data-room-status={normalizedStatus}>
      <div className={`${compact ? "mb-1.5" : "mb-2.5"} flex flex-wrap items-center justify-between gap-2`}>
        <div className="flex items-center gap-1.5 text-xs font-black text-ink-muted sm:text-sm sm:text-ink">
          <UserRound className="h-4 w-4 text-primary-600 dark:text-primary-400" />
          {title}
        </div>
        <div className="flex flex-wrap gap-1.5 text-[11px] font-black">
          <span className="whitespace-nowrap rounded-full bg-control px-2 py-0.5 text-ink-muted">
            {rows.length + botPreviewSlots.length}/{resolvedMaxPlayers || "-"}명
          </span>
          <span className="whitespace-nowrap rounded-full bg-emerald-500/15 px-2 py-0.5 text-emerald-700 dark:text-emerald-300">
            {rosterSummary}
          </span>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
        {rows.map((row) => {
          const isHost = row.memberId > 0 && row.memberId === resolvedHostMemberId;
          const isMe = row.memberId > 0 && row.memberId === toNumber(myMemberId, 0);
          const isCurrent = (currentMemberId && row.memberId === toNumber(currentMemberId, 0)) || (currentSeatNo && row.seatNo === toNumber(currentSeatNo, 0));
          const isWinner = (winnerMemberId && row.memberId === toNumber(winnerMemberId, 0)) || winnerSeatSet.has(row.seatNo);
          const detail = getDetail
            ? getDetail(row.player, { seatNo: row.seatNo, waiting, isHost, isMe, isCurrent, isWinner })
            : `좌석 ${row.seatNo}${isHost ? " · 방장" : ""}`;
          const cardTone = isWinner
            ? "border-emerald-500/35 bg-emerald-500/10"
            : isCurrent && !waiting
              ? "border-amber-500/35 bg-amber-500/10"
              : isMe
                ? "border-sky-500/35 bg-sky-500/10"
                : row.ready && waiting && !isHost
                  ? "border-emerald-500/35 bg-emerald-500/10"
                  : "border-line bg-control/75";

          return (
            <div key={`${row.memberId || "seat"}-${row.seatNo}-${row.index}`} className={`rounded-card border px-3 py-2 ${cardTone}`} data-smoke={`${dataSmoke}-item`} data-ready={row.ready ? "true" : "false"} data-host={isHost ? "true" : "false"}>
              <div className="flex items-center justify-between gap-2">
                <div className="flex min-w-0 items-center gap-2">
                  <UserAvatar
                    name={row.nickname}
                    profileUrl={row.profileUrl}
                    level={row.level}
                    rewardTier={row.rewardTier}
                    frameCode={row.frameCode}
                    size="sm"
                  />
                  <div className="min-w-0">
                    <div className="truncate text-sm font-black text-ink">{row.nickname}</div>
                    <div className="mt-0.5 truncate text-[11px] font-bold text-ink-muted">{detail}</div>
                  </div>
                </div>
                <div className="flex shrink-0 flex-wrap justify-end gap-1">
                  {isWinner && <span className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-black ${badgeClass.winner}`}><Trophy className="h-3 w-3" />승자</span>}
                  {isHost && <span className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-black ${badgeClass.host}`}><Crown className="h-3 w-3" />방장</span>}
                  {waiting && !isHost && <span className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-black ${readyBadgeClass(row.ready)}`}><CheckCircle2 className="h-3 w-3" />{row.ready ? "준비 완료" : "준비 대기"}</span>}
                  {!waiting && isCurrent && !isWinner && <span className={`rounded-full px-2 py-0.5 text-[10px] font-black ${badgeClass.current}`}>현재 차례</span>}
                  {isMe && !isWinner && <span className={`rounded-full px-2 py-0.5 text-[10px] font-black ${badgeClass.me}`}>나</span>}
                </div>
              </div>
            </div>
          );
        })}

        {botPreviewSlots.map((slot) => (
          <div
            key={`ai-preview-${slot.seatNo}`}
            className="rounded-card border border-dashed border-violet-400/50 bg-violet-500/10 px-3 py-2"
            data-smoke={`${dataSmoke}-bot-preview`}
          >
            <div className="flex items-center justify-between gap-2">
              <div className="flex min-w-0 items-center gap-2">
                <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-violet-500/20 text-violet-700 dark:text-violet-300">
                  <Bot className="h-4 w-4" />
                </span>
                <div className="min-w-0">
                  <div className="truncate text-sm font-black text-ink">{slot.name}</div>
                  <div className="mt-0.5 truncate text-[11px] font-bold text-ink-muted">좌석 {slot.seatNo} · 시작 시 자동 합류</div>
                </div>
              </div>
              <span className={`shrink-0 rounded-full px-2 py-0.5 text-[10px] font-black ${badgeClass.botPreview}`}>
                AI 예정
              </span>
            </div>
          </div>
        ))}
      </div>

      {!rows.length && (
        <div className="rounded-card border border-dashed border-line bg-control/80 px-3 py-4 text-center text-xs font-bold text-ink-muted">
          참가자 정보가 도착하면 프로필과 준비 상태가 표시됩니다.
        </div>
      )}
    </section>
  );
};

export default GameRoomPlayersPanel;
