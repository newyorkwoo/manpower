package com.manpower.locations.geo;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Polygon;
import org.springframework.stereotype.Component;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

/**
 * (De)serializes JTS {@link Polygon} as GeoJSON single-ring polygons
 * ({@code {"type":"Polygon","coordinates":[[[lng,lat],...]]}}) -- companion to
 * {@link GeoJsonPointModule}. Only the outer ring is handled (no holes); a punch-in
 * geofence has no reason to be a polygon-with-a-hole. This module didn't exist before,
 * which meant {@code Location.fencePolygon} had no working JSON path at all despite
 * {@code LocationCreateRequest}/{@code LocationResponse} both declaring a {@code Polygon}
 * field -- the polygon fence type was silently broken end-to-end.
 */
@Component
public class GeoJsonPolygonModule extends SimpleModule {

    public GeoJsonPolygonModule() {
        addSerializer(Polygon.class, new PolygonSerializer());
        addDeserializer(Polygon.class, new PolygonDeserializer());
    }

    private static class PolygonSerializer extends ValueSerializer<Polygon> {
        @Override
        public void serialize(Polygon value, JsonGenerator gen, SerializationContext ctxt) {
            gen.writeStartObject();
            gen.writeStringProperty("type", "Polygon");
            gen.writeArrayPropertyStart("coordinates");
            gen.writeStartArray();
            for (Coordinate coordinate : value.getExteriorRing().getCoordinates()) {
                gen.writeStartArray();
                gen.writeNumber(coordinate.getX());
                gen.writeNumber(coordinate.getY());
                gen.writeEndArray();
            }
            gen.writeEndArray();
            gen.writeEndArray();
            gen.writeEndObject();
        }
    }

    private static class PolygonDeserializer extends ValueDeserializer<Polygon> {
        @Override
        public Polygon deserialize(JsonParser p, DeserializationContext ctxt) {
            JsonNode node = ctxt.readTree(p);
            JsonNode ring = node.get("coordinates").get(0);
            Coordinate[] coordinates = new Coordinate[ring.size()];
            for (int i = 0; i < ring.size(); i++) {
                JsonNode pair = ring.get(i);
                coordinates[i] = new Coordinate(pair.get(0).asDouble(), pair.get(1).asDouble());
            }
            return GeoPoints.polygonOf(coordinates);
        }
    }
}
