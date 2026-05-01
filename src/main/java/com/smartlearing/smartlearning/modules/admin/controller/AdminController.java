package com.smartlearing.smartlearning.modules.admin.controller;

import com.smartlearing.smartlearning.modules.admin.param.AdminBatchArticleDeleteRequest;
import com.smartlearing.smartlearning.modules.admin.param.AdminBatchReviewRequest;
import com.smartlearing.smartlearning.modules.admin.param.AdminBatchUserStatusRequest;
import com.smartlearing.smartlearning.modules.admin.param.AdminUserUpdateRequest;
import com.smartlearing.smartlearning.modules.admin.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.List;
/**
 * 文件说明：管理后台模块控制器，负责该模块的接口入口与请求编排。
 */

@Tag(name = "管理后台")
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @Operation(summary = "审核文章")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/article/{id}/review")
    // 审核单篇文章，按通过或驳回更新审核结果。
    public Map<String, Object> reviewArticle(
            @PathVariable Long id,
            @RequestParam boolean approve,
            @RequestParam(required = false) String reason) {
        return adminService.reviewArticle(id, approve, reason);
    }

    @Operation(summary = "批量审核文章")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/article/batch/review")
    // 批量审核文章，适合后台快速处理待审内容。
    public Map<String, Object> batchReviewArticles(@RequestBody AdminBatchReviewRequest request) {
        return adminService.batchReviewArticles(request);
    }

    @Operation(summary = "删除文章")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/article/{id}")
    // 以管理员权限删除指定文章。
    public Map<String, Object> deleteArticle(@PathVariable Long id) {
        return adminService.deleteArticle(id);
    }

    @Operation(summary = "批量删除文章")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/article/batch/delete")
    // 批量删除文章，常用于清理违规或无效内容。
    public Map<String, Object> batchDeleteArticles(@RequestBody AdminBatchArticleDeleteRequest request) {
        return adminService.batchDeleteArticles(request);
    }

    @Operation(summary = "删除评论")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/comment/{id}")
    // 以管理员权限删除评论。
    public Map<String, Object> deleteComment(@PathVariable Long id) {
        return adminService.deleteComment(id);
    }

    @Operation(summary = "创建标签")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/tag")
    // 新建后台可用标签。
    public Map<String, Object> createTag(@RequestParam String name) {
        return adminService.createTag(name);
    }

    @Operation(summary = "重命名标签")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/tag/{id}")
    // 重命名指定标签。
    public Map<String, Object> renameTag(@PathVariable Long id, @RequestParam String name) {
        return adminService.renameTag(id, name);
    }

    @Operation(summary = "删除标签")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/tag/{id}")
    // 删除指定标签。
    public Map<String, Object> deleteTag(@PathVariable Long id) {
        return adminService.deleteTag(id);
    }

    @Operation(summary = "封禁用户")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/user/{id}/ban")
    // 封禁指定用户，并可记录封禁原因。
    public Map<String, Object> banUser(
            @PathVariable Long id,
            @RequestParam(required = false) String reason) {
        return adminService.banUser(id, reason);
    }

    @Operation(summary = "解封用户")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/user/{id}/unban")
    // 解除用户封禁状态。
    public Map<String, Object> unbanUser(
            @PathVariable Long id,
            @RequestParam(required = false) String reason) {
        return adminService.unbanUser(id, reason);
    }

    @Operation(summary = "重置用户密码")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/user/{id}/reset-password")
    // 将指定用户密码重置为统一的后台默认密码。
    public Map<String, Object> resetUserPassword(@PathVariable Long id) {
        return adminService.resetUserPassword(id);
    }

    @Operation(summary = "批量更新用户状态")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/user/batch/status")
    // 批量更新用户状态，用于集中封禁或解封。
    public Map<String, Object> batchUpdateUserStatus(@RequestBody AdminBatchUserStatusRequest request) {
        return adminService.batchUpdateUserStatus(request);
    }

    @Operation(summary = "获取后台用户详情")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/user/{id}")
    // 查询后台视角下的用户详情。
    public Map<String, Object> adminUserDetail(@PathVariable Long id) {
        return adminService.adminUserDetail(id);
    }

    @Operation(summary = "管理员更新用户资料")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/user/{id}")
    // 以管理员权限更新用户资料与状态字段。
    public Map<String, Object> updateUser(@PathVariable Long id, @RequestBody AdminUserUpdateRequest request) {
        return adminService.updateUser(id, request);
    }

    @Operation(summary = "概览统计")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/statistics/overview")
    // 返回后台概览统计，用于仪表盘顶部总览。
    public Map<String, Object> overview() {
        return adminService.overview();
    }

    @Operation(summary = "后台仪表盘")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/dashboard")
    // 返回后台主仪表盘所需的完整统计面板数据。
    public Map<String, Object> dashboard() {
        return adminService.dashboard();
    }

    @Operation(summary = "趋势统计")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/statistics/trend")
    // 返回最近若干天的用户、文章和评论趋势。
    public Map<String, Object> dashboardTrend(@RequestParam(defaultValue = "7") int days) {
        return adminService.dashboardTrend(days);
    }

    @Operation(summary = "获取全局 AI 配置")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/ai/config")
    // 返回后台唯一生效的一份全局 AI 配置。
    public Map<String, Object> aiConfig() {
        return adminService.adminAiConfig();
    }

    @Operation(summary = "更新全局 AI 配置")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/ai/config")
    // 更新全站统一使用的一份 AI 配置。
    public Map<String, Object> updateAiConfig(@RequestBody Map<String, Object> payload) {
        return adminService.updateAiConfig(payload);
    }

    @Operation(summary = "测试全局 AI 配置")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/ai/config/test")
    // 使用当前表单配置发起一次最小 AI 请求，验证配置是否可用。
    public Map<String, Object> testAiConfig(@RequestBody Map<String, Object> payload) {
        return adminService.testAiConfig(payload);
    }

    @Operation(summary = "获取系统设置")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/system/settings")
    // 返回后台系统设置聚合结果。
    public Map<String, Object> systemSettings() {
        return adminService.adminSystemSettings();
    }

    @Operation(summary = "获取系统日志")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/system/logs")
    // 返回后台系统日志聚合结果。
    public List<Map<String, Object>> systemLogs() {
        return adminService.adminSystemLogs();
    }

    @Operation(summary = "更新系统设置")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/system/settings")
    // 保存站点设置、通知策略和审核阈值。
    public Map<String, Object> updateSystemSettings(@RequestBody Map<String, Object> payload) {
        return adminService.updateSystemSettings(payload);
    }

    @Operation(summary = "获取后台文章详情")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/article/{id}")
    // 查询后台审核场景下的文章详情。
    public Map<String, Object> adminArticleDetail(@PathVariable Long id) {
        return adminService.adminArticleDetail(id);
    }
    @Operation(summary = "后台文章列表")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/article/list")
    // 分页查询后台文章列表，并支持状态和关键字筛选。
    public Map<String, Object> adminArticleList(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false, defaultValue = "all") String status,
            @RequestParam(required = false) String keyword) {
        return adminService.adminArticleList(page, size, status, keyword);
    }

    @Operation(summary = "后台用户列表")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/user/list")
    // 分页查询后台用户列表，并支持状态和关键字筛选。
    public Map<String, Object> adminUserList(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false, defaultValue = "all") String status,
            @RequestParam(required = false) String keyword) {
        return adminService.adminUserList(page, size, status, keyword);
    }


    @Operation(summary = "后台活跃用户列表")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/user/list/active")
    // 分页查询活跃用户列表，用于运营观察高活跃人群。
    public Map<String, Object> adminActiveUserList(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String keyword) {
        return adminService.adminActiveUserList(page, size, keyword);
    }
    @Operation(summary = "后台标签列表")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/tag/list")
    // 分页查询后台标签列表。
    public Map<String, Object> adminTagList(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size,
            @RequestParam(required = false) String keyword) {
        return adminService.adminTagList(page, size, keyword);
    }
}
