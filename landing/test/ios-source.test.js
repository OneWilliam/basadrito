import test from 'node:test'
import assert from 'node:assert/strict'
import { iosSource } from '../src/worker.js'
import { iosDistribution } from '../src/ios-distribution.js'

test('only published device builds, ordered by code and isolated by channel', () => {
  const release = { tag_name: 'v0.1.0', published_at: '2026-12-14', prerelease: false,
    assets: [{ name: 'Basadrito-iOS-unsigned.ipa', state: 'uploaded', size: 42 }] }
  const beta = { ...release, tag_name: 'v0.1.0-beta.2', prerelease: true }
  const releases = [beta, release, { ...beta, tag_name: 'v0.1.0-beta.10' },
    { ...release, draft: true }, { ...release, assets: [] }]
  const stable = iosSource(releases, 'stable', 'https://example.org').apps[0]
  assert.deepEqual(stable.versions.map(v => v.buildVersion), ['100999'])
  assert.deepEqual(iosSource(releases, 'beta', '').apps[0].versions.map(v => v.buildVersion), ['100010', '100002'])
  const url = stable.versions[0].downloadURL
  assert.equal(iosDistribution('', '', url).url, url)
  assert.equal(iosDistribution('', '', url.replace('OneWilliam', 'someone')).url, null)
})
