// @vitest-environment jsdom
import { flushPromises, mount } from '@vue/test-utils'
import { expect, test, vi } from 'vitest'
import ActivityPanel from './ActivityPanel.vue'
import { authenticated } from './session'

vi.mock('./session', () => ({ authenticated: vi.fn(), describeError: () => '請重試' }))

test('重送沿用冪等鍵，受理後顯示排隊中', async () => {
  const row = {
    id: 'activity',
    title: '週末優惠',
    total: 2,
    faceValueTwd: 100,
    startsAt: new Date(Date.now() - 5000).toISOString(),
    endsAt: new Date(Date.now() + 60000).toISOString(),
    period: 'ACTIVE',
    stockKnown: true,
    remaining: 2,
  }
  vi.mocked(authenticated)
    .mockResolvedValueOnce([row])
    .mockRejectedValueOnce(new Error('timeout'))
    .mockResolvedValueOnce({ status: 'QUEUED', eventId: '1-0' })
    .mockResolvedValueOnce([row])
  const wrapper = mount(ActivityPanel)
  await flushPromises()
  const claim = () => wrapper.findAll('button').find(button => button.text() === '領取')!
  await claim().trigger('click')
  await flushPromises()
  await claim().trigger('click')
  await flushPromises()
  const requests = vi
    .mocked(authenticated)
    .mock.calls.filter(([request]) => request.method === 'POST')
  expect(requests).toHaveLength(2)
  expect(requests[0]?.[0].headers).toEqual(requests[1]?.[0].headers)
  expect(wrapper.text()).toContain('排隊中')
  wrapper.unmount()
})
