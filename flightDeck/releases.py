"""Releases de bnTag: listado, cambio de estado y liberación (lógica pura, sin web).

Cada release vive en <dest.release.dir>/<NOMBRE>/ y su información en
control/release.json (la crea bnTag: name, description, createdAt). Aquí se agregan
campos opcionales: `status` ("en_progreso" por defecto | "liberado" | "finalizado"),
`releasedAt`, `releaseZip` y `finishedAt`. Flujo: en_progreso -> liberado -> finalizado.
"Liberar" genera <release>/Pase_Produccion_<NOMBRE>.zip con las carpetas del release
(menos control/). `ValueError` = error de entrada (el servidor lo muestra al usuario).

Historial: control/historial.jsonl, un evento JSON por línea y solo se agrega (nunca se reescribe),
para que bnTag (instalaciones de JARs) y FlightDeck (liberaciones) escriban sin pisarse.
"""

import getpass
import json
import os
import tempfile
import threading
import zipfile
from contextlib import contextmanager
from datetime import datetime
from pathlib import Path

from .bntag_runner import NAME_RE, read_property

EN_PROGRESO = "en_progreso"
LIBERADO = "liberado"
FINALIZADO = "finalizado"
ESTADOS = (EN_PROGRESO, LIBERADO, FINALIZADO)

ZIP_PREFIX = "Pase_Produccion_"
CONTROL_DIR = "control"  # no entra al zip (comparación sin distinguir mayúsculas)
HISTORY_FILE = "historial.jsonl"
HISTORY_MAX = 100  # eventos más recientes que se devuelven por release

_busy: set[str] = set()
_busy_lock = threading.Lock()


def _root() -> Path:
    value = read_property("dest.release.dir").replace("\\\\", "\\")  # escape estilo .properties
    if not value:
        raise ValueError("dest.release.dir no está configurado en application.properties")
    return Path(value)


def _release_dir(name) -> Path:
    """Carpeta del release `name`, validando el nombre y que quede dentro de dest.release.dir."""
    if not isinstance(name, str) or not NAME_RE.match(name):
        raise ValueError("Nombre de release inválido")
    root = _root().resolve()
    release = (root / name).resolve()
    if release.parent != root or not release.is_dir():
        raise ValueError(f"El release '{name}' no existe")
    return release


def _info_file(release: Path) -> Path:
    return release / CONTROL_DIR / "release.json"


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


def _load_info(release: Path) -> dict:
    """release.json de un release sobre el que se va a escribir (error si falta o es ilegible)."""
    data, _ = _read_info(release)
    if not _info_file(release).is_file():
        raise ValueError(f"El release '{release.name}' no tiene control/release.json")
    if not data:
        raise ValueError(f"control/release.json de '{release.name}' es ilegible; no se modifica")
    return data


def _write_info(release: Path, data: dict) -> None:
    """Escribe release.json de forma atómica (temporal + os.replace), mismo formato que bnTag."""
    target = _info_file(release)
    fd, tmp = tempfile.mkstemp(prefix=".release-", suffix=".tmp", dir=target.parent)
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as fh:
            json.dump(data, fh, ensure_ascii=False, indent=2)
            fh.write("\n")
        os.replace(tmp, target)  # atómico: nunca queda un JSON a medias
    except OSError as exc:
        _unlink_quiet(Path(tmp))
        raise ValueError(f"No se pudo guardar release.json: {exc}") from exc


def _unlink_quiet(path: Path) -> None:
    try:
        path.unlink()
    except OSError:
        pass


def _text(value) -> str:
    return value if isinstance(value, str) else ""


def _status_of(data: dict) -> str:
    status = data.get("status")
    return status if status in ESTADOS else EN_PROGRESO


def _user() -> str:
    try:
        return getpass.getuser()
    except Exception:  # sin variables de usuario en el entorno
        return ""


def _now() -> str:
    return datetime.now().replace(microsecond=0).isoformat()


def _error_count(release: Path, jar: Path) -> int | None:
    """Errores de validación del JAR: líneas de control/<jar sin .jar>.error (None si no hay archivo)."""
    try:
        text = (release / CONTROL_DIR / f"{jar.stem}.error").read_text(encoding="utf-8", errors="replace")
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


def _dvms(release: Path) -> list[dict]:
    """XML de DVM agregados al release (carpeta DVMs/), por nombre."""
    out = []
    try:
        files = sorted((release / "DVMs").iterdir(), key=lambda p: p.name.lower())
    except OSError:
        return out
    for f in files:
        try:
            if not f.is_file():
                continue
            st = f.stat()
        except OSError:
            continue
        out.append({
            "nombre": f.name,
            "tamano": st.st_size,
            "modificado": datetime.fromtimestamp(st.st_mtime).replace(microsecond=0).isoformat(),
        })
    return out


