package community.invest.repository;

import community.invest.entity.InvestPortfolioItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InvestPortfolioItemRepository extends JpaRepository<InvestPortfolioItem, Long> {

    long countByMemberMemberId(Long memberId);

    List<InvestPortfolioItem> findByMemberMemberIdOrderByModifiedAtDescItemIdDesc(Long memberId);

    Optional<InvestPortfolioItem> findByItemIdAndMemberMemberId(Long itemId, Long memberId);

    Optional<InvestPortfolioItem> findByMemberMemberIdAndMarketAndSymbol(Long memberId, String market, String symbol);
}
