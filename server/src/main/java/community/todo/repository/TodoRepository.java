package community.todo.repository;

import community.todo.entity.Todo;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TodoRepository extends JpaRepository<Todo, Long> {

    Optional<Todo> findByTodoIdAndMemberMemberId(Long todoId, Long memberId);

    @Query("select t from Todo t " +
            "where t.member.memberId = :memberId " +
            "and t.dueDate between :fromDate and :toDate " +
            "order by t.dueDate asc, " +
            "case when t.status = :activeStatus then 0 else 1 end asc, " +
            "t.createdAt asc, " +
            "t.todoId asc")
    List<Todo> findRangeByMemberId(@Param("memberId") Long memberId,
                                   @Param("fromDate") LocalDate fromDate,
                                   @Param("toDate") LocalDate toDate,
                                   @Param("activeStatus") Todo.Status activeStatus,
                                   Pageable pageable);
}
