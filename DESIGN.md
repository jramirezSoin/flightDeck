# DESIGN.md — Sistema de diseño de TimeTrack

Documento autocontenido para reutilizar la interfaz de TimeTrack en otra aplicación. Es agnóstico de framework: todo se expresa con variables CSS y CSS plano. En TimeTrack se implementó sobre Bootstrap 5.3.3, y el apéndice A explica la equivalencia.

Fuente: `dashboard/app/static/app.css` (estado del working tree).

---

## 1. Principios

1. **Sobrio y plano.** Líneas finas de 1px en lugar de sombras. La sombra solo aparece como elevación en hover.
2. **Regla 60 / 30 / 10.** Bone (fondo) 60 %, Near Black (texto) 30 %, Mint (acento) 10 %.
3. **Un acento y un color inverso.** Mint y purple intercambian roles. El inverso se usa en la segunda serie de las gráficas y en el botón `.inverse`.
4. **Dos temas y dos acentos.** Claro y oscuro (sigue al sistema), más acento `mint` o `purple`.
5. **Sin animación al hacer scroll.** Solo hay una entrada de página y micro-interacciones de hover y press.
6. **Accesible por defecto.** Foco visible, objetivos táctiles de 44px, `prefers-reduced-motion`, el estado nunca se comunica solo con color.
7. **Interfaz en español** (`<html lang="es">`).

---

## 2. Color

### 2.1 Tokens (tema claro, acento mint)

| Token | Valor | Uso |
|---|---|---|
| `--app-bg` | `#f2f1ee` | Fondo de página (Bone) |
| `--app-surface` | `#fbfaf8` | Tarjetas, inputs, navbar |
| `--app-ink` | `#121214` | Texto principal (Near Black) |
| `--app-muted` | `#5e5d59` | Texto secundario |
| `--app-line` | `#e1dfda` | Bordes finos |
| `--app-input-line` | `#cbc8c1` | Bordes de inputs y botones outline |
| `--app-accent` | `#22e3a2` | Relleno de botón primario, checks |
| `--app-accent-hover` | `#1bcf92` | Hover del acento |
| `--app-accent-ink` | `#067a55` | Acento como texto o borde (legible sobre claro) |
| `--app-accent-soft` | `#d4f7ea` | Fondos tintados, hover de items |
| `--app-accent-on` | `#121214` | Texto sobre el acento |
| `--app-pop` | `#22e3a2` | Acento decorativo: subrayados, puntos, iconos |
| `--app-inverse` | `#7B4DFF` | Color secundario (purple) |
| `--app-inverse-hover` | `#6a3ce0` | |
| `--app-inverse-ink` | `rgba(124,77,255,.72)` | Anillo de foco del inverso |
| `--app-warn-bg` / `--app-warn-ink` | `#fdf0cf` / `#7a4a00` | Avisos |
| `--app-focus` | `rgba(6,122,85,.28)` | Anillo de foco |
| `--app-shadow` | `0 1px 2px rgba(18,18,20,.06), 0 8px 24px -12px rgba(18,18,20,.16)` | Elevación en hover |

### 2.2 Tema oscuro

| Token | Valor |
|---|---|
| `--app-bg` | `#14161c` (Ink Black) |
| `--app-surface` | `#1c1f27` |
| `--app-ink` | `#dad5c8` (Sand) |
| `--app-muted` | `#9e998d` |
| `--app-line` | `#2a2e38` |
| `--app-input-line` | `#383d49` |
| `--app-accent` | `#2ee6a6` |
| `--app-accent-hover` | `#5cedbc` |
| `--app-accent-ink` | `#2ee6a6` |
| `--app-accent-soft` | `rgba(46,230,166,.12)` |
| `--app-accent-on` | `#0b1f18` |
| `--app-pop` | `#22e3a2` |
| `--app-inverse` / `-hover` | `#7B4DFF` / `#6a3ce0` |
| `--app-warn-bg` / `--app-warn-ink` | `rgba(242,184,75,.14)` / `#ffd27a` |
| `--app-focus` | `rgba(46,230,166,.35)` |
| `--app-shadow` | `0 1px 2px rgba(0,0,0,.4), 0 8px 24px -12px rgba(0,0,0,.7)` |

