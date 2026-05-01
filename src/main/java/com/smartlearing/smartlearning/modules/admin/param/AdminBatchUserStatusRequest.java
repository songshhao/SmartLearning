package com.smartlearing.smartlearning.modules.admin.param;

import java.util.List;
/**
 * 文件说明：AdminBatchUserStatus 参数或视图对象，用于 管理后台模块接口的入参与出参承载。
 */

public class AdminBatchUserStatusRequest {

    private List<Long> userIds;
    private Integer status;
    private String reason;

    public List<Long> getUserIds() {
        return userIds;
    }

    public void setUserIds(List<Long> userIds) {
        this.userIds = userIds;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}