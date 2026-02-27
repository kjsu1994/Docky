package community.board.controller;

import community.board.dto.BoardDto;
import community.board.dto.UploadDto;
import community.board.entity.Board;
import community.board.entity.UploadFile;
import community.board.mapper.BoardMapper;
import community.board.search.SearchType;
import community.board.service.BoardService;
import community.board.service.S3Service;
import community.common.dto.SingleResponseDto;
import community.like.service.BoardLikeService;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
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
import java.util.List;

@RestController
@RequestMapping("/boards")
@RequiredArgsConstructor
@Validated
public class BoardController {
    private final BoardService boardService;
    private final BoardMapper boardMapper;
    private final BoardLikeService boardLikeService;
    private final S3Service s3Service;
    private final MemberService memberService;

    @PostMapping
    public ResponseEntity<?> createFreeBoard(@RequestParam Board.KindOfBoard kind,
                                             @ModelAttribute MultipartFile[] files,
                                             @Valid @ModelAttribute BoardDto.Post boardPostDto) throws Exception {
        Board board = boardMapper.boardPostToBoard(boardPostDto);
        board.setMember(memberService.loginMemberFindByToken());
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
                                              @PageableDefault(size = 100, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable)
            throws Exception {
        boardService.nameAndLevelUpdate();

        Page<Board> boardPage = boardService.findBoards(kind, SearchType.from(searchType), searchValue, pageable);
        List<Board> boards = boardPage.getContent();

        List<BoardDto.TotalPageListResponse> response = boardMapper.boardToBoardListResponse(boards);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @GetMapping("/rankBoards")
    public ResponseEntity<?> rankBoards(@RequestParam Board.KindOfBoard kind,
                                        @PageableDefault(size = 5, sort = {"likeCount", "viewCount", "createdAt"}, direction = Sort.Direction.DESC) Pageable pageable) {
        Page<Board> boardPage = boardService.rankBoards(kind, pageable);
        List<Board> boards = boardPage.getContent();
        List<BoardDto.RankResponse> response = boardMapper.boardToBoardRankListResponse(boards);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @GetMapping("/{board-id}")
    public ResponseEntity<?> getBoardById(@PathVariable("board-id") @Positive long boardId) throws Exception {
        boardService.updateViewCount(boardId);
        Board board = boardService.findBoard(boardId);

        List<UploadFile> uploadFiles = s3Service.uploadFiles(null, board);
        List<UploadDto> uploadResponse = boardMapper.uploadFilesToUploadDtoList(uploadFiles);
        BoardDto.DetailPageResponse response = boardMapper.boardToBoardDetailPageResponse(board, uploadResponse);

        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @GetMapping("/myBoards")
    public ResponseEntity<?> memberBoards(@PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<Board> boardPage = boardService.findMemberBoards(pageable);
        List<Board> boards = boardPage.getContent();

        List<BoardDto.TotalPageListResponse> response = boardMapper.boardToBoardListResponse(boards);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @DeleteMapping("/{board-id}")
    public ResponseEntity<?> deleteBoard(@PathVariable("board-id") @Positive long boardId) {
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
}