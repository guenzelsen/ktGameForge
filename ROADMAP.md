# Roadmap

The next feature to implement is listed first; planned follow-ups are under [Later](#later). Once it is done, move it to [CHANGELOG.md](CHANGELOG.md). Test results are in [docs/VERIFICATION.md](docs/VERIFICATION.md).

## Next feature

None is chosen yet. Candidates are under [Later](#later).

## Later

### Open points from game code in its own repository

Limits accepted for that feature. None is planned in changesets yet.

- **Publishing:** nothing is published. `includeBuild` uses a local engine checkout, so nothing is uploaded.
- **Bundled resources:** all of them are in `runtime`, with one `assets.txt` and nothing to merge. Splitting them by module can follow.
- **Behavior settings:** they cannot refer to objects or assets. That needs ID remapping, missing-target checks and export support.
- **Built-in gameplay:** the puzzle rules, menus and HUD stay built in until a game needs to replace them.
- **Annotations in several Gradle modules:** only one module of a game can use them. Systems would need an order across modules.
- **API stability:** there is no stable API. A game follows the engine checkout.
- **Other users:** decided on 2026-12-31 that the engine stays for its author only, with no license for now. Revisit when someone else wants to use it; that needs a license and versioned releases.
