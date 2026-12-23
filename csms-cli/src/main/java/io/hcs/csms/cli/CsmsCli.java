package io.hcs.csms.cli;

import com.huaweicloud.sdk.core.auth.BasicCredentials;
import com.huaweicloud.sdk.csms.v1.CsmsClient;
import com.huaweicloud.sdk.iam.v3.IamClient;
import com.huaweicloud.sdk.iam.v3.model.KeystoneListProjectsRequest;
import io.hcs.csms.core.CsmsClientConfig;
import io.hcs.csms.core.CsmsClientFactory;
import io.hcs.csms.core.CsmsSecretReader;
import io.hcs.csms.core.CsmsSecretsListing;
import io.hcs.csms.core.CsmsTagFilter;
import io.hcs.csms.core.model.CsmsSecretSummary;
import io.hcs.csms.core.model.CsmsSecretValue;
import io.hcs.csms.core.model.CsmsTagPair;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Standalone CSMS smoke-test tool. No Jenkins involved — point it at WireMock while developing,
 * or at your real HCS 8.6.1 endpoint (csms-scc-apig...) to validate the environment before
 * installing the Jenkins plugin.
 *
 * <pre>
 *   java -jar csms-cli.jar projects    --iam-endpoint URL --ak AK --sk SK
 *   java -jar csms-cli.jar list        --endpoint URL --project-id ID --ak AK --sk SK
 *   java -jar csms-cli.jar tag-filter  --endpoint URL --project-id ID --ak AK --sk SK --tag jenkins:credentials:type=string
 *   java -jar csms-cli.jar latest NAME --endpoint URL --project-id ID --ak AK --sk SK
 *   java -jar csms-cli.jar verify-all  --endpoint URL --project-id ID --ak AK --sk SK [--iam-endpoint URL] [--secret NAME]
 * </pre>
 *
 * Environment fallbacks: CSMS_ENDPOINT, CSMS_PROJECT_ID, CSMS_AK, CSMS_SK, CSMS_IAM_ENDPOINT.
 */
public final class CsmsCli {

    public static void main(String[] args) {
        try {
            System.exit(run(args));
        } catch (Exception e) {
            System.err.println("ERROR: " + e.getMessage());
            System.exit(2);
        }
    }

    static int run(String[] args) {
        final Map<String, String> flags = new HashMap<>();
        final List<CsmsTagPair> tagPairs = new ArrayList<>();
        final List<String> positional = new ArrayList<>();
        boolean insecure = false;

        for (int i = 0; i < args.length; i++) {
            final String arg = args[i];
            switch (arg) {
                case "--endpoint" -> flags.put("endpoint", requireValue(args, ++i, arg));
                case "--project-id" -> flags.put("project-id", requireValue(args, ++i, arg));
                case "--ak" -> flags.put("ak", requireValue(args, ++i, arg));
                case "--sk" -> flags.put("sk", requireValue(args, ++i, arg));
                case "--iam-endpoint" -> flags.put("iam-endpoint", requireValue(args, ++i, arg));
                case "--secret" -> flags.put("secret", requireValue(args, ++i, arg));
                case "--insecure" -> insecure = true;
                case "--tag" -> tagPairs.add(parseTagPair(requireValue(args, ++i, arg)));
                default -> {
                    if (arg.startsWith("--")) {
                        throw new IllegalArgumentException("Unknown option: " + arg);
                    }
                    positional.add(arg);
                }
            }
        }

        if (positional.isEmpty()) {
            printUsage();
            return 2;
        }

        final String command = positional.get(0);
        return switch (command) {
            case "projects" -> projects(flags);
            case "list" -> list(flags, insecure);
            case "tag-filter" -> tagFilter(flags, insecure, tagPairs);
            case "latest" -> {
                if (positional.size() < 2) {
                    System.err.println("usage: latest &lt;secret-name&gt; [--endpoint ...]");
                    yield 2;
                }
                yield latest(flags, insecure, positional.get(1));
            }
            case "verify-all" -> verifyAll(flags, insecure, tagPairs);
            default -> {
                System.err.println("Unknown command: " + command);
                printUsage();
                yield 2;
            }
        };
    }

