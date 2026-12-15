import { computed, onScopeDispose, ref, type Ref } from 'vue'
import { adminApi } from '@/api/admin'
import { useApiQuery } from '@/composables/useApiQuery'
import { adminQueryKeys } from '@/features/admin/queries/adminQueryKeys'
import { AUTH_SCOPED_QUERY_META } from '@/queryAuthScope'
import { useAuthStore } from '@/stores/auth'
import type { MonitoringRange, MonitoringSnapshot } from '@/types/adminMonitoring'

export function useAdminMonitoring(range: Ref<MonitoringRange>) {
  const auth = useAuthStore()
  const visible = ref(!document.hidden)
  const updateVisibility = () => { visible.value = !document.hidden }
  document.addEventListener('visibilitychange', updateVisibility)
  onScopeDispose(() => document.removeEventListener('visibilitychange', updateVisibility))

  const permitted = computed(() => auth.user?.role === 'SUPER_ADMIN')
  const query = useApiQuery<MonitoringSnapshot>({
    queryKey: computed(() => adminQueryKeys.monitoring(range.value)),
    request: ({ requestConfig }) => adminApi.getMonitoring(range.value, requestConfig),
    meta: { ...AUTH_SCOPED_QUERY_META, errorMessage: false },
    enabled: computed(() => permitted.value && visible.value),
    retry: false,
    staleTime: 30_000,
    refetchInterval: 30_000,
    gcTime: 0,
  })

  return {
    snapshot: computed(() => permitted.value && !query.isError.value ? query.data.value : undefined),
    failed: query.isError,
    fetching: query.isFetching,
    refresh() {
      if (permitted.value && visible.value) void query.refetch({ cancelRefetch: false })
    },
  }
}
