/**
 * 文件说明：认证相关 API 封装，统一调用后端接口。
 */

import api from '../utils/api'

const AUTH_REQ_OPTS = { skipGlobalErrorToast: true }

// 使用账号和密码调用登录接口。
export const login = (data) => {
    // data: { account, password }，兼容智学账号、邮箱和手机号。
    return api.post('/auth/login', data, AUTH_REQ_OPTS)
}

// 请求邮箱验证码，供验证码登录和注册使用。
export const sendEmailCode = (email) => {
    return api.post(`/auth/send-code/email?email=${encodeURIComponent(email)}`, null, AUTH_REQ_OPTS)
}

// 通过验证码、昵称和密码完成注册，并返回自动登录 token。
export const registerWithCode = (data) => {
    // data: { account, code, nickname, password }，账号支持邮箱或手机号。
    return api.post('/auth/register-with-code', data, AUTH_REQ_OPTS)
}

// 获取当前登录用户的基础身份信息。
export const getWhoAMI = () => {
    return api.get('/auth/whoami')
}
