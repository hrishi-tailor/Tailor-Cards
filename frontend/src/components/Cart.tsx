import { useState, useEffect } from 'react'
import { usePageMeta } from '../hooks/usePageMeta'
import { Link, useNavigate } from 'react-router-dom'
import { useCart } from '../context/CartContext'
import { createCheckoutSession, executeDemoCheckout } from '../api/cartApi'
import { fetchDemoStatus } from '../api/buylistApi'
import './Cart.css'

export function Cart() {
  usePageMeta('Your cart', { index: false })
  const navigate = useNavigate()
  const { cart, loading, error, removeFromCart } = useCart()
  const [removingId, setRemovingId] = useState<number | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const [isCheckingOut, setIsCheckingOut] = useState<boolean>(false)
  const [demoModeEnabled, setDemoModeEnabled] = useState<boolean>(false)

  useEffect(() => {
    fetchDemoStatus()
      .then((res) => setDemoModeEnabled(Boolean(res.demoMode)))
      .catch(() => setDemoModeEnabled(false))
  }, [])

  const handleRemove = async (itemId: number) => {
    try {
      setRemovingId(itemId)
      setActionError(null)
      await removeFromCart(itemId)
    } catch (err) {
      setActionError(err instanceof Error ? err.message : 'Failed to remove item')
    } finally {
      setRemovingId(null)
    }
  }

  const handleCheckout = async () => {
    if (!cart?.cartSessionId || items.length === 0) {
      setActionError('Cannot proceed to checkout: Your cart is empty or session is invalid.')
      return
    }
    try {
      setIsCheckingOut(true)
      setActionError(null)
      const session = await createCheckoutSession(cart.cartSessionId)
      if (session && session.url && session.url.trim().length > 0) {
        window.location.href = session.url
      } else {
        throw new Error('No checkout URL returned from payment server.')
      }
    } catch (err) {
      const errorMessage = err instanceof Error ? err.message : 'Unable to initiate checkout.'
      console.error('Checkout error:', errorMessage)
      setActionError(errorMessage)
    } finally {
      setIsCheckingOut(false)
    }
  }

  const handleDemoCheckout = async () => {
    if (!demoModeEnabled) {
      setActionError('Demo checkout is disabled on this server.')
      return
    }
    if (!cart?.cartSessionId || items.length === 0) {
      setActionError('Cannot proceed to demo checkout: Your cart is empty.')
      return
    }
    try {
      setIsCheckingOut(true)
      setActionError(null)
      const res = await executeDemoCheckout(cart.cartSessionId)
      navigate(`/checkout/success?session_id=${encodeURIComponent(res.sessionId || 'demo_recruiter_instant_checkout')}`)
    } catch (err) {
      const errorMessage = err instanceof Error ? err.message : 'Demo checkout failed.'
      console.error('Demo checkout error:', errorMessage)
      setActionError(errorMessage)
    } finally {
      setIsCheckingOut(false)
    }
  }

  if (loading && !cart) {
    return (
      <div className="tc-cart-wrapper">
        <div className="tc-status-box">
          <div className="tc-spinner" />
          <p>Loading your shopping cart...</p>
        </div>
      </div>
    )
  }

  if (error && !cart) {
    return (
      <div className="tc-cart-wrapper">
        <div className="tc-status-box">
          <h2>Unable to load cart</h2>
          <p>{error}</p>
          <Link to="/shop" className="tc-browse-btn">
            Return to Catalog
          </Link>
        </div>
      </div>
    )
  }

  const items = cart?.items || []
  const totalItems = cart?.totalItems ?? 0
  const totalPrice = cart?.totalPrice ?? 0

  if (items.length === 0) {
    return (
      <div className="tc-cart-wrapper">
        <div className="tc-empty-cart-card">
          <div className="tc-empty-icon-wrap">
            <svg className="tc-empty-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
              <circle cx="9" cy="21" r="1" />
              <circle cx="20" cy="21" r="1" />
              <path d="M1 1h4l2.68 13.39a2 2 0 0 0 2 1.61h9.72a2 2 0 0 0 2-1.61L23 6H6" />
            </svg>
          </div>
          <h2>Your Cart is Empty</h2>
          <p>You haven't added any cards yet. Browse singles, graded cards and sealed product in the shop.</p>
          <Link to="/shop" className="tc-browse-btn">
            Browse All Cards
          </Link>
        </div>
      </div>
    )
  }

  return (
    <div className="tc-cart-wrapper">
      {actionError && (
        <div className="tc-cart-error-banner" role="alert">
          <svg
            className="tc-cart-alert-svg"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth="2"
            aria-hidden="true"
          >
            <circle cx="12" cy="12" r="10" />
            <line x1="12" y1="8" x2="12" y2="12" />
            <line x1="12" y1="16" x2="12.01" y2="16" />
          </svg>
          <div className="tc-cart-alert-content">
            <span className="tc-cart-alert-title">Checkout Error</span>
            <span className="tc-cart-alert-msg">{actionError}</span>
          </div>
          <button
            type="button"
            className="tc-cart-alert-close"
            onClick={() => setActionError(null)}
            aria-label="Dismiss error"
          >
            &times;
          </button>
        </div>
      )}

      {/* Two-Column Layout (Left 75%, Right 25%) */}
      <div className="tc-cart-grid-layout">
        {/* Left Column (75%): Cart Items List */}
        <section className="tc-cart-items-card">
          <div className="tc-cart-card-header">
            <h1>Shopping Cart</h1>
            <span className="tc-cart-session-info">
              Guest Session: <code>{cart?.cartSessionId}</code>
            </span>
          </div>

          <div className="tc-cart-items-list">
            {items.map((item) => (
              <article key={item.id} className="tc-cart-item-row">
                {/* Image on Left */}
                <div className="tc-cart-item-img-wrap">
                  {item.imageUrl ? (
                    <img
                      src={item.imageUrl}
                      alt={item.productName}
                      className="tc-cart-item-img"
                    />
                  ) : (
                    <div className="tc-cart-no-img">No Image</div>
                  )}
                </div>

                {/* Details in Middle */}
                <div className="tc-cart-item-info">
                  <h2 className="tc-cart-item-title">{item.productName}</h2>
                  <div className="tc-cart-item-meta">
                    <span className="tc-cart-qty-pill">Qty: {item.quantity}</span>
                    {item.quantity > 1 && (
                      <span className="tc-cart-unit-price">
                        ${typeof item.price === 'number' ? item.price.toFixed(2) : item.price} each
                      </span>
                    )}
                  </div>
                  <button
                    type="button"
                    onClick={() => handleRemove(item.id)}
                    disabled={removingId === item.id}
                    className="tc-cart-remove-btn"
                  >
                    {removingId === item.id ? 'Removing...' : 'Remove item'}
                  </button>
                </div>

                {/* Price on Right */}
                <div className="tc-cart-item-price-wrap">
                  <p className="tc-cart-item-total">
                    ${typeof item.subtotal === 'number' ? item.subtotal.toFixed(2) : item.subtotal}
                  </p>
                </div>
              </article>
            ))}
          </div>

          {/* Left Column Subtotal */}
          <div className="tc-cart-left-footer">
            <Link to="/shop" className="tc-continue-link">
              ← Continue Shopping
            </Link>
            <div className="tc-cart-left-subtotal">
              Subtotal ({totalItems} {totalItems === 1 ? 'item' : 'items'}):
              <strong>${typeof totalPrice === 'number' ? totalPrice.toFixed(2) : totalPrice}</strong>
            </div>
          </div>
        </section>

        {/* Right Column (25%): Order Summary Card */}
        <aside className="tc-cart-summary-card">
          <h2 className="tc-summary-title">Order Summary</h2>

          <div className="tc-summary-row">
            <span>Items ({totalItems}):</span>
            <span>${typeof totalPrice === 'number' ? totalPrice.toFixed(2) : totalPrice}</span>
          </div>

          <div className="tc-summary-row">
            <span>Insured Shipping:</span>
            <span style={{ color: 'var(--tc-green)', fontWeight: 600 }}>Free</span>
          </div>

          <div className="tc-summary-row total-row">
            <span>Estimated Total:</span>
            <span className="tc-summary-total-amount">
              ${typeof totalPrice === 'number' ? totalPrice.toFixed(2) : totalPrice}
            </span>
          </div>

          {actionError && (
            <div className="tc-summary-error-alert" role="alert">
              <svg
                className="tc-summary-alert-svg"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="2"
                aria-hidden="true"
              >
                <circle cx="12" cy="12" r="10" />
                <line x1="12" y1="8" x2="12" y2="12" />
                <line x1="12" y1="16" x2="12.01" y2="16" />
              </svg>
              <div className="tc-summary-alert-text">
                <strong>Error:</strong> {actionError}
              </div>
            </div>
          )}

          <button
            type="button"
            className="tc-checkout-btn"
            onClick={handleCheckout}
            disabled={isCheckingOut || removingId !== null}
          >
            {isCheckingOut ? (
              <span className="tc-checkout-loading-wrap">
                <span className="tc-spinner sm" aria-hidden="true" />
                <span>Connecting to Stripe...</span>
              </span>
            ) : (
              <span className="tc-checkout-btn-content">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" width="16" height="16" aria-hidden="true" className="tc-stripe-lock-icon">
                  <rect x="3" y="11" width="18" height="11" rx="2" ry="2" />
                  <path d="M7 11V7a5 5 0 0 1 10 0v4" />
                </svg>
                <span>Checkout via Stripe</span>
              </span>
            )}
          </button>

          {/* Recruiter / Public Demo Mode - only shown when DEMO_MODE is active */}
          {demoModeEnabled && (
            <div className="tc-cart-demo-box">
              <div className="tc-cart-demo-header">
                <span className="tc-cart-demo-badge">RECRUITER / DEMO MODE</span>
                <span className="tc-cart-demo-pill">No Payment Needed</span>
              </div>
              <p className="tc-cart-demo-desc">
                Test the acquisition pipeline without entering financial details:
              </p>
              <button
                type="button"
                className="tc-cart-demo-instant-btn"
                onClick={handleDemoCheckout}
                disabled={isCheckingOut || removingId !== null}
              >
                Demo checkout (no payment)
              </button>
              <div className="tc-cart-demo-stripe-note">
                <span>Or test hosted Stripe with sandbox card:</span>
                <code>4242 •••• •••• 4242</code>
                <span>Exp: <code>12/34</code> | CVC: <code>123</code></span>
              </div>
            </div>
          )}

          <div className="tc-security-note">
            Tracked &amp; insured shipping in protective sleeve + toploader
          </div>
        </aside>
      </div>
    </div>
  )
}