### 2.3 Acento purple

Mint y purple intercambian roles, así las series de las gráficas siguen distinguiéndose.

| Token | Claro | Oscuro |
|---|---|---|
| `--app-accent` | `#7B4DFF` | `#9b7bff` |
| `--app-accent-hover` | `#6a3ce0` | `#b39bff` |
| `--app-accent-ink` | `#5b2fd6` | `#b39bff` |
| `--app-accent-soft` | `#ebe4ff` | `rgba(155,123,255,.14)` |
| `--app-accent-on` | `#ffffff` | `#140b2e` |
| `--app-pop` | `#7B4DFF` | `#9b7bff` |
| `--app-inverse` | `#22e3a2` | `#2ee6a6` |
| `--app-inverse-hover` | `#1bcf92` | `#5cedbc` |
| `--app-inverse-ink` | `rgba(34,227,162,.5)` | `rgba(46,230,166,.5)` |
| `--app-focus` | `rgba(91,47,214,.28)` | `rgba(155,123,255,.4)` |

### 2.4 Colores semánticos

Estados de tarea y colores de post-it (el texto sobre ellos es `--note-ink`: `#f5f3ee` claro, `#e6e2d8` oscuro):

| Nombre | Claro | Oscuro |
|---|---|---|
| Pendiente / grafito | `#4a4e57` | `#2e323b` |
| En proceso / azul tinta | `#3e5a86` | `#263a5c` |
| Entregada / salvia | `#4a6b5d` | `#26413a` |
| Ciruela | `#6b4562` | `#442a40` |
| Ocre | `#7a6230` | `#4d3d1c` |
| Petróleo | `#2f6270` | `#1d3f49` |

Filas de diff: agregado `#1f8a4c` / `#6fcf97`, eliminado `#c0392b` / `#ff8a7a`, cambiado `#b7791f` / `#f2c14e` (claro / oscuro).

Tintes derivados:

- Columnas y tableros: `color-mix(in srgb, var(--app-line) 35%, var(--app-bg))`
- Navbar: `color-mix(in srgb, var(--app-surface) 88%, transparent)` con `backdrop-filter: saturate(1.4) blur(10px)`

### 2.5 Reglas de uso

- Para **texto o bordes** de acento usa `--app-accent-ink`. Mint puro (`--app-accent`) no tiene contraste suficiente sobre fondo claro.
- Relleno de botón: `--app-accent` con texto `--app-accent-on`.
- Decoración (subrayado de nav, puntos, iconos de tile): `--app-pop`.
- Texto de gráficas: tokens de texto (`--app-ink`, `--app-muted`), nunca el color de la serie.

---

## 3. Bloque CSS copiable

