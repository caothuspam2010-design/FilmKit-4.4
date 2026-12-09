package com.filmkit.android44.network;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class TLSSocketFactoryTest {

    @Test
    public void filterCiphers_removesFallbackAndWeakSuitesWhileKeepingModernGcm() {
        String[] raw = {
                "TLS_AES_128_GCM_SHA256",
                "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256",
                "TLS_FALLBACK_SCSV",
                "SSL_RSA_WITH_NULL_SHA",
                "TLS_DH_anon_WITH_AES_128_CBC_SHA",
                "SSL_RSA_EXPORT_WITH_RC4_40_MD5"
        };

        List<String> filtered = Arrays.asList(TLSSocketFactory.filterCiphers(raw));
        assertTrue(filtered.contains("TLS_AES_128_GCM_SHA256"));
        assertTrue(filtered.contains("TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256"));
        assertFalse(filtered.contains("TLS_FALLBACK_SCSV"));
        assertFalse(filtered.contains("SSL_RSA_WITH_NULL_SHA"));
        assertFalse(filtered.contains("TLS_DH_anon_WITH_AES_128_CBC_SHA"));
        assertFalse(filtered.contains("SSL_RSA_EXPORT_WITH_RC4_40_MD5"));
    }

    @Test
    public void createModernSslContext_initializesSuccessfullyWithTls12Or13() throws Exception {
        SSLContext ctx = TLSSocketFactory.createModernSslContext(new TrustManager[]{new TrustAllManager()});
        assertNotNull(ctx);
        assertTrue("TLSv1.3".equals(ctx.getProtocol()) || "TLSv1.2".equals(ctx.getProtocol()) || "TLS".equals(ctx.getProtocol()));

        TLSSocketFactory factory = new TLSSocketFactory(ctx);
        assertNotNull(factory.getDefaultCipherSuites());
        assertTrue(factory.getDefaultCipherSuites().length > 0);
    }
}
