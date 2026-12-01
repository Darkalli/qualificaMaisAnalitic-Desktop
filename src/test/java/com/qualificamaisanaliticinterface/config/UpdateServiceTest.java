package com.qualificamaisanaliticinterface.config;

import com.qualificamaisanaliticinterface.AuthTestSupport;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class UpdateServiceTest {
    private static final String REPOSITORY = "Darkalli/qualificaMaisAnalitic-Desktop";
    private final AuthTestSupport.StubHttpClient http = new AuthTestSupport.StubHttpClient();
    private final UpdateService service = new UpdateService(() -> http);

    @Test
    void shouldCompareVersionComponentsNumerically() throws Exception {
        http.respond(200, "[" + release("v0.9.9", "0.9.9") + "," + release("v0.9.10", "0.9.10") + "]");

        var update = service.check("0.9.9").get(5, TimeUnit.SECONDS).orElseThrow();

        assertEquals("v0.9.10", update.tag());
        assertEquals(URI.create("https://github.com/" + REPOSITORY
                + "/releases/download/v0.9.10/QualificaMais-0.9.10.msi"), update.installer());
        assertEquals("GET", http.lastRequest().method());
        assertEquals(URI.create("https://api.github.com/repos/" + REPOSITORY + "/releases?per_page=100"),
                http.lastRequest().uri());
        assertEquals(Optional.empty(), http.lastRequest().headers().firstValue("Authorization"));
    }

    @Test
    void shouldIgnoreEqualOrOlderReleases() throws Exception {
        http.respond(200, "[" + release("v0.9.9", "0.9.9") + "]");

        assertEquals(Optional.empty(), service.check("0.9.9").get(5, TimeUnit.SECONDS));
        assertEquals(Optional.empty(), service.check("0.9.10").get(5, TimeUnit.SECONDS));
        assertEquals(Optional.empty(), service.check("0.9.10-beta").get(5, TimeUnit.SECONDS));
    }

    @Test
    void shouldReportAnUnavailableRepository() {
        http.respond(404, "{}");

        assertInstanceOf(UpdateService.ReleaseCheckException.class, AuthTestSupport.failure(service.check("0.9.1")));
    }

    @Test
    void shouldUseAPrereleaseWhenItsInstallerIsPublished() throws Exception {
        String prerelease = release("v0.9.2-beta", "0.9.2").replace("\"draft\": false",
                "\"draft\": false, \"prerelease\": true");
        http.respond(200, "[" + prerelease + "]");

        assertEquals("v0.9.2-beta", service.check("0.9.1").get(5, TimeUnit.SECONDS).orElseThrow().tag());
    }

    @Test
    void shouldIgnoreDraftsAndReleasesWithoutAnInstallerFromTheRepository() throws Exception {
        String draft = release("v0.9.5", "0.9.5").replace("\"draft\": false", "\"draft\": true");
        String pendingAsset = release("v0.9.4", "0.9.4").replace("\"uploaded\"", "\"new\"");
        String otherRepository = release("v0.9.3", "0.9.3").replace(REPOSITORY, "another/repository");
        http.respond(200, "[" + draft + "," + pendingAsset + "," + otherRepository
                + "," + release("v0.9.2", "0.9.2") + "]");

        assertEquals("v0.9.2", service.check("0.9.1").get(5, TimeUnit.SECONDS).orElseThrow().tag());
    }

    private String release(String tag, String version) {
        return """
                {
                    "tag_name": "%s",
                    "draft": false,
                    "assets": [{
                        "name": "QualificaMais-%s.msi",
                        "state": "uploaded",
                        "browser_download_url": "https://github.com/%s/releases/download/%s/QualificaMais-%s.msi"
                    }]
                }
                """.formatted(tag, version, REPOSITORY, tag, version);
    }
}
