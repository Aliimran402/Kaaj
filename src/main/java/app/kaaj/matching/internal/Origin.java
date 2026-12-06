package app.kaaj.matching.internal;

/**
 * Where distances are measured from: a point picked on the map, or the home area of a signed-in job seeker's profile
 * (M1-2). {@code area} is the place's name, when it has one ("Mirpur 10").
 */
record Origin(double latitude, double longitude, Source source, String area) {

    enum Source { MAP, HOME }

    static Origin map(double latitude, double longitude) {
        return new Origin(latitude, longitude, Source.MAP, null);
    }

    static Origin home(double latitude, double longitude, String area) {
        return new Origin(latitude, longitude, Source.HOME, area);
    }
}
