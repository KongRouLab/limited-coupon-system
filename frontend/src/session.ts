import axios, { type AxiosRequestConfig } from 'axios'
import { ref } from 'vue'

const client = axios.create({ baseURL: '/api', timeout: 8000 })
client.interceptors.response.use(undefined, (error: unknown) => {
  if (axios.isAxiosError(error)) {
    const id = error.response?.headers?.['x-request-id']
    const requestId = typeof id === 'string' && /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(id)
      ? id : undefined
    const status = error.response?.status
    const report = !status || status >= 500 ? console.error : console.debug
    report('API request failed', { status, requestId })
  }
  return Promise.reject(error)
})

export const signedIn = ref(false)
let token = ''
let revision = 0
let refreshing: Promise<boolean> | undefined
const authHeader = { 'X-Coupon-Request': '1' }

function setToken(value: string) {
  token = value
  signedIn.value = Boolean(value)
}

export function activeAccount() {
  const claims = token.split('.')[1]
  if (!claims) throw new Error('SIGNED_OUT')
  // 只用帳號標記瀏覽器內的重送資料。API 仍由後端驗證 JWT。
  const account = JSON.parse(atob(claims.replace(/-/g, '+').replace(/_/g, '/'))).sub
  if (typeof account !== 'string' || !account) throw new Error('SIGNED_OUT')
  return account
}

export function refreshSession() {
  if (refreshing) return refreshing
  const current = revision
  refreshing = client
    .post<{ accessToken: string }>('/auth/refresh', {}, { headers: authHeader })
    .then(({ data }) => {
      if (revision !== current) return false
      setToken(data.accessToken)
      return true
    })
    .catch(() => {
      if (revision === current) setToken('')
      return false
    })
    .finally(() => {
      refreshing = undefined
    })
  return refreshing
}

export async function signIn(email: string, password: string, register: boolean) {
  if (refreshing) await refreshing
  const current = ++revision
  if (register) await client.post('/auth/register', { email, password })
  const { data } = await client.post<{ accessToken: string }>('/auth/login', { email, password })
  if (revision === current) setToken(data.accessToken)
}

export async function signOut() {
  ++revision
  setToken('')
  await client.post('/auth/logout', {}, { headers: authHeader })
}

export async function authenticated<T>(config: AxiosRequestConfig): Promise<T> {
  const send = (bearer: string) =>
    client
      .request<T>({
        ...config,
        headers: { ...config.headers, Authorization: 'Bearer ' + bearer },
      })
      .then(result => result.data)
  if (!token && !(await refreshSession())) throw new Error('SIGNED_OUT')
  const current = revision
  const sent = token
  try {
    return await send(sent)
  } catch (error) {
    if (current !== revision || !axios.isAxiosError(error) || error.response?.status !== 401)
      throw error
    if ((token && token !== sent) || (await refreshSession())) return send(token)
    throw error
  }
}

export function describeError(error: unknown) {
  if (axios.isAxiosError(error)) {
    const response = error.response
    if (!response) return '連線逾時或中斷，請稍後重試。'
    switch (response.status) {
      case 400:
        return '資料格式不正確，請檢查後再送出。'
      case 401:
        return '登入失敗或登入已到期，請檢查帳號密碼。'
      case 403:
        return '目前帳號沒有此操作權限。'
      case 404:
        return '找不到指定資料，請重新整理。'
      case 409:
        return '此操作與目前狀態衝突，請重新整理。'
      case 429:
        return '請求過於頻繁，請稍後再試。'
      case 503:
        return '服務暫時不可用，請稍後再試。'
    }
  }
  return '目前無法完成操作，請稍後再試。'
}
