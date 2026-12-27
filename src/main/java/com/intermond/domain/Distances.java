package com.intermond.domain;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;

/** Rough road distances between towns: straight line x 1.3, from the towns in towns.csv. */
public final class Distances {

    private static final Map<String, double[]> TOWNS = load();

    private Distances() {
    }

    /** Places are written as "Town, CC". Empty if a place is blank or unknown. */
    public static OptionalInt km(String from, String to) {
        double[] a = find(from);
        double[] b = find(to);
        if (a == null || b == null) {
            return OptionalInt.empty();
        }
        double lat1 = Math.toRadians(a[0]);
        double lat2 = Math.toRadians(b[0]);
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(b[1] - a[1]);
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double straight = 2 * 6371 * Math.asin(Math.sqrt(h));
        return OptionalInt.of((int) Math.round(straight * 1.3));
    }

    private static double[] find(String place) {
        if (place == null || place.isBlank()) {
            return null;
        }
        int comma = place.lastIndexOf(',');
        String town = comma < 0 ? place : place.substring(0, comma);
        String country = comma < 0 ? "" : place.substring(comma + 1);
        return TOWNS.get(key(town, country));
    }

    private static String key(String town, String country) {
        return town.trim().toLowerCase(Locale.ROOT) + "|" + country.trim().toLowerCase(Locale.ROOT);
    }

    /** Lines look like "Sofia|София,BG,42.70,23.32"; each name and alias is a key. */
    private static Map<String, double[]> load() {
        Map<String, double[]> towns = new HashMap<>();
        var stream = Distances.class.getResourceAsStream("/towns.csv");
        if (stream == null) {
            throw new IllegalStateException("towns.csv is missing");
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null; ) {
                String[] fields = line.split(",");
                if (fields.length < 4) {
                    continue;
                }
                double[] position = {Double.parseDouble(fields[2].trim()), Double.parseDouble(fields[3].trim())};
                for (String name : fields[0].split("\\|")) {
                    towns.put(key(name, fields[1]), position);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return towns;
    }
}
