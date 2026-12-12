package com.splitwise.expensetracker.repository;

import com.splitwise.expensetracker.model.GroupMember;
import com.splitwise.expensetracker.model.GroupMemberId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface GroupMemberRepository extends JpaRepository<GroupMember, GroupMemberId> {

    boolean existsByIdGroupIdAndIdUserId(Long groupId, Long userId);

    @Query("SELECT gm FROM GroupMember gm JOIN FETCH gm.user WHERE gm.id.groupId = :groupId")
    List<GroupMember> findMembersWithUser(@Param("groupId") Long groupId);

    @Query("SELECT gm FROM GroupMember gm JOIN FETCH gm.group WHERE gm.id.userId = :userId")
    List<GroupMember> findGroupsForUser(@Param("userId") Long userId);
}
