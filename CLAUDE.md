# CLauncher (Clear Launcher)

Lanzador (pantalla de inicio) para Android, minimalista: oculta los iconos de las apps y deja el móvil limpio. Desde él se elige qué app abrir.

Estado (16/12/2026): fase 0 en marcha (proyecto Android mínimo creado en esta carpeta).

## Decidido por Diego

- Se llama **CLauncher**, de «Clear Launcher».
- Móvil de prueba: **Redmi Note 13 5G**, HyperOS 2, Android 15.
- Fase 1 (16/12/2026): buscador fijo arriba; debajo reloj, fecha, favoritas y la lista de todas las apps, que se recorre deslizando hacia abajo. Orden alfabético o por más usadas. Los grupos de apps vienen después.
- «Más usadas» = tiempo en primer plano de los últimos 7 días, con el permiso «Acceso al uso» (`PACKAGE_USAGE_STATS`), que se pide al elegir ese orden (16/12/2026). Sustituye al contador de veces abierta, que a Diego no le funcionaba bien.
- CLauncher tiene también icono en la lista de apps, para abrirlo sin ponerlo como inicio. Icono: el D «Punto» (C abierta blanca con punto en el centro, fondo #141414), elegido por Diego el 16/12/2026 entre las propuestas de https://claude.ai/artifact/Wtu8HC8AbjuWYLDhngxPJW. Icono adaptable en `res/drawable/ic_launcher_*.xml`, con versión monocroma.
- Kotlin nativo y Android 10 (API 29) como mínimo, igual que ControlApps (16/12/2026).
- Datos solo en el móvil, sin cuentas, sin internet y sin publicidad (16/12/2026).
- Español e inglés, según el idioma del móvil (16/12/2026).
- La idea es la misma que Olauncher, pero con un estilo todavía más minimalista.
- Será configurable: fondo propio, tipo y tamaño de letra, colores, etc.
- **Primero lo básico**; la personalización viene después.
- App independiente, pensada para unirse en el futuro con ControlApps (`IA/ControlApps`), por ejemplo mostrando el tiempo de uso y el límite al abrir cada app. No implementar nada de eso sin que Diego lo pida.

## Propuesto, sin confirmar

No darlo por decidido: preguntárselo a Diego.

- Fases:
  0. Prueba en el Xiaomi de Diego: un lanzador mínimo que se pueda poner como predeterminado. Comprobar que se mantiene tras reiniciar y que funcionan la navegación por gestos y el botón de inicio. Algunas versiones de MIUI y HyperOS limitan los lanzadores de otras marcas.
  1. Básico: inicio con unas pocas apps favoritas en texto, buscador de todas las apps, ocultar apps, reloj y fecha, tema claro y oscuro, y ajustes.
  2. Pulido: gestos (deslizar para buscar o abrir apps), renombrar apps, errores.
  3. Personalización: fondo propio, tipo y tamaño de letra, colores.
  4. Uso real durante un tiempo.
  5. Google Play.
- Estimación (16/12/2026): usable en el móvil de Diego en unos días; publicada en 3 o 4 semanas, sobre todo por la prueba cerrada de Google Play.

## Por decidir

- Qué apps y elementos se ven en la pantalla de inicio, y con qué gestos.
- Identificador de la app (`applicationId`): de momento `com.clauncher`; no se puede cambiar una vez publicada en Google Play.
- Antes de publicar, comprobar que el nombre «CLauncher» no lo use ya otra app en Google Play.

## Notas técnicas (comprobar en la documentación oficial)

- Un lanzador es una actividad con `ACTION_MAIN` y la categoría `HOME`. El usuario lo elige en Ajustes como pantalla de inicio.
- Lista de apps: `LauncherApps` o `PackageManager` con `CATEGORY_LAUNCHER`. Revisar en la política de Google Play si un lanzador necesita `QUERY_ALL_PACKAGES` o si basta con declarar `<queries>`.
- Actualizar la lista cuando se instala o se desinstala una app.
- Olauncher es de código abierto, creemos que con licencia GPL-3.0: sirve para ver cómo resuelve algo, pero no copiar su código sin que Diego decida aceptar esa licencia, porque obligaría a publicar CLauncher con la misma.
- Las cuentas personales de Google Play creadas después del 13/11/2023 necesitan una prueba cerrada con 12 personas durante 14 días seguidos.
- No pedir permisos que no hagan falta: cuanto menos pida, más fácil la revisión de Google Play y más confianza.

## Estado del código (16/12/2026)

- APK de prueba: `CLauncher-fase1.apk` (fase 0 y primera parte de la fase 1 juntas).
- Diego ya la usa como pantalla de inicio en su Redmi (funciona en HyperOS 2).
- `AppStore.kt`: lista de apps, favoritas, nombres propios, apps ocultas, tiempo de uso, orden y búsqueda (sin tildes; busca por el nombre propio y el original). Separado de la interfaz para reutilizarlo con ControlApps.
- Rediseño iPhone (19/12/2026, pedido por Diego con capturas de un iPhone; sustituye a la lista, la hora grande, las favoritas y la vista en cuadrícula, cuyo código ya no se usa): `MainActivity.kt` con páginas de 4 columnas de iconos originales en color (`HomeIcons.original` en `HomePager.kt`: capas del icono adaptable en cuadrado redondeado, radio 0,225), `HomePager` (páginas horizontales propias), cápsula «Buscar» sobre el dock (puntos de página al deslizar; «Listo» en modo edición), dock de cristal de 4 y buscador a pantalla completa con el inicio difuminado (`RenderEffect`, API 31+), que se abre también deslizando hacia abajo (`HomePager.onSwipeDown`, pedido el 19/12/2026): campo abajo, sugerencias (tiempo de uso si hay acceso; si no, preferencia `recent_apps`) y búsquedas recientes (`recent_searches`, 4). Orden de las páginas en la preferencia `home_pages` (una línea por página, claves separadas por `|`; `AppStore.homePages` añade al final las apps nuevas y reparte lo que no cabe). Modo edición: iconos que tiemblan, arrastrar (`startDragAndDrop`) a otra posición, página (borde 550 ms) o dock; «−» quita del inicio (= ocultar) o desinstala. `homeMinimal` (de partida, no) usa iconos minimalistas en el inicio. Dock (19/12/2026, Diego lo quería como el cristal del iPhone, más ajustado y redondeado): el dock sigue en el inicio, y detrás lleva una ventana `TYPE_APPLICATION_MEDIA` (`dockGlass`, debajo de la ventana del inicio, sin toques) con `setBackgroundBlurRadius`, que difumina el fondo de pantalla. Se probó el dock en una ventana encima, pero no recibía el arrastre de iconos. `HomeIcons.drawLegacy`: los iconos no adaptables (HyperOS) se recortan y, si son baldosa, llenan la forma. `homePages` no guarda: el orden solo se guarda al mover apps (antes se perdía al medir filas). Carpetas (19/12/2026): preferencia `folders` (una por línea, «id<TAB>nombre<TAB>app|app»), en las páginas como `folder:<id>` (`Folder`, `isFolderKey` en `AppStore.kt`); una carpeta sin apps visibles desaparece. Crear: soltar en el centro de otro icono (`mergeTarget`, 34 % del icono); abierta: capa en `root` con `setBlur`, caja de 3×3 con `HomePager` si hay más de 9; arrastrar fuera de la caja la cierra y se suelta en el inicio. Las carpetas no van al dock. Páginas del pager (19/12/2026): 0 = widgets, 1…`homeCount` = inicio, la última = biblioteca de apps (`pager.current - 1` es el índice de `pageKeys`). Widgets: `Widgets.kt` (`WidgetHost`, id 1024; `WidgetHostView` detecta la pulsación larga), preferencia `widgets` (ids en orden), permiso con `ACTION_APPWIDGET_BIND` y configuración con `startAppWidgetConfigureActivityForResult`. Biblioteca: grupos por `ApplicationInfo.category` (`libraryGroups`), se abren con `openGroup` (como una carpeta, sin editar). Animación: `ActivityOptions.makeScaleUpAnimation` al abrir y escala del inicio en `onRestart`. Cristal: `LiquidGlassDrawable` en `Ui.kt` (Diego lo quería más transparente, como Liquid Glass). Widgets en el inicio (19/12/2026, pedido por Diego): clave `widget:<id>:<C>x<R>` en `home_pages` (`widgetKey`, `spanOf`); `AppStore.layoutGrid` coloca cada clave en el primer hueco donde cabe y lo que no cabe pasa a la página siguiente; `buildPage` posiciona en absoluto y `keyAt` da la clave de una celda. Tamaño con `targetCellWidth/Height` (API 31+) o `minWidth/minHeight`. Los widgets no se juntan en carpetas ni van al dock. Galería (`pickWidget(target)`; el widget elegido va siempre a una página del inicio, también desde la página de widgets, pedido por Diego) con buscador y sinónimos (`widgetSearchTerms`); vistas previas en segundo plano y reducidas (`widgetPreviews`, `shrink`); selección con pulsación larga y barra abajo (`IosSettings.Page.bottom`) para ocultar widgets (preferencia `hidden_widgets`, componentes) y «Restaurar todos».
- Dock (pedido por Diego el 16/12/2026): barra de cristal fija abajo con 4 huecos que elige Diego (mantener pulsado: cambiar, quitar, información; hueco vacío con «+»). Se guarda en la preferencia `dock` (4 claves separadas por saltos de línea). Sin elegir, `AppStore.defaultDock()`: teléfono, Chrome, WhatsApp y cámara (marcador y cámara por defecto con `<queries>` de `DIAL` y `STILL_IMAGE_CAMERA`, o paquetes conocidos). Iconos minimalistas por defecto (`minimal_icons`): capa monocroma del icono adaptable (Android 13+) en blanco sobre círculo de cristal, o la inicial si la app no la tiene; en el menú de CLauncher se cambia a los originales. Se esconde al buscar o con el teclado abierto.
- Botón del menú arriba a la derecha (16/12/2026): `ic_clauncher_mark.xml`, la C con punto en trazo blanco sobre círculo de cristal. Abre: apps ocultas, Configuración y elegir pantalla de inicio. Configuración > Iconos: estilo del dock (minimalistas u originales), iconos en la lista (Diego los quiere en todas partes, activados de partida) y paquete de iconos.
- Iconos minimalistas (`MinimalIcons.kt`, se hacen en segundo plano en `loadApps()`): paquete de iconos elegido > icono temático (capa monocroma; se respeta siempre, aunque sea un nombre alargado como ASOS o un dibujo grande como los de Supercell, que Diego echó en falta cuando se descartaban) > icono de línea propio (`BuiltInIcons.kt`, `res/drawable/mi_*.xml`, 21 iconos para apps de sistema de Xiaomi, Samsung y Android; Diego no quería el dibujo sacado de la cámara de Xiaomi) > capa delantera del icono adaptable si no es una mancha maciza > dibujo separado del color del borde del icono > inicial (`LetterDrawable`). Todo en blanco, recortado y centrado. `IconPack` lee el `appfilter.xml` de los paquetes ADW/Nova (`<queries>` de `org.adw.launcher.THEMES` y `com.novalauncher.THEME`); el lector de paquetes aún no se ha probado con un paquete real.
- Menús y configuración al estilo iOS (16/12/2026, pedido por Diego), en `IosUi.kt`: `showIosMenu` (menú junto a lo pulsado, difuminado detrás, se abre hacia arriba si abajo no cabe) para el botón de CLauncher, las apps y el dock; `IosSettings` (pantalla completa con páginas, grupos, `IosSwitch`, «‹» y «Listo») para Configuración, Iconos, Paquete de iconos, Apps ocultas (un interruptor por app), elegir app del dock y Cambiar icono.
- Cambiar icono (16/12/2026): por app, en el archivo de preferencias `custom_icons` (clave de la app → nombre `mi_*` o `letter`); va por delante de todo en `MinimalIcons.make`. Rejilla con `BuiltInIcons.all` (37 iconos de línea, 16 genéricos: mando, corona, rayo, trofeo…). Los juegos (`CATEGORY_GAME`) sin icono aprovechable llevan el mando: Brawl Stars y Clash Royale no tienen icono temático y su icono es un dibujo a todo color; no se dibujan sus personajes ni logos porque son marcas de Supercell.
- Paquetes incluidos (16/12/2026, pedido por Diego: «que vengan instalados pero sin usarse»): Arcticons (iconos CC BY-SA 4.0; su código es GPL-3.0 y no se usa) y Lawnicons (Apache 2.0), en `assets/packs/<id>/`: `map.txt` (componente → icono) y un `.txt` por icono con los trazos (formato propio, convertido de sus SVG con un script de Python: formas a paths, coordenadas absolutas con un decimal). Los dibuja `BundledPacks.kt` (lector de paths SVG propio, con arcos). Añaden unos 9,5 MB al APK (14 MB en total). Se eligen como paquete (`icon_pack` = `bundled:arcticons`) o por app en Cambiar icono (`arcticons:nombre`), con buscador. Créditos en `licenses/` y en la pantalla del paquete de iconos. Conversor: `tools/convert_icon_pack.py <carpeta de SVG> <appfilter.xml> <salida>` (SVG de `icons/white` de Arcticons y `svgs` de Lawnicons; appfilter en `app/src/main/assets/` y `app/assets/` de cada repositorio).
- (Sustituido por el rediseño iPhone) Vista en cuadrícula (16/12/2026, pedida por Diego con una captura de un iPhone): `gridView` (de partida, lista) y `gridMinimal` (de partida, iconos minimalistas) en Configuración > Vista de apps. 4 por fila, cuadrado de cristal claro de 62 dp con el icono blanco y el nombre debajo; en cuadrícula no hay cabeceras por letra.
- Desinstalar (17/12/2026, pedido por Diego): última opción del menú de la app, en rojo (`MenuItem.destructive`); solo si la app no es de sistema (`FLAG_SYSTEM`). Lanza `ACTION_DELETE` (permiso normal `REQUEST_DELETE_PACKAGES`) y Android pide la confirmación.
- Apps ocultas: no salen en la lista, ni en favoritas, ni al buscar.
- Estética (16/12/2026, pedida por Diego): aire premium inspirado en iOS, sin recursos de Apple (SF Pro solo se puede usar en sus dispositivos; se usa la letra del sistema). Colores, radios y piezas comunes en `Ui.kt`: tarjetas de cristal oscuro, filas de 52 dp, cabeceras de sección, control segmentado.
- Letra Inter (OFL, fuente variable en `res/font/inter_variable.ttf`, familia `res/font/inter.xml` con pesos 300–600; licencia en `licenses/Inter-OFL.txt`). Estrella (`ic_star.xml`) a la derecha de las favoritas, en todas las tarjetas (también en la de favoritas, a petición de Diego).
- Pantalla de bloqueo: es del sistema (HyperOS) y un lanzador no puede cambiarla ni sustituirla (un PIN propio sin el del sistema sería inseguro). Se probó (16/12/2026) una capa propia de CLauncher encima del bloqueo (actividad con `setShowWhenLocked` y servicio en primer plano), pero en el Redmi seguía asomando el bloqueo de HyperOS y Diego decidió quitarla del todo. No volver a proponerla salvo que él lo pida; lo que queda es configurar el bloqueo de HyperOS.
- Bocetos (16/12/2026) en https://claude.ai/artifact/YWKD5bLzYgTFhqruuywzMW: inicio A (hora apilada de fondo), B (hora alta de fondo), C (sin tarjetas, hora apilada a la derecha); bloqueo A (clásico), B (hora alta), C (apilada fina), con linterna abajo a la izquierda y cámara abajo a la derecha. Diego eligió (16/12/2026) el inicio B (con las favoritas pegadas a la fecha y la hora gruesa, seminegrita) y el bloqueo A.
- (Sustituido por el rediseño iPhone) Inicio aplicado: `bigClock` en `MainActivity.kt`, Inter 600 estirada (`scaleY` 2,3), tamaño en dp según el ancho de pantalla, 35 % de opacidad, fija detrás del `ScrollView`; se oculta al buscar. La fecha (`bigDate`) también va fija de fondo, al 75 %, encima de la hora; un hueco en la lista deja las favoritas justo debajo.
- Probado en el emulador (Android 16): todo lo anterior funciona.
- En el Redmi (HyperOS 2), el acceso al uso sale como «ajuste restringido» al instalar desde APK: se desbloquea en Ajustes > Aplicaciones > CLauncher > ⋮ > «Permitir ajustes restringidos». Diego lo hizo y funciona. Desde Google Play no pasará.
- Pendiente en el Redmi Note 13 5G: reinicio, instalar y desinstalar apps, teclado con el buscador, y unos días de uso.
- `Nuevo Documento de texto.txt` (en la raíz, sin subir a GitHub): mejoras que Diego quiere para CLauncher; se harán más adelante, cuando él lo diga (17/12/2026).
- Ideas propuestas a Diego, sin decidir: reordenar favoritas, tiempo de uso de hoy junto a cada app, tocar reloj y fecha para abrir alarma y calendario, gestos, grupos de apps, pantalla de ajustes con tema y tamaño de letra.
- Compilar: `JAVA_HOME` = `C:\Program Files\Android\Android Studio\jbr` y `./gradlew assembleDebug`. Gradle 9.1 y AGP 9.0, con Kotlin integrado en AGP (sin el plugin `kotlin-android`) y sin librerías extra.

## Forma de trabajar

- Idioma y preferencias generales: `~/.claude/CLAUDE.md`.
- Repositorio: https://github.com/diegoorta4/CLauncher (rama `main`). Commits y subidas solo cuando Diego lo pida; mensajes de commit en inglés.
- Versiones: SemVer en `versionName` (`app/build.gradle.kts`), subir `versionCode` en cada versión que se instale, anotar los cambios en `CHANGELOG.md` (en «Sin publicar» hasta cerrar versión) y etiquetar `vX.Y.Z`. Primera versión: v0.1.0 (16/12/2026).
- Los APK no van al repositorio (`.gitignore`). `gh` no está instalado: las releases de GitHub con APK se harían a mano o tras instalarlo, si Diego quiere.

## Entorno

- Windows 11. Android Studio instalado; SDK en `%LOCALAPPDATA%\Android\Sdk` (plataformas 34 y 36, con emulador).
- Python 3.14 en `%LOCALAPPDATA%\Python\bin\python`. En Git Bash, `python` a secas abre el alias de Microsoft Store y falla.
- Lista general de apps e ideas: `C:\Users\diego\OneDrive\Documents\IA\ideas-apps.md`.
