<script>
  import { onMount } from 'svelte'
  import DitherGradient from './DitherGradient.svelte'
  import { iosDistribution } from './ios-distribution.js'

  const repository = 'https://github.com/OneWilliam/basadrito'
  const releasesUrl = repository + '/releases'
  const releasesApi = 'https://api.github.com/repos/OneWilliam/basadrito/releases?per_page=100'
  const betaTag = /^v\d+\.\d+\.\d+-beta\.\d+$/
  const stableTag = /^v\d+\.\d+\.\d+$/
  const platforms = [
    { name: 'Android', format: 'APK · Android 7 o posterior', file: 'Basadrito-Android.apk', icon: 'android' },
    { name: 'Windows', format: 'Instalador EXE · 64 bits', file: 'Basadrito-Windows-x64-Setup.exe', icon: 'windows' },
  ]
  const ios = iosDistribution(import.meta.env.VITE_IOS_APP_STORE_URL, import.meta.env.VITE_IOS_TESTFLIGHT_URL)
  let stable = $state(null)
  let beta = $state(null)
  let status = $state('loading')

  // Mientras solo exista la beta, ella es la descarga principal del sitio.
  const primary = $derived(stable ?? beta)
  const primaryIsBeta = $derived(Boolean(primary) && !stable)
  const extraBeta = $derived(stable && beta && beta.tag_name !== stable.tag_name ? beta : null)

  onMount(() => {
    const controller = new AbortController()
    loadReleases(controller.signal).catch(() => {
      if (!controller.signal.aborted) status = 'unavailable'
    })
    return () => controller.abort()
  })

  async function loadReleases(signal) {
    const response = await fetch(releasesApi, {
      signal,
      headers: { Accept: 'application/vnd.github+json' },
    })
    if (!response.ok) throw new Error('No se pudo consultar GitHub')
    const releases = await response.json()
    stable = releases.find((release) =>
      !release.draft && !release.prerelease && stableTag.test(release.tag_name),
    ) ?? null
    beta = releases.find((release) =>
      !release.draft && release.prerelease && betaTag.test(release.tag_name),
    ) ?? null
    status = stable || beta ? 'ready' : 'unpublished'
  }

  function asset(release, file) {
    return release?.assets.find((entry) => entry.name === file)?.browser_download_url
  }

  function downloadLabel(name) {
    return primaryIsBeta ? 'Descargar la beta para ' + name : 'Descargar para ' + name
  }
</script>

<a class="skip-link" href="#contenido">Ir al contenido</a>
<header class="wrap topbar">
  <a class="brand" href="./">
    <img src="/basadrito.png" width="33" height="33" alt="" />
    <span>Basadrito</span>
  </a>
  <nav aria-label="Principal">
    <a href="#funciones">Qué incluye</a>
    <a class="nav-download" href="#descargas">Descargas</a>
    <a class="nav-release" href={releasesUrl}>GitHub
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">
        <path d="M13 5h6v6M19 5l-8 8M18 14v5a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1h5" />
      </svg>
    </a>
  </nav>
</header>

