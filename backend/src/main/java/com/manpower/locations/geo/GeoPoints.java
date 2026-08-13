package com.manpower.locations.geo;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;

/** WGS84 (SRID 4326) JTS geometry helpers -- every Point/Polygon in this codebase must carry this SRID for Hibernate Spatial/PostGIS to agree on units. */
public final class GeoPoints {

    public static final int SRID = 4326;
    private static final GeometryFactory FACTORY = new GeometryFactory(new PrecisionModel(), SRID);

    private GeoPoints() {
    }

    public static Point of(double longitude, double latitude) {
        return FACTORY.createPoint(new Coordinate(longitude, latitude));
    }

    /** Auto-closes the ring (first coordinate repeated as last) if the caller didn't -- GeoJSON producers commonly omit this and JTS requires a closed LinearRing. */
    public static Polygon polygonOf(Coordinate[] ring) {
        Coordinate[] closed = ring;
        if (ring.length < 3 || !ring[0].equals2D(ring[ring.length - 1])) {
            closed = new Coordinate[ring.length + 1];
            System.arraycopy(ring, 0, closed, 0, ring.length);
            closed[ring.length] = ring[0];
        }
        return FACTORY.createPolygon(closed);
    }

    public static GeometryFactory factory() {
        return FACTORY;
    }
}
