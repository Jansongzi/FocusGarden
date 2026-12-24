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
        var githubOnly = new GitHubUpdates.Release("v1.6.9", "", List.of());
        if (GitHubUpdates.latestUpdate("1.6.8", () -> domestic, () -> githubOnly) != githubOnly)
            throw new AssertionError("An equal Gitee version must not hide a GitHub-only update");
        if (GitHubUpdates.latestUpdate("1.6.8", () -> domestic, () -> {
            throw new IOException("GitHub unavailable");
        }) != domestic)
            throw new AssertionError("An equal Gitee version still confirms current if GitHub is unavailable");
        if (GitHubUpdates.latestUpdate("1.6.7", () -> domestic, () -> {
            throw new IOException("GitHub unavailable");
        }) != domestic)
            throw new AssertionError("Domestic update must still be used when GitHub is unavailable");
        if (GitHubUpdates.latestUpdate("1.6.7", () -> domestic, () -> githubOnly) != githubOnly)
            throw new AssertionError("A newer GitHub version must beat a lagging Gitee version");
        var sameGithub = new GitHubUpdates.Release("v1.6.8", "", List.of());
        if (GitHubUpdates.latestUpdate("1.6.7", () -> domestic, () -> sameGithub) != domestic)
            throw new AssertionError("Domestic update remains preferred when versions match");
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

        if (!GitHubUpdates.isPendingUpToDate("1.8.2", "1.8.3", "v1.8.3"))
            throw new AssertionError("Matching pending APK must satisfy release");
        if (!GitHubUpdates.isPendingUpToDate("1.8.2", "v1.8.3", "1.8.3"))
            throw new AssertionError("Version prefix differences must still match");
        if (!GitHubUpdates.isPendingUpToDate("1.8.2", "1.8.4", "v1.8.3"))
            throw new AssertionError("Newer pending APK must satisfy older release");
        if (GitHubUpdates.isPendingUpToDate("1.8.2", "1.8.3", "v1.8.4"))
            throw new AssertionError("Outdated pending APK must not satisfy newer release");
        if (GitHubUpdates.isPendingUpToDate("1.8.3", "1.8.3", "v1.8.3"))
            throw new AssertionError("Already-installed version must not count as pending");
        if (GitHubUpdates.isPendingUpToDate("1.8.2", "1.8.3", "v1.8.3", "a".repeat(64), "b".repeat(64)))
            throw new AssertionError("Mismatched SHA-256 pending APK must not be reused");
        if (!GitHubUpdates.isPendingUpToDate("1.8.2", "1.8.3", "v1.8.3", "a".repeat(64), "A".repeat(64)))
            throw new AssertionError("Matching SHA-256 pending APK should be reused case-insensitively");
        if (GitHubUpdates.isPendingUpToDate("1.8.2", "", "v1.8.3")
                || GitHubUpdates.isPendingUpToDate("1.8.2", null, "v1.8.3")
                || GitHubUpdates.isPendingUpToDate("1.8.2", "bad", "v1.8.3"))
            throw new AssertionError("Invalid pending version must be rejected");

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
