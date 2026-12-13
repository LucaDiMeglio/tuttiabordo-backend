package com.example.tuttiabordo.backend.service;

import com.example.tuttiabordo.backend.dto.GeoPointDto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Decodificatore del formato standard <em>Google Encoded Polyline</em> (precisione 1e-5, ~1,1 m)
 * usato da {@link UnisaDataSeeder} per popolare e aggiornare i tracciati stradali reali delle
 * linee UNISA senza duplicare blocchi JSON ridondanti.
 */
final class PolylineDecoder {

    private PolylineDecoder() {
    }

    static List<GeoPointDto> decode(String encoded) {
        if (encoded == null || encoded.isEmpty()) {
            throw new IllegalArgumentException("Encoded polyline obbligatoria");
        }
        List<GeoPointDto> points = new ArrayList<>();
        int index = 0;
        int len = encoded.length();
        int lat = 0;
        int lng = 0;

        while (index < len) {
            int[] latRes = nextDelta(encoded, index);
            lat += latRes[0];
            index = latRes[1];

            if (index >= len) {
                throw new IllegalArgumentException("Encoded polyline troncata prima della longitudine");
            }
            int[] lngRes = nextDelta(encoded, index);
            lng += lngRes[0];
            index = lngRes[1];

            points.add(new GeoPointDto(lat / 1e5, lng / 1e5));
        }
        return Collections.unmodifiableList(points);
    }

    private static int[] nextDelta(String encoded, int startIndex) {
        int index = startIndex;
        int len = encoded.length();
        int result = 0;
        int shift = 0;
        int b;
        do {
            if (index >= len) {
                throw new IllegalArgumentException("Encoded polyline troncata");
            }
            b = encoded.charAt(index++) - 63;
            if (b < 0) {
                throw new IllegalArgumentException("Carattere non valido nella polyline");
            }
            result |= (b & 0x1f) << shift;
            shift += 5;
        } while (b >= 0x20);
        int delta = (result & 1) != 0 ? ~(result >> 1) : (result >> 1);
        return new int[]{delta, index};
    }
}
