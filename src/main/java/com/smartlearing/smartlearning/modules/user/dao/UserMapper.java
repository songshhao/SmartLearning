package com.smartlearing.smartlearning.modules.user.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smartlearing.smartlearning.modules.user.entity.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
/**
 * 文件说明：用户 数据访问层，负责 用户模块相关数据的查询、写入与关联操作。
 */

@Mapper
public interface UserMapper extends BaseMapper<User> {
  @Select("select * from user where username = #{username} limit 1")
  User findByUsername(String username);

  @Select("select * from user where email = #{email} limit 1")
  User findByEmail(String email);

  @Select("select * from user where phone = #{phone} limit 1")
  User findByPhone(String phone);
}
