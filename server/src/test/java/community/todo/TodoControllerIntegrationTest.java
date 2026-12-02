package community.todo;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.todo.entity.Todo;
import community.todo.repository.TodoRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TodoControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private TodoRepository todoRepository;

    @AfterEach
    void tearDown() {
        todoRepository.deleteAll();
        memberRepository.deleteAll();
    }

    @Test
    @DisplayName("todo CRUD flow works for the authenticated owner")
    void todoCrudFlowWorks() throws Exception {
        String email = uniqueEmail("todo-owner");
        createMember(email);

        Map<String, Object> createBody = Map.of(
                "title", "Write integration test",
                "due_date", "2026-03-02"
        );

        String createResponse = mockMvc.perform(post("/todos")
                        .with(user(email).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("Write integration test"))
                .andExpect(jsonPath("$.data.status").value("TODO"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long todoId = objectMapper.readTree(createResponse).path("data").path("todo_id").asLong();

        mockMvc.perform(get("/todos")
                        .with(user(email).roles("USER"))
                        .param("from_date", "2026-03-02")
                        .param("to_date", "2026-03-08"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.truncated").value(false))
                .andExpect(jsonPath("$.data.item_limit").value(500))
                .andExpect(jsonPath("$.data.items[0].todo_id").value(todoId))
                .andExpect(jsonPath("$.data.items[0].title").value("Write integration test"));

        Map<String, Object> updateBody = Map.of(
                "title", "Write todo integration test",
                "due_date", "2026-03-03",
                "status", "DONE"
        );

        mockMvc.perform(patch("/todos/{todo-id}", todoId)
                        .with(user(email).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Write todo integration test"))
                .andExpect(jsonPath("$.data.status").value("DONE"))
                .andExpect(jsonPath("$.data.completed_at").value(startsWith("202")));

        mockMvc.perform(delete("/todos/{todo-id}", todoId)
                        .with(user(email).roles("USER")))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/todos")
                        .with(user(email).roles("USER"))
                        .param("from_date", "2026-03-02")
                        .param("to_date", "2026-03-08"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(0)));
    }

    @Test
    @DisplayName("todo range and updates are isolated per member")
    void todoOwnershipIsIsolatedPerMember() throws Exception {
        String ownerEmail = uniqueEmail("todo-owner");
        String otherEmail = uniqueEmail("todo-other");
        Member owner = createMember(ownerEmail);
        createMember(otherEmail);

        Todo todo = new Todo();
        todo.setMember(owner);
        todo.setTitle("Owner task");
        todo.setDueDate(LocalDate.of(2026, 3, 5));
        Todo savedTodo = todoRepository.save(todo);

        mockMvc.perform(get("/todos")
                        .with(user(otherEmail).roles("USER"))
                        .param("from_date", "2026-03-01")
                        .param("to_date", "2026-03-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(0)));

        Map<String, Object> patchBody = Map.of("status", "DONE");

        mockMvc.perform(patch("/todos/{todo-id}", savedTodo.getTodoId())
                        .with(user(otherEmail).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(patchBody)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TODO_NOT_FOUND"));
    }

    @Test
    @DisplayName("todo range returns open items before done items on the same date")
    void todoRangeReturnsOpenItemsBeforeDoneItems() throws Exception {
        String email = uniqueEmail("todo-order");
        Member member = createMember(email);

        Todo doneTodo = new Todo();
        doneTodo.setMember(member);
        doneTodo.setTitle("완료된 오래된 할 일");
        doneTodo.setDueDate(LocalDate.of(2026, 3, 5));
        doneTodo.markDone(java.time.LocalDateTime.of(2026, 3, 5, 10, 0));
        todoRepository.save(doneTodo);

        Todo openTodo = new Todo();
        openTodo.setMember(member);
        openTodo.setTitle("아직 남은 할 일");
        openTodo.setDueDate(LocalDate.of(2026, 3, 5));
        todoRepository.save(openTodo);

        mockMvc.perform(get("/todos")
                        .with(user(email).roles("USER"))
                        .param("from_date", "2026-03-05")
                        .param("to_date", "2026-03-05"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].title").value("아직 남은 할 일"))
                .andExpect(jsonPath("$.data.items[0].status").value("TODO"))
                .andExpect(jsonPath("$.data.items[1].title").value("완료된 오래된 할 일"))
                .andExpect(jsonPath("$.data.items[1].status").value("DONE"));
    }

    @Test
    @DisplayName("todo range query rejects oversized date windows")
    void todoRangeQueryRejectsOversizedDateWindows() throws Exception {
        String email = uniqueEmail("todo-range");
        createMember(email);

        mockMvc.perform(get("/todos")
                        .with(user(email).roles("USER"))
                        .param("from_date", "2026-01-01")
                        .param("to_date", "2026-05-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"))
                .andExpect(jsonPath("$.message").value("할 일 조회 기간은 최대 93일까지만 선택할 수 있습니다."));
    }

    private Member createMember(String email) {
        Member member = new Member();
        member.setEmail(email);
        member.setName("todo-user");
        member.setPassword("encoded-password");
        member.setRoles(List.of("ROLE_USER"));
        return memberRepository.save(member);
    }

    private String uniqueEmail(String prefix) {
        return prefix + "-" + System.nanoTime() + "@test.com";
    }
}
