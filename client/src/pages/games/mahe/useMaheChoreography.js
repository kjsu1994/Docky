import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { computeMaheHopSequence, getMaheTrackPoint } from "./maheTrackGeometry.js";

const getField = (obj, snake, camel, fallback = undefined) => obj?.[camel] ?? obj?.[snake] ?? fallback;

const clonePositionsFromTurtles = (turtles = []) => {
  const map = new Map();
  turtles.forEach((turtle) => {
    const seatNo = Number(getField(turtle, "seat_no", "seatNo", 0));
    if (seatNo) {
      map.set(seatNo, Number(getField(turtle, "position", "position", 0)) || 0);
    }
  });
  return map;
};

const cloneStacksMap = (stacks = []) => {
  const map = new Map();
  stacks.forEach((stack) => {
    const pos = Number(getField(stack, "position", "position", 0)) || 0;
    const seatNos = (getField(stack, "seat_nos", "seatNos", []) || []).map(Number).filter(Boolean);
    if (pos > 0 && seatNos.length) {
      map.set(pos, [...seatNos]);
    }
  });
  return map;
};

const moveSeatsInStacks = (stacksMap, seatNos, toPos) => {
  const next = new Map();
  const movingSet = new Set(seatNos.map(Number));
  stacksMap.forEach((list, pos) => {
    const remaining = list.filter((s) => !movingSet.has(s));
    if (remaining.length) {
      next.set(pos, remaining);
    }
  });
  if (toPos > 0) {
    const existing = next.get(toPos) || [];
    next.set(toPos, [...existing, ...seatNos.map(Number)]);
  }
  return next;
};

/**
 * 마헤(Mahe) 시네마틱 액션 디렉터 훅.
 * - 서버 moveHistory 차분을 받아 주사위 → 칸별 포물선 홉 → 업고 가기 착지 → 결승 아치 알 비행 / 버스트 파도를 순차 연출한다.
 * - 1x / 2x 속도 토글, 탭 즉시 스킵, reducedMotion(0ms 즉시 동기화)을 지원한다.
 */
