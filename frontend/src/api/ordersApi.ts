import { API_BASE_URL } from './config'
import { adminHeaders, clearAdminAuth, getAdminAuthHeader } from './buylistApi'

export interface AdminOrder {
  id: number
  createdAt: string
  status: 'PAID' | 'PARTLY_REFUNDED' | 'REFUNDED' | 'PAID_STOCK_CONFLICT'
  items: string[]
  amountTotal: number | null
  refundedAmount: number | null
  currency: string
  customerName: string | null
  customerEmail: string | null
  shippingAddress: string | null
  shippedAt: string | null
  /** How many of the order's items were added to the ledger. */
  ledgerSales: number
  stripeSessionId: string
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const auth = getAdminAuthHeader()
  if (!auth) throw new Error('Please log in again.')
  const response = await fetch(`${API_BASE_URL}/api/admin/orders${path}`, {
    ...init,
    headers: { ...adminHeaders(auth), ...(init.body ? { 'Content-Type': 'application/json' } : {}) },
  })
  if (response.status === 401) {
    clearAdminAuth()
    throw new Error('Your session expired. Please log in again.')
  }
  if (!response.ok) throw new Error(`Orders could not be loaded or changed (${response.status}).`)
  return (await response.json()) as T
}

export const fetchOrders = () => request<AdminOrder[]>('')

export const setOrderShipped = (id: number, shipped: boolean) =>
  request<AdminOrder>(`/${id}/shipped`, { method: 'PUT', body: JSON.stringify({ shipped }) })
