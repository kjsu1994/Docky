package community.member.entity;

import lombok.Getter;
import lombok.Setter;
import net.minidev.json.annotate.JsonIgnore;
import org.hibernate.annotations.NotFound;
import org.hibernate.annotations.NotFoundAction;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.JoinColumn;
import javax.persistence.OneToOne;
import javax.persistence.Table;

@Getter
@Setter
@Entity
@Table(
        name = "LEVEL_TB",
        indexes = {
                @Index(name = "idx_level_total_rank", columnList = "totalExp, LEVEL_VALUE, level_id")
        }
)
public class Level {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "level_id")
    private Long levelId;

    @Column(name = "LEVEL_VALUE", columnDefinition = "integer default 1", nullable = false)
    private int level;

    @Column(columnDefinition = "integer default 0", nullable = false)
    private int levelExp;

    @Column(columnDefinition = "integer default 0", nullable = false)
    private int totalExp;

    @Column(columnDefinition = "integer default 100", nullable = false)
    private int requiredExp;

    private String userName;

    @JsonIgnore
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id")
    @NotFound(action = NotFoundAction.IGNORE)
    private Member member;

    public Level() {
        this.level = 1;
        this.requiredExp = 100;
    }

    public Level(String name) {
        this.userName = name;
    }
}
