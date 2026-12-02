package community.board.service;

import community.board.dto.BoardDto;
import community.board.entity.Board;
import community.board.repository.BoardRepository;
import community.board.search.SearchType;
import community.board.support.BoardContentSanitizer;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.service.LevelService;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Transactional
@Service
public class BoardService {
    private static final long RANK_CACHE_TTL_MILLIS = 30_000L;
    private static final long LATEST_CACHE_TTL_MILLIS = 10_000L;
    private static final int RANK_CACHE_MAX_SIZE = 100;
    private static final int LATEST_CACHE_MAX_SIZE = 100;
    private static final int MIN_RANK_CANDIDATE_SIZE = 100;
    private static final int MAX_RANK_CANDIDATE_SIZE = 500;
    private static final int RANK_CANDIDATE_MULTIPLIER = 5;

    private final BoardRepository boardRepository;
    private final MemberService memberService;
    private final LevelService levelService;
    private final RankingScoreService rankingScoreService;
    private final Object rankCacheLock = new Object();
    private final Object latestCacheLock = new Object();
    private final Map<String, CachedValue<RankedBoards>> rankBoardsCache = new ConcurrentHashMap<>();
    private final Map<String, CachedValue<RankedBoardDtos>> rankBoardDtosCache = new ConcurrentHashMap<>();
    private final Map<String, CachedValue<LatestBoards>> latestBoardsCache = new ConcurrentHashMap<>();

    public Board createBoard(Board board, Board.KindOfBoard kindOfBoard) {
        board.setContents(BoardContentSanitizer.sanitize(board.getContents()));
        Board createBoard = boardRepository.save(board);
        createBoard.setKindOfBoard(kindOfBoard);

        Member member = memberService.findMember(createBoard.getMember().getMemberId());
        member.setBoardCount(member.getBoardCount() + 1);

        // 게시글 생성 직후 XP ledger 기록 + 레벨 재계산/track xp and refresh level snapshot.
        levelService.grantBoardCreationExp(member, createBoard.getBoardId());
        createBoard.setBoardCreator(member.getName());
        createBoard.setCreatorLevel(member.getLevel().getLevel());
        clearBoardReadCaches();

        return createBoard;
    }

    public Board updateBoard(Board board) {
        Board findBoard = findBoardByIdIncludingHidden(board.getBoardId());
        verifyBoardEditAuthority(findBoard);

        Optional.ofNullable(board.getTitle()).ifPresent(findBoard::setTitle);
        Optional.ofNullable(board.getContents())
                .map(BoardContentSanitizer::sanitize)
                .ifPresent(findBoard::setContents);
        clearBoardReadCaches();

        return findBoard;
    }

