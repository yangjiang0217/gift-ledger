import request from './request'

export const listUsers = () => request.get('/users')
export const createUser = (data) => request.post('/users', data)
export const updateUser = (data) => request.put('/users', data)
// 用户不删除，只停用/恢复：status 0 停用、1 启用
export const changeUserStatus = (id, status) => request.put(`/users/${id}/status`, null, { params: { status } })

// 管理员重置密码：系统随机生成，返回明文一次
export const resetUserPassword = (id) => request.post(`/users/${id}/reset-password`)

// 自己改个人信息（姓名、头像）
export const updateProfile = (data) => request.put('/users/me/profile', data)

// 自己改密码，需要原密码
export const changeMyPassword = (data) => request.put('/users/me/password', data)
