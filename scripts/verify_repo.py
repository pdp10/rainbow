#!/usr/bin/env python3
"""Consolidated repository verification checks shared by pre-commit and GitHub Actions CI.

Usage:
    python3 scripts/verify_repo.py --all
    python3 scripts/verify_repo.py --java-imports --java-hygiene --python --format --schemas
"""

import argparse
import glob
import json
import py_compile
import re
import sys
from pathlib import Path
from typing import Any

REPO_ROOT = Path(__file__).resolve().parents[1]

JAVA_IMPORT_RE = re.compile(r"^import\s+(?:static\s+)?([\w.]+)\.(\w+)\s*;", re.M)
JAVA_TOKEN_RE = re.compile(
    r'"""[\s\S]*?"""|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])*\'|/\*[\s\S]*?\*/|//[^\n]*'
)


def _strip_java_non_code(source: str) -> str:
    """Single-pass lexical stripper removing comments and string literals (preserving Javadoc refs)."""
    def _replace(match: re.Match[str]) -> str:
        tok = match.group(0)
        if tok.startswith("/**"):
            # Preserve Javadoc comments since @link / @see legitimately reference imported types.
            return tok
        if tok.startswith(('"', "'")):
            return '""'
        return " "

    return JAVA_TOKEN_RE.sub(_replace, source)


def check_java_imports() -> list[str]:
    """Fail if any Java file under src/main/java or src/test/java has unused explicit imports."""
    errors: list[str] = []
    for java_file in sorted((REPO_ROOT / "src").rglob("*.java")):
        text = java_file.read_text(encoding="utf-8")
        body_without_imports = re.sub(r"^import\s+[^;]+;\s*$", "", text, flags=re.M)
        code = _strip_java_non_code(body_without_imports)
        rel = java_file.relative_to(REPO_ROOT)
        for match in JAVA_IMPORT_RE.finditer(text):
            symbol = match.group(2)
            if not re.search(rf"\b{re.escape(symbol)}\b", code):
                line_no = text[: match.start()].count("\n") + 1
                errors.append(f"{rel}:{line_no}: unused import '{match.group(0).strip()}'")
    return errors


def check_java_hygiene() -> list[str]:
    """Enforce Rainbow's 13-package acyclic DAG and Java coding hygiene rules."""
    errors: list[str] = []
    main_root = REPO_ROOT / "src" / "main" / "java"
    for java_file in sorted(main_root.rglob("*.java")):
        rel = java_file.relative_to(REPO_ROOT)
        rel_str = rel.as_posix()
        text = java_file.read_text(encoding="utf-8")
        code = _strip_java_non_code(text)

        # 1. GPLv3 license header enforcement across src/main/java
        header_window = "\n".join(text.splitlines()[:25])
        if "GNU General Public License" not in header_window:
            errors.append(f"{rel}: missing GNU General Public License (GPLv3) header")

        # 2. Acyclic 13-package DAG guards
        if "/org/rainbow/fx/" not in rel_str and re.search(r"^import\s+javafx\.", text, re.M):
            errors.append(f"{rel}: JavaFX import forbidden outside org.rainbow.fx.*")
        if "/org/rainbow/scheduler/" in rel_str:
            for forbidden in ("org.rainbow.language", "org.rainbow.simulation", "org.rainbow.io", "org.rainbow.fx"):
                if re.search(rf"^import\s+{re.escape(forbidden)}\b", text, re.M):
                    errors.append(f"{rel}: DAG violation (scheduler must not import {forbidden})")
        if "/org/rainbow/simulation/" in rel_str:
            for forbidden in ("org.rainbow.io", "org.rainbow.fx", "org.rainbow.language"):
                if re.search(rf"^import\s+{re.escape(forbidden)}\b", text, re.M):
                    errors.append(f"{rel}: DAG violation (simulation must not import {forbidden})")
        if "/org/rainbow/data/" in rel_str:
            forbidden_data = (
                "org.rainbow.scheduler",
                "org.rainbow.simulation",
                "org.rainbow.io",
                "org.rainbow.fx",
                "org.rainbow.language",
            )
            for forbidden in forbidden_data:
                if re.search(rf"^import\s+{re.escape(forbidden)}\b", text, re.M):
                    errors.append(f"{rel}: DAG violation (data must not import {forbidden})")
        if "/org/rainbow/config/" in rel_str:
            forbidden_config = (
                "org.rainbow.scheduler",
                "org.rainbow.simulation",
                "org.rainbow.io",
                "org.rainbow.fx",
                "org.rainbow.data",
            )
            for forbidden in forbidden_config:
                if re.search(rf"^import\s+{re.escape(forbidden)}\b", text, re.M):
                    errors.append(f"{rel}: DAG violation (config must not import {forbidden})")

        # 3. Locale-safe case conversions
        for match in re.finditer(r"\.to(?:Lower|Upper)Case\(\s*\)", code):
            line_no = code[: match.start()].count("\n") + 1
            errors.append(f"{rel}:{line_no}: locale-sensitive {match.group(0)} (pass Locale.ROOT)")

        # 4. No printStackTrace or stray System.out/err outside CLI entrypoints
        if re.search(r"\.printStackTrace\s*\(", code):
            errors.append(f"{rel}: avoid printStackTrace(); use System.Logger")
        if java_file.name not in ("RainbowCli.java", "Rainbow.java"):
            if re.search(r"\bSystem\.(?:out|err)\.", code):
                errors.append(f"{rel}: avoid System.out/err in library/UI code; use System.Logger")

        # 5. Dependency Inversion guard: scheduler kernels must not instanceof concrete policies
        if java_file.name in (
            "Scheduler.java",
            "RainbowScheduler.java",
            "RainbowSmpScheduler.java",
            "RainbowSRPScheduler.java",
            "RainbowICPPScheduler.java",
            "RainbowPIScheduler.java",
            "RainbowWindowsAutoBoostScheduler.java",
            "RainbowNPCSScheduler.java",
        ):
            allowed_instanceof = {"Preemptive", "TimeSharing", "PreemptiveResource", "NoPreemptiveResource"}
            for match in re.finditer(r"\binstanceof\s+([A-Z]\w*)", code):
                target = match.group(1)
                if target not in allowed_instanceof:
                    line_no = code[: match.start()].count("\n") + 1
                    errors.append(
                        f"{rel}:{line_no}: DIP violation — scheduler kernel must not instanceof '{target}'"
                    )

    # 6. Single-type-per-file invariant (no top-level or nested sibling classes/enums/records)
    java_type_re = re.compile(r"\b(?:class|interface|enum|record)\s+([A-Z]\w*)\b")
    for java_file in sorted((REPO_ROOT / "src").rglob("*.java")):
        rel = java_file.relative_to(REPO_ROOT)
        clean_code = re.sub(r"\.class\b", "", _strip_java_non_code(java_file.read_text(encoding="utf-8")))
        declared_types = java_type_re.findall(clean_code)
        if len(declared_types) > 1:
            errors.append(
                f"{rel}: declares {len(declared_types)} types ({', '.join(declared_types)}); "
                "each Java file must declare at most 1 class/interface/enum/record"
            )

    # 7. GPLv3 license header enforcement across src/test/java
    test_root = REPO_ROOT / "src" / "test" / "java"
    for java_file in sorted(test_root.rglob("*.java")):
        rel = java_file.relative_to(REPO_ROOT)
        header_window = "\n".join(java_file.read_text(encoding="utf-8").splitlines()[:25])
        if "GNU General Public License" not in header_window:
            errors.append(f"{rel}: missing GNU General Public License (GPLv3) header")

    return errors


