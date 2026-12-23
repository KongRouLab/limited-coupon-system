import { onMounted, ref, shallowRef } from 'vue'
import { authenticated, describeError } from './session'
import type { Page } from './types'
import type { AxiosRequestConfig } from 'axios'

export function adminList<T>(url: string, filters = () => ({})) {
  const rows = shallowRef<T[]>([])
  const page = ref(0)
  const hasNext = ref(false)
  const busy = ref(false)
  const error = ref('')

  async function load(index = 0, change?: AxiosRequestConfig, saved?: () => void) {
    if (busy.value) return
    busy.value = true
    error.value = ''
    try {
      if (change) {
        await authenticated(change)
        saved?.()
      }
      const data = await authenticated<Page<T>>({ url, params: { ...filters(), page: index } })
      rows.value = data.items
      page.value = index
      hasNext.value = data.hasNext
    } catch (failure) {
      error.value = describeError(failure)
    } finally {
      busy.value = false
    }
  }
  onMounted(() => load())
  return { rows, page, hasNext, busy, error, load }
}
