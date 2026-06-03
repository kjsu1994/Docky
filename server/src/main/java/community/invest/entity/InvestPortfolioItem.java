package community.invest.entity;

import community.config.AuditingFields;
import community.member.entity.Member;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "invest_portfolio_item",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_invest_portfolio_member_symbol",
                        columnNames = {"member_id", "market", "symbol"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_invest_portfolio_member_modified",
                        columnList = "member_id, modifiedAt, item_id"
                )
        }
)
@SequenceGenerator(
        name = "invest_portfolio_item_seq_gen",
        sequenceName = "INVEST_PORTFOLIO_ITEM_SEQ",
        allocationSize = 1
)
public class InvestPortfolioItem extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "invest_portfolio_item_seq_gen")
    @Column(name = "item_id")
    private Long itemId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(nullable = false, length = 2)
    private String market;

    @Column(nullable = false, length = 20)
    private String symbol;

    @Column(name = "company_name", length = 120)
    private String companyName;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type", nullable = false, length = 20)
    private ItemType itemType = ItemType.WATCHLIST;

    @Column(precision = 24, scale = 8)
    private BigDecimal quantity;

    @Column(name = "average_price", precision = 24, scale = 8)
    private BigDecimal averagePrice;

    @Column(name = "planned_amount", precision = 24, scale = 4)
    private BigDecimal plannedAmount;

    @Column(name = "target_allocation_percent", precision = 9, scale = 4)
    private BigDecimal targetAllocationPercent;

    @Column(name = "risk_budget_percent", precision = 9, scale = 4)
    private BigDecimal riskBudgetPercent;

    @Column(name = "alert_above_price", precision = 24, scale = 8)
    private BigDecimal alertAbovePrice;

    @Column(name = "alert_below_price", precision = 24, scale = 8)
    private BigDecimal alertBelowPrice;

    @Column(length = 500)
    private String memo;

    public enum ItemType {
        WATCHLIST,
        HOLDING
    }
}
