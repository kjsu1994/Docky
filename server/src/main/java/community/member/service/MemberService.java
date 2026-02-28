package community.member.service;

import community.auth.jwt.JwtTokenizer;
import community.auth.utils.CustomAuthorityUtils;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Level;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.utils.CustomBeanUtils;
import lombok.RequiredArgsConstructor;
import lombok.ToString;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Service
@Transactional
@ToString
@RequiredArgsConstructor
public class MemberService {
    private static final String WITHDRAW_REAUTH_PREFIX = "withdraw:reauth:";

    private final MemberRepository memberRepository;
    private final CustomBeanUtils customBeanUtils;
    private final CustomAuthorityUtils authorityUtils;
    private final JwtTokenizer jwtTokenizer;
    private final PasswordEncoder passwordEncoder;
    private final RedisTemplate<String, String> redisTemplate;
    private final SignupVerificationService signupVerificationService;

    public Member createMember(Member member){
        Optional<Member> existingMember = memberRepository.findByEmail(member.getEmail());
        if (existingMember.isPresent()) {
            Member foundMember = existingMember.get();
            if (foundMember.getMemberStatus() == Member.MemberStatus.MEMBER_QUIT) {
                signupVerificationService.assertVerifiedEmailForSignup(member.getEmail());
                Member reactivatedMember = reactivateQuitMember(foundMember, member);
                signupVerificationService.consumeVerifiedEmail(member.getEmail());
                return reactivatedMember;
            }
            throw new BusinessLogicException(ExceptionCode.MEMBER_EXISTS);
        }
        signupVerificationService.assertVerifiedEmailForSignup(member.getEmail());
        Member createdMember = registerNewMember(member);
        signupVerificationService.consumeVerifiedEmail(member.getEmail());
        return createdMember;
    }

    private Member registerNewMember(Member member) {
        String password=member.getPassword();
        String encryptedPassword=passwordEncoder.encode(password);
        member.setPassword(encryptedPassword);
        member.setAuthProvider(Member.AuthProvider.LOCAL);
        List<String> roles=authorityUtils.createRoles(member.getEmail());
        member.setRoles(new ArrayList<>(roles));
        Member savedMember = memberRepository.save(member);

        // ???뉖낵??㉱???β돦裕뉐퐲?
        Level level = new Level(); // ????????諛댁뎽??濡?듆 ???뉖낵???逾??곕뾼??嶺뚮씭??キ??
        level.setMember(savedMember); // ???뉖낵 - ??諛댁뎽???щ뤂?????逾????⑤슡??
        level.setUserName(savedMember.getName()); // ???????藥???⑤슡??
        member.setLevel(level); // ???뉖낵 - ????????逾????⑤슡??

        return savedMember;
    }

    private Member reactivateQuitMember(Member quitMember, Member requestMember) {
        // ??딅닚 ?④쑴???????? row ??源???????怨밴묶 癰귣벀?꾣에?筌ｌ꼶??/ Reactivate existing row to preserve history and avoid FK issues.
        quitMember.setMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
        quitMember.setName(requestMember.getName());
        quitMember.setPhone(requestMember.getPhone());
        quitMember.setAddress(requestMember.getAddress());
        quitMember.setAuthProvider(Member.AuthProvider.LOCAL);

        String rawPassword = requestMember.getPassword();
        if (rawPassword != null && !rawPassword.isBlank()) {
            quitMember.setPassword(passwordEncoder.encode(rawPassword));
        }

        List<String> roles = authorityUtils.createRoles(quitMember.getEmail());
        quitMember.setRoles(new ArrayList<>(roles));
        return memberRepository.save(quitMember);
    }

    public Member updateMember(Member member){
        Member findMember = findVerifiedMember(member.getMemberId());
    
        /*?????뺢퀡????곌떠???/
        String password=member.getPassword();
        String encryptedPassword=passwordEncoder.encode(password);
        member.setPassword(encryptedPassword);

        /*??怨쀫틮???????*/
        Optional.of(findMember.getBoardCount()).ifPresent(member::setBoardCount);
        Optional.of(findMember.getTreeCount()).ifPresent(member::setTreeCount);
        Optional.of(findMember.getPoint()).ifPresent(member::setPoint);
        Optional.of(findMember.getCommentCount()).ifPresent(member::setCommentCount);

        Member updatedMember = (Member) customBeanUtils.copyNonNullProperties(member, findMember); //dto -> member


        return findMember;
    }