```css
:root {
  color-scheme: light dark;

  /* Tipografía */
  --app-sans: "Instrument Sans", "Segoe UI", system-ui, sans-serif;
  --app-mono: "DM Mono", ui-monospace, "Cascadia Mono", Consolas, monospace;
  --app-hand: "Caveat", "Segoe Print", cursive;

  /* Radios */
  --app-r-sm: .9rem;   /* botones, inputs, nav items, tiles */
  --app-r-md: .75rem;  /* tarjetas, alertas, columnas */
}

/* ---------- Tema claro, acento mint (por defecto) ---------- */
:root,
[data-theme="light"] {
  --app-bg: #f2f1ee;
  --app-surface: #fbfaf8;
  --app-ink: #121214;
  --app-muted: #5e5d59;
  --app-line: #e1dfda;
  --app-input-line: #cbc8c1;

  --app-accent: #22e3a2;
  --app-accent-hover: #1bcf92;
  --app-accent-ink: #067a55;
  --app-accent-soft: #d4f7ea;
  --app-accent-on: #121214;
  --app-pop: #22e3a2;

  --app-inverse: #7B4DFF;
  --app-inverse-hover: #6a3ce0;
  --app-inverse-ink: rgba(124, 77, 255, .72);

  --app-warn-bg: #fdf0cf;
  --app-warn-ink: #7a4a00;
  --app-focus: rgba(6, 122, 85, .28);
  --app-shadow: 0 1px 2px rgba(18,18,20,.06), 0 8px 24px -12px rgba(18,18,20,.16);
}

/* ---------- Tema oscuro ---------- */
[data-theme="dark"] {
  --app-bg: #14161c;
  --app-surface: #1c1f27;
  --app-ink: #dad5c8;
  --app-muted: #9e998d;
  --app-line: #2a2e38;
  --app-input-line: #383d49;

  --app-accent: #2ee6a6;
  --app-accent-hover: #5cedbc;
  --app-accent-ink: #2ee6a6;
  --app-accent-soft: rgba(46, 230, 166, .12);
  --app-accent-on: #0b1f18;
  --app-pop: #22e3a2;

  --app-inverse: #7B4DFF;
  --app-inverse-hover: #6a3ce0;
  --app-inverse-ink: rgba(124, 77, 255, .72);

  --app-warn-bg: rgba(242, 184, 75, .14);
  --app-warn-ink: #ffd27a;
  --app-focus: rgba(46, 230, 166, .35);
  --app-shadow: 0 1px 2px rgba(0,0,0,.4), 0 8px 24px -12px rgba(0,0,0,.7);
}

/* ---------- Acento purple: intercambia accent e inverse ---------- */
[data-accent="purple"] {
  --app-accent: #7B4DFF;
  --app-accent-hover: #6a3ce0;
  --app-accent-ink: #5b2fd6;
  --app-accent-soft: #ebe4ff;
  --app-accent-on: #ffffff;
  --app-pop: #7B4DFF;
  --app-inverse: #22e3a2;
  --app-inverse-hover: #1bcf92;
  --app-inverse-ink: rgba(34, 227, 162, .5);
  --app-focus: rgba(91, 47, 214, .28);
}
[data-theme="dark"][data-accent="purple"] {
  --app-accent: #9b7bff;
  --app-accent-hover: #b39bff;
  --app-accent-ink: #b39bff;
  --app-accent-soft: rgba(155, 123, 255, .14);
  --app-accent-on: #140b2e;
  --app-pop: #9b7bff;
  --app-inverse: #2ee6a6;
  --app-inverse-hover: #5cedbc;
  --app-inverse-ink: rgba(46, 230, 166, .5);
  --app-focus: rgba(155, 123, 255, .4);
}

/* Si no hay data-theme, seguir al sistema */
@media (prefers-color-scheme: dark) {
  :root:not([data-theme]) {
    --app-bg: #14161c; --app-surface: #1c1f27; --app-ink: #dad5c8; --app-muted: #9e998d;
    --app-line: #2a2e38; --app-input-line: #383d49;
    --app-accent: #2ee6a6; --app-accent-hover: #5cedbc; --app-accent-ink: #2ee6a6;
    --app-accent-soft: rgba(46,230,166,.12); --app-accent-on: #0b1f18;
    --app-focus: rgba(46,230,166,.35);
    --app-warn-bg: rgba(242,184,75,.14); --app-warn-ink: #ffd27a;
    --app-shadow: 0 1px 2px rgba(0,0,0,.4), 0 8px 24px -12px rgba(0,0,0,.7);
  }
}

body {
  background: var(--app-bg);
  color: var(--app-ink);
  font-family: var(--app-sans);
  font-size: 1rem;
  line-height: 1.55;
  -webkit-font-smoothing: antialiased;
}
::selection { background: var(--app-accent-soft); color: var(--app-ink); }
a { text-underline-offset: .2em; }
```

### Script anti-flash (va en `<head>`, antes del CSS)

```html
<script>
  (function () {
    var d = document.documentElement;
    var t = localStorage.getItem("theme");
    var a = localStorage.getItem("accent");
    var dark = matchMedia("(prefers-color-scheme: dark)").matches;
    if (t === "light" || t === "dark") d.setAttribute("data-theme", t);
    else d.setAttribute("data-theme", dark ? "dark" : "light");
    d.setAttribute("data-accent", a === "purple" ? "purple" : "mint");
  })();
</script>
```

Para alternar: guarda `theme` y `accent` en `localStorage`. TimeTrack borra el valor guardado si coincide con el del sistema, de modo que la app sigue al SO en vivo. También sincroniza pestañas con el evento `storage`.

