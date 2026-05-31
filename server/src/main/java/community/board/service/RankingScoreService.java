package community.board.service;

import community.board.entity.Board;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 시간 감쇠 기반 게시글 점수 계산기.
 */
@Component
public class RankingScoreService {

    private static final double LIKE_WEIGHT = 3.0;
    private static final double VIEW_WEIGHT = 0.5;
    private static final double HALF_LIFE_HOURS = 72.0;

    public double score(Board board, LocalDateTime now) {
        long ageHours = Math.max(0L, Duration.between(board.getCreatedAt(), now).toHours());
        double base = (board.getLikeCount() * LIKE_WEIGHT) + (board.getViewCount() * VIEW_WEIGHT);

        // 오래된 게시글이 영구 상단에 고정되지 않도록 시간 감쇠를 적용한다.
        double decay = Math.pow(0.5, ageHours / HALF_LIFE_HOURS);
        return base * decay;
    }
}
