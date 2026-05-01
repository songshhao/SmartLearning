package com.smartlearing.smartlearning.modules.auth.service;
/**
 * 文件说明：认证 服务接口，定义 认证模块的业务能力。
 */

public interface AuthService {
    String login(String username, String rawPassword);

    String loginByAccount(String account, String rawPassword);

    Long register(String username, String rawPassword, String nickname);

    void sendEmailCode(String fromAddress, String email, int expireMinutes);

    String loginOrRegisterByEmailCode(String email, String code);

    void sendPhoneCode(String phone, int expireMinutes);

    boolean verifyCode(String account, String code);

    String loginByCode(String account, String code);

    String registerByCode(String account, String code, String nickname, String password);

    boolean accountExists(String account);

    String loginOrRegisterByCode(String account, String code, String nicknameIfNew, String passwordIfNew);
}