    @Transactional(readOnly = true)
    public Board findBoard(long boardId) {
        Board board = findBoardByIdIncludingHidden(boardId);
        if (board.isHiddenYn()) {
            throw new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND);
        }
        return board;
    }

    @Transactional(readOnly = true)
    public Board findBoardIncludingHidden(long boardId) {
        return findBoardByIdIncludingHidden(boardId);
    }

    public Board findVisibleBoardForUpdate(long boardId) {
        return boardRepository.findVisibleByBoardIdForUpdate(boardId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public Page<Board> findBoards(Board.KindOfBoard kindOfBoard, SearchType searchType, String searchKeyword, Pageable pageable) {
        if (searchKeyword == null || searchKeyword.isBlank()) {
            return boardRepository.findVisibleListByKindWithMember(kindOfBoard, pageable);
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
                return boardRepository.searchVisibleByKindAndKeyword(kindOfBoard, searchKeyword, pageable);
        }
    }

    @Transactional(readOnly = true)
    public Page<Board> findLatestBoards(List<Board.KindOfBoard> kindOfBoards, Pageable pageable) {
        List<Board.KindOfBoard> resolvedKinds = resolveBoardKinds(kindOfBoards);
        if (resolvedKinds.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, 0);
        }

        long nowMillis = System.currentTimeMillis();
        String cacheKey = latestCacheKey(resolvedKinds, pageable);
        CachedValue<LatestBoards> cached = latestBoardsCache.get(cacheKey);
        if (isFresh(cached, nowMillis)) {
            return toLatestBoardsPage(cached.value, pageable);
        }

        synchronized (latestCacheLock) {
            cached = latestBoardsCache.get(cacheKey);
            if (isFresh(cached, nowMillis)) {
                return toLatestBoardsPage(cached.value, pageable);
            }

            Page<Board> boardPage = boardRepository.findByKindOfBoardInAndHiddenYnFalse(resolvedKinds, pageable);
            LatestBoards latestBoards = new LatestBoards(
                    List.copyOf(boardPage.getContent()),
                    boardPage.getTotalElements()
            );
            latestBoardsCache.put(cacheKey, new CachedValue<>(latestBoards, nowMillis + LATEST_CACHE_TTL_MILLIS));
            trimLatestBoardsCache(nowMillis);
            return toLatestBoardsPage(latestBoards, pageable);
        }
    }

    @Transactional(readOnly = true)
    public Page<Board> findMemberBoards(Pageable pageable) {
        Member member = memberService.loginMemberFindByToken();
        return boardRepository.findAllByMemberAndHiddenYnFalse(member, pageable);
    }

    @Transactional(readOnly = true)
    public Page<BoardDto.RankResponse> rankBoardDtos(Board.KindOfBoard kindOfBoard, Pageable pageable) {
        int candidateLimit = rankCandidateLimit(pageable);
        RankedBoardDtos ranked = getRankedBoardDtos(kindOfBoard, candidateLimit);
        List<BoardDto.RankResponse> items = ranked.items;
        int start = (int) pageable.getOffset();
        int end = Math.min(start + pageable.getPageSize(), items.size());
        if (start >= items.size()) {
            return new PageImpl<>(List.of(), pageable, ranked.totalElements);
        }
        return new PageImpl<>(items.subList(start, end), pageable, ranked.totalElements);
    }

    private RankedBoardDtos getRankedBoardDtos(Board.KindOfBoard kindOfBoard, int candidateLimit) {
        long nowMillis = System.currentTimeMillis();
        String cacheKey = rankCacheKey(kindOfBoard, candidateLimit);
        CachedValue<RankedBoardDtos> cached = rankBoardDtosCache.get(cacheKey);
        if (isFresh(cached, nowMillis)) {
            return cached.value;
        }

        synchronized (rankCacheLock) {
            cached = rankBoardDtosCache.get(cacheKey);
            if (isFresh(cached, nowMillis)) {
                return cached.value;
            }

            if (rankBoardDtosCache.size() >= RANK_CACHE_MAX_SIZE) {
                rankBoardDtosCache.entrySet().removeIf(entry -> !isFresh(entry.getValue(), nowMillis));
                if (rankBoardDtosCache.size() >= RANK_CACHE_MAX_SIZE) {
                    rankBoardDtosCache.clear();
                }
            }

            Pageable candidatePageable = PageRequest.of(
                    0,
                    candidateLimit,
                    Sort.by(
                            Sort.Order.desc("likeCount"),
                            Sort.Order.desc("viewCount"),
                            Sort.Order.desc("createdAt"),
                            Sort.Order.desc("boardId")
                    )
            );
            Page<BoardRepository.BoardRankProjection> candidatePage =
                    boardRepository.findRankCandidatesByKind(kindOfBoard, candidatePageable);
            List<BoardRepository.BoardRankProjection> candidates = new ArrayList<>(candidatePage.getContent());
            LocalDateTime now = LocalDateTime.now();
            candidates.sort(
                    Comparator.<BoardRepository.BoardRankProjection>comparingDouble(
                                    row -> rankingScoreService.score(row.getLikeCount(), row.getViewCount(), row.getCreatedAt(), now)
                            ).reversed()
                            .thenComparing(BoardRepository.BoardRankProjection::getLikeCount, Comparator.reverseOrder())
                            .thenComparing(BoardRepository.BoardRankProjection::getViewCount, Comparator.reverseOrder())
                            .thenComparing(BoardRepository.BoardRankProjection::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                            .thenComparing(BoardRepository.BoardRankProjection::getBoardId, Comparator.nullsLast(Comparator.reverseOrder()))
            );

            List<BoardDto.RankResponse> responses = candidates.stream()
                    .map(row -> {
                        BoardDto.RankResponse dto = new BoardDto.RankResponse();
                        dto.setBoardId(row.getBoardId());
                        dto.setTitle(row.getTitle());
                        dto.setLikeCount(row.getLikeCount());
                        dto.setViewCount(row.getViewCount());
                        return dto;
                    })
                    .collect(Collectors.toList());

            RankedBoardDtos ranked = new RankedBoardDtos(List.copyOf(responses), candidatePage.getTotalElements());
            rankBoardDtosCache.put(cacheKey, new CachedValue<>(ranked, nowMillis + RANK_CACHE_TTL_MILLIS));
            return ranked;
        }
    }

    @Transactional(readOnly = true)
    public Page<Board> rankBoards(Board.KindOfBoard kindOfBoard, Pageable pageable) {
        int candidateLimit = rankCandidateLimit(pageable);
        RankedBoards rankedBoards = getRankedBoards(kindOfBoard, candidateLimit);
        List<Board> boards = rankedBoards.items;
        int start = (int) pageable.getOffset();
        int end = Math.min(start + pageable.getPageSize(), boards.size());
        if (start >= boards.size()) {
            return new PageImpl<>(List.of(), pageable, rankedBoards.totalElements);
        }
        return new PageImpl<>(boards.subList(start, end), pageable, rankedBoards.totalElements);
    }

    private RankedBoards getRankedBoards(Board.KindOfBoard kindOfBoard, int candidateLimit) {
        long nowMillis = System.currentTimeMillis();
        String cacheKey = rankCacheKey(kindOfBoard, candidateLimit);
        CachedValue<RankedBoards> cached = rankBoardsCache.get(cacheKey);
        if (isFresh(cached, nowMillis)) {
            return cached.value;
        }

        synchronized (rankCacheLock) {
            cached = rankBoardsCache.get(cacheKey);
            if (isFresh(cached, nowMillis)) {
                return cached.value;
            }

            trimRankBoardsCache(nowMillis, cacheKey);
            Pageable candidatePageable = PageRequest.of(
                    0,
                    candidateLimit,
                    Sort.by(
                            Sort.Order.desc("likeCount"),
                            Sort.Order.desc("viewCount"),
                            Sort.Order.desc("createdAt"),
                            Sort.Order.desc("boardId")
                    )
            );
            Page<Board> candidatePage = boardRepository.findAllByKindOfBoardAndHiddenYnFalse(kindOfBoard, candidatePageable);
            List<Board> boards = new ArrayList<>(candidatePage.getContent());
            LocalDateTime now = LocalDateTime.now();
            boards.sort(
                    Comparator.<Board>comparingDouble(board -> rankingScoreService.score(board, now)).reversed()
                            .thenComparing(Board::getLikeCount, Comparator.reverseOrder())
                            .thenComparing(Board::getViewCount, Comparator.reverseOrder())
                            .thenComparing(Board::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                            .thenComparing(Board::getBoardId, Comparator.nullsLast(Comparator.reverseOrder()))
            );

            RankedBoards rankedBoards = new RankedBoards(List.copyOf(boards), candidatePage.getTotalElements());
            rankBoardsCache.put(cacheKey, new CachedValue<>(rankedBoards, nowMillis + RANK_CACHE_TTL_MILLIS));
            return rankedBoards;
        }
    }

    private int rankCandidateLimit(Pageable pageable) {
        long requestedEnd = pageable.getOffset() + pageable.getPageSize();
        long expandedWindow = Math.max(MIN_RANK_CANDIDATE_SIZE, requestedEnd * RANK_CANDIDATE_MULTIPLIER);
        return (int) Math.min(MAX_RANK_CANDIDATE_SIZE, Math.max(1L, expandedWindow));
    }

    private String rankCacheKey(Board.KindOfBoard kindOfBoard, int candidateLimit) {
        return kindOfBoard.name() + ":" + candidateLimit;
    }

    public void deleteBoard(Long boardId) {
        Board board = findBoardByIdIncludingHidden(boardId);
        verifyBoardEditAuthority(board);
        boardRepository.deleteById(boardId);
        clearBoardReadCaches();
    }

    @Transactional(readOnly = true)
    public Board findBoardByIdIncludingHidden(long boardId) {
        Optional<Board> optionalQuestion = boardRepository.findByBoardId(boardId);
        return optionalQuestion.orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
    }

    public void verifyBoardEditAuthority(long boardId) {
        verifyBoardEditAuthority(findBoardByIdIncludingHidden(boardId));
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

    public void clearRankBoardsCache() {
        rankBoardsCache.clear();
        rankBoardDtosCache.clear();
    }

    public void clearRankBoardsCache(Board.KindOfBoard kindOfBoard) {
        if (kindOfBoard == null) {
            clearRankBoardsCache();
            return;
        }
        String prefix = kindOfBoard.name() + ":";
        rankBoardsCache.keySet().removeIf(key -> key.startsWith(prefix));
        rankBoardDtosCache.keySet().removeIf(key -> key.startsWith(prefix));
    }

    public void clearLatestBoardsCache() {
        latestBoardsCache.clear();
    }

    public void clearBoardReadCaches() {
        clearRankBoardsCache();
        clearLatestBoardsCache();
    }

    private List<Board.KindOfBoard> resolveBoardKinds(List<Board.KindOfBoard> kindOfBoards) {
        if (kindOfBoards == null || kindOfBoards.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(new LinkedHashSet<>(kindOfBoards));
    }

    private String latestCacheKey(List<Board.KindOfBoard> kindOfBoards, Pageable pageable) {
        String kinds = kindOfBoards.stream()
                .map(Board.KindOfBoard::name)
                .sorted()
                .collect(Collectors.joining(","));
        return kinds + ":" + pageable.getPageNumber() + ":" + pageable.getPageSize() + ":" + pageable.getSort();
    }

    private Page<Board> toLatestBoardsPage(LatestBoards latestBoards, Pageable pageable) {
        return new PageImpl<>(latestBoards.items, pageable, latestBoards.totalElements);
    }

    private void trimRankBoardsCache(long nowMillis, String nextCacheKey) {
        rankBoardsCache.entrySet().removeIf(entry -> !isFresh(entry.getValue(), nowMillis));
        if (rankBoardsCache.size() >= RANK_CACHE_MAX_SIZE && !rankBoardsCache.containsKey(nextCacheKey)) {
            rankBoardsCache.clear();
        }
    }

    private void trimLatestBoardsCache(long nowMillis) {
        if (latestBoardsCache.size() <= LATEST_CACHE_MAX_SIZE) {
            return;
        }

        // 임의 page 요청으로 캐시 키가 과도하게 늘어나는 상황에서 메모리 상한을 유지한다.
        latestBoardsCache.entrySet().removeIf(entry -> !isFresh(entry.getValue(), nowMillis));
        if (latestBoardsCache.size() > LATEST_CACHE_MAX_SIZE) {
            latestBoardsCache.clear();
        }
    }

    private boolean isFresh(CachedValue<?> cached, long now) {
        return cached != null && cached.expiresAtMillis > now;
    }

    private static class CachedValue<T> {
        private final T value;
        private final long expiresAtMillis;

        private CachedValue(T value, long expiresAtMillis) {
            this.value = value;
            this.expiresAtMillis = expiresAtMillis;
        }
    }

    private static class RankedBoards {
        private final List<Board> items;
        private final long totalElements;

        private RankedBoards(List<Board> items, long totalElements) {
            this.items = items;
            this.totalElements = totalElements;
        }
    }

    private static class RankedBoardDtos {
        private final List<BoardDto.RankResponse> items;
        private final long totalElements;

        private RankedBoardDtos(List<BoardDto.RankResponse> items, long totalElements) {
            this.items = items;
            this.totalElements = totalElements;
        }
    }

    private static class LatestBoards {
        private final List<Board> items;
        private final long totalElements;

        private LatestBoards(List<Board> items, long totalElements) {
            this.items = items;
            this.totalElements = totalElements;
        }
    }
}
