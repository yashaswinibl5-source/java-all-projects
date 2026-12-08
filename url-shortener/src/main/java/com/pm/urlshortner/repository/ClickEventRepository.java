package com.pm.urlshortner.repository;

import com.pm.urlshortner.model.ClickEvent;
import io.lettuce.core.dynamic.annotation.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ClickEventRepository extends JpaRepository<ClickEvent, Long> {
    long countByShortCode(String shortCode);

    @Query("SELECT COUNT(DISTINCT c.ipHash) FROM ClickEvent c WHERE c.shortCode = :shortCode")
    long countUniqueVisitors(@Param("shortCode") String shortCode);

    @Query(value = """
            SELECT TO_CHAR(clicked_at AT TIME ZONE 'UTC', 'YYYY-MM-DD') AS day,
                   COUNT(*) AS clicks
            FROM click_events
            WHERE short_code = :shortCode
            GROUP BY day
            ORDER BY day DESC
            LIMIT 30
            """, nativeQuery = true)
    List<DailyClickProjection> findDailyClicks(@Param("shortCode") String shortCode);

    interface DailyClickProjection {
        String getDay();
        long getClicks();
    }
}
