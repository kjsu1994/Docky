package community.member.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import community.board.entity.Board;
import community.comment.entity.Comment;
import community.config.AuditingFields;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.ElementCollection;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.OneToMany;
import javax.persistence.OneToOne;
import javax.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "member")
@ToString(callSuper = true)
public class Member extends AuditingFields {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "member_id")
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

    @Column(nullable = false)
    private boolean passwordResetRequired;

    @Column
    private LocalDateTime temporaryPasswordExpiresAt;

    @Column
    private LocalDateTime credentialsInvalidatedAt;

    String profileUrl;

    @Enumerated(value = EnumType.STRING)
    @Column(length = 20, nullable = false)
    private AuthProvider authProvider = AuthProvider.LOCAL;

    @Column(columnDefinition = "number default 0", nullable = false)
    private int point;

    @Column(columnDefinition = "number default 0", nullable = false)
    private int boardCount;

    @Column(columnDefinition = "number default 0", nullable = false)
    private int commentCount;

    @OneToMany(mappedBy = "member", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore
    @ToString.Exclude
    private List<Board> boards = new ArrayList<>();

    @OneToMany(mappedBy = "member", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore
    @ToString.Exclude
    private List<Comment> comments = new ArrayList<>();

    @JsonIgnore
    @ToString.Exclude
    @OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "level_id")
    private Level level;

    public Member(String email, String name, String phone, String password) {
        this.email = email;
        this.name = name;
        this.phone = phone;
        this.password = password;
    }

    public enum MemberStatus {
        MEMBER_ACTIVE("활동중"),
        MEMBER_QUIT("회원탈퇴");

        @Getter
        private final String status;

        MemberStatus(String status) {
            this.status = status;
        }
    }

    public enum AuthProvider {
        LOCAL,
        GOOGLE,
        NAVER
    }

    @ElementCollection(fetch = FetchType.EAGER)
    private List<String> roles = new ArrayList<>();
}