<main id="contenido">
  <section class="hero" aria-labelledby="hero-title" data-enter>
    <DitherGradient preset="hero" />
    <div class="wrap hero-content">
      <p class="university"><span aria-hidden="true"></span> Para estudiantes de la UNJBG</p>
      <h1 id="hero-title"><em>Tu campus</em> en una app.</h1>
      <p class="lead">Moodle e Intranet en Basadrito. Revisa tus cursos, consulta tus notas y ten a mano tus próximas entregas.</p>
      <div class="platforms" id="descargas" aria-label="Descargas de Basadrito">
        {#each platforms as platform (platform.file)}
          {@const url = asset(primary, platform.file)}
          <a class="button platform {platform.icon}" href={url || releasesUrl} aria-label={url ? downloadLabel(platform.name) : 'Ver publicaciones de ' + platform.name}>
            <span class="platform-icon" aria-hidden="true">
              {#if platform.icon === 'android'}
                <svg viewBox="0 0 24 24" fill="#678e16" focusable="false">
                  <path d="M7.7 5.6 6 2.6m10.3 3L18 2.6" fill="none" stroke="#678e16" stroke-linecap="round" stroke-width="1.25" />
                  <path fill-rule="evenodd" d="M6 9a6 6 0 0 1 12 0H6Zm3.1-2.1a.8.8 0 1 0 0 1.6.8.8 0 0 0 0-1.6Zm5.8 0a.8.8 0 1 0 0 1.6.8.8 0 0 0 0-1.6Z" />
                  <path d="M6 10h12v7a2.2 2.2 0 0 1-2.2 2.2H8.2A2.2 2.2 0 0 1 6 17v-7Z" />
                  <rect x="2.3" y="9.8" width="2.8" height="8" rx="1.4" />
                  <rect x="18.9" y="9.8" width="2.8" height="8" rx="1.4" />
                  <rect x="8.5" y="17.1" width="2.8" height="5.8" rx="1.4" />
                  <rect x="12.7" y="17.1" width="2.8" height="5.8" rx="1.4" />
                </svg>
              {:else}
                <svg viewBox="0 0 24 24" fill="currentColor" focusable="false">
                  <path d="M4 5.6 11 4.7v6.8H4zM12.6 4.5 20 3.5v8h-7.4zM4 12.5h7v6.8L4 18.4zM12.6 12.6H20v8l-7.4-1z" />
                </svg>
              {/if}
            </span>
            <span><strong>{platform.name}</strong><small>{platform.format}</small></span>
            <span class="arrow" aria-hidden="true">
              {#if url}
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" focusable="false">
                  <path d="M12 4v12m0 0 4.5-4.5M12 16l-4.5-4.5M5 20h14" />
                </svg>
              {:else}
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" focusable="false">
                  <path d="M13 5h6v6M19 5l-8 8M18 14v5a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1h5" />
                </svg>
              {/if}
            </span>
          </a>
        {/each}
        {#snippet iosCard()}
          <span class="platform-icon" aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="currentColor" focusable="false">
              <path d="M12.152 6.896c-.948 0-2.415-1.078-3.96-1.04-2.04.027-3.91 1.183-4.961 3.014-2.117 3.675-.546 9.103 1.519 12.09 1.013 1.454 2.208 3.09 3.792 3.039 1.52-.065 2.09-.987 3.935-.987 1.831 0 2.35.987 3.96.948 1.637-.026 2.676-1.48 3.676-2.948 1.156-1.688 1.636-3.325 1.662-3.415-.039-.013-3.182-1.221-3.22-4.857-.026-3.04 2.48-4.494 2.597-4.559-1.429-2.09-3.623-2.324-4.39-2.376-2-.156-3.675 1.09-4.61 1.09zM15.53 3.83c.843-1.012 1.4-2.427 1.245-3.83-1.207.052-2.662.805-3.532 1.818-.78.896-1.454 2.338-1.273 3.714 1.338.104 2.715-.688 3.559-1.701" />
            </svg>
          </span>
          <span><strong>iOS</strong><small>{ios.detail}</small></span>
          {#if ios.url}
            <span class="arrow" aria-hidden="true">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" focusable="false">
                <path d="M13 5h6v6M19 5l-8 8M18 14v5a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1h5" />
              </svg>
            </span>
          {/if}
        {/snippet}
        {#if ios.url}
          <a class="button platform ios" href={ios.url} aria-label={ios.label}>
            {@render iosCard()}
          </a>
        {:else}
          <div class="platform ios platform-unavailable">
            {@render iosCard()}
          </div>
        {/if}
      </div>
      <div class="release-line">
        <p aria-live="polite">
          {#if status === 'ready'}
            {#if primaryIsBeta}
              <span class="badge-beta">Beta</span> {primary.tag_name}
              <span class="release-note">· aún sin versión estable</span>
            {:else}
              Estable {primary.tag_name}
            {/if}
          {:else if status === 'unpublished'}
            Primera versión en preparación
          {:else if status === 'unavailable'}
            Consulta el estado en GitHub
          {:else}
            Consultando la versión…
          {/if}
        </p>
        <a href={releasesUrl}>Historial de versiones
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">
            <path d="M13 5h6v6M19 5l-8 8M18 14v5a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1h5" />
          </svg>
        </a>
      </div>
      {#if extraBeta}
        <details class="beta">
          <summary>Probar la beta <span>{extraBeta.tag_name}</span></summary>
          <p>La beta se instala junto a la versión normal y recibe sus propias actualizaciones.</p>
          <div class="beta-links">
            {#each platforms as platform (platform.file)}
              {@const url = asset(extraBeta, platform.file)}
              {#if url}
                <a href={url}>Descargar beta para {platform.name}
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">
                    <path d="M12 4v12m0 0 4.5-4.5M12 16l-4.5-4.5M5 20h14" />
                  </svg>
                </a>
              {/if}
            {/each}
          </div>
        </details>
      {/if}
      <figure class="app-preview" aria-labelledby="preview-caption">
        <figcaption id="preview-caption" class="preview-bar">
          <span class="window-controls" aria-hidden="true"><i></i><i></i><i></i></span>
          <span>Basadrito <span class="preview-bar-divider">/</span> Inicio</span>
          <span class="preview-label">Vista ilustrativa</span>
        </figcaption>
        <div class="preview-content">
          <aside class="preview-sidebar" aria-label="Secciones de ejemplo">
            <span class="preview-brand"><img src="/basadrito.png" width="25" height="25" alt="" /> Basadrito</span>
            <ul><li class="preview-current">Inicio</li><li>Cursos</li><li>Calendario</li></ul>
            <span class="preview-campus">UNJBG · Portal académico</span>
          </aside>
          <div class="preview-main">
            <p class="preview-kicker">PANEL ACADÉMICO</p>
            <h2>Tu semana, a la vista.</h2>
            <div class="preview-cards">
              <div><span>Moodle</span><strong>Cursos</strong><small>Material y actividades</small></div>
              <div><span>Intranet</span><strong>Notas</strong><small>Calificaciones por curso</small></div>
              <div><span>Agenda</span><strong>Calendario</strong><small>Entregas y fechas clave</small></div>
            </div>
          </div>
        </div>
      </figure>
    </div>
  </section>

  <section id="funciones" class="features" aria-labelledby="features-title">
    <div class="wrap feature-layout">
      <div class="feature-heading">
        <h2 id="features-title">Lo que necesitas para la semana</h2>
        <p>El aula virtual y la Intranet de la Universidad Nacional Jorge Basadre Grohmann. Consulta qué plataformas están disponibles en Descargas.</p>
        <a class="button back-downloads" href="#descargas">Ir a descargas
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">
            <path d="M12 19V6m0 0 5 5m-5-5-5 5" />
          </svg>
        </a>
      </div>
      <div class="feature-panel">
        <DitherGradient preset="signal" />
        <dl>
          <div><dt>Cursos</dt><dd>Consulta tus materias y el material de Moodle.</dd></div>
          <div><dt>Notas</dt><dd>Revisa tus calificaciones desde la Intranet.</dd></div>
          <div><dt>Calendario</dt><dd>Encuentra las actividades y entregas que se acercan.</dd></div>
        </dl>
      </div>
    </div>
  </section>
</main>

<footer class="wrap footer">
  <span>Basadrito</span>
  <a href={repository}>Código en GitHub
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">
      <path d="M13 5h6v6M19 5l-8 8M18 14v5a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1h5" />
    </svg>
  </a>
</footer>

<p class="wrap brand-credit" lang="en">
  The Android robot is reproduced or modified from work created and shared by Google and used according
  to terms described in the <a href="https://creativecommons.org/licenses/by/3.0/">Creative Commons 3.0 Attribution License</a>.
</p>
