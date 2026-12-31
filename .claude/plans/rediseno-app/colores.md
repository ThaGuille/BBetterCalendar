# Colores del rediseño, día y noche

Tabla generada junto a [`colors-noche.xml`](colors-noche.xml), [`colors-dia.xml`](colors-dia.xml) y
[`palette.xml`](palette.xml). Los nombres `bb_*` son los de hoy; los nuevos están marcados. Con dos cifras más delante
(`#73…`) el color lleva transparencia.

### Superficies

| Token | Día | Noche | Para qué |
|---|---|---|---|
| `bb_surface` | `#F6F1E6` | `#0D142B` | Fondo de todas las pantallas |
| `bb_surface_card` | `#FFFCF5` | `#172144` | Tarjetas, barra de pestañas y hojas de noche |
| `bb_surface_subtle` | `#ECE5D6` | `#141D3D` | Campos y fondo del selector Día/Noche |
| `bb_surface_low` | `#ECE5D6` | `#141D3D` | Igual que el campo |
| `bb_surface_raised` | `#ECE5D6` | `#2C3866` | Lo elegido dentro de una tarjeta |
| `bb_surface_highest` | `#E6DECD` | `#3B4778` | Pista de barras y botones apagados |
| `bb_scrim` | `#731D2A3E` | `#9E0A0F22` | Velo detrás de una hoja |
| `bb_ripple_dark` | `#33201505` | `#33201505` | Onda al tocar un botón ámbar |

### Marca y acción

| Token | Día | Noche | Para qué |
|---|---|---|---|
| `bb_primary` | `#F2AC38` | `#FFC765` | Fondo de lo que se pulsa. Nunca letras ni iconos finos |
| `bb_on_primary` | `#201505` | `#201505` | Letra sobre el ámbar |
| `bb_primary_bright` | `#8A4A14` | `#FFD08A` | Enlaces, pestaña activa, casilla marcada |
| `bb_primary_dark` | `#F7E6C6` | `#3A3140` | Igual que el contenedor |
| `bb_primary_container` | `#F7E6C6` | `#3A3140` | Ficha encendida |
| `bb_on_primary_container` | `#8A4A14` | `#FFD08A` | Letra de la ficha encendida |
| `bb_accent_reward` | `#E79A22` | `#FFC765` | Interruptor encendido, barras y ventanas de la semana |
| `bb_on_reward` | `#201505` | `#201505` | Letra sobre ese ámbar |
| `bb_secondary` | `#2A6496` | `#6E9CEC` | Azul de apoyo |
| `bb_switch_off` (nuevo) | `#BDB6A6` | `#3B4778` | Interruptor apagado |

### Texto y líneas

| Token | Día | Noche | Para qué |
|---|---|---|---|
| `bb_on_surface` | `#1D2A3E` | `#F5F1E7` | Texto principal |
| `bb_on_surface_muted` | `#58616F` | `#B3BDD8` | Texto secundario, iconos y borde del botón sin relleno |
| `bb_disabled` | `#B9B2A3` | `#5A6793` | Apagado |
| `bb_divider` | `#E2DACA` | `#2A3661` | Rayas y borde de las tarjetas |
| `bb_outline` | `#B9B2A3` | `#5A6793` | Borde de campos |
| `bb_checkbox_border` | `#58616F` | `#B3BDD8` | Casilla sin marcar |

### Rojo

| Token | Día | Noche | Para qué |
|---|---|---|---|
| `bb_danger` | `#B4233C` | `#FF8468` | Atrasado, cerrado y borrar: letra e icono |
| `bb_danger_container` (nuevo) | `#F9E6E2` | `#3A1B22` | Fondo de «Cerradas ahora» |
| `bb_danger_outline` (nuevo) | `#EBC5C1` | `#6B3130` | Borde y rayas de esa tarjeta |
| `bb_danger_solid` (nuevo) | `#B4233C` | `#E5583C` | Chapa del candado |
| `bb_on_danger_solid` (nuevo) | `#FFFFFF` | `#FFFFFF` | Candado sobre la chapa |

### Todo el móvil

| Token | Día | Noche | Para qué |
|---|---|---|---|
| `bb_phone_container` (nuevo) | `#E3EAEE` | `#1E2C55` | Fondo de la franja azul |
| `bb_phone_outline` (nuevo) | `#C6D3DB` | `#34467A` | Borde, rayas y pista de la barra |
| `bb_on_phone_muted` (nuevo) | `#4A5768` | `#C3CAD8` | Texto secundario en la franja |
| `bb_on_phone_link` (nuevo) | `#7A4112` | `#FFD08A` | «Ajustar» y «Cambiar» en la franja |

### Gráficas

