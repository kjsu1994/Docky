import { useEffect, useRef } from "react";
import { useSearchParams } from "react-router-dom";

/**
 * URL 쿼리(?code=XXXXXX)로 전달된 게임 초대 코드를 감지해 자동으로 참가 핸들러를 호출합니다.
 */
export const useGameInviteCodeParam = ({
  enabled = true,
  hasActiveRoom = false,
  onJoinCode,
}) => {
  const [searchParams, setSearchParams] = useSearchParams();
  const handledCodeRef = useRef("");
  const onJoinCodeRef = useRef(onJoinCode);

  useEffect(() => {
    onJoinCodeRef.current = onJoinCode;
  }, [onJoinCode]);

  const rawCode = String(searchParams.get("code") || "").trim().toUpperCase();

  useEffect(() => {
    if (!enabled || !rawCode) return;
    if (hasActiveRoom) {
      const next = new URLSearchParams(searchParams);
      next.delete("code");
      setSearchParams(next, { replace: true });
      return;
    }
    if (handledCodeRef.current === rawCode) return;
    handledCodeRef.current = rawCode;

    const next = new URLSearchParams(searchParams);
    next.delete("code");
    setSearchParams(next, { replace: true });

    Promise.resolve(onJoinCodeRef.current?.(rawCode)).catch(() => {
      handledCodeRef.current = "";
    });
  }, [enabled, hasActiveRoom, rawCode, searchParams, setSearchParams]);
};

export default useGameInviteCodeParam;
