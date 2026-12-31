# Conventions and checklist

## Code style

- Match the existing package names under `io.github.guenzelsen.ktGameForge`.
- One top-level class or object per file, named after it.
- Short KDoc on public types and functions: behavior and constraints.
- No magic strings or numbers; name asset paths, identifiers and tuning values.
- Pair creation and cleanup of GPU resources.

## Before you finish

- [ ] `./gradlew ktlintFormat`
- [ ] `./gradlew ktlintCheck test`
- [ ] Rendering or UI change checked on a desktop
- [ ] Shaders recompiled, if edited
- [ ] `docs/ARCHITECTURE.md` updated, if responsibilities, dependencies, flow, formats or ownership changed
- [ ] This wiki updated, if a how-to step changed

## Commits

Short, verb-led subjects such as `add editor UI system`. Keep commits focused. In pull or merge requests,
describe the visible behavior, report build and test results, and add screenshots for visual changes.

## Editing this wiki

Pages are Markdown files in `wiki/`; the menu is in `mkdocs.yml`.

```sh
python -m venv .venv && . .venv/bin/activate
pip install -r wiki-requirements.txt
mkdocs serve            # live preview on http://127.0.0.1:8000
mkdocs build --strict   # the same check GitLab runs
```
