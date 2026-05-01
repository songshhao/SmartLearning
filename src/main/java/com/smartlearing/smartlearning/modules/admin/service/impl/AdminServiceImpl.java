package com.smartlearing.smartlearning.modules.admin.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.smartlearing.smartlearning.config.AdminActiveUserProperties;
import com.smartlearing.smartlearning.modules.admin.dao.SystemConfigMapper;
import com.smartlearing.smartlearning.modules.admin.entity.SystemConfig;
import com.smartlearing.smartlearning.modules.admin.param.AdminBatchArticleDeleteRequest;
import com.smartlearing.smartlearning.modules.admin.param.AdminBatchReviewRequest;
import com.smartlearing.smartlearning.modules.admin.param.AdminBatchUserStatusRequest;
import com.smartlearing.smartlearning.modules.admin.param.AdminUserUpdateRequest;
import com.smartlearing.smartlearning.modules.admin.service.AdminRealtimeService;
import com.smartlearing.smartlearning.modules.admin.service.AdminService;
import com.smartlearing.smartlearning.modules.article.entity.Article;
import com.smartlearing.smartlearning.modules.article.service.ArticleService;
import com.smartlearing.smartlearning.modules.comment.dao.CommentMapper;
import com.smartlearing.smartlearning.modules.comment.entity.Comment;
import com.smartlearing.smartlearning.modules.notification.service.NotificationService;
import com.smartlearing.smartlearning.modules.tag.dao.ArticleTagMapper;
import com.smartlearing.smartlearning.modules.tag.dao.TagMapper;
import com.smartlearing.smartlearning.modules.tag.entity.ArticleTag;
import com.smartlearing.smartlearning.modules.tag.entity.Tag;
import com.smartlearing.smartlearning.modules.ai.service.AiModelRuntimeConfigService;
import com.smartlearing.smartlearning.modules.user.dao.RoleMapper;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import com.smartlearing.smartlearning.modules.user.entity.Role;
import com.smartlearing.smartlearning.modules.user.entity.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
/**
 * 文件说明：管理员 服务实现，落地 管理后台模块的核心业务逻辑。
 */

@Service
public class AdminServiceImpl implements AdminService {

    private static final int AUDIT_STATUS_APPROVED = 0;
    private static final int AUDIT_STATUS_PENDING = 1;
    private static final int AUDIT_STATUS_DRAFT = 2;
    private static final int AUDIT_STATUS_REJECTED = 3;
    private static final String CONFIG_GROUP_AI_MODEL = "ai_model";
    private static final String CONFIG_KEY_GLOBAL_AI = "global-ai-config";
    private static final String CONFIG_GROUP_SYSTEM_SETTINGS = "system_settings";
    private static final String ADMIN_RESET_DEFAULT_PASSWORD = "Aa123456!";

    private final ArticleService articleService;
    private final CommentMapper commentMapper;
    private final TagMapper tagMapper;
    private final ArticleTagMapper articleTagMapper;
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final NotificationService notificationService;
    private final AdminRealtimeService adminRealtimeService;
    private final AdminActiveUserProperties adminActiveUserProperties;
    private final SystemConfigMapper systemConfigMapper;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final PasswordEncoder passwordEncoder;

