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

  let versions = $state([])
  let status = $state('loading')

  onMount(() => {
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

<a class="skip-link" href="#contenido">Ir al contenido</a>
<Topbar changelog />

<main id="contenido">
  <section class="hero changes-hero" aria-labelledby="changes-title">
    <DitherGradient preset="hero" />
    <div class="wrap hero-content">
      <p class="university"><span aria-hidden="true"></span> Historial de versiones</p>
      <h1 id="changes-title"><em>Novedades</em></h1>
      <p class="lead">Lo nuevo, lo que mejoró y lo que corregimos en cada versión de Basadrito.</p>
    </div>
  </section>

  <div class="wrap changes-list">
    {#if status === 'loading'}
      <p role="status">Cargando el historial de versiones…</p>
    {:else if status === 'unavailable'}
      <p role="status">No pudimos cargar el historial. <a href={releasesUrl}>Consultar versiones en GitHub</a>.</p>
    {:else if !versions.length}
      <p role="status">Todavía no hay versiones públicas.</p>
    {:else}
      <ol class="version-list" aria-label="Versiones publicadas">
        {#each versions as version, index (version.tag)}
          <li>
            <article class="version-card">
              <div class="version-meta">
                <span class="badge-beta">{version.preview ? 'Prelanzamiento' : 'Estable'}</span>
                {#if index === 0}<span class="version-latest">Más reciente</span>{/if}
                {#if version.date}<time datetime={version.date}>{dates.format(new Date(version.date))}</time>{/if}
              </div>
              <h2>{version.title}</h2>
              {#if version.notes.trim()}
                <div class="version-notes">{@html version.notes}</div>
              {:else}
                <p class="version-notes">Esta versión no tiene notas publicadas.</p>
              {/if}
              <a class="version-source" href={version.url} aria-label={'Ver ' + version.tag + ' en GitHub'}>Ver publicación en GitHub <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                <path d="M13 5h6v6M19 5l-8 8M18 14v5a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1h5" />
              </svg></a>
            </article>
          </li>
        {/each}
      </ol>
    {/if}
  </div>
</main>

<footer class="wrap footer">
  <a href="/">Volver al inicio</a>
  <a href={releasesUrl}>Todas las versiones en GitHub</a>
</footer>

<style>
  .changes-hero { padding-block: clamp(116px, 12vw, 162px) clamp(50px, 7vw, 86px); }
  .changes-hero h1 { font-size: clamp(3.1rem, 8vw, 6.2rem); }
  .changes-hero .lead { margin-top: 16px; }
  .changes-list { max-width: 760px; padding-bottom: 46px; }
  .version-list { display: grid; gap: 20px; margin: 0; padding: 0; list-style: none; }
  .version-card { padding: clamp(18px, 4vw, 32px); border: 1px solid var(--line); border-radius: 16px; background: #1b1016; overflow-wrap: anywhere; }
  .version-meta { display: flex; flex-wrap: wrap; gap: 8px 12px; align-items: center; color: var(--muted); font-size: .8rem; }
  .version-meta time { margin-left: auto; }
  .version-latest { color: var(--accent); font-weight: 650; }
  .version-card h2 { margin-top: 12px; color: #fff4ed; font-size: clamp(1.35rem, 4vw, 1.9rem); letter-spacing: -.03em; }
  .version-notes { margin-top: 16px; color: #f0dfe0; line-height: 1.55; font-size: .94rem; }
  .version-notes :global(:is(h2, h3, h4, h5, h6)) { margin: 16px 0 4px; color: #fff4ed; font-size: 1rem; }
  .version-notes :global(p + p) { margin-top: 8px; }
  .version-notes :global(:is(ul, ol)) { margin: 4px 0 8px; padding-left: 1.25em; }
  .version-notes :global(a) { color: var(--accent); }
  .version-notes :global(pre) { overflow-x: auto; }
  .version-notes :global(table) { display: block; overflow-x: auto; }
  .version-source { display: inline-flex; align-items: center; gap: 6px; min-height: 44px; margin-top: 6px; color: var(--accent); font-size: .85rem; }
</style>
