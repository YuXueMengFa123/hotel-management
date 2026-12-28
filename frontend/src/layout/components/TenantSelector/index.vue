<template>
  <div v-if="tenants.length > 0" class="tenant-selector">
    <el-dropdown trigger="click" :disabled="switching" @command="handleSwitch">
      <span class="tenant-trigger" :title="currentLabel">
        <span class="tenant-label">租户</span>
        <span class="tenant-name">{{ currentLabel }}</span>
      </span>
      <template #dropdown>
        <el-dropdown-menu>
          <el-dropdown-item
            v-for="tenant in tenants"
            :key="keyOf(tenant)"
            :command="keyOf(tenant)"
            :disabled="switching || keyOf(tenant) === currentKey"
          >
            <span>{{ labelOf(tenant) }}</span>
            <span v-if="keyOf(tenant) === currentKey" class="tenant-current">当前</span>
          </el-dropdown-item>
        </el-dropdown-menu>
      </template>
    </el-dropdown>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import useUserStore from '@/store/modules/user'
import usePermissionStore from '@/store/modules/permission'
import useTagsViewStore from '@/store/modules/tagsView'
import useDictStore from '@/store/modules/dict'
import type { TenantMembership } from '@/types'

const userStore = useUserStore()
const permissionStore = usePermissionStore()
const tagsViewStore = useTagsViewStore()
const dictStore = useDictStore()
const switching = ref(false)

const tenants = computed(() => userStore.availableTenants.filter((item: TenantMembership) =>
  item.tenantId !== undefined && item.tenantId !== null && item.membershipId !== undefined && item.membershipId !== null
))

const currentKey = computed(() =>
  userStore.tenantId !== null && userStore.tenantId !== undefined
    && userStore.membershipId !== null && userStore.membershipId !== undefined
    ? `${userStore.tenantId}:${userStore.membershipId}`
    : ''
)

const currentLabel = computed(() => {
  if (userStore.tenantName) {
    return userStore.tenantName
  }
  if (userStore.tenantId !== null && userStore.tenantId !== undefined) {
    return `租户 ${userStore.tenantId}`
  }
  return '选择租户'
})

function keyOf(tenant: TenantMembership): string {
  return `${tenant.tenantId}:${tenant.membershipId}`
}

function labelOf(tenant: TenantMembership): string {
  return tenant.tenantName || `租户 ${tenant.tenantId}`
}

async function handleSwitch(key: string): Promise<void> {
  const target = tenants.value.find((item: TenantMembership) => keyOf(item) === key)
  if (!target || key === currentKey.value || switching.value) {
    return
  }
  switching.value = true
  try {
    await userStore.switchTenant(target.tenantId, target.membershipId)
    // 服务端已完成 Membership 校验并签发新令牌；旧租户的前端路由、页面和字典缓存全部丢弃
    permissionStore.resetRoutes()
    await tagsViewStore.delAllViews()
    dictStore.cleanDict()
    window.location.href = import.meta.env.BASE_URL + 'index'
  } catch (error: any) {
    ElMessage.error(error?.message || '切换租户失败')
  } finally {
    switching.value = false
  }
}
</script>

<style lang="scss" scoped>
.tenant-selector {
  display: flex;
  align-items: center;
  height: 100%;
  margin-right: 8px;

  .tenant-trigger {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    max-width: 190px;
    padding: 0 8px;
    height: 32px;
    border: 1px solid var(--el-border-color);
    border-radius: 4px;
    cursor: pointer;
    font-size: 13px;
    color: var(--el-text-color-regular);
    background: var(--el-fill-color-blank);
  }

  .tenant-label {
    color: var(--el-text-color-secondary);
  }

  .tenant-name {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

.tenant-current {
  margin-left: 8px;
  color: var(--el-color-success);
}
</style>