def check_python() -> list[str]:
    """Validate Python 3.13+ syntax and modern stdlib typing imports."""
    errors: list[str] = []
    deprecated_typing = re.compile(
        r"^from\s+typing\s+import\b[^\n]*\b(?:Iterable|Mapping|Sequence|Callable|MutableMapping)\b",
        re.M,
    )
    py_files = [
        p
        for root in (REPO_ROOT / "python", REPO_ROOT / "scripts")
        if root.is_dir()
        for p in sorted(root.rglob("*.py"))
        if "__pycache__" not in p.parts
    ]
    py_class_re = re.compile(r"^\s*class\s+([A-Za-z_]\w*)\b", re.M)
    for py_file in py_files:
        rel = py_file.relative_to(REPO_ROOT)
        try:
            py_compile.compile(str(py_file), doraise=True)
        except py_compile.PyCompileError as exc:
            errors.append(f"{rel}: syntax error: {exc}")
            continue
        text = py_file.read_text(encoding="utf-8")
        if deprecated_typing.search(text):
            errors.append(f"{rel}: import ABCs from collections.abc instead of typing")
        declared_classes = py_class_re.findall(text)
        if len(declared_classes) > 1:
            errors.append(
                f"{rel}: declares {len(declared_classes)} classes ({', '.join(declared_classes)}); "
                "each Python file must declare at most 1 class"
            )
    return errors


def check_formatting() -> list[str]:
    """Check core .editorconfig formatting rules (LF endings, final newline, no trailing spaces)."""
    errors: list[str] = []
    scan_exts = {".java", ".py", ".yaml", ".yml", ".json", ".xml", ".css", ".sh"}
    skip_dirs = {".git", "target", "__pycache__", ".mvn"}
    for path in sorted(REPO_ROOT.rglob("*")):
        if not path.is_file() or any(part in skip_dirs for part in path.parts):
            continue
        if path.suffix not in scan_exts:
            continue
        rel = path.relative_to(REPO_ROOT)
        raw = path.read_bytes()
        if b"\r\n" in raw:
            errors.append(f"{rel}: uses CRLF line endings (expected LF)")
        if raw and not raw.endswith(b"\n"):
            errors.append(f"{rel}: missing trailing newline at EOF")
        try:
            text = raw.decode("utf-8")
        except UnicodeDecodeError as exc:
            errors.append(f"{rel}: invalid UTF-8: {exc}")
            continue
        for idx, line in enumerate(text.splitlines(), 1):
            if line.endswith((" ", "\t")):
                errors.append(f"{rel}:{idx}: trailing whitespace")
                break
    return errors


