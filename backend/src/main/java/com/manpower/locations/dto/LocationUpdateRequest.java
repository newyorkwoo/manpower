package com.manpower.locations.dto;

import com.manpower.locations.entity.FenceType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;

/** All Boolean fields are boxed, not primitive -- a caller that omits one must not fail JSON binding; LocationService treats a missing auxVerificationRequired/qrCodeEnabled as false and a missing active as true (an update call implies the location stays in use unless the caller explicitly deactivates it). */
public record LocationUpdateRequest(
        @NotBlank String code,
        @NotBlank String name,
        String address,
        @NotNull UUID legalEntityId,
        @NotNull Point point,
        @NotNull FenceType fenceType,
        @Min(50) @Max(200) Integer fenceRadiusMeters,
        Polygon fencePolygon,
        Boolean auxVerificationRequired,
        String nfcTagId,
        Boolean qrCodeEnabled,
        Boolean active) {
}
