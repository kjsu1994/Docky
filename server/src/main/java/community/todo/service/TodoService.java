package community.todo.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.service.MemberService;
import community.todo.dto.TodoDto;
import community.todo.entity.Todo;
import community.todo.repository.TodoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class TodoService {

    private static final long MAX_RANGE_DAYS = 93L;
    private static final int MAX_RANGE_ITEMS = 500;

    private final TodoRepository todoRepository;
    private final MemberService memberService;

    public TodoDto.Response createTodo(TodoDto.Post requestBody) {
        Member member = memberService.loginMemberFindByToken();
        String title = normalizeRequiredTitle(requestBody.getTitle());
        LocalDate dueDate = normalizeRequiredDueDate(requestBody.getDueDate());

        Todo todo = new Todo();
        todo.setMember(member);
        todo.setTitle(title);
        todo.setDueDate(dueDate);

        return toResponse(todoRepository.save(todo));
    }

    @Transactional(readOnly = true)
    public TodoDto.RangeResponse getTodosInRange(LocalDate fromDate, LocalDate toDate) {
        Member member = memberService.loginMemberFindByToken();
        verifyRange(fromDate, toDate);

        List<Todo> fetchedTodos = todoRepository.findRangeByMemberId(
                member.getMemberId(),
                fromDate,
                toDate,
                Todo.Status.TODO,
                PageRequest.of(0, MAX_RANGE_ITEMS + 1)
        );
        boolean truncated = fetchedTodos.size() > MAX_RANGE_ITEMS;

        List<TodoDto.Response> items = fetchedTodos.stream()
                .sorted(todoListComparator())
                .limit(MAX_RANGE_ITEMS)
                .map(this::toResponse)
                .collect(Collectors.toList());

        return new TodoDto.RangeResponse(fromDate, toDate, items, truncated, MAX_RANGE_ITEMS);
    }

    public TodoDto.Response updateTodo(Long todoId, TodoDto.Patch requestBody) {
        Todo todo = findOwnedTodo(todoId);

        if (requestBody.getTitle() != null) {
            String trimmedTitle = requestBody.getTitle().trim();
            if (trimmedTitle.isEmpty()) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            todo.setTitle(trimmedTitle);
        }

        if (requestBody.getDueDate() != null) {
            todo.setDueDate(requestBody.getDueDate());
        }

        if (requestBody.getStatus() != null) {
            applyStatus(todo, requestBody.getStatus());
        }

        return toResponse(todo);
    }

    public void deleteTodo(Long todoId) {
        Todo todo = findOwnedTodo(todoId);
        todoRepository.delete(todo);
    }

    private Todo findOwnedTodo(Long todoId) {
        Member member = memberService.loginMemberFindByToken();
        return todoRepository.findByTodoIdAndMemberMemberId(todoId, member.getMemberId())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.TODO_NOT_FOUND));
    }

    private void verifyRange(LocalDate fromDate, LocalDate toDate) {
        if (fromDate == null || toDate == null || fromDate.isAfter(toDate)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        long requestedDays = ChronoUnit.DAYS.between(fromDate, toDate) + 1;
        if (requestedDays > MAX_RANGE_DAYS) {
            throw new BusinessLogicException(
                    ExceptionCode.INVALID_INPUT_VALUE,
                    "할 일 조회 기간은 최대 93일까지만 선택할 수 있습니다."
            );
        }
    }

    private String normalizeRequiredTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return title.trim();
    }

    private LocalDate normalizeRequiredDueDate(LocalDate dueDate) {
        if (dueDate == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return dueDate;
    }

    private void applyStatus(Todo todo, Todo.Status nextStatus) {
        // 완료 상태 전환은 체크 UX와 히스토리 표시가 핵심이라 completedAt을 함께 정리한다.
        // Keep status/completedAt in sync so weekly/day views can render finished items consistently.
        if (nextStatus == Todo.Status.DONE) {
            todo.markDone(LocalDateTime.now());
            return;
        }
        todo.markTodo();
    }

    private Comparator<Todo> todoListComparator() {
        return Comparator.comparing(Todo::getDueDate)
                .thenComparing(todo -> todo.getStatus() == Todo.Status.DONE)
                .thenComparing(Todo::getCreatedAt)
                .thenComparing(Todo::getTodoId);
    }

    private TodoDto.Response toResponse(Todo todo) {
        return new TodoDto.Response(
                todo.getTodoId(),
                todo.getTitle(),
                todo.getStatus(),
                todo.getDueDate(),
                todo.getCompletedAt(),
                todo.getCreatedAt(),
                todo.getModifiedAt()
        );
    }
}
