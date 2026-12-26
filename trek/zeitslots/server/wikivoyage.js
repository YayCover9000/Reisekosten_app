// Sights and activities from Wikivoyage listings (CC BY-SA). Reads only, no account.
const API = 'https://en.wikivoyage.org/w/api.php'

async function api(params) {
  const url = `${API}?${new URLSearchParams({ format: 'json', formatversion: '2', ...params })}`
  const response = await fetch(url, {
    headers: { 'user-agent': 'trek-zeitslots-plugin/0.1.0' },
    signal: AbortSignal.timeout(10_000),
  })
  if (!response.ok) throw new Error(`Wikivoyage antwortet mit Status ${response.status}`)
  const data = await response.json()
  if (data.error) throw new Error(`Wikivoyage meldet: ${data.error.info}`)
  return data
}

/** Splits at "|" outside of nested {{...}} and [[...]]. Returns the parts and the index after "}}". */
function splitTemplate(text, start) {
  const parts = []
  let depth = 0
  let from = start + 2
  for (let i = from; i < text.length; i += 1) {
    const pair = text.slice(i, i + 2)
    if (pair === '{{' || pair === '[[') {
      depth += 1
      i += 1
    } else if (pair === '}}' && depth === 0) {
      parts.push(text.slice(from, i))
      return { parts, end: i + 2 }
    } else if (pair === '}}' || pair === ']]') {
      depth -= 1
      i += 1
    } else if (text[i] === '|' && depth === 0) {
      parts.push(text.slice(from, i))
      from = i + 1
    }
  }
  return null // never closed
}

function plain(wikitext) {
  return wikitext
    .replace(/<!--[\s\S]*?-->|<ref[^>]*\/>|<ref[\s\S]*?<\/ref>|<[^>]+>/g, '')
    .replace(/\[\[(?:[^\]|]*\|)?([^\]]*)\]\]/g, '$1')
    .replace(/\[https?:\S+ ([^\]]*)\]/g, '$1')
    .replace(/\{\{([^{}]*)\}\}/g, (_, inner) => inner.split('|').reverse().join(' ')) // {{USD|25}} -> 25 USD
    .replace(/'{2,}/g, '')
    .replace(/&nbsp;/g, ' ').replace(/&ndash;/g, '–').replace(/&amp;/g, '&')
    .replace(/\s+/g, ' ')
    .trim()
}

/** Only a text that is nothing but one amount becomes a number; anything else is for the owner to read. */
function exactPrice(text) {
  if (/^free( admission| entry)?\.?$/i.test(text)) return { price: 0, currency: null }
  const match = /^(US\$|\$|€|£|¥)\s?(\d+(?:\.\d{1,2})?)$/.exec(text) || /^(\d+(?:\.\d{1,2})?) ?([A-Z]{3}|€)$/.exec(text)
  if (!match) return { price: null, currency: null }
  const [symbol, amount] = /^\d/.test(match[1]) ? [match[2], match[1]] : [match[1], match[2]]
  // "$" and "¥" stand for several currencies, so the owner picks.
  const currency = { 'US$': 'USD', '€': 'EUR', '£': 'GBP', $: null, '¥': null }
  return { price: Number(amount), currency: symbol in currency ? currency[symbol] : symbol }
}

function parseListings(wikitext) {
  const listings = []
  for (const match of wikitext.matchAll(/\{\{\s*(see|do|listing)\s*(?=\|)/gi)) {
    const template = splitTemplate(wikitext, match.index)
    if (!template) continue
    const fields = {}
    for (const part of template.parts.slice(1)) {
      const at = part.indexOf('=')
      if (at > 0) fields[part.slice(0, at).trim().toLowerCase()] = plain(part.slice(at + 1))
    }
    const type = match[1].toLowerCase() === 'listing' ? fields.type : match[1].toLowerCase()
    if (!fields.name || !['see', 'do'].includes(type)) continue
    listings.push({
      name: fields.name,
      type,
      url: /^https?:\/\//.test(fields.url || '') ? fields.url : null,
      address: fields.address || null,
      hours: fields.hours || null,
      priceText: fields.price || null,
      ...exactPrice(fields.price || ''),
      edited: /^\d{4}-\d{2}-\d{2}$/.test(fields.lastedit || '') ? fields.lastedit : null,
      content: (fields.content || fields.description || '').slice(0, 300),
    })
  }
  return listings
}

async function findPages(text) {
  const data = await api({ action: 'query', list: 'prefixsearch', pssearch: text, pslimit: '20' })
  return data.query.prefixsearch.map((page) => page.title)
}

async function readPage(title) {
  const { parse } = await api({ action: 'parse', prop: 'wikitext|revid', redirects: '1', page: title })
  return {
    page: parse.title,
    source: `https://en.wikivoyage.org/w/index.php?oldid=${parse.revid}`,
    queriedAt: new Date().toISOString(),
    listings: parseListings(parse.wikitext),
  }
}

module.exports = { parseListings, exactPrice, findPages, readPage }
