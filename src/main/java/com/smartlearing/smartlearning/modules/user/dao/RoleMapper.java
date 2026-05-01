package com.smartlearing.smartlearning.modules.user.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smartlearing.smartlearning.modules.user.entity.Role;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;
/**
 * 文件说明：角色 数据访问层，负责 用户模块相关数据的查询、写入与关联操作。
 */


public interface RoleMapper extends BaseMapper<Role> {
  @Select("select r.* from role r inner join user_role ur on r.id=ur.role_id where ur.user_id=#{userId}")
  List<Role> findByUserId(Long userId);

    @Select("select * from role where code = #{code} limit 1")
    Role findByCode(String code);
}
