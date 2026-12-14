"""Ejecuta bnTag replicando la lógica de bnTag/installBN.sh (sin bash ni envsubst).

Asume que config/application.properties ya existe y que classpath.txt es fijo.
"""

import os
import queue
import re
import shlex
import shutil
import subprocess
import threading
import uuid
from pathlib import Path
from string import Template

JAR_NAME = "installbn-1.0.0.jar"
TMP_DIR = "C:/Temp/osbinstance"  # mismo valor que el rm -rf de installBN.sh
NAME_RE = re.compile(r"^[A-Za-z0-9_.-]+$")
DVM_AREA_RE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9 _.-]{0,59}$")
DESCRIPTION_MAX = 200
DVM_COMPLEXITIES =("Simple", "Complex", "Ramificado")

STEPS_SOA = ["LoadContext", "UploadFileStep", "ImportStep", "SizingStep", "ReleaseStep", "ValidationStep"]
STEPS_SOA_CREATE = ["LoadContext", "CreateSOAStep"]
STEPS_OSB_CREATE = ["LoadContext", "CheckDVMStep", "UploadFileStep", "ImportStep", "CreateOSBStep"]
# Crear un OSB como parte de una HU: se verifica el release al inicio y al final se copia el XML de DVM a DVMs/.
STEPS_OSB_CREATE_RELEASE = ["LoadContext", "CheckReleaseStep", "CheckDVMStep", "UploadFileStep", "ImportStep",
                            "CreateOSBStep", "ReleaseDvmStep"]
STEPS_OSB = ["LoadContext", "GitStatusStep", "OSBCompile", "UploadFileStep", "ImportStep", "SizingStep", "ReleaseStep",
             "ValidationStep"]
STEPS_RELEASE = ["LoadContext", "ReleaseStep"]

RE_RUNNING = re.compile(r"^(?:\w+: )?Ejecutando: (\S+)\s*$")
RE_RESULT = re.compile(r"^(?:\w+: )?(\S+) -> (SUCCESS|FAILED|SKIPPED)\s*:?\s*(.*)$")
RE_STOPPED = re.compile(r"^(?:\w+: )?Pipeline detenido en: (\S+)\s*$")


class RunError(Exception):
    """Error de validación o de entorno antes de lanzar bnTag."""


def bntag_home() -> Path:
    env = os.environ.get("BNTAG_HOME")
    if env:
        return Path(env)
    return Path(__file__).resolve().parent.parent / "bnTag"


def _expand(text: str) -> str:
    # Equivale a envsubst: sustituye $VAR con el ambiente; lo no definido queda vacío.
    return Template(text).substitute(_EnvDefault())


class _EnvDefault(dict):
    def __missing__(self, key):
        return os.environ.get(key, "")


def environment_status() -> dict:
    home = bntag_home()
    return {
        "bntag_home": str(home),
        "properties": (home / "config" / "application.properties").is_file(),
        "jar": (home / "target" / JAR_NAME).is_file(),
        "java": shutil.which("java") is not None,
        "oracle_home": bool(os.environ.get("ORACLE_HOME")),
        "busy": current_job() is not None,
    }


def read_property(key: str) -> str:
    """Valor de `key` en config/application.properties ('' si no existe o no se puede leer)."""
    props = bntag_home() / "config" / "application.properties"
    try:
        for line in props.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if not line or line[0] in "#!" or "=" not in line:
                continue
            k, value = line.split("=", 1)
            if k.strip() == key:
                return value.strip()
    except OSError:
        pass
    return ""


def list_projects(kind: str) -> list[str]:
    """Nombres de las carpetas de proyecto en osb.dir / soa.dir (para autocompletar)."""
    if kind not in ("osb", "soa"):
        raise RunError("kind debe ser 'osb' o 'soa'")
    value = read_property(f"{kind}.dir").replace("\\\\", "\\")  # escape estilo .properties
    if not value:
        return []
    root = Path(value)
    try:
        names = [p.name for p in root.iterdir() if p.is_dir() and NAME_RE.match(p.name) and not p.name.startswith(".")]
    except OSError:
        return []
    return sorted(names, key=str.lower)


def _release_exists(release: str) -> bool | None:
    """¿Existe <dest.release.dir>/<release>/control/release.json? None si dest.release.dir no está configurado."""
    root = read_property("dest.release.dir").replace("\\\\", "\\")
    if not root:
        return None
    return (Path(root) / release / "control" / "release.json").is_file()