| Token | Día | Noche | Para qué |
|---|---|---|---|
| `bb_chart_line` (nuevo) | `#C4760E` | `#FFC765` | Línea de esta semana |
| `bb_data_compare` | `#8C8676` | `#7F8DBD` | Línea de la semana pasada |
| `bb_chart_fill_primary_start` | `#52C4760E` | `#52FFC765` | Relleno bajo la línea |
| `bb_chart_fill_primary_end` | `#00C4760E` | `#00FFC765` |  |
| `bb_chart_fill_compare_start` | `#598C8676` | `#597F8DBD` |  |
| `bb_chart_fill_compare_end` | `#008C8676` | `#007F8DBD` |  |
| `bb_chart_band` | `#1FC4760E` | `#1FFFC765` |  |
| `bb_chart_halo` | `#40C4760E` | `#40FFC765` |  |
| `bb_chart_grid` | `#E2DACA` | `#2A3661` | Rejilla |
| `bb_chart_average` | `#58616F` | `#B3BDD8` | Media |
| `bb_heat_0` | `#ECE5D6` | `#1B2549` | Mapa de horas, vacío |
| `bb_heat_1` | `#F8E3B8` | `#3E3A4C` |  |
| `bb_heat_2` | `#F3C877` | `#776241` |  |
| `bb_heat_3` | `#E09A2E` | `#BD954C` |  |
| `bb_heat_4` | `#A8650E` | `#FFC765` | Mapa de horas, lleno |
| `bb_cat_1` | `#2A6496` | `#6E9CEC` |  |
| `bb_cat_2` | `#B4532F` | `#DB8241` |  |
| `bb_cat_3` | `#8A8578` | `#8E9ABF` | Sin proyecto |
| `bb_cat_4` | `#6E4A86` | `#B181DB` |  |

### Calendario

| Token | Día | Noche | Para qué |
|---|---|---|---|
| `bb_cal_today_fill` | `#1D2A3E` | `#F5F1E7` | Círculo de hoy |
| `bb_cal_on_today` | `#F6F1E6` | `#0D142B` | Número de hoy |
| `bb_cal_selected_outline` | `#8A4A14` | `#FFD08A` | Aro del día elegido |
| `bb_cal_focus_1` | `#FBEBCB` | `#3E3A4C` | Capa de enfoque, poco |
| `bb_cal_focus_2` | `#F7D391` | `#776241` | Medio |
| `bb_cal_focus_3` | `#F2AC38` | `#FFC765` | Mucho |
| `bb_cal_on_focus_3` (nuevo) | `#201505` | `#201505` | Número sobre «mucho» |
| `bb_cal_outside` (nuevo) | `#8A8578` | `#7F8CB8` | Días de otro mes |
| `calendar_item_default` | `#58616F` | `#B3BDD8` | Punto de un día con algo |
| `calendar_item_deadline` | `#B4233C` | `#FF8468` | Banderín y texto de una entrega |

### Proyectos y personas

| Token | Día | Noche | Para qué |
|---|---|---|---|
| `bb_project_1` | `#2A6496` | `#6E9CEC` | Azul |
| `bb_project_2` | `#6E4A86` | `#B181DB` | Morado |
| `bb_project_3` | `#2F7D78` | `#5FB8AE` | Verde agua |
| `bb_project_4` | `#B4532F` | `#DB8241` | Teja |
| `bb_avatar_0` | `#3F6C94` | `#3F6C94` |  |
| `bb_avatar_1` | `#7A5A92` | `#7A5A92` |  |
| `bb_avatar_2` | `#2F7D78` | `#2F7D78` |  |
| `bb_avatar_3` | `#B4532F` | `#B4532F` |  |
| `bb_avatar_4` | `#8A6A2A` | `#8A6A2A` |  |
| `bb_avatar_5` | `#4C6E8F` | `#4C6E8F` |  |
| `bb_avatar_6` | `#A0455C` | `#A0455C` |  |
| `bb_avatar_7` | `#5B7A3A` | `#5B7A3A` |  |
| `bb_on_avatar` (nuevo) | `#FFFFFF` | `#FFFFFF` | Inicial del avatar |

### Encima del dibujo de Focus (igual de día y de noche salvo el fondo)

