package com.smartlearing.smartlearning;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan({
        "com.smartlearing.smartlearning.modules.admin.dao",
        "com.smartlearing.smartlearning.modules.ai.dao",
        "com.smartlearing.smartlearning.modules.user.dao",
        "com.smartlearing.smartlearning.modules.article.dao",
        "com.smartlearing.smartlearning.modules.comment.dao",
        "com.smartlearing.smartlearning.modules.emotion.dao",
        "com.smartlearing.smartlearning.modules.notification.dao",
        "com.smartlearing.smartlearning.modules.studygroup.dao",
        "com.smartlearing.smartlearning.modules.tag.dao",
        "com.smartlearing.smartlearning.modules.messaging.dao"
})
/**
 * 文件说明：Spring Boot 启动入口，负责启动应用并扫描各业务模块的 MyBatis Mapper。
 */
public class SmartLearningApplication {
    public static void main(String[] args) {
        SpringApplication.run(SmartLearningApplication.class, args);
    }
}
