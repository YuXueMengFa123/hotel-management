import router from '@/router'
import cache from '@/plugins/cache'
import { ElMessageBox } from 'element-plus'
import { login, logout, getInfo, switchTenant as switchTenantApi } from '@/api/login'
import { getToken, setToken, removeToken } from '@/utils/auth'
import { isEmpty } from "@/utils/validate"
import useLockStore from '@/store/modules/lock'
import type { LoginForm, LoginTokenInfo, TenantMembership } from '@/types'
import defAva from '@/assets/images/profile.jpg'

interface UserState {
  token: string | undefined
  id: string | number
  name: string
  nickName: string
  avatar: string
  roles: string[]
  permissions: string[]
  tenantId: number | string | null
  membershipId: number | string | null
  tenantName: string
  availableTenants: TenantMembership[]
  tenantRoles: string[]
  tenantPermissions: string[]
}

const useUserStore = defineStore(
  'user',
  {
    state: (): UserState => ({
      token: getToken(),
      id: '',
      name: '',
      nickName: '',
      avatar: '',
      roles: [],
      permissions: [],
      tenantId: null,
      membershipId: null,
      tenantName: '',
      availableTenants: [],
      tenantRoles: [],
      tenantPermissions: []
    }),
    actions: {
      // 保存服务端签发的令牌与租户上下文；租户授权只以服务端返回为准
      applyTokenInfo(data: LoginTokenInfo | undefined): void {
        if (!data || !data.access_token) {
          throw new Error('登录响应缺少访问令牌')
        }
        setToken(data.access_token)
        this.token = data.access_token
        this.tenantId = data.tenant_id ?? null
        this.membershipId = data.membership_id ?? null
        this.tenantName = data.tenant_name ?? ''
        this.availableTenants = data.available_tenants ?? []
      },
      // 登录
      login(userInfo: LoginForm) {
        const username = userInfo.username.trim()
        const password = userInfo.password
        const code = userInfo.code
        const uuid = userInfo.uuid
        return new Promise<void>((resolve, reject) => {
          login(username, password, code, uuid, userInfo.tenantId, userInfo.membershipId).then(res => {
            try {
              this.applyTokenInfo(res.data)
              this.roles = []
              this.permissions = []
              this.tenantRoles = []
              this.tenantPermissions = []
              useLockStore().unlockScreen()
              resolve()
            } catch (error) {
              reject(error)
            }
          }).catch((error: any) => {
            reject(error)
          })
        })
      },
      // 切换当前租户：只替换令牌，随后由路由守卫重新拉取用户信息与路由
      switchTenant(tenantId: number | string, membershipId: number | string) {
        return switchTenantApi({ tenantId, membershipId }).then(res => {
          this.applyTokenInfo(res.data)
          this.roles = []
          this.permissions = []
          this.tenantRoles = []
          this.tenantPermissions = []
          cache.session.remove('sessionObj')
          cache.session.remove('pwrChrtype')
          return res
        })
      },
      // 获取用户信息
      getInfo() {
        return new Promise((resolve, reject) => {
          getInfo().then(res => {
            const user = res.user
            const avatar = (isEmpty(user.avatar)) ? defAva : user.avatar
            if (res.roles && res.roles.length > 0) { // 验证返回的roles是否是一个非空数组
              this.roles = res.roles
              this.permissions = res.permissions || []
            } else {
              this.roles = ['ROLE_DEFAULT']
              this.permissions = res.permissions || []
            }
            this.tenantId = res.tenantId ?? null
            this.membershipId = res.membershipId ?? null
            this.tenantName = res.tenantName ?? ''
            this.availableTenants = res.availableTenants ?? []
            this.tenantRoles = res.tenantRoles ?? []
            this.tenantPermissions = res.tenantPermissions ?? []
            this.id = user.userId || ''
            this.name = user.userName || ''
            this.nickName = user.nickName || ''
            this.avatar = avatar
            cache.session.set('pwrChrtype', res.pwdChrtype)
            /* 初始密码提示 */
            if(res.isDefaultModifyPwd) {
              ElMessageBox.confirm('您的密码还是初始密码，请修改密码！',  '安全提示', {  confirmButtonText: '确定',  cancelButtonText: '取消',  type: 'warning' }).then(() => {
                router.push({ name: 'Profile', params: { activeTab: 'resetPwd' } })
              }).catch(() => {})
            }
            /* 过期密码提示 */
            if(!res.isDefaultModifyPwd && res.isPasswordExpired) {
              ElMessageBox.confirm('您的密码已过期，请尽快修改密码！',  '安全提示', {  confirmButtonText: '确定',  cancelButtonText: '取消',  type: 'warning' }).then(() => {
                router.push({ name: 'Profile', params: { activeTab: 'resetPwd' } })
              }).catch(() => {})
            }
            resolve(res)
          }).catch(error => {
            reject(error)
          })
        })
      },
      // 退出系统
      logOut() {
        return new Promise<void>((resolve, reject) => {
          logout().then(() => {
            this.token = ''
            this.roles = []
            this.permissions = []
            this.tenantId = null
            this.membershipId = null
            this.tenantName = ''
            this.availableTenants = []
            this.tenantRoles = []
            this.tenantPermissions = []
            removeToken()
            resolve()
          }).catch((error: any) => {
            reject(error)
          })
        })
      }
    }
  })

export default useUserStore
