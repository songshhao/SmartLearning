package com.smartlearing.smartlearning.modules.messaging.service.impl;

import com.smartlearing.smartlearning.modules.messaging.service.PrivateConversationHiddenService;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
/**
 * 文件说明：PrivateConversationHidden 服务实现，落地 消息模块的核心业务逻辑。
 */

@Service
public class PrivateConversationHiddenServiceImpl implements PrivateConversationHiddenService {

    private static final String PRIVATE_CONVERSATION_HIDDEN_TABLE = "private_conversation_hidden";

    private final JdbcTemplate jdbcTemplate;
    private volatile boolean privateConversationHiddenTableReady = false;
  public PrivateConversationHiddenServiceImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // 启动时确保私聊隐藏表存在。
    private void ensurePrivateConversationHiddenTable() {
        if (privateConversationHiddenTableReady) {
            return;
        }
        synchronized (this) {
            if (privateConversationHiddenTableReady) {
                return;
            }
            try {
                jdbcTemplate.execute(
                        "CREATE TABLE IF NOT EXISTS " + PRIVATE_CONVERSATION_HIDDEN_TABLE + " (" +
                                "user_id BIGINT NOT NULL," +
                                "peer_id BIGINT NOT NULL," +
                                "deleted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                                "PRIMARY KEY (user_id, peer_id)," +
                                "KEY idx_hidden_user_deleted (user_id, deleted_at)" +
                                ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
                privateConversationHiddenTableReady = true;
            } catch (Exception ignored) {
            }
        }
    }

    // 查询当前用户隐藏的所有私聊对象 ID。
    public Set<Long> getHiddenPeerIds(Long userId) {
        if (userId == null || userId <= 0) {
            return Collections.emptySet();
        }
        ensurePrivateConversationHiddenTable();
        if (!privateConversationHiddenTableReady) {
            return Collections.emptySet();
        }
        try {
            List<Long> rows = jdbcTemplate.queryForList(
                    "SELECT peer_id FROM " + PRIVATE_CONVERSATION_HIDDEN_TABLE + " WHERE user_id = ?",
                    Long.class,
                    userId);
            return new HashSet<>(rows);
        } catch (Exception ignored) {
            return Collections.emptySet();
        }
    }

    // 判断某个私聊会话是否已被隐藏。
    public boolean isConversationHidden(Long userId, Long peerId) {
        if (userId == null || peerId == null || userId <= 0 || peerId <= 0) {
            return false;
        }
        ensurePrivateConversationHiddenTable();
        if (!privateConversationHiddenTableReady) {
            return false;
        }
        try {
            Integer cnt = jdbcTemplate.queryForObject(
                    "SELECT COUNT(1) FROM " + PRIVATE_CONVERSATION_HIDDEN_TABLE + " WHERE user_id = ? AND peer_id = ?",
                    Integer.class,
                    userId,
                    peerId);
            return cnt != null && cnt > 0;
        } catch (Exception ignored) {
            return false;
        }
    }

    // 为指定用户隐藏某个私聊对象。
    public void hideConversationForUser(Long userId, Long peerId) {
        if (userId == null || peerId == null || userId <= 0 || peerId <= 0) {
            return;
        }
        ensurePrivateConversationHiddenTable();
        if (!privateConversationHiddenTableReady) {
            return;
        }
        try {
            jdbcTemplate.update(
                    "INSERT INTO " + PRIVATE_CONVERSATION_HIDDEN_TABLE + " (user_id, peer_id, deleted_at) VALUES (?, ?, NOW()) " +
                            "ON DUPLICATE KEY UPDATE deleted_at = VALUES(deleted_at)",
                    userId,
                    peerId);
        } catch (Exception ignored) {
        }
    }

    // 恢复指定用户已隐藏的私聊对象。
    public void restoreConversationForUser(Long userId, Long peerId) {
        if (userId == null || peerId == null || userId <= 0 || peerId <= 0) {
            return;
        }
        ensurePrivateConversationHiddenTable();
        if (!privateConversationHiddenTableReady) {
            return;
        }
        try {
            jdbcTemplate.update(
                    "DELETE FROM " + PRIVATE_CONVERSATION_HIDDEN_TABLE + " WHERE user_id = ? AND peer_id = ?",
                    userId,
                    peerId);
        } catch (Exception ignored) {
        }
    }
}

