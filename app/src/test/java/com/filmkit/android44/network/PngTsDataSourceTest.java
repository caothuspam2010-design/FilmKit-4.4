package com.filmkit.android44.network;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PngTsDataSourceTest {

    private static final int TS_PACKET_SIZE = 188;

    @Test
    public void findTsSyncOffset_detectsLegacy271AndLargerPngHeadersBeyond4096Bytes() {
        // 1. Legacy 271-byte PNG disguised TS
        byte[] legacy = buildPngWithTsPayload(250, 271);
        assertEquals(271, PngTsDataSource.findTsSyncOffset(legacy, legacy.length));

        // 2. streamvsmov style PNG header: IEND ends at 502, TS starts at 637, plus stray 0x47 at 271
        byte[] streamVsMov = buildPngWithTsPayload(494, 637);
        streamVsMov[271] = 0x47; // Single stray 0x47 without +188/+376 spacing must not false-match
        assertEquals(637, PngTsDataSource.findTsSyncOffset(streamVsMov, streamVsMov.length));

        // 3. Oversized PNG header (> 4096 bytes old cap): IEND ends at 5208, TS starts at 5500
        byte[] oversized = buildPngWithTsPayload(5200, 5500);
        assertEquals(5500, PngTsDataSource.findTsSyncOffset(oversized, oversized.length));

        // 4. Pure PNG with no valid MPEG-TS packets
        byte[] purePng = new byte[1024];
        writePngHeaderAndIend(purePng, 500);
        assertEquals(-1, PngTsDataSource.findTsSyncOffset(purePng, purePng.length));
    }

    private static byte[] buildPngWithTsPayload(int iendOffset, int tsStartOffset) {
        byte[] data = new byte[tsStartOffset + (TS_PACKET_SIZE * 4)];
        writePngHeaderAndIend(data, iendOffset);
        for (int p = 0; p < 4; p++) {
            data[tsStartOffset + (p * TS_PACKET_SIZE)] = 0x47;
        }
        return data;
    }

    private static void writePngHeaderAndIend(byte[] data, int iendOffset) {
        data[0] = (byte) 0x89;
        data[1] = 'P';
        data[2] = 'N';
        data[3] = 'G';
        data[4] = 0x0D;
        data[5] = 0x0A;
        data[6] = 0x1A;
        data[7] = 0x0A;

        data[iendOffset] = 'I';
        data[iendOffset + 1] = 'E';
        data[iendOffset + 2] = 'N';
        data[iendOffset + 3] = 'D';
        data[iendOffset + 4] = (byte) 0xAE;
        data[iendOffset + 5] = 0x42;
        data[iendOffset + 6] = 0x60;
        data[iendOffset + 7] = (byte) 0x82;
    }
}
