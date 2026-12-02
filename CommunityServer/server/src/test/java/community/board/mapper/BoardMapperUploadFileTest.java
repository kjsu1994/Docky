package community.board.mapper;

import community.board.dto.BoardDto;
import community.board.entity.Board;
import community.board.dto.UploadDto;
import community.board.entity.UploadFile;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BoardMapperUploadFileTest {

    private final BoardMapper mapper = Mappers.getMapper(BoardMapper.class);

    @Test
    void uploadFileDtoExposesDisplayNameForGeneratedBoardObjectKey() {
        UploadFile uploadFile = new UploadFile();
        uploadFile.setFileId(7L);
        uploadFile.setFileName("boards/10/550e8400-e29b-41d4-a716-446655440000/report.pdf");
        uploadFile.setImagePath("https://cdn.example.com/boards/10/550e8400-e29b-41d4-a716-446655440000/report.pdf");

        List<UploadDto> result = mapper.uploadFilesToUploadDtoList(List.of(uploadFile));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getFileId()).isEqualTo(7L);
        assertThat(result.get(0).getFileName()).isEqualTo("report.pdf");
        assertThat(result.get(0).getImagePath()).isEqualTo(uploadFile.getImagePath());
    }

    @Test
    void listResponseSummarizesContentsButKeepsFirstImageForThumbnail() {
        Board board = new Board();
        board.setBoardId(10L);
        board.setTitle("테스트 게시글");
        board.setContents("<p>" + "가".repeat(320) + "</p><img src=\"/upload-files/boards/10/thumb.png\" alt=\"대표 이미지\"><p>추가 본문</p>");

        List<BoardDto.TotalPageListResponse> result = mapper.boardToBoardListResponse(List.of(board));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getContents()).contains("<img");
        assertThat(result.get(0).getContents()).contains("/upload-files/boards/10/thumb.png");
        assertThat(result.get(0).getContents()).contains("...");
        assertThat(result.get(0).getContents().length()).isLessThan(420);
    }
}
