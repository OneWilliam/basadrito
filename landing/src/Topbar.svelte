<script>
  import { releasesUrl } from './releases.js'
  let { changelog = false } = $props()
</script>

<header class="wrap topbar">
  <a class="brand" href="/">
    <img src="/basadrito.png" width="33" height="33" alt="" />
    <span>Basadrito</span>
  </a>
  <nav aria-label="Principal">
    <a href="/guia">Guía</a>
    <a href="/changelog" aria-current={changelog ? 'page' : undefined}>Novedades</a>
    <a class="nav-download" href={changelog ? '/#descargas' : '#descargas'}>Descargas</a>
    <a class="nav-release" href={releasesUrl}>GitHub
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">
        <path d="M13 5h6v6M19 5l-8 8M18 14v5a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1h5" />
      </svg>
    </a>
  </nav>
</header>