---

## 4. Tipografía

Fuentes autoalojadas (subset latin, `font-display: swap`). Solo Instrument Sans se precarga.

| Familia | Pesos | Uso |
|---|---|---|
| **Instrument Sans** (variable) | 400-700 | Cuerpo y UI |
| **DM Mono** | 400, 500 | Código, cifras, textareas, log, timer |
| **Caveat** | 500-700 | Texto de post-its |

### Escala

| Elemento | Estilo |
|---|---|
| `h1` de página | `clamp(1.9rem, 3.6vw, 2.5rem)`, peso 650, `letter-spacing: -.03em`, line-height 1.1 |
| Lead de página | 1.05rem, `--app-muted` |
| Título de calendario | 1.15rem, peso 650, `-.01em` |
| Marca (brand) | 1.1rem, peso 650, `-.02em` |
| `h2` de tarjeta | 1.1rem, peso 600, `-.01em` |
| Timer (foco) | `500 clamp(3.5rem, 12vw, 6.5rem)/1 var(--app-mono)` |
| Post-it | Caveat 1.45rem, peso 600, line-height 1.1 |
| Cuerpo | 1rem / 1.55 |
| Nav, tablas, labels | .95rem |
| Meta, textos de ayuda, textarea | .9rem |
| Cabeceras de tabla, section-label, log | .85rem |
| Badges | .8rem |
| Chips de diff, cabecera de calendario | .78rem |
| Chips de calendario, meta de post-it | .75rem |
| Texto de ejes SVG / etiquetas | 11px / 12.5px |

### Pesos

400 cuerpo, 500 nav y cabeceras de tabla, **550 botones y badges**, 600 labels y títulos de tarjeta, **650 h1, marca y totales**. Los pesos 550 y 650 dependen de la fuente variable. Si usas una fuente estática, redondea a 500 y 600 o 700.

Cifras: `font-variant-numeric: tabular-nums` en `td`, `th`, totales y timer. Las textareas usan mono a .9rem con line-height 1.6.

---

## 5. Espaciado, radios, bordes y sombras

- **No hay escala de espaciado como tokens.** Se usan valores rem sueltos. Los más comunes son `.45`, `.5`, `.6`, `.75`, `1`, `1.5rem`.
- **Cabecera de página:** `margin-block: 3rem 2rem; max-width: 46rem`.
- **Tarjeta:** padding 1.25rem. Cabecera de tarjeta con padding vertical .85rem.
- **Gutter de grids de tarjetas:** 1rem.
- **Radios:** `--app-r-sm` (.9rem) para botones, inputs, items de nav, dropdowns, tiles e iconos. `--app-r-md` (.75rem) para tarjetas, alertas, columnas y tableros. 999px para badges y chips, 50% para puntos.
- **Bordes:** 1px `--app-line`. Inputs y botones outline usan `--app-input-line`. Estados de arrastre y vacío usan borde discontinuo. Barra de estado: 3px sólido a la izquierda.
- **Sombras:** el diseño es plano. Solo hay `--app-shadow` en hover de tarjetas. Los post-its llevan una sombra de papel propia:
  ```css
  box-shadow: 1px 2px 0 rgba(0,0,0,.12), 5px 8px 14px -6px rgba(0,0,0,.35);
  ```
- **Anillo de foco estándar:** `box-shadow: 0 0 0 .2rem var(--app-focus)`. El input inverso usa `--app-inverse-ink`.

---

## 6. Layout

- **Estructura:** navbar fija arriba (sticky, `z-index: 1020`) y contenido en un contenedor centrado. **No hay sidebar.** Primero va un enlace "Saltar al contenido".
- **Breakpoints:** 576, 768, 992, 1200 y 1400px. Contenedor: 540, 720, 960, 1140 y 1320px.
- **Menú móvil (< 992px):** la navbar colapsa a hamburguesa. Los items pasan a `min-height: 44px` y los dropdowns pierden borde y fondo con sangría de 1.4rem.
- **Grid de inicio:** 1 / 2 / 3 columnas (móvil / ≥768 / ≥1200), gap 1rem, tarjetas de igual alto.
- **Tablero de tareas:** `grid-template-columns: repeat(3, minmax(0, 1fr)) 11rem; gap: 1.5rem`. Son tres columnas de estado más una zona de papelera. Una sola columna bajo 992px.
- **Notas:** tablero de posición libre con altura mínima `max(28rem, 68vh)`. Cada nota se posiciona con `--x` e `--y` entre 0 y 1.
- **Avisos (toasts):** contenedor fijo abajo a la derecha, `max-width: 28rem`, `z-index: 2000`, con región `aria-live="polite"`.

