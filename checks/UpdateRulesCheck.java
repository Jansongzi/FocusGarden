package com.focusgarden.app;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

final class UpdateRulesCheck {
    public static void main(String[] args) throws Exception {
        if (!UpdateRules.repository(" https://github.com/Focus/Notes/releases/ ").equals("Focus/Notes"))
            throw new AssertionError("Could not normalize GitHub URL");
        if (UpdateRules.compare("v1.10.0", "1.9.1") <= 0 || UpdateRules.compare("v1.0.0", "1.0.0") != 0)
            throw new AssertionError("Versions must be compared numerically");
        reject(() -> UpdateRules.repository("https://example.org/Focus/Notes"));
        reject(() -> UpdateRules.repository("Focus/.."));
        reject(() -> UpdateRules.compare("1.2.0-rc.1", "1.1.0"));
        reject(() -> UpdateRules.sha256("sha256:zzz"));
        String checksum = "a".repeat(64);
        if (!UpdateRules.sha256("sha256:" + checksum).equals(checksum))
            throw new AssertionError("Could not normalize a release digest");

        String sampleHtml = """
                <ul>
                  <li class="Box-row">
                    <a href="/Jansongzi/FocusGarden/releases/download/v1.4.0/FocusGarden-v1.4.0.apk">FocusGarden-v1.4.0.apk</a>
                    <span>sha256:76007dd537905620895ed6c7945a44bf7309ea0161aa1055966e6cf8f5062df9</span>
                  </li>
                  <li class="Box-row">
                    <a href="https://evil.example/Jansongzi/FocusGarden/releases/download/v1.4.0/bad.apk">bad.apk</a>
                  </li>
                </ul>
                """;
        List<GitHubUpdates.Asset> assets = GitHubUpdates.parseExpandedAssets(sampleHtml, "Jansongzi/FocusGarden", "v1.4.0");
        if (assets.size() != 1) throw new AssertionError("Expected 1 valid APK asset, got " + assets.size());
        GitHubUpdates.Asset apk = assets.get(0);
        if (!"FocusGarden-v1.4.0.apk".equals(apk.name())) throw new AssertionError("Wrong APK name: " + apk.name());
        if (!"76007dd537905620895ed6c7945a44bf7309ea0161aa1055966e6cf8f5062df9".equals(apk.sha()))
            throw new AssertionError("Wrong APK sha256: " + apk.sha());

        String sampleAtom = """
                <feed xmlns="http://www.w3.org/2005/Atom">
                  <entry>
                    <link rel="alternate" href="https://github.com/Jansongzi/FocusGarden/releases/tag/v1.4.0" />
                    <content type="html">&lt;ul&gt;&lt;li&gt;优化设置面板&lt;/li&gt;&lt;li&gt;修复更新检查&lt;/li&gt;&lt;/ul&gt;</content>
                  </entry>
                </feed>
                """;
        String notes = GitHubUpdates.parseAtomNotes(sampleAtom, "v1.4.0");
        if (!notes.contains("优化设置面板") || !notes.contains("修复更新检查"))
            throw new AssertionError("Unexpected Atom notes: " + notes);

        AtomicInteger githubCalls = new AtomicInteger();
        String preferred = GitHubUpdates.trySources(() -> "Gitee", () -> {
            githubCalls.incrementAndGet();
            return "GitHub";
        });
        if (!"Gitee".equals(preferred) || githubCalls.get() != 0)
            throw new AssertionError("GitHub must be skipped when Gitee succeeds");
        String fallback = GitHubUpdates.trySources(() -> { throw new IOException("Gitee offline"); }, () -> {
            githubCalls.incrementAndGet();
            return "GitHub";
        });
        if (!"GitHub".equals(fallback) || githubCalls.get() != 1)
            throw new AssertionError("GitHub must be tried once when Gitee fails");

        if (!"https://gitee.com/jiansz/focusgarden/releases".equals(GitHubUpdates.GITEE_RELEASES_URL))
            throw new AssertionError("Gitee releases URL mismatch");

        String giteePage = """
                <div class='release-tag-item' data-tag='v1.6.8'>
                  <div class='ui label latest-version'>最新版</div>
                  <textarea class='content' style='display:none;'>戒断优化&#x000A;SHA-256: %s</textarea>
                  <a href="/jiansz/focusgarden/releases/download/v1.6.8/FocusGarden-v1.6.8.apk">APK</a>
                </div>
                <div class='release-tag-item' data-tag='v1.6.7'>
                  <textarea class='content'>旧版&#x000A;SHA-256: %s</textarea>
                  <a href="/jiansz/focusgarden/releases/download/v1.6.7/FocusGarden-v1.6.7.apk">APK</a>
                </div>
                """.formatted(checksum, "b".repeat(64));
        var domestic = GitHubUpdates.parseGiteeReleasesPage(giteePage, null);
        if (!"v1.6.8".equals(domestic.version()) || !"戒断优化".equals(domestic.notes())
                || !checksum.equals(domestic.assets().get(0).sha()))
            throw new AssertionError("Gitee web release must keep the latest APK and matching digest");
        var previous = GitHubUpdates.parseGiteeReleasesPage(giteePage, "v1.6.7");
        if (!"b".repeat(64).equals(previous.assets().get(0).sha()))
            throw new AssertionError("Gitee web release must resolve the requested tag");
        var asset = new GitHubUpdates.Asset("FocusGarden-v1.6.8.apk",
                new java.net.URL("https://github.com/owner/repo/releases/download/v1.6.8/FocusGarden-v1.6.8.apk"),
                1024, checksum);
        var githubOnly = new GitHubUpdates.Release("v1.6.9", "", List.of());
        if (GitHubUpdates.latestUpdate(() -> domestic, () -> githubOnly) != githubOnly)
            throw new AssertionError("A newer GitHub version must beat a lagging Gitee version");
        var partial = GitHubUpdates.latestUpdate(() -> domestic, () -> { throw new IOException(); });
        if (!partial.unavailable().equals("GitHub") || !partial.newerThan("1.6.7", 1)
                || partial.newerThan("1.6.8", 2)) throw new AssertionError("Gitee alone cannot confirm latest");
        if (!GitHubUpdates.latestUpdate(() -> { throw new IOException(); }, () -> githubOnly)
                .unavailable().equals("Gitee")) throw new AssertionError("Missing domestic status");
        var same = new GitHubUpdates.Release("v1.6.8", "", List.of(asset));
        var merged = GitHubUpdates.latestUpdate(() -> domestic, () -> same).assets().get(0);
        if (!merged.url().getHost().equals("gitee.com") || !asset.url().equals(merged.mirror()))
            throw new AssertionError("Matching builds should use domestic download and exact mirror");
        var replaced = new GitHubUpdates.Release("v1.6.8", "",
                List.of(new GitHubUpdates.Asset(asset.name(), asset.url(), 1024, "b".repeat(64))));
        if (GitHubUpdates.latestUpdate(() -> domestic, () -> replaced) != replaced)
            throw new AssertionError("Different files must not be mirrored");
        var repack = new GitHubUpdates.Release("v1.9.6", "Version-Code: 53\r\n更新", List.of(asset));
        var withdrawn = new GitHubUpdates.Release("v1.9.7", "Version-Code: 52", List.of(asset));
        if (!repack.newerThan("1.9.5", 50) || !repack.newerThan("1.9.6", 51)
                || !repack.newerThan("1.9.7", 52) || repack.newerThan("1.9.6", 53)
                || GitHubUpdates.latestUpdate(() -> repack, () -> withdrawn) != repack)
            throw new AssertionError("Published build codes must handle repacks and rollback");
        try {
            GitHubUpdates.parseGiteeReleasesPage(giteePage.replace(
                    "/releases/download/v1.6.8/FocusGarden-v1.6.8.apk", "/archive/refs/tags/v1.6.8.zip"), null);
            throw new AssertionError("A source archive must not be used as a Gitee update");
        } catch (IOException expected) {
            // Without an APK, the client will fall back to GitHub.
        }

        String markdownGitee = giteePage.replace("SHA-256: " + checksum, "- SHA-256：`" + checksum + "`");
        var mdDomestic = GitHubUpdates.parseGiteeReleasesPage(markdownGitee, null);
        if (!checksum.equals(mdDomestic.assets().get(0).sha()))
            throw new AssertionError("Markdown-formatted Gitee SHA-256 line should be parsed");

        if (!GitHubUpdates.matchesRelease("1.9.6", "v1.9.6", checksum, checksum.toUpperCase())
                || GitHubUpdates.matchesRelease("1.9.7", "v1.9.6", checksum, checksum)
                || GitHubUpdates.matchesRelease("1.9.5", "v1.9.6", checksum, checksum)
                || GitHubUpdates.matchesRelease("1.9.6", "v1.9.6", "", checksum)
                || GitHubUpdates.matchesRelease("1.9.6", "v1.9.6", checksum, "")
                || GitHubUpdates.matchesRelease("1.9.6", "v1.9.6", checksum, "b".repeat(64)))
            throw new AssertionError("Reuse requires exact version and nonempty matching hashes");

        System.out.println("PASS: repository, stable version comparison, digest validation, web release parsing and update source priority");
    }

    private static void reject(Runnable operation) {
        try {
            operation.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Invalid input was accepted");
    }
}
