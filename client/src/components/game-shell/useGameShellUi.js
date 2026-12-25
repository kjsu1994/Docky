import { useCallback, useEffect, useRef, useState } from "react";

export const useGameShellUi = ({ resetKey = "" } = {}) => {
  const [rulesOpen, setRulesOpen] = useState(false);
  const [chatOpen, setChatOpen] = useState(false);
  const [infoOpen, setInfoOpen] = useState(false);
  const [chatUnread, setChatUnread] = useState(0);
  const lastSeenCountRef = useRef(0);
  const chatInitializedRef = useRef(false);
  const chatOpenRef = useRef(false);

  useEffect(() => {
    chatOpenRef.current = chatOpen;
    if (chatOpen) {
      setChatUnread(0);
    }
  }, [chatOpen]);

  useEffect(() => {
    setRulesOpen(false);
    setChatOpen(false);
    setInfoOpen(false);
    setChatUnread(0);
    lastSeenCountRef.current = 0;
    chatInitializedRef.current = false;
  }, [resetKey]);

  const handleChatCountChange = useCallback((totalCount) => {
    const safe = Number(totalCount) || 0;
    if (!chatInitializedRef.current) {
      chatInitializedRef.current = true;
      lastSeenCountRef.current = safe;
      return;
    }
    if (chatOpenRef.current || safe <= lastSeenCountRef.current) {
      lastSeenCountRef.current = safe;
      if (chatOpenRef.current) setChatUnread(0);
      return;
    }
    const delta = safe - lastSeenCountRef.current;
    lastSeenCountRef.current = safe;
    setChatUnread((prev) => prev + delta);
  }, []);

  return {
    rulesOpen,
    setRulesOpen,
    chatOpen,
    setChatOpen,
    infoOpen,
    setInfoOpen,
    chatUnread,
    handleChatCountChange,
  };
};

export default useGameShellUi;
