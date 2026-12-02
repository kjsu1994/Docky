import { m } from "motion/react";
import { EASE_LUXURY, SPRING_CARD_DEAL, SPRING_TACTILE } from "../motionTokens.js";

/**
 * 3D 원근 플립·스프링 리프트·터치 스와이프 제출을 지원하는 상용급 보드게임 카드 래퍼.
 * - 터치 환경에서는 가로 스크롤(touch-action: pan-x)을 방해하지 않으면서 위로 드래그 시 onSwipePlay를 트리거한다.
 */
export const TactilePlayingCard = ({
  children,
  backFace = null,
  flipped = false,
  selected = false,
  interactive = true,
  sheen = true,
  layoutId,
  swipeToPlay = false,
  onSwipePlay,
  onClick,
  delay = 0,
  className = "",
  style,
  ...rest
}) => {
  const handleDragEnd = (_, info) => {
    if (swipeToPlay && typeof onSwipePlay === "function" && info.offset.y < -56) {
      onSwipePlay();
    }
  };

  return (
    <m.div
      layout={Boolean(layoutId)}
      layoutId={layoutId}
      initial={{ opacity: 0, y: 12, scale: 0.94 }}
      animate={{
        opacity: 1,
        y: selected ? -10 : 0,
        scale: selected ? 1.03 : 1,
      }}
      exit={{ opacity: 0, y: -16, scale: 0.9 }}
      whileTap={interactive ? { scale: 0.965 } : undefined}
      drag={swipeToPlay && interactive ? "y" : false}
      dragConstraints={swipeToPlay ? { top: -88, bottom: 8 } : undefined}
      dragSnapToOrigin={swipeToPlay}
      dragElastic={0.28}
      onDragEnd={swipeToPlay ? handleDragEnd : undefined}
      onClick={onClick}
      transition={{
        ...SPRING_CARD_DEAL,
        delay,
      }}
      className={`game-card-3d-wrap ${sheen ? "game-card-sheen" : ""} ${selected ? "game-card-selected" : ""} ${className}`}
      style={{
        touchAction: swipeToPlay ? "pan-x" : "manipulation",
        ...style,
      }}
      {...rest}
    >
      {backFace ? (
        <m.div
          className="game-card-3d-inner"
          animate={{ rotateY: flipped ? 180 : 0 }}
          transition={{ duration: 0.44, ease: EASE_LUXURY }}
        >
          <div className="game-card-3d-face game-card-3d-front">{children}</div>
          <div className="game-card-3d-face game-card-3d-back">{backFace}</div>
        </m.div>
      ) : (
        <m.div transition={SPRING_TACTILE} className="relative h-full w-full">
          {children}
        </m.div>
      )}
    </m.div>
  );
};

export default TactilePlayingCard;
