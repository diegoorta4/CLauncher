# CLauncher

**Clear Launcher**: un lanzador (pantalla de inicio) minimalista para Android. Sin iconos ni ruido: tus apps en texto, un buscador y nada más.

*English below.*

## Qué hace

- Buscador fijo arriba: escribe unas letras y abre la app con «Ir». No distingue tildes.
- Reloj, fecha y tus apps favoritas.
- Lista de todas las apps, ordenada de la A a la Z o por las más usadas (tiempo de uso de los últimos 7 días).
- Mantén pulsada una app para añadirla a favoritas, renombrarla, ocultarla o ver su información.
- Menú en el icono de arriba a la derecha: apps ocultas y elegir pantalla de inicio.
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

---

## English

**Clear Launcher**: a minimalist home screen for Android. No icons, no clutter: your apps as text, a search bar and nothing else.

- Search bar at the top; "Go" opens the first match. Accent-insensitive.
- Clock, date and your favourite apps.
- All apps, sorted A–Z or by most used (screen time over the last 7 days).
- Long-press an app to favourite, rename, hide it or open its info.
- Menu on the top-right icon: hidden apps and choose home app.
- Spanish and English.

No accounts, no internet, no ads; everything stays on the phone. The only special permission is Usage access, and only if you sort by most used. Requires Android 10+. Build with `./gradlew assembleDebug`.
