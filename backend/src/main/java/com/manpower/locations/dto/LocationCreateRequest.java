package com.manpower.locations.dto;

import com.manpower.locations.entity.FenceType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;

/** auxVerificationRequired/qrCodeEnabled are boxed Boolean, not primitive -- callers (including older test bodies) that omit them entirely must not fail JSON binding; LocationService treats a missing value as false. */
public record LocationCreateRequest(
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
        Boolean qrCodeEnabled) {
}
