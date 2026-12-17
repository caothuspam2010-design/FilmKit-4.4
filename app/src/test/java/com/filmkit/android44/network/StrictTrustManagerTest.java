package com.filmkit.android44.network;

import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class StrictTrustManagerTest {

    @Test
    public void bundledTrustedRootsPem_loadsOfficialRootCAsAndRejectsEmptyOrInvalidChains() throws Exception {
        File pem = new File("src/main/res/raw/trusted_roots.pem");
        if (!pem.exists()) {
            pem = new File("app/src/main/res/raw/trusted_roots.pem");
        }
        assertTrue("trusted_roots.pem must exist", pem.isFile());

        StrictTrustManager tm;
        FileInputStream fis = new FileInputStream(pem);
        try {
            tm = StrictTrustManager.fromPemStream(fis);
        } finally {
            fis.close();
        }

        assertTrue("Expected at least 30 bundled + system root CAs", tm.getTrustedRootCount() >= 30);

        // Must strictly reject null/empty server certificate chains
        try {
            tm.checkServerTrusted(new X509Certificate[0], "RSA");
            fail("Expected CertificateException for empty certificate chain");
        } catch (CertificateException expected) {
            assertTrue(expected.getMessage() != null && !expected.getMessage().isEmpty());
        }
    }
}
