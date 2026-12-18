const repo = 'OneWilliam/basadrito'
const file = 'Basadrito-iOS-unsigned.ipa'

export function iosSource(releases, channel, origin) {
  const versions = []
  for (const release of releases) {
    const tag = release.tag_name
    const match = /^v(\d{1,3})\.(\d{1,2})\.(\d{1,2})(?:-beta\.([1-9]\d{0,2}))?$/.exec(tag)
    if (!match || release.draft || !release.published_at || release.prerelease !== Boolean(match[4]) ||
        Boolean(match[4]) !== (channel === 'beta')) continue
    const asset = release.assets.find(a => a.name === file && a.state === 'uploaded')
    if (!asset?.size) continue
    const [, major, minor, patch, beta] = match
    versions.push({
      version: [major, minor, patch].join('.'),
      buildVersion: String(major * 10000000 + minor * 100000 + patch * 1000 + Number(beta ?? 999)),
      marketingVersion: tag.slice(1),
      date: release.published_at, size: asset.size, minOSVersion: '18.2',
      downloadURL: 'https://github.com/' + repo + '/releases/download/' + tag + '/' + file,
      localizedDescription: (release.body || tag).slice(0, 3000),
    })
  }
  versions.sort((a, b) => Number(b.buildVersion) - Number(a.buildVersion))
  const name = channel === 'beta' ? 'Basadrito Beta' : 'Basadrito'
  const iconURL = origin + '/basadrito.png'
  return {
    name, identifier: 'org.basadrito.source.' + channel, iconURL,
    apps: versions.length ? [{
      name, bundleIdentifier: 'org.basadrito.app.Basadrito', developerName: 'OneWilliam',
      localizedDescription: 'Cursos, tareas y agenda académica de la UNJBG.',
      iconURL, versions, appPermissions: { entitlements: [], privacy: {} },
    }] : [],
  }
}

export default {
  async fetch(request) {
    const url = new URL(request.url)
    const channel = /^\/ios\/(stable|beta)\.json$/.exec(url.pathname)?.[1]
    if (!channel) return new Response('Not found', { status: 404 })
    const response = await fetch('https://api.github.com/repos/' + repo + '/releases?per_page=100', {
      headers: { 'User-Agent': 'basadrito-ios-source' }, cf: { cacheTtl: 300, cacheEverything: true },
    })
    if (!response.ok) return new Response('GitHub no disponible', { status: 503 })
    return Response.json(iosSource(await response.json(), channel, url.origin), {
      headers: { 'Cache-Control': 'public, max-age=300' },
    })
  },
}
