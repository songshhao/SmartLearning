package com.smartlearing.smartlearning.modules.emotion.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.smartlearing.smartlearning.modules.emotion.entity.EmotionRecord;
import com.smartlearing.smartlearning.modules.emotion.param.EmotionAnalyzeRequest;

import java.util.List;
import java.util.Map;

public interface EmotionService extends IService<EmotionRecord> {
  Map<String, Object> analyzeAndStore(Long userId, EmotionAnalyzeRequest request);

  List<Map<String, Object>> listMyRecords(Long userId);
}
