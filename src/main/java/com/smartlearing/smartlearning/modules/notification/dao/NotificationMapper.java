package com.smartlearing.smartlearning.modules.notification.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smartlearing.smartlearning.modules.notification.entity.Notification;
import org.apache.ibatis.annotations.Mapper;
/**
 * 文件说明：通知 数据访问层，负责 通知模块相关数据的查询、写入与关联操作。
 */

@Mapper
public interface NotificationMapper extends BaseMapper<Notification> {
}
