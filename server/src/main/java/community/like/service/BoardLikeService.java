package community.like.service;

import community.board.entity.Board;
import community.board.service.BoardService;
import community.like.entity.BoardLike;
import community.like.repository.BoardLikeRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.member.service.LevelService;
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
    private final LevelService levelService;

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
        Member boardMember = memberService.findVerifiedMemberForUpdate(board.getMember().getMemberId());
        BoardLike boardLike = boardLikeRepository.findByMemberAndBoard(member, board);

        boolean liked;
        if (boardLike == null) {
            boardLike = new BoardLike();
            boardLike.setBoard(board);
            boardLike.setMember(member);
            boardLike.setBLikeStatus(true);
            board.setLikeCount(board.getLikeCount() + 1);
            boardMember.setPoint(boardMember.getPoint() + 50);
            liked = true;
        } else if (boardLike.getBLikeStatus()) {
            boardLike.setBLikeStatus(false);
            board.setLikeCount(board.getLikeCount() - 1);
            boardMember.setPoint(boardMember.getPoint() - 50);
            liked = false;
        } else {
            boardLike.setBLikeStatus(true);
            board.setLikeCount(board.getLikeCount() + 1);
            boardMember.setPoint(boardMember.getPoint() + 50);
            liked = true;
        }

        levelService.grantBoardLikeReceivedExp(boardMember, boardId, member.getMemberId(), liked);
        boardLikeRepository.save(boardLike);
        memberRepository.save(boardMember);
        // 좋아요 변동 시 전체 게시판 캐시를 지우지 않고 해당 게시판 랭킹 캐시만 선택 무효화한다.
        boardService.clearRankBoardsCache(board.getKindOfBoard());

        return board;
    }
}
