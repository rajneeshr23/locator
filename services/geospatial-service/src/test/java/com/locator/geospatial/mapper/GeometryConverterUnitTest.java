package com.locator.geospatial.mapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.common.domain.CoordinateDto;
import com.locator.common.error.LocatorException;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeometryConverterUnitTest {

    private final GeometryConverter converter = new GeometryConverter(new ObjectMapper());

    @Test
    void convertsPointAndLineStringWithWgs84Srid() {
        Point pt = converter.toPoint(new CoordinateDto(12.9718, 77.6412, null));
        assertThat(pt.getSRID()).isEqualTo(4326);
        assertThat(pt.getY()).isEqualTo(12.9718);
        assertThat(pt.getX()).isEqualTo(77.6412);

        LineString line = converter.toLineString(List.of(
                new CoordinateDto(12.9717, 77.6419, null),
                new CoordinateDto(12.9720, 77.6413, null)
        ));
        assertThat(line.getSRID()).isEqualTo(4326);
        assertThat(converter.toCoordinateList(line)).hasSize(2);
    }

    @Test
    void rejectsOutOfRangeCoordinates() {
        assertThatThrownBy(() -> GeometryConverter.validateCoordinateBounds(95.0, 77.6))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("Latitude must be [-90, 90]");
    }

    @Test
    void parsesValidPolygonAndRejectsUnclosedRing() {
        String validGeoJson = """
                {
                  "type": "Polygon",
                  "coordinates": [[[77.64, 12.97], [77.65, 12.97], [77.65, 12.98], [77.64, 12.98], [77.64, 12.97]]]
                }
                """;
        Polygon polygon = converter.parseGeoJsonPolygon(validGeoJson);
        assertThat(polygon.getSRID()).isEqualTo(4326);
        assertThat(polygon.isValid()).isTrue();

        String unclosed = """
                {
                  "type": "Polygon",
                  "coordinates": [[[77.64, 12.97], [77.65, 12.97], [77.65, 12.98], [77.64, 12.98]]]
                }
                """;
        assertThatThrownBy(() -> converter.parseGeoJsonPolygon(unclosed))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("closed");
    }
}
