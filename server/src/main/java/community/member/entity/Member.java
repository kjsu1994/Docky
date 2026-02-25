package community.member.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import community.board.entity.Board;
import community.board.entity.UploadFile;
import community.comment.entity.Comment;
import community.config.AuditingFields;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.springframework.stereotype.Service;

import javax.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import javax.persistence.GeneratedValue;
import javax.persistence.Id;
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "member")
@ToString(callSuper = true)
public class Member extends AuditingFields {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long memberId;
    @Enumerated(value = EnumType.STRING)
    @Column(length = 20, nullable = false)
    private MemberStatus memberStatus = MemberStatus.MEMBER_ACTIVE;
    @Column
    private String name;
    @Column
    private String email;
    @Column
    private String phone;
    @Column(length = 200)
    private String address;
    @Column
    String password;
//    private String likeStatus;
    String profileUrl;

    @Enumerated(value = EnumType.STRING)
    @Column(length = 20, nullable = false)
    private AuthProvider authProvider = AuthProvider.LOCAL;

    @Column(columnDefinition = "integer default 0", nullable = false)
    private int point;
    @Column(columnDefinition = "integer default 0", nullable = false)
    private int treeCount;
    @Column(columnDefinition = "integer default 0", nullable = false)
    private int boardCount;
    @Column(columnDefinition = "integer default 0", nullable = false)
    private int commentCount;
    @OneToMany(mappedBy = "member", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore //26.02.12 ????瑗띰┼?Ｂ蹂?덫????좊즵獒뺣돀??
    private List<Board> boards = new ArrayList<>();

    @OneToMany(mappedBy = "member", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore //26.02.12 ????瑗띰┼?Ｂ蹂?덫????좊즵獒뺣돀??
    private List<Comment> comments = new ArrayList<>();

    @JsonIgnore // ????瑗띰┼?Ｂ蹂?덫???袁⑸젻泳?
    @OneToOne(cascade = CascadeType.ALL, orphanRemoval = true) //??筌뤾쑨???낆뒩??곷뎨?????곕럡????곕쿊 ???굿??
    @JoinColumn(name = "level_id")
    private Level level;

    public Member(String email, String name, String phone, String password){
        this.email=email;
        this.name=name;
        this.phone=phone;
        this.password=password;
    }

    public enum MemberStatus{
        MEMBER_ACTIVE("활동중"),
        MEMBER_QUIT("회원탈퇴");

        @Getter
        private String status;

        MemberStatus(String status){
            this.status=status;
        }
    }
    public enum AuthProvider {
        LOCAL,
        GOOGLE
    }

    @ElementCollection(fetch = FetchType.EAGER)
    private List<String> roles = new ArrayList<>();
}
