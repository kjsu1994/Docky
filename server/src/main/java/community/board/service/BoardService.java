package community.board.service;

import community.board.entity.Board;
import community.board.repository.BoardRepository;
import community.board.search.SearchType;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.service.LevelService;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@RequiredArgsConstructor
@Transactional
@Service
public class BoardService {
    private final BoardRepository boardRepository;
    private final MemberService memberService;
    private final LevelService levelService;
    private final RankingScoreService rankingScoreService;

    public Board createBoard(Board board, Board.KindOfBoard kindOfBoard) {
        Board createBoard = boardRepository.save(board);
        createBoard.setKindOfBoard(kindOfBoard);

        Member member = memberService.findMember(createBoard.getMember().getMemberId());
        member.setBoardCount(member.getBoardCount() + 1);

        // 게시글 생성 직후 XP ledger 기록 + 레벨 재계산/track xp and refresh level snapshot.
        levelService.grantBoardCreationExp(member, createBoard.getBoardId());
        createBoard.setBoardCreator(member.getName());
        createBoard.setCreatorLevel(member.getLevel().getLevel());

        return createBoard;
    }

    public Board updateBoard(Board board) {
        Board findBoard = findBoardByIdIncludingHidden(board.getBoardId());
        verifyBoardEditAuthority(findBoard);

        Optional.ofNullable(board.getTitle()).ifPresent(findBoard::setTitle);
        Optional.ofNullable(board.getContents()).ifPresent(findBoard::setContents);

        return findBoard;
    }

    public Board findBoard(long boardId) {
        Board board = findBoardByIdIncludingHidden(boardId);
        if (board.isHiddenYn()) {
            throw new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND);
        }
        return board;
    }

    public Board findBoardIncludingHidden(long boardId) {
        return findBoardByIdIncludingHidden(boardId);
    }

    @Transactional(readOnly = true)
    public Page<Board> findBoards(Board.KindOfBoard kindOfBoard, SearchType searchType, String searchKeyword, Pageable pageable) {
        if (searchKeyword == null || searchKeyword.isBlank()) {
            return boardRepository.findAllByKindOfBoardAndHiddenYnFalse(kindOfBoard, pageable);
        }

        SearchType resolvedType = searchType == null ? SearchType.ALL : searchType;
        switch (resolvedType) {
            case TITLE:
                return boardRepository.findByKindOfBoardAndTitleContainingAndHiddenYnFalse(kindOfBoard, searchKeyword, pageable);
            case CONTENTS:
                return boardRepository.findByKindOfBoardAndContentsContainingAndHiddenYnFalse(kindOfBoard, searchKeyword, pageable);
            case NAME:
                return boardRepository.findByKindOfBoardAndBoardCreatorContainingAndHiddenYnFalse(kindOfBoard, searchKeyword, pageable);
            default:
                return boardRepository.findAllByKindOfBoardAndHiddenYnFalse(kindOfBoard, pageable);
        }
    }

    @Transactional(readOnly = true)
    public Page<Board> findMemberBoards(Pageable pageable) {
        Member member = memberService.loginMemberFindByToken();
        return boardRepository.findAllByMemberAndHiddenYnFalse(member, pageable);
    }

    @Transactional
    public Page<Board> rankBoards(Board.KindOfBoard kindOfBoard, Pageable pageable) {
        List<Board> boards = boardRepository.findAllByKindOfBoardAndHiddenYnFalse(kindOfBoard);
        LocalDateTime now = LocalDateTime.now();

        boards.sort(
                Comparator.<Board>comparingDouble(board -> rankingScoreService.score(board, now)).reversed()
                        .thenComparing(Board::getLikeCount, Comparator.reverseOrder())
                        .thenComparing(Board::getViewCount, Comparator.reverseOrder())
                        .thenComparing(Board::getCreatedAt, Comparator.reverseOrder())
        );

        int start = (int) pageable.getOffset();
        int end = Math.min(start + pageable.getPageSize(), boards.size());
        if (start >= boards.size()) {
            return new PageImpl<>(List.of(), pageable, boards.size());
        }
        return new PageImpl<>(boards.subList(start, end), pageable, boards.size());
    }

    public void nameAndLevelUpdate() {
        List<Board> boards = boardRepository.findAll();
        for (Board board : boards) {
            board.setBoardCreator(board.getMember().getName());
            board.setCreatorLevel(board.getMember().getLevel().getLevel());
        }
    }

    public void deleteBoard(Long boardId) {
        Board board = findBoardByIdIncludingHidden(boardId);
        verifyBoardEditAuthority(board);
        boardRepository.deleteById(boardId);
    }

    public Board findBoardByIdIncludingHidden(long boardId) {
        Optional<Board> optionalQuestion = boardRepository.findById(boardId);
        return optionalQuestion.orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
    }

    private void verifyBoardEditAuthority(Board board) {
        Member loginMember = memberService.loginMemberFindByToken();

        boolean isOwner = board.getMember() != null && board.getMember().getMemberId() == loginMember.getMemberId();
        boolean isAdmin = loginMember.getRoles() != null &&
                loginMember.getRoles().stream().anyMatch(role ->
                        "ROLE_ADMIN".equals(role) || "ADMIN".equals(role) ||
                                "ROLE_MASTER".equals(role) || "MASTER".equals(role));

        if (!isOwner && !isAdmin) {
            throw new BusinessLogicException(ExceptionCode.BOARD_CANNOT_CHANGE);
        }
    }

    @Transactional
    public int updateViewCount(Long id) {
        return boardRepository.updateViewCount(id);
    }
}
