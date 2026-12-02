export const groupNoThanksRuns = (cards = []) => {
  const sorted = [...(Array.isArray(cards) ? cards : [])]
    .map((v) => Number(v))
    .filter((v) => Number.isFinite(v))
    .sort((a, b) => a - b);
  if (!sorted.length) return [];
  const runs = [];
  let current = [sorted[0]];
  for (let i = 1; i < sorted.length; i += 1) {
    if (sorted[i] === current[current.length - 1] + 1) {
      current.push(sorted[i]);
    } else {
      runs.push(current);
      current = [sorted[i]];
    }
  }
  runs.push(current);
  return runs;
};

export const scoreNoThanksCards = (cards = []) =>
  groupNoThanksRuns(cards).reduce((sum, run) => sum + run[0], 0);

export const previewNoThanksTake = (cards = [], currentCard, potChips = 0) => {
  const card = Number(currentCard);
  if (!Number.isFinite(card) || card <= 0) {
    return {
      valid: false,
      cardDelta: 0,
      netDelta: 0,
      runEffect: "NONE",
      savedPoints: 0,
      label: "",
    };
  }
  const owned = new Set(
    (Array.isArray(cards) ? cards : []).map((v) => Number(v)).filter((v) => Number.isFinite(v))
  );
  const before = scoreNoThanksCards([...owned]);
  const after = scoreNoThanksCards([...owned, card]);
  const cardDelta = after - before;
  const pot = Math.max(0, Number(potChips) || 0);
  const netDelta = cardDelta - pot;
  const leftHeld = owned.has(card - 1);
  const rightHeld = owned.has(card + 1);
  const runEffect = leftHeld && rightHeld
    ? "BRIDGE"
    : leftHeld
      ? "EXTEND_HIGH"
      : rightHeld
        ? "EXTEND_LOW"
        : "NONE";
  const savedPoints = Math.max(0, card - cardDelta);
  let label = `순 ${netDelta > 0 ? `+${netDelta}` : netDelta}점`;
  if (runEffect === "BRIDGE") {
    label = `브릿지 완성! ${savedPoints}점 절약 · 순 ${netDelta > 0 ? `+${netDelta}` : netDelta}점`;
  } else if (runEffect === "EXTEND_HIGH") {
    label = `연속 연결(0점 추가) · 순 ${netDelta > 0 ? `+${netDelta}` : netDelta}점`;
  } else if (runEffect === "EXTEND_LOW") {
    label = `하한 갱신(${savedPoints}점 절약) · 순 ${netDelta > 0 ? `+${netDelta}` : netDelta}점`;
  }
  return {
    valid: true,
    cardDelta,
    netDelta,
    runEffect,
    savedPoints,
    connected: runEffect !== "NONE",
    label,
  };
};

export const findOpponentAdjacency = (players = [], myMemberId, currentCard) => {
  const card = Number(currentCard);
  if (!Number.isFinite(card) || card <= 0) return [];
  return (Array.isArray(players) ? players : [])
    .filter((p) => Number(p?.memberId) !== Number(myMemberId))
    .filter((p) => {
      const set = new Set((p?.cards || []).map((v) => Number(v)));
      return set.has(card - 1) || set.has(card + 1);
    })
    .map((p) => ({
      memberId: p.memberId,
      nickname: p.nickname,
      bridge: (p.cards || []).includes(card - 1) && (p.cards || []).includes(card + 1),
    }));
};
