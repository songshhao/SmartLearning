package com.smartlearing.smartlearning.modules.comment.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smartlearing.smartlearning.modules.comment.entity.CommentLike;
import org.apache.ibatis.annotations.Mapper;
/**
 * 文件说明：CommentLike 数据访问层，负责 评论模块相关数据的查询、写入与关联操作。
 */

@Mapper
public interface CommentLikeMapper extends BaseMapper<CommentLike> {
}
