package com.smartlearing.smartlearning.modules.admin.param;

import java.util.List;
/**
 * 文件说明：AdminBatchReview 参数或视图对象，用于 管理后台模块接口的入参与出参承载。
 */

public class AdminBatchReviewRequest {

    private List<Long> articleIds;
    private Boolean approve;
    private String reason;

    public List<Long> getArticleIds() {
        return articleIds;
    }

    public void setArticleIds(List<Long> articleIds) {
        this.articleIds = articleIds;
    }

    public Boolean getApprove() {
        return approve;
    }

    public void setApprove(Boolean approve) {
        this.approve = approve;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