### Navbar

```css
.navbar {
  position: sticky; top: 0; z-index: 1020;
  background: color-mix(in srgb, var(--app-surface) 88%, transparent);
  backdrop-filter: saturate(1.4) blur(10px);
  border-bottom: 1px solid var(--app-line);
}
.nav-link { padding: 1.2rem .9rem; font-size: .95rem; color: var(--app-muted); position: relative; }
.nav-link:hover, .nav-link[aria-current="page"] { color: var(--app-ink); }
.nav-link::after {                      /* subrayado animado */
  content: ""; position: absolute; left: .9rem; right: .9rem; bottom: 0; height: 2px;
  background: var(--app-pop); transform: scaleX(0); transform-origin: left;
  transition: transform .22s ease;
}
.nav-link:hover::after, .nav-link[aria-current="page"]::after { transform: scaleX(1); }
```

- **Marca:** cuadrado de 1.8rem con relleno `--app-accent`, icono `bi-grid-1x2-fill` y un punto `--app-pop` de .55rem en la esquina superior derecha, con anillo de 2px `--app-surface`.
- **Menú desplegable:** fondo `--app-surface`, borde 1px, radio `--app-r-sm`, `padding: .35rem`, `min-width: 14rem`. Hover del item: fondo `--app-accent-soft`. Item activo: color `--app-accent-ink` y peso 600.
- **Controles de tema y acento:** dos botones de 2.5rem a la derecha. El de acento muestra un punto con el color al que cambiarías (`--app-inverse`).
- **Subnav:** pestañas con subrayado de 2px y mismo efecto de dibujo. La activa va en peso 600.

---

## 7. Componentes

### Botones

```css
.btn {
  border-radius: var(--app-r-sm); font-weight: 550;
  transition: background-color .15s, border-color .15s, color .15s, transform .12s;
}
.btn:active { transform: scale(.98); }
.btn:focus-visible { box-shadow: 0 0 0 .2rem var(--app-focus); }

.btn-primary {
  display: inline-flex; align-items: center; justify-content: center; gap: .5rem;
  min-height: 2.6rem; padding-inline: 1.1rem;
  background: var(--app-accent); border: 1px solid var(--app-accent); color: var(--app-accent-on);
}
.btn-primary:hover { background: var(--app-accent-hover); border-color: var(--app-accent-hover); }

.btn-outline {
  background: transparent; color: var(--app-ink); border: 1px solid var(--app-input-line);
}
.btn-outline:hover { background: var(--app-accent-soft); }

.btn-inverse { background: var(--app-inverse); border-color: var(--app-inverse); color: #fff; }
.btn-inverse:hover { background: var(--app-inverse-hover); border-color: var(--app-inverse-hover); }

.theme-toggle {
  width: 2.5rem; height: 2.5rem; border: 1px solid var(--app-line);
  border-radius: var(--app-r-sm); background: transparent; color: var(--app-muted);
}
.theme-toggle:hover { color: var(--app-ink); border-color: var(--app-input-line); background: var(--app-accent-soft); }
.theme-toggle:active { transform: scale(.96); }
```

Los iconos van antes de la etiqueta. En puntero táctil (`pointer: coarse`) los botones pequeños suben a 2.75rem.

### Tarjetas

```css
.card {
  background: var(--app-surface); color: var(--app-ink);
  border: 1px solid var(--app-line); border-radius: var(--app-r-md);
  padding: 1.25rem;
}
.card-link-hover { transition: border-color .15s, transform .18s, box-shadow .18s; }
.card-link-hover:hover {
  border-color: var(--app-input-line); transform: translateY(-2px); box-shadow: var(--app-shadow);
}
.card-send { border-color: var(--app-accent-ink); }   /* tarjeta destacada */
```

