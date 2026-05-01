package com.smartlearing.smartlearning.modules.article.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smartlearing.smartlearning.modules.article.entity.ArticleCollect;
import org.apache.ibatis.annotations.Mapper;
/**
 * 文件说明：ArticleCollect 数据访问层，负责 文章模块相关数据的查询、写入与关联操作。
 */

@Mapper
public interface ArticleCollectMapper extends BaseMapper<ArticleCollect> {
}
