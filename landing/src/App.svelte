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
  const ios = $derived(iosDistribution(import.meta.env.VITE_IOS_APP_STORE_URL, import.meta.env.VITE_IOS_TESTFLIGHT_URL, asset(primary, 'Basadrito-iOS-unsigned.ipa')))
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
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" focusable="false">
                  <path d="M5 11a7 7 0 0 1 14 0v7a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2z" />
                  <path d="m8 4.4 1.5 2.4M16 4.4l-1.5 2.4" />
                  <circle cx="9.2" cy="13.6" r="1" fill="currentColor" stroke="none" />
                  <circle cx="14.8" cy="13.6" r="1" fill="currentColor" stroke="none" />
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
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" focusable="false">
              <rect x="7" y="2.7" width="10" height="18.6" rx="2.3" />
              <path d="M10 5.5h4m-3.5 13h3" />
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
      {#if asset(primary, 'Basadrito-iOS-unsigned.ipa')}
        <p class="ios-source">El IPA requiere firma personal con Sideloadly desde el ordenador o con SideStore o AltStore Classic. Para recibir actualizaciones, añade la fuente a SideStore o AltStore Classic.
          {#if asset(stable, 'Basadrito-iOS-unsigned.ipa')}<a href="/ios/stable.json">Fuente estable</a>{/if}
          {#if asset(beta, 'Basadrito-iOS-unsigned.ipa')}<a href="/ios/beta.json">Fuente beta</a>{/if}
        </p>
      {/if}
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
          <p>En iOS, la beta y la estable comparten identificador. Elige solo una fuente.</p>
          <div class="beta-links">
            {#if asset(extraBeta, 'Basadrito-iOS-unsigned.ipa')}
              <a href={asset(extraBeta, 'Basadrito-iOS-unsigned.ipa')}>Descargar beta para iOS · IPA sin firmar</a>
            {/if}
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
