package com.filmkit.android44.network;

import android.net.Uri;
import android.util.Log;

import androidx.annotation.Nullable;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.upstream.DataSource;
import com.google.android.exoplayer2.upstream.DataSpec;
import com.google.android.exoplayer2.upstream.TransferListener;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * PngTsDataSource: Tách bỏ phần header PNG ngụy trang (thường 271-637+ bytes) của các phân đoạn video
 * để chuyển thành luồng MPEG-TS nguyên bản, đồng thời cho đi thẳng ngay với luồng không phải PNG.
 */
public class PngTsDataSource implements DataSource {
    private static final String TAG = "PngTsDataSource";
    private static final int PNG_HEADER_SIZE = 271;
    private static final int TS_PACKET_SIZE = 188;
    private static final int TS_SYNC_BYTE = 0x47;
    private static final int INITIAL_READ_BUFFER_SIZE = 4096;
    private static final int MAX_PNG_PROBE_SIZE = 65536;

    private final DataSource upstream;
    private boolean headerChecked = false;
    private boolean upstreamEof = false;
    private byte[] pendingBytes = null;
    private int pendingOffset = 0;
    private int pendingLength = 0;

    public static class Factory implements DataSource.Factory {
        private final DataSource.Factory upstreamFactory;

        public Factory(DataSource.Factory upstreamFactory) {
            this.upstreamFactory = upstreamFactory;
        }

        @Override
        public DataSource createDataSource() {
            return new PngTsDataSource(upstreamFactory.createDataSource());
        }
    }

    public PngTsDataSource(DataSource upstream) {
        this.upstream = upstream;
    }

    @Override
    public void addTransferListener(TransferListener transferListener) {
        if (upstream != null) {
            upstream.addTransferListener(transferListener);
        }
    }

    @Override
    public long open(DataSpec dataSpec) throws IOException {
        String uriStr = dataSpec.uri != null ? dataSpec.uri.toString() : "";
        boolean bypassProbe = (dataSpec.position != 0) || SourceUtils.shouldBypassPngTsProbe(uriStr);
        headerChecked = bypassProbe;
        upstreamEof = false;
        pendingBytes = null;
        pendingOffset = 0;
        pendingLength = 0;

        long upstreamLength = upstream.open(dataSpec);
        return bypassProbe ? upstreamLength : C.LENGTH_UNSET;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        if (length == 0) {
            return 0;
        }

        // 1. Trả về dữ liệu còn lại trong bộ đệm pending
        if (pendingBytes != null && pendingLength > 0) {
            int toCopy = Math.min(length, pendingLength);
            System.arraycopy(pendingBytes, pendingOffset, buffer, offset, toCopy);
            pendingOffset += toCopy;
            pendingLength -= toCopy;
            if (pendingLength == 0) {
                pendingBytes = null;
                pendingOffset = 0;
            }
            return toCopy;
        }

        // 2. Dò header PNG ở lần đọc đầu tiên (nhanh cho luồng bình thường, mở rộng tới 64KB nếu là PNG)
        if (!headerChecked) {
            headerChecked = true;

            byte[] probeBuffer = new byte[INITIAL_READ_BUFFER_SIZE];
            int probeRead = 0;

            while (probeRead < 4) {
                int read = upstream.read(probeBuffer, probeRead, probeBuffer.length - probeRead);
                if (read == C.RESULT_END_OF_INPUT) {
                    upstreamEof = true;
                    break;
                }
                if (read == 0) {
                    break;
                }
                probeRead += read;
            }

            if (probeRead <= 0) {
                return C.RESULT_END_OF_INPUT;
            }

            int startOffset = 0;
            if (isPngHeader(probeBuffer, probeRead)) {
                int tsSyncOffset = findTsSyncOffset(probeBuffer, probeRead);
                while (tsSyncOffset < 0 && !upstreamEof && probeRead < MAX_PNG_PROBE_SIZE) {
                    if (probeRead == probeBuffer.length) {
                        int newCap = Math.min(MAX_PNG_PROBE_SIZE, probeBuffer.length * 2);
                        probeBuffer = Arrays.copyOf(probeBuffer, newCap);
                    }
                    int read = upstream.read(probeBuffer, probeRead, probeBuffer.length - probeRead);
                    if (read == C.RESULT_END_OF_INPUT) {
                        upstreamEof = true;
                        break;
                    }
                    if (read <= 0) {
                        break;
                    }
                    probeRead += read;
                    tsSyncOffset = findTsSyncOffset(probeBuffer, probeRead);
                }

                if (tsSyncOffset > 0) {
                    Log.d(TAG, "Đã tách header PNG " + tsSyncOffset + " bytes -> MPEG-TS nguyên bản");
                    startOffset = tsSyncOffset;
                }
            }

            int validBytes = probeRead - startOffset;
            if (validBytes <= 0) {
                return upstreamEof ? C.RESULT_END_OF_INPUT : upstream.read(buffer, offset, length);
            }

            int toReturn = Math.min(length, validBytes);
            System.arraycopy(probeBuffer, startOffset, buffer, offset, toReturn);

            int remaining = validBytes - toReturn;
            if (remaining > 0) {
                pendingBytes = new byte[remaining];
                System.arraycopy(probeBuffer, startOffset + toReturn, pendingBytes, 0, remaining);
                pendingOffset = 0;
                pendingLength = remaining;
            }
            return toReturn;
        }

        // 3. Nếu upstream đã chạm EOF ở bước dò header thì trả về kết thúc luồng ngay
        if (upstreamEof) {
            return C.RESULT_END_OF_INPUT;
        }

        // 4. Các lần đọc tiếp theo chuyển thẳng cho upstream
        return upstream.read(buffer, offset, length);
    }

