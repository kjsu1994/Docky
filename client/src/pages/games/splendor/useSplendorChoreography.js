import { useEffect, useRef, useState } from "react";
import { playFoleySound, triggerGameHaptic } from "../../../hooks/useGameSound";
import { GEM_META } from "./splendorPalette";

/**
 * 스플렌더 서버 이벤트(lastEvent.seq)를 감지해
 * 보석 포물선 비행 FX, 카드 리필 플립 감지, WebAudio Foley, 배너 알림을 조율한다.
 */
export function useSplendorChoreography({ state, mySeatNo, fxRef }) {
  const [speed, setSpeed] = useState(1);
  const [banner, setBanner] = useState(null);
  const [newlyRevealedIds, setNewlyRevealedIds] = useState(() => new Set());

  const prevSeqRef = useRef(0);
  const prevMarketIdsRef = useRef(new Set());

  // 마켓 신규 공개 카드 감지 (3D 플립 애니메이션 트리거)
  useEffect(() => {
    const market = state?.market || {};
    const currentIds = new Set();
    [1, 2, 3].forEach((tier) => {
      const row = market[String(tier)] || [];
      row.forEach((c) => {
        if (c?.id) currentIds.add(c.id);
      });
    });

    if (prevMarketIdsRef.current.size > 0) {
      const fresh = new Set();
      currentIds.forEach((id) => {
        if (!prevMarketIdsRef.current.has(id)) fresh.add(id);
      });
      if (fresh.size > 0) {
        setNewlyRevealedIds(fresh);
        const timer = window.setTimeout(() => setNewlyRevealedIds(new Set()), 650);
        prevMarketIdsRef.current = currentIds;
        return () => window.clearTimeout(timer);
      }
    }
    prevMarketIdsRef.current = currentIds;
    return undefined;
  }, [state?.market]);

  // 이벤트 시퀀스별 FX + 사운드 + 배너
  useEffect(() => {
    const ev = state?.last_event || state?.lastEvent;
    const seq = Number(ev?.seq || state?.event_seq || state?.eventSeq || 0);
    if (!ev || seq <= prevSeqRef.current) return;
    prevSeqRef.current = seq;

    const seatAnchor = Number(ev.seat_no ?? ev.seatNo) === Number(mySeatNo)
      ? "my-vault"
      : `seat-${ev.seat_no ?? ev.seatNo}`;

    const type = ev.type;

    if (type === "TAKE_GEMS") {
      const delta = ev.tokens_delta || ev.tokensDelta || {};
      const entries = Object.entries(delta).filter(([, q]) => Number(q) > 0);
      entries.forEach(([gem, qty], idx) => {
        const meta = GEM_META[gem] || GEM_META.DIAMOND;
        fxRef?.current?.flyGem({
          fromAnchor: `bank-${gem}`,
          toAnchor: seatAnchor,
          fxKey: meta.fxKey,
          count: Number(qty),
          delayStep: 0.07,
          speed,
        });
        window.setTimeout(() => {
          playFoleySound("gemClink", { pitchIndex: idx });
        }, Math.round((idx * 85) / speed));
      });
      if (Number(ev.seat_no ?? ev.seatNo) === Number(mySeatNo)) {
        triggerGameHaptic("chip");
      }
      return;
    }

    if (type === "RETURN_TOKENS") {
      const returned = ev.payment_used || ev.paymentUsed || {};
      Object.entries(returned).forEach(([gem, qty]) => {
        if (Number(qty) <= 0) return;
        const meta = GEM_META[gem] || GEM_META.DIAMOND;
        fxRef?.current?.flyGem({
          fromAnchor: seatAnchor,
          toAnchor: `bank-${gem}`,
          fxKey: meta.fxKey,
          count: Number(qty),
          speed,
        });
      });
      playFoleySound("gemReturn");
      return;
    }

    if (type === "BUY_CARD") {
      const paid = ev.payment_used || ev.paymentUsed || {};
      Object.entries(paid).forEach(([gem, qty]) => {
        if (Number(qty) <= 0) return;
        const meta = GEM_META[gem] || GEM_META.DIAMOND;
        fxRef?.current?.flyGem({
          fromAnchor: seatAnchor,
          toAnchor: `bank-${gem}`,
          fxKey: meta.fxKey,
          count: Math.min(3, Number(qty)),
          speed,
        });
      });
      fxRef?.current?.burstAnchor({
        anchor: seatAnchor,
        fxKey: "emerald",
        count: 26,
        ring: true,
        floatText: "카드 획득!",
      });
      playFoleySound("splendorBuy");
      if (Number(ev.seat_no ?? ev.seatNo) === Number(mySeatNo)) {
        triggerGameHaptic("card");
      }
      return;
    }

    if (type === "RESERVE_CARD") {
      const delta = ev.tokens_delta || ev.tokensDelta || {};
      if (Number(delta.GOLD || 0) > 0) {
        fxRef?.current?.flyGem({
          fromAnchor: "bank-GOLD",
          toAnchor: seatAnchor,
          fxKey: "gold",
          count: 1,
          speed,
        });
      }
      fxRef?.current?.burstAnchor({
        anchor: seatAnchor,
        fxKey: "gold",
        count: 18,
        ring: true,
        floatText: "황금 +1",
      });
      playFoleySound("splendorReserve");
      if (Number(ev.seat_no ?? ev.seatNo) === Number(mySeatNo)) {
        triggerGameHaptic("card");
      }
      return;
    }

    if (type === "NOBLE_VISIT") {
      fxRef?.current?.burstAnchor({
        anchor: seatAnchor,
        fxKey: "gold",
        count: 42,
        ring: true,
        floatText: "귀족 +3점!",
      });
      playFoleySound("nobleVisit");
      triggerGameHaptic("win");
      setBanner({
        key: `noble-${seq}`,
        tone: "gold",
        title: "귀족 방문!",
        subtitle: ev.message || "귀족이 아틀리에를 방문해 승점 +3점을 수여했습니다.",
      });
      return;
    }

    if (type === "FINAL_ROUND") {
      fxRef?.current?.burstAnchor({ anchor: "hud-score", fxKey: "rose", count: 24, ring: true });
      playFoleySound("turn");
      setBanner({
        key: `final-${seq}`,
        tone: "rose",
        title: "마지막 라운드!",
        subtitle: ev.message || "목표 승점이 달성되었습니다. 남은 플레이어의 마지막 차례가 진행됩니다.",
      });
      return;
    }

    if (type === "GAME_FINISHED") {
      fxRef?.current?.burstAnchor({ anchor: "hud-score", fxKey: "celebration", count: 36, ring: true });
      playFoleySound("win");
      triggerGameHaptic("win");
      setBanner({
        key: `finish-${seq}`,
        tone: "gold",
        title: "스플렌더 게임 종료!",
        subtitle: ev.message || "최종 승점과 구매 카드 수로 우승자가 결정되었습니다.",
      });
    }
  }, [state?.event_seq, state?.eventSeq, state?.last_event, state?.lastEvent, mySeatNo, fxRef, speed]);

  // 배너 자동 닫기
  useEffect(() => {
    if (!banner) return undefined;
    const t = window.setTimeout(() => setBanner(null), 2600 / speed);
    return () => window.clearTimeout(t);
  }, [banner, speed]);

  return {
    speed,
    toggleSpeed: () => setSpeed((prev) => (prev === 1 ? 2 : 1)),
    banner,
    clearBanner: () => setBanner(null),
    newlyRevealedIds,
  };
}
