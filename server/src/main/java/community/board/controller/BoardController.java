package community.board.controller;

import community.board.dto.BoardDto;
import community.board.dto.UploadDto;
import community.board.entity.Board;
import community.board.entity.UploadFile;
import community.board.mapper.BoardMapper;
import community.board.search.SearchType;
import community.board.service.BoardService;
import community.board.service.BoardViewCountGuard;
import community.board.service.S3Service;
import community.common.web.ClientIpResolver;
import community.common.dto.SingleResponseDto;
import community.like.service.BoardLikeService;
import community.member.entity.Member;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.validation.Valid;
import javax.validation.constraints.Positive;
import javax.servlet.http.HttpServletRequest;
import java.util.List;

@RestController
@RequestMapping("/boards")
@RequiredArgsConstructor
@Validated
public class BoardController {
    private static final int BOARD_LIST_PAGE_SIZE_MAX = 50;
    private static final int BOARD_LATEST_PAGE_SIZE_MAX = 20;
    private static final int BOARD_RANK_PAGE_SIZE_MAX = 20;
    private static final int MEMBER_BOARD_PAGE_SIZE_MAX = 50;
    static final int BOARD_SEARCH_VALUE_MAX_LENGTH = 80;
    private static final Sort BOARD_LIST_SORT = Sort.by(
            Sort.Order.desc("createdAt"),
            Sort.Order.desc("boardId")
    );
    private static final Sort BOARD_RANK_SORT = Sort.by(
            Sort.Order.desc("likeCount"),
            Sort.Order.desc("viewCount"),
            Sort.Order.desc("createdAt"),
            Sort.Order.desc("boardId")
    );

    private final BoardService boardService;
    private final BoardMapper boardMapper;
    private final BoardLikeService boardLikeService;
    private final S3Service s3Service;
    private final MemberService memberService;
    private final ClientIpResolver clientIpResolver;
    private final BoardViewCountGuard boardViewCountGuard;

