package com.smartlearing.smartlearning.modules.emotion.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smartlearing.smartlearning.modules.emotion.entity.EmotionRecord;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface EmotionRecordMapper extends BaseMapper<EmotionRecord> {
}
