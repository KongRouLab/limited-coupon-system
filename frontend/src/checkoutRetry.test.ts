// @vitest-environment jsdom
import { expect, test } from 'vitest'
import { checkoutRetry } from './checkoutRetry'

test('未確認的結帳沿用原鍵，依帳號與內容隔離', () => {
  const items = [
    { sku: 'mug', quantity: 1 },
    { sku: 'tea', quantity: 2 },
  ]
  const payload = { items, couponId: null }
  const first = checkoutRetry('buyer', payload)
  expect(checkoutRetry('buyer', { items: [...items].reverse(), couponId: null }).key).toBe(
    first.key
  )
  expect(checkoutRetry('other', payload).key).not.toBe(first.key)
  expect(checkoutRetry('buyer', { items, couponId: 'a-coupon' }).key).not.toBe(first.key)
  first.confirm()
  expect(checkoutRetry('buyer', payload).key).not.toBe(first.key)
  sessionStorage.clear()
})

test('較晚回來的舊成功回應不會清除下一次結帳的鍵', () => {
  const payload = { items: [{ sku: 'tea', quantity: 1 }], couponId: null }
  const first = checkoutRetry('buyer', payload)
  const duplicate = checkoutRetry('buyer', payload)
  first.confirm()
  const next = checkoutRetry('buyer', payload)
  duplicate.confirm()
  expect(checkoutRetry('buyer', payload).key).toBe(next.key)
  sessionStorage.clear()
})
