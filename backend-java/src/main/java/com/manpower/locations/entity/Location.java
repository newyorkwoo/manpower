package com.manpower.locations.entity;

import com.manpower.common.entity.EffectiveDateEntity;
import com.manpower.organizations.entity.LegalEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "locations_location")
public class Location extends EffectiveDateEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "legal_entity_id", nullable = false)
    private LegalEntity legalEntity;

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String address = "";

    /**
     * geography, not geometry -- ST_DWithin needs geography semantics for its radius
     * argument to mean meters (see GeofencingService). Hibernate Spatial's default
     * mapping for a plain JTS type is geometry, so this must be explicit or schema
     * validation fails against the geography column in V1__baseline.sql.
     */
    @Column(nullable = false, columnDefinition = "geography(Point,4326)")
    private Point point;

    @Enumerated(EnumType.STRING)
    @Column(name = "fence_type", nullable = false, length = 16)
    private FenceType fenceType;

    @Column(name = "fence_radius_meters")
    private Integer fenceRadiusMeters;

    @Column(name = "fence_polygon", columnDefinition = "geography(Polygon,4326)")
    private Polygon fencePolygon;

    @Column(name = "aux_verification_required", nullable = false)
    private boolean auxVerificationRequired = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "aux_logic", length = 8)
    private AuxLogic auxLogic;

    @Column(name = "nfc_tag_id", length = 64)
    private String nfcTagId;

    @Column(name = "qr_code_enabled", nullable = false)
    private boolean qrCodeEnabled = false;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    public static Location circleFence(
            LegalEntity legalEntity, String code, String name, Point point, int radiusMeters) {
        Location location = new Location();
        location.legalEntity = legalEntity;
        location.code = code;
        location.name = name;
        location.point = point;
        location.fenceType = FenceType.CIRCLE;
        location.fenceRadiusMeters = radiusMeters;
        return location;
    }

    public static Location polygonFence(LegalEntity legalEntity, String code, String name, Point point, Polygon fence) {
        Location location = new Location();
        location.legalEntity = legalEntity;
        location.code = code;
        location.name = name;
        location.point = point;
        location.fenceType = FenceType.POLYGON;
        location.fencePolygon = fence;
        return location;
    }
}
