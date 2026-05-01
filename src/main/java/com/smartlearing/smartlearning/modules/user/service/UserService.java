package com.smartlearing.smartlearning.modules.user.service;

import com.smartlearing.smartlearning.modules.user.param.UserStatsDto;

import java.util.Map;
/**
 * 文件说明：用户 服务接口，定义 用户模块的业务能力。
 */

public interface UserService {
    UserStatsDto getUserStats(Long userId);

    Map<String, Object> getUserFollowing(Long userId, int page, int size);

    Map<String, Object> getUserFollowers(Long userId, int page, int size);
}