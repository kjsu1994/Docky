package community.todo.dto;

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
        @NotBlank
        @Size(max = 200)
        private String title;

        @NotNull
        private LocalDate dueDate;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class Patch {
        @Size(max = 200)
        private String title;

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
    }
}
