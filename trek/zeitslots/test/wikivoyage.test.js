const test = require('node:test')
const assert = require('node:assert/strict')
const { parseListings, exactPrice } = require('../server/wikivoyage')

test('reads sights and activities, skips food', () => {
  const wikitext = `==See==
* {{see
| name=[[Test Tower|Tower]] | url=https://example.org/ | address=1 {{NYCS|A}} St
| hours=Daily 9AM-5PM | price={{USD|25}}
| lastedit=2026-01-02 | content=A ''tall'' tower.<ref>x</ref>
}}
* {{do | name=Park | url=javascript:alert(1) | hours= | price= | content=}}
* {{eat | name=Diner | price=$9}}
* {{listing | type=do | name=Tour | price=$38 adults, $32 children}}
* {{see | name=Broken`
  const [tower, park, tour, ...rest] = parseListings(wikitext)
  assert.equal(rest.length, 0)
  assert.equal(tower.name, 'Tower')
  assert.equal(tower.hours, 'Daily 9AM-5PM')
  assert.equal(tower.edited, '2026-01-02')
  assert.equal(tower.content, 'A tall tower.')
  assert.deepEqual([tower.price, tower.currency], [25, 'USD'])
  assert.deepEqual([park.url, park.hours, park.priceText, park.price], [null, null, null, null])
  assert.deepEqual([tour.priceText, tour.price], ['$38 adults, $32 children', null])
})

test('only a single plain amount becomes a number', () => {
  assert.deepEqual(exactPrice('Free'), { price: 0, currency: null })
  assert.deepEqual(exactPrice('€4.50'), { price: 4.5, currency: 'EUR' })
  assert.deepEqual(exactPrice('$14'), { price: 14, currency: null })
  for (const text of ['', '€8, concession €4', '$6-14', '$183+', 'About $5', 'Free on Mondays', '1.200 €']) {
    assert.equal(exactPrice(text).price, null, text)
  }
})