def validate_request(req: dict) -> tuple[list[str], list[str]]:
    """Valida la petición y devuelve (args de bnTag, pasos esperados)."""
    target = req.get("target")
    name = req.get("name")
    if target not in ("osb", "soa", "release"):
        raise RunError("target debe ser 'osb', 'soa' o 'release'")
    if not isinstance(name, str) or not NAME_RE.match(name):
        raise RunError("Nombre inválido: solo letras, números, '_', '-' y '.'")

    # Crear solo el release: bnTag --release <nombre> (sin -osb/-soa).
    if target == "release":
        description = req.get("description")
        if not isinstance(description, str) or not description.strip():
            raise RunError("Falta la descripción del release")
        description = description.strip()
        if len(description) > DESCRIPTION_MAX or any(ord(c) < 32 for c in description):
            raise RunError(f"Descripción inválida: una sola línea, máx. {DESCRIPTION_MAX} caracteres")
        return ["--release", name, "--description", description], list(STEPS_RELEASE)

    # Release opcional al instalar (mismo patrón de nombre que el resto).
    release = req.get("release") or ""
    if not isinstance(release, str) or (release and not NAME_RE.match(release)):
        raise RunError("Release inválido: solo letras, números, '_', '-' y '.'")

    flags = {}
    for key in ("project", "skipCompile", "skipImport", "create", "rest"):
        value = req.get(key, False)
        if not isinstance(value, bool):
            raise RunError(f"'{key}' debe ser booleano")
        flags[key] = value

    if target == "soa":
        if release and flags["create"]:
            raise RunError("--release con --create solo aplica a OSB")
        if flags["skipCompile"] or flags["project"]:
            raise RunError("--skipCompile y --project solo aplican a OSB")
        if flags["rest"] and not flags["create"]:
            raise RunError("--rest requiere --create")
        if flags["create"]:
            if flags["skipImport"]:
                raise RunError("--create no se combina con --skipImport")
            args = ["-soa", name, "--create"]
            if flags["rest"]:
                args.append("--rest")
            return args, list(STEPS_SOA_CREATE)
        args = ["-soa", name]
        if flags["skipImport"]:
            args.append("--skipImport")
        if release:
            args += ["--release", release]
        return args, list(STEPS_SOA)

    if flags["rest"] and not flags["create"]:
        raise RunError("--rest requiere --create")
    if req.get("dvmArea") and not flags["create"]:
        raise RunError("El área de DVM solo aplica con --create")
    if flags["create"]:
        if flags["project"] or flags["skipCompile"] or flags["skipImport"]:
            raise RunError("--create no se combina con --project, --skipCompile ni --skipImport")
        args = ["-osb", name, "--create"]
        if flags["rest"]:
            args.append("--rest")
        area = req.get("dvmArea") or ""
        complexity = req.get("dvmComplexity") or "simple"
        if not isinstance(area, str) or (area and not DVM_AREA_RE.match(area)):
            raise RunError("Área de aplicación inválida: letras, números, espacios, '_', '-' y '.' (máx. 60)")
        if complexity not in DVM_COMPLEXITIES:
            raise RunError("Complejidad inválida: simple, complex o ramificado")
        if area:
            args += ["--dvmArea", area, "--dvmComplexity", complexity]
        if release:
            # HU: el XML de DVM generado se copia a DVMs/ del release, que debe existir antes de crear nada.
            if not area:
                raise RunError("Para agregar el OSB a una HU indica el área de aplicación (genera el XML de DVM)")
            if _release_exists(release) is False:
                raise RunError(f"El release {release} no existe; créalo primero en la vista «Nuevo release»")
            args += ["--release", release]
            return args, list(STEPS_OSB_CREATE_RELEASE)
        return args, list(STEPS_OSB_CREATE)

    args = ["-osb", name]
    for key in ("project", "skipCompile", "skipImport"):
        if flags[key]:
            args.append("--" + key)
    if release:
        args += ["--release", release]
    return args, list(STEPS_OSB)


