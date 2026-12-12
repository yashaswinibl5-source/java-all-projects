package com.splitwise.expensetracker.repository;

import com.splitwise.expensetracker.model.ExpenseSplit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ExpenseSplitRepository extends JpaRepository<ExpenseSplit, Long> {

    @Query("SELECT s FROM ExpenseSplit s JOIN FETCH s.user WHERE s.expense.group.id = :groupId")
    List<ExpenseSplit> findByGroupIdWithUser(@Param("groupId") Long groupId);
}