**Tarjeta de herramienta (inicio):** cuerpo flex con `min-height: 5.5rem`, `gap: 1rem`, un `icon-tile-lg` (3rem, icono 1.35rem) y el título a `flex: 1`.

```css
.icon-tile {
  width: 2.5rem; height: 2.5rem; display: grid; place-items: center;
  border-radius: var(--app-r-sm); background: var(--app-accent-soft);
  color: var(--app-pop); font-size: 1.15rem;
  transition: transform .3s ease, background .3s ease;
}
```

**Efecto spotlight** (halo que sigue al cursor, ver sección 8):

```css
.spotlight-card {
  position: relative; overflow: hidden; isolation: isolate;
  --mouse-x: 50%; --mouse-y: 50%;
  transition: transform .25s ease, border-color .25s ease;
}
.spotlight-card::before {
  content: ""; position: absolute; inset: 0; z-index: -1; pointer-events: none;
  background: radial-gradient(250px circle at var(--mouse-x) var(--mouse-y), var(--app-accent-soft) 0%, transparent 70%);
  opacity: 0; transition: opacity .3s ease;
}
.spotlight-card:hover::before { opacity: 1; }
.spotlight-card:hover { transform: translateY(-4px); border-color: var(--app-accent-ink); }
```

### Formularios

```css
.form-control, .form-select {
  min-height: 2.6rem; background: var(--app-surface); color: var(--app-ink);
  border: 1px solid var(--app-input-line); border-radius: var(--app-r-sm);
  transition: border-color .15s, box-shadow .15s;
}
.form-control::placeholder { color: var(--app-muted); opacity: .7; }
.form-control:focus, .form-select:focus {
  border-color: var(--app-accent-ink); box-shadow: 0 0 0 .2rem var(--app-focus); outline: 0;
}
input[type="checkbox"]:checked { background: var(--app-accent); border-color: var(--app-accent); }
.form-label { font-weight: 600; font-size: .95rem; }
.form-text  { color: var(--app-muted); font-size: .9rem; }
```

Las celdas editables en línea son mono, alineadas a la derecha y de 31px de alto. Clic para editar, Enter confirma, Escape cancela. Los importes se formatean con `₡` y dos decimales.

### Tablas

```css
.table { font-size: .95rem; color: var(--app-ink); background: transparent; }
.table thead th { color: var(--app-muted); font-weight: 500; font-size: .85rem; border-bottom: 1px solid var(--app-line); }
.table td, .table th { padding-block: .7rem; border-bottom: 1px solid var(--app-line); font-variant-numeric: tabular-nums; }
tr[class^="diff-"] > td:first-child { box-shadow: inset 3px 0 0 var(--diff); }   /* barra de estado */
```

Bloques de salida: `.salida` es mono, con fondo `--app-surface`, borde 1px, borde izquierdo de 3px en acento, `max-height: 32rem`. `.log` es mono .85rem en `--app-muted`.

### Badges, chips y alertas

```css
.badge-soft, .badge-warn {
  border-radius: 999px; font-weight: 550; font-size: .8rem; padding: .35em .7em;
}
.badge-soft { background: var(--app-accent-soft); color: var(--app-accent-ink); }
.badge-warn { background: var(--app-warn-bg);     color: var(--app-warn-ink); }
.alert { border-radius: var(--app-r-md); }
.alert-light { background: var(--app-surface); color: var(--app-muted); border: 1px solid var(--app-line); }
```

Toasts: alerta con sombra pequeña, se inyecta en el contenedor de avisos y desaparece a los 8s. No hay modales ni offcanvas.

### Calendario

Tabla de celdas de 5.2rem de alto, `border-spacing: 4px`, borde 1px y radio `--app-r-sm`. Estados: seleccionado (borde y anillo interior en `--app-accent-ink` con fondo suave), fuera del mes (borde discontinuo, transparente) y hoy (número en píldora rellena de `--app-pop`). Los chips son mono .75rem.

### Tablero kanban y post-its