def build_command(args: list[str]) -> tuple[list[str], Path, bool]:
    """Arma el comando java como installBN.sh. Devuelve (comando, cwd, limpiar_tmp)."""
    home = bntag_home()
    if not (home / "config" / "application.properties").is_file():
        raise RunError(f"No existe {home / 'config' / 'application.properties'}")
    jar = home / "target" / JAR_NAME
    if not jar.is_file():
        raise RunError(f"No existe {jar}. Compila bnTag con 'mvn package'.")
    java = shutil.which("java")
    if java is None:
        raise RunError("No se encontró 'java' en el PATH")

    needs_oracle = "-osb" in args and "--skipCompile" not in args
    # java_opts.txt usa $ORACLE_HOME siempre (igual que installBN.sh).
    if not os.environ.get("ORACLE_HOME"):
        raise RunError("Falta la variable de ambiente ORACLE_HOME")

    opts_raw = (home / "java_opts.txt").read_text(encoding="utf-8")
    java_opts = shlex.split(_expand(opts_raw).replace("\\", "/"))

    if needs_oracle:
        cp_raw = (home / "classpath.txt").read_text(encoding="utf-8").strip()
        # Se divide en crudo: cada entrada empieza con $ORACLE_HOME, así los ':' de 'C:' no estorban.
        entries = [_expand(e).replace("\\", "/") for e in cp_raw.split(":") if e]
        extra_cp = os.pathsep.join(entries)
    else:
        extra_cp = "."

    classpath = os.pathsep.join([f"target/{JAR_NAME}", extra_cp])
    cmd = [java, *java_opts, "-cp", classpath, "com.soin.App", *args]
    # Crear un OSB/SOA no compila: no hace falta limpiar C:/Temp/osbinstance (y es su java.io.tmpdir).
    return cmd, home, needs_oracle and "--create" not in args


class Job:
    def __init__(self, args: list[str], steps: list[str]):
        self.id = uuid.uuid4().hex[:12]
        self.args = args
        self.steps = steps
        self.events: list[dict] = []
        self.cond = threading.Condition()
        self.proc: subprocess.Popen | None = None
        self.exit_code: int | None = None
        self.finished = False

    def emit(self, event: dict) -> None:
        with self.cond:
            self.events.append(event)
            self.cond.notify_all()

    def start(self, cmd: list[str], cwd: Path, clean_tmp: bool) -> None:
        if clean_tmp:
            shutil.rmtree(TMP_DIR, ignore_errors=True)
        self.proc = subprocess.Popen(
            cmd,
            cwd=str(cwd),
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
            stdin=subprocess.DEVNULL,
        )
        threading.Thread(target=self._read, daemon=True).start()

    def _read(self) -> None:
        assert self.proc and self.proc.stdout
        for raw in iter(self.proc.stdout.readline, b""):
            line = raw.decode("utf-8", errors="replace").rstrip("\r\n")
            self.emit({"type": "log", "line": line})
            self._parse(line)
        self.exit_code = self.proc.wait()
        with self.cond:
            self.finished = True
            self.events.append({"type": "done", "exit_code": self.exit_code})
            self.cond.notify_all()

    def _parse(self, line: str) -> None:
        m = RE_RUNNING.match(line)
        if m:
            self.emit({"type": "step", "name": m.group(1), "status": "RUNNING", "msg": ""})
            return
        m = RE_RESULT.match(line)
        if m:
            self.emit({"type": "step", "name": m.group(1), "status": m.group(2), "msg": m.group(3)})
            return
        m = RE_STOPPED.match(line)
        if m:
            self.emit({"type": "stopped", "name": m.group(1)})

    def cancel(self) -> None:
        if self.proc and self.proc.poll() is None:
            # /T mata también los procesos hijos
            subprocess.run(
                ["taskkill", "/T", "/F", "/PID", str(self.proc.pid)],
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )
            self.emit({"type": "log", "line": "ERROR: ejecución cancelada por el usuario"})

    def wait_events(self, index: int, timeout: float = 15.0) -> tuple[list[dict], bool]:
        """Devuelve (eventos desde index, terminó). Bloquea hasta timeout si no hay nuevos."""
        with self.cond:
            if index >= len(self.events) and not self.finished:
                self.cond.wait(timeout)
            return self.events[index:], self.finished


_jobs: dict[str, Job] = {}
_lock = threading.Lock()


def current_job() -> Job | None:
    with _lock:
        for job in _jobs.values():
            if not job.finished:
                return job
    return None


def get_job(job_id: str) -> Job | None:
    with _lock:
        return _jobs.get(job_id)


def start_job(req: dict) -> Job:
    args, steps = validate_request(req)
    cmd, cwd, clean_tmp = build_command(args)
    with _lock:
        if any(not j.finished for j in _jobs.values()):
            raise RunError("busy")
        job = Job(args, steps)
        _jobs[job.id] = job
    try:
        job.start(cmd, cwd, clean_tmp)
    except OSError as exc:
        job.finished = True
        raise RunError(f"No se pudo lanzar java: {exc}") from exc
    return job
