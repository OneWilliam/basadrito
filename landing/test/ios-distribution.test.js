import test from 'node:test'
import assert from 'node:assert/strict'
import { iosDistribution } from '../src/ios-distribution.js'

test('iOS has no clickable download before publication', () => {
  assert.deepEqual(iosDistribution(undefined, ''), { url: null, detail: 'Sin descarga pública', label: null })
})

test('App Store takes priority over TestFlight', () => {
  const ios = iosDistribution('https://apps.apple.com/pe/app/ejemplo/id123456789', 'https://testflight.apple.com/join/Ab12Cd34')
  assert.equal(ios.url, 'https://apps.apple.com/pe/app/ejemplo/id123456789')
  assert.match(ios.detail, /App Store/)
})

test('activates an exact TestFlight invitation and rejects unrelated URLs', () => {
  const ios = iosDistribution('https://apps.apple.com/pe/search', 'https://testflight.apple.com/join/Ab12Cd34')
  assert.equal(ios.url, 'https://testflight.apple.com/join/Ab12Cd34')
  for (const link of [
    'http://testflight.apple.com/join/Ab12Cd34',
    'https://testflight.apple.com.example.com/join/Ab12Cd34',
    'https://example.org/app.ipa',
    'https://testflight.apple.com/',
    'https://testflight.apple.com:444/join/Ab12Cd34',
  ]) assert.equal(iosDistribution('', link).url, null)
})
