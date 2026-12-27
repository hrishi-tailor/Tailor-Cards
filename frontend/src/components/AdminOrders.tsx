import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { fetchOrders, setOrderShipped, type AdminOrder } from '../api/ordersApi'
import { formatCad } from './ledgerFormat'
import './AdminLedger.css'
import './AdminOrders.css'

const STATUS: Record<AdminOrder['status'], string> = {
  PAID: 'Paid',
  PARTLY_REFUNDED: 'Partly refunded',
  REFUNDED: 'Refunded',
  PAID_STOCK_CONFLICT: 'Refund needed',
}

/** /admin/orders: what sold on the website, where it ships, and what still needs doing. */
export function AdminOrders() {
  const [orders, setOrders] = useState<AdminOrder[] | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState<number | null>(null)

  useEffect(() => {
    let cancelled = false
    fetchOrders()
      .then((list) => { if (!cancelled) setOrders(list) })
      .catch((err: Error) => { if (!cancelled) setError(err.message) })
    return () => { cancelled = true }
  }, [])

  const toggleShipped = async (order: AdminOrder) => {
    setSaving(order.id)
    setError(null)
    try {
      const updated = await setOrderShipped(order.id, !order.shippedAt)
      setOrders((list) => list?.map((o) => (o.id === updated.id ? updated : o)) ?? null)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'That change could not be saved.')
    } finally {
      setSaving(null)
    }
  }

  const toShip = orders?.filter((o) => !o.shippedAt && o.status !== 'REFUNDED').length ?? 0

  return (
    <div className="tc-ledger tc-wrap">
      <nav className="tc-crumbs" aria-label="Breadcrumb">
        <Link to="/admin/buylist">Admin</Link><span aria-hidden="true">/</span><span>Orders</span>
      </nav>
      <header className="tc-ledger-head">
        <div>
          <h1>Orders</h1>
          <p>{orders ? `${toShip} to ship. Showing the latest ${orders.length}.` : 'Orders paid on the website.'}</p>
        </div>
      </header>

      {error && <p className="tc-ledger-error" role="alert">{error}</p>}
      {!orders && !error && <p className="tc-ledger-muted">Loading orders…</p>}
      {orders?.length === 0 && <p className="tc-ledger-muted">No website orders yet.</p>}

      <ul className="tc-orders">
        {orders?.map((o) => (
          <li key={o.id} className="tc-order">
            <div className="tc-order-head">
              <h2>Order #{o.id}</h2>
              <span className={`tc-order-status is-${o.status.toLowerCase()}`}>{STATUS[o.status] ?? o.status}</span>
              <time dateTime={o.createdAt}>{new Date(o.createdAt).toLocaleDateString('en-CA', { dateStyle: 'medium' })}</time>
              <strong>{formatCad(o.amountTotal ?? 0)}</strong>
            </div>
            <div className="tc-order-body">
              <div>
                <h3>Items</h3>
                <ul>{o.items.map((item) => <li key={item}>{item}</li>)}</ul>
                {o.refundedAmount !== null && <p>Refunded {formatCad(o.refundedAmount)}</p>}
              </div>
              <div>
                <h3>Ship to</h3>
                <p className="tc-order-address">{o.shippingAddress ?? 'See the payment in Stripe'}</p>
                {o.customerEmail && <a href={`mailto:${o.customerEmail}`}>{o.customerEmail}</a>}
              </div>
              <div>
                <h3>Ledger</h3>
                <p>{o.ledgerSales > 0 ? `${o.ledgerSales} of ${o.items.length} recorded` : <>Not recorded. <Link to="/admin/ledger">Add it</Link></>}</p>
              </div>
            </div>
            {o.status !== 'REFUNDED' && (
              <button type="button" className="tc-button tc-button-ghost" disabled={saving === o.id} onClick={() => toggleShipped(o)}>
                {o.shippedAt ? 'Shipped. Undo' : 'Mark as shipped'}
              </button>
            )}
          </li>
        ))}
      </ul>
    </div>
  )
}
