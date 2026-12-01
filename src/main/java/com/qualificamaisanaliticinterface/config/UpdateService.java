package com.qualificamaisanaliticinterface.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.regex.Pattern;

final class UpdateService {
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final String DEFAULT_REPOSITORY = "Darkalli/qualificaMaisAnalitic-Desktop";
    private static final Pattern REPOSITORY_NAME = Pattern.compile("[A-Za-z0-9-]+/[A-Za-z0-9_.-]+");
    private static final String PACKAGE_VERSION = "[0-9]{1,9}(?:\\.[0-9]{1,9}){2}";
    private static final Pattern RELEASE_TAG = Pattern.compile("v?(" + PACKAGE_VERSION + ")(?:-[A-Za-z0-9.-]+)?");

    private final Supplier<HttpClient> client;

    UpdateService(Supplier<HttpClient> client) {
        this.client = client;
    }

    UpdateService() {
        this(() -> DefaultClient.INSTANCE);
    }

    CompletableFuture<Optional<Release>> check(String installedVersion) {
        return CompletableFuture.supplyAsync(this::repository).thenCompose(repository -> {
            URI releases = URI.create("https://api.github.com/repos/" + repository + "/releases?per_page=100");
            HttpRequest request = HttpRequest.newBuilder(releases).timeout(TIMEOUT)
                    .header("Accept", "application/vnd.github+json")
                    .header("X-GitHub-Api-Version", "2026-03-10")
                    .GET().build();
            return client.get().sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenApply(response -> availableRelease(response, repository, installedVersion));
        });
    }

    private String repository() {
        String repository = System.getProperty("qualifica.update.repository", DEFAULT_REPOSITORY).strip();
        if (!REPOSITORY_NAME.matcher(repository).matches() || repository.endsWith("/.") || repository.endsWith("/..")) {
            throw new ReleaseCheckException("Informe o repositório do GitHub no formato proprietário/repositório.");
        }
        return repository;
    }

    private Optional<Release> availableRelease(HttpResponse<String> response, String repository,
                                               String installedVersion) {
        int status = response.statusCode();
        if (status == 404) {
            throw new ReleaseCheckException("O GitHub não encontrou as releases. Confira se o repositório está público.");
        }
        if (status == 401 || status == 403) {
            throw new ReleaseCheckException("O GitHub recusou a consulta de atualizações (HTTP " + status + ").");
        }
        if (status == 429) {
            throw new ReleaseCheckException("Limite de consultas do GitHub atingido. Tente novamente mais tarde.");
        }
        if (status != 200) {
            throw new IllegalStateException("O GitHub respondeu com HTTP " + status);
        }

        JsonElement releases = JsonParser.parseString(response.body());
        if (!releases.isJsonArray()) {
            throw new IllegalArgumentException("O GitHub não retornou uma lista de releases.");
        }

        int[] latestVersion = versionParts(installedVersion.split("[-+]", 2)[0]);
        Release available = null;
        for (JsonElement entry : releases.getAsJsonArray()) {
            JsonObject release = entry.getAsJsonObject();
            if (release.has("draft") && release.get("draft").getAsBoolean()) {
                continue;
            }
            String tag = readString(release, "tag_name");
            var version = RELEASE_TAG.matcher(tag);
            if (!version.matches()) {
                continue;
            }
            String packageVersion = version.group(1);
            int[] parts = versionParts(packageVersion);
            if (Arrays.compare(parts, latestVersion) <= 0) {
                continue;
            }
            Optional<URI> installer = findInstaller(release, repository, tag, packageVersion);
            if (installer.isPresent()) {
                available = new Release(tag, installer.get());
                latestVersion = parts;
            }
        }
        return Optional.ofNullable(available);
    }

    private Optional<URI> findInstaller(JsonObject release, String repository, String tag, String version) {
        String filename = "QualificaMais-" + version + ".msi";
        JsonElement assets = release.get("assets");
        if (assets == null || !assets.isJsonArray()) {
            return Optional.empty();
        }
        for (JsonElement entry : assets.getAsJsonArray()) {
            JsonObject asset = entry.getAsJsonObject();
            if (!filename.equalsIgnoreCase(readString(asset, "name")) || !"uploaded".equals(readString(asset, "state"))) {
                continue;
            }
            String expectedUrl = "https://github.com/" + repository + "/releases/download/" + tag + "/" + filename;
            String url = readString(asset, "browser_download_url");
            if (expectedUrl.equalsIgnoreCase(url)) {
                return Optional.of(URI.create(url));
            }
        }
        return Optional.empty();
    }

    private String readString(JsonObject object, String field) {
        JsonElement value = object.get(field);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString() : "";
    }

    private int[] versionParts(String version) {
        if (!version.matches(PACKAGE_VERSION)) {
            throw new IllegalArgumentException("Versão inválida para atualização: " + version);
        }
        return Arrays.stream(version.split("\\.")).mapToInt(Integer::parseInt).toArray();
    }

    record Release(String tag, URI installer) {
    }

    static final class ReleaseCheckException extends IllegalStateException {
        ReleaseCheckException(String message) {
            super(message);
        }
    }

    private static final class DefaultClient {
        private static final HttpClient INSTANCE = HttpClient.newBuilder()
                .connectTimeout(TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }
}
