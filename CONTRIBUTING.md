# Contributing to Rainbow

Thank you for contributing to Rainbow 4.19.4.

## Development Prerequisites

- **JDK 25+**: OpenJDK or Eclipse Temurin
- **Maven Wrapper**: `./mvnw` on Linux/macOS, `mvnw.cmd` on Windows
- **Python 3.13+ (optional)**: Zero-dependency SDK tests (`python/tests`), plus `pyyaml` and `jsonschema` for schema validation matching CI

## Local Verification Checklist

Before opening a pull request against `main`, ensure all checks pass:

```bash
# 1. Compile, run JUnit 6 unit tests, package fat JAR, and generate JaCoCo coverage report
./mvnw -B verify

# 2. Verify strict Javadoc generation (-Xdoclint:all)
./mvnw -B javadoc:javadoc

# 3. Run Python 3.13+ SDK tests (optional)
python3 -W error -m unittest discover -s python/tests -v

# 4. Launch the JavaFX UI locally
./rainbow.sh
```

If you modify files in `config/`, `language/`, `examples/`, or `schemas/`, validate all YAML files against their JSON Schemas (`schemas/*.schema.json`).

## Architecture & Code Style

- Keep the 13-package dependency DAG strictly acyclic (`org.rainbow.scheduler` must not depend on `org.rainbow.language` or `org.rainbow.simulation`; `org.rainbow.io` must not depend on `org.rainbow.simulation`).
- Follow `.editorconfig` formatting conventions (tabs in Java sources, 2-space indentation in YAML/JSON/Markdown, UTF-8).
- Add clear Javadocs (`-Xdoclint:all` clean) on public classes and methods and unit tests in `src/test/java`.
- Keep all source files under the GNU GPL v3 (`GPL-3.0-or-later`) header.

## Pull Request Process

1. Fork the repository and create a topic branch (`feature/...` or `bugfix/...`).
2. Run `./mvnw -B verify` and `./mvnw -B javadoc:javadoc`.
3. Reference any related issue or example `.yaml` configuration in the PR description.
