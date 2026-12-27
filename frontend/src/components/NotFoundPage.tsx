import { Link } from 'react-router-dom'
import { usePageMeta } from '../hooks/usePageMeta'
import './Home.css'

/** Any address that isn't a page. The host sends it with a 404 status (dist/404.html). */
export function NotFoundPage() {
  usePageMeta('Page not found', { index: false })
  return (
    <div className="tc-home">
      <section className="tc-home-block">
        <div className="tc-wrap tc-about-intro">
          <h1>We couldn't find that page</h1>
          <p className="tc-hero-lede">The link may be old or mistyped.</p>
          <div className="tc-hero-ctas">
            <Link to="/shop" className="tc-button tc-button-solid">Shop cards</Link>
            <Link to="/" className="tc-button tc-button-ghost">Go to the home page</Link>
          </div>
        </div>
      </section>
    </div>
  )
}
