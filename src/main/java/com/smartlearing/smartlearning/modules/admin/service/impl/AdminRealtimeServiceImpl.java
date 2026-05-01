package com.smartlearing.smartlearning.modules.admin.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.smartlearing.smartlearning.modules.admin.service.AdminRealtimeService;
import com.smartlearing.smartlearning.modules.article.entity.Article;
import com.smartlearing.smartlearning.modules.article.service.ArticleService;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 文件说明：管理员实时事件服务实现，负责把审核队列变化广播给管理端。
 */
@Service
public class AdminRealtimeServiceImpl implements AdminRealtimeService {

    private static final int AUDIT_STATUS_PENDING = 1;
    private static final String ADMIN_REVIEW_TOPIC = "/topic/admin/content-review";

    private final ArticleService articleService;
    private final SimpMessagingTemplate messagingTemplate;

    public AdminRealtimeServiceImpl(ArticleService articleService, SimpMessagingTemplate messagingTemplate) {
        this.articleService = articleService;
        this.messagingTemplate = messagingTemplate;
    }

    @Override
    // 广播新增待审核内容事件，让管理端及时刷新队列并显示提醒。
    public void notifyPendingReviewCreated() {
        broadcastQueueEvent(
                "CONTENT_REVIEW_PENDING_CREATED",
                "有新的内容进入待审核队列。"
        );
    }

    @Override
    // 广播审核队列变更事件，让多个管理端页面保持同频。
    public void notifyReviewQueueUpdated() {
        broadcastQueueEvent(
                "CONTENT_REVIEW_QUEUE_UPDATED",
                "内容审核队列已更新。"
        );
    }

    // 统一组装审核队列实时载荷，并附带最新待审数量。
    private void broadcastQueueEvent(String code, String message) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("code", code);
        payload.put("message", message);
        payload.put("pendingTotal", countPendingArticles());
        payload.put("updatedAt", System.currentTimeMillis());
        messagingTemplate.convertAndSend(ADMIN_REVIEW_TOPIC, payload);
    }

    // 统计当前未删除且待审核的内容数量，供管理端红点与列表刷新使用。
    private long countPendingArticles() {
        QueryWrapper<Article> query = new QueryWrapper<>();
        query.eq("is_deleted", 0);
        query.eq("is_draft", AUDIT_STATUS_PENDING);
        return articleService.count(query);
    }
}
