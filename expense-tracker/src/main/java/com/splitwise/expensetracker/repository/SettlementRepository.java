package com.splitwise.expensetracker.repository;

import com.splitwise.expensetracker.model.Settlement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SettlementRepository extends JpaRepository<Settlement, Long> {

    @Query("SELECT s FROM Settlement s JOIN FETCH s.payer JOIN FETCH s.payee WHERE s.group.id = :groupId ORDER BY s.settledAt DESC")
    List<Settlement> findByGroupIdWithUsers(@Param("groupId") Long groupId);
}
