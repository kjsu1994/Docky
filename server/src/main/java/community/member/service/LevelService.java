package community.member.service;

import community.member.entity.Level;
import community.member.entity.Member;
import community.member.repository.LevelRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import javax.transaction.Transactional;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

@RequiredArgsConstructor
@Transactional
@Service
public class LevelService {
    private final LevelRepository levelRepository;

    /*회원 레벨*/
    public Level memberlevel(Member member) {
        Level level = findLevel(member.getMemberId()); //회원 레벨정보 가져오기
        if(level.getUserName() != member.getName()) {
            level.setUserName(member.getName()); //회원이름이 수정되었을때 반영
        }
        gainExperience(member, level); // 경험치 정보 업데이트

        int myLevel = level.getLevel();


        /*만렙은 20
        레벨업을 할때마다 필요 경험치량이 늘어난다.*/
        if ((myLevel < 20) && (level.getTotalExp() >= level.getRequiredExp())) { //다음 레벨까지의 필요경험치 달성시
            level.setLevel(myLevel + 1);//레벨업
            level.setRequiredExp(level.getRequiredExp() + (level.getLevel() * 20 + 100)); // 다음레벨에 필요한 경험치 총량상승
            setLevelExp(level); //경험치% 설정 및 저장
        } else if (myLevel < 20) { //다음 레벨까지의 필요경험치 미달
            setLevelExp(level);
        } else { //만렙 달성시
            level.setLevelExp(0);
        }
        return level;
    }

    /* 경험치 % 계산 */
    public void setLevelExp(Level level) {
        double totalExp = level.getTotalExp();
        double requiredExp = level.getRequiredExp();
        double preRequiredExp = (requiredExp - ((level.getLevel()) * 20 + 100)); //이전 경험치요구량
        double exp = ((totalExp - preRequiredExp) / (requiredExp - preRequiredExp)) * 100;
        if (level.getLevel() == 1) { // 레벨 1일때
            level.setLevelExp((int)totalExp);
        } else {
            level.setLevelExp((int) exp);
        }
    }

    public void setLevelOneExp(Level level) {
        double totalExp = level.getTotalExp();
        double requiredExp = level.getRequiredExp();
        double exp = (totalExp / requiredExp) * 100; //현재 레벨의 경험치% 계산 어떻게할지 생각해야함
        level.setLevelExp((int) exp);
    }

    /*경험치 획득*/
    public void gainExperience(Member member, Level level) {
        // 게시글은 경험치 10, 댓글은 경험치 3을 부여한다.
        level.setTotalExp((member.getBoardCount() * 10) + member.getCommentCount() * 3);
    }

    public Level findLevel(long memberId) {
        return levelRepository.findByMemberMemberId(memberId); //해당 회원에 대한 레벨정보 가져오기
    }

    /*레벨 랭킹*/
    public Page<Level> levelRanks(Pageable pageable) {
        // DB 정렬 이슈를 피하기 위해 조회 후 자바에서 랭킹 정렬을 고정 적용
        List<Level> levels = levelRepository.findAll();
        levels.sort(
                Comparator.comparingInt(Level::getTotalExp).reversed()
                        .thenComparing(Comparator.comparingInt(Level::getLevel).reversed())
                        .thenComparing(Comparator.comparing(Level::getLevelId, Comparator.nullsLast(Comparator.reverseOrder())))
        );

        // Pageable(page, size)에 맞춰 메모리 페이징 처리
        int start = (int) pageable.getOffset();
        int end = Math.min(start + pageable.getPageSize(), levels.size());
        if (start >= levels.size()) {
            return new PageImpl<>(Collections.emptyList(), pageable, levels.size());
        }
        return new PageImpl<>(levels.subList(start, end), pageable, levels.size());
    }
}
