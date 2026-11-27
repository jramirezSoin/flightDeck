"""Herramientas de Utilidades: lógica pura, sin dependencias de web.

Cada herramienta es un dict en ``HERRAMIENTAS`` (slug, titulo, icono, descripcion,
campos, acciones, manejador). ``manejador(accion, datos)`` devuelve
``{"bloques": [...]}`` y lanza ``ValueError`` con un mensaje apto para mostrar
cuando la entrada es inválida.

Bloques: ``{"tipo": "texto"|"codigo"|"aviso"|"tabla", ...}``
  - texto:  ``texto``
  - codigo: ``texto``
  - aviso:  ``nivel`` (info|warn|error|ok), ``texto``
  - tabla:  ``cabeceras`` (lista), ``filas`` (lista de listas)
"""

import base64
import binascii
import json
import re
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError, available_timezones

MAX_ENTRADA = 1_000_000  # bytes (UTF-8) por campo
ZONA_LOCAL = "America/Costa_Rica"

_ZONAS_BASICAS = ["UTC", ZONA_LOCAL, "America/Mexico_City", "America/Bogota",
                  "America/New_York", "America/Los_Angeles", "Europe/Madrid", "Europe/London"]


# --- utilidades comunes ------------------------------------------------------
def _texto(datos: dict, nombre: str, etiqueta: str) -> str:
    valor = datos.get(nombre, "")
    if not isinstance(valor, str) or not valor.strip():
        raise ValueError(f"El campo «{etiqueta}» está vacío.")
    return valor


def _aviso(texto: str, nivel: str = "info") -> dict:
    return {"tipo": "aviso", "nivel": nivel, "texto": texto}


def _codigo(texto: str) -> dict:
    return {"tipo": "codigo", "texto": texto}


def _tabla(cabeceras: list, filas: list) -> dict:
    return {"tipo": "tabla", "cabeceras": cabeceras, "filas": filas}


def zonas_disponibles() -> list[str]:
    """Zonas IANA para el <datalist>. Sin tzdata (Windows) devuelve una lista básica."""
    try:
        zonas = sorted(available_timezones())
    except Exception:  # noqa: BLE001 - cualquier fallo del sistema de zonas
        zonas = []
    return zonas or list(_ZONAS_BASICAS)


def _zona(nombre: str):
    nombre = (nombre or "").strip()
    if not nombre:
        raise ValueError("Indica una zona horaria (p. ej. America/Costa_Rica).")
    if nombre.upper() == "UTC":
        return timezone.utc
    try:
        return ZoneInfo(nombre)
    except (ZoneInfoNotFoundError, ValueError, OSError):
        if nombre == ZONA_LOCAL:  # Costa Rica no tiene horario de verano: UTC-6 fijo
            return timezone(timedelta(hours=-6), "CST")
        raise ValueError(
            f"Zona horaria desconocida: «{nombre}». Si la zona es válida, falta el paquete "
            "tzdata en este Python (pip install tzdata)."
        ) from None


def _fmt(dt: datetime) -> str:
    return dt.strftime("%Y-%m-%d %H:%M:%S %z (%Z)").replace("  ", " ")


# --- JSON --------------------------------------------------------------------
def _cargar_json(texto: str, etiqueta: str = "JSON"):
    try:
        return json.loads(texto)
    except json.JSONDecodeError as exc:
        raise ValueError(f"{etiqueta} inválido: {exc.msg} (línea {exc.lineno}, columna {exc.colno}).") from None
    except RecursionError:
        raise ValueError(f"{etiqueta} demasiado anidado.") from None


def _iguales(a, b) -> bool:
    if isinstance(a, bool) or isinstance(b, bool):
        return type(a) is type(b) and a == b
    return a == b