    // ------------------------------------------------------------------ commands

    private static int projects(Map<String, String> flags) {
        final String iamEndpoint = flag(flags, "iam-endpoint", "CSMS_IAM_ENDPOINT");
        final String ak = flag(flags, "ak", "CSMS_AK");
        final String sk = flag(flags, "sk", "CSMS_SK");

        final IamClient client = IamClient.newBuilder()
                .withCredential(new BasicCredentials().withAk(ak).withSk(sk))
                .withEndpoint(iamEndpoint)
                .build();

        final var response = client.keystoneListProjects(new KeystoneListProjectsRequest());
        System.out.printf("%-45s %s%n", "PROJECT ID", "NAME");
        response.getProjects().forEach(p -> System.out.printf("%-45s %s%n", p.getId(), p.getName()));
        System.out.println(response.getProjects().size() + " project(s)");
        return 0;
    }

    private static int list(Map<String, String> flags, boolean insecure) {
        final List<CsmsSecretSummary> secrets = new CsmsSecretsListing(client(flags, insecure)).listAll();
        System.out.printf("%-45s %-15s %s%n", "NAME", "STATE", "DESCRIPTION");
        secrets.forEach(s -> System.out.printf("%-45s %-15s %s%n",
                s.name(), s.state() == null ? "?" : s.state(), s.description() == null ? "" : s.description()));
        System.out.println(secrets.size() + " secret(s)");
        return 0;
    }

    private static int tagFilter(Map<String, String> flags, boolean insecure, List<CsmsTagPair> tagPairs) {
        final List<CsmsSecretSummary> summaries =
                new CsmsTagFilter(client(flags, insecure)).listMatching(tagPairs, CsmsTagFilter.MAX_LIMIT);
        System.out.printf("%-45s %-15s %s%n", "NAME", "STATE", "TAGS");
        summaries.forEach(s -> System.out.printf("%-45s %-15s %s%n",
                s.name(), s.state() == null ? "?" : s.state(), s.tags()));
        System.out.println(summaries.size() + " secret(s)");
        return 0;
    }

    private static int latest(Map<String, String> flags, boolean insecure, String secretName) {
        final CsmsSecretValue value = new CsmsSecretReader(client(flags, insecure)).readLatest(secretName);

        System.out.println("secret_name : " + secretName);
        System.out.println("version_id  : " + value.versionId());
        System.out.println("stages      : " + value.versionStages());
        System.out.println("kms_key_id  : " + value.kmsKeyId());
        System.out.println("type        : " + (value.hasString() ? "secret_string" : "secret_binary (base64)"));
        if (value.hasString()) {
            System.out.println("--- value (PLAINTEXT — do not paste this into tickets) ---");
            System.out.println(value.secretString());
        } else {
            System.out.println("--- value (base64) ---");
            System.out.println(value.secretBinary());
        }
        return 0;
    }

