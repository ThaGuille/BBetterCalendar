# Guía de estilo del rediseño

Los colores están en [`colores.md`](colores.md). Medidas en dp y letras en sp. Cuando la entrega 1 esté probada, esto pasa a
[`style_guide.md`](../../docs/style_guide.md) y este fichero se queda como historia.

## Las reglas que más importan

1. **Un solo botón lleno por pantalla.** Lo demás es borde, enlace o fila.
2. **El ámbar es fondo.** Para letra, icono fino o borde se usa `bb_primary_bright`, que de día es marrón.
3. **El rojo dice tres cosas:** cerrado, atrasado o borrar. No se usa para llamar la atención.
4. **Separar con aire y rayas,** no con cajas. Tarjeta solo para lo que se maneja como una pieza (la siguiente tarea, la franja del
   móvil, las cerradas, un permiso que falta).
5. **Ningún dato vive solo en el dibujo.** El dibujo acompaña y se marca como decorativo para TalkBack.
6. **Las cifras, siempre con la letra de texto.** La de títulos tiene números de anchos muy distintos: en el reloj bailarían.

## Letras

Títulos: Marcellus 400. Texto: Commissioner 400, 500, 600 y 700 (ficheros fijos: `minSdk 24` no admite la variable). Las dos son de
licencia abierta. Commissioner trae cifras de ancho fijo: `fontFeatureSettings="tnum"` en el reloj, contadores y columnas.

| Estilo de hoy | Pasa a | Tamaño |
|---|---|---|
| `Headline`, `TopBar`, `TwoLine`, `TopBar.Sanctuary`, `CycleTitle` | Marcellus | 28 título de pantalla, 26 el saludo |
| `Title` | Marcellus | 20 a 22 en secciones, 32 en la portada |
| `Display`, `Stat`, `Stat.Tile`, `EditorTileValue`, `Blocking.CoverTime` | Commissioner 600 | igual que hoy; 46 la cifra de Progreso |
| Fila | Commissioner 600 | 16 |
| Secundario | Commissioner 400 | 14 a 15,5 |
| Botón | Commissioner 700 lleno, 600 con borde | 18 y 16,5 |
| Pestañas de abajo | 500, activa 700 | 13, el mínimo de la app |

En los estilos de Marcellus poner `android:fontFamily`, `fontFamily` y `textStyle="normal"`: solo tiene un grosor y una negrita falsa se ve mal.
El grosor se elige con la familia (`bb_font_semibold`), nunca con `textFontWeight`. `CycleMoonView:73` se salta la fuente de la app.

## Piezas

| Pieza | Cómo es | Hoy |
|---|---|---|
| Botón lleno | alto 56 (52 dentro de una tarjeta o una hoja), esquina 14, `bb_primary` | `Widget.BBetter.Button`, píldora de 52 |
| Botón con borde | alto 52, borde 1,5 `bb_on_surface_muted`, letra `bb_on_surface` | estilo con borde |
| Botón pequeño en fila | alto 44, borde 1,5, letra 15/600 | «Permitir», «Limitar» |
| Enlace | letra `bb_primary_bright` 15,5/600, con flecha si lleva a otra pantalla | varios |
| Ficha | alto 36, esquina 12, borde 1,3; encendida con `bb_primary_container` | `Chip` |
| Tarjeta | `bb_surface_card`, borde 1 `bb_divider`, esquina 14, **sin sombra ni brillo** | `ShapeAppearance.BBetter.Card`, 20 |
| Tarjeta roja | `bb_danger_container`, borde `bb_danger_outline` | nueva |
| Franja del móvil | `bb_phone_container`, borde `bb_phone_outline` | nueva |
| Fila | 56 de una línea, 60 a 68 de dos; raya `bb_divider` entre filas | varias |
| Interruptor | 50×30; encendido `bb_accent_reward`, apagado `bb_switch_off` | `Switch` de Material |
| Casilla | 22, esquina 7; marcada `bb_primary_bright` | `TaskCheckView` |
| Selector de tres | campo `bb_surface_subtle` de 44, elegida con fondo de tarjeta | `SegmentedControlView` |
| Selector de palabras | palabra activa con raya de 2,5 debajo | `SegmentedControlView`, otra variante |
| Más y menos | dos botones de 44 con el valor en medio | `StepperView` |
| Botón flotante | alto 52, esquina 16, icono y palabra | FAB extendido |
| Hoja | esquina 22 arriba, asa de 40×5; de noche `bb_surface_card`, de día `bb_surface` | `Widget.BBetter.BottomSheet` |
| Pantalla de rellenar | cerrar a la izquierda, título centrado de 20, filas con icono y **un botón «Guardar» fijo abajo** | `TaskEditorFragment` guarda arriba |

Los bocetos dibujan 44 para lo que se toca; en la app el área mínima es 48, como hasta ahora.

## Medidas

Margen de pantalla 24. Tarjetas a 16 del borde, con 18 dentro. Entre secciones, de 24 a 28. Barra de pestañas 76.

## Esquinas que no salen del dimen común

`radius_card` arrastra tarjetas, unos 18 fondos y las transiciones. Con su propio número, a revisar a mano: `bg_save_pill`,
`bg_sanct_invite`, `bg_project_quick_add`, `bg_infinite_pill`, `bg_cycle_strip`, `bg_segmented_*`, `bg_app_row`, `bg_blocking_field`,
`bg_task_editor_tile`, `rounded_square`, `bg_quick_add_box`, `bg_sanct_card` (32) y `bg_quick_add_icon_open` (12).

## Textos

Los de la app, en `strings_<area>.xml` y su gemelo en `values-es`. Frases cortas, sin signos de alegría. Se dice **cerrada** y no
«bloqueada» o «en pausa» para una app que ha llegado a su límite; la pestaña se sigue llamando Bloqueo.