def _packages(release: Path) -> list[dict]:
    """Zips de pase en la raíz del release: el vigente primero y luego los backups (más nuevo primero)."""
    current = f"{ZIP_PREFIX}{release.name}.zip"
    backup_prefix = f"{ZIP_PREFIX}{release.name}_bck"
    out = []
    try:
        files = list(release.iterdir())
    except OSError:
        return out
    for f in files:
        is_backup = f.name.startswith(backup_prefix) and f.name.endswith(".zip")
        if not (f.name == current or is_backup):
            continue
        try:
            if not f.is_file():
                continue
            st = f.stat()
        except OSError:
            continue
        out.append({
            "nombre": f.name,
            "tamano": st.st_size,
            "modificado": datetime.fromtimestamp(st.st_mtime).replace(microsecond=0).isoformat(),
            "backup": is_backup,
            "_mtime": st.st_mtime,
        })
    out.sort(key=lambda p: p["_mtime"], reverse=True)
    out.sort(key=lambda p: p["backup"])  # estable: vigente primero
    for p in out:
        del p["_mtime"]
    return out


def _append_history(release: Path, event: dict) -> None:
    """Agrega un evento a control/historial.jsonl. Un fallo no debe deshacer la operación ya hecha."""
    line = json.dumps({"at": _now(), **event}, ensure_ascii=False) + "\n"
    try:
        path = release / CONTROL_DIR / HISTORY_FILE
        path.parent.mkdir(exist_ok=True)
        with open(path, "a", encoding="utf-8", newline="\n") as fh:
            fh.write(line)
    except OSError:
        pass


def _history(release: Path) -> list[dict]:
    """Eventos del historial, el más reciente primero. Ignora líneas ilegibles y campos con tipo raro."""
    try:
        lines = (release / CONTROL_DIR / HISTORY_FILE).read_text(encoding="utf-8", errors="replace").splitlines()
    except OSError:
        return []
    events = []
    for line in lines:
        try:
            raw = json.loads(line)
        except ValueError:
            continue
        if not isinstance(raw, dict) or not isinstance(raw.get("type"), str):
            continue
        size = raw.get("size")
        events.append({
            "at": _text(raw.get("at")),
            "type": raw["type"],
            "user": _text(raw.get("user")),
            "target": _text(raw.get("target")),
            "project": _text(raw.get("project")),
            "jar": _text(raw.get("jar")),
            "size": size if isinstance(size, int) and not isinstance(size, bool) else None,
            "sha256": _text(raw.get("sha256")),
            "zip": _text(raw.get("zip")),
            "backup": _text(raw.get("backup")),
        })
    events.reverse()
    return events[:HISTORY_MAX]


def _describe(folder: Path) -> dict:
    """Información de un release para la pantalla (y para armar su correo)."""
    data, aviso = _read_info(folder)
    return {
        "name": folder.name,
        "description": _text(data.get("description")),
        "createdAt": _text(data.get("createdAt")),
        "status": _status_of(data),
        "releasedAt": _text(data.get("releasedAt")),
        "finishedAt": _text(data.get("finishedAt")),
        "jars": _jars(folder),
        "dvms": _dvms(folder),
        "packages": _packages(folder),
        "history": _history(folder),
        "warning": aviso,
    }


def get_release(name) -> dict:
    """Información de un solo release (mismos campos que cada elemento de list_releases)."""
    return _describe(_release_dir(name))


def list_releases() -> dict:
    """{"dir": ruta, "releases": [...]} con el más reciente primero."""
    root = _root()
    releases = []
    try:
        folders = [p for p in root.iterdir() if p.is_dir() and NAME_RE.match(p.name) and not p.name.startswith(".")]
    except OSError as exc:
        raise ValueError(f"No se pudo leer {root}: {exc}") from exc
    for folder in folders:
        releases.append(_describe(folder))
    # Más reciente primero; sin fecha al final (orden estable por nombre).
    releases.sort(key=lambda r: r["name"].lower())
    releases.sort(key=lambda r: r["createdAt"], reverse=True)
    return {"dir": str(root), "releases": releases}


