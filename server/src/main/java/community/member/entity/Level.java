package community.member.entity;

import lombok.Getter;
import lombok.Setter;
import net.minidev.json.annotate.JsonIgnore;
import org.hibernate.annotations.NotFound;
import org.hibernate.annotations.NotFoundAction;

import javax.persistence.*;

@Getter @Setter
@Entity
@Table(name = "LEVEL_TB") // 테이블명 예약어 회피
public class Level {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long levelId;
    @Column(name ="LEVEL_VALUE", columnDefinition = "integer default 1", nullable = false)
    private int level; // 회원의 레벨
    @Column(columnDefinition = "integer default 0", nullable = false)
    private int levelExp; //다음 레벨까지의 경험치 퍼센트 / exp가 DB예약어라서 levelExp로 변경하였음
    @Column(columnDefinition = "integer default 0", nullable = false)
    private int totalExp; // 현재 경험치 총량
    @Column(columnDefinition = "integer default 100", nullable = false)
    private int requiredExp; // 레벨업까지 필요한 경험치 총량
    private String userName; //회원 이름

    @JsonIgnore
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id")
    @NotFound(action = NotFoundAction.IGNORE)
    // 깨진 FK(삭제된 member_id)가 있어도 랭킹 조회가 500으로 실패하지 않도록 무시
    private Member member; // 1:1 매핑

    public Level() { //레벨테이블 생성시 초기값 설정
        this.level = 1;
        this.requiredExp = 100;
    }

    public Level(String name) {
        this.userName = name;
    }
}
