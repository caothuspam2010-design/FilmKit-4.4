package com.filmkit.android44.update;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AppUpdaterTest {

    @Test
    public void parseUpdateJson_parsesValidManifestAndComparesVersionCode() {
        String json = "{\n"
                + "  \"versionCode\": 29,\n"
                + "  \"versionName\": \"1.9.1\",\n"
                + "  \"apkUrl\": \"https://github.com/caothuspam2010-design/FilmKit-4.4/releases/download/v1.9.1/FilmKit-v1.9.1-Android4.4.apk\",\n"
                + "  \"changelog\": \"- Sửa lỗi nguồn phát\\n- Tối ưu tự động cập nhật\"\n"
                + "}";

        AppUpdater.UpdateInfo info = AppUpdater.parseUpdateJson(json);
        assertNotNull(info);
        assertEquals(29, info.versionCode);
        assertEquals("1.9.1", info.versionName);
        assertEquals(
                "https://github.com/caothuspam2010-design/FilmKit-4.4/releases/download/v1.9.1/FilmKit-v1.9.1-Android4.4.apk",
                info.apkUrl);
        assertTrue(info.changelog.contains("Tối ưu tự động cập nhật"));
        assertTrue(info.isNewerThan(28));
        assertFalse(info.isNewerThan(29));
        assertFalse(info.isNewerThan(30));
    }

    @Test
    public void parseUpdateJson_rejectsMalformedOrIncompletePayloads() {
        assertNull(AppUpdater.parseUpdateJson(null));
        assertNull(AppUpdater.parseUpdateJson("   "));
        assertNull(AppUpdater.parseUpdateJson("<html>404 Not Found</html>"));
        assertNull(AppUpdater.parseUpdateJson("{\"versionCode\": 0, \"versionName\": \"1.0\", \"apkUrl\": \"https://a.com/x.apk\"}"));
        assertNull(AppUpdater.parseUpdateJson("{\"versionCode\": 29, \"versionName\": \"\", \"apkUrl\": \"https://a.com/x.apk\"}"));
        assertNull(AppUpdater.parseUpdateJson("{\"versionCode\": 29, \"versionName\": \"1.9.1\", \"apkUrl\": \"ftp://a.com/x.apk\"}"));
    }

    @Test
    public void urlValidationAndZipMagicCheck_workProperly() {
        assertTrue(AppUpdater.isValidHttpUrl(AppUpdatePrefs.DEFAULT_UPDATE_URL));
        assertTrue(AppUpdatePrefs.DEFAULT_UPDATE_URL.contains("caothuspam2010-design/FilmKit-4.4"));
        assertTrue(AppUpdater.isValidHttpUrl("http://example.com/version.json"));
        assertFalse(AppUpdater.isValidHttpUrl(""));
        assertFalse(AppUpdater.isValidHttpUrl("https://localhost"));
        assertFalse(AppUpdater.isValidHttpUrl("javascript:alert(1)"));

        assertTrue(AppUpdater.hasZipApkMagic(new byte[]{0x50, 0x4B, 0x03, 0x04, 0x14}, 5));
        assertFalse(AppUpdater.hasZipApkMagic("<!DOCTYPE html>".getBytes(), 15));
        assertFalse(AppUpdater.hasZipApkMagic(new byte[]{0x50, 0x4B}, 2));
    }

    @Test
    public void sha256Verification_parsesFieldAndRejectsTamperedFiles() throws Exception {
        java.io.File tmp = java.io.File.createTempFile("filmkit_sha_test", ".bin");
        try {
            java.io.FileOutputStream fos = new java.io.FileOutputStream(tmp);
            try {
                fos.write("FilmKit-APK-Test".getBytes("UTF-8"));
            } finally {
                fos.close();
            }
            String digest = AppUpdater.computeFileSha256(tmp);
            assertEquals(64, digest.length());
            assertTrue(AppUpdater.verifySha256IfProvided(tmp, ""));
            assertTrue(AppUpdater.verifySha256IfProvided(tmp, digest));
            assertTrue(AppUpdater.verifySha256IfProvided(tmp, digest.toUpperCase()));
            assertFalse(AppUpdater.verifySha256IfProvided(tmp, "0000000000000000000000000000000000000000000000000000000000000000"));
            assertFalse(AppUpdater.verifySha256IfProvided(tmp, "short-bad-hex"));

            String json = "{\"versionCode\":33,\"versionName\":\"2.2.0\","
                    + "\"apkUrl\":\"https://github.com/caothuspam2010-design/FilmKit-4.4/releases/download/v2.2.0/FilmKit-v2.2.0-Android4.4.apk\","
                    + "\"sha256\":\"" + digest + "\",\"changelog\":\"Test\"}";
            AppUpdater.UpdateInfo parsed = AppUpdater.parseUpdateJson(json);
            assertNotNull(parsed);
            assertEquals(digest, parsed.sha256);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }
}
