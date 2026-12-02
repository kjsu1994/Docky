package community.member.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.MemberPasswordHistory;
import community.member.repository.MemberPasswordHistoryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PasswordHistoryServiceTest {

    @Test
    void rejectsCurrentPasswordReuseBeforeHistoryLookup() {
        MemberPasswordHistoryRepository repository = mock(MemberPasswordHistoryRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        PasswordHistoryService service = new PasswordHistoryService(repository, passwordEncoder);
        when(passwordEncoder.matches("SamePassword1!", "current-hash")).thenReturn(true);

        assertThatThrownBy(() -> service.assertNotRecentlyUsed(7L, "SamePassword1!", "current-hash"))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.PASSWORD_RECENTLY_USED));

        verify(repository, never()).findByMemberIdOrderByCreatedAtDescPasswordHistoryIdDesc(any(), any());
    }

    @Test
    void rejectsRecentPasswordReuse() {
        MemberPasswordHistoryRepository repository = mock(MemberPasswordHistoryRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        PasswordHistoryService service = new PasswordHistoryService(repository, passwordEncoder);
        MemberPasswordHistory history = new MemberPasswordHistory(7L, "old-hash");
        when(repository.findByMemberIdOrderByCreatedAtDescPasswordHistoryIdDesc(eq(7L), any(Pageable.class)))
                .thenReturn(List.of(history));
        when(passwordEncoder.matches("OldPassword1!", "old-hash")).thenReturn(true);

        assertThatThrownBy(() -> service.assertNotRecentlyUsed(7L, "OldPassword1!", "current-hash"))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.PASSWORD_RECENTLY_USED));
    }

    @Test
    void recordingPasswordTrimsOlderHistoryEntries() {
        MemberPasswordHistoryRepository repository = mock(MemberPasswordHistoryRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        PasswordHistoryService service = new PasswordHistoryService(repository, passwordEncoder);
        List<MemberPasswordHistory> histories = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            histories.add(new MemberPasswordHistory(7L, "hash-" + i));
        }
        when(repository.findByMemberIdOrderByCreatedAtDescPasswordHistoryIdDesc(eq(7L), any(Pageable.class)))
                .thenReturn(histories);

        service.recordPassword(7L, "new-hash");

        verify(repository).save(any(MemberPasswordHistory.class));
        verify(repository).deleteAll(histories.subList(5, histories.size()));
    }
}
