package com.filmkit.android44.sync;

import com.filmkit.android44.model.WatchHistoryItem;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class FirebaseSyncClientTest {

    @Test
    public void normalizeAccountToEmail_convertsUsernameAndKeepsRealEmail() {
        assertEquals("nam123@filmkit.app", FirebaseSyncClient.normalizeAccountToEmail("  Nam123  "));
        assertEquals("tv_phong.khach-1@filmkit.app", FirebaseSyncClient.normalizeAccountToEmail("TV_Phong.Khach-1"));
        assertEquals("caothu@gmail.com", FirebaseSyncClient.normalizeAccountToEmail("CaoThu@Gmail.com"));
    }

    @Test
    public void normalizeAccountToEmail_rejectsInvalidInputs() {
        String[] badInputs = {"", "  ", "ab", "user@bad", "ten co dau tiếng việt"};
        for (String bad : badInputs) {
            try {
                FirebaseSyncClient.normalizeAccountToEmail(bad);
                fail("Expected IllegalArgumentException for: " + bad);
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage() != null && !expected.getMessage().isEmpty());
            }
        }
    }

    @Test
    public void toDisplayUsername_stripsVirtualDomainOnly() {
        assertEquals("nam123", FirebaseSyncClient.toDisplayUsername("nam123@filmkit.app"));
        assertEquals("caothu@gmail.com", FirebaseSyncClient.toDisplayUsername("caothu@gmail.com"));
    }

    @Test
    public void parsePasswordAuthResponse_andRefreshResponse_extractSessionFields() throws Exception {
        long now = 1_700_000_000_000L;
        String signInJson = "{"
                + "\"localId\":\"uid_abc_123\","
                + "\"email\":\"nam123@filmkit.app\","
                + "\"idToken\":\"id_tok_1\","
                + "\"refreshToken\":\"ref_tok_1\","
                + "\"expiresIn\":\"3600\""
                + "}";
        FirebaseSyncClient.AuthSession session = FirebaseSyncClient.parsePasswordAuthResponse(signInJson, now);
        assertEquals("uid_abc_123", session.uid);
        assertEquals("nam123@filmkit.app", session.email);
        assertEquals("nam123", session.username);
        assertEquals("id_tok_1", session.idToken);
        assertEquals("ref_tok_1", session.refreshToken);
        assertEquals(now + 3_600_000L, session.expiresAtMs);

        String refreshJson = "{"
                + "\"user_id\":\"uid_abc_123\","
                + "\"id_token\":\"id_tok_2\","
                + "\"refresh_token\":\"ref_tok_2\","
                + "\"expires_in\":\"3600\""
                + "}";
        FirebaseSyncClient.AuthSession refreshed =
                FirebaseSyncClient.parseRefreshTokenResponse(refreshJson, session.email, now + 10_000L);
        assertEquals("uid_abc_123", refreshed.uid);
        assertEquals("nam123", refreshed.username);
        assertEquals("id_tok_2", refreshed.idToken);
        assertEquals("ref_tok_2", refreshed.refreshToken);
    }

    @Test
    public void isTokenExpiringSoon_triggersWithinFiveMinuteSkew() {
        long now = 1_700_000_000_000L;
        assertTrue(FirebaseSyncClient.isTokenExpiringSoon(0L, now));
        assertTrue(FirebaseSyncClient.isTokenExpiringSoon(now + 4 * 60_000L, now));
        assertFalse(FirebaseSyncClient.isTokenExpiringSoon(now + 10 * 60_000L, now));
    }

    @Test
    public void firestoreDocument_roundTripsSyncSnapshotCleanly() {
        SyncSnapshot snap = new SyncSnapshot();
        snap.exportedAt = 1_700_000_123_000L;
        snap.accountName = "nam123";
        snap.profileName = "phong-khach";
        WatchHistoryItem item = new WatchHistoryItem();
        item.setSlug("yanhh3dyou_muc-than-ky");
        item.setMovieName("Mục Thần Ký");
        item.setEpisodeName("Tập 115");
        item.setEpisodeSlug("tap-115");
        item.setPositionMs(540_000L);
        item.setDurationMs(1_200_000L);
        item.setUpdatedAt(1_700_000_123_000L);
        snap.history = Collections.singletonList(item);

        String payload = FirebaseSyncClient.buildBoundedPayloadJson(snap);
        String docJson = FirebaseSyncClient.buildFirestoreDocumentJson(
                "uid_abc_123", "nam123", "phong-khach", 1_700_000_123_000L, payload);

        assertTrue(docJson.contains("\"uid\":{\"stringValue\":\"uid_abc_123\"}"));
        assertTrue(docJson.contains("\"schemaVersion\":{\"integerValue\":\"1\"}"));

        SyncSnapshot decoded = FirebaseSyncClient.parseFirestoreBackupDocument(docJson);
        assertNotNull(decoded);
        assertEquals("nam123", decoded.accountName);
        assertEquals("phong-khach", decoded.profileName);
        assertEquals(1, decoded.history.size());
        assertEquals("yanhh3dyou_muc-than-ky", decoded.history.get(0).getSlug());
        assertEquals(540_000L, decoded.history.get(0).getPositionMs());
    }

    @Test
    public void errorExtractionAndMapping_returnsFriendlyVietnameseMessages() {
        String errBody = "{\"error\":{\"code\":400,\"message\":\"EMAIL_EXISTS\"}}";
        assertEquals("EMAIL_EXISTS", FirebaseSyncClient.extractFirebaseErrorCode(errBody));
        assertTrue(FirebaseSyncClient.mapFirebaseErrorMessage("EMAIL_EXISTS", "fallback")
                .contains("đã được đăng ký"));
        assertTrue(FirebaseSyncClient.mapFirebaseErrorMessage("INVALID_LOGIN_CREDENTIALS", "fallback")
                .contains("Sai tên tài khoản hoặc mật khẩu"));
        assertTrue(FirebaseSyncClient.mapFirebaseErrorMessage("WEAK_PASSWORD : Password should be at least 6 characters", "fallback")
                .contains("ít nhất 6 ký tự"));
        assertTrue(FirebaseSyncClient.mapFirebaseErrorMessage("CREDENTIAL_TOO_OLD_LOGIN_AGAIN", "fallback")
                .contains("đăng xuất và đăng nhập lại"));
    }

    @Test
    public void parseProfileListResponse_extractsAndSortsCloudProfiles() {
        String listJson = "{\"documents\":["
                + "{\"name\":\"projects/filmkit-sync/databases/(default)/documents/users/u1/profiles/phong-khach\","
                + "\"fields\":{\"profileName\":{\"stringValue\":\"phong-khach\"},\"updatedAt\":{\"integerValue\":\"1700000500000\"},"
                + "\"payloadJson\":{\"stringValue\":\"{\\\"history\\\":[{\\\"slug\\\":\\\"m1\\\"}],\\\"favorites\\\":[]}\"}}},"
                + "{\"name\":\"projects/filmkit-sync/databases/(default)/documents/users/u1/profiles/default\","
                + "\"fields\":{\"profileName\":{\"stringValue\":\"default\"},\"updatedAt\":{\"integerValue\":\"1700000100000\"},"
                + "\"payloadJson\":{\"stringValue\":\"{\\\"history\\\":[],\\\"favorites\\\":[{\\\"slug\\\":\\\"f1\\\"},{\\\"slug\\\":\\\"f2\\\"}]}\"}}}"
                + "]}";
        java.util.List<FirebaseSyncClient.ProfileSummary> list = FirebaseSyncClient.parseProfileListResponse(listJson);
        assertEquals(2, list.size());
        // default profile is always sorted first
        assertEquals("default", list.get(0).profileName);
        assertEquals(0, list.get(0).historyCount);
        assertEquals(2, list.get(0).favoriteCount);
        assertEquals("phong-khach", list.get(1).profileName);
        assertEquals(1, list.get(1).historyCount);
        assertTrue(FirebaseSyncClient.isVirtualUsernameEmail("nam123@filmkit.app"));
        assertFalse(FirebaseSyncClient.isVirtualUsernameEmail("nam123@gmail.com"));
    }
}
