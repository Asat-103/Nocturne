# Nocturne Towns native transport benchmark (private)

An isolated **manual-only** development QA snapshot, not a public distribution or a full APK build. The included production transport/model Java files match `nocturne-towns/CI-PRODUCTION-SHA256.txt`. The harness compiles the actual production source with only relay address constants substituted for a fresh synthetic local SMP relay; Android OS/keystore stubs are test-only. Seven separate native core profiles drive three full actual games in two separate Towns, including a simultaneous five-request multi-slot burst (four distinct timely winners and one contested loser), timed private draws, contested slots, one-shot consumption, restart, non-owner Storyteller, public Grim projection, chat and archives. A failed game or role deadline is a failure, not a synthetic pass.

## Run only after checking free minutes

1. Keep this repository private. In GitHub Billing/Usage, confirm available included Actions minutes and no unintended paid spend.
2. Open **Actions → Native Towns - three games → Run workflow** on the default branch and check the explicit free-allowance confirmation.
3. A standard Ubuntu 22.04 runner has a 45-minute job cap, one concurrent run, no automatic trigger and no large dependency caching. The benchmark itself has a 35-minute cap. Review the job and the small 3-day aggregate result artifact.

Do not rerun repeatedly or pay for larger runners. This workflow is **not** evidence of physical Android/cellular or public-relay reachability.

## Reproduction and safety

- `bash ci/prepare-deps.sh` fetches only checksum-pinned official upstream release binaries (SimpleX Chat 7.1.10 desktop, SMP server 7.2.0, Eclipse Temurin JDK 21.0.13.1+2, JSON 20240303, ZXing 3.5.3).
- `bash ci/verify-compile.sh` checks exact source SHA-256, then compiles the benchmark.
- `CI_WORK=/tmp/nocturne-unique-fixture bash ci/run-isolated.sh` requires a Linux host with sudo/unshare, bwrap and other stock OS tooling. A new network namespace contains only loopback; all native clients also use a syscall-level loopback-only guard. No external provider contacts or traffic. This is a fresh isolated relay, not public Nocturne hosting.
- `CI_WORK=/tmp/nocturne-unique-fixture python3 ci/sanitize-result.py` retains only aggregate synthetic pass/fail checks, timing and counts. Raw relay logs, databases, invitations, tokens, roles, keys, IDs, real users, APKs and all signing material are excluded from commits and artifact uploads.

## Rights and provenance

Original Nocturne/Pocket Grimoire code retains the GPL-3.0 project license in `LICENSE`. Official SimpleX source: https://github.com/simplex-chat/simplex-chat/tree/v7.1.10 (AGPL-3.0; included notice and license). X86 desktop and SMP executables are fetched from the official release pages, not redistributed here. ZXing uses its included Apache license. The test-only public role catalog is the exact publisher data from https://release.botc.app/resources/data/roles.json and is used only for private unofficial Blood on the Clocktower testing; game IP belongs to The Pandemonium Institute. Community policy: https://bloodontheclocktower.com/pages/community-created-content-policy. No claim of new rights or AGPL/GPL permission for commercial/public distribution.
