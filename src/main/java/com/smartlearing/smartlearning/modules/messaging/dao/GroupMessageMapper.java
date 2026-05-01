package com.smartlearing.smartlearning.modules.messaging.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smartlearing.smartlearning.modules.messaging.entity.GroupMessage;
import org.apache.ibatis.annotations.Mapper;
/**
 * 文件说明：GroupMessage 数据访问层，负责 消息模块相关数据的查询、写入与关联操作。
 */

@Mapper
public interface GroupMessageMapper extends BaseMapper<GroupMessage> {
}
