package com.smartlearing.smartlearning.modules.user.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smartlearing.smartlearning.modules.user.entity.UserFollow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
/**
 * 文件说明：UserFollow 数据访问层，负责 用户模块相关数据的查询、写入与关联操作。
 */

@Mapper
public interface UserFollowMapper extends BaseMapper<UserFollow> {

  /**
   * 获取用户关注数量
   */
  @Select("SELECT COUNT(*) FROM user_follow WHERE user_id = #{userId} AND is_deleted = 0")
  Long getFollowingCount(Long userId);

  /**
   * 获取用户粉丝数量
   */
  @Select("SELECT COUNT(*) FROM user_follow WHERE follow_user_id = #{userId} AND is_deleted = 0")
  Long getFollowerCount(Long userId);
}
