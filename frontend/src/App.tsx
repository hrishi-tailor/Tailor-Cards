import { lazy, Suspense, useEffect } from 'react'
import { Routes, Route, Navigate, useLocation } from 'react-router-dom'
import { HomePage } from './components/HomePage'
import { AboutPage } from './components/AboutPage'
import { NotFoundPage } from './components/NotFoundPage'
import { ShopPage } from './components/ShopPage'
import { Cart } from './components/Cart'
import { TrackLookup } from './components/TrackLookup'
import { ProtectedRoute } from './components/ProtectedRoute'
import { SiteHeader } from './components/SiteHeader'
import { SiteFooter } from './components/SiteFooter'
import { CartProvider } from './context/CartContext'

// Loaded when first opened, so shoppers don't download the admin and selling tools
const TrackBuylist = lazy(() => import('./components/TrackBuylist').then((m) => ({ default: m.TrackBuylist })))
const PhoneScanPage = lazy(() => import('./components/PhoneScanPage').then((m) => ({ default: m.PhoneScanPage })))
const AdminBuylist = lazy(() => import('./components/AdminBuylist').then((m) => ({ default: m.AdminBuylist })))
const AdminLoginPage = lazy(() => import('./components/AdminLoginPage').then((m) => ({ default: m.AdminLoginPage })))
const ListingGenerator = lazy(() => import('./components/ListingGenerator').then((m) => ({ default: m.ListingGenerator })))
const AdminProducts = lazy(() => import('./components/AdminProducts').then((m) => ({ default: m.AdminProducts })))
const AdminLedger = lazy(() => import('./components/AdminLedger').then((m) => ({ default: m.AdminLedger })))
const AdminOrders = lazy(() => import('./components/AdminOrders').then((m) => ({ default: m.AdminOrders })))
const ShippingPage = lazy(() => import('./components/PolicyPages').then((m) => ({ default: m.ShippingPage })))
const PrivacyPage = lazy(() => import('./components/PolicyPages').then((m) => ({ default: m.PrivacyPage })))
const ShowMode = lazy(() => import('./components/ShowMode').then((m) => ({ default: m.ShowMode })))
const SellRoute = lazy(() => import('./components/SellRoute').then((m) => ({ default: m.SellRoute })))
const CheckoutSuccess = lazy(() => import('./components/CheckoutSuccess').then((m) => ({ default: m.CheckoutSuccess })))

/** Scrolls to the top on page changes (but not on in-page #anchors). */
function ScrollToTop() {
  const { pathname } = useLocation()
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [pathname])
  return null
}

function AppContent() {
  return (
    <div className="tc-app-layout">
      <ScrollToTop />
      <SiteHeader />
      <main className="tc-main-content">
        <Suspense fallback={null}>
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="/about" element={<AboutPage />} />
          <Route path="/shipping" element={<ShippingPage />} />
          <Route path="/privacy" element={<PrivacyPage />} />
          <Route path="/shop" element={<ShopPage />} />
          <Route path="/shop/:category" element={<ShopPage />} />
          <Route path="/cart" element={<Cart />} />
          <Route path="/checkout/success" element={<CheckoutSuccess />} />
          <Route path="/sell" element={<SellRoute />} />
          <Route path="/track" element={<TrackLookup />} />
          <Route path="/sell/track/:token" element={<TrackBuylist />} />
          <Route path="/sell/scan/:token" element={<PhoneScanPage />} />
          <Route path="/trade-assistant" element={<Navigate to="/sell" replace />} />
          <Route path="/admin/login" element={<AdminLoginPage />} />
          <Route
            path="/admin/buylist"
            element={
              <ProtectedRoute>
                <AdminBuylist />
              </ProtectedRoute>
            }
          />
          <Route
            path="/admin/listing-generator"
            element={
              <ProtectedRoute>
                <ListingGenerator />
              </ProtectedRoute>
            }
          />
          <Route
            path="/admin/products"
            element={
              <ProtectedRoute>
                <AdminProducts />
              </ProtectedRoute>
            }
          />
          <Route
            path="/admin/ledger"
            element={
              <ProtectedRoute>
                <AdminLedger />
              </ProtectedRoute>
            }
          />
          <Route
            path="/admin/orders"
            element={
              <ProtectedRoute>
                <AdminOrders />
              </ProtectedRoute>
            }
          />
          <Route
            path="/admin/show"
            element={
              <ProtectedRoute>
                <ShowMode />
              </ProtectedRoute>
            }
          />
          <Route path="*" element={<NotFoundPage />} />
        </Routes>
        </Suspense>
      </main>
      <SiteFooter />
    </div>
  )
}

function App() {
  return (
    <CartProvider>
      <AppContent />
    </CartProvider>
  )
}

export default App
