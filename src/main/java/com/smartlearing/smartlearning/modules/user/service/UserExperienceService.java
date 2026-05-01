package com.smartlearing.smartlearning.modules.user.service;

import java.util.Map;

public interface UserExperienceService {

  Map<String, Object> buildHomeOverview(Long viewerId);

  Map<String, Object> buildHomeFeed(Long viewerId, Long lastId, Integer limit);

  Map<String, Object> buildMySpace(Long userId);

  Map<String, Object> buildMySpaceContent(Long userId, String tab, Integer page, Integer size);

  Map<String, Object> buildUserShowcase(Long userId, Long viewerId);

  Map<String, Object> buildProfileSettingsOverview(Long userId);
}