- **Columna:** fondo derivado con `color-mix`, radio `--app-r-md`, `min-height: 22rem`, `padding: .9rem`. En arrastre (`.sobre`) pasa a borde discontinuo en acento y fondo suave.
- **Post-it:** color de la variable `--note`, inclinación `--tilt` (de `[-2.2, 1.4, -0.8, 2.0, -1.5]deg` según `id % 5`), sombra de papel y una "cinta" en `::before` de 3.4 × 1.1rem rotada -2deg. Texto en Caveat. En hover se endereza: `rotate(0) translateY(-3px) scale(1.02)`. Las acciones aparecen en hover o foco, y siempre se ven si `hover: none`.
- **Papelera:** zona de 1.5rem con borde discontinuo. Pasa a `--app-accent-ink` mientras se arrastra una nota.

### Timer de foco

Mono tabular de 3.5 a 6.5rem. En las fases de descanso cambia a `--app-accent-ink`. Los puntos de ciclo son círculos de .8rem con borde de 2px que se rellenan con el acento al completarse.

### Gráficas (SVG en línea, sin librería)

```css
.graf { width: 100%; height: auto; display: block; }
.graf-ing   { fill: var(--app-accent); }
.graf-gas   { fill: var(--app-inverse); }
.graf-grid  { stroke: var(--app-line); stroke-width: 1; }
.graf-cero  { stroke: var(--app-input-line); stroke-width: 1; }
.graf-eje   { fill: var(--app-muted); font: 11px var(--app-sans); }
.graf-txt   { fill: var(--app-ink);   font: 12.5px var(--app-sans); }
.graf-linea { fill: none; stroke: var(--app-accent); stroke-width: 2; stroke-linejoin: round; stroke-linecap: round; }
.graf-punto { fill: var(--app-accent); stroke: var(--app-surface); stroke-width: 2; }
.graf-hit   { fill: transparent; }               /* círculo invisible de 12px para tooltip */
.graf-clave { width: .85rem; height: .85rem; border-radius: 3px; display: inline-block; }
```

Cada gráfica lleva `role="img"` con `aria-label`, y `<title>` en cada marca como tooltip. Serie 1 es el acento y serie 2 es el inverso.

---

## 8. Movimiento

| Duración | Uso |
|---|---|
| `.12s` | Transform de botones |
| `.15s` | Color, borde y foco |
| `.18s` | Elevación de tarjetas |
| `.22s ease` | Subrayado de nav (`scaleX`) |
| `.25s ease` | Transform del spotlight |
| `.3s ease` | Halo del spotlight y tile de icono |
| `.5s cubic-bezier(.2,.7,.2,1)` | Entrada de cabecera de página |

Entrada de página (la única animación de carga):

```css
@keyframes enter { from { opacity: 0; transform: translateY(8px); } to { opacity: 1; transform: none; } }
.page-head { animation: enter .5s cubic-bezier(.2, .7, .2, 1) both; }
```

Feedback de pulsación: botones `scale(.98)`, toggles `scale(.96)`.

Hover del tile dentro de una tarjeta: `.card:hover .icon-tile { transform: scale(1.5) rotate(-5deg); }`. Con `overflow: hidden` en la tarjeta, una escala tan alta puede recortar el tile. Si lo replicas, usa un valor menor, como 1.15.

Script del spotlight:

```js
document.querySelectorAll(".spotlight-card").forEach(function (card) {
  card.addEventListener("mousemove", function (e) {
    var r = card.getBoundingClientRect();
    card.style.setProperty("--mouse-x", (e.clientX - r.left) + "px");
    card.style.setProperty("--mouse-y", (e.clientY - r.top) + "px");
  });
  card.addEventListener("mouseleave", function () {
    card.style.setProperty("--mouse-x", "50%");
    card.style.setProperty("--mouse-y", "50%");
  });
});
```

Movimiento reducido (obligatorio):

```css
@media (prefers-reduced-motion: reduce) {
  * { animation: none !important; transition: none !important; }
}
```

---

## 9. Iconos

**Bootstrap Icons 1.11.3** (fuente autoalojada `.woff2`). Siempre decorativos: `<i class="bi bi-…" aria-hidden="true"></i>` junto a un texto que lleva el significado.

```css
.bi { line-height: 1; vertical-align: -.125em; }
```

