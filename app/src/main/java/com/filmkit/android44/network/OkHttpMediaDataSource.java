package com.filmkit.android44.network;

import android.net.Uri;

import androidx.annotation.Nullable;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.PlaybackException;
import com.google.android.exoplayer2.upstream.BaseDataSource;
import com.google.android.exoplayer2.upstream.DataSourceException;
import com.google.android.exoplayer2.upstream.DataSpec;
import com.google.android.exoplayer2.upstream.HttpDataSource;
import com.google.android.exoplayer2.util.Util;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.ProtocolException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.net.ssl.SSLException;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okhttp3.internal.http2.StreamResetException;

/**
 * Custom HttpDataSource backed by OkHttpClient for ExoPlayer on Android 4.4 KitKat (API 19).
 * Implements ExoPlayer HttpDataSource so all network/read errors map to proper HttpDataSourceException
 * error codes and retry/fallback policies instead of falling through as ERROR_CODE_IO_UNSPECIFIED.
 */
public class OkHttpMediaDataSource extends BaseDataSource implements HttpDataSource {

    private static final int SKIP_BUFFER_SIZE = 4096;

    private final OkHttpClient okHttpClient;
    private final String userAgent;
    @Nullable
    private final RequestProperties defaultRequestProperties;
    private final RequestProperties requestProperties = new RequestProperties();

    @Nullable
    private DataSpec dataSpec;
    @Nullable
    private Call activeCall;
    @Nullable
    private Response response;
    @Nullable
    private InputStream responseByteStream;
    private boolean opened;
    private int responseCode = -1;

    private long bytesToSkip;
    private long bytesSkipped;
    private long bytesToRead;
    private long bytesRead;

    public static class Factory extends BaseFactory {
        private final OkHttpClient okHttpClient;
        private final String userAgent;

        public Factory(OkHttpClient okHttpClient, String userAgent, @Nullable Map<String, String> defaultHeaders) {
            super();
            this.okHttpClient = okHttpClient;
            this.userAgent = userAgent;
            if (defaultHeaders != null && !defaultHeaders.isEmpty()) {
                setDefaultRequestProperties(defaultHeaders);
            }
        }

        @Override
        protected HttpDataSource createDataSourceInternal(RequestProperties defaultRequestProperties) {
            return new OkHttpMediaDataSource(okHttpClient, userAgent, defaultRequestProperties);
        }
    }

    public OkHttpMediaDataSource(OkHttpClient okHttpClient, String userAgent,
                                 @Nullable Map<String, String> defaultHeaders) {
        this(okHttpClient, userAgent, createPropertiesFromMap(defaultHeaders));
    }

    private OkHttpMediaDataSource(OkHttpClient okHttpClient, String userAgent,
                                  @Nullable RequestProperties defaultRequestProperties) {
        super(true);
        this.okHttpClient = okHttpClient;
        this.userAgent = userAgent;
        this.defaultRequestProperties = defaultRequestProperties;
    }

    private static @Nullable RequestProperties createPropertiesFromMap(@Nullable Map<String, String> map) {
        if (map == null || map.isEmpty()) {
            return null;
        }
        RequestProperties props = new RequestProperties();
        props.set(map);
        return props;
    }

    @Override
    public void setRequestProperty(String name, String value) {
        requestProperties.set(name, value);
    }

    @Override
    public void clearRequestProperty(String name) {
        requestProperties.remove(name);
    }

    @Override
    public void clearAllRequestProperties() {
        requestProperties.clear();
    }

    @Override
    public int getResponseCode() {
        return responseCode;
    }

