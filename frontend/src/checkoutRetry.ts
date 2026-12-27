interface CheckoutPayload {
  items: { sku: string; quantity: number }[]
  couponId: string | null
}

export function checkoutRetry(account: string, payload: CheckoutPayload) {
  // 同一帳號的購物內容先排序，切換頁面或重新整理後也能找回同一次請求。
  const items = payload.items
    .map(({ sku, quantity }) => ({ sku, quantity }))
    .sort((left, right) => (left.sku < right.sku ? -1 : left.sku > right.sku ? 1 : 0))
  const id =
    'coupon:checkout:' + account + ':' + JSON.stringify({ items, couponId: payload.couponId })
  const existing = sessionStorage.getItem(id)
  const key = existing ?? crypto.randomUUID()
  if (!existing) sessionStorage.setItem(id, key)
  return {
    key,
    confirm() {
      if (sessionStorage.getItem(id) === key) sessionStorage.removeItem(id)
    },
  }
}
