package com.smartlearing.smartlearning.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
/**
 * 文件说明：绑定 `admin.active-user` 配置项，提供后台活跃用户评分窗口和权重参数。
 */

@Component
@ConfigurationProperties(prefix = "admin.active-user")
public class AdminActiveUserProperties {

    private int windowDays = 30;
    private int scoreThreshold = 3;
    private int profileUpdateScore = 2;
    private int articleUpdateScore = 3;
    private int commentCreateScore = 1;

    public int getWindowDays() {
        return windowDays;
    }

    public void setWindowDays(int windowDays) {
        this.windowDays = windowDays;
    }

    public int getScoreThreshold() {
        return scoreThreshold;
    }

    public void setScoreThreshold(int scoreThreshold) {
        this.scoreThreshold = scoreThreshold;
    }

    public int getProfileUpdateScore() {
        return profileUpdateScore;
    }

    public void setProfileUpdateScore(int profileUpdateScore) {
        this.profileUpdateScore = profileUpdateScore;
    }

    public int getArticleUpdateScore() {
        return articleUpdateScore;
    }

    public void setArticleUpdateScore(int articleUpdateScore) {
        this.articleUpdateScore = articleUpdateScore;
    }

    public int getCommentCreateScore() {
        return commentCreateScore;
    }

    public void setCommentCreateScore(int commentCreateScore) {
        this.commentCreateScore = commentCreateScore;
    }
}