package community.board.service;

import com.amazonaws.services.s3.AmazonS3Client;
import community.board.entity.Board;
import community.board.entity.UploadFile;
import community.board.repository.BoardRepository;
import community.board.repository.UploadFileRepository;
import community.exception.BusinessLogicException;
import community.member.entity.Member;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class S3ServiceBoardDeletionTest {

    @Test
    void boardDeleteRemovesExistingAttachmentObjectsOnly() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        UploadFileRepository uploadFileRepository = mock(UploadFileRepository.class);
        BoardRepository boardRepository = mock(BoardRepository.class);
        MemberService memberService = mock(MemberService.class);
        S3Service s3Service = service(amazonS3Client, uploadFileRepository, boardRepository, memberService);

        Board board = board(10L, member(1L, List.of("ROLE_USER")));
        when(boardRepository.findById(10L)).thenReturn(Optional.of(board));
        when(memberService.loginMemberFindByToken()).thenReturn(board.getMember());

        UploadFile stored = uploadFile("boards/10/a/file.txt");
        UploadFile missing = uploadFile("boards/10/b/missing.txt");
        when(uploadFileRepository.findByBoardBoardIdOrderByFileIdAsc(10L)).thenReturn(List.of(stored, missing));
        when(amazonS3Client.doesObjectExist("upload-files", stored.getFileName())).thenReturn(true);
        when(amazonS3Client.doesObjectExist("upload-files", missing.getFileName())).thenReturn(false);

        s3Service.deleteBoardStorageObjects(10L);

        verify(amazonS3Client).deleteObject("upload-files", stored.getFileName());
        verify(amazonS3Client, never()).deleteObject("upload-files", missing.getFileName());
        verify(uploadFileRepository, never()).delete(any(UploadFile.class));
    }

    @Test
    void boardDeleteRejectsUnauthorizedUserBeforeStorageLookup() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        UploadFileRepository uploadFileRepository = mock(UploadFileRepository.class);
        BoardRepository boardRepository = mock(BoardRepository.class);
        MemberService memberService = mock(MemberService.class);
        S3Service s3Service = service(amazonS3Client, uploadFileRepository, boardRepository, memberService);

        Board board = board(10L, member(1L, List.of("ROLE_USER")));
        when(boardRepository.findById(10L)).thenReturn(Optional.of(board));
        when(memberService.loginMemberFindByToken()).thenReturn(member(2L, List.of("ROLE_USER")));

        assertThatThrownBy(() -> s3Service.deleteBoardStorageObjects(10L))
                .isInstanceOf(BusinessLogicException.class);
        verify(uploadFileRepository, never()).findByBoardBoardIdOrderByFileIdAsc(10L);
        verifyNoInteractions(amazonS3Client);
    }

    private S3Service service(AmazonS3Client amazonS3Client,
                              UploadFileRepository uploadFileRepository,
                              BoardRepository boardRepository,
                              MemberService memberService) {
        S3Service s3Service = new S3Service(
                amazonS3Client,
                uploadFileRepository,
                boardRepository,
                memberService
        );
        ReflectionTestUtils.setField(s3Service, "S3Bucket", "upload-files");
        return s3Service;
    }

    private Board board(Long boardId, Member member) {
        Board board = new Board();
        board.setBoardId(boardId);
        board.setMember(member);
        return board;
    }

    private Member member(long memberId, List<String> roles) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setRoles(roles);
        return member;
    }

    private UploadFile uploadFile(String fileName) {
        UploadFile uploadFile = new UploadFile();
        uploadFile.setFileName(fileName);
        return uploadFile;
    }
}
