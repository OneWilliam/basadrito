# Landing de Basadrito

Sitio estático en Svelte con Vite y Bun. La portada usa el logo del proyecto y dos fondos con tramado ordenado que dibuja en Canvas. El landing consulta los releases públicos de GitHub al abrirse: si existe una versión estable la usa como descarga principal y deja la beta en un desplegable; mientras solo haya beta, la beta es la descarga principal y el sitio la marca como tal.

La barra superior enlaza a `/changelog`, una página estática generada como `dist/changelog.html`. El historial toma las notas públicas de GitHub Releases, sin incluir borradores. No hay que editar la landing al publicar una versión nueva.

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

Las nuevas publicaciones de GitHub incluyen Android y Windows. La publicación de iOS está pausada hasta que haya una vía de distribución firmada. La [compilación manual de prueba](https://github.com/OneWilliam/basadrito/actions/workflows/ios-preview.yml) sigue disponible desde Actions y los IPA ya publicados no se eliminan.

La landing prioriza la ficha de App Store configurada con `VITE_IOS_APP_STORE_URL` y después la invitación pública de TestFlight en `VITE_IOS_TESTFLIGHT_URL`. Sin esos enlaces busca el archivo `Basadrito-iOS-unsigned.ipa` en la versión publicada. Si falta, desactiva la tarjeta. Los enlaces oficiales requieren recompilar la landing al cambiar la configuración.

El Worker sirve las fuentes `/ios/stable.json` y `/ios/beta.json` desde las publicaciones de GitHub. Los usuarios de SideStore o AltStore Classic pueden añadir la URL completa de una de ellas. Elige un solo canal porque el IPA tiene el mismo identificador en ambos. Cambiar de canal puede requerir esperar una versión más reciente. Renovar una firma no descarga una nueva versión.

El IPA requiere firma personal. También puedes instalarlo con Sideloadly desde un ordenador. Conserva la cuenta y el identificador al actualizar. Para probar desde el código en una Mac, abre `app/iosApp/iosApp.xcodeproj`, elige tu equipo de desarrollo en Xcode y un identificador disponible para tu equipo. Usa el mismo equipo e identificador en las pruebas posteriores. El proyecto requiere JDK 25 y un iPhone con iOS 18.2 o posterior.


## App Links del Consultor

`public/.well-known/assetlinks.json` declara `org.basadrito.app` y `org.basadrito.app.beta`. Ambos paquetes usan la misma firma del flujo de publicación. El archivo incluye el certificado de release verificado en el APK de la beta 7 y el certificado de depuración.

Para comprobar la huella pública de una nueva firma, usa Android SDK Build Tools sobre el APK publicado.

```sh
apksigner verify --print-certs Basadrito-Android.apk
```

Compara el SHA-256 del certificado del firmante con las entradas de `sha256_cert_fingerprints` de cada paquete. El SHA-256 del archivo APK cambia con cada compilación.


## Vistas previas de la portada

Las capturas de la portada (`public/previews/`) son renders reales de la UI de Compose con datos de prueba, no maquetas HTML. Se regeneran con `gradlew :app:shared:jvmTest` en `app/shared/build/reports/layout/` (`calendar-1024.png` y `calendar-360.png`) y se convierten a WebP antes de reemplazarlas.


## Páginas de guía y legales

`public/guia.html`, `public/terminos.html` y `public/privacidad.html` son páginas estáticas con estilos compartidos en `public/paginas.css`. La landing las enlaza desde la navegación, el pie y el botón de ayuda de la app (`https://basadrito.glook.pro/guia`).
