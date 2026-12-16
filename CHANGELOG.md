# Historial de versiones

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/). Versiones según [SemVer](https://semver.org/lang/es/).

## [Sin publicar]

### Cambiado

- Nuevo aspecto inspirado en iOS: fondo ligeramente oscurecido, fecha pequeña sobre una hora grande y fina centradas, buscador en cápsula con lupa, control segmentado «A–Z · Más usadas» y apps en tarjetas de cristal oscuro con esquinas redondeadas y líneas finas.
- En orden A–Z, las apps se agrupan por inicial, como los contactos.
- Las filas se iluminan al pulsarlas, la pulsación larga vibra y la lista se difumina al pasar bajo el buscador.
- Diseño de inicio «B»: la fecha sola arriba y, justo debajo, las favoritas; la hora va de fondo, grande, gruesa y estirada en vertical, fija detrás de la lista. Tarjetas de cristal oscuro (30 %) que se distinguen bien y dejan ver la hora.
- Letra Inter (SIL Open Font License 1.1) en toda la app.
- El botón de CLauncher de arriba a la derecha pasa a ser la «C» con punto en trazo blanco, sobre cristal como el buscador.
- La fecha también va fija de fondo, como la hora: se sigue viendo al recorrer la lista.

### Añadido

- Estrella a la derecha de las apps favoritas, también en la tarjeta de favoritas.
- Dock fijo abajo con 4 huecos de apps. De partida: teléfono, Chrome, WhatsApp y cámara. Tocar abre la app; mantener pulsado permite cambiarla, quitarla o ver su información; un hueco vacío muestra «+» para elegir app. Se esconde al buscar o con el teclado abierto.
- Iconos del dock minimalistas: blancos, de una tinta, sobre círculos de cristal (el icono temático de cada app; si no lo tiene, su inicial). Se puede volver a los originales desde el menú de CLauncher.
- Iconos minimalistas también en la lista, a la derecha de cada app (después de la estrella).
- Las apps sin icono temático tienen igualmente su icono minimalista: CLauncher separa el dibujo del fondo del icono original y lo pasa a blanco. Si no se puede (o es un logo muy alargado), sale la inicial en un círculo fino.
- Paquetes de iconos de Google Play (formato ADW/Nova): si se elige uno, sus iconos se usan en blanco.
- Configuración en el menú de CLauncher, con el apartado «Iconos»: estilo del dock, iconos en la lista y paquete de iconos.

## [0.1.0] - 2026-12-16

Primera versión usable, probada en un Redmi Note 13 5G (HyperOS 2, Android 15).

### Añadido

- Pantalla de inicio que se puede poner como predeterminada, con icono propio («C» abierta con un punto).
- Buscador fijo arriba, sin distinguir tildes; «Ir» abre la primera app.
- Reloj, fecha y apps favoritas.
- Lista de todas las apps, de la A a la Z o por más usadas (tiempo de uso de los últimos 7 días, con el permiso «Acceso al uso»).
- Menú al mantener pulsada una app: favoritas, renombrar, ocultar e información.
- Menú en el icono de CLauncher: apps ocultas y elegir pantalla de inicio.
- La lista se actualiza al instalar o desinstalar apps.
- Español e inglés.

[Sin publicar]: https://github.com/diegoorta4/CLauncher/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/diegoorta4/CLauncher/releases/tag/v0.1.0