def check_schemas() -> list[str]:
    """Validate YAML configurations, language bundles, examples, and Language.java key parity."""
    try:
        import jsonschema
        import yaml
    except ImportError as exc:
        return [
            f"Missing schema validation dependency ({exc}). "
            "Install with: python3 -m pip install pyyaml jsonschema"
        ]

    errors: list[str] = []

    def _load_json(rel: str) -> dict[str, Any]:
        loaded: dict[str, Any] = json.loads((REPO_ROOT / rel).read_text(encoding="utf-8"))
        return loaded

    def _validate(rel: str, schema: dict[str, Any]) -> dict[str, Any] | None:
        try:
            data: Any = yaml.safe_load((REPO_ROOT / rel).read_text(encoding="utf-8"))
            jsonschema.validate(data, schema)
            return data if isinstance(data, dict) else None
        except Exception as exc:
            errors.append(f"{rel}: schema validation failed: {exc}")
            return None

    sys_schema = _load_json("schemas/rainbow-system-config.schema.json")
    names_schema = _load_json("schemas/rainbow-language-names.schema.json")
    lang_schema = _load_json("schemas/rainbow-language.schema.json")
    cfg_schema = _load_json("schemas/rainbow-configuration.schema.json")

    _validate("config/config.yaml", sys_schema)
    _validate("language/languageNames.yaml", names_schema)

    lang_files = sorted(
        p for p in glob.glob(str(REPO_ROOT / "language" / "*.yaml")) if not p.endswith("languageNames.yaml")
    )
    if len(lang_files) != 27:
        errors.append(f"Expected 27 language bundles, found {len(lang_files)}")
    for lf in lang_files:
        rel = str(Path(lf).relative_to(REPO_ROOT))
        _validate(rel, lang_schema)

    example_files = sorted(glob.glob(str(REPO_ROOT / "examples" / "*.yaml")))
    if len(example_files) < 91:
        errors.append(f"Expected at least 91 example scenarios, found {len(example_files)}")
    for ef in example_files:
        rel = str(Path(ef).relative_to(REPO_ROOT))
        _validate(rel, cfg_schema)

    # Strict i18n key parity between Language.java, rainbow-language.schema.json, and src/main/java
    lang_java = (REPO_ROOT / "src/main/java/org/rainbow/language/Language.java").read_text(encoding="utf-8")
    default_keys = set(re.findall(r'words\.put\("([^"]+)"', lang_java))
    getters = dict(
        re.findall(r'public static String (get\w+)\(\)\s*\{\s*return word\("([^"]+)"\);\s*\}', lang_java)
    )
    schema_req = set(lang_schema["properties"]["words"]["required"])
    schema_props = set(lang_schema["properties"]["words"]["properties"].keys())

    if default_keys != schema_req or schema_req != schema_props or default_keys != set(getters.values()):
        errors.append(
            "Language.java / rainbow-language.schema.json key mismatch: "
            f"defaults={len(default_keys)}, getters={len(getters)}, "
            f"schema_req={len(schema_req)}, schema_props={len(schema_props)}"
        )

    used_getters: set[str] = set()
    for jf in (REPO_ROOT / "src/main/java").rglob("*.java"):
        if jf.name == "Language.java":
            continue
        used_getters.update(re.findall(r"Language(?:\.|::)(get\w+)", jf.read_text(encoding="utf-8")))
    unused_getters = sorted(set(getters.keys()) - used_getters)
    if unused_getters:
        errors.append(f"Obsolete unused Language getters in src/main/java: {', '.join(unused_getters)}")

    return errors


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Rainbow repository quality and schema verification.")
    parser.add_argument("--all", action="store_true", help="Run all repository checks")
    parser.add_argument("--java-imports", action="store_true", help="Check unused Java imports")
    parser.add_argument("--java-hygiene", action="store_true", help="Check Java DAG and hygiene rules")
    parser.add_argument("--python", action="store_true", help="Check Python 3.13+ syntax and typing")
    parser.add_argument("--format", action="store_true", help="Check .editorconfig formatting rules")
    parser.add_argument("--schemas", action="store_true", help="Validate YAML schemas and i18n key parity")
    args = parser.parse_args(argv)

    run_all = args.all or not any((args.java_imports, args.java_hygiene, args.python, args.format, args.schemas))
    checks: list[tuple[str, list[str]]] = []
    if run_all or args.java_imports:
        checks.append(("java-imports", check_java_imports()))
    if run_all or args.java_hygiene:
        checks.append(("java-hygiene", check_java_hygiene()))
    if run_all or args.python:
        checks.append(("python", check_python()))
    if run_all or args.format:
        checks.append(("format", check_formatting()))
    if run_all or args.schemas:
        checks.append(("schemas", check_schemas()))

    failed = False
    for name, errs in checks:
        if errs:
            failed = True
            print(f"[FAIL] {name} ({len(errs)} issue(s)):", file=sys.stderr)
            for err in errs:
                print(f"  - {err}", file=sys.stderr)
        else:
            print(f"[OK]   {name}")
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
