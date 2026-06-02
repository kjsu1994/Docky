package community.member.service;

import community.member.dto.LevelDto;
import community.member.entity.Level;
import community.member.entity.LevelExperienceLedger;
import community.member.entity.Member;
import community.member.repository.LevelExperienceLedgerRepository;
import community.member.repository.LevelRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LevelServiceTest {

    private final LevelRepository levelRepository = mock(LevelRepository.class);
    private final LevelExperienceLedgerRepository ledgerRepository = mock(LevelExperienceLedgerRepository.class);
    private final LevelService levelService = new LevelService(levelRepository, ledgerRepository);

    @Test
    void getMyHistoryUsesStableNewestFirstLedgerQuery() {
        Pageable pageable = PageRequest.of(0, 50);
        LevelExperienceLedger ledger = new LevelExperienceLedger();
        ledger.setLedgerId(11L);
        ledger.setEventType(LevelExperienceLedger.ExperienceEventType.BOARD_CREATE);
        ledger.setBaseExp(10);
        ledger.setPenaltyExp(0);
        ledger.setGrantedExp(10);

        when(ledgerRepository.findByMemberMemberIdOrderByCreatedAtDescLedgerIdDesc(7L, pageable))
                .thenReturn(new PageImpl<>(List.of(ledger), pageable, 1));

        Page<LevelDto.HistoryResponse> history = levelService.getMyHistory(7L, pageable);

        assertThat(history.getContent()).hasSize(1);
        assertThat(history.getContent().get(0).getLedgerId()).isEqualTo(11L);
        verify(ledgerRepository).findByMemberMemberIdOrderByCreatedAtDescLedgerIdDesc(7L, pageable);
    }

    @Test
    void grantBoardCreationExpUsesStableLatestEventLookup() {
        Member member = new Member();
        member.setMemberId(7L);
        member.setName("tester");

        Level level = new Level();
        level.setMember(member);
        level.setUserName("tester");

        when(levelRepository.findByMemberMemberId(7L)).thenReturn(level);
        when(ledgerRepository.existsByMemberMemberIdAndEventKey(7L, "BOARD_CREATE:99"))
                .thenReturn(false);
        when(ledgerRepository.findFirstByMemberMemberIdAndEventTypeOrderByCreatedAtDescLedgerIdDesc(
                7L,
                LevelExperienceLedger.ExperienceEventType.BOARD_CREATE
        )).thenReturn(Optional.empty());
        when(ledgerRepository.sumGrantedExpByMemberId(7L)).thenReturn(10);

        levelService.grantBoardCreationExp(member, 99L);

        ArgumentCaptor<LevelExperienceLedger> ledgerCaptor = ArgumentCaptor.forClass(LevelExperienceLedger.class);
        verify(ledgerRepository).save(ledgerCaptor.capture());
        verify(ledgerRepository).findFirstByMemberMemberIdAndEventTypeOrderByCreatedAtDescLedgerIdDesc(
                7L,
                LevelExperienceLedger.ExperienceEventType.BOARD_CREATE
        );
        assertThat(ledgerCaptor.getValue().getEventKey()).isEqualTo("BOARD_CREATE:99");
        assertThat(ledgerCaptor.getValue().getGrantedExp()).isEqualTo(10);
        assertThat(level.getTotalExp()).isEqualTo(10);
    }
}