    private static boolean isPngHeader(byte[] data, int len) {
        return len >= 4
                && (data[0] & 0xFF) == 0x89
                && data[1] == 'P'
                && data[2] == 'N'
                && data[3] == 'G';
    }

    static int findTsSyncOffset(byte[] data, int len) {
        if (isValidTsSync(data, PNG_HEADER_SIZE, len)) {
            return PNG_HEADER_SIZE;
        }

        int iendOffset = findPngIendOffset(data, len);
        int maxScan = len - TS_PACKET_SIZE;
        if (iendOffset > 0 && iendOffset <= maxScan) {
            for (int i = iendOffset; i <= maxScan; i++) {
                if (isValidTsSync(data, i, len)) {
                    return i;
                }
            }
        }

        for (int i = 8; i <= maxScan; i++) {
            if (isValidTsSync(data, i, len)) {
                return i;
            }
        }
        return -1;
    }

    private static int findPngIendOffset(byte[] data, int len) {
        if (data == null || len < 16) return -1;
        for (int i = 8; i <= len - 8; i++) {
            if (data[i] == 'I' && data[i + 1] == 'E' && data[i + 2] == 'N' && data[i + 3] == 'D'
                    && (data[i + 4] & 0xFF) == 0xAE && data[i + 5] == 0x42
                    && data[i + 6] == 0x60 && (data[i + 7] & 0xFF) == 0x82) {
                return i + 8;
            }
        }
        return -1;
    }

    private static boolean isValidTsSync(byte[] data, int pos, int len) {
        if (pos < 0 || pos >= len || (data[pos] & 0xFF) != TS_SYNC_BYTE) {
            return false;
        }
        if (pos + TS_PACKET_SIZE >= len) {
            return false;
        }
        if ((data[pos + TS_PACKET_SIZE] & 0xFF) != TS_SYNC_BYTE) {
            return false;
        }
        if (pos + (TS_PACKET_SIZE * 2) < len) {
            return (data[pos + (TS_PACKET_SIZE * 2)] & 0xFF) == TS_SYNC_BYTE;
        }
        return true;
    }

    @Nullable
    @Override
    public Uri getUri() {
        return upstream != null ? upstream.getUri() : null;
    }

    @Override
    public Map<String, List<String>> getResponseHeaders() {
        return upstream != null ? upstream.getResponseHeaders() : Collections.<String, List<String>>emptyMap();
    }

    @Override
    public void close() throws IOException {
        pendingBytes = null;
        pendingOffset = 0;
        pendingLength = 0;
        headerChecked = false;
        upstreamEof = false;
        if (upstream != null) {
            upstream.close();
        }
    }
}
