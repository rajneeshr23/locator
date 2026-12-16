package com.locator.navigation.provider;

import com.locator.navigation.dto.CoordinateDto;

import java.util.List;

public final class PolylineEncoder {

    private PolylineEncoder() {
    }

    public static String encode(List<CoordinateDto> points) {
        StringBuilder result = new StringBuilder();
        long prevLat = 0;
        long prevLon = 0;
        for (CoordinateDto point : points) {
            long lat = Math.round(point.latitude() * 1e5);
            long lon = Math.round(point.longitude() * 1e5);
            encodeSigned(lat - prevLat, result);
            encodeSigned(lon - prevLon, result);
            prevLat = lat;
            prevLon = lon;
        }
        return result.toString();
    }

    private static void encodeSigned(long value, StringBuilder result) {
        long shifted = value < 0 ? ~(value << 1) : (value << 1);
        while (shifted >= 0x20) {
            int nextValue = (int) ((0x20 | (shifted & 0x1f)) + 63);
            result.append((char) nextValue);
            shifted >>= 5;
        }
        result.append((char) (shifted + 63));
    }
}
