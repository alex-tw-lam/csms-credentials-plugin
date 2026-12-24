# Huawei Cloud Stack CSMS Credentials

Federate [Huawei Cloud Stack (HCS)](https://support.huawei.com/enterprise/en/doc/EDOC1100565650) **CSMS** (Cloud Secret Management Service, part of DEW) secrets into Jenkins — a read-only, tag-driven credentials provider modelled on the AWS Secrets Manager credentials provider.

Verified against **HCS 8.6.1** (DEW 1.4.0.SPC010, API reference chapter of EDOC1100565650): the Huawei SDK `csms.v1` models match all 29 documented HCS CSMS operations exactly, so the SDK is used as-is with a custom endpoint.

## Layout (all bundled in one .hpi)

```
src/main/java/io/hcs/csms/core/     Plain-Java client over the CSMS v1 API. Zero Jenkins deps.
src/main/java/io/jenkins/plugins/credentials/csms/   The Jenkins adapter: CredentialsProvider
                                    SPI + thin credential factories.
src/test/java/io/hcs/csms/core/     WireMock tests for the client — run without any Jenkins.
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

The WireMock test suite runs the whole client stack — pagination, tag discovery, latest-version
reads, AK/SK signing, caching, error wrapping — against canned HCS 8.6.1 API shapes, with no
Jenkins involved:

```bash
# 1. Build & test (any recent JDK; see Build notes)
mvn -B verify

# The suite also drives a live WireMock server from dev/wiremock/ if you want to
# eyeball raw HTTP exchanges:
java -jar ~/.m2/repository/org/wiremock/wiremock-standalone/3.13.3/wiremock-standalone-3.13.3.jar \
     --root-dir dev/wiremock --port 18080 &
# then inspect stubs/requests at http://localhost:18080/__admin
```

## Jenkins usage

1. Install the plugin from the Jenkins plugin manager (or, before it is hosted on plugins.jenkins.io, build `target/csms-credentials.hpi` — it bundles the Huawei SDK and is self-contained).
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

- `mvn -B verify` builds and tests everything.
- Huawei SDK 3.1.227, Jenkins baseline per `jenkins.baseline` in the pom.
- Tests: ~60 WireMock tests for the CSMS client (pagination, tag filter, latest read, empty secret, error wrapping, signing headers, client cache, memoization) plus the credential factory suite and the Jenkins parent's `InjectedTest`, which boots the plugin in an embedded Jenkins.

## v0.1 limitations (by design, from the feasibility study)

- Credential types: `string`, `usernamePassword`. SSH key / certificate / file types and folder scoping: v0.2 (the AWS-provider patterns are already in place for them).
- Binary-only secrets (`secret_binary`) are not exposed as credentials.
- No store action in the Jenkins credentials UI yet (the provider serves dropdowns, bindings and CasC normally).
- HCS has no `AWSPENDING`-style stage and no general rotation API for COMMON secrets; no rate limits are documented — the client is conservative and backoffs on failure.
- Known HCS 8.6.1 constraints: 200 secrets/user, 20 versions/secret, 12 stages, 20 tags, 32 KB values — fine for credential federation, but worth knowing.
