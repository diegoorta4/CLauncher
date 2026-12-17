# CLauncher

**Clear Launcher**: un lanzador (pantalla de inicio) minimalista para Android. Sin iconos ni ruido (Si quieres): tus apps en texto, un buscador y nada más. Personaliza a tu gusto

*English below.*

## Capturas

<p align="center">
  <img src="docs/screenshots/inicio.png" width="220" alt="Pantalla de inicio / Home screen">
  <img src="docs/screenshots/iconos-en-la-lista.png" width="220" alt="Iconos en la lista / Icons in the list">
  <img src="docs/screenshots/menu-clauncher.png" width="220" alt="Menú de CLauncher / CLauncher menu">
</p>
<p align="center">
  <img src="docs/screenshots/configuracion-iconos.png" width="220" alt="Configuración de iconos / Icon settings">
  <img src="docs/screenshots/menu-app.png" width="220" alt="Menú de una app / App menu">
  <img src="docs/screenshots/cambiar-icono.png" width="220" alt="Cambiar icono / Change icon">
</p>

Inicio con la hora y la fecha de fondo, iconos minimalistas y el dock abajo · más apps de la lista · menú de CLauncher · Configuración > Iconos · menú al mantener pulsada una app · cambiar el icono de una app. Capturas del emulador; la app está en desarrollo.

## Qué hace

- Buscador fijo arriba: escribe unas letras y abre la app con «Ir». No distingue tildes.
- La hora, grande y estirada, y la fecha, fijas de fondo detrás de la lista.
- Tus apps favoritas, marcadas con una estrella.
- Lista de todas las apps, ordenada de la A a la Z o por las más usadas (tiempo de uso de los últimos 7 días).
- Mantén pulsada una app para añadirla a favoritas, renombrarla, cambiar su icono, ocultarla, ver su información o desinstalarla.
- Dock fijo abajo con 4 apps que eliges tú (de partida: teléfono, Chrome, WhatsApp y cámara), con iconos minimalistas blancos o los originales.
- Iconos minimalistas blancos junto a cada app. Si la app no trae versión de una tinta, CLauncher la saca de su icono; también puede usar un paquete de iconos de Google Play, o puedes elegir tú uno de sus 37 iconos de línea.
- Apps en lista o en cuadrícula de 4 por fila, como un móvil normal.
- Incluye dos paquetes de iconos, Arcticons y Lawnicons, para usarlos enteros o app por app.
- Menús y configuración al estilo del iPhone. En el icono de arriba a la derecha: Configuración (iconos del dock, iconos en la lista y paquete de iconos), apps ocultas y elegir pantalla de inicio.
- En español e inglés, según el idioma del móvil.

## Privacidad

Sin cuentas, sin internet y sin publicidad. Todo se guarda solo en el móvil. El único permiso especial es el «Acceso al uso», y solo si eliges ordenar por las más usadas.

## Requisitos

Android 10 o superior.

## Compilar

Con Android Studio, o desde la terminal:

```
./gradlew assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/`.

## Instalar desde el APK

1. Instala el APK en el móvil.
2. Ajustes > Aplicaciones > Aplicaciones predeterminadas > Pantalla de inicio > CLauncher.
3. En Android 13 o superior, si al dar el «Acceso al uso» sale «ajuste restringido»: Ajustes > Aplicaciones > CLauncher > ⋮ > «Permitir ajustes restringidos», y vuelve a darlo.

Historial de versiones: [CHANGELOG.md](CHANGELOG.md).

Letra: [Inter](https://github.com/rsms/inter), con licencia SIL Open Font License 1.1 ([licenses/Inter-OFL.txt](licenses/Inter-OFL.txt)).

Iconos incluidos: [Arcticons](https://github.com/Arcticons-Team/Arcticons), de Arcticons Team, con licencia CC BY-SA 4.0 ([licenses/Arcticons-CC-BY-SA-4.0.txt](licenses/Arcticons-CC-BY-SA-4.0.txt)), y [Lawnicons](https://github.com/LawnchairLauncher/lawnicons), de Lawnchair, con licencia Apache 2.0 ([licenses/Lawnicons-NOTICE.txt](licenses/Lawnicons-NOTICE.txt)). Pasados a un formato propio para dibujarlos; los logotipos son de sus dueños.

---

## English

**Clear Launcher**: a minimalist home screen for Android. No clutter: your apps as text, a search bar and nothing else. Screenshots at the top.

- Search bar at the top; "Go" opens the first match. Accent-insensitive.
- Big stretched clock and the date, fixed in the background behind the list.
- Favourite apps, marked with a star.
- All apps, sorted A–Z or by most used (screen time over the last 7 days).
- Long-press an app to favourite, rename, change its icon, hide, open its info or uninstall it.
- Fixed dock at the bottom with 4 apps you choose (Phone, Chrome, WhatsApp and Camera to start), with minimalist white icons or the originals.
- Minimalist white icons next to each app. If an app has no single-colour version, CLauncher derives one from its icon; it can also use an icon pack from Google Play, or you can pick one of its 37 line icons.
- Apps as a list or as a 4-per-row grid, like a regular phone.
- Bundled icon packs, Arcticons (CC BY-SA 4.0) and Lawnicons (Apache 2.0), to use whole or per app.
- iPhone-style menus and settings. On the top-right icon: Settings (dock icons, icons in the list, icon pack), hidden apps and choose home app.
- Spanish and English.

No accounts, no internet, no ads; everything stays on the phone. The only special permission is Usage access, and only if you sort by most used. Requires Android 10+. Build with `./gradlew assembleDebug`.
