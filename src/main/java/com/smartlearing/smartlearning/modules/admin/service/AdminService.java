package com.smartlearing.smartlearning.modules.admin.service;

import com.smartlearing.smartlearning.modules.admin.param.AdminBatchArticleDeleteRequest;
import com.smartlearing.smartlearning.modules.admin.param.AdminBatchReviewRequest;
import com.smartlearing.smartlearning.modules.admin.param.AdminBatchUserStatusRequest;
import com.smartlearing.smartlearning.modules.admin.param.AdminUserUpdateRequest;

import java.util.List;
import java.util.Map;
/**
 * 文件说明：管理员 服务接口，定义 管理后台模块的业务能力。
 */

public interface AdminService {

    Map<String, Object> reviewArticle(Long id, boolean approve, String reason);

    Map<String, Object> batchReviewArticles(AdminBatchReviewRequest request);

    Map<String, Object> deleteArticle(Long id);

    Map<String, Object> batchDeleteArticles(AdminBatchArticleDeleteRequest request);

    Map<String, Object> deleteComment(Long id);

    Map<String, Object> createTag(String name);

    Map<String, Object> renameTag(Long id, String name);

    Map<String, Object> deleteTag(Long id);

    Map<String, Object> banUser(Long id, String reason);

    Map<String, Object> unbanUser(Long id, String reason);

    Map<String, Object> resetUserPassword(Long id);

    Map<String, Object> batchUpdateUserStatus(AdminBatchUserStatusRequest request);

    Map<String, Object> adminUserDetail(Long id);

    Map<String, Object> updateUser(Long id, AdminUserUpdateRequest request);

    Map<String, Object> overview();

    Map<String, Object> dashboard();

    Map<String, Object> dashboardTrend(int days);

    Map<String, Object> adminAiConfig();

    Map<String, Object> updateAiConfig(Map<String, Object> payload);

    Map<String, Object> testAiConfig(Map<String, Object> payload);

    List<Map<String, Object>> adminSystemLogs();

    Map<String, Object> adminSystemSettings();

    Map<String, Object> updateSystemSettings(Map<String, Object> payload);

    Map<String, Object> adminArticleList(long page, long size, String status, String keyword);

    Map<String, Object> adminArticleDetail(Long id);

    Map<String, Object> adminUserList(long page, long size, String status, String keyword);

    Map<String, Object> adminActiveUserList(long page, long size, String keyword);

    Map<String, Object> adminTagList(long page, long size, String keyword);
}