Iconos frecuentes: `bi-grid-1x2-fill` (logo), `bi-house`, `bi-briefcase`, `bi-person`, `bi-moon-stars-fill` / `bi-sun-fill` (tema), `bi-play-fill`, `bi-plus-lg`, `bi-pencil-square`, `bi-check2`, `bi-exclamation-circle`, `bi-info-circle`, `bi-stopwatch`, `bi-sticky`, `bi-wallet2`, `bi-piggy-bank`.

---

## 10. Accesibilidad

- Enlace "Saltar al contenido" y `<main tabindex="-1">`.
- `aria-current="page"` en el enlace activo. `aria-label` en botones con solo icono.
- Objetivos táctiles de al menos 44px en móvil (`min-height: 44px`; `2.75rem` en `pointer: coarse`).
- El estado no depende solo del color: chips con texto más borde o barra lateral.
- Regiones `aria-live="polite"` para avisos y para anunciar cambios de acento.
- Timer con `role="timer"`.
- Foco visible en todos los controles (anillo `--app-focus`).
- Contraste: el texto de acento sobre claro usa `--app-accent-ink` (`#067a55`).

---

## 11. Qué NO replicar (deuda conocida de TimeTrack)

| Problema | Qué hacer en la otra app |
|---|---|
| `--app-r-sm` (.9rem) es mayor que `--app-r-md` (.75rem). Los nombres no reflejan el tamaño, y la cabecera de `app.css` aún dice "8 / 12". | Si renombras, usa `--r-control` (.9rem) y `--r-surface` (.75rem). |
| La tarjeta de inicio apila tres reglas de elevación (-2px, -4px y una de flecha que no existe). | Elige una sola: la de spotlight (-4px). |
| `--bs-primary-bg` no existe en Bootstrap, así que el cambio de fondo del tile en hover no hace nada. | Usa `--app-accent-soft` o `--app-accent`. |
| El día de hoy en el calendario usa `#fff` sobre mint (bajo contraste). | Usa `--app-accent-on`. |
| `manifest.webmanifest`, `theme-color`, `icon.svg` y `offline.html` siguen con la paleta antigua azul pizarra (`#eef2f6`, `#0b1f26`). | Usa `#f2f1ee` (claro) y `#14161c` (oscuro). |
| Comentarios obsoletos ("azul pizarra", "naranja sangre", "Blood Orange"). | Ignóralos: la paleta vigente es Bone, Ink, Mint y Purple. |
| `.campo-datos` y `.nota-nueva` tienen declaraciones duplicadas. | Define cada una una sola vez. |
| Valores fijos fuera de tokens (sombras y cinta de post-it, `#fff`). | Pásalos a variables si los reutilizas. |

---

## Apéndice A. Equivalencia con Bootstrap 5.3

TimeTrack usa Bootstrap 5.3.3 y puentea sus variables con las del sistema:

- El tema se guarda en `data-bs-theme="light|dark"` (en este documento aparece como `data-theme`). Si tu otra app usa Bootstrap, usa `data-bs-theme`.
- Variables puenteadas: `--bs-primary` (= `--app-accent`), `--bs-primary-rgb`, `--bs-link-color` (= `--app-accent-ink`), `--bs-link-hover-color`, `--bs-body-font-size: 1rem`, `--bs-body-line-height: 1.55`.
- Tarjetas: `--bs-card-bg`, `--bs-card-border-color`, `--bs-card-border-radius`, `--bs-card-spacer-x/y: 1.25rem`.
- Botones: `--bs-btn-bg`, `--bs-btn-border-color`, `--bs-btn-hover-bg`, `--bs-btn-color`.
- Valores RGB del acento mint claro: `34, 227, 162`; oscuro: `46, 230, 166`; purple claro: `123, 77, 255`; purple oscuro: `155, 123, 255`.

## Apéndice B. Dependencias

Bootstrap 5.3.3 (opcional), Bootstrap Icons 1.11.3 y las fuentes Instrument Sans, DM Mono y Caveat, todas autoalojadas. TimeTrack no usa Tailwind, Chart.js ni CDN. También usa htmx para actualizaciones parciales, pero no es parte del diseño.
