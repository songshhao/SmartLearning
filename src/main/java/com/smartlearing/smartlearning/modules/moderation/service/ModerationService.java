package com.smartlearing.smartlearning.modules.moderation.service;
/**
 * 文件说明：Moderation 服务接口，定义 内容审核模块的业务能力。
 */

public interface ModerationService {
    boolean shouldPublish(Long userId, String title, String content);
}