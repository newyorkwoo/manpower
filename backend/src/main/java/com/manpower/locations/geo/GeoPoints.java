package com.manpower.locations.geo;

import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;

/** WGS84 (SRID 4326) JTS geometry helpers -- every Point/Polygon in this codebase must carry this SRID for Hibernate Spatial/PostGIS to agree on units. */
public final class GeoPoints {

    public static final int SRID = 4326;
    private static final GeometryFactory FACTORY = new GeometryFactory(new PrecisionModel(), SRID);

    private GeoPoints() {
    }

    public static Point of(double longitude, double latitude) {
        return FACTORY.createPoint(new org.locationtech.jts.geom.Coordinate(longitude, latitude));
    }

    public static GeometryFactory factory() {
        return FACTORY;
    }
}