    public AdminServiceImpl(
            ArticleService articleService,
            CommentMapper commentMapper,
            TagMapper tagMapper,
            ArticleTagMapper articleTagMapper,
            UserMapper userMapper,
            RoleMapper roleMapper,
            NotificationService notificationService,
            AdminRealtimeService adminRealtimeService,
            AdminActiveUserProperties adminActiveUserProperties,
            SystemConfigMapper systemConfigMapper,
            ObjectMapper objectMapper,
            PasswordEncoder passwordEncoder) {
        this.articleService = articleService;
        this.commentMapper = commentMapper;
        this.tagMapper = tagMapper;
        this.articleTagMapper = articleTagMapper;
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.notificationService = notificationService;
        this.adminRealtimeService = adminRealtimeService;
        this.adminActiveUserProperties = adminActiveUserProperties;
        this.systemConfigMapper = systemConfigMapper;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    // 更新文章审核状态，并在需要时给作者发送审核通知。
    public Map<String, Object> reviewArticle(Long id, boolean approve, String reason) {
        ensurePositiveId(id, "Invalid article id");

        Article existed = articleService.getById(id);
        if (existed == null || isDeleted(existed.getIsDeleted())) {
            return Map.of("ok", false, "message", "Article not found");
        }

        Integer currentStatus = existed.getIsDraft();
        if (approve) {
            if (!Objects.equals(currentStatus, AUDIT_STATUS_PENDING)) {
                return Map.of("ok", false, "message", "仅待审核文章可执行通过操作");
            }
        } else {
            boolean canReject = Objects.equals(currentStatus, AUDIT_STATUS_PENDING)
                    || Objects.equals(currentStatus, AUDIT_STATUS_APPROVED);
            if (!canReject) {
                return Map.of("ok", false, "message", "仅待审核或已通过文章可执行驳回操作");
            }
        }

        Article article = new Article();
        article.setId(id);
        article.setIsDraft(approve ? AUDIT_STATUS_APPROVED : AUDIT_STATUS_REJECTED);
        boolean ok = articleService.updateById(article);

        String trimmedReason = trimToNull(reason);
        if (ok && approve) {
            notificationService.notifyAdminArticleApproved(existed.getUserId(), id, existed.getTitle());
        } else if (ok) {
            notificationService.notifyAdminArticleRejected(existed.getUserId(), id, existed.getTitle(), trimmedReason);
        }
        if (ok) {
            adminRealtimeService.notifyReviewQueueUpdated();
        }

        Map<String, Object> resp = new HashMap<>();
        resp.put("ok", ok);
        if (!approve && trimmedReason != null) {
            resp.put("reason", trimmedReason);
        }
        return resp;
    }

    @Override
    // 批量审核多篇文章，并汇总成功与失败结果。
    public Map<String, Object> batchReviewArticles(AdminBatchReviewRequest request) {
        if (request == null || request.getApprove() == null) {
            throw new IllegalArgumentException("approve is required");
        }

        List<Long> ids = normalizeIds(request.getArticleIds());
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("articleIds is required");
        }

        boolean approve = request.getApprove();
        String reason = trimToNull(request.getReason());

        int successCount = 0;
        List<Long> failedIds = new ArrayList<>();
        for (Long id : ids) {
            Map<String, Object> result = reviewArticle(id, approve, reason);
            if (Boolean.TRUE.equals(result.get("ok"))) {
                successCount++;
            } else {
                failedIds.add(id);
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("ok", failedIds.isEmpty());
        result.put("total", ids.size());
        result.put("successCount", successCount);
        result.put("failedIds", failedIds);
        if (!approve && reason != null) {
            result.put("reason", reason);
        }
        return result;
    }

    @Override
    // 以软删除方式处理文章，并同步相关审核通知。
    public Map<String, Object> deleteArticle(Long id) {
        ensurePositiveId(id, "Invalid article id");

        Article existed = articleService.getById(id);
        if (existed == null || isDeleted(existed.getIsDeleted())) {
            return Map.of("ok", false, "message", "Article not found");
        }

        boolean ok = articleService.removeById(id);
        if (ok) {
            notificationService.notifyAdminArticleDeleted(existed.getUserId(), id, existed.getTitle());
            adminRealtimeService.notifyReviewQueueUpdated();
        }
        return Map.of("ok", ok);
    }

    @Override
    // 批量删除文章，并返回逐项处理统计。
    public Map<String, Object> batchDeleteArticles(AdminBatchArticleDeleteRequest request) {
        List<Long> ids = normalizeIds(request == null ? null : request.getArticleIds());
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("articleIds is required");
        }

        int successCount = 0;
        List<Long> failedIds = new ArrayList<>();
        for (Long id : ids) {
            Map<String, Object> result = deleteArticle(id);
            if (Boolean.TRUE.equals(result.get("ok"))) {
                successCount++;
            } else {
                failedIds.add(id);
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("ok", failedIds.isEmpty());
        result.put("total", ids.size());
        result.put("successCount", successCount);
        result.put("failedIds", failedIds);
        return result;
    }

    @Override
    // 后台删除评论，主要用于违规内容治理。
    public Map<String, Object> deleteComment(Long id) {
        ensurePositiveId(id, "Invalid comment id");
        int rows = commentMapper.deleteById(id);
        return Map.of("ok", rows > 0);
    }

    @Override
    // 创建新标签，并校验标签名有效性。
    public Map<String, Object> createTag(String name) {
        String n = normalizeTagName(name);

        QueryWrapper<Tag> query = new QueryWrapper<>();
        query.eq("name", n);
        Tag existed = tagMapper.selectOne(query);
        if (existed != null) {
            return Map.of("id", existed.getId(), "name", existed.getName(), "created", false);
        }

        Tag tag = new Tag();
        tag.setName(n);
        tagMapper.insert(tag);
        return Map.of("id", tag.getId(), "name", tag.getName(), "created", true);
    }

    @Override
    // 更新标签名称，并避免与现有标签冲突。
    public Map<String, Object> renameTag(Long id, String name) {
        ensurePositiveId(id, "Invalid tag id");

        Tag tag = tagMapper.selectById(id);
        if (tag == null) {
            return Map.of("ok", false, "message", "Tag not found");
        }

        String n = normalizeTagName(name);

        QueryWrapper<Tag> duplicateQuery = new QueryWrapper<>();
        duplicateQuery.eq("name", n);
        Tag existed = tagMapper.selectOne(duplicateQuery);
        if (existed != null && !Objects.equals(existed.getId(), id)) {
            throw new IllegalArgumentException("Tag name already exists");
        }

        tag.setName(n);
        int rows = tagMapper.updateById(tag);
        return Map.of("ok", rows > 0);
    }

    @Override
    // 删除标签，并清理文章与标签的关联记录。
    public Map<String, Object> deleteTag(Long id) {
        ensurePositiveId(id, "Invalid tag id");

        Tag existed = tagMapper.selectById(id);
        if (existed == null) {
            return Map.of("ok", false, "message", "Tag not found");
        }

        QueryWrapper<ArticleTag> relationQuery = new QueryWrapper<>();
        relationQuery.eq("tag_id", id);
        articleTagMapper.delete(relationQuery);
        int rows = tagMapper.deleteById(id);
        return Map.of("ok", rows > 0);
    }

    @Override
    // 封禁用户账号，并复用统一的状态更新逻辑。
    public Map<String, Object> banUser(Long id, String reason) {
        return updateUserStatus(id, 0, reason);
    }

    @Override
    // 解除用户封禁，并恢复其正常可用状态。
    public Map<String, Object> unbanUser(Long id, String reason) {
        return updateUserStatus(id, 1, reason);
    }

    @Override
    // 管理员将普通用户密码重置为统一的默认口令。
    public Map<String, Object> resetUserPassword(Long id) {
        ensurePositiveId(id, "Invalid user id");

        User existed = userMapper.selectById(id);
        if (existed == null || isDeleted(existed.getIsDeleted())) {
            return Map.of("ok", false, "message", "User not found");
        }
        if (isAdminUser(id)) {
            throw new IllegalArgumentException("Admin account password cannot be reset here");
        }
        if (passwordEncoder == null) {
            throw new IllegalStateException("Password encoder is unavailable");
        }

        User user = new User();
        user.setId(id);
        user.setPassword(passwordEncoder.encode(ADMIN_RESET_DEFAULT_PASSWORD));
        int rows = userMapper.updateById(user);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ok", rows > 0);
        result.put("defaultPassword", ADMIN_RESET_DEFAULT_PASSWORD);
        return result;
    }

    @Override
    // 批量变更用户状态，并返回每个用户的处理结果。
    public Map<String, Object> batchUpdateUserStatus(AdminBatchUserStatusRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("閻犲洭鏀遍惇浼村矗閸屾稒娈跺☉鎾崇Х閸忔ɑ绋夐搹鍏夋晞");
        }

        List<Long> ids = normalizeIds(request.getUserIds());
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("userIds is required");
        }

        Integer status = request.getStatus();
        if (status == null || (status != 0 && status != 1)) {
            throw new IllegalArgumentException("status 闁告瑯浜ｉ崗姗€寮?0 闁?1");
        }

        String reason = trimToNull(request.getReason());

        int successCount = 0;
        List<Long> failedIds = new ArrayList<>();
        for (Long id : ids) {
            try {
                Map<String, Object> result = updateUserStatus(id, status, reason);
                if (Boolean.TRUE.equals(result.get("ok"))) {
                    successCount++;
                } else {
                    failedIds.add(id);
                }
            } catch (IllegalArgumentException ex) {
                failedIds.add(id);
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("ok", failedIds.isEmpty());
        result.put("status", status);
        result.put("total", ids.size());
        result.put("successCount", successCount);
        result.put("failedIds", failedIds);
        return result;
    }


    @Override
    // 在后台编辑用户资料，并校验邮箱和手机号唯一性。
    public Map<String, Object> updateUser(Long id, AdminUserUpdateRequest request) {
        ensurePositiveId(id, "Invalid user id");
        if (request == null) {
            throw new IllegalArgumentException("Request body is required");
        }

        User user = userMapper.selectById(id);
        if (user == null || isDeleted(user.getIsDeleted())) {
            return Map.of("ok", false, "message", "User not found");
        }

        if (request.getStatus() != null) {
            Integer status = request.getStatus();
            if (status != 0 && status != 1) {
                throw new IllegalArgumentException("status must be 0 or 1");
            }
            if (status == 0 && isAdminUser(id)) {
                throw new IllegalArgumentException("Admin account cannot be banned");
            }
            user.setStatus(status);
        }

        if (request.getNickname() != null) {
            user.setNickname(normalizeNullableText(request.getNickname()));
        }

        if (request.getEmail() != null) {
            String email = normalizeNullableText(request.getEmail());
            ensureEmailAvailable(id, email);
            user.setEmail(email);
        }

        if (request.getPhone() != null) {
            String phone = normalizeNullableText(request.getPhone());
            ensurePhoneAvailable(id, phone);
            user.setPhone(phone);
        }

        if (request.getAvatar() != null) {
            user.setAvatar(normalizeNullableText(request.getAvatar()));
        }

        if (request.getBio() != null) {
            String bio = normalizeNullableText(request.getBio());
            if (bio != null && bio.length() > 100) {
                throw new IllegalArgumentException("Bio length must be <= 100");
            }
            user.setBio(bio);
        }

        if (request.getGender() != null) {
            String gender = normalizeNullableText(request.getGender());
            if (gender == null) {
                user.setGender(null);
            } else {
                String g = gender.toLowerCase();
                if (!("male".equals(g) || "female".equals(g) || "unknown".equals(g))) {
                    throw new IllegalArgumentException("gender must be male/female/unknown");
                }
                user.setGender(g);
            }
        }

        if (request.getBirthday() != null) {
            String birthday = normalizeNullableText(request.getBirthday());
            if (birthday == null) {
                user.setBirthday(null);
            } else {
                try {
                    user.setBirthday(LocalDate.parse(birthday));
                } catch (Exception ex) {
                    throw new IllegalArgumentException("Birthday format must be yyyy-MM-dd");
                }
            }
        }

        if (request.getCountry() != null) {
            user.setCountry(normalizeNullableText(request.getCountry()));
        }
        if (request.getProvince() != null) {
            user.setProvince(normalizeNullableText(request.getProvince()));
        }
        if (request.getCity() != null) {
            user.setCity(normalizeNullableText(request.getCity()));
        }
        if (request.getDistrict() != null) {
            user.setDistrict(normalizeNullableText(request.getDistrict()));
        }
        if (request.getOccupation() != null) {
            user.setOccupation(normalizeNullableText(request.getOccupation()));
        }
        if (request.getSchool() != null) {
            user.setSchool(normalizeNullableText(request.getSchool()));
        }

        int rows = userMapper.updateById(user);
        return Map.of("ok", rows > 0);
    }    @Override
    // 组装后台文章详情，补齐作者、标签和审核展示信息。
    public Map<String, Object> adminArticleDetail(Long id) {
        ensurePositiveId(id, "Invalid article id");

        Article article = articleService.getById(id);
        if (article == null || isDeleted(article.getIsDeleted())) {
            return Map.of("ok", false, "message", "Article not found");
        }

        List<Article> one = new ArrayList<>();
        one.add(article);
        enrichArticleMeta(one);

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("id", article.getId());
        detail.put("title", safeText(article.getTitle()));
        detail.put("content", safeText(article.getContent()));
        detail.put("summaryAi", safeText(article.getSummaryAi()));
        detail.put("cover", safeText(article.getCover()));
        detail.put("mediaType", safeText(article.getMediaType()));
        detail.put("imagesJson", safeText(article.getImagesJson()));
        detail.put("videoUrl", safeText(article.getVideoUrl()));
        detail.put("author", safeText(article.getAuthorName()));
        detail.put("authorAvatar", safeText(article.getAuthorAvatar()));
        detail.put("status", toAuditStatus(article.getIsDraft()));
        detail.put("tags", article.getTags() == null ? Collections.emptyList() : article.getTags());
        detail.put("viewCount", article.getViewCount() == null ? 0 : article.getViewCount());
        detail.put("likeCount", article.getLikeCount() == null ? 0 : article.getLikeCount());
        detail.put("collectCount", article.getCollectCount() == null ? 0 : article.getCollectCount());
        detail.put("shareCount", article.getShareCount() == null ? 0 : article.getShareCount());
        detail.put("createTime", formatDateTime(article.getCreateTime()));
        detail.put("updateTime", formatDateTime(article.getUpdateTime()));
        return detail;
    }

    @Override
    // 组装后台用户详情，供封禁、编辑和查看行为信息使用。
    public Map<String, Object> adminUserDetail(Long id) {
        ensurePositiveId(id, "Invalid user id");

        User user = userMapper.selectById(id);
        if (user == null || isDeleted(user.getIsDeleted())) {
            return Map.of("ok", false, "message", "User not found");
        }

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("id", user.getId());
        detail.put("username", safeText(user.getUsername()));
        detail.put("nickname", safeText(user.getNickname()));
        detail.put("email", safeText(user.getEmail()));
        detail.put("phone", safeText(user.getPhone()));
        detail.put("avatar", safeText(user.getAvatar()));
        detail.put("bio", safeText(user.getBio()));
        detail.put("gender", safeText(user.getGender()));
        detail.put("birthday", user.getBirthday());
        detail.put("country", safeText(user.getCountry()));
        detail.put("province", safeText(user.getProvince()));
        detail.put("city", safeText(user.getCity()));
        detail.put("district", safeText(user.getDistrict()));
        detail.put("occupation", safeText(user.getOccupation()));
        detail.put("school", safeText(user.getSchool()));
        detail.put("followCount", user.getFollowCount() == null ? 0 : user.getFollowCount());
        detail.put("followerCount", user.getFollowerCount() == null ? 0 : user.getFollowerCount());
        detail.put("likedCollectCount", user.getLikedCollectCount() == null ? 0 : user.getLikedCollectCount());
        detail.put("role", resolveUserRole(user.getId()));
        detail.put("status", user.getStatus() != null && user.getStatus() == 1 ? "active" : "blocked");
        detail.put("statusCode", user.getStatus());
        detail.put("createTime", formatDateTime(user.getCreateTime()));
        detail.put("updateTime", formatDateTime(user.getUpdateTime()));
        return detail;
    }

    @Override
    // 汇总后台概览统计，如总用户数、总文章数和待审数量。
    public Map<String, Object> overview() {
        long userTotal = userMapper.selectCount(nonDeletedUserQuery());
        long articleTotal = articleService.count(nonDeletedArticleQuery());
        long commentTotal = commentMapper.selectCount(null);
        long tagTotal = tagMapper.selectCount(null);

        Map<String, Object> result = new HashMap<>();
        result.put("userTotal", userTotal);
        result.put("articleTotal", articleTotal);
        result.put("commentTotal", commentTotal);
        result.put("tagTotal", tagTotal);
        return result;
    }

    @Override
    // 生成后台首页需要的多维统计数据与分布信息。
    public Map<String, Object> dashboard() {
        long userTotal = userMapper.selectCount(nonDeletedUserQuery());

        Map<Long, Integer> activeUserScoreMap = buildActiveUserScoreMap(LocalDateTime.now().minusDays(activeUserWindowDays()));
        long activeUserTotal = activeUserScoreMap.size();

        QueryWrapper<Article> publishedQuery = nonDeletedArticleQuery();
        publishedQuery.eq("is_draft", AUDIT_STATUS_APPROVED);
        long publishedArticleTotal = articleService.count(publishedQuery);

        QueryWrapper<Article> pendingQuery = nonDeletedArticleQuery();
        pendingQuery.eq("is_draft", AUDIT_STATUS_PENDING);
        long pendingArticleTotal = articleService.count(pendingQuery);

        LocalDateTime dayStart = LocalDate.now().atStartOfDay();

        QueryWrapper<Article> todaySubmittedQuery = nonDeletedArticleQuery();
        todaySubmittedQuery.eq("is_draft", AUDIT_STATUS_PENDING).ge("update_time", dayStart);
        long todaySubmittedTotal = articleService.count(todaySubmittedQuery);

        QueryWrapper<Article> todayReviewedQuery = nonDeletedArticleQuery();
        todayReviewedQuery.in("is_draft", List.of(AUDIT_STATUS_APPROVED, AUDIT_STATUS_REJECTED)).ge("update_time", dayStart);
        long todayReviewedTotal = articleService.count(todayReviewedQuery);

        long tagTotal = tagMapper.selectCount(null);

        QueryWrapper<Article> recentArticleQuery = nonDeletedArticleQuery();
        recentArticleQuery.in("is_draft", List.of(AUDIT_STATUS_APPROVED, AUDIT_STATUS_PENDING, AUDIT_STATUS_REJECTED));
        recentArticleQuery.orderByDesc("update_time").last("LIMIT 6");
        List<Article> recentArticles = articleService.list(recentArticleQuery);
        enrichArticleMeta(recentArticles);

        List<Map<String, Object>> recentArticleRows = recentArticles.stream().map(article -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", article.getId());
            row.put("title", safeText(article.getTitle()));
            row.put("author", safeText(article.getAuthorName()));
            row.put("status", toAuditStatus(article.getIsDraft()));
            row.put("time", formatDateTime(article.getUpdateTime() != null ? article.getUpdateTime() : article.getCreateTime()));
            return row;
        }).collect(Collectors.toList());

        List<Map<String, Object>> tagDistribution = buildTagDistribution(4);

        Runtime runtime = Runtime.getRuntime();
        long totalMemoryMb = runtime.totalMemory() / (1024 * 1024);
        long freeMemoryMb = runtime.freeMemory() / (1024 * 1024);
        long usedMemoryMb = Math.max(totalMemoryMb - freeMemoryMb, 0);
        int memoryUsagePercent = totalMemoryMb > 0 ? (int) Math.round((usedMemoryMb * 100.0) / totalMemoryMb) : 0;

        Map<String, Object> system = new HashMap<>();
        system.put("memoryUsedMb", usedMemoryMb);
        system.put("memoryTotalMb", totalMemoryMb);
        system.put("memoryUsagePercent", memoryUsagePercent);
        system.put("cpuCoreCount", runtime.availableProcessors());
        system.put("threadCount", Thread.activeCount());

        Map<String, Object> result = new HashMap<>();
        result.put("userTotal", userTotal);
        result.put("activeUserTotal", activeUserTotal);
        result.put("activeUserWindowDays", activeUserWindowDays());
        result.put("activeUserScoreThreshold", activeUserScoreThreshold());
        result.put("activeUserScoreWeights", buildActiveUserScoreWeights());
        result.put("publishedArticleTotal", publishedArticleTotal);
        result.put("pendingArticleTotal", pendingArticleTotal);
        result.put("todaySubmittedTotal", todaySubmittedTotal);
        result.put("todayReviewedTotal", todayReviewedTotal);
        // Backward compatibility for existing frontend fields.
        result.put("todayApprovedTotal", todayReviewedTotal);
        result.put("todayPendingUpdatedTotal", todaySubmittedTotal);
        result.put("tagTotal", tagTotal);
        result.put("tagDistribution", tagDistribution);
        result.put("recentArticles", recentArticleRows);
        result.put("system", system);
        return result;
    }

    @Override
    // 生成最近若干天的趋势序列，供折线图展示。
    public Map<String, Object> dashboardTrend(int days) {
        int safeDays = Math.max(1, Math.min(days, 30));
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(safeDays - 1L);

        Map<LocalDate, Long> userTrend = buildUserTrend(startDate, endDate);
        Map<LocalDate, Long> articleTrend = buildArticleTrend(startDate, endDate);
        Map<LocalDate, Long> commentTrend = buildCommentTrend(startDate, endDate);

        List<Map<String, Object>> records = new ArrayList<>();
        for (int i = 0; i < safeDays; i++) {
            LocalDate date = startDate.plusDays(i);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", date.toString());
            row.put("newUsers", userTrend.getOrDefault(date, 0L));
            row.put("newArticles", articleTrend.getOrDefault(date, 0L));
            row.put("newComments", commentTrend.getOrDefault(date, 0L));
            records.add(row);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("days", safeDays);
        result.put("records", records);
        return result;
    }

    @Override
    // 返回后台唯一生效的一份全局 AI 配置，缺失时回退到默认空白模板。
    public Map<String, Object> adminAiConfig() {
        return toAiConfigPayload(findPrimaryAiConfig());
    }

    @Override
    // 更新全局 AI 配置；若数据库中尚未存在记录，则自动创建。
    public Map<String, Object> updateAiConfig(Map<String, Object> payload) {
        SystemConfig config = resolveOrCreateAiConfigRecord();
        Map<String, Object> existingPayload = readJsonMap(config.getConfigValue());
        Map<String, Object> normalized = normalizeAiConfigPayload(payload, existingPayload);

        config.setConfigKey(CONFIG_KEY_GLOBAL_AI);
        config.setConfigName(stringValue(normalized.get("modelName"), "未命名模型"));
        config.setDescription(stringValue(normalized.get("description"), "全局 AI 配置"));
        config.setStatus(toBooleanValue(normalized.get("enabled"), true) ? "enabled" : "disabled");
        config.setConfigValue(writeJson(normalized));

        boolean ok = config.getId() == null
                ? systemConfigMapper.insert(config) > 0
                : systemConfigMapper.updateById(config) > 0;

        Map<String, Object> result = toAiConfigPayload(config);
        result.put("ok", ok);
        result.put("id", config.getId());
        return result;
    }

    @Override
    // 使用当前表单配置发起最小 AI 请求，验证地址、密钥和模型名是否真正可用。
    public Map<String, Object> testAiConfig(Map<String, Object> payload) {
        SystemConfig config = findPrimaryAiConfig();
        Map<String, Object> existingPayload = config == null ? Collections.emptyMap() : readJsonMap(config.getConfigValue());
        Map<String, Object> normalized = normalizeAiConfigPayload(payload, existingPayload);
        AiModelRuntimeConfigService.RuntimeConfig runtimeConfig = toRuntimeConfig(normalized);
        validateRuntimeConfigForTest(runtimeConfig);

        String reply = requestAiConfigTest(runtimeConfig);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ok", true);
        result.put("providerName", runtimeConfig.providerName());
        result.put("modelName", stringValue(normalized.get("modelName"), runtimeConfig.model()));
        result.put("modelCode", runtimeConfig.model());
        result.put("endpoint", runtimeConfig.baseUrl());
        result.put("message", "AI 配置测试通过，当前模型可正常响应。");
        result.put("replyPreview", reply);
        return result;
    }

    @Override
    // 返回后台系统设置聚合视图，按 key/value 方式组装成页面所需字段。
    public Map<String, Object> adminSystemSettings() {
        QueryWrapper<SystemConfig> query = new QueryWrapper<>();
        query.eq("config_group", CONFIG_GROUP_SYSTEM_SETTINGS).orderByAsc("id");

        List<SystemConfig> configs = systemConfigMapper.selectList(query);
        if (configs == null || configs.isEmpty()) {
            return defaultSystemSettings();
        }

        return mergeSystemSettings(configs);
    }

    @Override
    // 聚合后台系统日志卡片，优先使用当前数据库与配置状态生成可读事件流。
    public List<Map<String, Object>> adminSystemLogs() {
        LocalDateTime now = LocalDateTime.now();
        Map<String, Object> settings = adminSystemSettings();
        Map<String, Object> aiConfig = adminAiConfig();

        QueryWrapper<SystemConfig> configQuery = new QueryWrapper<>();
        configQuery.eq("config_group", CONFIG_GROUP_SYSTEM_SETTINGS);
        long systemSettingCount = systemConfigMapper.selectCount(configQuery);

        QueryWrapper<Article> pendingQuery = nonDeletedArticleQuery();
        pendingQuery.eq("is_draft", AUDIT_STATUS_PENDING);
        long pendingArticleCount = articleService.count(pendingQuery);

        QueryWrapper<Article> approvedTodayQuery = nonDeletedArticleQuery();
        approvedTodayQuery.eq("is_draft", AUDIT_STATUS_APPROVED)
                .ge("update_time", LocalDate.now().atStartOfDay());
        long approvedToday = articleService.count(approvedTodayQuery);

        QueryWrapper<Tag> tagQuery = new QueryWrapper<>();
        long tagTotal = tagMapper.selectCount(tagQuery);

        boolean aiConfigEnabled = toBooleanValue(aiConfig.get("enabled"), false);
        String aiModelName = stringValue(aiConfig.get("modelName"), "未配置模型");

        String siteName = stringValue(settings.get("siteName"), "智学 AI 社区");
        boolean maintenanceMode = toBooleanValue(settings.get("maintenanceMode"), false);
        int autoReviewThreshold = toIntValue(settings.get("autoReviewThreshold"), 78);

        List<Map<String, Object>> logs = new ArrayList<>();
        logs.add(buildSystemLogEntry(
                1L,
                maintenanceMode ? "warning" : "success",
                maintenanceMode ? "系统当前处于维护模式" : "系统运行状态正常",
                "admin.system",
                "站点「" + siteName + "」当前"
                        + (maintenanceMode ? "已开启维护模式" : "保持开放访问")
                        + "，自动审核阈值为 " + autoReviewThreshold + "，已加载 " + systemSettingCount + " 条系统设置。",
                now.minusMinutes(3),
                maintenanceMode ? "待关注" : "正常运行"));
        logs.add(buildSystemLogEntry(
                2L,
                pendingArticleCount > 0 ? "warning" : "success",
                pendingArticleCount > 0 ? "内容审核队列仍有待处理项" : "内容审核队列已清空",
                "admin.review",
                pendingArticleCount > 0
                        ? "当前共有 " + pendingArticleCount + " 篇内容待审核，建议优先处理最新提交的发布内容。"
                        : "当前没有待审核内容，审核工作台处于空闲状态。",
                now.minusMinutes(21),
                pendingArticleCount > 0 ? "待处理" : "已完成"));
        logs.add(buildSystemLogEntry(
                3L,
                aiConfigEnabled ? "info" : "warning",
                aiConfigEnabled ? "全局 AI 配置已同步" : "全局 AI 配置待检查",
                "admin.ai",
                aiConfig.get("id") == null
                        ? "system_config 中暂未读取到全局 AI 配置，当前展示的是默认空白模板。"
                        : "当前统一使用「" + aiModelName + "」作为全站 AI 运行配置，状态为"
                        + (aiConfigEnabled ? "已启用" : "已停用") + "。",
                now.minusHours(1),
                aiConfigEnabled ? "已同步" : "待补齐"));
        logs.add(buildSystemLogEntry(
                4L,
                tagTotal > 0 ? "info" : "warning",
                tagTotal > 0 ? "标签与内容统计已刷新" : "标签库仍为空",
                "admin.content",
                tagTotal > 0
                        ? "当前共有 " + tagTotal + " 个标签，今日新增通过内容 " + approvedToday + " 篇。"
                        : "当前还没有可用标签，建议先在标签维护页补齐基础分类。",
                now.minusHours(2),
                tagTotal > 0 ? "已刷新" : "待初始化"));
        return logs;
    }

    @Override
    // 保存后台系统设置，采用 system_config 表逐项 upsert。
    public Map<String, Object> updateSystemSettings(Map<String, Object> payload) {
        Map<String, Object> normalized = normalizeSystemSettingsPayload(payload);

        upsertSystemSetting("siteName", "站点名称", normalized.get("siteName"), "string", "管理端站点名称");
        upsertSystemSetting("siteSlogan", "站点副标题", normalized.get("siteSlogan"), "string", "管理端站点副标题");
        upsertSystemSetting("registrationMode", "注册模式", normalized.get("registrationMode"), "string", "站点注册开关");
        upsertSystemSetting("aiDefaultProvider", "默认 AI 服务商", normalized.get("aiDefaultProvider"), "string", "默认 AI 服务商");
        upsertSystemSetting("autoReviewThreshold", "自动审核阈值", normalized.get("autoReviewThreshold"), "number", "自动审核阈值");
        upsertSystemSetting("uploadLimitMb", "上传大小上限", normalized.get("uploadLimitMb"), "number", "上传文件大小上限");
        upsertSystemSetting("allowComment", "允许评论", normalized.get("allowComment"), "boolean", "评论功能开关");
        upsertSystemSetting("emailNotify", "邮件通知", normalized.get("emailNotify"), "boolean", "邮件通知开关");
        upsertSystemSetting("messageNotify", "站内消息通知", normalized.get("messageNotify"), "boolean", "站内消息通知开关");
        upsertSystemSetting("maintenanceMode", "维护模式", normalized.get("maintenanceMode"), "boolean", "系统维护模式");
        upsertSystemSetting("auditKeywords", "审核关键词", normalized.get("auditKeywords"), "json", "审核关键词列表");

        Map<String, Object> result = new LinkedHashMap<>(normalized);
        result.put("ok", true);
        return result;
    }

    @Override
    // 分页查询后台文章列表，并补充审核与作者展示字段。
    public Map<String, Object> adminArticleList(long page, long size, String status, String keyword) {
        QueryWrapper<Article> query = nonDeletedArticleQuery();
        query.in("is_draft", List.of(AUDIT_STATUS_APPROVED, AUDIT_STATUS_PENDING, AUDIT_STATUS_REJECTED));

        String statusSafe = status == null ? "all" : status.trim().toLowerCase();
        if ("pending".equals(statusSafe)) {
            query.eq("is_draft", AUDIT_STATUS_PENDING);
        } else if ("approved".equals(statusSafe)) {
            query.eq("is_draft", AUDIT_STATUS_APPROVED);
        } else if ("rejected".equals(statusSafe)) {
            query.eq("is_draft", AUDIT_STATUS_REJECTED);
        }

        if (keyword != null && !keyword.trim().isEmpty()) {
            String k = keyword.trim();
            query.and(wrapper -> wrapper.like("title", k).or().like("content", k));
        }

        query.last("ORDER BY FIELD(is_draft, 1, 0, 3), create_time DESC, id DESC");

        IPage<Article> pageResult = articleService.page(new Page<>(Math.max(page, 1), Math.max(size, 1)), query);
        List<Article> records = pageResult.getRecords();
        records.sort(adminReviewOrderComparator());
        enrichArticleMeta(records);

        List<Map<String, Object>> rows = records.stream().map(article -> {
            Map<String, Object> row = new LinkedHashMap<>();
            List<String> tags = article.getTags() == null ? Collections.emptyList() : article.getTags();
            row.put("id", article.getId());
            row.put("title", safeText(article.getTitle()));
            row.put("author", safeText(article.getAuthorName()));
                        row.put("type", tags.isEmpty() ? null : tags.get(0));
            row.put("mediaType", safeText(article.getMediaType()));
            row.put("cover", safeText(article.getCover()));
            row.put("videoUrl", safeText(article.getVideoUrl()));
            row.put("status", toAuditStatus(article.getIsDraft()));
            row.put("date", formatDateTime(article.getCreateTime()));
            row.put("tags", tags);
            return row;
        }).collect(Collectors.toList());

        QueryWrapper<Article> pendingCountQuery = nonDeletedArticleQuery();
        pendingCountQuery.eq("is_draft", AUDIT_STATUS_PENDING);
        long pendingTotal = articleService.count(pendingCountQuery);

        QueryWrapper<Article> approvedCountQuery = nonDeletedArticleQuery();
        approvedCountQuery.eq("is_draft", AUDIT_STATUS_APPROVED);
        long approvedTotal = articleService.count(approvedCountQuery);

        QueryWrapper<Article> rejectedCountQuery = nonDeletedArticleQuery();
        rejectedCountQuery.eq("is_draft", AUDIT_STATUS_REJECTED);
        long rejectedTotal = articleService.count(rejectedCountQuery);

        LocalDateTime dayStart = LocalDate.now().atStartOfDay();

        QueryWrapper<Article> todaySubmittedQuery = nonDeletedArticleQuery();
        todaySubmittedQuery.eq("is_draft", AUDIT_STATUS_PENDING).ge("update_time", dayStart);
        long todaySubmittedTotal = articleService.count(todaySubmittedQuery);

        QueryWrapper<Article> todayReviewedQuery = nonDeletedArticleQuery();
        todayReviewedQuery.in("is_draft", List.of(AUDIT_STATUS_APPROVED, AUDIT_STATUS_REJECTED)).ge("update_time", dayStart);
        long todayReviewedTotal = articleService.count(todayReviewedQuery);

        Map<String, Object> result = new HashMap<>();
        result.put("records", rows);
        result.put("total", pageResult.getTotal());
        result.put("current", pageResult.getCurrent());
        result.put("size", pageResult.getSize());
        result.put("pendingTotal", pendingTotal);
        result.put("approvedTotal", approvedTotal);
        result.put("rejectedTotal", rejectedTotal);
        result.put("todaySubmittedTotal", todaySubmittedTotal);
        result.put("todayReviewedTotal", todayReviewedTotal);
        // Backward compatibility for existing frontend fields.
        result.put("todayApprovedTotal", todayReviewedTotal);
        result.put("todayPendingUpdatedTotal", todaySubmittedTotal);
        return result;
    }

    @Override
    // 分页查询后台用户列表，并补充角色与状态信息。
    public Map<String, Object> adminUserList(long page, long size, String status, String keyword) {
        QueryWrapper<User> query = nonDeletedUserQuery();

        String statusSafe = status == null ? "all" : status.trim().toLowerCase();
        if ("active".equals(statusSafe)) {
            query.eq("status", 1);
        } else if ("blocked".equals(statusSafe)) {
            query.eq("status", 0);
        }

        if (keyword != null && !keyword.trim().isEmpty()) {
            String k = keyword.trim();
            query.and(wrapper -> wrapper
                    .like("username", k)
                    .or().like("nickname", k)
                    .or().like("email", k)
                    .or().like("phone", k));
        }

        query.orderByDesc("create_time");

        IPage<User> pageResult = userMapper.selectPage(new Page<>(Math.max(page, 1), Math.max(size, 1)), query);
        List<Map<String, Object>> rows = pageResult.getRecords().stream().map(user -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", user.getId());
            row.put("account", safeText(user.getUsername()));
            row.put("nickname", safeText(user.getNickname()));
            row.put("email", safeText(user.getEmail()));
            row.put("phone", safeText(user.getPhone()));
            row.put("role", resolveUserRole(user.getId()));
            row.put("status", user.getStatus() != null && user.getStatus() == 1 ? "active" : "blocked");
            row.put("registerDate", formatDateTime(user.getCreateTime()));
            return row;
        }).collect(Collectors.toList());

        Map<String, Object> result = new HashMap<>();
        result.put("records", rows);
        result.put("total", pageResult.getTotal());
        result.put("current", pageResult.getCurrent());
        result.put("size", pageResult.getSize());
        return result;
    }

    @Override
    // 依据活跃度评分查询高活跃用户列表。
    public Map<String, Object> adminActiveUserList(long page, long size, String keyword) {
        Map<Long, Integer> activeUserScoreMap = buildActiveUserScoreMap(LocalDateTime.now().minusDays(activeUserWindowDays()));
        Set<Long> activeUserIds = new HashSet<>(activeUserScoreMap.keySet());

        long safePage = Math.max(page, 1);
        long safeSize = Math.max(size, 1);
        if (activeUserIds.isEmpty()) {
            Map<String, Object> empty = new HashMap<>();
            empty.put("records", Collections.emptyList());
            empty.put("total", 0L);
            empty.put("current", safePage);
            empty.put("size", safeSize);
            empty.put("activeUserWindowDays", activeUserWindowDays());
            empty.put("activeUserScoreThreshold", activeUserScoreThreshold());
            empty.put("activeUserScoreWeights", buildActiveUserScoreWeights());
            return empty;
        }

        QueryWrapper<User> query = nonDeletedUserQuery();
        query.eq("status", 1).in("id", activeUserIds);

        if (keyword != null && !keyword.trim().isEmpty()) {
            String k = keyword.trim();
            query.and(wrapper -> wrapper
                    .like("username", k)
                    .or().like("nickname", k)
                    .or().like("email", k)
                    .or().like("phone", k));
        }

        query.orderByDesc("update_time").orderByDesc("create_time");

        IPage<User> pageResult = userMapper.selectPage(new Page<>(safePage, safeSize), query);
        List<Map<String, Object>> rows = pageResult.getRecords().stream().map(user -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", user.getId());
            row.put("account", safeText(user.getUsername()));
            row.put("nickname", safeText(user.getNickname()));
            row.put("email", safeText(user.getEmail()));
            row.put("phone", safeText(user.getPhone()));
            row.put("role", resolveUserRole(user.getId()));
            row.put("status", "active");
            row.put("registerDate", formatDateTime(user.getCreateTime()));
            row.put("lastProfileUpdate", formatDateTime(user.getUpdateTime()));
            row.put("activeScore", activeUserScoreMap.getOrDefault(user.getId(), 0));
            return row;
        }).collect(Collectors.toList());

        Map<String, Object> result = new HashMap<>();
        result.put("records", rows);
        result.put("total", pageResult.getTotal());
        result.put("current", pageResult.getCurrent());
        result.put("size", pageResult.getSize());
        result.put("activeUserWindowDays", activeUserWindowDays());
        result.put("activeUserScoreThreshold", activeUserScoreThreshold());
        result.put("activeUserScoreWeights", buildActiveUserScoreWeights());
        return result;
    }
    @Override
    // 分页查询标签列表，并统计每个标签的使用情况。
    public Map<String, Object> adminTagList(long page, long size, String keyword) {
        QueryWrapper<Tag> query = new QueryWrapper<>();
        if (keyword != null && !keyword.trim().isEmpty()) {
            query.like("name", keyword.trim());
        }
        query.orderByAsc("id");

        IPage<Tag> pageResult = tagMapper.selectPage(new Page<>(Math.max(page, 1), Math.max(size, 1)), query);
        List<Tag> tags = pageResult.getRecords();

        Map<Long, Long> postCountByTag = new HashMap<>();
        List<Long> tagIds = tags.stream().map(Tag::getId).collect(Collectors.toList());
        if (!tagIds.isEmpty()) {
            QueryWrapper<ArticleTag> usageQuery = new QueryWrapper<>();
            usageQuery.select("tag_id", "COUNT(*) AS cnt").in("tag_id", tagIds).groupBy("tag_id");
            List<Map<String, Object>> usageRows = articleTagMapper.selectMaps(usageQuery);
            for (Map<String, Object> row : usageRows) {
                Long tagId = toLong(row.get("tag_id"));
                Long count = toLong(row.get("cnt"));
                if (tagId != null) {
                    postCountByTag.put(tagId, count == null ? 0L : count);
                }
            }
        }

        List<Map<String, Object>> rows = tags.stream().map(tag -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", tag.getId());
            row.put("name", safeText(tag.getName()));
            row.put("postCount", postCountByTag.getOrDefault(tag.getId(), 0L));
            row.put("createdDate", null);
            return row;
        }).collect(Collectors.toList());

        String hottestTag = "-";
        QueryWrapper<ArticleTag> hottestQuery = new QueryWrapper<>();
        hottestQuery.select("tag_id", "COUNT(*) AS cnt").groupBy("tag_id").orderByDesc("cnt").last("LIMIT 1");
        List<Map<String, Object>> hotRows = articleTagMapper.selectMaps(hottestQuery);
        if (!hotRows.isEmpty()) {
            Long hotTagId = toLong(hotRows.get(0).get("tag_id"));
            Tag hotTag = hotTagId == null ? null : tagMapper.selectById(hotTagId);
            if (hotTag != null && hotTag.getName() != null && !hotTag.getName().trim().isEmpty()) {
                hottestTag = hotTag.getName().trim();
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("records", rows);
        result.put("total", pageResult.getTotal());
        result.put("current", pageResult.getCurrent());
        result.put("size", pageResult.getSize());
        result.put("hottestTag", hottestTag);
        result.put("newThisWeek", null);
        return result;
    }

    // 统一处理单个用户的封禁或解封，并发送对应通知。
    private Map<String, Object> updateUserStatus(Long id, int status, String reason) {
        ensurePositiveId(id, "Invalid user id");

        User existed = userMapper.selectById(id);
        if (existed == null || isDeleted(existed.getIsDeleted())) {
            return Map.of("ok", false, "message", "User not found");
        }

        if (status == 0 && isAdminUser(id)) {
            throw new IllegalArgumentException("Admin account cannot be banned");
        }

        if (Objects.equals(existed.getStatus(), status)) {
            return Map.of("ok", true);
        }

        User user = new User();
        user.setId(id);
        user.setStatus(status);
        int rows = userMapper.updateById(user);
        boolean ok = rows > 0;
        String safeReason = trimToNull(reason);
        if (ok && status == 0) {
            notificationService.notifyAdminUserBanned(id, safeReason);
        } else if (ok && status == 1) {
            notificationService.notifyAdminUserUnbanned(id, safeReason);
        }
        return Map.of("ok", ok);
    }

    // 统计指定日期区间内的用户增长趋势。
    private Map<LocalDate, Long> buildUserTrend(LocalDate startDate, LocalDate endDate) {
        QueryWrapper<User> query = nonDeletedUserQuery();
        query.select("create_time")
                .ge("create_time", startDate.atStartOfDay())
                .lt("create_time", endDate.plusDays(1).atStartOfDay());

        List<User> users = userMapper.selectList(query);
        if (users == null || users.isEmpty()) {
            return Collections.emptyMap();
        }

        return users.stream()
                .map(User::getCreateTime)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(LocalDateTime::toLocalDate, Collectors.counting()));
    }

    // 统计指定日期区间内的发文趋势。
    private Map<LocalDate, Long> buildArticleTrend(LocalDate startDate, LocalDate endDate) {
        QueryWrapper<Article> query = nonDeletedArticleQuery();
        query.select("create_time")
                .ge("create_time", startDate.atStartOfDay())
                .lt("create_time", endDate.plusDays(1).atStartOfDay());

        List<Article> articles = articleService.list(query);
        if (articles == null || articles.isEmpty()) {
            return Collections.emptyMap();
        }

        return articles.stream()
                .map(Article::getCreateTime)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(LocalDateTime::toLocalDate, Collectors.counting()));
    }