def _diff_json(a, b, ruta: str, out: list) -> None:
    if isinstance(a, dict) and isinstance(b, dict):
        for k in sorted(set(a) | set(b)):
            sub = f"{ruta}.{k}" if ruta else k
            if k not in b:
                out.append((sub, "Eliminado", json.dumps(a[k], ensure_ascii=False), ""))
            elif k not in a:
                out.append((sub, "Agregado", "", json.dumps(b[k], ensure_ascii=False)))
            else:
                _diff_json(a[k], b[k], sub, out)
    elif isinstance(a, list) and isinstance(b, list):
        for i in range(max(len(a), len(b))):
            sub = f"{ruta}[{i}]"
            if i >= len(b):
                out.append((sub, "Eliminado", json.dumps(a[i], ensure_ascii=False), ""))
            elif i >= len(a):
                out.append((sub, "Agregado", "", json.dumps(b[i], ensure_ascii=False)))
            else:
                _diff_json(a[i], b[i], sub, out)
    elif not _iguales(a, b):
        out.append((ruta or "(raíz)", "Cambiado", json.dumps(a, ensure_ascii=False),
                    json.dumps(b, ensure_ascii=False)))


def _json(accion: str, datos: dict) -> dict:
    if accion == "comparar":
        a = _cargar_json(_texto(datos, "a", "JSON A"), "JSON A")
        b = _cargar_json(_texto(datos, "b", "JSON B"), "JSON B")
        difs: list = []
        _diff_json(a, b, "", difs)
        if not difs:
            return {"bloques": [_aviso("Los JSON son equivalentes (se ignora el orden de las claves).", "ok")]}
        return {"bloques": [_aviso(f"{len(difs)} diferencia(s) (se ignora el orden de las claves).", "warn"),
                            _tabla(["Ruta", "Tipo", "A", "B"], [list(d) for d in difs])]}
    valor = _cargar_json(_texto(datos, "a", "JSON"))
    if accion == "validar":
        return {"bloques": [_aviso("JSON válido.", "ok")]}
    if accion == "formatear":
        return {"bloques": [_codigo(json.dumps(valor, indent=2, ensure_ascii=False))]}
    if accion == "minificar":
        return {"bloques": [_codigo(json.dumps(valor, separators=(",", ":"), ensure_ascii=False))]}
    raise ValueError("Acción no soportada.")


# --- XML ---------------------------------------------------------------------
_RE_DTD = re.compile(r"<!\s*(DOCTYPE|ENTITY)", re.IGNORECASE)


def _parse_xml(texto: str, etiqueta: str = "XML") -> ET.Element:
    """Parsea rechazando DTD y entidades (sin defusedxml: pre-chequeo del texto)."""
    if _RE_DTD.search(texto):
        raise ValueError(f"{etiqueta} rechazado: no se permiten DTD (<!DOCTYPE) ni entidades (<!ENTITY).")
    try:
        return ET.fromstring(texto.strip())
    except ET.ParseError as exc:
        raise ValueError(f"{etiqueta} inválido: {exc}.") from None


def _limpiar_espacios(el: ET.Element) -> None:
    for e in el.iter():
        if len(e) and (e.text or "").strip() == "":
            e.text = None
        if (e.tail or "").strip() == "":
            e.tail = None


def _diff_xml(a: ET.Element, b: ET.Element, ruta: str, out: list) -> None:
    if a.tag != b.tag:
        out.append((ruta, "Cambiado", f"<{a.tag}>", f"<{b.tag}>"))
        return
    for k in sorted(set(a.attrib) | set(b.attrib)):
        sub = f"{ruta}/@{k}"
        if k not in b.attrib:
            out.append((sub, "Eliminado", a.attrib[k], ""))
        elif k not in a.attrib:
            out.append((sub, "Agregado", "", b.attrib[k]))
        elif a.attrib[k] != b.attrib[k]:
            out.append((sub, "Cambiado", a.attrib[k], b.attrib[k]))
    ta, tb = (a.text or "").strip(), (b.text or "").strip()
    if ta != tb:
        out.append((f"{ruta}/text()", "Cambiado", ta, tb))

    def agrupar(el):
        grupos: dict = {}
        for h in el:
            grupos.setdefault(h.tag, []).append(h)
        return grupos

    ga, gb = agrupar(a), agrupar(b)
    for tag in sorted(set(ga) | set(gb)):
        la, lb = ga.get(tag, []), gb.get(tag, [])
        for i in range(max(len(la), len(lb))):
            sub = f"{ruta}/{tag}[{i + 1}]"
            if i >= len(lb):
                out.append((sub, "Eliminado", "(elemento)", ""))
            elif i >= len(la):
                out.append((sub, "Agregado", "", "(elemento)"))
            else:
                _diff_xml(la[i], lb[i], sub, out)


