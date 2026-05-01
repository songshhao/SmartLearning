package com.smartlearing.smartlearning.modules.admin.service;

/**
 * 文件说明：管理员实时事件服务，对内容审核队列的实时变更进行广播。
 */
public interface AdminRealtimeService {

    // 广播“有新的待审核内容进入队列”事件。
    void notifyPendingReviewCreated();

    // 广播“审核队列已变化”事件，例如审核通过、驳回或删除。
    void notifyReviewQueueUpdated();
}