| Token | Día | Noche | Para qué |
|---|---|---|---|
| `bb_sanct_surface` | `#21404F` | `#0A1126` | Bajo los mandos |
| `bb_sanct_card` | `#22374E` | `#141B38` | Disco del tiempo |
| `bb_sanct_card_edge` (nuevo) | `#142539` | `#0A0F22` | Borde del disco |
| `bb_sanct_card_rim` | `#1FFFF9EC` | `#1FFFF9EC` |  |
| `bb_sanct_track` | `#42FFFFFF` | `#42FFFFFF` | Pista del tiempo |
| `bb_sanct_pill` | `#2BFFF9EC` | `#2BFFF9EC` | Botones pequeños |
| `bb_sanct_primary` | `#FFC765` | `#FFC765` | Línea del tiempo y botón grande |
| `bb_sanct_primary_bright` | `#FFDC94` | `#FFDC94` | Punta de la línea |
| `bb_sanct_on_primary` | `#201505` | `#201505` |  |
| `bb_sanct_sage` | `#BFD8F2` | `#BFD8F2` | Línea en el descanso |
| `bb_sanct_sage_bright` | `#FFD08A` | `#FFD08A` | Enlaces |
| `bb_sanct_on_surface` | `#FFF9EC` | `#FFF9EC` | Texto |
| `bb_sanct_on_surface_muted` | `#D5E2EA` | `#CBD6F2` | Texto secundario |
| `bb_sanct_on_surface_faint` | `#C6D3DB` | `#B3BDD8` |  |
| `bb_sanct_ghost_fill` | `#2BFFF9EC` | `#2BFFF9EC` |  |
| `bb_sanct_ghost_rim` | `#4CFFF9EC` | `#4CFFF9EC` |  |
| `bb_sanct_chip_rim` | `#33FFF9EC` | `#33FFF9EC` |  |
| `bb_sanct_chip_fill` | `#1FFFF9EC` | `#1FFFF9EC` |  |
| `bb_sanct_cycle` | `#BFD8F2` | `#BFD8F2` |  |
| `bb_sanct_cycle_fill` | `#1FBFD8F2` | `#1FBFD8F2` |  |
| `bb_sanct_cycle_rim` | `#4CBFD8F2` | `#4CBFD8F2` |  |
| `bb_sanct_divider` | `#2BFFF9EC` | `#2BFFF9EC` |  |
| `bb_sanct_chain` | `#FFF9EC` | `#FFF9EC` |  |
| `bb_sanct_avatar_1` | `#3F6C94` | `#3F6C94` |  |
| `bb_sanct_avatar_2` | `#B4532F` | `#B4532F` |  |
| `bb_sanct_avatar_3` | `#7A5A92` | `#7A5A92` |  |
| `bb_sanct_glow_sage` | `#1FBFD8F2` | `#1FBFD8F2` |  |
| `bb_sanct_glow_start` | `#9EDB8241` | `#9EDB8241` | Fuego, por dentro |
| `bb_sanct_glow_end` | `#00DB8241` | `#00DB8241` | Fuego, por fuera |

### Otros

| Token | Día | Noche | Para qué |
|---|---|---|---|
| `bb_illustration_amber` | `#E79A22` | `#FFC765` |  |
| `bb_card_lit_top` | `#00FFFFFF` | `#00FFFFFF` | Sin brillo: la tarjeta es plana |
| `bb_card_lit_edge` | `#E2DACA` | `#2A3661` | El borde de la tarjeta |
| `bb_glow_sage_start` | `#00F2AC38` | `#00FFC765` | Se retira |
| `bb_glow_sage_end` | `#00F2AC38` | `#00FFC765` | Se retira |
| `bb_glow_amber_start` | `#1FE79A22` | `#2EFFC765` |  |
| `bb_glow_amber_end` | `#00E79A22` | `#00FFC765` |  |
| `bb_skeleton_base` | `#ECE5D6` | `#1E2C55` |  |
| `bb_skeleton_shine` | `#73FFFFFF` | `#1FF5F1E7` |  |
| `bb_ring_disc_gloss` | `#1FFFFFFF` | `#1FFFFFFF` |  |
| `bb_qr_foreground` | `#1D2A3E` | `#1D2A3E` | No se invierte nunca |
| `bb_qr_background` | `#FFFFFF` | `#FFFFFF` |  |

### Añadidos al programar la entrega 1

| Token | Día | Noche | Para qué |
|---|---|---|---|
| `bb_surface_sheet` | `#F6F1E6` | `#172144` | Fondo de las hojas |
| `bb_segment_selected` | `#FFFCF5` | `#2C3866` | Lo elegido en el selector de tres |
| `bb_switch_thumb` / `bb_switch_thumb_on` | `#FFFFFF` / `#FFFFFF` | `#F5F1E7` / `#201505` | Bola del interruptor, apagado y encendido |
| `bb_art_sky` | `#63A8DB` | `#0A132F` | Cielo del dibujo de Inicio mientras carga |
| `bb_on_art` / `bb_on_art_muted` | `#12243C` / `#17324D` | `#FBF6EA` / `#CBD6F2` | Saludo y fecha sobre el dibujo |
| `bb_art_avatar` / `bb_on_art_avatar` | `#FFFCF5` / `#1D2A3E` | `#F5F1E7` / `#1D2A3E` | Círculo del perfil sobre el dibujo |

Se retiró `bb_task_running`: la fila en marcha de Inicio ya no se tiñe, lo dice con palabras.
