package com.smartlearing.smartlearning.modules.user.service;

import java.util.Map;
/**
 * 文件说明：LearningPlan 服务接口，定义 用户模块的业务能力。
 */

public interface LearningPlanService {
    Map<String, Object> generateLearningPlan(String major);

    Map<String, Object> generateStudyCard(String title, String content);

    Map<String, Object> generateQuiz(String title, String content, Integer questionCount);

    Map<String, Object> generateWeeklyPlan(String title, String goal, String context, Integer dailyMinutes);
}