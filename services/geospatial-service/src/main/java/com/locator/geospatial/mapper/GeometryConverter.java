package com.locator.geospatial.mapper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.common.domain.CoordinateDto;
import com.locator.common.error.LocatorException;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.LinearRing;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Converts REST/GeoJSON coordinates into WGS-84 (SRID 4326) JTS geometries and back.
 * Note: JTS/PostGIS uses (longitude, latitude) for (X, Y).
 */
@Component
public class GeometryConverter {

    private static final int SRID_WGS84 = 4326;
    private static final GeometryFactory GEOMETRY_FACTORY =
            new GeometryFactory(new PrecisionModel(), SRID_WGS84);

    private final ObjectMapper objectMapper;

    public GeometryConverter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Point toPoint(CoordinateDto dto) {
        validateCoordinateBounds(dto.latitude(), dto.longitude());
        Point point = GEOMETRY_FACTORY.createPoint(new Coordinate(dto.longitude(), dto.latitude()));
        point.setSRID(SRID_WGS84);
        return point;
    }

    public CoordinateDto toCoordinateDto(Point point) {
        return new CoordinateDto(point.getY(), point.getX(), null);
    }

    public Polygon parseGeoJsonPolygon(String geoJson) {
        if (geoJson == null || geoJson.isBlank()) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(geoJson);
            String type = root.path("type").asText();
            if (!"Polygon".equalsIgnoreCase(type)) {
                throw LocatorException.badRequest("INVALID_GEOMETRY", "boundaryPolygonGeoJson must have type 'Polygon'");
            }
            JsonNode rings = root.path("coordinates");
            if (!rings.isArray() || rings.isEmpty() || !rings.get(0).isArray()) {
                throw LocatorException.badRequest("INVALID_GEOMETRY", "Polygon coordinates ring is required");
            }
            JsonNode outerRing = rings.get(0);
            if (outerRing.size() < 4) {
                throw LocatorException.badRequest("INVALID_GEOMETRY", "Polygon outer ring requires at least 4 positions");
            }
            Coordinate[] coords = new Coordinate[outerRing.size()];
            for (int i = 0; i < outerRing.size(); i++) {
                JsonNode pt = outerRing.get(i);
                if (!pt.isArray() || pt.size() < 2) {
                    throw LocatorException.badRequest("INVALID_GEOMETRY", "Each polygon vertex must be [lon, lat]");
                }
                double lon = pt.get(0).asDouble();
                double lat = pt.get(1).asDouble();
                validateCoordinateBounds(lat, lon);
                coords[i] = new Coordinate(lon, lat);
            }
            if (!coords[0].equals2D(coords[coords.length - 1])) {
                throw LocatorException.badRequest("INVALID_GEOMETRY", "Polygon ring must be closed (first == last vertex)");
            }
            LinearRing shell = GEOMETRY_FACTORY.createLinearRing(coords);
            Polygon polygon = GEOMETRY_FACTORY.createPolygon(shell);
            polygon.setSRID(SRID_WGS84);
            return polygon;
        } catch (LocatorException ex) {
            throw ex;
        } catch (Exception ex) {
            throw LocatorException.badRequest("INVALID_GEOMETRY", "Malformed GeoJSON Polygon: " + ex.getMessage());
        }
    }

    public LineString toLineString(List<CoordinateDto> points) {
        if (points == null || points.size() < 2) {
            throw LocatorException.badRequest("INVALID_GEOMETRY", "AccessPath requires at least 2 coordinate points");
        }
        Coordinate[] coords = new Coordinate[points.size()];
        for (int i = 0; i < points.size(); i++) {
            CoordinateDto p = points.get(i);
            validateCoordinateBounds(p.latitude(), p.longitude());
            coords[i] = new Coordinate(p.longitude(), p.latitude());
        }
        LineString lineString = GEOMETRY_FACTORY.createLineString(coords);
        lineString.setSRID(SRID_WGS84);
        return lineString;
    }

    public List<CoordinateDto> toCoordinateList(LineString lineString) {
        Coordinate[] coords = lineString.getCoordinates();
        java.util.ArrayList<CoordinateDto> result = new java.util.ArrayList<>(coords.length);
        for (Coordinate c : coords) {
            result.add(new CoordinateDto(c.getY(), c.getX(), null));
        }
        return result;
    }

    public static void validateCoordinateBounds(double latitude, double longitude) {
        if (Double.isNaN(latitude) || Double.isNaN(longitude)
                || latitude < -90.0 || latitude > 90.0
                || longitude < -180.0 || longitude > 180.0) {
            throw LocatorException.badRequest("INVALID_COORDINATE",
                    "Latitude must be [-90, 90] and longitude [-180, 180]");
        }
    }
}
