package com.smartlearing.smartlearning.modules.messaging.service;

import java.util.Set;
/**
 * 文件说明：PrivateConversationHidden 服务接口，定义 消息模块的业务能力。
 */

public interface PrivateConversationHiddenService {
    Set<Long> getHiddenPeerIds(Long userId);

    boolean isConversationHidden(Long userId, Long peerId);

    void hideConversationForUser(Long userId, Long peerId);

    void restoreConversationForUser(Long userId, Long peerId);
}