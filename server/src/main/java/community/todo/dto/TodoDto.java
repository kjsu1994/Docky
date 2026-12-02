package community.todo.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import community.todo.entity.Todo;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class TodoDto {

    @Getter
    @Setter
    @NoArgsConstructor
    public static class Post {
        @NotBlank(message = "할 일 제목을 입력해주세요.")
        @Size(max = 200, message = "할 일 제목은 200자 이하로 입력해주세요.")
        private String title;

        @JsonProperty("due_date")
        @JsonAlias("dueDate")
        @NotNull(message = "할 일 날짜를 입력해주세요.")
        private LocalDate dueDate;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class Patch {
        @Size(max = 200, message = "할 일 제목은 200자 이하로 입력해주세요.")
        private String title;

        @JsonProperty("due_date")
        @JsonAlias("dueDate")
        private LocalDate dueDate;

        private Todo.Status status;
    }

    @Getter
    @AllArgsConstructor
    public static class Response {
        private Long todoId;
        private String title;
        private Todo.Status status;
        private LocalDate dueDate;
        private LocalDateTime completedAt;
        private LocalDateTime createdAt;
        private LocalDateTime modifiedAt;
    }

    @Getter
    @AllArgsConstructor
    public static class RangeResponse {
        private LocalDate fromDate;
        private LocalDate toDate;
        private List<Response> items;
        private boolean truncated;
        private int itemLimit;
    }
}
