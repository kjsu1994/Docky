package community.like.service;

import community.board.entity.Board;
import community.board.service.BoardService;
import community.like.entity.BoardLike;
import community.like.repository.BoardLikeRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.member.service.MemberService;
import community.stats.service.AnomalyDetectionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class BoardLikeService {
    private final BoardLikeRepository boardLikeRepository;
    private final BoardService boardService;
    private final MemberService memberService;
    private final MemberRepository memberRepository;
    private final AnomalyDetectionService anomalyDetectionService;

    public Board boardLikeUP(long boardId) {
        Member member = memberService.loginMemberFindByToken();

        AnomalyDetectionService.DetectionResult result =
                anomalyDetectionService.evaluate("board.like.toggle", String.valueOf(member.getMemberId()), 120);
        if (result.isSuspicious()) {
            log.warn("[LIKE-ANOMALY] member={}, count={}, zScore={}, limitExceeded={}, zScoreExceeded={}",
                    member.getMemberId(),
                    result.getCount(),
                    result.getZScore(),
                    result.isLimitExceeded(),
                    result.isZScoreExceeded());
        }

        Board board = boardService.findVisibleBoardForUpdate(boardId);
        Member boardMember = memberService.findMember(board.getMember().getMemberId());
        BoardLike boardLike = boardLikeRepository.findByMemberAndBoard(member, board);

        if (boardLike == null) {
            boardLike = new BoardLike();
            boardLike.setBoard(board);
            boardLike.setMember(member);
            boardLike.setBLikeStatus(true);
            board.setLikeCount(board.getLikeCount() + 1);
            boardMember.setPoint(boardMember.getPoint() + 50);
        } else if (boardLike.getBLikeStatus()) {
            boardLike.setBLikeStatus(false);
            board.setLikeCount(board.getLikeCount() - 1);
            boardMember.setPoint(boardMember.getPoint() - 50);
        } else {
            boardLike.setBLikeStatus(true);
            board.setLikeCount(board.getLikeCount() + 1);
            boardMember.setPoint(boardMember.getPoint() + 50);
        }

        boardLikeRepository.save(boardLike);
        memberRepository.save(member);
        memberRepository.save(boardMember);
        boardService.clearBoardReadCaches();

        return board;
    }
}
