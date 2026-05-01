package com.smartlearing.smartlearning.modules.studygroup.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.smartlearing.smartlearning.modules.studygroup.entity.StudyGroupProfile;

import java.util.List;
import java.util.Map;

public interface StudyGroupService extends IService<StudyGroupProfile> {
  List<Map<String, Object>> listPublicGroups(Long userId);

  Map<String, Object> getGroupDetail(Long userId, Long groupId);

  Map<String, Object> joinGroup(Long userId, Long groupId);

  Map<String, Object> removeMember(Long operatorUserId, Long groupId, Long removedUserId);

  Map<String, Object> inviteMember(Long operatorUserId, Long groupId, Long invitedUserId);
}
