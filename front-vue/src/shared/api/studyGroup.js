import api from '../../utils/api'

export const getStudyGroupList = () => api.get('/study-group/list')

export const getStudyGroupDetail = (groupId) => api.get(`/study-group/${groupId}/detail`)

export const joinStudyGroup = (groupId) => api.post(`/study-group/${groupId}/join`)

export const leaveStudyGroup = (groupId) => api.delete(`/message/group/${groupId}/leave`)

export const removeStudyGroupMember = (groupId, userId) =>
  api.post(`/study-group/${groupId}/members/${userId}/remove`)

export const inviteStudyGroupMember = (groupId, userId) =>
  api.post(`/study-group/${groupId}/members/${userId}/invite`)
