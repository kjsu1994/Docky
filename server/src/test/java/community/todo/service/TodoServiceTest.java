package community.todo.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.service.MemberService;
import community.todo.dto.TodoDto;
import community.todo.entity.Todo;
import community.todo.repository.TodoRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TodoServiceTest {

    @Test
    void createTodoTrimsTitleAndKeepsTodoStatus() {
        TodoRepository todoRepository = mock(TodoRepository.class);
        MemberService memberService = mock(MemberService.class);
        TodoService todoService = new TodoService(todoRepository, memberService);
        when(memberService.loginMemberFindByToken()).thenReturn(member(7L));
        when(todoRepository.save(any(Todo.class))).thenAnswer(invocation -> {
            Todo todo = invocation.getArgument(0);
            todo.setTodoId(77L);
            return todo;
        });

        TodoDto.Response response = todoService.createTodo(post("  물 주기  ", LocalDate.of(2026, 6, 2)));

        assertThat(response.getTodoId()).isEqualTo(77L);
        assertThat(response.getTitle()).isEqualTo("물 주기");
        assertThat(response.getStatus()).isEqualTo(Todo.Status.TODO);
        assertThat(response.getDueDate()).isEqualTo(LocalDate.of(2026, 6, 2));
    }

    @Test
    void createTodoRejectsBlankTitleWithStandardException() {
        TodoService todoService = new TodoService(mock(TodoRepository.class), memberServiceWithLoginMember());

        assertThatThrownBy(() -> todoService.createTodo(post("   ", LocalDate.of(2026, 6, 2))))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
    }

    @Test
    void createTodoRejectsMissingDueDateWithStandardException() {
        TodoService todoService = new TodoService(mock(TodoRepository.class), memberServiceWithLoginMember());

        assertThatThrownBy(() -> todoService.createTodo(post("물 주기", null)))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
    }

    @Test
    void getTodosInRangeReturnsAtMostFiveHundredItemsWithTruncationMetadata() {
        TodoRepository todoRepository = mock(TodoRepository.class);
        MemberService memberService = memberServiceWithLoginMember();
        TodoService todoService = new TodoService(todoRepository, memberService);
        LocalDate fromDate = LocalDate.of(2026, 6, 1);
        LocalDate toDate = LocalDate.of(2026, 6, 30);
        List<Todo> todos = IntStream.range(0, 501)
                .mapToObj(index -> todo(1000L + index, fromDate.plusDays(index % 7), index))
                .collect(Collectors.toList());
        when(todoRepository.findRangeByMemberId(eq(7L), eq(fromDate), eq(toDate), eq(Todo.Status.TODO), any(Pageable.class)))
                .thenReturn(todos);

        TodoDto.RangeResponse response = todoService.getTodosInRange(fromDate, toDate);

        assertThat(response.getItems()).hasSize(500);
        assertThat(response.isTruncated()).isTrue();
        assertThat(response.getItemLimit()).isEqualTo(500);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(todoRepository).findRangeByMemberId(eq(7L), eq(fromDate), eq(toDate), eq(Todo.Status.TODO), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(501);
    }

    @Test
    void getTodosInRangeKeepsOpenItemsBeforeDoneItemsWithStableIdTieBreaker() {
        TodoRepository todoRepository = mock(TodoRepository.class);
        MemberService memberService = memberServiceWithLoginMember();
        TodoService todoService = new TodoService(todoRepository, memberService);
        LocalDate fromDate = LocalDate.of(2026, 6, 1);
        LocalDate toDate = LocalDate.of(2026, 6, 7);
        Todo oldDone = todo(10L, fromDate, 0);
        oldDone.markDone(LocalDateTime.of(2026, 6, 1, 10, 0));
        Todo openLowId = todo(8L, fromDate, 1);
        Todo openHighId = todo(9L, fromDate, 1);
        when(todoRepository.findRangeByMemberId(eq(7L), eq(fromDate), eq(toDate), eq(Todo.Status.TODO), any(Pageable.class)))
                .thenReturn(List.of(oldDone, openHighId, openLowId));

        TodoDto.RangeResponse response = todoService.getTodosInRange(fromDate, toDate);

        assertThat(response.getItems())
                .extracting(TodoDto.Response::getTodoId)
                .containsExactly(8L, 9L, 10L);
    }

    private TodoDto.Post post(String title, LocalDate dueDate) {
        TodoDto.Post request = new TodoDto.Post();
        request.setTitle(title);
        request.setDueDate(dueDate);
        return request;
    }

    private MemberService memberServiceWithLoginMember() {
        MemberService memberService = mock(MemberService.class);
        when(memberService.loginMemberFindByToken()).thenReturn(member(7L));
        return memberService;
    }

    private Member member(long memberId) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setEmail("todo" + memberId + "@test.com");
        return member;
    }

    private Todo todo(long todoId, LocalDate dueDate, int index) {
        Todo todo = new Todo();
        todo.setTodoId(todoId);
        todo.setTitle("할 일 " + index);
        todo.setDueDate(dueDate);
        ReflectionTestUtils.setField(todo, "createdAt", LocalDateTime.of(2026, 6, 1, 9, 0).plusMinutes(index));
        ReflectionTestUtils.setField(todo, "modifiedAt", LocalDateTime.of(2026, 6, 1, 9, 0).plusMinutes(index));
        return todo;
    }
}
