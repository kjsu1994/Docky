import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";

const GameChromeContext = createContext({
  immersivePlay: false,
  setImmersivePlay: () => {},
});

export const GameChromeProvider = ({ children }) => {
  const [immersivePlay, setImmersivePlayState] = useState(false);

  const setImmersivePlay = useCallback((active) => {
    setImmersivePlayState(Boolean(active));
  }, []);

  const value = useMemo(
    () => ({ immersivePlay, setImmersivePlay }),
    [immersivePlay, setImmersivePlay]
  );

  return (
    <GameChromeContext.Provider value={value}>
      {children}
    </GameChromeContext.Provider>
  );
};

export const useGameChrome = () => useContext(GameChromeContext);

export const useImmersiveGameChrome = (active) => {
  const { setImmersivePlay } = useGameChrome();

  useEffect(() => {
    setImmersivePlay(Boolean(active));
    return () => setImmersivePlay(false);
  }, [active, setImmersivePlay]);
};

export default GameChromeContext;