    private static int verifyAll(Map<String, String> flags, boolean insecure, List<CsmsTagPair> tagPairs) {
        int pass = 0;
        int total = 0;

        final CsmsClient client = client(flags, insecure);

        // 1. ListSecrets (metadata only)
        total++;
        try {
            final var secrets = new CsmsSecretsListing(client).listAll();
            System.out.printf("[PASS] list-secrets: %d secret(s)%n", secrets.size());
            pass++;
        } catch (Exception e) {
            System.out.println("[FAIL] list-secrets: " + e.getMessage());
        }

        // 2. Tag-filter discovery (also proves the jenkins:credentials:* tags come back)
        total++;
        List<CsmsSecretSummary> discovered = List.of();
        try {
            discovered = new CsmsTagFilter(client).listMatching(tagPairs, CsmsTagFilter.MAX_LIMIT);
            System.out.printf("[PASS] tag-filter: %d resource(s), tags=%s%n", discovered.size(),
                    discovered.isEmpty() ? "{}" : discovered.get(0).tags());
            pass++;
        } catch (Exception e) {
            System.out.println("[FAIL] tag-filter: " + e.getMessage());
        }

        // 3. Read latest value of the named (or first) secret
        total++;
        final String wanted = flags.get("secret");
        final String target = wanted != null
                ? wanted
                : discovered.stream().map(CsmsSecretSummary::name).findFirst().orElse(null);
        if (target == null) {
            System.out.println("[FAIL] read-latest: no secret available to read");
        } else {
            try {
                final var value = new CsmsSecretReader(client).readLatest(target);
                System.out.printf("[PASS] read-latest: '%s' version=%s stages=%s payload=%d bytes%n",
                        target, value.versionId(), value.versionStages(),
                        value.hasString() ? value.secretString().length() : value.secretBinary().length());
                pass++;
            } catch (Exception e) {
                System.out.println("[FAIL] read-latest (" + target + "): " + e.getMessage());
            }
        }

        // 4. Optional: project-id lookup via ManageOne IAM
        if (flags.containsKey("iam-endpoint")) {
            total++;
            try {
                final var response = IamClient.newBuilder()
                        .withCredential(new BasicCredentials()
                                .withAk(flag(flags, "ak", "CSMS_AK"))
                                .withSk(flag(flags, "sk", "CSMS_SK")))
                        .withEndpoint(flag(flags, "iam-endpoint", "CSMS_IAM_ENDPOINT"))
                        .build()
                        .keystoneListProjects(new KeystoneListProjectsRequest());
                System.out.printf("[PASS] projects: %d project(s)%n", response.getProjects().size());
                pass++;
            } catch (Exception e) {
                System.out.println("[FAIL] projects: " + e.getMessage());
            }
        }

        System.out.printf("SUMMARY: %d/%d passed%n", pass, total);
        return pass == total ? 0 : 1;
    }

    // ------------------------------------------------------------------ helpers

    private static CsmsClient client(Map<String, String> flags, boolean insecure) {
        final CsmsClientConfig config = new CsmsClientConfig(
                flag(flags, "endpoint", "CSMS_ENDPOINT"),
                flag(flags, "project-id", "CSMS_PROJECT_ID"),
                flag(flags, "ak", "CSMS_AK"),
                flag(flags, "sk", "CSMS_SK"),
                insecure,
                30000);
        return new CsmsClientFactory().get(config);
    }

    private static CsmsTagPair parseTagPair(String spec) {
        final int eq = spec.indexOf('=');
        if (eq <= 0) {
            throw new IllegalArgumentException("--tag expects key=value1,value2 (got: " + spec + ")");
        }
        final String key = spec.substring(0, eq);
        final List<String> values = List.of(spec.substring(eq + 1).split(","));
        return new CsmsTagPair(key, values);
    }

    private static String flag(Map<String, String> flags, String key, String envFallback) {
        final String value = flags.get(key);
        if (value != null && !value.isBlank()) {
            return value;
        }
        final String fromEnv = System.getenv(envFallback);
        if (fromEnv != null && !fromEnv.isBlank()) {
            return fromEnv;
        }
        throw new IllegalArgumentException("Missing --" + key + " (or env " + envFallback + ")");
    }

    private static String requireValue(String[] args, int index, String option) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Missing value after " + option);
        }
        return args[index];
    }

    private static void printUsage() {
        System.out.println("""
                Usage: csms-cli <command> [options]

                Commands:
                  projects                     list project ids via ManageOne IAM (--iam-endpoint required)
                  list                         list secrets (metadata only)
                  tag-filter                   tag-based discovery (--tag key=v1,v2, repeatable)
                  latest <secret-name>         read the latest secret version and print it
                  verify-all                   run list + tag-filter + read-latest (+ projects if --iam-endpoint)

                Global options:
                  --endpoint URL                CSMS endpoint, e.g. https://csms-scc-apig.<region>.<domain>
                  --project-id ID               (env: CSMS_PROJECT_ID)
                  --ak AK / --sk SK             (env: CSMS_AK / CSMS_SK)
                  --iam-endpoint URL            ManageOne IAM endpoint, for 'projects' (env: CSMS_IAM_ENDPOINT)
                  --insecure                   skip TLS verification (HCS internal CA testing only)
                """);
    }
}
