import type { AjaxResult } from './common'
import type { SysUser } from './system/user'

/** 租户选择项 */
export interface TenantMembership {
  membershipId: number | string
  tenantId: number | string
  tenantNo?: string
  tenantName?: string
  tenantType?: string
  tenantStatus?: string
  membershipStatus?: string
  owner?: boolean
  tenantVersion?: number
  membershipVersion?: number
  expireTime?: string
  roles?: string[]
  permissions?: string[]
  dataScopeType?: string
  merchantIds?: Array<number | string>
  storeIds?: Array<number | string>
}

/** 登录/切换租户返回的令牌及租户上下文 */
export interface LoginTokenInfo {
  access_token: string
  expires_in: number
  tenant_id?: number | string | null
  membership_id?: number | string | null
  tenant_name?: string | null
  available_tenants?: TenantMembership[]
}

// 登录响应
export interface LoginInfoResult extends AjaxResult<LoginTokenInfo> {
  data?: LoginTokenInfo
}

/** 用户信息响应 */
export interface UserInfoResult extends AjaxResult {
  /** 用户信息 */
  user: SysUser
  /** 角色数据 */
  roles: string[]
  /** 权限数据 */
  permissions: string[]
  tenantId?: number | string | null
  membershipId?: number | string | null
  tenantName?: string | null
  scopeType?: string | null
  scopeMerchantIds?: Array<number | string> | null
  scopeStoreIds?: Array<number | string> | null
  availableTenants?: TenantMembership[]
  tenantRoles?: string[]
  tenantPermissions?: string[]
  /** 初始密码是否提醒修改 */
  isDefaultModifyPwd?: boolean
  /** 密码是否过期 */
  isPasswordExpired?: boolean
  /** 密码字符类型策略 */
  pwdChrtype?: string
}

/** 验证码响应 */
export interface CaptchaInfoResult extends AjaxResult {
  /** 验证码缓存key */
  uuid: string;
  /** 验证码图片Base64 */
  img: string;
  /** 验证码开关 */
  captchaEnabled: boolean
}

/** 注册提交信息 */
export interface RegisterForm {
  username: string
  password: string
  confirmPassword: string
  code: string
  uuid: string
}

/** 登录提交信息 */
export interface LoginForm {
  username: string
  password: string
  rememberMe?: boolean | string
  code: string
  uuid: string
  tenantId?: number | string
  membershipId?: number | string
}

/** 切换租户提交信息 */
export interface TenantSwitchForm {
  tenantId: number | string
  membershipId: number | string
}
