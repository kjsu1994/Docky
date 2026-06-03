package community.invest.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestPortfolioDto;
import community.invest.entity.InvestPortfolioItem;
import community.invest.repository.InvestPortfolioItemRepository;
import community.member.entity.Member;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class InvestPortfolioService {

    static final int MAX_ITEMS_PER_MEMBER = 50;

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final String KIS_QUOTE_UNAVAILABLE_MESSAGE = "KIS quote is not configured; saved item current valuation is unavailable.";

    private final InvestPortfolioItemRepository investPortfolioItemRepository;
    private final MemberService memberService;
    private final KisInvestPriceService kisInvestPriceService;

    @Transactional(readOnly = true)
    public InvestPortfolioDto.PortfolioResponse getPortfolio() {
        Member member = memberService.loginMemberFindByToken();
        List<InvestPortfolioItem> savedItems = investPortfolioItemRepository
                .findByMemberMemberIdOrderByModifiedAtDescItemIdDesc(member.getMemberId());
        List<String> providerWarnings = new ArrayList<>();
        boolean quoteConfigured = kisInvestPriceService.isConfigured();
        if (!quoteConfigured && !savedItems.isEmpty()) {
            providerWarnings.add(KIS_QUOTE_UNAVAILABLE_MESSAGE);
        }

        List<ItemEvaluation> evaluations = savedItems.stream()
                .map(item -> evaluateItem(item, quoteConfigured, providerWarnings))
                .collect(Collectors.toList());
        BigDecimal totalCurrentValue = evaluations.stream()
                .map(evaluation -> evaluation.currentValue)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalCurrentValueResponse = totalCurrentValue.compareTo(BigDecimal.ZERO) > 0
                ? totalCurrentValue
                : null;
        if (totalCurrentValueResponse != null) {
            evaluations.forEach(evaluation -> applyCurrentAllocation(evaluation, totalCurrentValueResponse));
        }

        List<InvestPortfolioDto.Response> items = evaluations.stream()
                .map(evaluation -> toResponse(evaluation.item, evaluation))
                .collect(Collectors.toList());

        BigDecimal totalPlannedAmount = items.stream()
                .map(InvestPortfolioDto.Response::getPlannedAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalPositionCost = items.stream()
                .map(InvestPortfolioDto.Response::getPositionCost)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new InvestPortfolioDto.PortfolioResponse(
                items,
                items.size(),
                totalPlannedAmount,
                totalPositionCost,
                totalCurrentValueResponse,
                providerWarnings
        );
    }

    public InvestPortfolioDto.Response saveItem(InvestPortfolioDto.Post requestBody) {
        Member member = memberService.loginMemberFindByToken();
        String market = normalizeMarket(requestBody.getMarket());
        String symbol = normalizeSymbol(requestBody.getSymbol());

        InvestPortfolioItem item = investPortfolioItemRepository
                .findByMemberMemberIdAndMarketAndSymbol(member.getMemberId(), market, symbol)
                .orElseGet(() -> newItem(member, market, symbol));

        applyPost(item, requestBody);
        return toResponse(investPortfolioItemRepository.save(item));
    }

    public InvestPortfolioDto.Response updateItem(Long itemId, InvestPortfolioDto.Patch requestBody) {
        InvestPortfolioItem item = findOwnedItem(itemId);
        applyPatch(item, requestBody);
        return toResponse(item);
    }

    public void deleteItem(Long itemId) {
        InvestPortfolioItem item = findOwnedItem(itemId);
        investPortfolioItemRepository.delete(item);
    }

    private InvestPortfolioItem newItem(Member member, String market, String symbol) {
        long count = investPortfolioItemRepository.countByMemberMemberId(member.getMemberId());
        if (count >= MAX_ITEMS_PER_MEMBER) {
            throw new BusinessLogicException(
                    ExceptionCode.INVALID_INPUT_VALUE,
                    "저장 가능한 투자 후보는 최대 " + MAX_ITEMS_PER_MEMBER + "개입니다."
            );
        }
        InvestPortfolioItem item = new InvestPortfolioItem();
        item.setMember(member);
        item.setMarket(market);
        item.setSymbol(symbol);
        return item;
    }

    private InvestPortfolioItem findOwnedItem(Long itemId) {
        Member member = memberService.loginMemberFindByToken();
        return investPortfolioItemRepository.findByItemIdAndMemberMemberId(itemId, member.getMemberId())
                .orElseThrow(() -> new BusinessLogicException(
                        ExceptionCode.INVEST_DATA_NOT_FOUND,
                        "저장한 투자 후보를 찾을 수 없습니다."
                ));
    }

    private void applyPost(InvestPortfolioItem item, InvestPortfolioDto.Post requestBody) {
        item.setCompanyName(normalizeOptionalText(requestBody.getCompanyName(), 120));
        item.setItemType(requestBody.getItemType() == null ? InvestPortfolioItem.ItemType.WATCHLIST : requestBody.getItemType());
        item.setQuantity(requestBody.getQuantity());
        item.setAveragePrice(requestBody.getAveragePrice());
        item.setPlannedAmount(requestBody.getPlannedAmount());
        item.setTargetAllocationPercent(requestBody.getTargetAllocationPercent());
        item.setRiskBudgetPercent(requestBody.getRiskBudgetPercent());
        item.setAlertAbovePrice(requestBody.getAlertAbovePrice());
        item.setAlertBelowPrice(requestBody.getAlertBelowPrice());
        item.setMemo(normalizeOptionalText(requestBody.getMemo(), 500));
    }

    private void applyPatch(InvestPortfolioItem item, InvestPortfolioDto.Patch requestBody) {
        if (requestBody.getCompanyName() != null) {
            item.setCompanyName(normalizeOptionalText(requestBody.getCompanyName(), 120));
        }
        if (requestBody.getItemType() != null) {
            item.setItemType(requestBody.getItemType());
        }
        if (requestBody.getQuantity() != null) {
            item.setQuantity(requestBody.getQuantity());
        }
        if (requestBody.getAveragePrice() != null) {
            item.setAveragePrice(requestBody.getAveragePrice());
        }
        if (requestBody.getPlannedAmount() != null) {
            item.setPlannedAmount(requestBody.getPlannedAmount());
        }
        if (requestBody.getTargetAllocationPercent() != null) {
            item.setTargetAllocationPercent(requestBody.getTargetAllocationPercent());
        }
        if (requestBody.getRiskBudgetPercent() != null) {
            item.setRiskBudgetPercent(requestBody.getRiskBudgetPercent());
        }
        if (requestBody.getAlertAbovePrice() != null) {
            item.setAlertAbovePrice(requestBody.getAlertAbovePrice());
        }
        if (requestBody.getAlertBelowPrice() != null) {
            item.setAlertBelowPrice(requestBody.getAlertBelowPrice());
        }
        if (requestBody.getMemo() != null) {
            item.setMemo(normalizeOptionalText(requestBody.getMemo(), 500));
        }
    }

    private InvestPortfolioDto.Response toResponse(InvestPortfolioItem item) {
        List<String> ignoredWarnings = new ArrayList<>();
        return toResponse(item, evaluateItem(item, kisInvestPriceService.isConfigured(), ignoredWarnings));
    }

    private InvestPortfolioDto.Response toResponse(InvestPortfolioItem item, ItemEvaluation evaluation) {
        BigDecimal positionCost = calculatePositionCost(item.getQuantity(), item.getAveragePrice());
        BigDecimal riskBudgetAmount = calculateRiskBudgetAmount(item.getPlannedAmount(), item.getRiskBudgetPercent());
        return new InvestPortfolioDto.Response(
                item.getItemId(),
                item.getMarket(),
                item.getSymbol(),
                item.getCompanyName(),
                item.getItemType(),
                item.getQuantity(),
                item.getAveragePrice(),
                item.getPlannedAmount(),
                item.getTargetAllocationPercent(),
                item.getRiskBudgetPercent(),
                item.getAlertAbovePrice(),
                item.getAlertBelowPrice(),
                item.getMemo(),
                positionCost,
                riskBudgetAmount,
                evaluation.currentPrice,
                evaluation.currentChangePercent,
                evaluation.currentValue,
                evaluation.unrealizedPnl,
                evaluation.unrealizedPnlPercent,
                evaluation.currentAllocationPercent,
                evaluation.alertStatus,
                evaluation.alertMessages,
                evaluation.quoteProvider,
                evaluation.quoteAsOfDate,
                item.getCreatedAt(),
                item.getModifiedAt()
        );
    }

    private ItemEvaluation evaluateItem(InvestPortfolioItem item, boolean quoteConfigured, List<String> providerWarnings) {
        ItemEvaluation evaluation = new ItemEvaluation(item);
        if (!quoteConfigured) {
            markUnavailable(evaluation, KIS_QUOTE_UNAVAILABLE_MESSAGE);
            return evaluation;
        }

        InvestAssistantDto.PriceSnapshot snapshot;
        try {
            snapshot = kisInvestPriceService.getPriceSnapshot(InvestMarket.valueOf(item.getMarket()), item.getSymbol());
        } catch (RuntimeException exception) {
            String warning = item.getMarket() + " " + item.getSymbol() + " quote is unavailable.";
            providerWarnings.add(warning);
            markUnavailable(evaluation, warning);
            return evaluation;
        }

        if (snapshot == null || !isPositive(snapshot.getPrice())) {
            String warning = item.getMarket() + " " + item.getSymbol() + " quote is unavailable.";
            providerWarnings.add(warning);
            markUnavailable(evaluation, warning);
            return evaluation;
        }

        evaluation.currentPrice = snapshot.getPrice();
        evaluation.currentChangePercent = snapshot.getChangePercent();
        evaluation.quoteProvider = snapshot.getSource();
        evaluation.quoteAsOfDate = snapshot.getAsOfDate();
        if (isPositive(item.getQuantity())) {
            evaluation.currentValue = item.getQuantity().multiply(snapshot.getPrice()).setScale(4, RoundingMode.HALF_UP);
            BigDecimal positionCost = calculatePositionCost(item.getQuantity(), item.getAveragePrice());
            if (isPositive(positionCost)) {
                evaluation.unrealizedPnl = evaluation.currentValue.subtract(positionCost).setScale(4, RoundingMode.HALF_UP);
                evaluation.unrealizedPnlPercent = evaluation.unrealizedPnl
                        .multiply(ONE_HUNDRED)
                        .divide(positionCost, 4, RoundingMode.HALF_UP);
            }
        }
        applyAlertStatus(evaluation, item, snapshot.getPrice());
        return evaluation;
    }

    private void applyCurrentAllocation(ItemEvaluation evaluation, BigDecimal totalCurrentValue) {
        if (isPositive(evaluation.currentValue) && isPositive(totalCurrentValue)) {
            evaluation.currentAllocationPercent = evaluation.currentValue
                    .multiply(ONE_HUNDRED)
                    .divide(totalCurrentValue, 4, RoundingMode.HALF_UP);
        }
    }

    private void applyAlertStatus(ItemEvaluation evaluation, InvestPortfolioItem item, BigDecimal currentPrice) {
        boolean hasAlert = false;
        boolean triggered = false;
        if (isPositive(item.getAlertAbovePrice())) {
            hasAlert = true;
            if (currentPrice.compareTo(item.getAlertAbovePrice()) >= 0) {
                triggered = true;
                evaluation.alertMessages.add("ALERT_ABOVE_TRIGGERED");
            }
        }
        if (isPositive(item.getAlertBelowPrice())) {
            hasAlert = true;
            if (currentPrice.compareTo(item.getAlertBelowPrice()) <= 0) {
                triggered = true;
                evaluation.alertMessages.add("ALERT_BELOW_TRIGGERED");
            }
        }

        if (triggered) {
            evaluation.alertStatus = "TRIGGERED";
            return;
        }
        evaluation.alertStatus = "CLEAR";
        evaluation.alertMessages.add(hasAlert
                ? "ALERT_CLEAR"
                : "ALERT_NOT_SET");
    }

    private void markUnavailable(ItemEvaluation evaluation, String message) {
        evaluation.alertStatus = "UNAVAILABLE";
        evaluation.alertMessages.add(message);
    }

    private boolean isPositive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    private BigDecimal calculatePositionCost(BigDecimal quantity, BigDecimal averagePrice) {
        if (quantity == null || averagePrice == null) {
            return null;
        }
        return quantity.multiply(averagePrice).setScale(4, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateRiskBudgetAmount(BigDecimal plannedAmount, BigDecimal riskBudgetPercent) {
        if (plannedAmount == null || riskBudgetPercent == null) {
            return null;
        }
        return plannedAmount.multiply(riskBudgetPercent).divide(ONE_HUNDRED, 4, RoundingMode.HALF_UP);
    }

    private String normalizeMarket(String rawMarket) {
        if (!StringUtils.hasText(rawMarket)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "시장을 선택해 주세요.");
        }
        String market = rawMarket.trim().toUpperCase(Locale.ROOT);
        if (!"KR".equals(market) && !"US".equals(market)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "market은 KR 또는 US여야 합니다.");
        }
        return market;
    }

    private String normalizeSymbol(String rawSymbol) {
        if (!StringUtils.hasText(rawSymbol)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "종목코드를 입력해 주세요.");
        }
        String symbol = rawSymbol.trim().toUpperCase(Locale.ROOT);
        if (symbol.length() > 20) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "종목코드는 20자 이하로 입력해 주세요.");
        }
        return symbol;
    }

    private String normalizeOptionalText(String rawValue, int maxLength) {
        if (rawValue == null) {
            return null;
        }
        String value = rawValue.trim().replaceAll("\\s+", " ");
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() > maxLength) {
            return value.substring(0, maxLength);
        }
        return value;
    }

    private static class ItemEvaluation {
        private final InvestPortfolioItem item;
        private BigDecimal currentPrice;
        private BigDecimal currentChangePercent;
        private BigDecimal currentValue;
        private BigDecimal unrealizedPnl;
        private BigDecimal unrealizedPnlPercent;
        private BigDecimal currentAllocationPercent;
        private String alertStatus = "UNAVAILABLE";
        private List<String> alertMessages = new ArrayList<>();
        private String quoteProvider;
        private String quoteAsOfDate;

        private ItemEvaluation(InvestPortfolioItem item) {
            this.item = item;
        }
    }
}
