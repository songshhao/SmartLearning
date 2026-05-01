package com.smartlearing.smartlearning.modules.studygroup.controller;

import com.smartlearing.smartlearning.modules.studygroup.service.StudyGroupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StudyGroupControllerTest {

  private StudyGroupService studyGroupService;
  private StudyGroupController controller;

  @BeforeEach
  void setUp() {
    studyGroupService = mock(StudyGroupService.class);
    controller = new StudyGroupController(studyGroupService);
  }

  @Test
  void listReturnsGroupCards() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("5", null);
    when(studyGroupService.listPublicGroups(5L)).thenReturn(List.of(
        Map.of(
            "groupId", 66L,
            "name", "Python AI 进阶营",
            "memberCount", 328L,
            "summary", "围绕 LLM 微调、RAG 与 Agent 进行实战共学。"
        )
    ));

    List<Map<String, Object>> result = controller.list(authentication);

    assertEquals(66L, result.get(0).get("groupId"));
    assertEquals("Python AI 进阶营", result.get(0).get("name"));
  }

  @Test
  void detailReturnsGroupOverview() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("5", null);
    when(studyGroupService.getGroupDetail(5L, 66L)).thenReturn(Map.of(
        "groupId", 66L,
        "name", "Python AI 进阶营",
        "notice", "今晚 20:00 准时开始《RAG 检索增强生成》直播。",
        "memberHighlights", List.of(Map.of("nickname", "林老师"))
    ));

    Map<String, Object> result = controller.detail(66L, authentication);

    assertEquals(66L, result.get("groupId"));
    assertEquals("Python AI 进阶营", result.get("name"));
  }

  @Test
  void joinReturnsJoinState() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("5", null);
    when(studyGroupService.joinGroup(5L, 66L)).thenReturn(Map.of(
        "groupId", 66L,
        "joined", true,
        "memberCount", 329L
    ));

    Map<String, Object> result = controller.join(66L, authentication);

    assertEquals(66L, result.get("groupId"));
    assertEquals(329L, result.get("memberCount"));
    assertTrue(Boolean.TRUE.equals(result.get("joined")));
  }

  @Test
  void removeMemberDelegatesToService() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("5", null);
    when(studyGroupService.removeMember(5L, 66L, 8L)).thenReturn(Map.of(
        "groupId", 66L,
        "removedUserId", 8L,
        "memberCount", 11L
    ));

    Map<String, Object> result = controller.removeMember(66L, 8L, authentication);

    assertEquals(66L, result.get("groupId"));
    assertEquals(8L, result.get("removedUserId"));
    assertEquals(11L, result.get("memberCount"));
  }

  @Test
  void inviteMemberDelegatesToService() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("5", null);
    when(studyGroupService.inviteMember(5L, 66L, 18L)).thenReturn(Map.of(
        "groupId", 66L,
        "invitedUserId", 18L,
        "memberCount", 12L
    ));

    Map<String, Object> result = controller.inviteMember(66L, 18L, authentication);

    assertEquals(66L, result.get("groupId"));
    assertEquals(18L, result.get("invitedUserId"));
    assertEquals(12L, result.get("memberCount"));
  }
}
