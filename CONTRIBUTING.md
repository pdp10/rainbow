# Contributing to Rainbow

Thank you for contributing to Rainbow 4.19.25.

## Development Prerequisites

- **JDK 25+**: OpenJDK or Eclipse Temurin
- **Maven Wrapper**: `./mvnw` on Linux/macOS, `mvnw.cmd` on Windows
- **Python 3.13+ (optional)**: Zero-dependency SDK tests (`python/tests`), plus `pyyaml` and `jsonschema` for schema validation matching CI

## Pre-Commit Hooks & Local Verification Checklist

Install pre-commit hooks so formatting (Spotless, Ruff, markdownlint, `.editorconfig`), Java static & bytecode analysis (Checkstyle, PMD, SpotBugs on pre-push, unused imports, GPLv3 headers, DAG & DIP rules), Python 3.13+ type checking (mypy), shell & workflow linting (ShellCheck, actionlint), secret scanning (gitleaks), and YAML schema/i18n parity run automatically (matching `.github/workflows/ci.yml`):

```bash
# Option A: standard pre-commit framework (https://pre-commit.com)
pre-commit install
pre-commit install --hook-type pre-push

# Option B: lightweight built-in Git hook (uses Python 3.13+ and bundled ./mvnw)
git config core.hooksPath .githooks
```

Before opening a pull request against `main`, ensure all checks pass:

```bash
# 1. Auto-format Java sources (removes unused imports, trailing spaces, enforces LF/EOF)
./mvnw -B spotless:apply

# 2. Run consolidated hygiene, formatting, unused-import, DAG, DIP, schema & i18n checks
python3 scripts/verify_repo.py --all

# 3. Compile, run JUnit 6 unit tests, Spotless, Checkstyle, PMD, SpotBugs, package fat JAR & JaCoCo report
./mvnw -B verify

# 4. Verify strict Javadoc generation (-Xdoclint:all)
./mvnw -B javadoc:javadoc

# 5. Run Python 3.13+ SDK tests (optional)
python3 -W error -m unittest discover -s python/tests -v

# 6. Launch the JavaFX UI locally
./rainbow.sh
```

If you modify files in `config/`, `language/`, `examples/`, or `schemas/`, validate all YAML files against their JSON Schemas (`schemas/*.schema.json`).

## Architecture & Code Style

- Keep the 13-package dependency DAG strictly acyclic (`org.rainbow.scheduler` must not depend on `language`, `simulation`, `io`, or `fx`; `org.rainbow.simulation` must not depend on `io`, `fx`, or `language`; `javafx.*` imports are restricted to `org.rainbow.fx.*`).
- Follow `.editorconfig` formatting conventions (tabs in Java sources, 2-space indentation in YAML/JSON/Markdown, UTF-8).
- Add clear Javadocs (`-Xdoclint:all` clean) on public classes and methods and unit tests in `src/test/java`.
- Keep all source files under the GNU GPL v3 (`GPL-3.0-or-later`) header.

## Pull Request Process

1. Fork the repository and create a topic branch (`feature/...` or `bugfix/...`).
2. Run `./mvnw -B verify` and `./mvnw -B javadoc:javadoc`.
3. Reference any related issue or example `.yaml` configuration in the PR description.
