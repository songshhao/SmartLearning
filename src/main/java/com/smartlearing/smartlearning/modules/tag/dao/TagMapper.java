package com.smartlearing.smartlearning.modules.tag.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smartlearing.smartlearning.modules.tag.entity.Tag;
import org.apache.ibatis.annotations.Mapper;
/**
 * 文件说明：标签 数据访问层，负责 标签模块相关数据的查询、写入与关联操作。
 */

@Mapper
public interface TagMapper extends BaseMapper<Tag> {
}
