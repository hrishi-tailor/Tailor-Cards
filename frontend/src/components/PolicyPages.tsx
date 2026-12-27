import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { usePageMeta } from '../hooks/usePageMeta'
import { siteConfig } from '../siteConfig'
import './Home.css'
import './PolicyPages.css'

function PolicyPage({ title, intro, children }: { title: string; intro: string; children: ReactNode }) {
  return (
    <div className="tc-home">
      <section className="tc-home-block">
        <article className="tc-wrap tc-policy">
          <h1>{title}</h1>
          <p className="tc-hero-lede">{intro}</p>
          {children}
        </article>
      </section>
    </div>
  )
}

/** /shipping: how orders are paid for, packed and sent. States only what checkout actually does. */
export function ShippingPage() {
  usePageMeta('Shipping', { path: '/shipping' })
  return (
    <PolicyPage title="Shipping" intro="We ship to addresses in Canada. Shipping is free, tracked and insured on every order.">
      <h2>Where we ship</h2>
      <p>Checkout only accepts Canadian addresses. Prices are in Canadian dollars.</p>
      <h2>How cards are packed</h2>
      <p>Single cards travel in a protective sleeve inside a toploader (a rigid plastic holder).</p>
      <h2>If a card sells before your payment goes through</h2>
      <p>
        Most items are one of a kind. When you start paying, your cards are set aside so nobody else can check out with
        them. In the rare case that a card you paid for is already gone, we refund it.
      </p>
    </PolicyPage>
  )
}

/** /privacy: what the site stores and which companies handle it. Update it when a service or stored field changes. */
export function PrivacyPage() {
  usePageMeta('Privacy', { path: '/privacy' })
  const { contactEmail } = siteConfig
  return (
    <PolicyPage title="Privacy" intro="What this website keeps about you, why, and which companies help run it.">
      <h2>When you buy</h2>
      <p>
        You pay on Stripe's page, so your card number never reaches us. We keep your name, email, shipping address, what
        you bought and what you paid, so we can send your order and keep sales records.
      </p>
      <h2>When you sell to us</h2>
      <p>
        We keep your email, your name if you give it, your card list and photos, your messages with the assistant and
        with us, and the deal you asked for. We also keep your IP address with a submission, to limit spam.
      </p>
      <h2>The AI assistant</h2>
      <p>
        The assistant runs on Claude, made by Anthropic. What you type in the chat and the card photos you scan are sent
        to Anthropic to recognise your cards. Please don't type personal details into the chat. A person reviews every
        deal.
      </p>
      <h2>Companies that handle data for us</h2>
      <ul>
        <li>Stripe: payments</li>
        <li>Anthropic: the AI assistant</li>
        <li>Vercel, Render and Supabase: running the website and storing its data and photos</li>
        <li>Google Fonts: the site's lettering, which your browser loads from Google</li>
      </ul>
      <p>An email service delivers our emails, and Cloudflare may check that a visitor isn't a bot.</p>
      <h2>On your device</h2>
      <p>
        The site uses your browser's storage to remember your cart and your selling session. It has no advertising or
        analytics trackers.
      </p>
      {contactEmail && (
        <>
          <h2>See or delete your data</h2>
          <p>Email <a href={`mailto:${contactEmail}`}>{contactEmail}</a> to see, correct or delete what we hold about you.</p>
        </>
      )}
      <p><Link to="/shipping">Shipping</Link></p>
    </PolicyPage>
  )
}
