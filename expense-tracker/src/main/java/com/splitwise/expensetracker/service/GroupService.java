package com.splitwise.expensetracker.service;

import com.splitwise.expensetracker.dto.GroupResponse;
import com.splitwise.expensetracker.dto.GroupResponse.MemberSummary;
import com.splitwise.expensetracker.model.Group;
import com.splitwise.expensetracker.model.GroupMember;
import com.splitwise.expensetracker.model.User;
import com.splitwise.expensetracker.repository.GroupMemberRepository;
import com.splitwise.expensetracker.repository.GroupRepository;
import com.splitwise.expensetracker.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class GroupService {

    private final GroupRepository groupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final UserRepository userRepository;

    public GroupService(GroupRepository groupRepository,
                        GroupMemberRepository groupMemberRepository,
                        UserRepository userRepository) {
        this.groupRepository = groupRepository;
        this.groupMemberRepository = groupMemberRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public GroupResponse createGroup(String name, Long creatorId) {
        User creator = userRepository.findById(creatorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        Group group = groupRepository.save(new Group(name.trim(), creator));
        groupMemberRepository.save(new GroupMember(group, creator));

        return toGroupResponse(group);
    }

    @Transactional
    public GroupResponse addMember(Long groupId, String memberEmail, Long requesterId) {
        ensureMember(groupId, requesterId);

        Group group = groupRepository.findById(groupId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Group not found"));
        User newUser = userRepository.findByEmail(memberEmail.trim().toLowerCase())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User with that email not found"));

        if (groupMemberRepository.existsByIdGroupIdAndIdUserId(groupId, newUser.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "User is already in this group");
        }

        groupMemberRepository.save(new GroupMember(group, newUser));
        return toGroupResponse(group);
    }

    @Transactional(readOnly = true)
    public List<GroupResponse> getMyGroups(Long userId) {
        return groupMemberRepository.findGroupsForUser(userId).stream()
                .map(gm -> toGroupResponse(gm.getGroup()))
                .toList();
    }

    @Transactional(readOnly = true)
    public GroupResponse getGroup(Long groupId, Long requesterId) {
        ensureMember(groupId, requesterId);
        Group group = groupRepository.findById(groupId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Group not found"));
        return toGroupResponse(group);
    }

    public void ensureMember(Long groupId, Long userId) {
        if (!groupMemberRepository.existsByIdGroupIdAndIdUserId(groupId, userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not a member of this group");
        }
    }

    private GroupResponse toGroupResponse(Group group) {
        List<MemberSummary> members = groupMemberRepository.findMembersWithUser(group.getId())
                .stream()
                .map(gm -> new MemberSummary(
                        gm.getUser().getId(),
                        gm.getUser().getName(),
                        gm.getUser().getEmail()))
                .toList();

        return new GroupResponse(group.getId(), group.getName(), group.getCreatedAt(), members);
    }
}
