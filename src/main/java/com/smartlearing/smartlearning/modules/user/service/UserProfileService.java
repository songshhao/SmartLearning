package com.smartlearing.smartlearning.modules.user.service;

import com.smartlearing.smartlearning.modules.user.param.UserProfileUpdateRequest;

import java.util.Map;
/**
 * 文件说明：UserProfile 服务接口，定义 用户模块的业务能力。
 */

public interface UserProfileService {
    void updateUsername(String subjectUserId, String newUsername);

    void updateNickname(String subjectUserId, String newNickname);

    void updateEditableProfile(String subjectUserId, UserProfileUpdateRequest req);

    Map<String, Object> getWeeklyReport(String subjectUserId);

    Map<String, Object> getProductivityOverview(String subjectUserId);
}
