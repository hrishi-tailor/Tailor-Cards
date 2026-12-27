import { useEffect } from 'react'

const SITE = 'https://www.tailorcards.com'
const HOME_TITLE = 'Tailor Cards · Pokémon cards bought and sold in Canada'

function tag<T extends HTMLElement>(selector: string, create: () => T): T {
  const found = document.head.querySelector<T>(selector)
  if (found) return found
  const made = create()
  document.head.append(made)
  return made
}

/**
 * Browser title and what search engines read for one page. A page without its own address (not found) or that is
 * private to one visitor passes index: false.
 */
export function usePageMeta(title: string | null, { path, index = true }: { path?: string; index?: boolean } = {}) {
  useEffect(() => {
    document.title = title ? `${title} · Tailor Cards` : HOME_TITLE

    const robots = tag<HTMLMetaElement>('meta[name="robots"]', () =>
      Object.assign(document.createElement('meta'), { name: 'robots' }))
    robots.content = index ? 'index, follow' : 'noindex'

    const canonical = document.head.querySelector<HTMLLinkElement>('link[rel="canonical"]')
    if (path) {
      const link = canonical ?? tag<HTMLLinkElement>('link[rel="canonical"]', () =>
        Object.assign(document.createElement('link'), { rel: 'canonical' }))
      link.href = SITE + path
    } else {
      canonical?.remove()
    }
  }, [title, path, index])
}
