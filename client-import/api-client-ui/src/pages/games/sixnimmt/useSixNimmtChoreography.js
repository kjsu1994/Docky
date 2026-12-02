import { useEffect, useRef, useState } from "react";
import { playFoleySound } from "../../../hooks/useGameSound.js";

const getField = (obj, snake, camel, fallback) =>
  obj?.[camel] ?? obj?.[snake] ?? fallback;

const cloneRows = (rows = []) =>
  (Array.isArray(rows) ? rows : []).map((row) => ({
    ...row,
    cards: (Array.isArray(row?.cards) ? row.cards : []).map((c) => ({ ...c })),
  }));

const eventRowIndex = (event) => {
  const arr = getField(event, "row_indexes", "rowIndexes", []);
  if (Array.isArray(arr) && arr.length > 0) {
    const idx = Number(arr[0]);
    if (Number.isInteger(idx) && idx >= 0) return idx;
  }
  const single = Number(getField(event, "row_index", "rowIndex", -1));
  return Number.isInteger(single) && single >= 0 ? single : -1;
};

export const useSixNimmtChoreography = ({
  gameState,
  rows,
  events,
  fxRef,
  playerNameBySeat,
  reducedMotion = false,
}) => {
  const [speed, setSpeed] = useState(1);
  const [displayRows, setDisplayRows] = useState(() => cloneRows(rows));
  const [bustRowIndex, setBustRowIndex] = useState(-1);
  const [activePlacedCardValue, setActivePlacedCardValue] = useState(null);
  const [callout, setCallout] = useState(null);
  const [roundRecap, setRoundRecap] = useState(null);

  const lastEventNoRef = useRef(0);
  const lastRoundRecapRef = useRef(0);
  const timersRef = useRef([]);

  const clearTimers = () => {
    timersRef.current.forEach((t) => window.clearTimeout(t));
    timersRef.current = [];
  };

  const skipReplay = () => {
    clearTimers();
    setDisplayRows(cloneRows(rows));
    setBustRowIndex(-1);
    setActivePlacedCardValue(null);
  };

  const rowsSig = rows
    .map((r) => (r?.cards || []).map((c) => c?.id || c?.value).join(","))
    .join("|");
  const eventsSig = events
    .map((e) => `${getField(e, "event_no", "eventNo", 0)}:${getField(e, "event_type", "eventType", "")}`)
    .join("|");
  const roundSummary = getField(gameState, "last_round_summary", "lastRoundSummary", null);
  const roundSummaryNo = Number(getField(roundSummary, "round_no", "roundNo", 0));

  useEffect(() => {
    if (roundSummaryNo > 0 && roundSummaryNo !== lastRoundRecapRef.current) {
      lastRoundRecapRef.current = roundSummaryNo;
      playFoleySound("snRoundBell");
      setRoundRecap(roundSummary);
      const t = window.setTimeout(() => setRoundRecap(null), 4200);
      return () => window.clearTimeout(t);
    }
    return undefined;
  }, [roundSummaryNo, roundSummary]);

  useEffect(() => {
    clearTimers();
    const latestEventNo = events.reduce(
      (max, e) => Math.max(max, Number(getField(e, "event_no", "eventNo", 0))),
      0
    );
    const prevNo = lastEventNoRef.current;
    const newEvents = events.filter((e) => Number(getField(e, "event_no", "eventNo", 0)) > prevNo);
    const placementTypes = new Set(["PLACE_CARD", "TAKE_ROW", "ROW_TAKEN"]);
    const placementEvents = newEvents.filter((e) =>
      placementTypes.has(String(getField(e, "event_type", "eventType", "")).toUpperCase())
    );
    const hasReveal = newEvents.some(
      (e) => String(getField(e, "event_type", "eventType", "")).toUpperCase() === "REVEAL"
    );
    const roundReset = newEvents.some(
      (e) => String(getField(e, "event_type", "eventType", "")).toUpperCase() === "ROUND_STARTED"
    );

    lastEventNoRef.current = latestEventNo;

    if (hasReveal) {
      playFoleySound("snRevealFlip");
    }

    const canAnimate =
      !reducedMotion &&
      prevNo > 0 &&
      placementEvents.length > 0 &&
      !roundReset &&
      displayRows.length === rows.length;

    if (!canAnimate) {
      setDisplayRows(cloneRows(rows));
      // Still trigger bust shake if a single bust just arrived via step snapshot
      const lastBust = [...placementEvents]
        .reverse()
        .find((e) => {
          const t = String(getField(e, "event_type", "eventType", "")).toUpperCase();
          return t === "TAKE_ROW" || t === "ROW_TAKEN";
        });
      if (lastBust) {
        const idx = eventRowIndex(lastBust);
        const bulls = Number(getField(lastBust, "value", "value", 0));
        if (idx >= 0) {
          setBustRowIndex(idx);
          playFoleySound("snBullBust");
          fxRef?.current?.emitBust?.(idx, bulls);
          timersRef.current.push(window.setTimeout(() => setBustRowIndex(-1), 620));
        }
      }
      return clearTimers;
    }

    const stepMs = speed === 2 ? 150 : 280;
    let workingRows = cloneRows(displayRows);

    placementEvents.forEach((event, idx) => {
      const runStep = () => {
        const type = String(getField(event, "event_type", "eventType", "")).toUpperCase();
        const rIdx = eventRowIndex(event);
        const cardVal = Number(getField(event, "card_value", "cardValue", 0));
        const cardBulls = Number(getField(event, "card_bulls", "cardBulls", 1));
        const seatNo = Number(getField(event, "seat_no", "seatNo", 0));
        const penalty = Number(getField(event, "value", "value", 0));

        if (rIdx >= 0 && workingRows[rIdx] && cardVal > 0) {
          const cardObj = { id: `C${cardVal}`, value: cardVal, bulls: cardBulls, seatNo };
          if (type === "TAKE_ROW" || type === "ROW_TAKEN") {
            workingRows = cloneRows(workingRows);
            workingRows[rIdx] = { ...workingRows[rIdx], cards: [cardObj] };
            setDisplayRows(workingRows);
            setActivePlacedCardValue(cardVal);
            setBustRowIndex(rIdx);
            playFoleySound("snBullBust");
            fxRef?.current?.emitBust?.(rIdx, penalty);
            setCallout({
              tone: "danger",
              title: `${playerNameBySeat(seatNo)} · ${rIdx + 1}행 회수 (+${penalty}벌점!)`,
              detail: `${cardVal}번 카드로 새 행 시작`,
            });
            timersRef.current.push(window.setTimeout(() => setBustRowIndex(-1), 580));
          } else {
            workingRows = cloneRows(workingRows);
            const cur = workingRows[rIdx].cards || [];
            if (!cur.some((c) => Number(c.value) === cardVal)) {
              workingRows[rIdx] = { ...workingRows[rIdx], cards: [...cur, cardObj] };
            }
            setDisplayRows(workingRows);
            setActivePlacedCardValue(cardVal);
            playFoleySound("snCardPlace");
            fxRef?.current?.emitPlace?.(rIdx, cardBulls);
            setCallout({
              tone: "place",
              title: `${playerNameBySeat(seatNo)} · ${cardVal}번 → ${rIdx + 1}행`,
              detail: `${workingRows[rIdx].cards.length}/5장`,
            });
          }
        }
      };

      if (idx === 0) {
        runStep();
      } else {
        timersRef.current.push(window.setTimeout(runStep, idx * stepMs));
      }
    });

    timersRef.current.push(
      window.setTimeout(() => {
        setDisplayRows(cloneRows(rows));
        setActivePlacedCardValue(null);
      }, placementEvents.length * stepMs + 140)
    );
    timersRef.current.push(
      window.setTimeout(() => setCallout(null), placementEvents.length * stepMs + 1600)
    );

    return clearTimers;
  }, [eventsSig, rowsSig]);

  return {
    speed,
    toggleSpeed: () => setSpeed((s) => (s === 1 ? 2 : 1)),
    skipReplay,
    displayRows: displayRows.length === rows.length ? displayRows : rows,
    bustRowIndex,
    activePlacedCardValue,
    callout,
    roundRecap,
  };
};

export default useSixNimmtChoreography;
