package com.smartlearing.smartlearning.modules.emotion.controller;

import com.smartlearing.smartlearning.modules.emotion.param.EmotionAnalyzeRequest;
import com.smartlearing.smartlearning.modules.emotion.service.EmotionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EmotionControllerTest {

  private EmotionService emotionService;
  private EmotionController controller;

  @BeforeEach
  void setUp() {
    emotionService = mock(EmotionService.class);
    controller = new EmotionController(emotionService);
  }

  @Test
  void analyzeReturnsEmotionProfile() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("8", null);

    EmotionAnalyzeRequest request = new EmotionAnalyzeRequest();
    request.setTitle("关于 AI 学习飞轮的复盘");
    request.setContent("这一周整体状态明显回升，但在拆解复杂任务时仍会有焦虑。\n后来通过拆小目标、先完成最小验证，专注感恢复得更快。\n");
    request.setSourceType("article");
    request.setSourceRefId(21L);

    when(emotionService.analyzeAndStore(8L, request)).thenReturn(Map.of(
        "recordId", 31L,
        "dominantEmotion", "积极进取",
        "positiveScore", 78,
        "negativeScore", 22,
        "emotionTags", List.of("求知", "热忱")
    ));

    Map<String, Object> result = controller.analyze(request, authentication);

    assertEquals(31L, result.get("recordId"));
    assertEquals("积极进取", result.get("dominantEmotion"));
  }

  @Test
  void myRecordsReturnsTimelineCards() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("8", null);
    when(emotionService.listMyRecords(8L)).thenReturn(List.of(
        Map.of(
            "recordId", 31L,
            "emotionLabel", "积极进取",
            "title", "关于 AI 学习飞轮的复盘"
        )
    ));

    List<Map<String, Object>> result = controller.myRecords(authentication);

    assertEquals(31L, result.get(0).get("recordId"));
    assertEquals("积极进取", result.get(0).get("emotionLabel"));
  }
}
