export interface Activity {
  id: string
  title: string
  total: number
  faceValueTwd: number
  startsAt: string
  endsAt: string
  period: 'UPCOMING' | 'ACTIVE' | 'ENDED'
  stockKnown: boolean
  remaining: number | null
}

export interface Coupon {
  id: string
  activityId: string
  title: string
  faceValueTwd: number
  issuedAt: string
  expiresAt: string
  status: 'UNUSED' | 'USED' | 'EXPIRED'
}

export interface Product {
  sku: string
  name: string
  unitPriceTwd: number
}

export interface Page<T> {
  items: T[]
  page: number
  hasNext: boolean
}

export interface Order {
  id: string
  couponId: string | null
  subtotalTwd: number
  discountTwd: number
  totalTwd: number
}
