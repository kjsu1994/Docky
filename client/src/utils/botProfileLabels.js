const BOT_ARCHETYPE_MAP = {
  "tempo gambler": {
    label: "공격형 승부사",
    summary: "빠른 템포·과감한 승부",
  },
  planner: {
    label: "전략 설계자",
    summary: "안정적 이득·실수 최소화",
  },
  opportunist: {
    label: "기회 포착가",
    summary: "역전 타이밍 집중 공략",
  },
  disruptor: {
    label: "견제 전문가",
    summary: "선두 압박·상대 경로 차단",
  },
  sprinter: {
    label: "속공 주자",
    summary: "초반 선점·빠른 전개",
  },
  balancer: {
    label: "균형 전략가",
    summary: "상황별 유연한 효율 운영",
  },
};

const normalizeKey = (value) => String(value || "").trim().toLowerCase();

const hasKorean = (text) => /[가-힣]/.test(String(text || ""));

export const localizeBotArchetype = (archetype) => {
  const raw = String(archetype || "").trim();
  if (!raw) return "AI 전략";
  if (hasKorean(raw)) return raw;
  const matched = BOT_ARCHETYPE_MAP[normalizeKey(raw)];
  return matched ? matched.label : "AI 전략";
};

export const localizeBotProfile = (botProfile) => {
  if (!botProfile || typeof botProfile !== "object") {
    return { label: "AI", summary: "", line: "AI" };
  }
  const rawArchetype = String(botProfile.archetype || "").trim();
  const rawSummary = String(botProfile.styleSummary || botProfile.style_summary || "").trim();
  const matched = BOT_ARCHETYPE_MAP[normalizeKey(rawArchetype)];
  const label = matched
    ? matched.label
    : hasKorean(rawArchetype)
      ? rawArchetype
      : "AI 전략";
  const summary = matched
    ? matched.summary
    : hasKorean(rawSummary)
      ? rawSummary
      : "";
  const line = summary ? `${label} · ${summary}` : label;
  return { label, summary, line };
};

export default localizeBotProfile;
