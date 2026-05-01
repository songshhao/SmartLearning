package com.smartlearing.smartlearning.modules.article.service;

import java.util.Map;
/**
 * 文件说明：ArticleAssistant 服务接口，定义 文章模块的业务能力。
 */

public interface ArticleAssistantService {

  Map<String, Object> runAssistant(String title, String content, String action);
}
