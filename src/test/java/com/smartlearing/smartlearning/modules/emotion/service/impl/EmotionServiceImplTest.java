package com.smartlearing.smartlearning.modules.emotion.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlearing.smartlearning.modules.ai.service.AiModelRuntimeConfigService;
import com.smartlearing.smartlearning.modules.emotion.dao.EmotionRecordMapper;
import com.smartlearing.smartlearning.modules.emotion.entity.EmotionRecord;
import com.smartlearing.smartlearning.modules.emotion.param.EmotionAnalyzeRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmotionServiceImplTest {

  private static class TestEmotionServiceImpl extends EmotionServiceImpl {
    TestEmotionServiceImpl(ObjectMapper objectMapper, AiModelRuntimeConfigService runtimeConfigService) {
      super(objectMapper, runtimeConfigService);
    }

    void injectBaseMapper(EmotionRecordMapper mapper) {
      this.baseMapper = mapper;
    }
  }

  private EmotionRecordMapper emotionRecordMapper;
  private TestEmotionServiceImpl emotionService;

  @BeforeEach
  void setUp() {
    emotionRecordMapper = mock(EmotionRecordMapper.class);
    AiModelRuntimeConfigService runtimeConfigService = mock(AiModelRuntimeConfigService.class);
    emotionService = new TestEmotionServiceImpl(new ObjectMapper(), runtimeConfigService);
    emotionService.injectBaseMapper(emotionRecordMapper);
  }

  @Test
  void analyzeAndStoreReturnsRecentDuplicateRecordWithoutSavingNewOne() {
    EmotionAnalyzeRequest request = new EmotionAnalyzeRequest();
    request.setTitle("关于 AI 学习飞轮的复盘");
    request.setContent("这一周整体状态明显回升，但在拆解复杂任务时仍会有焦虑。后来通过拆小目标，专注感恢复得更快。");
    request.setSourceType("article");

    EmotionRecord existing = new EmotionRecord();
    existing.setId(31L);
    existing.setUserId(8L);
    existing.setSourceType("article");
    existing.setTitle("关于 AI 学习飞轮的复盘");
    existing.setExcerpt("这一周整体状态明显回升，但在拆解复杂任务时仍会有焦虑。后来通过拆小目标，专注感恢复得更快。");
    existing.setEmotionLabel("积极进取");
    existing.setPositiveScore(78);
    existing.setNegativeScore(22);
    existing.setConfidenceScore(86);
    existing.setEmotionTagsJson("[\"求知\",\"专注\"]");
    existing.setSuggestionJson("[\"继续保持拆解任务的节奏。\"]");
    existing.setCreateTime(LocalDateTime.now().minusMinutes(5));

    when(emotionRecordMapper.selectList(any())).thenReturn(List.of(existing));

    Map<String, Object> result = emotionService.analyzeAndStore(8L, request);

    assertEquals(31L, result.get("recordId"));
    assertEquals("积极进取", result.get("emotionLabel"));
    verify(emotionRecordMapper, never()).insert(any());
  }
}