    public void deleteMember(){
        Member findMember=loginMemberFindByToken();
        if (findMember.getMemberStatus() == Member.MemberStatus.MEMBER_QUIT) {
            return;
        }
        if (findMember.getAuthProvider() == Member.AuthProvider.GOOGLE) {
            String key = withdrawReauthKey(findMember.getMemberId());
            Boolean reauthGranted = redisTemplate.hasKey(key);
            if (!Boolean.TRUE.equals(reauthGranted)) {
                throw new BusinessLogicException(ExceptionCode.ACCOUNT_REAUTH_REQUIRED);
            }
            redisTemplate.delete(key);
        }
        findMember.setMemberStatus(Member.MemberStatus.MEMBER_QUIT);
    }

    public void grantWithdrawReauth(long memberId) {
        redisTemplate.opsForValue().set(withdrawReauthKey(memberId), "1", 5, TimeUnit.MINUTES);
    }

    private String withdrawReauthKey(long memberId) {
        return WITHDRAW_REAUTH_PREFIX + memberId;
    }

    public Member findMember(long memberId) {
        return findVerifiedMember(memberId);
    }

    public Member findVerifiedMember(long memberId) {
        Optional<Member> optionalMember=
                memberRepository.findById(memberId);
        Member findMember=
                optionalMember.orElseThrow(()->
                        new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));
        return findMember;
    }
    //260110 ??瑜곸젧 public -> private
    private Member findVerifiedEmail(String email) {
        Optional<Member> findMember = memberRepository.findByEmail(email);
        return findMember.orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND)); //?띠룆?????깅さ嶺?Member?洹먮뿪????怨몃さ嶺????깅뇶?洹먮뿪??
    }

    public Page<Member> findMembers(String keyword, Pageable pageable) {
        if (keyword != null && !keyword.isEmpty()) {
            return memberRepository.findByNameContainingOrEmailContaining(keyword, keyword, pageable);
        }
        return memberRepository.findAll(pageable);
    }

    private void verifyExistsEmail(String email){
        Optional<Member> member= memberRepository.findByEmail(email);
        if(member.isPresent())
            throw new BusinessLogicException(ExceptionCode.MEMBER_EXISTS);
    }

    public boolean isEmailAvailable(String email) {
        Optional<Member> member = memberRepository.findByEmail(email);
        if (member.isEmpty()) {
            return true;
        }
        return member.get().getMemberStatus() == Member.MemberStatus.MEMBER_QUIT;
    }

    /*?????熬곣뫕???筌먲퐢沅???瑜곷턄嶺뚯솘?*/
    public Page<Member> memberPage(Pageable pageable){
      return memberRepository.findAll(pageable);
    }

    /* ??濡듼궗臾얏?
     1???熬????異??300????筌뤾쑬??嶺뚢뼰紐욤?*/
    public Member donateTree(){
        Member member = loginMemberFindByToken();

        if(member.getPoint() >= 300) { // 300???????怨대쭜???롪퍔???彛????덈뺄
            member.setPoint(member.getPoint() - 300);
            member.setTreeCount(member.getTreeCount() + 1);
            memberRepository.save(member);
        }
        return member;
    }

    // 토큰값으로 로그인 회원 조회 / Resolve logged-in member from SecurityContext token principal.
    public Member loginMemberFindByToken(){
        String loginEmail = SecurityContextHolder.getContext().getAuthentication().getName();
        Member member = findVerifiedEmail(loginEmail);
        verifyActiveMember(member);
        return member;
    }

    private void verifyActiveMember(Member member) {
        if (member.getMemberStatus() == Member.MemberStatus.MEMBER_QUIT) {
            throw new BusinessLogicException(ExceptionCode.ACCOUNT_DISABLED);
        }
    }
}