def _xml(accion: str, datos: dict) -> dict:
    if accion == "comparar":
        a = _parse_xml(_texto(datos, "a", "XML A"), "XML A")
        b = _parse_xml(_texto(datos, "b", "XML B"), "XML B")
        difs: list = []
        if a.tag == b.tag:
            _diff_xml(a, b, f"/{a.tag}", difs)
        else:
            difs.append(("(raíz)", "Cambiado", f"<{a.tag}>", f"<{b.tag}>"))
        if not difs:
            return {"bloques": [_aviso("Los XML son equivalentes (se ignora el orden de atributos y de hermanos con distinta etiqueta).", "ok")]}
        return {"bloques": [_aviso(f"{len(difs)} diferencia(s).", "warn"),
                            _tabla(["Ruta", "Tipo", "A", "B"], [list(d) for d in difs])]}
    raiz = _parse_xml(_texto(datos, "a", "XML"))
    if accion == "validar":
        return {"bloques": [_aviso("XML bien formado (sin DTD ni entidades).", "ok")]}
    if accion not in ("formatear", "minificar"):
        raise ValueError("Acción no soportada.")
    _limpiar_espacios(raiz)
    if accion == "formatear":
        ET.indent(raiz, space="  ")
    salida = ET.tostring(raiz, encoding="unicode")
    return {"bloques": [_codigo(salida),
                        _aviso("Los comentarios y las instrucciones de proceso no se conservan.", "info")]}


# --- Base64 ------------------------------------------------------------------
def _base64(accion: str, datos: dict) -> dict:
    texto = _texto(datos, "texto", "Texto")
    url = bool(datos.get("urlsafe"))
    if accion == "codificar":
        crudo = texto.encode("utf-8")
        cod = base64.urlsafe_b64encode(crudo) if url else base64.b64encode(crudo)
        return {"bloques": [_codigo(cod.decode("ascii"))]}
    limpio = "".join(texto.split())
    if url:
        limpio = limpio.replace("-", "+").replace("_", "/")
    limpio += "=" * (-len(limpio) % 4)
    try:
        crudo = base64.b64decode(limpio, validate=True)
    except (binascii.Error, ValueError):
        raise ValueError("Base64 inválido" + (" (modo URL-safe)." if url else
                                              ". ¿Es URL-safe? Marca la opción si usa «-» y «_».")) from None
    try:
        return {"bloques": [_codigo(crudo.decode("utf-8"))]}
    except UnicodeDecodeError:
        return {"bloques": [_aviso(f"El resultado ({len(crudo)} bytes) no es UTF-8 válido. "
                                   "Primeros bytes en hexadecimal:", "warn"),
                            _codigo(crudo[:32].hex(" "))]}


# --- JWT ---------------------------------------------------------------------
def _b64url_json(parte: str, nombre: str):
    parte += "=" * (-len(parte) % 4)
    try:
        return json.loads(base64.urlsafe_b64decode(parte.encode("ascii")).decode("utf-8"))
    except (binascii.Error, ValueError, UnicodeError):
        raise ValueError(f"El {nombre} del JWT no es Base64URL/JSON válido.") from None


def _fecha_claim(valor):
    if isinstance(valor, bool) or not isinstance(valor, (int, float)):
        raise ValueError
    return datetime.fromtimestamp(valor, tz=timezone.utc)


