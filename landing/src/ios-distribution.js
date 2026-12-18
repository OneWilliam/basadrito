// An iOS build artifact isn't itself a public installation channel.
export function iosDistribution(appStore, testFlight) {
  const store = readApprovedUrl(appStore, 'apps.apple.com', /^\/(?:[a-z]{2}\/)?app\/(?:[^/]+\/)?id\d+\/?$/)
  if (store) return { url: store, detail: 'Disponible en App Store', label: 'Abrir Basadrito para iOS en App Store' }

  const beta = readApprovedUrl(testFlight, 'testflight.apple.com', /^\/join\/[A-Za-z0-9]+\/?$/)
  if (beta) return { url: beta, detail: 'Beta pública · TestFlight', label: 'Probar Basadrito para iOS en TestFlight' }

  return { url: null, detail: 'Sin descarga pública', label: null }
}

function readApprovedUrl(value, hostname, path) {
  if (typeof value !== 'string' || !value.trim()) return null
  try {
    const url = new URL(value.trim())
    return url.protocol === 'https:' && url.hostname === hostname &&
      !url.port && !url.username && !url.password && path.test(url.pathname)
      ? url.href
      : null
  } catch {
    return null
  }
}
