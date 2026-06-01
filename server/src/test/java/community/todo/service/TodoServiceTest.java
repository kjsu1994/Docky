package community.todo.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.service.MemberService;
import community.todo.dto.TodoDto;
import community.todo.entity.Todo;
import community.todo.repository.TodoRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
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
}
