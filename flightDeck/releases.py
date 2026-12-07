"""Releases de bnTag: listado y cambio de estado (lógica pura, sin web).

Cada release vive en <dest.release.dir>/<NOMBRE>/ y su información en
control/release.json (la crea bnTag: name, description, createdAt). Aquí se agregan
dos campos opcionales: `status` ("en_progreso" por defecto | "finalizado") y
`finishedAt`. `ValueError` = error de entrada (el servidor lo muestra al usuario).
"""

import json
import os
import tempfile
from datetime import datetime
from pathlib import Path

from .bntag_runner import NAME_RE, read_property

EN_PROGRESO = "en_progreso"
FINALIZADO = "finalizado"
ESTADOS = (EN_PROGRESO, FINALIZADO)


def _root() -> Path:
    value = read_property("dest.release.dir").replace("\\\\", "\\")  # escape estilo .properties
    if not value:
        raise ValueError("dest.release.dir no está configurado en application.properties")
    return Path(value)


def _info_file(release: Path) -> Path:
    return release / "control" / "release.json"


def _read_info(release: Path) -> tuple[dict, str]:
    """(datos, aviso). Tolera archivo ausente o corrupto devolviendo {} y un aviso."""
    try:
        data = json.loads(_info_file(release).read_text(encoding="utf-8"))
    except FileNotFoundError:
        return {}, "Sin control/release.json"
    except (OSError, ValueError):
        return {}, "control/release.json ilegible"
    if not isinstance(data, dict):
        return {}, "control/release.json inválido"
    return data, ""


def _text(value) -> str:
    return value if isinstance(value, str) else ""


def _error_count(release: Path, jar: Path) -> int | None:
    """Errores de validación del JAR: líneas de control/<jar sin .jar>.error (None si no hay archivo)."""
    try:
        text = (release / "control" / f"{jar.stem}.error").read_text(encoding="utf-8", errors="replace")
    except OSError:
        return None
    return len([ln for ln in text.splitlines() if ln.strip()])


def _jars(release: Path) -> list[dict]:
    """JARs instalados en JARs/OSB y JARs/SOA con tamaño (bytes), fecha y errores de validación."""
    out = []
    for kind in ("OSB", "SOA"):
        try:
            files = sorted((release / "JARs" / kind).iterdir(), key=lambda p: p.name.lower())
        except OSError:
            continue
        for f in files:
            try:
                if not f.is_file():
                    continue
                st = f.stat()
            except OSError:
                continue
            out.append({
                "tipo": kind,
                "nombre": f.name,
                "tamano": st.st_size,
                "modificado": datetime.fromtimestamp(st.st_mtime).replace(microsecond=0).isoformat(),
                "errores": _error_count(release, f),
            })
    return out


def list_releases() -> dict:
    """{"dir": ruta, "releases": [...]} con el más reciente primero."""
    root = _root()
    releases = []
    try:
        folders = [p for p in root.iterdir() if p.is_dir() and NAME_RE.match(p.name) and not p.name.startswith(".")]
    except OSError as exc:
        raise ValueError(f"No se pudo leer {root}: {exc}") from exc
    for folder in folders:
        data, aviso = _read_info(folder)
        status = data.get("status")
        releases.append({
            "name": folder.name,
            "description": _text(data.get("description")),
            "createdAt": _text(data.get("createdAt")),
            "status": status if status in ESTADOS else EN_PROGRESO,
            "finishedAt": _text(data.get("finishedAt")),
            "jars": _jars(folder),
            "warning": aviso,
        })
    # Más reciente primero; sin fecha al final (orden estable por nombre).
    releases.sort(key=lambda r: r["name"].lower())
    releases.sort(key=lambda r: r["createdAt"], reverse=True)
    return {"dir": str(root), "releases": releases}


def set_status(name, status) -> dict:
    """Cambia el estado de un release y lo persiste en control/release.json."""
    if not isinstance(name, str) or not NAME_RE.match(name):
        raise ValueError("Nombre de release inválido")
    if status not in ESTADOS:
        raise ValueError("Estado inválido (en_progreso o finalizado)")
    root = _root().resolve()
    release = (root / name).resolve()
    if release.parent != root or not release.is_dir():
        raise ValueError(f"El release '{name}' no existe")
    data, _ = _read_info(release)
    if not _info_file(release).is_file():
        raise ValueError(f"El release '{name}' no tiene control/release.json")
    if not data:
        raise ValueError(f"control/release.json de '{name}' es ilegible; no se modifica")

    data["status"] = status
    if status == FINALIZADO:
        data["finishedAt"] = datetime.now().replace(microsecond=0).isoformat()
    else:
        data.pop("finishedAt", None)

    target = _info_file(release)
    fd, tmp = tempfile.mkstemp(prefix=".release-", suffix=".tmp", dir=target.parent)
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as fh:
            json.dump(data, fh, ensure_ascii=False, indent=2)
            fh.write("\n")
        os.replace(tmp, target)  # atómico: nunca queda un JSON a medias
    except OSError as exc:
        try:
            os.unlink(tmp)
        except OSError:
            pass
        raise ValueError(f"No se pudo guardar release.json: {exc}") from exc
    return {"name": name, "status": data["status"], "finishedAt": _text(data.get("finishedAt"))}
