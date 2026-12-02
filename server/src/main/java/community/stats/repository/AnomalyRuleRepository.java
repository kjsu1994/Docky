package community.stats.repository;

import community.stats.entity.AnomalyRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AnomalyRuleRepository extends JpaRepository<AnomalyRule, Long> {
    Optional<AnomalyRule> findByMetric(String metric);
    List<AnomalyRule> findAllByOrderByMetricAsc();
}