    @PostMapping
    public ResponseEntity<?> createFreeBoard(@RequestParam Board.KindOfBoard kind,
                                             @ModelAttribute MultipartFile[] files,
                                             @Valid @ModelAttribute BoardDto.Post boardPostDto) throws Exception {
        Member loginMember = memberService.loginMemberFindByToken();
        s3Service.validateBoardAttachmentRequest(files, 0);
        Board board = boardMapper.boardPostToBoard(boardPostDto);
        board.setMember(loginMember);
        Board boardCreate = boardService.createBoard(board, kind);

        List<UploadFile> uploadFiles = s3Service.uploadFiles(files, boardCreate);
        List<UploadDto> uploadResponse = boardMapper.uploadFilesToUploadDtoList(uploadFiles);

        BoardDto.TotalPageResponse response = boardMapper.boardToBoardTotalPageResponse(boardCreate, uploadResponse);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.CREATED);
    }

    @PatchMapping("/{board-id}")
    public ResponseEntity<?> updateBoard(@PathVariable("board-id") @Positive long boardId,
                                         @ModelAttribute MultipartFile[] files,
                                         @ModelAttribute BoardDto.Patch boardPatchDto) throws Exception {
        boardService.verifyBoardEditAuthority(boardId);
        s3Service.validateBoardAttachmentRequest(files, s3Service.countBoardAttachments(boardId));
        Board board = boardMapper.boardPatchToBoard(boardPatchDto);
        board.setBoardId(boardId);
        Board updateBoard = boardService.updateBoard(board);

        List<UploadFile> uploadFiles = s3Service.uploadFiles(files, updateBoard);
        List<UploadDto> uploadResponse = boardMapper.uploadFilesToUploadDtoList(uploadFiles);

        BoardDto.TotalPageResponse response = boardMapper.boardToBoardTotalPageResponse(updateBoard, uploadResponse);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping
    public ResponseEntity<?> searchFreeBoards(@RequestParam Board.KindOfBoard kind,
                                              @RequestParam(required = false) String searchType,
                                              @RequestParam(required = false) String searchValue,
                                              @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable)
            throws Exception {
        Page<Board> boardPage = boardService.findBoards(
                kind,
                SearchType.from(searchType),
                normalizeSearchValue(searchValue),
                clampPageable(pageable, BOARD_LIST_PAGE_SIZE_MAX, resolveBoardListSort(pageable))
        );
        List<Board> boards = boardPage.getContent();

        List<BoardDto.TotalPageListResponse> response = boardMapper.boardToBoardListResponse(boards);
        return ResponseEntity.ok()
                .headers(paginationHeaders(boardPage))
                .body(response);
    }

    @GetMapping("/latest")
    public ResponseEntity<?> latestBoards(@RequestParam(name = "kind") List<Board.KindOfBoard> kinds,
                                          @PageableDefault(size = 6, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<Board> boardPage = boardService.findLatestBoards(kinds, clampPageable(pageable, BOARD_LATEST_PAGE_SIZE_MAX, BOARD_LIST_SORT));
        List<Board> boards = boardPage.getContent();
        List<BoardDto.TotalPageListResponse> response = boardMapper.boardToBoardListResponse(boards);
        return ResponseEntity.ok()
                .headers(paginationHeaders(boardPage))
                .body(response);
    }

    @GetMapping("/rankBoards")
    public ResponseEntity<?> rankBoards(@RequestParam Board.KindOfBoard kind,
                                        @PageableDefault(size = 5, sort = {"likeCount", "viewCount", "createdAt"}, direction = Sort.Direction.DESC) Pageable pageable) {
        Page<BoardDto.RankResponse> boardPage = boardService.rankBoardDtos(kind, clampPageable(pageable, BOARD_RANK_PAGE_SIZE_MAX, BOARD_RANK_SORT));
        return ResponseEntity.ok()
                .headers(paginationHeaders(boardPage))
                .body(boardPage.getContent());
    }

    @GetMapping("/{board-id}")
    public ResponseEntity<?> getBoardById(@PathVariable("board-id") @Positive long boardId,
                                          @RequestParam(defaultValue = "true") boolean trackView,
                                          HttpServletRequest httpServletRequest) throws Exception {
        if (trackView && boardViewCountGuard.shouldIncreaseViewCount(boardId, clientIpResolver.resolve(httpServletRequest))) {
            boardService.updateViewCount(boardId);
        }
        Board board = boardService.findBoard(boardId);

        List<UploadFile> uploadFiles = s3Service.findBoardAttachments(board.getBoardId());
        List<UploadDto> uploadResponse = boardMapper.uploadFilesToUploadDtoList(uploadFiles);
        BoardDto.DetailPageResponse response = boardMapper.boardToBoardDetailPageResponse(board, uploadResponse);

        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @GetMapping("/myBoards")
    public ResponseEntity<?> memberBoards(@PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<Board> boardPage = boardService.findMemberBoards(clampPageable(pageable, MEMBER_BOARD_PAGE_SIZE_MAX, BOARD_LIST_SORT));
        List<Board> boards = boardPage.getContent();

        List<BoardDto.TotalPageListResponse> response = boardMapper.boardToBoardListResponse(boards);
        return ResponseEntity.ok()
                .headers(paginationHeaders(boardPage))
                .body(response);
    }

    @DeleteMapping("/{board-id}")
    public ResponseEntity<?> deleteBoard(@PathVariable("board-id") @Positive long boardId) {
        s3Service.deleteBoardStorageObjects(boardId);
        boardService.deleteBoard(boardId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{board-id}/files/{file-id}")
    public ResponseEntity<?> deleteBoardFile(@PathVariable("board-id") @Positive long boardId,
                                             @PathVariable("file-id") @Positive long fileId) {
        List<UploadFile> uploadFiles = s3Service.deleteBoardFile(boardId, fileId);
        Board board = boardService.findBoard(boardId);
        List<UploadDto> uploadResponse = boardMapper.uploadFilesToUploadDtoList(uploadFiles);
        BoardDto.TotalPageResponse response = boardMapper.boardToBoardTotalPageResponse(board, uploadResponse);

        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping("/{board-id}/Like")
    public ResponseEntity<?> upLikeBoard(@Positive @PathVariable("board-id") long boardId) {
        Board likeBoard = boardLikeService.boardLikeUP(boardId);
        BoardDto.RankResponse response = boardMapper.boardToBoardRankResponse(likeBoard);

        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    private HttpHeaders paginationHeaders(Page<?> page) {
        HttpHeaders headers = new HttpHeaders();
        headers.add("X-Total-Count", String.valueOf(page.getTotalElements()));
        headers.add("X-Total-Pages", String.valueOf(page.getTotalPages()));
        headers.add("X-Page-Number", String.valueOf(page.getNumber() + 1));
        headers.add("X-Page-Size", String.valueOf(page.getSize()));
        return headers;
    }

    private Sort resolveBoardListSort(Pageable pageable) {
        if (pageable == null || pageable.getSort().isUnsorted()) {
            return BOARD_LIST_SORT;
        }
        Sort.Order first = pageable.getSort().iterator().next();
        String property = first.getProperty();
        if ("viewCount".equals(property) || "likeCount".equals(property) || "createdAt".equals(property)) {
            Sort.Direction direction = first.getDirection() == null ? Sort.Direction.DESC : first.getDirection();
            return Sort.by(new Sort.Order(direction, property), Sort.Order.desc("boardId"));
        }
        return BOARD_LIST_SORT;
    }

    private Pageable clampPageable(Pageable pageable, int maxSize, Sort fixedSort) {
        int safePage = Math.max(0, pageable.getPageNumber());
        int safeSize = Math.min(Math.max(1, pageable.getPageSize()), maxSize);
        return PageRequest.of(safePage, safeSize, fixedSort);
    }

    static String normalizeSearchValue(String searchValue) {
        if (searchValue == null || searchValue.isBlank()) {
            return null;
        }
        String normalized = searchValue.trim().replaceAll("\\s+", " ");
        if (normalized.length() > BOARD_SEARCH_VALUE_MAX_LENGTH) {
            return normalized.substring(0, BOARD_SEARCH_VALUE_MAX_LENGTH);
        }
        return normalized;
    }
}
