package com.filmkit.android44.sync;

import org.junit.Test;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class TvLoginPairingServerTest {

    @Test
    public void pairingServer_servesFormRejectsWrongPinAndDeliversUsernamePasswordOnValidPin() throws Exception {
        final AtomicReference<String> receivedAccount = new AtomicReference<>();
        final AtomicReference<String> receivedPassword = new AtomicReference<>();
        final AtomicReference<String> receivedProfile = new AtomicReference<>();
        final AtomicBoolean receivedRegister = new AtomicBoolean(false);
        final CountDownLatch latch = new CountDownLatch(1);

        TvLoginPairingServer server = new TvLoginPairingServer(new TvLoginPairingServer.PairingListener() {
            @Override
            public void onCredentialsReceived(String account, String password, String profileName, boolean registerNew) {
                receivedAccount.set(account);
                receivedPassword.set(password);
                receivedProfile.set(profileName);
                receivedRegister.set(registerNew);
                latch.countDown();
            }
        }, "482913");

        try {
            server.start(0);
            int port = server.getPort();
            assertTrue(port > 0);

            // 1. GET / serves HTML form
            HttpURLConnection getConn = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/").openConnection();
            getConn.setConnectTimeout(3000);
            getConn.setReadTimeout(3000);
            assertEquals(200, getConn.getResponseCode());
            getConn.disconnect();

            // 2. POST /pair with wrong PIN is rejected with HTTP 403
            HttpURLConnection badConn = postPair(port, "pin=000000&mode=login&account=nam123&password=secret123&profile=tv");
            assertEquals(403, badConn.getResponseCode());
            badConn.disconnect();
            assertNull(receivedAccount.get());

            // 3. POST /pair with short password in register mode is rejected with HTTP 400
            HttpURLConnection shortPwdConn = postPair(port, "pin=482913&mode=register&account=nam123&password=123&profile=tv");
            assertEquals(400, shortPwdConn.getResponseCode());
            shortPwdConn.disconnect();
            assertNull(receivedAccount.get());

            // 4. POST /pair with valid PIN succeeds and invokes callback
            HttpURLConnection okConn = postPair(port, "pin=482913&mode=register&account=nam123&password=matkhau123&profile=Phong-Khach");
            assertEquals(200, okConn.getResponseCode());
            okConn.disconnect();

            assertTrue("Pairing listener was not invoked", latch.await(3, TimeUnit.SECONDS));
            assertEquals("nam123", receivedAccount.get());
            assertEquals("matkhau123", receivedPassword.get());
            assertEquals("phong-khach", receivedProfile.get());
            assertTrue(receivedRegister.get());
        } finally {
            server.stop();
        }
    }

    private static HttpURLConnection postPair(int port, String formBody) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/pair").openConnection();
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(3000);
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        byte[] bytes = formBody.getBytes("UTF-8");
        conn.setFixedLengthStreamingMode(bytes.length);
        OutputStream os = conn.getOutputStream();
        try {
            os.write(bytes);
            os.flush();
        } finally {
            os.close();
        }
        return conn;
    }
}
