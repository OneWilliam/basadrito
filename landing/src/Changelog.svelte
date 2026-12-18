<script>
  import { onMount } from 'svelte'
  import { marked } from 'marked'
  import DOMPurify from 'dompurify'
  import DitherGradient from './DitherGradient.svelte'
  import Topbar from './Topbar.svelte'
  import { fetchReleases, releasesUrl } from './releases.js'

  const dates = new Intl.DateTimeFormat('es-PE', {
    day: 'numeric', month: 'long', year: 'numeric', timeZone: 'America/Lima',
  })

  // Los títulos de portada coinciden con los de Novedades en la app.
  const coverTitles = new Map([
    ['v0.1.0-beta.8', 'Tu semana y tu aula'],
    ['v0.1.0-beta.7', 'Consultor académico'],
    ['v0.1.0-beta.6', 'Búsqueda global'],
    ['v0.1.0-beta.5', 'Personas y mensajes'],
    ['v0.1.0-beta.4', 'Tu aula virtual'],
  ])

  let requested = $state('')
  let versions = $state([])
  const version = $derived(versions.find((entry) => entry.tag === requested) ?? versions[0])

  function syncVersion() {
    requested = new URLSearchParams(location.search).get('version') ?? ''
  }

  function versionHref(tag) {
    return '/changelog?' + new URLSearchParams({ version: tag })
  }

  function chooseVersion(tag) {
    if (!versions.some((entry) => entry.tag === tag) || version?.tag === tag) return
    history.pushState(null, '', versionHref(tag))
    syncVersion()
  }

  function followVersion(event, tag) {
    if (event.button || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return
    event.preventDefault()
    chooseVersion(tag)
  }

  let status = $state('loading')

  onMount(() => {
    syncVersion()
    const controller = new AbortController()
    fetchReleases(controller.signal).then((data) => {
      versions = data
        .filter((release) => !release.draft && typeof release.tag_name === 'string' && release.tag_name)
        .sort((a, b) => (Date.parse(b.published_at) || 0) - (Date.parse(a.published_at) || 0))
        .map((release) => ({
          tag: release.tag_name,
          title: release.name?.trim() || release.tag_name,
          preview: release.prerelease,
          date: Number.isFinite(Date.parse(release.published_at)) ? release.published_at : null,
          url: releasesUrl + '/tag/' + encodeURIComponent(release.tag_name),
          notes: DOMPurify.sanitize(marked.parse(release.body || '', {
            walkTokens(token) {
              if (token.type === 'heading') token.depth = Math.min(6, Math.max(3, token.depth + 1))
            },
          }), {
            ALLOWED_TAGS: ['p', 'h2', 'h3', 'h4', 'h5', 'h6', 'ul', 'ol', 'li', 'strong', 'em', 'code', 'pre', 'blockquote', 'a', 'br', 'hr', 'table', 'thead', 'tbody', 'tr', 'th', 'td', 'del'],
            ALLOWED_ATTR: ['href'],
            ALLOW_DATA_ATTR: false,
          }),
        }))
      status = 'ready'
    }).catch(() => {
      if (!controller.signal.aborted) status = 'unavailable'
    })
    return () => controller.abort()
  })
</script>

<svelte:window onpopstate={syncVersion} />

<a class="skip-link" href="#contenido">Ir al contenido</a>
<Topbar changelog />

<main id="contenido">
  <section class="hero changes-hero" aria-labelledby="changes-title">
    <DitherGradient preset="hero" />
    <div class="wrap hero-content">
      <p class="university"><span aria-hidden="true"></span> Historial de versiones</p>
      <h1 id="changes-title">Novedades</h1>
      <p class="lead">Lo nuevo, lo que mejoró y lo que corregimos en cada versión de Basadrito.</p>
    </div>
  </section>

  <div class="wrap changes-list">
    {#if status === 'loading'}
      <p role="status">Cargando el historial de versiones…</p>
    {:else if status === 'unavailable'}
      <p role="status">No pudimos cargar el historial. <a href={releasesUrl}>Consultar versiones en GitHub</a>.</p>
    {:else if !version}
      <p role="status">Todavía no hay versiones públicas.</p>
    {:else}
      <div class="versions-layout">
        <nav class="version-index" aria-labelledby="version-index-title">
          <h2 id="version-index-title">Versiones</h2>
          <ol>
            {#each versions as entry, index (entry.tag)}
              <li>
                <a href={versionHref(entry.tag)} aria-current={entry.tag === version.tag ? 'true' : undefined} onclick={(event) => followVersion(event, entry.tag)}>
                  <span>{entry.tag}</span>
                  {#if index === 0}<small>Más reciente</small>{/if}
                </a>
              </li>
            {/each}
          </ol>
        </nav>
        <div class="version-picker">
          <label for="release-version">Versión</label>
          <select id="release-version" value={version.tag} onchange={(event) => chooseVersion(event.currentTarget.value)}>
            {#each versions as entry, index (entry.tag)}
              <option value={entry.tag}>{entry.tag}{index === 0 ? ' · Más reciente' : ''}</option>
            {/each}
          </select>
        </div>
        <article class="version-card" aria-labelledby="version-title">
          <header class="version-banner">
            <DitherGradient preset="signal" />
            <div class="banner-content">
              <div class="version-meta">
                <span class="version-tag">{version.tag}</span>
                <span class="badge-beta">{version.preview ? 'Prelanzamiento' : 'Estable'}</span>
                {#if version.date}<time datetime={version.date}>{dates.format(new Date(version.date))}</time>{/if}
              </div>
              <h2 id="version-title" aria-live="polite">{coverTitles.get(version.tag) ?? version.title}</h2>
            </div>
          </header>
          <div class="version-body">
            {#if version.notes.trim()}
              <div class="version-notes">{@html version.notes}</div>
            {:else}
              <p class="version-notes">Esta versión no tiene notas publicadas.</p>
            {/if}
            <a class="version-source" href={version.url} aria-label={'Ver ' + version.tag + ' en GitHub'}>Ver publicación en GitHub <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M13 5h6v6M19 5l-8 8M18 14v5a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1h5" />
            </svg></a>
          </div>
        </article>
      </div>
    {/if}
  </div>
</main>

<footer class="wrap footer">
  <a href="/">Volver al inicio</a>
  <a href={releasesUrl}>Todas las versiones en GitHub</a>
</footer>

<style>
  .changes-hero { padding-block: clamp(104px, 10vw, 126px) 36px; }
  .changes-hero h1 { color: var(--accent); font: italic 400 clamp(3rem, 7vw, 5.2rem)/1 Georgia, serif; letter-spacing: -.06em; }
  .changes-hero .lead { margin-top: 10px; }
  .changes-list { width: min(1000px, calc(100% - 36px)); padding-bottom: 46px; }
  .versions-layout { display: grid; grid-template-columns: 204px minmax(0, 1fr); align-items: start; gap: 22px; }
  .version-index { position: sticky; top: 16px; display: block; padding: 15px; border: 1px solid var(--line); border-radius: 16px; background: #1b1016; }
  .version-index h2, .version-picker label { margin-bottom: 8px; font-size: .9rem; font-weight: 700; color: var(--muted); }
  .version-index ol { display: grid; gap: 4px; max-height: calc(100dvh - 100px); overflow-y: auto; list-style: none; margin: 0; padding: 3px; }
  .version-index a { display: flex; flex-direction: column; justify-content: center; gap: 2px; padding: 5px 10px; border-radius: 8px; overflow-wrap: anywhere; }
  .version-index a[aria-current="true"] { color: var(--accent); background: #58202b; }
  .version-index a:focus-visible { outline-offset: -2px; }
  .version-index small { color: var(--muted); font-weight: 500; }
  .version-picker { display: none; }
  .version-picker select { display: block; min-height: 44px; width: 100%; padding: 8px 12px; border: 1px solid var(--line); border-radius: 10px; color: #fff4ed; background: #261218; font: inherit; }
  .version-card { overflow: hidden; border: 1px solid var(--line); border-radius: 16px; background: #1b1016; overflow-wrap: anywhere; }
  .version-banner { position: relative; isolation: isolate; overflow: hidden; padding: clamp(18px, 4vw, 34px); background: radial-gradient(ellipse at right, #822336, #240e19 72%); border-bottom: 1px solid var(--line); }
  .version-banner::after { content: ""; position: absolute; inset: 0; z-index: -1; background: linear-gradient(95deg, #260e19ed 10%, #260e19aa 58%, #260e1940); pointer-events: none; }
  .version-meta { display: flex; flex-wrap: wrap; gap: 8px 10px; align-items: center; color: #fff0ee; font-size: .8rem; }
  .version-tag { padding: 4px 8px; border-radius: 7px; border: 1px solid var(--line); background: #180d13; font-weight: 680; }
  .version-card h2 { margin-top: 15px; color: #fff4ed; font-size: clamp(1.6rem, 5vw, 2.85rem); letter-spacing: -.045em; line-height: 1.04; }
  .version-body { padding: clamp(18px, 4vw, 30px); }
  .version-notes { color: #f0dfe0; line-height: 1.6; font-size: .95rem; }
  .version-notes :global(:is(h3, h4, h5, h6)) { margin: 20px 0 6px; color: #fff4ed; font-size: 1.08rem; }
  .version-notes :global(h3) { padding-top: 10px; border-top: 1px solid var(--line); }
  @media (max-width: 680px) {
    .versions-layout { grid-template-columns: minmax(0, 1fr); gap: 14px; }
    .version-index { display: none; }
    .version-picker, .version-picker label { display: block; }
  }
  .version-notes :global(p + p) { margin-top: 8px; }
  .version-notes :global(:is(ul, ol)) { margin: 4px 0 8px; padding-left: 1.25em; }
  .version-notes :global(a) { color: var(--accent); }
  .version-notes :global(pre) { overflow-x: auto; }
  .version-notes :global(table) { display: block; overflow-x: auto; }
  .version-source { display: inline-flex; align-items: center; gap: 6px; min-height: 44px; margin-top: 6px; color: var(--accent); font-size: .85rem; }
</style>
