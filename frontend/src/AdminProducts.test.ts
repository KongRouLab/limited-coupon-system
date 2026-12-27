// @vitest-environment jsdom
import { flushPromises, mount } from '@vue/test-utils'
import { expect, test, vi } from 'vitest'
import AdminProducts from './AdminProducts.vue'
import { authenticated } from './session'

vi.mock('./session', () => ({ authenticated: vi.fn(), describeError: () => '錯誤' }))

test('上架保留商品版本，重新查詢清單', async () => {
  const product = { sku: 'tea', name: '茶', unitPriceTwd: 30, listed: false, version: 2 }
  vi.mocked(authenticated)
    .mockResolvedValueOnce({ items: [product], page: 0, hasNext: false })
    .mockResolvedValueOnce(undefined)
    .mockResolvedValueOnce({ items: [{ ...product, listed: true }], page: 0, hasNext: false })
  const wrapper = mount(AdminProducts)
  await flushPromises()
  await wrapper.get('li button:last-child').trigger('click')
  await flushPromises()
  expect(authenticated).toHaveBeenCalledWith({
    url: '/admin/products/tea',
    method: 'PUT',
    data: { name: '茶', unitPriceTwd: 30, listed: true, version: 2 },
  })
  expect(wrapper.text()).toContain('已上架')
  wrapper.unmount()
})
