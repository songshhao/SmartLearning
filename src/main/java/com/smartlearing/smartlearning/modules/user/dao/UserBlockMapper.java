package com.smartlearing.smartlearning.modules.user.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smartlearing.smartlearning.modules.user.entity.UserBlock;
import org.apache.ibatis.annotations.Mapper;
/**
 * 文件说明：UserBlock 数据访问层，负责 用户模块相关数据的查询、写入与关联操作。
 */

@Mapper
public interface UserBlockMapper extends BaseMapper<UserBlock> {
}