    @Override
    public long open(DataSpec dataSpec) throws HttpDataSourceException {
        this.dataSpec = dataSpec;
        this.bytesSkipped = 0;
        this.bytesToSkip = 0;
        this.bytesRead = 0;
        this.bytesToRead = 0;
        this.responseCode = -1;

        transferInitializing(dataSpec);

        try {
            Response executed = executeWithResilientRetry(dataSpec);
            this.response = executed;
            this.responseCode = executed.code();

            if (!executed.isSuccessful()) {
                String message = executed.message();
                Map<String, List<String>> headers = executed.headers().toMultimap();
                byte[] errorBody = readTruncatedErrorBody(executed.body());
                closeConnectionQuietly();
                if (this.responseCode == 416 && dataSpec.position >= 0) {
                    throw new HttpDataSourceException(
                            new DataSourceException(DataSourceException.POSITION_OUT_OF_RANGE),
                            dataSpec,
                            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                            HttpDataSourceException.TYPE_OPEN);
                }
                throw new InvalidResponseCodeException(
                        this.responseCode,
                        message,
                        null,
                        headers,
                        dataSpec,
                        errorBody);
            }

            ResponseBody responseBody = executed.body();
            if (responseBody == null) {
                closeConnectionQuietly();
                throw new HttpDataSourceException(
                        "Response body is null for " + dataSpec.uri,
                        dataSpec,
                        com.google.android.exoplayer2.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                        HttpDataSourceException.TYPE_OPEN);
            }
            responseByteStream = responseBody.byteStream();

            // Nếu server bỏ qua header Range và trả về 200 OK, cần bỏ qua đúng số byte đã seek
            bytesToSkip = (this.responseCode == 200 && dataSpec.position != 0) ? dataSpec.position : 0;

            if (dataSpec.length != C.LENGTH_UNSET) {
                bytesToRead = dataSpec.length;
            } else {
                long contentLength = responseBody.contentLength();
                if (contentLength >= 0) {
                    bytesToRead = Math.max(0L, contentLength - bytesToSkip);
                } else {
                    bytesToRead = C.LENGTH_UNSET;
                }
            }

            opened = true;
            transferStarted(dataSpec);
            return bytesToRead;
        } catch (HttpDataSourceException e) {
            closeConnectionQuietly();
            throw e;
        } catch (IOException e) {
            closeConnectionQuietly();
            throw HttpDataSourceException.createForIOException(e, dataSpec, HttpDataSourceException.TYPE_OPEN);
        }
    }

    private Response executeWithResilientRetry(DataSpec spec) throws IOException {
        boolean hasForeignReferer = hasForeignRefererHeader(spec);
        Request initialRequest = buildRequest(spec, false, false);
        activeCall = okHttpClient.newCall(initialRequest);

        Response initialResponse;
        try {
            initialResponse = activeCall.execute();
        } catch (IOException firstError) {
            closeConnectionQuietly();
            if (isTransientConnectionFailure(firstError)) {
                Request retryRequest = buildRequest(spec, false, true);
                activeCall = okHttpClient.newCall(retryRequest);
                return activeCall.execute();
            }
            throw firstError;
        }

        int code = initialResponse.code();
        if ((code == 403 || code == 401) && hasForeignReferer) {
            try {
                initialResponse.close();
            } catch (Exception ignored) {
            }
            closeConnectionQuietly();
            Request strippedRefReq = buildRequest(spec, true, false);
            activeCall = okHttpClient.newCall(strippedRefReq);
            return activeCall.execute();
        }
        return initialResponse;
    }

    private Request buildRequest(DataSpec spec, boolean stripForeignReferer, boolean forceConnectionClose) {
        Map<String, String> mergedHeaders = new HashMap<>();
        if (defaultRequestProperties != null) {
            mergedHeaders.putAll(defaultRequestProperties.getSnapshot());
        }
        mergedHeaders.putAll(requestProperties.getSnapshot());
        mergedHeaders.putAll(spec.httpRequestHeaders);

        Request.Builder requestBuilder = new Request.Builder().url(spec.uri.toString());
        String targetUrl = spec.uri.toString();

        boolean hasUserAgent = false;
        boolean hasAcceptEncoding = false;
        for (Map.Entry<String, String> entry : mergedHeaders.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (key == null || value == null) {
                continue;
            }
            String lowerKey = key.toLowerCase(Locale.US);
            if ("referer".equals(lowerKey) || "origin".equals(lowerKey)) {
                if (stripForeignReferer && !SourceUtils.isSameOrSubdomainHost(targetUrl, value)) {
                    continue;
                }
            }
            if ("user-agent".equals(lowerKey)) {
                hasUserAgent = true;
            } else if ("accept-encoding".equals(lowerKey)) {
                hasAcceptEncoding = true;
            }
            requestBuilder.header(key, value);
        }

        if (!hasUserAgent && userAgent != null && !userAgent.isEmpty()) {
            requestBuilder.header("User-Agent", userAgent);
        }
        if (!hasAcceptEncoding && !spec.isFlagSet(DataSpec.FLAG_ALLOW_GZIP)) {
            requestBuilder.header("Accept-Encoding", "identity");
        }
        if (forceConnectionClose) {
            requestBuilder.header("Connection", "close");
        }

        if (spec.position != 0 || spec.length != C.LENGTH_UNSET) {
            String rangeRequest = "bytes=" + spec.position + "-";
            if (spec.length != C.LENGTH_UNSET) {
                rangeRequest += (spec.position + spec.length - 1);
            }
            requestBuilder.header("Range", rangeRequest);
        }

        RequestBody body = null;
        if (spec.httpBody != null) {
            body = RequestBody.create(null, spec.httpBody);
        } else if (spec.httpMethod == DataSpec.HTTP_METHOD_POST) {
            body = RequestBody.create(null, Util.EMPTY_BYTE_ARRAY);
        }
        requestBuilder.method(spec.getHttpMethodString(), body);
        return requestBuilder.build();
    }