def _jwt(accion: str, datos: dict) -> dict:
    token = "".join(_texto(datos, "token", "Token").split())
    if token.lower().startswith("bearer"):
        token = token[6:]
    partes = token.split(".")
    if len(partes) != 3:
        raise ValueError("Un JWT debe tener 3 partes separadas por punto (encabezado.payload.firma).")
    cab, carga = _b64url_json(partes[0], "encabezado"), _b64url_json(partes[1], "payload")
    bloques = [_aviso("Solo se decodifica: la firma NO se verifica. No confíes en este contenido.", "warn"),
               {"tipo": "texto", "texto": "Encabezado"}, _codigo(json.dumps(cab, indent=2, ensure_ascii=False)),
               {"tipo": "texto", "texto": "Payload"}, _codigo(json.dumps(carga, indent=2, ensure_ascii=False))]
    if isinstance(carga, dict):
        cr = _zona(ZONA_LOCAL)
        filas, fechas = [], {}
        for claim in ("exp", "iat", "nbf"):
            if claim in carga:
                try:
                    dt = _fecha_claim(carga[claim])
                except (ValueError, OverflowError, OSError):
                    filas.append([claim, str(carga[claim]), "valor no válido", ""])
                    continue
                fechas[claim] = dt
                filas.append([claim, str(carga[claim]), _fmt(dt), _fmt(dt.astimezone(cr))])
        if filas:
            bloques.append(_tabla(["Claim", "Valor", "UTC", "Costa Rica"], filas))
        ahora = datetime.now(timezone.utc)
        if "exp" in fechas and fechas["exp"] <= ahora:
            bloques.append(_aviso("Token EXPIRADO.", "error"))
        elif "nbf" in fechas and fechas["nbf"] > ahora:
            bloques.append(_aviso("Token aún no válido (nbf en el futuro).", "warn"))
        elif "exp" in fechas:
            bloques.append(_aviso("Token vigente según exp/nbf.", "ok"))
        else:
            bloques.append(_aviso("El token no trae exp: no expira según sus claims.", "info"))
    return {"bloques": bloques}


# --- Timestamp ---------------------------------------------------------------
def _timestamp(accion: str, datos: dict) -> dict:
    cr = _zona(ZONA_LOCAL)
    if accion == "a_fecha":
        bruto = _texto(datos, "valor", "Timestamp").strip()
        try:
            num = float(bruto)
        except ValueError:
            raise ValueError("El timestamp debe ser un número.") from None
        unidad = datos.get("unidad", "auto")
        if unidad not in ("auto", "s", "ms"):
            raise ValueError("Unidad no válida.")
        if unidad == "auto":
            unidad = "ms" if abs(num) >= 1e11 else "s"
        try:
            dt = datetime.fromtimestamp(num / 1000 if unidad == "ms" else num, tz=timezone.utc)
        except (ValueError, OverflowError, OSError):
            raise ValueError("Timestamp fuera de rango.") from None
        return {"bloques": [_tabla(["Zona", "Fecha"], [["UTC", _fmt(dt)], ["Costa Rica", _fmt(dt.astimezone(cr))],
                                                       ["ISO 8601", dt.isoformat()]]),
                            _aviso(f"Unidad usada: {'milisegundos' if unidad == 'ms' else 'segundos'}.", "info")]}
    if accion == "a_ts":
        dt = _parsear_fecha(_texto(datos, "valor", "Fecha"), cr)
        seg = dt.timestamp()
        return {"bloques": [_tabla(["Unidad", "Valor"], [["Segundos", str(int(seg))],
                                                         ["Milisegundos", str(int(round(seg * 1000)))]]),
                            _aviso("Si la fecha no trae zona se interpreta en America/Costa_Rica.", "info")]}
    raise ValueError("Acción no soportada.")


def _parsear_fecha(texto: str, zona) -> datetime:
    try:
        dt = datetime.fromisoformat(texto.strip())
    except ValueError:
        raise ValueError("Fecha no válida. Usa formato ISO: 2026-11-27 14:30:00 o 2026-11-27T14:30:00Z.") from None
    return dt if dt.tzinfo else dt.replace(tzinfo=zona)


# --- Fechas / zonas horarias -------------------------------------------------
def _fechas(accion: str, datos: dict) -> dict:
    origen = _zona(datos.get("origen") or ZONA_LOCAL)
    destino = _zona(datos.get("destino") or "UTC")
    dt = _parsear_fecha(_texto(datos, "fecha", "Fecha y hora"), origen)
    try:
        conv = dt.astimezone(destino)
    except (ValueError, OverflowError, OSError):
        raise ValueError("Fecha fuera de rango para la conversión.") from None
    return {"bloques": [_tabla(["", "Fecha y hora"], [["Original", _fmt(dt)], ["Convertida", _fmt(conv)]])]}


# --- Declaración -------------------------------------------------------------
def _area(nombre, etiqueta, filas=10):
    return {"nombre": nombre, "etiqueta": etiqueta, "tipo": "textarea", "filas": filas}


