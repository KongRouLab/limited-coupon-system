// @vitest-environment jsdom
import { expect, test, vi } from 'vitest'

const { post, request } = vi.hoisted(() => ({ post: vi.fn(), request: vi.fn() }))
vi.mock('axios', () => ({
  default: {
    create: () => ({ post, request }),
    isAxiosError: (error: unknown) => error instanceof Error,
  },
}))

import { authenticated, refreshSession, signedIn, signIn, signOut } from './session'

test('並行的 401 共用一次續期，每個請求只重送一次', async () => {
  post.mockResolvedValueOnce({ data: { accessToken: 'old' } })
  await signIn('demo@example.org', 'demo', false)

  const unauthorized = Object.assign(new Error('Unauthorized'), { response: { status: 401 } })
  request
    .mockRejectedValueOnce(unauthorized)
    .mockRejectedValueOnce(unauthorized)
    .mockResolvedValueOnce({ data: 'one' })
    .mockResolvedValueOnce({ data: 'two' })
  post.mockResolvedValueOnce({ data: { accessToken: 'new' } })

  await expect(
    Promise.all([authenticated({ url: '/one' }), authenticated({ url: '/two' })])
  ).resolves.toEqual(['one', 'two'])
  expect(post.mock.calls.filter(([path]) => path === '/auth/refresh')).toHaveLength(1)
  expect(request.mock.calls.slice(2).map(([config]) => config.headers.Authorization)).toEqual([
    'Bearer new',
    'Bearer new',
  ])
})

test('登出後才返回的續期不得恢復登入狀態', async () => {
  let resolveRefresh!: (value: { data: { accessToken: string } }) => void
  post.mockImplementationOnce(
    () =>
      new Promise(resolve => {
        resolveRefresh = resolve
      })
  )
  post.mockResolvedValueOnce({})
  const pending = refreshSession()
  await signOut()
  resolveRefresh({ data: { accessToken: 'late' } })
  await expect(pending).resolves.toBe(false)
  expect(signedIn.value).toBe(false)
})
