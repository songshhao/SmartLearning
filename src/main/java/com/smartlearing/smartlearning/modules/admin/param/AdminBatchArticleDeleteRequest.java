package com.smartlearing.smartlearning.modules.admin.param;

import java.util.List;
/**
 * 文件说明：AdminBatchArticleDelete 参数或视图对象，用于 管理后台模块接口的入参与出参承载。
 */

public class AdminBatchArticleDeleteRequest {

    private List<Long> articleIds;

    public List<Long> getArticleIds() {
        return articleIds;
    }

    public void setArticleIds(List<Long> articleIds) {
        this.articleIds = articleIds;
    }
}
