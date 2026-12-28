import request from '@/utils/request'
import type { SysRegister, LoginInfoResult, UserInfoResult, CaptchaInfoResult, AjaxResult, TenantSwitchForm } from '@/types'

// 登录方法
export function login(
  username: string,
  password: string,
  code: string,
  uuid: string,
  tenantId?: number | string,
  membershipId?: number | string
): Promise<LoginInfoResult> {
  const data: Record<string, unknown> = { username, password, code, uuid }
  if (tenantId !== undefined && membershipId !== undefined) {
    data.tenantId = tenantId
    data.membershipId = membershipId
  }
  return request({
    url: '/auth/login',
    headers: {
      isToken: false,
      repeatSubmit: false
    },
    method: 'post',
    data
  })
}

// 切换当前租户（服务端重新校验成员关系并签发新令牌）
export function switchTenant(data: TenantSwitchForm): Promise<LoginInfoResult> {
  return request({
    url: '/auth/tenant/switch',
    headers: {
      repeatSubmit: false
    },
    method: 'post',
    data
  })
}

// 注册方法
export function register(data: SysRegister): Promise<AjaxResult> {
  return request({
    url: '/auth/register',
    headers: {
      isToken: false
    },
    method: 'post',
    data: data
  })
}

// 刷新方法
export function refreshToken(): Promise<AjaxResult> {
  return request({
    url: '/auth/refresh',
    method: 'post'
  })
}

// 获取用户详细信息
export function getInfo(): Promise<UserInfoResult> {
  return request({
    url: '/system/user/getInfo',
    method: 'get'
  })
}

// 解锁屏幕
export function unlockScreen(password: string) {
  return request({
    url: '/auth/unlockscreen',
    method: 'post',
    data: { password }
  })
}

// 退出方法
export function logout(): Promise<AjaxResult> {
  return request({
    url: '/auth/logout',
    method: 'delete'
  })
}

// 获取验证码
export function getCodeImg(): Promise<CaptchaInfoResult> {
  return request({
    url: '/code',
    headers: {
      isToken: false
    },
    method: 'get',
    timeout: 20000
  })
}