    private boolean hasForeignRefererHeader(DataSpec spec) {
        String targetUrl = spec.uri != null ? spec.uri.toString() : "";
        Map<String, String> mergedHeaders = new HashMap<>();
        if (defaultRequestProperties != null) {
            mergedHeaders.putAll(defaultRequestProperties.getSnapshot());
        }
        mergedHeaders.putAll(requestProperties.getSnapshot());
        if (spec.httpRequestHeaders != null) {
            mergedHeaders.putAll(spec.httpRequestHeaders);
        }
        for (Map.Entry<String, String> entry : mergedHeaders.entrySet()) {
            String key = entry.getKey();
            if (key != null && ("referer".equalsIgnoreCase(key) || "origin".equalsIgnoreCase(key))) {
                if (!SourceUtils.isSameOrSubdomainHost(targetUrl, entry.getValue())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isTransientConnectionFailure(IOException e) {
        return e instanceof ProtocolException
                || e instanceof StreamResetException
                || e instanceof EOFException
                || e instanceof SocketTimeoutException
                || e instanceof ConnectException
                || e instanceof SocketException
                || e instanceof SSLException;
    }

    private static byte[] readTruncatedErrorBody(@Nullable ResponseBody body) {
        if (body == null) {
            return Util.EMPTY_BYTE_ARRAY;
        }
        try (InputStream is = body.byteStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[512];
            int total = 0;
            int n;
            while (total < 2048 && (n = is.read(buf)) != -1) {
                out.write(buf, 0, n);
                total += n;
            }
            return out.toByteArray();
        } catch (IOException ignored) {
            return Util.EMPTY_BYTE_ARRAY;
        }
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws HttpDataSourceException {
        if (length == 0) {
            return 0;
        }
        if (responseByteStream == null) {
            return C.RESULT_END_OF_INPUT;
        }

        try {
            skipInternal();

            int bytesToReadNow = length;
            if (bytesToRead != C.LENGTH_UNSET) {
                long bytesRemaining = bytesToRead - bytesRead;
                if (bytesRemaining <= 0) {
                    return C.RESULT_END_OF_INPUT;
                }
                bytesToReadNow = (int) Math.min(length, bytesRemaining);
            }

            int read = responseByteStream.read(buffer, offset, bytesToReadNow);
            if (read == -1) {
                if (bytesToRead != C.LENGTH_UNSET && bytesToRead != bytesRead) {
                    throw new EOFException("Stream ended after " + bytesRead + " of " + bytesToRead + " bytes");
                }
                return C.RESULT_END_OF_INPUT;
            }

            bytesRead += read;
            bytesTransferred(read);
            return read;
        } catch (HttpDataSourceException e) {
            throw e;
        } catch (IOException e) {
            throw HttpDataSourceException.createForIOException(
                    e, Util.castNonNull(dataSpec), HttpDataSourceException.TYPE_READ);
        }
    }

    private void skipInternal() throws IOException {
        if (bytesSkipped == bytesToSkip) {
            return;
        }
        byte[] skipBuffer = new byte[SKIP_BUFFER_SIZE];
        while (bytesSkipped < bytesToSkip) {
            int readLength = (int) Math.min(bytesToSkip - bytesSkipped, skipBuffer.length);
            int read = Util.castNonNull(responseByteStream).read(skipBuffer, 0, readLength);
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedIOException();
            }
            if (read == -1) {
                throw new EOFException("Skipped " + bytesSkipped + " of " + bytesToSkip + " bytes");
            }
            bytesSkipped += read;
            bytesTransferred(read);
        }
    }

    @Nullable
    @Override
    public Uri getUri() {
        return response != null ? Uri.parse(response.request().url().toString())
                : (dataSpec != null ? dataSpec.uri : null);
    }

    @Override
    public Map<String, List<String>> getResponseHeaders() {
        return response != null ? response.headers().toMultimap() : Collections.<String, List<String>>emptyMap();
    }

    @Override
    public void close() throws HttpDataSourceException {
        if (opened) {
            opened = false;
            transferEnded();
        }
        closeConnectionQuietly();
    }

    private void closeConnectionQuietly() {
        if (responseByteStream != null) {
            try {
                responseByteStream.close();
            } catch (IOException ignored) {
            }
            responseByteStream = null;
        }
        if (response != null) {
            try {
                response.close();
            } catch (Exception ignored) {
            }
            response = null;
        }
        if (activeCall != null) {
            try {
                activeCall.cancel();
            } catch (Exception ignored) {
            }
            activeCall = null;
        }
    }
}
