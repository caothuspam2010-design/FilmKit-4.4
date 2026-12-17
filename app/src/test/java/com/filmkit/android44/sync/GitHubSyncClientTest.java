package com.filmkit.android44.sync;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class GitHubSyncClientTest {

    @Test
    public void profileFileNameAndScopes_normalizeAndValidateCorrectly() {
        assertEquals("filmkit_backup_default.json", GitHubSyncClient.buildBackupFileName(""));
        assertEquals("filmkit_backup_default.json", GitHubSyncClient.buildBackupFileName(null));
        assertEquals("filmkit_backup_phong-khach.json", GitHubSyncClient.buildBackupFileName(" Phong-Khach! "));

        assertTrue(GitHubSyncClient.hasGistScopeIfReported("repo, gist, read:org"));
        assertTrue(GitHubSyncClient.hasGistScopeIfReported("gist"));
        assertFalse(GitHubSyncClient.hasGistScopeIfReported("repo, user"));
        // Fine-grained tokens omit X-OAuth-Scopes header
        assertTrue(GitHubSyncClient.hasGistScopeIfReported(""));
    }

    @Test
    public void parsers_extractUserGistIdAndDeviceFlowPayloads() {
        GitHubSyncClient.AccountInfo user = GitHubSyncClient.parseUserJson(
                "{\"login\":\"caothuspam2010-design\",\"name\":\"FilmKit User\"}", "gist");
        assertNotNull(user);
        assertEquals("caothuspam2010-design", user.username);
        assertEquals("FilmKit User", user.displayName);

        String gistListJson = "["
                + "{\"id\":\"other123\",\"description\":\"unrelated\",\"files\":{\"notes.txt\":{}}},"
                + "{\"id\":\"backup789\",\"description\":\"" + GitHubSyncClient.GIST_DESCRIPTION
                + "\",\"files\":{\"filmkit_backup_default.json\":{}}}"
                + "]";
        assertEquals("backup789",
                GitHubSyncClient.findBackupGistIdFromListJson(gistListJson, "filmkit_backup_default.json"));
        assertNull(GitHubSyncClient.findBackupGistIdFromListJson("[]", "filmkit_backup_default.json"));

        GitHubSyncClient.DeviceCodeResponse code = GitHubSyncClient.parseDeviceCodeJson(
                "{\"device_code\":\"dev_abc\",\"user_code\":\"WDJB-MJHT\","
                        + "\"verification_uri\":\"https://github.com/login/device\",\"expires_in\":900,\"interval\":5}");
        assertNotNull(code);
        assertEquals("WDJB-MJHT", code.userCode);
        assertEquals("dev_abc", code.deviceCode);

        GitHubSyncClient.DevicePollResult pending = GitHubSyncClient.parseDevicePollJson(
                "{\"error\":\"authorization_pending\"}");
        assertEquals("", pending.accessToken);
        assertEquals("authorization_pending", pending.errorCode);

        GitHubSyncClient.DevicePollResult granted = GitHubSyncClient.parseDevicePollJson(
                "{\"access_token\":\"gho_test_token_123\"}");
        assertEquals("gho_test_token_123", granted.accessToken);
    }
}
