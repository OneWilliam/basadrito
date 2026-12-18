# Landing de Basadrito

Sitio estático en Svelte con Vite y Bun. La portada usa el logo del proyecto y dos fondos con tramado ordenado que dibuja en Canvas. El landing consulta los releases públicos de GitHub al abrirse: si existe una versión estable la usa como descarga principal y deja la beta en un desplegable; mientras solo haya beta, la beta es la descarga principal y el sitio la marca como tal.

La tipografía es Inter variable autoalojada en `public/fonts` (SIL Open Font License 1.1, ver `LICENSE.txt`), sin pedidos a Google Fonts.

```sh
bun install --frozen-lockfile
bun run dev
bun run build
```

## Cloudflare Pages con carga directa

Si el dominio y el repositorio están en cuentas distintas, puedes publicar el sitio con la cuenta de Cloudflare que administra el dominio. En **Workers & Pages → Create application → Get started → Drag and drop your files**, sube la carpeta `dist/` generada por Bun o un ZIP con su contenido. Después, en **Custom domains → Set up a custom domain**, agrega el subdominio.

Con Direct Upload, las nuevas versiones de la app aparecen en el sitio desde GitHub Releases y el código del landing se despliega cuando vuelves a subir `dist/`. Si más adelante quieres la integración automática con Git, Cloudflare requiere un proyecto Pages distinto. [Carga directa de Pages](https://developers.cloudflare.com/pages/get-started/direct-upload/) · [Dominios de Pages](https://developers.cloudflare.com/pages/configuration/custom-domains/)

## Cloudflare Pages con GitHub

En la cuenta de Cloudflare que administra el dominio, crea un proyecto **Pages** y elige **Import an existing Git repository → Add GitHub account**. Inicia sesión en GitHub como `OneWilliam`, selecciona **Only select repositories**, marca `basadrito` y confirma con **Install & Authorize**. La instalación de GitHub concede acceso al repositorio y la cuenta de Cloudflare administra el sitio y el dominio. [Integración con GitHub](https://developers.cloudflare.com/pages/configuration/git-integration/github-integration/)

Usa la rama `main`, raíz `landing`, comando `bun run build` y directorio de salida `dist`. Limita **Build watch paths** a `landing/*` si quieres compilar la web solo cuando cambie esa carpeta.

## Crear el Worker en Cloudflare

En **Workers & Pages**, elige **Create application → From Git repository → Continue with GitHub**. Selecciona `OneWilliam/basadrito` y configura el proyecto.

| Configuración | Valor |
| --- | --- |
| Nombre del Worker | `basadrito` |
| Rama de producción | `main` |
| Root directory | `landing` |
| Build command | `bun run build` |
| Deploy command | `bun run deploy` |
| Build watch paths → Include | `landing/*` |

Desactiva **non-production branch builds** si quieres desplegar únicamente desde `main`. Si la pantalla de creación no muestra el filtro, configúralo después en **Settings → Build → Build watch paths**. Los cambios del APK o del escritorio quedan fuera del filtro. La publicación de una nueva versión cambia las descargas en el landing sin desplegarlo de nuevo.

Una vez desplegado, abre **Settings → Domains & Routes → Add → Custom Domain** y asigna el host de una zona activa de tu cuenta, por ejemplo `basadrito.glook.pro`.

## Descarga para iPhone

La tarjeta de iOS no depende de los archivos de GitHub Releases. Configura en el
entorno de compilación de Vite **el enlace oficial de Basadrito** cuando esté publicado:

- `VITE_IOS_APP_STORE_URL`: enlace HTTPS a la ficha de la app en `apps.apple.com`.
- `VITE_IOS_TESTFLIGHT_URL`: invitación pública HTTPS `https://testflight.apple.com/join/…`.

Si se configuran ambos, la tarjeta prioriza App Store. Sin enlace válido muestra
«Sin descarga pública» sin botón. Vuelve a compilar y desplegar después de
cambiar el enlace. Antes de publicarlo, confirma que apunta a Basadrito y que la
invitación de TestFlight está activa. La App Store/TestFlight no se sustituyen
con un `.ipa` de GitHub.

Actualmente `.github/workflows/release.yml` publica Android y Windows. El
proyecto Xcode está en `app/iosApp`, pero esa estructura no implica que haya una
versión distribuida. La firma y publicación con Apple son pasos separados.
