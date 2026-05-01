package com.smartlearing.smartlearning.modules.tag.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.smartlearing.smartlearning.modules.tag.entity.Tag;
import com.smartlearing.smartlearning.modules.tag.dao.TagMapper;
import com.smartlearing.smartlearning.modules.tag.service.TagService;
import org.springframework.stereotype.Service;
/**
 * 文件说明：标签 服务实现，落地 标签模块的核心业务逻辑。
 */

@Service
public class TagServiceImpl extends ServiceImpl<TagMapper, Tag> implements TagService {
}
