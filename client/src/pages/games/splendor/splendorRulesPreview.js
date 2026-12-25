import { ALL_GEMS, STANDARD_GEMS } from "./splendorPalette";

/**
 * 스플렌더 카드 지불 미리보기, 구매 가능 등급, 귀족 방문 예고, 보석 드래프트 검증 유틸.
 */

export const totalTokensOf = (tokens = {}) => ALL_GEMS.reduce((acc, g) => acc + Number(tokens?.[g] || 0), 0);

export function evaluateCardPurchase(player, card, nobles = []) {
  if (!player || !card) {
    return {
      canBuy: false,
      tier: "locked",
      goldNeeded: 0,
      missingTotal: 99,
      rows: [],
      triggersNobles: [],
    };
  }

  const bonuses = player.bonuses || {};
  const tokens = player.tokens || {};
  const goldHave = Number(tokens.GOLD || 0);

  let goldNeeded = 0;
  let totalPaidTokens = 0;
  const rows = [];

  for (const gem of STANDARD_GEMS) {
    const rawCost = Number(card.cost?.[gem] || 0);
    if (rawCost <= 0) continue;
    const bonus = Number(bonuses[gem] || 0);
    const discount = Math.min(rawCost, bonus);
    const effective = Math.max(0, rawCost - bonus);
    const have = Number(tokens[gem] || 0);
    const gemPay = Math.min(have, effective);
    const shortfall = Math.max(0, effective - gemPay);
    goldNeeded += shortfall;
    totalPaidTokens += gemPay;
    rows.push({
      gem,
      rawCost,
      discount,
      effective,
      gemPay,
      shortfall,
    });
  }

  const canBuy = goldNeeded <= goldHave;
  const missingTotal = Math.max(0, goldNeeded - goldHave);
  let tier = "locked";
  if (canBuy) {
    if (totalPaidTokens === 0 && goldNeeded === 0) tier = "free";
    else if (goldNeeded === 0) tier = "affordable";
    else tier = "gold";
  }

  const triggersNobles = [];
  if (canBuy && Array.isArray(nobles) && nobles.length > 0) {
    const nextBonuses = {
      ...bonuses,
      [card.bonus]: Number(bonuses[card.bonus] || 0) + 1,
    };
    for (const noble of nobles) {
      const reqs = noble?.requirement || {};
      const ok = Object.entries(reqs).every(([g, need]) => Number(nextBonuses[g] || 0) >= Number(need || 0));
      if (ok) triggersNobles.push(noble);
    }
  }

  return {
    canBuy,
    tier,
    goldNeeded: canBuy ? goldNeeded : goldHave,
    totalPaidTokens,
    missingTotal,
    rows,
    triggersNobles,
  };
}

export function validateGemDraft(draft = {}, bank = {}) {
  const entries = Object.entries(draft).filter(([, qty]) => Number(qty) > 0);
  const total = entries.reduce((sum, [, qty]) => sum + Number(qty), 0);
  const availableColors = STANDARD_GEMS.filter((g) => Number(bank?.[g] || 0) > 0).length;

  if (total === 0) {
    return {
      valid: false,
      total: 0,
      mode: "empty",
      hint: "은행에서 서로 다른 보석 3개 또는 같은 색 2개(재고 4개 이상)를 선택하세요.",
    };
  }

  if (entries.length === 1) {
    const [gem, qty] = entries[0];
    const supply = Number(bank?.[gem] || 0);
    if (qty === 2) {
      return {
        valid: supply >= 4,
        total,
        mode: "double",
        hint: supply >= 4
          ? "같은 색 보석 2개 가져오기 준비 완료"
          : "같은 색 2개는 은행 재고가 4개 이상일 때만 가능합니다.",
      };
    }
    if (qty === 1) {
      const canDouble = supply >= 4;
      return {
        valid: availableColors <= 1 || true,
        recommendedComplete: availableColors <= 1,
        total,
        mode: "partial",
        hint: canDouble
          ? "다른 색을 추가하거나 한 번 더 눌러 같은 색 2개를 가져올 수 있습니다."
          : "다른 색 보석을 최대 2개 더 선택할 수 있습니다.",
      };
    }
  }

  if (entries.length <= 3 && entries.every(([gem, qty]) => qty === 1 && Number(bank?.[gem] || 0) >= 1)) {
    const target = Math.min(3, availableColors);
    return {
      valid: true,
      recommendedComplete: entries.length >= target,
      total,
      mode: entries.length === 3 ? "triple" : "partial",
      hint: entries.length >= target
        ? `서로 다른 보석 ${entries.length}개 가져오기 준비 완료`
        : `서로 다른 보석 ${target - entries.length}개 더 선택 가능 (지금 바로 가져오기도 가능)`,
    };
  }

  return {
    valid: false,
    total,
    mode: "invalid",
    hint: "보석 선택 규칙에 맞지 않습니다.",
  };
}

export function canAddGemToDraft(draft = {}, gem, bank = {}) {
  if (!STANDARD_GEMS.includes(gem)) return false;
  const supply = Number(bank?.[gem] || 0);
  if (supply <= 0) return false;

  const entries = Object.entries(draft).filter(([, qty]) => Number(qty) > 0);
  const currentQty = Number(draft?.[gem] || 0);
  const hasDouble = entries.some(([, qty]) => qty >= 2);
  if (hasDouble) return false;

  if (currentQty === 1) {
    // 같은 색 2개는 다른 색이 선택되지 않았고 은행 재고가 4개 이상일 때만
    return entries.length === 1 && supply >= 4;
  }
  if (currentQty === 0) {
    return entries.length < 3;
  }
  return false;
}
