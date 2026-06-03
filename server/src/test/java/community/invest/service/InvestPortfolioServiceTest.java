package community.invest.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestPortfolioDto;
import community.invest.entity.InvestPortfolioItem;
import community.invest.repository.InvestPortfolioItemRepository;
import community.member.entity.Member;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InvestPortfolioServiceTest {

    @Test
    void saveItemCreatesWatchlistItemWithRiskBudgetSnapshot() {
        InvestPortfolioItemRepository repository = mock(InvestPortfolioItemRepository.class);
        MemberService memberService = memberServiceWithLoginMember();
        InvestPortfolioService service = new InvestPortfolioService(repository, memberService, unconfiguredPriceService());
        when(repository.findByMemberMemberIdAndMarketAndSymbol(7L, "KR", "005930")).thenReturn(Optional.empty());
        when(repository.countByMemberMemberId(7L)).thenReturn(0L);
        when(repository.save(any(InvestPortfolioItem.class))).thenAnswer(invocation -> {
            InvestPortfolioItem item = invocation.getArgument(0);
            item.setItemId(11L);
            ReflectionTestUtils.setField(item, "createdAt", LocalDateTime.of(2026, 6, 3, 10, 0));
            ReflectionTestUtils.setField(item, "modifiedAt", LocalDateTime.of(2026, 6, 3, 10, 0));
            return item;
        });

        InvestPortfolioDto.Response response = service.saveItem(post("KR", "005930"));

        assertThat(response.getItemId()).isEqualTo(11L);
        assertThat(response.getMarket()).isEqualTo("KR");
        assertThat(response.getSymbol()).isEqualTo("005930");
        assertThat(response.getItemType()).isEqualTo(InvestPortfolioItem.ItemType.WATCHLIST);
        assertThat(response.getPlannedAmount()).isEqualByComparingTo("1000000");
        assertThat(response.getRiskBudgetAmount()).isEqualByComparingTo("10000.0000");

        ArgumentCaptor<InvestPortfolioItem> captor = ArgumentCaptor.forClass(InvestPortfolioItem.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getMember().getMemberId()).isEqualTo(7L);
        assertThat(captor.getValue().getCompanyName()).isEqualTo("삼성전자");
    }

    @Test
    void saveItemUpdatesExistingSymbolInsteadOfDuplicating() {
        InvestPortfolioItemRepository repository = mock(InvestPortfolioItemRepository.class);
        InvestPortfolioService service = new InvestPortfolioService(repository, memberServiceWithLoginMember(), unconfiguredPriceService());
        InvestPortfolioItem existing = item(9L, "KR", "005930");
        when(repository.findByMemberMemberIdAndMarketAndSymbol(7L, "KR", "005930")).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);

        InvestPortfolioDto.Response response = service.saveItem(post("KR", "005930"));

        assertThat(response.getItemId()).isEqualTo(9L);
        assertThat(existing.getPlannedAmount()).isEqualByComparingTo("1000000");
    }

    @Test
    void saveItemRejectsWhenMemberLimitReached() {
        InvestPortfolioItemRepository repository = mock(InvestPortfolioItemRepository.class);
        InvestPortfolioService service = new InvestPortfolioService(repository, memberServiceWithLoginMember(), unconfiguredPriceService());
        when(repository.findByMemberMemberIdAndMarketAndSymbol(7L, "US", "AAPL")).thenReturn(Optional.empty());
        when(repository.countByMemberMemberId(7L)).thenReturn((long) InvestPortfolioService.MAX_ITEMS_PER_MEMBER);

        assertThatThrownBy(() -> service.saveItem(post("US", "AAPL")))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
    }

    @Test
    void getPortfolioReturnsAggregateTotals() {
        InvestPortfolioItemRepository repository = mock(InvestPortfolioItemRepository.class);
        InvestPortfolioService service = new InvestPortfolioService(repository, memberServiceWithLoginMember(), unconfiguredPriceService());
        InvestPortfolioItem first = item(1L, "KR", "005930");
        first.setPlannedAmount(new BigDecimal("1000000"));
        first.setQuantity(new BigDecimal("10"));
        first.setAveragePrice(new BigDecimal("70000"));
        InvestPortfolioItem second = item(2L, "US", "AAPL");
        second.setPlannedAmount(new BigDecimal("500000"));
        second.setQuantity(new BigDecimal("2"));
        second.setAveragePrice(new BigDecimal("180"));
        when(repository.findByMemberMemberIdOrderByModifiedAtDescItemIdDesc(7L)).thenReturn(List.of(first, second));

        InvestPortfolioDto.PortfolioResponse response = service.getPortfolio();

        assertThat(response.getItemCount()).isEqualTo(2);
        assertThat(response.getTotalPlannedAmount()).isEqualByComparingTo("1500000");
        assertThat(response.getTotalPositionCost()).isEqualByComparingTo("700360.0000");
        assertThat(response.getTotalCurrentValue()).isNull();
        assertThat(response.getProviderWarnings()).contains("KIS quote is not configured; saved item current valuation is unavailable.");
        assertThat(response.getItems()).extracting(InvestPortfolioDto.Response::getAlertStatus)
                .containsOnly("UNAVAILABLE");
    }

    @Test
    void getPortfolioAddsCurrentEvaluationAndTriggeredAlert() {
        InvestPortfolioItemRepository repository = mock(InvestPortfolioItemRepository.class);
        KisInvestPriceService priceService = mock(KisInvestPriceService.class);
        InvestPortfolioService service = new InvestPortfolioService(repository, memberServiceWithLoginMember(), priceService);
        InvestPortfolioItem item = item(1L, "KR", "005930");
        item.setQuantity(new BigDecimal("10"));
        item.setAveragePrice(new BigDecimal("70000"));
        item.setAlertAbovePrice(new BigDecimal("75000"));
        when(repository.findByMemberMemberIdOrderByModifiedAtDescItemIdDesc(7L)).thenReturn(List.of(item));
        when(priceService.isConfigured()).thenReturn(true);
        when(priceService.getPriceSnapshot(InvestMarket.KR, "005930")).thenReturn(InvestAssistantDto.PriceSnapshot.builder()
                .source("KIS")
                .asOfDate("20260603")
                .price(new BigDecimal("76000"))
                .changePercent(new BigDecimal("1.25"))
                .build());

        InvestPortfolioDto.PortfolioResponse response = service.getPortfolio();

        InvestPortfolioDto.Response savedItem = response.getItems().get(0);
        assertThat(response.getTotalCurrentValue()).isEqualByComparingTo("760000.0000");
        assertThat(response.getProviderWarnings()).isEmpty();
        assertThat(savedItem.getCurrentPrice()).isEqualByComparingTo("76000");
        assertThat(savedItem.getCurrentChangePercent()).isEqualByComparingTo("1.25");
        assertThat(savedItem.getCurrentValue()).isEqualByComparingTo("760000.0000");
        assertThat(savedItem.getUnrealizedPnl()).isEqualByComparingTo("60000.0000");
        assertThat(savedItem.getUnrealizedPnlPercent()).isEqualByComparingTo("8.5714");
        assertThat(savedItem.getCurrentAllocationPercent()).isEqualByComparingTo("100.0000");
        assertThat(savedItem.getAlertStatus()).isEqualTo("TRIGGERED");
        assertThat(savedItem.getAlertMessages()).contains("ALERT_ABOVE_TRIGGERED");
        assertThat(savedItem.getQuoteProvider()).isEqualTo("KIS");
        assertThat(savedItem.getQuoteAsOfDate()).isEqualTo("20260603");
    }

    private InvestPortfolioDto.Post post(String market, String symbol) {
        InvestPortfolioDto.Post request = new InvestPortfolioDto.Post();
        request.setMarket(market);
        request.setSymbol(symbol);
        request.setCompanyName(" 삼성전자 ");
        request.setPlannedAmount(new BigDecimal("1000000"));
        request.setTargetAllocationPercent(new BigDecimal("10"));
        request.setRiskBudgetPercent(new BigDecimal("1"));
        return request;
    }

    private MemberService memberServiceWithLoginMember() {
        MemberService memberService = mock(MemberService.class);
        when(memberService.loginMemberFindByToken()).thenReturn(member(7L));
        return memberService;
    }

    private KisInvestPriceService unconfiguredPriceService() {
        KisInvestPriceService priceService = mock(KisInvestPriceService.class);
        when(priceService.isConfigured()).thenReturn(false);
        return priceService;
    }

    private Member member(long memberId) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setEmail("invest" + memberId + "@test.com");
        return member;
    }

    private InvestPortfolioItem item(long itemId, String market, String symbol) {
        InvestPortfolioItem item = new InvestPortfolioItem();
        item.setItemId(itemId);
        item.setMember(member(7L));
        item.setMarket(market);
        item.setSymbol(symbol);
        ReflectionTestUtils.setField(item, "createdAt", LocalDateTime.of(2026, 6, 3, 10, 0));
        ReflectionTestUtils.setField(item, "modifiedAt", LocalDateTime.of(2026, 6, 3, 10, 0).plusMinutes(itemId));
        return item;
    }
}
