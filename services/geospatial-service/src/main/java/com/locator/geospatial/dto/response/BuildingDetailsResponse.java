package com.locator.geospatial.dto.response;

import java.util.List;

public record BuildingDetailsResponse(
        BuildingResponse building,
        List<EntranceResponse> entrances,
        List<HandoverPointResponse> handoverPoints,
        List<LandmarkResponse> landmarks,
        List<AccessPathResponse> accessPaths
) {
}
