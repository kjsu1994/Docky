package community.board.service;

import community.board.entity.Board;
import community.like.repository.BoardLikeRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.member.service.LevelService;
import community.member.service.MemberService;
import community.type.SearchType;
import community.board.repository.BoardRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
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
    private final MemberRepository memberRepository;
    private final RankingScoreService rankingScoreService;

    /*게시글 등록*/
    public Board createBoard(Board board, Board.KindOfBoard kindOfBoard) {
        Board createBoard = boardRepository.save(board); // 게시판 저장
        createBoard.setKindOfBoard(kindOfBoard); // 게시판 분류하기
        
        Member member = memberService.findMember(createBoard.getMember().getMemberId()); //생성된 게시글을 작성한 회원을 찾는다
        member.setBoardCount(member.getBoardCount() + 1); //해당 회원에 대한 게시글 작성 카운트 1 증가

        createBoard.setBoardCreator(member.getName()); //작성자 이름
        createBoard.setCreatorLevel(member.getLevel().getLevel()); // 작성자 레벨

        levelService.memberlevel(member); // 커뮤니티 활동을 하면 레벨관련정보를 갱신
        
        return createBoard;
    }

    /*게시글 수정*/
    public Board updateBoard(Board board) {
        Board findBoard = findBoardByIdIncludingHidden(board.getBoardId());
        verifyBoardEditAuthority(findBoard);

        Optional.ofNullable(board.getTitle()).ifPresent(findBoard::setTitle);
        Optional.ofNullable(board.getContents()).ifPresent(findBoard::setContents );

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


    /*게시글 검색 및 조회*/
    @Transactional(readOnly = true) // 변경하지 않기때문에 readonly
    public Page<Board> findBoards(Board.KindOfBoard kindOfBoard, SearchType searchType, String search_keyword, Pageable pageable) {
        // 검색어 없이 검색하면 게시글 페이지를 반환.
        if (search_keyword == null || search_keyword.isBlank()) {
            return boardRepository.findAllByKindOfBoardAndHiddenYnFalse(kindOfBoard, pageable);
        }
        // 항목에 따른 검색 - 조회
        switch (searchType) {
            case TITLE:
                return boardRepository.findByKindOfBoardAndTitleContainingAndHiddenYnFalse(kindOfBoard, search_keyword, pageable);
            case CONTENTS:
                return boardRepository.findByKindOfBoardAndContentsContainingAndHiddenYnFalse(kindOfBoard, search_keyword, pageable);
        }return null;
    }

    /*회원이 작성한 게시글 목록*/
    @Transactional(readOnly = true)
    public Page<Board> findMemberBoards(Pageable pageable){
        Member member = memberService.loginMemberFindByToken(); //토큰값으로 멤버찾기
        return boardRepository.findAllByMemberAndHiddenYnFalse(member, pageable);
    }


    /* 추천 게시글 페이지 */
    @Transactional
    public Page<Board> rankBoards(Board.KindOfBoard kindOfBoard , Pageable pageable){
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
    
    /*게시글 작성자들의 이름, level정보 업데이트*/
    public void nameAndLevelUpdate(){
        List<Board> boards = boardRepository.findAll(); //전체조회
        for(Board board : boards){
            board.setBoardCreator(board.getMember().getName());
            board.setCreatorLevel(board.getMember().getLevel().getLevel());
        }
    }

    /*게시글 삭제*/
    public void deleteBoard(Long boardId) {
        Board board = findBoardByIdIncludingHidden(boardId);
        verifyBoardEditAuthority(board);

        boardRepository.deleteById(boardId);

        //레벨이 줄어들지 않게 해달라는 요청을 받음
//        Member member = memberService.findMember(board.getMember().getMemberId()); //생성된 게시글을 작성한 회원을 찾는다
//        member.setBoardCount(member.getBoardCount() - 1); //해당 회원에 대한 게시글 작성 카운트 1 감소
    }

    /*게시글 ID 찾기*/
    public Board findBoardByIdIncludingHidden(long boardId) {
        Optional<Board> optionalQuestion = boardRepository.findById(boardId);
        return optionalQuestion.orElseThrow(() ->
                new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
    }

    private void verifyBoardEditAuthority(Board board) {
        Member loginMember = memberService.loginMemberFindByToken();

        boolean isOwner = board.getMember() != null &&
                board.getMember().getMemberId() == loginMember.getMemberId();
        boolean isAdmin = loginMember.getRoles() != null &&
                loginMember.getRoles().stream()
                        .anyMatch(role ->
                                "ROLE_ADMIN".equals(role) || "ADMIN".equals(role) ||
                                        "ROLE_MASTER".equals(role) || "MASTER".equals(role));

        if (!isOwner && !isAdmin) {
            throw new BusinessLogicException(ExceptionCode.BOARD_CANNOT_CHANGE);
        }
    }
    /*조회수 관련*/
    @Transactional
    public int updateViewCount(Long id) {
        return boardRepository.updateViewCount(id);
    }

}
