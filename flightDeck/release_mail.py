"""Correo de liberación de un release (lógica pura, sin web).

El cuerpo y el asunto salen de flightDeck/body.json, que se puede editar a mano: se lee en cada
petición, así que los cambios se ven sin reiniciar. Si el archivo no existe se usa DEFAULT_TEMPLATE.
`ValueError` = error de entrada/configuración (el servidor lo muestra al usuario).
"""

import json
import re
from pathlib import Path

from . import releases

BODY_FILE = Path(__file__).resolve().parent / "body.json"

# Mismo contenido que body.json; se usa si el archivo no existe.
DEFAULT_TEMPLATE = {
    "subject": "Pase a producción {name}",
    "body": [
        "Buen día,", "",
        "Se libera el release {name}.", "",
        "Descripción: {description}", "",
        "OSB:", "{osbs}", "",
        "SOA:", "{soas}", "",
        "Saludos.",
    ],
    "bullet": "- ",
    "empty": "(ninguno)",
}

# Un marcador desconocido se deja tal cual; se reemplaza en una sola pasada (sin str.format) para
# tolerar llaves sueltas y para que un valor con "{x}" no se vuelva a expandir.
PLACEHOLDER_RE = re.compile(r"\{(\w+)\}")


def load_template() -> dict:
    """Plantilla normalizada {subject, body (texto), bullet, empty} desde body.json."""
    try:
        raw = BODY_FILE.read_text(encoding="utf-8-sig")
    except FileNotFoundError:
        raw = None
    except OSError as exc:
        raise ValueError(f"No se pudo leer body.json: {exc}") from exc

    data = DEFAULT_TEMPLATE if raw is None else _parse(raw)
    body = data.get("body", DEFAULT_TEMPLATE["body"])
    if isinstance(body, list):
        if not all(isinstance(line, str) for line in body):
            raise ValueError("body.json inválido: 'body' debe ser un texto o una lista de textos")
        body = "\n".join(body)
    elif not isinstance(body, str):
        raise ValueError("body.json inválido: 'body' debe ser un texto o una lista de textos")

    template = {"body": body}
    for key in ("subject", "bullet", "empty"):
        value = data.get(key, DEFAULT_TEMPLATE[key])
        if not isinstance(value, str):
            raise ValueError(f"body.json inválido: '{key}' debe ser un texto")
        template[key] = value
    return template


def _parse(raw: str) -> dict:
    try:
        data = json.loads(raw)
    except ValueError as exc:  # el mensaje trae línea y columna
        raise ValueError(f"body.json inválido: {exc}") from exc
    if not isinstance(data, dict):
        raise ValueError("body.json inválido: debe ser un objeto JSON")
    return data


def project_name(jar: str, kind: str) -> str:
    """Nombre del proyecto a partir del JAR: sin .jar y, en SOA, sin el prefijo sca_."""
    name = jar[:-4] if jar.lower().endswith(".jar") else jar
    if kind == "SOA" and name.lower().startswith("sca_"):
        name = name[4:]
    return name


def _bullets(items: list[str], template: dict) -> str:
    if not items:
        return template["empty"]
    return "\n".join(template["bullet"] + item for item in items)


def _date(iso: str) -> str:
    return iso.replace("T", " ")[:16] if iso else ""


def render(template: dict, release: dict) -> dict:
    """{"subject", "body"} con los marcadores reemplazados por los datos del release."""
    projects = {
        kind: [project_name(j["nombre"], kind) for j in release["jars"] if j["tipo"] == kind]
        for kind in ("OSB", "SOA")
    }
    current_zip = next((p["nombre"] for p in release["packages"] if not p["backup"]), "")
    values = {
        "name": release["name"],
        "description": release["description"],
        "osbs": _bullets(projects["OSB"], template),
        "soas": _bullets(projects["SOA"], template),
        "dvms": _bullets([d["nombre"] for d in release["dvms"]], template),
        "createdAt": _date(release["createdAt"]),
        "releasedAt": _date(release["releasedAt"]),
        "zip": current_zip,
    }

    def fill(text: str) -> str:
        return PLACEHOLDER_RE.sub(lambda m: values.get(m.group(1), m.group(0)), text)

    return {"subject": fill(template["subject"]), "body": fill(template["body"])}


def build(name) -> dict:
    """Correo del release `name` con la plantilla actual de body.json."""
    return render(load_template(), releases.get_release(name))
