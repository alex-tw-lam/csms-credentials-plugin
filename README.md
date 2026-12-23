# Huawei Cloud Stack CSMS Credentials

Federate [Huawei Cloud Stack (HCS)](https://support.huawei.com/enterprise/en/doc/EDOC1100565650) **CSMS** (Cloud Secret Management Service, part of DEW) secrets into Jenkins — a read-only, tag-driven credentials provider modelled on the AWS Secrets Manager credentials provider.

Verified against **HCS 8.6.1** (DEW 1.4.0.SPC010, API reference chapter of EDOC1100565650): the Huawei SDK `csms.v1` models match all 29 documented HCS CSMS operations exactly, so the SDK is used as-is with a custom endpoint.

## Modules

```
csms-core/   Plain-Java client over the CSMS v1 API. Zero Jenkins deps. WireMock-tested.
csms-cli/    Standalone smoke-test tool (fat jar). Point it at WireMock while developing,
             or at your real HCS endpoint to validate the environment — no Jenkins involved.
plugin/      The Jenkins plugin (.hpi). Thin adapter: CredentialsProvider SPI + thin factories.
```

## How it works (two-phase, like the AWS provider)

1. **LIST** — walks `POST /v1/{project_id}/csms/resource_instances/action` (`action=filter`). This is the only HCS API that returns metadata **and tags in one call** (HCS `ListSecrets` has no tag filter and `ShowSecret` omits tags). Metadata only — values are never fetched during listing. Cached for a configurable TTL (default 300 s).
2. **RESOLVE** — when a build actually uses a credential, the value is read from
   `GET /v1/{project_id}/secrets/{name}/versions/latest` at that moment. Never cached, never persisted in Jenkins. Failures surface as `CredentialsUnavailableException`, not broken builds.
3. Values exist only in memory at use time, so standard `withCredentials` log masking applies.
4. The Jenkins store is strictly **read-only** — secrets are authored in the HCS console/CLI/Terraform.

Secret state filter: only `ENABLED` secrets become credentials (`DISABLED` / `PENDING_DELETE` / `FROZEN` are skipped, since CSMS refuses to read their values anyway).

## Tag schema

| Tag | Meaning |
|---|---|
| `jenkins:credentials:type` | mandatory — `string` or `usernamePassword` (v0.1). No tag ⇒ secret is ignored. |
| `jenkins:credentials:username` | username for `usernamePassword` credentials (mandatory for that type) |
| `jenkins:credentials:filename` | reserved for the `file` type (future) |

Credential ID = secret name (with an optional "Remove Name Prefix" setting, e.g. `jenkins/`). HCS secret names match the Jenkins ID charset (`^[a-zA-Z0-9._-]{1,64}$`).

## Local testing without Jenkins

That is the point of `csms-cli`:

```bash
# 1. Build (JDK 17 required for the plugin module — see Build notes)
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 mvn -B package

# 2. Smoke test against a fake CSMS (WireMock mappings in dev/wiremock/)
java -jar ~/.m2/repository/org/wiremock/wiremock-standalone/3.13.3/wiremock-standalone-3.13.3.jar \
     --root-dir dev/wiremock --port 18080 &

java -jar csms-cli/target/csms-cli.jar verify-all \
     --endpoint http://localhost:18080 --project-id test-project --ak AKTEST --sk SKTEST
# [PASS] list-secrets ...
# [PASS] tag-filter ...
# [PASS] read-latest ...
# SUMMARY: 3/3 passed

# 3. Then, against your real HCS 8.6.1 endpoint (from the install parameter file /
#    ManageOne maintenance portal):
java -jar csms-cli/target/csms-cli.jar verify-all \
     --endpoint https://csms-scc-apig.<region0_id>.<external_global_domain_name> \
     --project-id <project-id> --ak <AK> --sk <SK> [--insecure] [--iam-endpoint <iam-url>]
```

Subcommands:

| Command | What it proves |
|---|---|
| `projects` | ManageOne IAM `GET /v3/projects` works with your AK/SK (gives you the `project-id`), or get it from ManageOne → My Settings → Resource Spaces |
| `list` | `ListSecrets` + AK/SK signing against your APIG |
| `tag-filter [--tag k=v1,v2]` | the tag discovery API (the one the plugin lists through) |
| `latest <name>` | payload shape of the latest version — **prints the plaintext value**, mind your terminal history |
| `verify-all` | all of the above in one green-light report |

Env fallbacks: `CSMS_ENDPOINT`, `CSMS_PROJECT_ID`, `CSMS_AK`, `CSMS_SK`, `CSMS_IAM_ENDPOINT`.

Run these three before installing the plugin — if `verify-all` is green against your HCS endpoint, the plugin will work.

## Jenkins usage

1. Install `plugin/target/csms-credentials.hpi` (bundles csms-core + Huawei SDK, self-contained).
2. Manage Jenkins → Configure System → **Huawei Cloud Stack CSMS**: endpoint, project id, AK/SK, list-cache TTL, optional prefix stripping, optional TLS skip (internal CA).
3. Pipelines resolve through standard bindings:

```groovy
withCredentials([string(credentialsId: 'alpha', variable: 'ALPHA')]) {
    sh 'echo "len=${#ALPHA}"'   // value fetched from CSMS at this moment
}
withCredentials([usernamePassword(credentialsId: 'alpha', usernameVariable: 'U', passwordVariable: 'P')]) {
    // username from the jenkins:credentials:username tag, password = secret value
}
```

CasC:

```yaml
unclassified:
  csmsCredentialsProvider:
    endpoint: https://csms-scc-apig.site.example.com
    projectId: 0becfabbf8ca465ea8ccb5612290dxxx
    accessKey: AKSXXX
    secretKey: ${CSMS_SK}
    cacheTtlSeconds: 300
```

## SDK method-name traps (HCS doc ⇄ huaweicloud-sdk-csms)

The SDK names two operations the opposite of what you might guess from the HCS doc:

| HCS API reference (EDOC1100565650) | SDK method |
|---|---|
| Restoring a Secret Object (`POST /v1/{project_id}/secrets/restore`) | `uploadSecretBlob` |
| Canceling a Scheduled Secret Deletion Task (`POST .../scheduled-deleted-tasks/cancel`) | `restoreSecret` |
| Creating a Scheduled Secret Deletion Task (`POST .../scheduled-deleted-tasks/create`) | `deleteSecretForSchedule` |

`huaweicloud-sdk-csms` is a superset of HCS 8.6.1 — it also contains 17 public-cloud operations HCS does not ship (`batchGetSecretValue`, grants, agencies, users, …). This plugin only calls operations documented in the HCS 8.6.1 reference; do not call the extras against HCS (404).

## Build notes

- `mvn -B package` builds all three modules.
- The **plugin module must be built under JDK 17** (the baseline's Java). On newer JDKs (e.g. 27) the Jenkins parent's `license` goal dies with `Unsupported class file major version` from its embedded Groovy. csms-core/csms-cli are happy on any recent JDK.
- Jenkins baseline 2.452, `io.jenkins.tools.bom:bom-2.452.x`, Huawei SDK 3.1.227.
- Tests: csms-core 16 (WireMock: pagination, tag filter, latest read, empty secret, error wrapping, signing headers, client cache, memoization), plugin 13 (factory selection + the parent's `InjectedTest`, which boots the plugin in an embedded Jenkins).

## v0.1 limitations (by design, from the feasibility study)

- Credential types: `string`, `usernamePassword`. SSH key / certificate / file types and folder scoping: v0.2 (the AWS-provider patterns are already in place for them).
- Binary-only secrets (`secret_binary`) are not exposed as credentials.
- No store action in the Jenkins credentials UI yet (the provider serves dropdowns, bindings and CasC normally).
- HCS has no `AWSPENDING`-style stage and no general rotation API for COMMON secrets; no rate limits are documented — the client is conservative and backoffs on failure.
- Known HCS 8.6.1 constraints: 200 secrets/user, 20 versions/secret, 12 stages, 20 tags, 32 KB values — fine for credential federation, but worth knowing.
