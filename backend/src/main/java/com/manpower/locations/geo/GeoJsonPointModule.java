package com.manpower.locations.geo;

import org.locationtech.jts.geom.Point;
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
 * (De)serializes JTS {@link Point} as GeoJSON ({@code {"type":"Point","coordinates":[lng,lat]}})
 * so the frontend keeps sending/receiving the same shape it always has -- Jackson has
 * no built-in JTS support, and Hibernate Spatial only handles the JDBC<->JTS side, not
 * JTS<->JSON.
 */
@Component
public class GeoJsonPointModule extends SimpleModule {

    public GeoJsonPointModule() {
        addSerializer(Point.class, new PointSerializer());
        addDeserializer(Point.class, new PointDeserializer());
    }

    private static class PointSerializer extends ValueSerializer<Point> {
        @Override
        public void serialize(Point value, JsonGenerator gen, SerializationContext ctxt) {
            gen.writeStartObject();
            gen.writeStringProperty("type", "Point");
            gen.writeArrayPropertyStart("coordinates");
            gen.writeNumber(value.getX());
            gen.writeNumber(value.getY());
            gen.writeEndArray();
            gen.writeEndObject();
        }
    }

    private static class PointDeserializer extends ValueDeserializer<Point> {
        @Override
        public Point deserialize(JsonParser p, DeserializationContext ctxt) {
            JsonNode node = ctxt.readTree(p);
            JsonNode coordinates = node.get("coordinates");
            double longitude = coordinates.get(0).asDouble();
            double latitude = coordinates.get(1).asDouble();
            return GeoPoints.of(longitude, latitude);
        }
    }
}
