export const repository = 'https://github.com/OneWilliam/basadrito'
export const releasesUrl = repository + '/releases'

export async function fetchReleases(signal) {
  const response = await fetch('https://api.github.com/repos/OneWilliam/basadrito/releases?per_page=100', {
    signal,
    headers: { Accept: 'application/vnd.github+json' },
  })
  if (!response.ok) throw new Error('No se pudo consultar GitHub')
  const releases = await response.json()
  if (!Array.isArray(releases)) throw new Error('Historial no disponible')
  return releases
}
