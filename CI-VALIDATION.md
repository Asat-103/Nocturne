## Preparation validation

- Exact SHA-256 check of every included current production model/transport Java source matches the actual local benchmark manifest.
- Local `ci/verify-compile.sh` completed with the already verified host dependencies. This tested the same compile entry point used by the workflow.
- Shell syntax and Python compile checks passed. Workflow YAML parsed with only manual workflow_dispatch, standard Ubuntu 22.04, 45-minute bound and explicit free-allowance input false by default.
- Synthetic *sanitizer unit fixtures* verified a three-game/two-town aggregate including the five-request burst, rejection of a missing burst, and exclusion of secret-like fields and UUIDs. They are not actual game proof.
- Actual hosted CI run is **not executed**: account included compute allowance has not been confirmed. The local full-game benchmark is independent and remains a release gate; do not treat this CI setup as a passed game.
