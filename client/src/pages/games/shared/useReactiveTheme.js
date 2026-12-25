import { useEffect, useState } from "react";
import { detectDarkTheme } from "../../../game-motion/motionTokens";

/**
 * documentElement의 data-theme / dark 클래스 변경을 실시간 감지하는 공용 다크모드 훅.
 */
export function useReactiveTheme() {
  const [dark, setDark] = useState(() => detectDarkTheme());

  useEffect(() => {
    if (typeof document === "undefined") return undefined;
    const sync = () => setDark(detectDarkTheme());
    const observer = new MutationObserver(sync);
    observer.observe(document.documentElement, {
      attributes: true,
      attributeFilter: ["data-theme", "class"],
    });
    return () => observer.disconnect();
  }, []);

  return dark;
}

export default useReactiveTheme;
