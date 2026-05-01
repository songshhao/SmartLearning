package com.smartlearing.smartlearning.modules.messaging.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smartlearing.smartlearning.modules.messaging.entity.PrivateMessage;
import org.apache.ibatis.annotations.Mapper;
/**
 * 文件说明：PrivateMessage 数据访问层，负责 消息模块相关数据的查询、写入与关联操作。
 */

@Mapper
public interface PrivateMessageMapper extends BaseMapper<PrivateMessage> {
}
