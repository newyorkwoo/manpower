package com.manpower.locations.dto;

import com.manpower.locations.entity.FenceType;
import java.util.UUID;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;

public record LocationResponse(
        UUID id,
        String code,
        String name,
        String address,
        UUID legalEntityId,
        Point point,
        FenceType fenceType,
        Integer fenceRadiusMeters,
        Polygon fencePolygon,
        boolean auxVerificationRequired,
        String nfcTagId,
        boolean qrCodeEnabled,
        boolean active) {
}
