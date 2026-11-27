"""Adaptador web de Utilidades: formulario → función → fragmento HTML.

La lógica vive en ``herramientas.py`` y ``agente_mensaje.py``; aquí solo se
renderiza (todo con html.escape) y se traducen los errores de entrada a un
bloque visible. Los ``ValueError`` se muestran con HTTP 200 a propósito: así el
cliente reemplaza el contenido del panel de resultado.
"""

from html import escape as e

from . import agente_mensaje, herramientas

TODAS = herramientas.HERRAMIENTAS + [agente_mensaje.HERRAMIENTA]
SONDEO_MS = 1000


# --- renderizado -------------------------------------------------------------
def _campo(c: dict) -> str:
    n, et, tipo = e(c["nombre"], True), e(c["etiqueta"]), c["tipo"]
    if tipo == "checkbox":
        return f'<label class="util-check"><input type="checkbox" name="{n}"> {et}</label>'
    if tipo == "textarea":
        ctl = f'<textarea name="{n}" rows="{int(c.get("filas", 8))}" spellcheck="false"></textarea>'
    elif tipo == "select":
        ops = "".join(f'<option value="{e(v, True)}">{e(t)}</option>' for v, t in c["opciones"])
        ctl = f'<select name="{n}">{ops}</select>'
    else:
        extra = f' list="util-{e(c["lista"], True)}"' if c.get("lista") else ""
        ctl = f'<input type="text" name="{n}" value="{e(c.get("valor", ""), True)}"{extra} autocomplete="off">'
        if c.get("ahora"):
            ctl += f'<button type="button" class="btn util-ahora" data-ahora="{e(c["ahora"], True)}">Ahora</button>'
    return f'<label class="util-campo"><span>{et}</span><div class="util-ctl">{ctl}</div></label>'


def _formulario(t: dict) -> str:
    aviso = f'<p class="util-aviso util-aviso-warn">{e(t["aviso"])}</p>' if t.get("aviso") else ""
    acciones = "".join(
        f'<button type="submit" class="btn" name="accion" value="{e(a["id"], True)}">{e(a["etiqueta"])}</button>'
        for a in t["acciones"])
    return (f'<section class="util-panel" data-tool="{e(t["slug"], True)}" hidden>'
            f'<p class="util-desc">{e(t["descripcion"])}</p>{aviso}'
            f'<form class="util-form" data-slug="{e(t["slug"], True)}" autocomplete="off">'
            f'{"".join(_campo(c) for c in t["campos"])}<div class="util-acciones">{acciones}</div></form>'
            f'<div class="util-resultado" aria-live="polite"></div></section>')


def herramientas_html() -> str:
    pestanas = "".join(
        f'<button type="button" class="util-tab" data-tool="{e(t["slug"], True)}">'
        f'<i class="bi bi-{e(t["icono"], True)}"></i> {e(t["titulo"])}</button>' for t in TODAS)
    zonas = "".join(f'<option value="{e(z, True)}">' for z in herramientas.zonas_disponibles())
    return (f'<div class="util-tabs" role="tablist">{pestanas}</div>'
            f'{"".join(_formulario(t) for t in TODAS)}<datalist id="util-zonas">{zonas}</datalist>')


def _bloque(b: dict) -> str:
    tipo = b["tipo"]
    if tipo == "aviso":
        return f'<p class="util-aviso util-aviso-{e(b["nivel"], True)}">{e(b["texto"])}</p>'
    if tipo == "codigo":
        return f'<pre class="util-codigo">{e(b["texto"])}</pre>'
    if tipo == "tabla":
        cab = "".join(f"<th>{e(c)}</th>" for c in b["cabeceras"])
        filas = "".join("<tr>" + "".join(f"<td>{e(str(c))}</td>" for c in f) + "</tr>" for f in b["filas"])
        return f'<table class="util-tabla"><thead><tr>{cab}</tr></thead><tbody>{filas}</tbody></table>'
    return f'<p class="util-texto">{e(b["texto"])}</p>'


def _bloques(bloques: list) -> str:
    return "".join(_bloque(b) for b in bloques)


def _error(texto: str) -> str:
    return _bloques([herramientas._aviso(texto, "error")])


def _sondeo(tarea_id: str) -> str:
    t = agente_mensaje.obtener(tarea_id)
    if t is None:
        return _error("La tarea no existe (¿se reinició FlightDeck?).")
    s = t.snapshot()
    log = f'<pre class="util-log">{e(chr(10).join(s["log"]))}</pre>'
    if s["estado"] == "corriendo":
        return (f'<div class="util-sondeo" data-poll="/api/util/jobs/{e(tarea_id, True)}" '
                f'data-ms="{SONDEO_MS}"><p class="util-aviso util-aviso-info">Trabajando…</p>{log}</div>')
    return f'<div class="util-sondeo">{_bloques(s["bloques"])}<details><summary>Log</summary>{log}</details></div>'


# --- API para el servidor ----------------------------------------------------
def ejecutar(slug: str, accion: str, form: dict) -> str:
    """Fragmento HTML del resultado. Nunca lanza por entrada inválida."""
    tool = herramientas.buscar(TODAS, slug)
    if tool is None:
        return _error("Herramienta no encontrada.")
    datos = {c["nombre"]: form.get(c["nombre"], c.get("valor", "") if c["tipo"] != "checkbox" else False)
             for c in tool["campos"]}
    for nombre, valor in datos.items():
        if not isinstance(valor, (str, bool)):
            return _error(f"Valor no válido en «{nombre}».")
    try:
        resultado = herramientas.ejecutar(tool, accion, datos)
    except ValueError as exc:
        return _error(str(exc))
    if tool.get("asincrono"):
        return _sondeo(resultado["tarea"])
    return _bloques(resultado["bloques"])


def sondeo(tarea_id: str) -> str:
    return _sondeo(tarea_id)
