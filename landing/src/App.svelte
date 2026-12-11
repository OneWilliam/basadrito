<script>
  import { onMount } from 'svelte'
  import DitherGradient from './DitherGradient.svelte'

  const repository = 'https://github.com/OneWilliam/basadrito'
  const releasesUrl = repository + '/releases'
  const releasesApi = 'https://api.github.com/repos/OneWilliam/basadrito/releases'
  const platforms = [
    { name: 'Android', format: 'APK · Android 7 o posterior', file: 'Basadrito-Android.apk', icon: 'android' },
    { name: 'Windows', format: 'Instalador EXE · 64 bits', file: 'Basadrito-Windows-x64-Setup.exe', icon: 'windows' },
  ]
  let stable = $state(null)
  let beta = $state(null)
  let status = $state('loading')

  onMount(() => {
    const controller = new AbortController()
    loadReleases(controller.signal).catch(() => {
      if (!controller.signal.aborted) status = 'unavailable'
    })
    return () => controller.abort()
  })

  async function loadReleases(signal) {
    const response = await fetch(releasesApi + '/latest', { signal })
    if (response.ok) {
      stable = await response.json()
    } else if (response.status !== 404) {
      throw new Error('No se pudo consultar GitHub')
    }
    status = stable ? 'ready' : 'unpublished'
    for (let page = 1; !beta; page++) {
      const previews = await fetch(releasesApi + '?per_page=100&page=' + page, { signal })
      if (!previews.ok) return
      const releases = await previews.json()
      beta = releases.find((release) =>
        release.prerelease && /^v\d+\.\d+\.\d+-beta\.\d+$/.test(release.tag_name),
      ) || null
      if (releases.length < 100) return
    }
  }

  function asset(release, file) {
    return release?.assets.find((entry) => entry.name === file)?.browser_download_url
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
    <a class="nav-release" href={releasesUrl}>GitHub <span aria-hidden="true">↗</span></a>
  </nav>
</header>

<main id="contenido">
  <section class="hero" aria-labelledby="hero-title" data-enter>
    <DitherGradient preset="mountains" />
    <div class="wrap hero-content">
      <p class="university">Para estudiantes de la UNJBG</p>
      <h1 id="hero-title">Tu campus <span>en una app.</span></h1>
      <p class="lead">Moodle e Intranet en Basadrito. Revisa tus cursos, consulta tus notas y ten a mano tus próximas entregas.</p>
      <div class="platforms" id="descargas" aria-label="Descargas de Basadrito">
        {#each platforms as platform (platform.file)}
          {@const url = asset(stable, platform.file)}
          <a class="button platform {platform.icon}" href={url || releasesUrl} aria-label={url ? 'Descargar para ' + platform.name : 'Ver publicaciones de ' + platform.name}>
            <span class="platform-icon" aria-hidden="true">{platform.icon === 'android' ? '↓' : '⊞'}</span>
            <span><strong>{platform.name}</strong><small>{platform.format}</small></span>
            <span class="arrow" aria-hidden="true">{url ? '↓' : '↗'}</span>
          </a>
        {/each}
      </div>
      <div class="release-line">
        <p aria-live="polite">
          {#if stable}
            Estable {stable.tag_name}
          {:else if status === 'unpublished'}
            Primera versión en preparación
          {:else if status === 'unavailable'}
            Consulta el estado en GitHub
          {:else}
            Consultando la versión…
          {/if}
        </p>
        <a href={releasesUrl}>Historial de versiones <span aria-hidden="true">↗</span></a>
      </div>
      {#if beta}
        <details class="beta">
          <summary>Probar la beta <span>{beta.tag_name}</span></summary>
          <p>La beta se instala junto a la versión normal y recibe sus propias actualizaciones.</p>
          <div class="beta-links">
            {#each platforms as platform (platform.file)}
              {@const url = asset(beta, platform.file)}
              {#if url}
                <a href={url}>Descargar beta para {platform.name} <span aria-hidden="true">↓</span></a>
              {/if}
            {/each}
          </div>
        </details>
      {/if}
    </div>
  </section>

  <section id="funciones" class="features" aria-labelledby="features-title">
    <div class="wrap feature-layout">
      <div class="feature-heading">
        <h2 id="features-title">Lo que necesitas para la semana</h2>
        <p>El aula virtual y la Intranet de la Universidad Nacional Jorge Basadre Grohmann, en Android y Windows.</p>
        <a class="button back-downloads" href="#descargas">Ir a descargas <span aria-hidden="true">↑</span></a>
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
  <a href={repository}>Código en GitHub <span aria-hidden="true">↗</span></a>
</footer>
