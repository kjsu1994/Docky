package community.member.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.MemberPasswordHistory;
import community.member.repository.MemberPasswordHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@Transactional
@RequiredArgsConstructor
public class PasswordHistoryService {
    private static final int HISTORY_CHECK_LIMIT = 5;
    private static final int HISTORY_KEEP_LIMIT = 5;

    private final MemberPasswordHistoryRepository passwordHistoryRepository;
    private final PasswordEncoder passwordEncoder;

    public void assertNotRecentlyUsed(Long memberId, String rawPassword) {
        assertNotRecentlyUsed(memberId, rawPassword, null);
    }

    public void assertNotRecentlyUsed(Long memberId, String rawPassword, String currentPasswordHash) {
        if (memberId == null || !StringUtils.hasText(rawPassword)) {
            return;
        }
        if (StringUtils.hasText(currentPasswordHash) && passwordEncoder.matches(rawPassword, currentPasswordHash)) {
            throw new BusinessLogicException(ExceptionCode.PASSWORD_RECENTLY_USED);
        }
        List<MemberPasswordHistory> histories = passwordHistoryRepository
                .findByMemberIdOrderByCreatedAtDescPasswordHistoryIdDesc(
                        memberId,
                        PageRequest.of(0, HISTORY_CHECK_LIMIT)
                );
        boolean reused = histories.stream()
                .anyMatch(history -> passwordEncoder.matches(rawPassword, history.getPasswordHash()));
        if (reused) {
            throw new BusinessLogicException(ExceptionCode.PASSWORD_RECENTLY_USED);
        }
    }

    public void recordPassword(Long memberId, String encodedPassword) {
        if (memberId == null || !StringUtils.hasText(encodedPassword)) {
            return;
        }
        passwordHistoryRepository.save(new MemberPasswordHistory(memberId, encodedPassword));
        trimHistory(memberId);
    }

    private void trimHistory(Long memberId) {
        List<MemberPasswordHistory> histories = passwordHistoryRepository
                .findByMemberIdOrderByCreatedAtDescPasswordHistoryIdDesc(
                        memberId,
                        PageRequest.of(0, HISTORY_KEEP_LIMIT + 20)
                );
        if (histories.size() <= HISTORY_KEEP_LIMIT) {
            return;
        }
        passwordHistoryRepository.deleteAll(histories.subList(HISTORY_KEEP_LIMIT, histories.size()));
    }
}