    // 统计指定日期区间内的评论增长趋势。
    private Map<LocalDate, Long> buildCommentTrend(LocalDate startDate, LocalDate endDate) {
        QueryWrapper<Comment> query = new QueryWrapper<>();
        query.select("create_time")
                .ge("create_time", startDate.atStartOfDay())
                .lt("create_time", endDate.plusDays(1).atStartOfDay());

        List<Comment> comments = commentMapper.selectList(query);
        if (comments == null || comments.isEmpty()) {
            return Collections.emptyMap();
        }

        return comments.stream()
                .map(Comment::getCreateTime)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(LocalDateTime::toLocalDate, Collectors.counting()));
    }

    // 构建未删除文章的基础查询条件。
    private QueryWrapper<Article> nonDeletedArticleQuery() {
        QueryWrapper<Article> query = new QueryWrapper<>();
        query.and(wrapper -> wrapper.isNull("is_deleted").or().eq("is_deleted", 0));
        return query;
    }

    // 构建未删除用户的基础查询条件。
    private QueryWrapper<User> nonDeletedUserQuery() {
        QueryWrapper<User> query = new QueryWrapper<>();
        query.and(wrapper -> wrapper.isNull("is_deleted").or().eq("is_deleted", 0));
        return query;
    }

    // 解析用户的主要角色名称，供后台表格展示。
    private String resolveUserRole(Long userId) {
        if (userId == null) {
            return "Unknown";
        }

        List<Role> roles = roleMapper.findByUserId(userId);
        if (roles == null || roles.isEmpty()) {
            return "Unknown";
        }

        for (Role role : roles) {
            if (role != null && "ADMIN".equalsIgnoreCase(role.getCode())) {
                return role.getName() != null && !role.getName().trim().isEmpty() ? role.getName().trim() : "ADMIN";
            }
        }

        Role first = roles.get(0);
        if (first != null && first.getName() != null && !first.getName().trim().isEmpty()) {
            return first.getName().trim();
        }
        return "Unknown";
    }

    // 判断目标用户是否具备管理员角色，防止误操作管理员账号。
    private boolean isAdminUser(Long userId) {
        List<Role> roles = roleMapper.findByUserId(userId);
        if (roles == null || roles.isEmpty()) {
            return false;
        }

        for (Role role : roles) {
            if (role != null && "ADMIN".equalsIgnoreCase(role.getCode())) {
                return true;
            }
        }
        return false;
    }

    // 为后台文章列表补齐作者、标签和审核展示元信息。
    private void enrichArticleMeta(List<Article> articles) {
        if (articles == null || articles.isEmpty()) {
            return;
        }

        Set<Long> userIds = new HashSet<>();
        Set<Long> articleIds = new HashSet<>();
        for (Article article : articles) {
            if (article.getUserId() != null) {
                userIds.add(article.getUserId());
            }
            if (article.getId() != null) {
                articleIds.add(article.getId());
            }
        }

        Map<Long, User> userMap = new HashMap<>();
        if (!userIds.isEmpty()) {
            List<User> users = userMapper.selectBatchIds(userIds);
            userMap = users.stream().collect(Collectors.toMap(User::getId, user -> user, (a, b) -> a));
        }

        Map<Long, List<Long>> articleTagIdMap = new HashMap<>();
        Set<Long> allTagIds = new HashSet<>();
        if (!articleIds.isEmpty()) {
            QueryWrapper<ArticleTag> relationQuery = new QueryWrapper<>();
            relationQuery.in("article_id", articleIds);
            List<ArticleTag> relations = articleTagMapper.selectList(relationQuery);
            for (ArticleTag relation : relations) {
                if (relation.getArticleId() == null || relation.getTagId() == null) {
                    continue;
                }
                articleTagIdMap.computeIfAbsent(relation.getArticleId(), key -> new ArrayList<>()).add(relation.getTagId());
                allTagIds.add(relation.getTagId());
            }
        }

        Map<Long, String> tagNameMap = new HashMap<>();
        if (!allTagIds.isEmpty()) {
            List<Tag> tags = tagMapper.selectBatchIds(allTagIds);
            tagNameMap = tags.stream().collect(Collectors.toMap(Tag::getId, Tag::getName, (a, b) -> a));
        }

        for (Article article : articles) {
            User author = userMap.get(article.getUserId());
            if (author != null) {
                article.setAuthorName(author.getNickname() != null && !author.getNickname().trim().isEmpty()
                        ? author.getNickname().trim()
                        : safeText(author.getUsername()));
                article.setAuthorAvatar(author.getAvatar());
            }

            List<Long> tagIds = articleTagIdMap.getOrDefault(article.getId(), Collections.emptyList());
            List<String> tagNames = tagIds.stream()
                    .map(tagNameMap::get)
                    .filter(name -> name != null && !name.trim().isEmpty())
                    .distinct()
                    .collect(Collectors.toList());
            article.setTags(tagNames);
        }
    }

    // 统计高频标签分布，供后台图表展示。
    private List<Map<String, Object>> buildTagDistribution(int limit) {
        QueryWrapper<ArticleTag> query = new QueryWrapper<>();
        query.select("tag_id", "COUNT(*) AS cnt")
                .groupBy("tag_id")
                .orderByDesc("cnt")
                .last("LIMIT " + Math.max(limit, 1));

        List<Map<String, Object>> rows = articleTagMapper.selectMaps(query);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> tagIds = rows.stream().map(row -> toLong(row.get("tag_id"))).filter(Objects::nonNull)
                .collect(Collectors.toList());
        Map<Long, String> tagNameMap = new HashMap<>();
        if (!tagIds.isEmpty()) {
            List<Tag> tags = tagMapper.selectBatchIds(tagIds);
            tagNameMap = tags.stream().collect(Collectors.toMap(Tag::getId, Tag::getName, (a, b) -> a));
        }

        long total = rows.stream().map(row -> toLong(row.get("cnt"))).filter(Objects::nonNull).mapToLong(v -> v).sum();

        List<Map<String, Object>> distribution = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Long tagId = toLong(row.get("tag_id"));
            Long count = toLong(row.get("cnt"));
            if (tagId == null || count == null) {
                continue;
            }
            String name = tagNameMap.getOrDefault(tagId, "未知标签");
            BigDecimal ratio = total <= 0
                    ? BigDecimal.ZERO
                    : BigDecimal.valueOf(count * 100.0 / total).setScale(1, RoundingMode.HALF_UP);

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("tagId", tagId);
            item.put("name", name);
            item.put("count", count);
            item.put("ratio", ratio.doubleValue());
            distribution.add(item);
        }
        return distribution;
    }

    // 把全局 AI 配置记录转换为前端可直接消费的结构。
    private Map<String, Object> toAiConfigPayload(SystemConfig config) {
        if (config == null) {
            return defaultAiConfigPayload();
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", config.getId());
        payload.putAll(readJsonMap(config.getConfigValue()));
        payload.put("providerName", stringValue(payload.get("providerName"), "OpenAI Compatible"));
        payload.put("modelName", stringValue(payload.get("modelName"), safeText(config.getConfigName())));
        payload.put("modelCode", stringValue(payload.get("modelCode"), safeText(config.getConfigKey())));
        payload.put("websiteUrl", stringValue(payload.get("websiteUrl"), ""));
        payload.put("endpoint", stringValue(payload.get("endpoint"), ""));
        payload.put("apiKeyMasked", maskApiKey(stringValue(payload.get("apiKey"), "")));
        payload.remove("apiKey");
        payload.put("temperature", toDoubleValue(payload.get("temperature"), 0.7D));
        payload.put("maxTokens", toIntValue(payload.get("maxTokens"), 2048));
        payload.put("requestTimeoutSeconds", toIntValue(payload.get("requestTimeoutSeconds"), 120));
        payload.put("maxRetryCount", toIntValue(payload.get("maxRetryCount"), 2));
        payload.put("enabled", toBooleanValue(payload.get("enabled"), "enabled".equalsIgnoreCase(safeText(config.getStatus())) || safeText(config.getStatus()).isEmpty()));
        payload.put("description", stringValue(payload.get("description"), safeText(config.getDescription())));
        payload.put("updatedAt", formatDateTime(config.getUpdateTime() != null ? config.getUpdateTime() : config.getCreateTime()));
        return payload;
    }

    // 返回缺少数据库配置时的默认全局 AI 配置模板。
    private Map<String, Object> defaultAiConfigPayload() {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("id", null);
        config.put("providerName", "OpenAI Compatible");
        config.put("modelName", "");
        config.put("modelCode", "");
        config.put("websiteUrl", "");
        config.put("endpoint", "");
        config.put("apiKeyMasked", "");
        config.put("temperature", 0.4D);
        config.put("maxTokens", 1200);
        config.put("requestTimeoutSeconds", 120);
        config.put("maxRetryCount", 2);
        config.put("enabled", true);
        config.put("description", "");
        config.put("updatedAt", "");
        return config;
    }

    // 对全局 AI 配置入参做基础规整，保证保存时字段稳定。
    private Map<String, Object> normalizeAiConfigPayload(Map<String, Object> payload, Map<String, Object> existingPayload) {
        Map<String, Object> fallback = defaultAiConfigPayload();
        Map<String, Object> source = payload == null ? Collections.emptyMap() : payload;
        Map<String, Object> existing = existingPayload == null ? Collections.emptyMap() : existingPayload;
        String currentApiKey = stringValue(existing.get("apiKey"), "");
        String nextApiKeyInput = stringValue(source.get("apiKey"), "");
        String resolvedApiKey = resolveApiKeyValue(nextApiKeyInput, currentApiKey);

        Map<String, Object> normalized = new LinkedHashMap<>();
        normalized.put("providerName", stringValue(source.get("providerName"), stringValue(fallback.get("providerName"), "OpenAI Compatible")));
        normalized.put("modelName", stringValue(source.get("modelName"), stringValue(fallback.get("modelName"), "未命名模型")));
        normalized.put("modelCode", stringValue(source.get("modelCode"), stringValue(fallback.get("modelCode"), "model-code")));
        normalized.put("websiteUrl", stringValue(source.get("websiteUrl"), stringValue(existing.get("websiteUrl"), stringValue(fallback.get("websiteUrl"), ""))));
        normalized.put("endpoint", stringValue(source.get("endpoint"), stringValue(fallback.get("endpoint"), "")));
        normalized.put("apiKey", resolvedApiKey);
        normalized.put("temperature", toDoubleValue(source.get("temperature"), toDoubleValue(fallback.get("temperature"), 0.7D)));
        normalized.put("maxTokens", toIntValue(source.get("maxTokens"), toIntValue(fallback.get("maxTokens"), 2048)));
        normalized.put("requestTimeoutSeconds", Math.max(30, Math.min(toIntValue(source.get("requestTimeoutSeconds"), toIntValue(existing.get("requestTimeoutSeconds"), 120)), 240)));
        normalized.put("maxRetryCount", Math.max(0, Math.min(toIntValue(source.get("maxRetryCount"), toIntValue(existing.get("maxRetryCount"), 2)), 3)));
        normalized.put("enabled", toBooleanValue(source.get("enabled"), true));
        normalized.put("description", stringValue(source.get("description"), stringValue(fallback.get("description"), "")));
        return normalized;
    }

    private String resolveApiKeyValue(String nextInput, String currentValue) {
        String candidate = nextInput == null ? "" : nextInput.trim();
        if (candidate.isEmpty() || looksMaskedApiKey(candidate)) {
            return currentValue == null ? "" : currentValue.trim();
        }
        return candidate;
    }

    private boolean looksMaskedApiKey(String value) {
        return value != null && value.contains("*");
    }

    private AiModelRuntimeConfigService.RuntimeConfig toRuntimeConfig(Map<String, Object> payload) {
        return new AiModelRuntimeConfigService.RuntimeConfig(
                stringValue(payload.get("providerName"), "OpenAI Compatible"),
                stringValue(payload.get("websiteUrl"), ""),
                normalizeBaseUrl(stringValue(payload.get("endpoint"), "")),
                stringValue(payload.get("apiKey"), ""),
                stringValue(payload.get("modelCode"), stringValue(payload.get("modelName"), "")),
                Math.max(30, Math.min(toIntValue(payload.get("requestTimeoutSeconds"), 120), 240)),
                Math.max(0, Math.min(toIntValue(payload.get("maxRetryCount"), 2), 3)),
                Math.max(200, Math.min(toIntValue(payload.get("maxTokens"), 1200), 4000)),
                toDoubleValue(payload.get("temperature"), 0.4D));
    }

    private void validateRuntimeConfigForTest(AiModelRuntimeConfigService.RuntimeConfig runtimeConfig) {
        if (runtimeConfig.baseUrl() == null || runtimeConfig.baseUrl().isBlank()) {
            throw new IllegalArgumentException("请先填写 API 请求地址");
        }
        if (runtimeConfig.apiKey() == null || runtimeConfig.apiKey().isBlank()) {
            throw new IllegalArgumentException("请先填写 API Key");
        }
        if (runtimeConfig.model() == null || runtimeConfig.model().isBlank()) {
            throw new IllegalArgumentException("请先填写模型名称（接口 model）");
        }
    }

    private String requestAiConfigTest(AiModelRuntimeConfigService.RuntimeConfig runtimeConfig) {
        try {
            ObjectNode payload = objectMapper.createObjectNode();
            payload.put("model", runtimeConfig.model());
            payload.put("temperature", Math.max(0D, Math.min(runtimeConfig.temperature(), 1.5D)));
            payload.put("max_tokens", Math.max(32, Math.min(runtimeConfig.maxTokens(), 128)));

            ArrayNode messages = payload.putArray("messages");
            ObjectNode systemMessage = messages.addObject();
            systemMessage.put("role", "system");
            systemMessage.put("content", "你是一个配置联调助手。");
            ObjectNode userMessage = messages.addObject();
            userMessage.put("role", "user");
            userMessage.put("content", "请仅回复：配置测试成功");

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(runtimeConfig.baseUrl() + "/chat/completions"))
                    .timeout(Duration.ofSeconds(runtimeConfig.timeoutSeconds()))
                    .header("Authorization", "Bearer " + runtimeConfig.apiKey())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 400) {
                throw new IllegalStateException("测试失败，AI 服务返回状态码 " + response.statusCode());
            }

            JsonNode root = objectMapper.readTree(response.body());
            String content = root.path("choices").path(0).path("message").path("content").asText("").trim();
            if (!StringUtils.hasText(content)) {
                throw new IllegalStateException("测试失败，AI 服务已连接但未返回有效内容");
            }
            return stripMarkdownCodeFence(content);
        } catch (HttpTimeoutException ex) {
            throw new IllegalStateException("测试超时，请检查接口地址或稍后重试", ex);
        } catch (ConnectException ex) {
            throw new IllegalStateException("连接失败，请检查 API 请求地址是否可访问", ex);
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("测试失败，请检查配置或稍后重试", ex);
        }
    }

    private String normalizeBaseUrl(String value) {
        String normalized = safeText(value);
        if (normalized.endsWith("/chat/completions")) {
            normalized = normalized.substring(0, normalized.length() - "/chat/completions".length());
        }
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private String stripMarkdownCodeFence(String raw) {
        String text = safeText(raw);
        if (text.startsWith("```")) {
            int firstLineBreak = text.indexOf('\n');
            if (firstLineBreak >= 0) {
                text = text.substring(firstLineBreak + 1);
            }
        }
        if (text.endsWith("```")) {
            text = text.substring(0, text.length() - 3).trim();
        }
        return text.trim();
    }

    private SystemConfig findPrimaryAiConfig() {
        QueryWrapper<SystemConfig> query = new QueryWrapper<>();
        query.eq("config_group", CONFIG_GROUP_AI_MODEL)
                .orderByAsc("id");
        List<SystemConfig> configs = systemConfigMapper.selectList(query);
        if (configs == null || configs.isEmpty()) {
            return null;
        }
        for (SystemConfig config : configs) {
            if (config != null && CONFIG_KEY_GLOBAL_AI.equalsIgnoreCase(safeText(config.getConfigKey()))) {
                return config;
            }
        }
        return configs.get(0);
    }

    private SystemConfig resolveOrCreateAiConfigRecord() {
        SystemConfig config = findPrimaryAiConfig();
        if (config != null) {
            return config;
        }

        SystemConfig created = new SystemConfig();
        created.setConfigGroup(CONFIG_GROUP_AI_MODEL);
        created.setConfigKey(CONFIG_KEY_GLOBAL_AI);
        created.setConfigName("全局 AI 配置");
        created.setDescription("全站统一 AI 运行时配置");
        created.setValueType("json");
        return created;
    }

    private String maskApiKey(String apiKey) {
        String value = apiKey == null ? "" : apiKey.trim();
        if (value.isEmpty()) {
            return "";
        }
        if (value.length() <= 7) {
            return "*".repeat(value.length());
        }
        return value.substring(0, 3) + "*".repeat(Math.max(1, value.length() - 7)) + value.substring(value.length() - 4);
    }

    // 返回缺省系统设置。
    private Map<String, Object> defaultSystemSettings() {
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("siteName", "智学 AI 社区");
        settings.put("siteSlogan", "让学习、创作与协作在同一条工作流里完成闭环。");
        settings.put("registrationMode", "open");
        settings.put("aiDefaultProvider", "OpenAI Compatible");
        settings.put("autoReviewThreshold", 78);
        settings.put("uploadLimitMb", 512);
        settings.put("allowComment", true);
        settings.put("emailNotify", true);
        settings.put("messageNotify", true);
        settings.put("maintenanceMode", false);
        settings.put("auditKeywords", List.of("广告导流", "辱骂攻击", "违规课程售卖"));
        return settings;
    }

    // 把数据库里的系统设置项合并成前端页面所需的结构。
    private Map<String, Object> mergeSystemSettings(List<SystemConfig> configs) {
        Map<String, Object> settings = new LinkedHashMap<>(defaultSystemSettings());
        for (SystemConfig config : configs) {
            if (config == null || config.getConfigKey() == null || config.getConfigKey().trim().isEmpty()) {
                continue;
            }
            settings.put(config.getConfigKey(), parseConfigValue(config.getConfigValue(), config.getValueType()));
        }
        return normalizeSystemSettingsPayload(settings);
    }

    // 对系统设置入参做规整，保证字段类型与默认值稳定。
    private Map<String, Object> normalizeSystemSettingsPayload(Map<String, Object> payload) {
        Map<String, Object> defaults = defaultSystemSettings();
        Map<String, Object> source = payload == null ? Collections.emptyMap() : payload;

        Map<String, Object> normalized = new LinkedHashMap<>();
        normalized.put("siteName", stringValue(source.get("siteName"), stringValue(defaults.get("siteName"), "智学 AI 社区")));
        normalized.put("siteSlogan", stringValue(source.get("siteSlogan"), stringValue(defaults.get("siteSlogan"), "")));
        normalized.put("registrationMode", normalizeRegistrationMode(stringValue(source.get("registrationMode"), stringValue(defaults.get("registrationMode"), "open"))));
        normalized.put("aiDefaultProvider", stringValue(source.get("aiDefaultProvider"), stringValue(defaults.get("aiDefaultProvider"), "OpenAI Compatible")));
        normalized.put("autoReviewThreshold", Math.max(0, Math.min(100, toIntValue(source.get("autoReviewThreshold"), toIntValue(defaults.get("autoReviewThreshold"), 78)))));
        normalized.put("uploadLimitMb", Math.max(10, toIntValue(source.get("uploadLimitMb"), toIntValue(defaults.get("uploadLimitMb"), 256))));
        normalized.put("allowComment", toBooleanValue(source.get("allowComment"), toBooleanValue(defaults.get("allowComment"), true)));
        normalized.put("emailNotify", toBooleanValue(source.get("emailNotify"), toBooleanValue(defaults.get("emailNotify"), true)));
        normalized.put("messageNotify", toBooleanValue(source.get("messageNotify"), toBooleanValue(defaults.get("messageNotify"), true)));
        normalized.put("maintenanceMode", toBooleanValue(source.get("maintenanceMode"), toBooleanValue(defaults.get("maintenanceMode"), false)));
        normalized.put("auditKeywords", normalizeStringList(source.get("auditKeywords"), normalizeStringList(defaults.get("auditKeywords"), Collections.emptyList())));
        return normalized;
    }

    // 按 key 把系统设置写回数据库，没有记录时直接创建。
    private void upsertSystemSetting(String key, String name, Object value, String valueType, String description) {
        QueryWrapper<SystemConfig> query = new QueryWrapper<>();
        query.eq("config_group", CONFIG_GROUP_SYSTEM_SETTINGS)
                .eq("config_key", key)
                .last("LIMIT 1");

        SystemConfig config = systemConfigMapper.selectOne(query);
        if (config == null) {
            config = new SystemConfig();
            config.setConfigGroup(CONFIG_GROUP_SYSTEM_SETTINGS);
            config.setConfigKey(key);
        }

        config.setConfigName(name);
        config.setValueType(valueType);
        config.setDescription(description);
        config.setStatus("enabled");
        config.setConfigValue(writeConfigValue(value, valueType));

        if (config.getId() == null) {
            systemConfigMapper.insert(config);
        } else {
            systemConfigMapper.updateById(config);
        }
    }

    // 按 valueType 把配置值序列化成数据库可存储的字符串。
    private String writeConfigValue(Object value, String valueType) {
        if ("json".equalsIgnoreCase(valueType)) {
            return writeJson(value);
        }
        return value == null ? "" : String.valueOf(value);
    }

    // 按 valueType 把数据库配置值解析回 Java 结构。
    private Object parseConfigValue(String configValue, String valueType) {
        if ("boolean".equalsIgnoreCase(valueType)) {
            return toBooleanValue(configValue, false);
        }
        if ("number".equalsIgnoreCase(valueType)) {
            return toIntValue(configValue, 0);
        }
        if ("json".equalsIgnoreCase(valueType)) {
            return normalizeStringList(readJsonList(configValue), Collections.emptyList());
        }
        return safeText(configValue);
    }

    // 将对象安全序列化为 JSON 字符串。
    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value == null ? Collections.emptyMap() : value);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Failed to write config json", ex);
        }
    }

    // 把 JSON 对象解析为 Map；非法 JSON 时返回空 Map。
    private Map<String, Object> readJsonMap(String value) {
        if (value == null || value.trim().isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(value, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception ex) {
            return Collections.emptyMap();
        }
    }

    // 把 JSON 数组解析为字符串列表；非法 JSON 时返回空列表。
    private List<String> readJsonList(String value) {
        if (value == null || value.trim().isEmpty()) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(value, new TypeReference<List<String>>() {
            });
        } catch (Exception ex) {
            return Collections.emptyList();
        }
    }

    // 规整字符串列表，允许输入为 JSON 数组、普通列表或逗号分隔文本。
    private List<String> normalizeStringList(Object value, List<String> fallback) {
        if (value == null) {
            return fallback;
        }

        List<String> result = new ArrayList<>();
        if (value instanceof Iterable<?>) {
            for (Object item : (Iterable<?>) value) {
                String text = stringValue(item, null);
                if (text != null && !text.isEmpty()) {
                    result.add(text);
                }
            }
        } else {
            String raw = stringValue(value, null);
            if (raw != null) {
                for (String item : raw.split("[,，\\n]")) {
                    String text = stringValue(item, null);
                    if (text != null && !text.isEmpty()) {
                        result.add(text);
                    }
                }
            }
        }

        return result.isEmpty() ? fallback : result;
    }

    // 读取字符串值并在空值时使用 fallback。
    private String stringValue(Object value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? fallback : text;
    }

    // 读取布尔值，支持 boolean、数字和字符串三类输入。
    private boolean toBooleanValue(Object value, boolean fallback) {
        if (value == null) {
            return fallback;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return fallback;
        }
        return "true".equalsIgnoreCase(text) || "1".equals(text) || "enabled".equalsIgnoreCase(text);
    }

    // 读取整型值，异常时回退到默认值。
    private int toIntValue(Object value, int fallback) {
        if (value == null) {
            return fallback;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        try {
            return (int) Math.round(Double.parseDouble(String.valueOf(value).trim()));
        } catch (Exception ex) {
            return fallback;
        }
    }

    // 读取浮点值，异常时回退到默认值。
    private double toDoubleValue(Object value, double fallback) {
        if (value == null) {
            return fallback;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(value).trim());
        } catch (Exception ex) {
            return fallback;
        }
    }

    // 规整注册模式，避免出现页面未识别的值。
    private String normalizeRegistrationMode(String value) {
        String mode = stringValue(value, "open");
        if ("invite".equalsIgnoreCase(mode) || "closed".equalsIgnoreCase(mode)) {
            return mode.toLowerCase();
        }
        return "open";
    }

    // 组装系统日志页所需的标准日志结构。
    private Map<String, Object> buildSystemLogEntry(Long id,
                                                    String level,
                                                    String title,
                                                    String source,
                                                    String detail,
                                                    LocalDateTime createdAt,
                                                    String status) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", id);
        item.put("level", stringValue(level, "info"));
        item.put("title", stringValue(title, "未命名日志"));
        item.put("source", stringValue(source, "runtime.monitor"));
        item.put("detail", stringValue(detail, ""));
        item.put("createdAt", formatDateTime(createdAt));
        item.put("status", stringValue(status, "已记录"));
        return item;
    }

    // 把文章草稿或审核字段转换成后台统一的状态文本。
    private String toAuditStatus(Integer isDraft) {
        if (Objects.equals(isDraft, AUDIT_STATUS_PENDING)) {
            return "pending";
        }
        if (Objects.equals(isDraft, AUDIT_STATUS_REJECTED)) {
            return "rejected";
        }
        if (Objects.equals(isDraft, AUDIT_STATUS_DRAFT)) {
            return "draft";
        }
        return "approved";
    }

    // 格式化时间字段，供后台接口直接输出字符串。
    private String formatDateTime(LocalDateTime value) {
        return value == null ? "-" : value.toString().replace('T', ' ');
    }

    // 保证待审核内容在审核列表里优先展示，其次再按最新时间倒序排列。
    private Comparator<Article> adminReviewOrderComparator() {
        return Comparator
                .comparingInt((Article article) -> reviewQueueRank(article == null ? null : article.getIsDraft()))
                .thenComparing(
                        Article::getCreateTime,
                        Comparator.nullsLast(Comparator.reverseOrder())
                )
                .thenComparing(
                        Article::getId,
                        Comparator.nullsLast(Comparator.reverseOrder())
                );
    }

    // 审核队列排序权重：待审核 > 已通过 > 已驳回 > 其他。
    private int reviewQueueRank(Integer isDraft) {
        if (Objects.equals(isDraft, AUDIT_STATUS_PENDING)) {
            return 0;
        }
        if (Objects.equals(isDraft, AUDIT_STATUS_APPROVED)) {
            return 1;
        }
        if (Objects.equals(isDraft, AUDIT_STATUS_REJECTED)) {
            return 2;
        }
        return 3;
    }

    // 对可空文本做安全规整，避免出现空指针或脏值。
    private String safeText(String value) {
        return value == null ? "" : value;
    }

    // 把通用对象安全转换为 Long。
    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }




    // 读取活跃用户统计窗口天数配置。
    private int activeUserWindowDays() {
        int value = adminActiveUserProperties == null ? 30 : adminActiveUserProperties.getWindowDays();
        return value <= 0 ? 30 : value;
    }

    // 读取活跃用户入榜分数阈值。
    private int activeUserScoreThreshold() {
        int value = adminActiveUserProperties == null ? 3 : adminActiveUserProperties.getScoreThreshold();
        return value <= 0 ? 1 : value;
    }

    // 读取资料更新行为的活跃分值。
    private int activeUserProfileUpdateScore() {
        int value = adminActiveUserProperties == null ? 2 : adminActiveUserProperties.getProfileUpdateScore();
        return value <= 0 ? 1 : value;
    }

    // 读取文章相关行为的活跃分值。
    private int activeUserArticleUpdateScore() {
        int value = adminActiveUserProperties == null ? 3 : adminActiveUserProperties.getArticleUpdateScore();
        return value <= 0 ? 1 : value;
    }

    // 读取评论创建行为的活跃分值。
    private int activeUserCommentCreateScore() {
        int value = adminActiveUserProperties == null ? 1 : adminActiveUserProperties.getCommentCreateScore();
        return value <= 0 ? 1 : value;
    }
    // 基于多类行为事件累计每个用户的活跃度分数。
    private Map<Long, Integer> buildActiveUserScoreMap(LocalDateTime since) {
        if (since == null) {
            return Collections.emptyMap();
        }

        Map<Long, Integer> scoreByUserId = new HashMap<>();

        QueryWrapper<User> profileActiveQuery = nonDeletedUserQuery();
        profileActiveQuery.eq("status", 1)
                .ge("update_time", since)
                .select("id");
        List<User> profileActiveUsers = userMapper.selectList(profileActiveQuery);
        for (User user : profileActiveUsers) {
            addScore(scoreByUserId, user == null ? null : user.getId(), activeUserProfileUpdateScore());
        }

        QueryWrapper<Article> articleActiveQuery = nonDeletedArticleQuery();
        articleActiveQuery.select("user_id", "COUNT(*) AS cnt")
                .ge("update_time", since)
                .groupBy("user_id");
        List<Map<String, Object>> articleActiveRows = articleService.listMaps(articleActiveQuery);
        for (Map<String, Object> row : articleActiveRows) {
            Long userId = toLong(row.get("user_id"));
            Long count = toLong(row.get("cnt"));
            if (count != null && count > 0) {
                addScore(scoreByUserId, userId, count * activeUserArticleUpdateScore());
            }
        }

        QueryWrapper<Comment> commentActiveQuery = new QueryWrapper<>();
        commentActiveQuery.select("user_id", "COUNT(*) AS cnt")
                .ge("create_time", since)
                .groupBy("user_id");
        List<Map<String, Object>> commentActiveRows = commentMapper.selectMaps(commentActiveQuery);
        for (Map<String, Object> row : commentActiveRows) {
            Long userId = toLong(row.get("user_id"));
            Long count = toLong(row.get("cnt"));
            if (count != null && count > 0) {
                addScore(scoreByUserId, userId, count * activeUserCommentCreateScore());
            }
        }

        if (scoreByUserId.isEmpty()) {
            return Collections.emptyMap();
        }

        QueryWrapper<User> finalActiveQuery = nonDeletedUserQuery();
        finalActiveQuery.eq("status", 1)
                .in("id", scoreByUserId.keySet())
                .select("id");

        List<User> activeUsers = userMapper.selectList(finalActiveQuery);
        Map<Long, Integer> finalScoreMap = new HashMap<>();
        for (User user : activeUsers) {
            Long userId = user == null ? null : user.getId();
            if (userId == null) {
                continue;
            }
            int score = scoreByUserId.getOrDefault(userId, 0);
            if (score >= activeUserScoreThreshold()) {
                finalScoreMap.put(userId, score);
            }
        }
        return finalScoreMap;
    }

    // 向用户活跃度映射中累加单项分值。
    private void addScore(Map<Long, Integer> scoreByUserId, Long userId, long delta) {
        if (scoreByUserId == null || userId == null || delta <= 0) {
            return;
        }
        int current = scoreByUserId.getOrDefault(userId, 0);
        long next = current + delta;
        scoreByUserId.put(userId, next > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) next);
    }

    // 输出活跃度评分权重明细，供前端说明计算口径。
    private Map<String, Integer> buildActiveUserScoreWeights() {
        Map<String, Integer> weights = new LinkedHashMap<>();
        weights.put("profileUpdate", activeUserProfileUpdateScore());
        weights.put("articleUpdate", activeUserArticleUpdateScore());
        weights.put("commentCreate", activeUserCommentCreateScore());
        return weights;
    }

    // 校验邮箱在其他未删除用户中是否已被占用。
    private void ensureEmailAvailable(Long userId, String email) {
        if (email == null) {
            return;
        }

        QueryWrapper<User> query = new QueryWrapper<>();
        query.eq("email", email)
                .ne("id", userId)
                .and(wrapper -> wrapper.isNull("is_deleted").or().eq("is_deleted", 0));
        User existed = userMapper.selectOne(query);
        if (existed != null) {
            throw new IllegalArgumentException("Email already in use");
        }
    }

    // 校验手机号在其他未删除用户中是否已被占用。
    private void ensurePhoneAvailable(Long userId, String phone) {
        if (phone == null) {
            return;
        }

        QueryWrapper<User> query = new QueryWrapper<>();
        query.eq("phone", phone)
                .ne("id", userId)
                .and(wrapper -> wrapper.isNull("is_deleted").or().eq("is_deleted", 0));
        User existed = userMapper.selectOne(query);
        if (existed != null) {
            throw new IllegalArgumentException("Phone already in use");
        }
    }

    // 把可空文本裁剪后转成标准空值表示。
    private String normalizeNullableText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
    // 规整标签名称并校验不能为空。
    private String normalizeTagName(String name) {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty()) {
            throw new IllegalArgumentException("Tag name cannot be empty");
        }
        return n;
    }

    // 把空白字符串统一转换为 null。
    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    // 对 ID 列表去空、去重并过滤非法值。
    private List<Long> normalizeIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        return ids.stream()
                .filter(Objects::nonNull)
                .filter(id -> id > 0)
                .distinct()
                .collect(Collectors.toList());
    }

    // 判断逻辑删除标记是否为已删除。
    private boolean isDeleted(Integer isDeleted) {
        return isDeleted != null && isDeleted == 1;
    }

    // 校验主键 ID 是否为有效正数。
    private void ensurePositiveId(Long id, String message) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(message);
        }
    }
}