_ACC_FORMATO = [{"id": "formatear", "etiqueta": "Formatear"}, {"id": "minificar", "etiqueta": "Minificar"},
                {"id": "validar", "etiqueta": "Validar"}, {"id": "comparar", "etiqueta": "Comparar A y B"}]

HERRAMIENTAS = [
    {"slug": "json", "titulo": "JSON", "icono": "braces",
     "descripcion": "Formatea, minifica, valida y compara dos JSON (ignora el orden de las claves).",
     "campos": [_area("a", "JSON (A)"), _area("b", "JSON B (solo para comparar)", 6)],
     "acciones": _ACC_FORMATO, "manejador": _json},
    {"slug": "xml", "titulo": "XML", "icono": "code-slash",
     "descripcion": "Formatea, minifica, valida y compara dos XML. Se rechazan DTD y entidades.",
     "campos": [_area("a", "XML (A)"), _area("b", "XML B (solo para comparar)", 6)],
     "acciones": _ACC_FORMATO, "manejador": _xml},
    {"slug": "base64", "titulo": "Base64", "icono": "file-earmark-binary",
     "descripcion": "Codifica y decodifica texto UTF-8.",
     "campos": [_area("texto", "Texto", 8),
                {"nombre": "urlsafe", "etiqueta": "URL-safe (- y _)", "tipo": "checkbox"}],
     "acciones": [{"id": "codificar", "etiqueta": "Codificar"}, {"id": "decodificar", "etiqueta": "Decodificar"}],
     "manejador": _base64},
    {"slug": "jwt", "titulo": "JWT", "icono": "key",
     "descripcion": "Decodifica encabezado y payload. NO verifica la firma.",
     "aviso": "Solo decodifica: no se verifica la firma, así que el contenido no es de confianza.",
     "campos": [_area("token", "Token JWT", 6)],
     "acciones": [{"id": "decodificar", "etiqueta": "Decodificar"}], "manejador": _jwt},
    {"slug": "timestamp", "titulo": "Timestamp", "icono": "clock",
     "descripcion": "Unix timestamp ↔ fecha. Unidad automática, segundos o milisegundos.",
     "campos": [{"nombre": "valor", "etiqueta": "Timestamp o fecha", "tipo": "text", "ahora": "timestamp"},
                {"nombre": "unidad", "etiqueta": "Unidad (timestamp → fecha)", "tipo": "select",
                 "opciones": [("auto", "Automática"), ("s", "Segundos"), ("ms", "Milisegundos")]}],
     "acciones": [{"id": "a_fecha", "etiqueta": "Timestamp → fecha"}, {"id": "a_ts", "etiqueta": "Fecha → timestamp"}],
     "manejador": _timestamp},
    {"slug": "fechas", "titulo": "Fechas", "icono": "globe",
     "descripcion": "Convierte fecha y hora entre zonas horarias.",
     "campos": [{"nombre": "fecha", "etiqueta": "Fecha y hora (ISO)", "tipo": "text", "ahora": "fecha"},
                {"nombre": "origen", "etiqueta": "Zona de origen", "tipo": "text", "lista": "zonas",
                 "valor": ZONA_LOCAL},
                {"nombre": "destino", "etiqueta": "Zona de destino", "tipo": "text", "lista": "zonas",
                 "valor": "UTC"}],
     "acciones": [{"id": "convertir", "etiqueta": "Convertir"}], "manejador": _fechas},
]


def buscar(herramientas: list, slug: str) -> dict | None:
    return next((h for h in herramientas if h["slug"] == slug), None)


def ejecutar(herramienta: dict, accion: str, datos: dict) -> dict:
    """Valida acción y tamaños y llama al manejador. Lanza ValueError si la entrada es inválida."""
    if accion not in {a["id"] for a in herramienta["acciones"]}:
        raise ValueError("Acción no soportada.")
    for valor in datos.values():
        if isinstance(valor, str) and len(valor.encode("utf-8")) > MAX_ENTRADA:
            raise ValueError(f"Entrada demasiado grande (máximo {MAX_ENTRADA // 1_000_000} MB por campo).")
    return herramienta["manejador"](accion, datos)