def set_status(name, status) -> dict:
    """Finaliza (solo desde liberado) o reabre un release y lo persiste en control/release.json."""
    if status not in (EN_PROGRESO, FINALIZADO):
        raise ValueError("Estado inválido (en_progreso o finalizado); para liberar usa «Liberar»")
    release = _release_dir(name)
    data = _load_info(release)
    if status == FINALIZADO and _status_of(data) != LIBERADO:
        raise ValueError("Solo se puede finalizar un release liberado")

    data["status"] = status
    if status == FINALIZADO:
        data["finishedAt"] = _now()
    else:  # reabrir: se limpian las marcas de liberación y cierre (los zips en disco no se tocan)
        for key in ("finishedAt", "releasedAt", "releaseZip"):
            data.pop(key, None)
    _write_info(release, data)
    return {
        "name": release.name,
        "status": status,
        "releasedAt": _text(data.get("releasedAt")),
        "finishedAt": _text(data.get("finishedAt")),
    }


# --- Liberar ---------------------------------------------------------------------
@contextmanager
def _liberando(name: str):
    """Evita dos liberaciones simultáneas del mismo release."""
    with _busy_lock:
        if name in _busy:
            raise ValueError(f"El release '{name}' ya se está liberando")
        _busy.add(name)
    try:
        yield
    finally:
        with _busy_lock:
            _busy.discard(name)


def _backup_path(final: Path) -> Path:
    """<zip>_bck<AAAAMMDD_HHMMSS>.zip (sin ':'), con sufijo -2, -3… si ya existe."""
    base = f"{final.stem}_bck{datetime.now().strftime('%Y%m%d_%H%M%S')}"
    candidate = final.with_name(base + ".zip")
    n = 2
    while candidate.exists():
        candidate = final.with_name(f"{base}-{n}.zip")
        n += 1
    return candidate


def _build_zip(target: Path, release: Path, folders: list[Path]) -> None:
    """Zip con las carpetas dadas (recursivo, rutas relativas al release, carpetas vacías incluidas)."""
    # strict_timestamps=False: tolera archivos con fecha anterior a 1980 en vez de fallar.
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED, strict_timestamps=False) as zf:
        for folder in folders:
            zf.write(folder, folder.relative_to(release).as_posix())
            for dirpath, dirnames, filenames in os.walk(folder):
                base = Path(dirpath)
                dirnames.sort(key=str.lower)
                for d in list(dirnames):
                    path = base / d
                    if path.is_symlink():
                        dirnames.remove(d)  # no se recorre ni se incluye
                    else:
                        zf.write(path, path.relative_to(release).as_posix())
                for f in sorted(filenames, key=str.lower):
                    path = base / f
                    if path.is_file() and not path.is_symlink():
                        zf.write(path, path.relative_to(release).as_posix())


def liberar(name) -> dict:
    """Genera Pase_Produccion_<name>.zip (sin control/) y marca el release como liberado.

    Si ya existía el zip, pasa a Pase_Produccion_<name>_bck<fecha>.zip. Si algo falla, el zip
    vigente y el estado quedan como estaban.
    """
    release = _release_dir(name)
    with _liberando(release.name):
        data = _load_info(release)
        if _status_of(data) == FINALIZADO:
            raise ValueError("El release está finalizado; reábrelo antes de liberarlo")
        try:
            folders = sorted(
                (p for p in release.iterdir()
                 if p.is_dir() and not p.is_symlink() and p.name.lower() != CONTROL_DIR),
                key=lambda p: p.name.lower(),
            )
        except OSError as exc:
            raise ValueError(f"No se pudo leer la carpeta del release: {exc}") from exc
        if not folders:
            raise ValueError("El release no tiene carpetas para incluir en el pase (solo control)")

        final = release / f"{ZIP_PREFIX}{release.name}.zip"
        tmp = release / f".{ZIP_PREFIX}{release.name}.tmp"
        backup: Path | None = None
        try:
            _build_zip(tmp, release, folders)
            if final.exists():
                backup = _backup_path(final)
                os.replace(final, backup)
            os.replace(tmp, final)
        except (OSError, zipfile.BadZipFile) as exc:
            if backup is not None and not final.exists():  # deshacer el backup: queda el zip vigente
                try:
                    os.replace(backup, final)
                except OSError:
                    pass
            raise ValueError(f"No se pudo generar el zip: {exc}") from exc
        finally:
            _unlink_quiet(tmp)  # si todo salió bien ya no existe

        released_at = _now()
        data.update({"status": LIBERADO, "releasedAt": released_at, "releaseZip": final.name})
        data.pop("finishedAt", None)
        _write_info(release, data)
        _append_history(release, {
            "type": "liberacion",
            "user": _user(),
            "zip": final.name,
            "size": final.stat().st_size,
            "backup": backup.name if backup else "",
        })
        return {
            "name": release.name,
            "status": LIBERADO,
            "releasedAt": released_at,
            "zip": final.name,
            "backup": backup.name if backup else "",
        }
