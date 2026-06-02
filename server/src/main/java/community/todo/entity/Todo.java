package community.todo.entity;

import community.config.AuditingFields;
import community.member.entity.Member;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "todo_item",
        indexes = {
                @Index(
                        name = "idx_todo_item_member_due_state",
                        columnList = "member_id, due_date, status, createdAt, todo_id"
                )
        }
)
@SequenceGenerator(
        name = "todo_item_seq_gen",
        sequenceName = "TODO_ITEM_SEQ",
        allocationSize = 1
)
public class Todo extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "todo_item_seq_gen")
    @Column(name = "todo_id")
    private Long todoId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.TODO;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    // 완료 체크 시 가벼운 회고/기록 UX를 위해 완료 시각을 남긴다. Keep finished timestamp for history-oriented calendar UX.
    @Column(name = "completed_at")
    private java.time.LocalDateTime completedAt;

    public enum Status {
        TODO,
        DONE
    }

    public void markDone(java.time.LocalDateTime completedAt) {
        this.status = Status.DONE;
        this.completedAt = completedAt;
    }

    public void markTodo() {
        this.status = Status.TODO;
        this.completedAt = null;
    }
}
