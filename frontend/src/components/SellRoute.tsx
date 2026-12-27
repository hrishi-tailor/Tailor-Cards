import { useEffect, useState } from 'react'
import { usePageMeta } from '../hooks/usePageMeta'
import { buylistChatApi } from '../api/buylistChatApi'
import type { ChatStatus } from '../api/buylistChatApi'
import { BuylistChat } from './BuylistChat'
import { SellBuylist } from './SellBuylist'

/** /sell: the AI buylist chat when enabled (CHATBOT_ENABLED); the classic form only as a fallback when it is off. */
export function SellRoute() {
  usePageMeta('Sell your cards', { path: '/sell' })
  const [status, setStatus] = useState<ChatStatus | null | undefined>(undefined)

  useEffect(() => {
    buylistChatApi.status().then(setStatus).catch(() => setStatus(null))
  }, [])

  if (status === undefined) {
    return null
  }
  if (!status?.enabled) {
    return <SellBuylist />
  }
  return <BuylistChat status={status} />
}
