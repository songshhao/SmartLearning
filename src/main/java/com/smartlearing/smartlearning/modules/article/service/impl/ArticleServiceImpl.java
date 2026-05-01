package com.smartlearing.smartlearning.modules.article.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.smartlearing.smartlearning.modules.article.entity.Article;
import com.smartlearing.smartlearning.modules.article.dao.ArticleMapper;
import com.smartlearing.smartlearning.modules.article.service.ArticleService;
import org.springframework.stereotype.Service;

/**
 * 文件说明：文章 服务实现，落地 文章模块的核心业务逻辑。
 */
@Service
public class ArticleServiceImpl extends ServiceImpl<ArticleMapper, Article> implements ArticleService {
}