export const useMaheChoreography = ({
  turtles = [],
  stacks = [],
  moveHistory = [],
  trackSize = 21,
  phase = "ROLLING",
  activeSeatNo = 0,
  decisionSeatNo = 0,
  dice = [],
  diceSum = 0,
  playerName = (s) => `${s}번`,
  reducedMotion = false,
  playFoley = () => {},
  haptic = () => {},
  confetti = () => {},
  oceanFxRef = null,
}) => {
  const [speedMultiplier, setSpeedMultiplier] = useState(1); // 1 = 시네마틱, 2 = 빠르게
  const [visualState, setVisualState] = useState(() => ({
    positions: clonePositionsFromTurtles(turtles),
    stacks: cloneStacksMap(stacks),
    isPlaying: false,
    hoppingSeats: [],
    hopTick: 0,
    landingSquashPos: null,
    stackPopup: null, // { pos, text, key }
    bustEffect: null, // { seats, fromPos, diceSum, key }
    eggFlight: null, // { eggValue, scorerSeatNo, scorerName, key }
    finishArchGlow: false,
    cutInEvent: null, // { title, subtitle, tone, seatNo, key }
    dizzySeats: [],
    celebratingSeats: [],
  }));

  const initializedRef = useRef(false);
  const lastTurnRef = useRef(0);
  const prevPositionsRef = useRef(clonePositionsFromTurtles(turtles));
  const prevStacksRef = useRef(cloneStacksMap(stacks));
  const prevPhaseRef = useRef(phase);
  const prevDecisionSeatRef = useRef(decisionSeatNo);
  const timersRef = useRef([]);
  const runIdRef = useRef(0);

  const serverPositions = useMemo(() => clonePositionsFromTurtles(turtles), [turtles]);
  const serverStacks = useMemo(() => cloneStacksMap(stacks), [stacks]);

  const clearTimers = useCallback(() => {
    timersRef.current.forEach((id) => window.clearTimeout(id));
    timersRef.current = [];
  }, []);

  const schedule = useCallback((fn, delayMs) => {
    const id = window.setTimeout(fn, delayMs);
    timersRef.current.push(id);
    return id;
  }, []);

  const snapToServer = useCallback((extra = {}) => {
    clearTimers();
    runIdRef.current += 1;
    setVisualState((prev) => ({
      ...prev,
      positions: new Map(serverPositions),
      stacks: new Map(serverStacks),
      isPlaying: false,
      hoppingSeats: [],
      landingSquashPos: null,
      stackPopup: null,
      bustEffect: null,
      eggFlight: null,
      finishArchGlow: false,
      cutInEvent: null,
      dizzySeats: [],
      ...extra,
    }));
  }, [clearTimers, serverPositions, serverStacks]);

  const toggleSpeed = useCallback(() => {
    setSpeedMultiplier((prev) => (prev === 1 ? 2 : 1));
  }, []);

  useEffect(() => () => clearTimers(), [clearTimers]);

  // 업고 가기 지배권(CHOOSE_DICE_COUNT) 진입 컷인 감지
  useEffect(() => {
    const enteredChoose =
      phase === "CHOOSE_DICE_COUNT"
      && (prevPhaseRef.current !== "CHOOSE_DICE_COUNT" || prevDecisionSeatRef.current !== decisionSeatNo);
    prevPhaseRef.current = phase;
    prevDecisionSeatRef.current = decisionSeatNo;

    if (!initializedRef.current || reducedMotion || !enteredChoose || !decisionSeatNo) {
      return;
    }
    playFoley("turn");
    haptic("turn");
    const cutInKey = `choose-${decisionSeatNo}-${activeSeatNo}-${Date.now()}`;
    setVisualState((prev) => ({
      ...prev,
      cutInEvent: {
        title: `${playerName(decisionSeatNo)}의 지배권 발동!`,
        subtitle: `${playerName(activeSeatNo)}님의 주사위 개수를 지정합니다`,
        tone: "takeover",
        seatNo: decisionSeatNo,
        key: cutInKey,
      },
    }));
    schedule(() => {
      setVisualState((prev) => (prev.cutInEvent?.key === cutInKey ? { ...prev, cutInEvent: null } : prev));
    }, Math.round(1150 / speedMultiplier));
  }, [activeSeatNo, decisionSeatNo, haptic, phase, playerName, playFoley, reducedMotion, schedule, speedMultiplier]);

  // 메인 moveHistory 델타 기반 시네마틱 디렉팅
  useEffect(() => {
    const latestTurn = moveHistory.length
      ? Number(getField(moveHistory[moveHistory.length - 1], "turn_number", "turnNumber", moveHistory.length))
      : 0;

    if (!initializedRef.current) {
      initializedRef.current = true;
      lastTurnRef.current = latestTurn;
      prevPositionsRef.current = new Map(serverPositions);
      prevStacksRef.current = new Map(serverStacks);
      setVisualState((prev) => ({
        ...prev,
        positions: new Map(serverPositions),
        stacks: new Map(serverStacks),
      }));
      return;
    }

    // 새 게임/리셋 또는 저모션 모드
    if (latestTurn <= lastTurnRef.current || reducedMotion) {
      lastTurnRef.current = latestTurn;
      prevPositionsRef.current = new Map(serverPositions);
      prevStacksRef.current = new Map(serverStacks);
      snapToServer();
      return;
    }

    const newRecords = moveHistory.filter((record, idx) => {
      const tn = Number(getField(record, "turn_number", "turnNumber", idx + 1));
      return tn > lastTurnRef.current;
    });
    lastTurnRef.current = latestTurn;

    if (!newRecords.length) {
      prevPositionsRef.current = new Map(serverPositions);
      prevStacksRef.current = new Map(serverStacks);
      snapToServer();
      return;
    }

    clearTimers();
    const myRunId = runIdRef.current + 1;
    runIdRef.current = myRunId;

    // 너무 많은 AI 봇 턴이 한꺼번에 들어온 경우 최근 5개 핵심 이벤트만 압축 재생
    const meaningfulRecords = newRecords.slice(-6);
    const workingPositions = new Map(prevPositionsRef.current);
    let workingStacks = new Map();
    prevStacksRef.current.forEach((list, pos) => workingStacks.set(pos, [...list]));

    // 다중 봇 턴일수록 템포를 약간 빠르게 자동 압축
    const crowdFactor = meaningfulRecords.length >= 4 ? 0.72 : 1;
    const ms = (base) => Math.max(36, Math.round((base * crowdFactor) / speedMultiplier));

    let cursorMs = 0;
    const isAlive = () => runIdRef.current === myRunId;

    setVisualState((prev) => ({ ...prev, isPlaying: true }));

    for (const record of meaningfulRecords) {
      const actionType = String(getField(record, "action_type", "actionType", "")).toUpperCase();
      const seatNo = Number(getField(record, "active_seat_no", "activeSeatNo", 0));
      const actorSeatNo = Number(getField(record, "actor_seat_no", "actorSeatNo", seatNo));
      const steps = Number(getField(record, "steps", "steps", 0)) || 0;
      const value = Number(getField(record, "value", "value", 0)) || 0;
      const recFrom = getField(record, "from_position", "fromPosition", null);
      const recTo = getField(record, "to_position", "toPosition", null);
      const recMoving = (getField(record, "moving_seat_nos", "movingSeatNos", []) || []).map(Number).filter(Boolean);

      if (actionType === "ROLL_DIE") {
        const at = cursorMs;
        schedule(() => {
          if (!isAlive()) return;
          playFoley("dice");
          haptic("dice");
          oceanFxRef?.current?.emitSandPuff?.(50, 44);
        }, at);
        cursorMs += ms(200);
        continue;
      }

      if (actionType === "CHOOSE_DICE_COUNT") {
        const at = cursorMs;
        const count = Number(getField(record, "dice_count", "diceCount", 1)) || 1;
        schedule(() => {
          if (!isAlive()) return;
          playFoley("dice");
          haptic("dice");
          oceanFxRef?.current?.emitSandPuff?.(50, 44);
          const key = `chosen-${actorSeatNo}-${at}`;
          setVisualState((prev) => ({
            ...prev,
            cutInEvent: {
              title: `${playerName(actorSeatNo)} · 주사위 ${count}개 지정!`,
              subtitle: `${playerName(seatNo)} 거북이 강제 굴림`,
              tone: "takeover",
              seatNo: actorSeatNo,
              key,
            },
          }));
        }, at);
        cursorMs += ms(420);
        continue;
      }

      if (actionType === "MOVE" && steps > 0 && seatNo > 0) {
        const startPos = recFrom != null ? Number(recFrom) : (workingPositions.get(seatNo) ?? 0);
        const movingSeats = recMoving.length
          ? recMoving
          : (() => {
              const stackAtStart = workingStacks.get(startPos) || [seatNo];
              const idx = stackAtStart.indexOf(seatNo);
              return idx >= 0 ? stackAtStart.slice(idx) : [seatNo];
            })();

        const { hops, crossedFinishAt, destination } = computeMaheHopSequence(startPos, steps, trackSize);
        const finalPos = recTo != null ? Number(recTo) : destination;
        const stepDuration = Math.max(46, Math.min(115, Math.round(920 / Math.max(4, hops.length)))) * (crowdFactor / speedMultiplier);
        const hadOtherAtDest = finalPos > 0
          && (workingStacks.get(finalPos) || []).some((s) => !movingSeats.includes(s));

        hops.forEach((hopPos, hopIdx) => {
          const hopAt = cursorMs + Math.round(hopIdx * stepDuration);
          const isFinalHop = hopIdx === hops.length - 1;
          const nextPosMap = new Map(workingPositions);
          movingSeats.forEach((s) => nextPosMap.set(s, hopPos));
          const nextStacksMap = moveSeatsInStacks(workingStacks, movingSeats, hopPos);

          // 다음 스텝을 위해 working snapshot 갱신
          movingSeats.forEach((s) => workingPositions.set(s, hopPos));
          workingStacks = nextStacksMap;

          schedule(() => {
            if (!isAlive()) return;
            const pt = getMaheTrackPoint(hopPos, trackSize);
            playFoley("hop", { stepIndex: hopIdx });
            if (isFinalHop) {
              haptic("tap");
            }
            oceanFxRef?.current?.emitSplash?.(pt.xPct, pt.yPct, hopIdx === crossedFinishAt ? "gold" : "aqua");

            setVisualState((prev) => ({
              ...prev,
              positions: nextPosMap,
              stacks: nextStacksMap,
              hoppingSeats: movingSeats,
              hopTick: prev.hopTick + 1,
              finishArchGlow: prev.finishArchGlow || hopIdx === crossedFinishAt,
              landingSquashPos: isFinalHop && hadOtherAtDest ? finalPos : null,
              stackPopup: isFinalHop && hadOtherAtDest
                ? { pos: finalPos, text: `${movingSeats.length + 1}단 업고 가기!`, key: `stack-${finalPos}-${hopAt}` }
                : prev.stackPopup,
            }));

            if (hopIdx === crossedFinishAt) {
              oceanFxRef?.current?.emitEggBeam?.(50, 43.5);
            }
            if (isFinalHop && hadOtherAtDest) {
              playFoley("stack");
              haptic("chip");
            }
          }, hopAt);
        });

        cursorMs += Math.round(hops.length * stepDuration) + ms(220);
        continue;
      }

      if (actionType === "SCORE" && value > 0) {
        const at = cursorMs;
        const scorer = actorSeatNo || seatNo;
        schedule(() => {
          if (!isAlive()) return;
          playFoley("egg");
          haptic("win");
          oceanFxRef?.current?.emitEggBeam?.(50, 43.5);
          const key = `egg-${scorer}-${value}-${at}`;
          setVisualState((prev) => ({
            ...prev,
            eggFlight: {
              eggValue: value,
              scorerSeatNo: scorer,
              scorerName: playerName(scorer),
              key,
            },
            celebratingSeats: [scorer],
            finishArchGlow: true,
          }));
        }, at);
        cursorMs += ms(720);
        continue;
      }

      if (actionType === "BUST") {
        const startPos = recFrom != null ? Number(recFrom) : (workingPositions.get(seatNo) ?? 0);
        const movingSeats = recMoving.length
          ? recMoving
          : (() => {
              const stackAtStart = workingStacks.get(startPos) || [seatNo];
              const idx = stackAtStart.indexOf(seatNo);
              return idx >= 0 ? stackAtStart.slice(idx) : [seatNo];
            })();
        const bustDiceSum = (getField(record, "dice", "dice", []) || []).reduce((acc, v) => acc + Number(v || 0), 0);

        const hitStopAt = cursorMs;
        const splashAt = cursorMs + ms(160);
        const nextPosMap = new Map(workingPositions);
        movingSeats.forEach((s) => nextPosMap.set(s, 0));
        const nextStacksMap = moveSeatsInStacks(workingStacks, movingSeats, 0);
        movingSeats.forEach((s) => workingPositions.set(s, 0));
        workingStacks = nextStacksMap;

        schedule(() => {
          if (!isAlive()) return;
          playFoley("splash");
          haptic("bust");
          const pt = getMaheTrackPoint(startPos, trackSize);
          oceanFxRef?.current?.emitBustWave?.(pt.xPct, pt.yPct);
          setVisualState((prev) => ({
            ...prev,
            bustEffect: {
              seats: movingSeats,
              fromPos: startPos,
              diceSum: bustDiceSum || diceSum || 8,
              key: `bust-${seatNo}-${hitStopAt}`,
            },
            dizzySeats: movingSeats,
          }));
        }, hitStopAt);

        schedule(() => {
          if (!isAlive()) return;
          oceanFxRef?.current?.emitSplash?.(50, 68.5, "crimson");
          setVisualState((prev) => ({
            ...prev,
            positions: nextPosMap,
            stacks: nextStacksMap,
            hoppingSeats: [],
          }));
        }, splashAt);

        cursorMs += ms(820);
      }
    }

    // 최종 서버 상태와 100% 동기화
    schedule(() => {
      if (!isAlive()) return;
      prevPositionsRef.current = new Map(serverPositions);
      prevStacksRef.current = new Map(serverStacks);
      setVisualState((prev) => ({
        ...prev,
        positions: new Map(serverPositions),
        stacks: new Map(serverStacks),
        isPlaying: false,
        hoppingSeats: [],
        landingSquashPos: null,
        stackPopup: null,
        bustEffect: null,
        eggFlight: null,
        finishArchGlow: false,
        cutInEvent: null,
        dizzySeats: [],
        celebratingSeats: [],
      }));
    }, cursorMs + ms(180));

    // 즉시 이전 참조를 서버 상태로 갱신해 다음 델타 계산 기준 유지
    prevPositionsRef.current = new Map(serverPositions);
    prevStacksRef.current = new Map(serverStacks);
  }, [
    clearTimers,
    confetti,
    diceSum,
    haptic,
    moveHistory,
    oceanFxRef,
    playerName,
    playFoley,
    reducedMotion,
    schedule,
    serverPositions,
    serverStacks,
    snapToServer,
    speedMultiplier,
    trackSize,
  ]);

  // 주사위 합계 기반 실시간 긴장감 레벨 (0: 평온, 1: 경계, 2: 고긴장, 3: 버스트)
  const tensionLevel = diceSum > 7
    ? 3
    : dice.length > 0 && diceSum >= 6
      ? 2
      : dice.length > 0 && diceSum >= 4
        ? 1
        : 0;

  return {
    visualPositions: visualState.positions,
    visualStacks: visualState.stacks,
    isPlayingChoreography: visualState.isPlaying,
    hoppingSeats: visualState.hoppingSeats,
    hopTick: visualState.hopTick,
    landingSquashPos: visualState.landingSquashPos,
    stackPopup: visualState.stackPopup,
    bustEffect: visualState.bustEffect,
    eggFlight: visualState.eggFlight,
    finishArchGlow: visualState.finishArchGlow,
    cutInEvent: visualState.cutInEvent,
    dizzySeats: visualState.dizzySeats,
    celebratingSeats: visualState.celebratingSeats,
    tensionLevel,
    speedMultiplier,
    toggleSpeed,
    skipChoreography: snapToServer,
  };
};
