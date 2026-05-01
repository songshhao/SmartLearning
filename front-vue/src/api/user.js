/**
 * 文件说明：用户相关 API 封装，统一调用后端接口。
 */

import api from '../utils/api'

// 关注指定用户。
export const followUser = (id) => api.post(`/user/${id}/follow`)

// 取消关注指定用户。
export const unfollowUser = (id) => api.delete(`/user/${id}/follow`)

// 查询当前登录用户是否已关注指定用户。
export const getFollowStatus = (id) => api.get(`/user/${id}/follow/status`)

// 获取指定用户的关注列表。
export const getUserFollowing = (id, page = 1, size = 20) => {
  return api.get(`/user/${id}/following`, { params: { page, size } })
}

// 获取指定用户的粉丝列表。
export const getUserFollowers = (id, page = 1, size = 20) => {
  return api.get(`/user/${id}/followers`, { params: { page, size } })
}

// 拉黑指定用户。
export const blockUser = (id) => api.post(`/user/${id}/block`)

// 解除对指定用户的拉黑。
export const unblockUser = (id) => api.delete(`/user/${id}/block`)

// 查询当前登录用户是否已拉黑指定用户。
export const getBlockStatus = (id) => api.get(`/user/${id}/block/status`)

// 获取当前登录用户的黑名单列表。
export const getBlockedUsers = (page = 1, size = 20) => api.get('/user/blocks', { params: { page, size } })

// 提交个人资料 JSON 更新。
export const updateProfile = (data) => api.post('/user/profile/update', data)

// 使用表单格式更新智学账号。
export const updateUsername = (username) => {
  return api.post('/user/profile/update-username', `username=${encodeURIComponent(username)}`, {
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' }
  })
}

// 使用表单格式更新昵称。
export const updateNickname = (nickname) => {
  return api.post('/user/profile/update-nickname', `nickname=${encodeURIComponent(nickname)}`, {
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' }
  })
}

// 根据关键字搜索用户。
export const searchUsers = (keyword) => api.get('/user/search', { params: { keyword } })
