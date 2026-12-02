package community.todo.controller;

import community.common.dto.SingleResponseDto;
import community.todo.dto.TodoDto;
import community.todo.service.TodoService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import javax.validation.constraints.Positive;
import java.time.LocalDate;

@RestController
@RequestMapping("/todos")
@Validated
@RequiredArgsConstructor
public class TodoController {

    private final TodoService todoService;

    @PostMapping
    public ResponseEntity<SingleResponseDto<TodoDto.Response>> createTodo(@Valid @RequestBody TodoDto.Post requestBody) {
        return new ResponseEntity<>(new SingleResponseDto<>(todoService.createTodo(requestBody)), HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<SingleResponseDto<TodoDto.RangeResponse>> getTodos(
            @RequestParam("from_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam("to_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ResponseEntity.ok(new SingleResponseDto<>(todoService.getTodosInRange(fromDate, toDate)));
    }

    @PatchMapping("/{todo-id}")
    public ResponseEntity<SingleResponseDto<TodoDto.Response>> updateTodo(
            @PathVariable("todo-id") @Positive Long todoId,
            @Valid @RequestBody TodoDto.Patch requestBody) {
        return ResponseEntity.ok(new SingleResponseDto<>(todoService.updateTodo(todoId, requestBody)));
    }

    @DeleteMapping("/{todo-id}")
    public ResponseEntity<Void> deleteTodo(@PathVariable("todo-id") @Positive Long todoId) {
        todoService.deleteTodo(todoId);
        return ResponseEntity.noContent().build();
    }
}
