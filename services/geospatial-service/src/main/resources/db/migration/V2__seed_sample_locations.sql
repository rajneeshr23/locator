-- Sample seed data demonstrating multiple entrances and handover points
-- for: (1) Green Residency (Apartment Complex) and (2) Majestic Central Railway Station.

-- 1. Green Residency Apartment Complex
INSERT INTO buildings (id, name, address, category, centroid, boundary, verification_status, created_at, updated_at)
VALUES (
    '11111111-1111-4111-8111-111111111101',
    'Green Residency',
    '100 Feet Road, Indiranagar, Bengaluru 560038',
    'APARTMENT_COMPLEX',
    ST_SetSRID(ST_MakePoint(77.6412, 12.9718), 4326),
    ST_SetSRID(ST_GeomFromText('POLYGON((77.6405 12.9712, 77.6419 12.9712, 77.6419 12.9724, 77.6405 12.9724, 77.6405 12.9712))'), 4326),
    'VERIFIED',
    NOW(),
    NOW()
);

-- Green Residency Entrances (3 gates)
INSERT INTO entrances (id, building_id, name, entrance_type, location, accessibility_metadata, access_restrictions, verification_status, confidence_score, last_verified_at, created_at, updated_at)
VALUES
(
    '11111111-1111-4111-8111-111111111201',
    '11111111-1111-4111-8111-111111111101',
    'Gate 1 - Main Visitor Gate',
    'MAIN_GATE',
    ST_SetSRID(ST_MakePoint(77.6412, 12.9712), 4326),
    '{"wheelchairAccessible": true, "twoWheelerAllowed": true}'::jsonb,
    '{"visitorPassRequired": true}'::jsonb,
    'VERIFIED',
    0.96,
    NOW(),
    NOW(),
    NOW()
),
(
    '11111111-1111-4111-8111-111111111202',
    '11111111-1111-4111-8111-111111111101',
    'Gate 2 - Delivery & Two-Wheeler Entrance',
    'DELIVERY_ENTRANCE',
    ST_SetSRID(ST_MakePoint(77.6419, 12.9717), 4326),
    '{"wheelchairAccessible": true, "twoWheelerAllowed": true, "signboard": "Blue Green Residency Gate 2"}'::jsonb,
    '{"fourWheelerRestricted": true}'::jsonb,
    'VERIFIED',
    0.94,
    NOW(),
    NOW(),
    NOW()
),
(
    '11111111-1111-4111-8111-111111111203',
    '11111111-1111-4111-8111-111111111101',
    'North Pedestrian Gate',
    'PEDESTRIAN_GATE',
    ST_SetSRID(ST_MakePoint(77.6411, 12.9724), 4326),
    '{"wheelchairAccessible": false, "pedestrianOnly": true}'::jsonb,
    '{"vehiclesProhibited": true, "hours": "06:00-22:00"}'::jsonb,
    'VERIFIED',
    0.89,
    NOW(),
    NOW(),
    NOW()
);

-- Green Residency Handover Points (3 points)
INSERT INTO handover_points (id, building_id, name, point_type, location, accessibility_metadata, navigation_instructions, verification_status, confidence_score, last_verified_at, created_at, updated_at)
VALUES
(
    '11111111-1111-4111-8111-111111111301',
    '11111111-1111-4111-8111-111111111101',
    'Gate 2 Security Cabin',
    'SECURITY_CABIN',
    ST_SetSRID(ST_MakePoint(77.6418, 12.9717), 4326),
    '{"twoWheelerParking": true, "coveredArea": true}'::jsonb,
    'Look for the blue Green Residency Gate 2 signboard and park beside the security cabin.',
    'VERIFIED',
    0.95,
    NOW(),
    NOW(),
    NOW()
),
(
    '11111111-1111-4111-8111-111111111302',
    '11111111-1111-4111-8111-111111111101',
    'Tower B Lobby Entrance',
    'TOWER_ENTRANCE',
    ST_SetSRID(ST_MakePoint(77.6413, 12.9720), 4326),
    '{"elevatorAvailable": true, "intercom": true}'::jsonb,
    'Enter via Gate 2, walk 45m straight past the clubhouse to Tower B ground lobby.',
    'VERIFIED',
    0.91,
    NOW(),
    NOW(),
    NOW()
),
(
    '11111111-1111-4111-8111-111111111303',
    '11111111-1111-4111-8111-111111111101',
    'Main Gate Delivery Bay',
    'DELIVERY_BAY',
    ST_SetSRID(ST_MakePoint(77.6412, 12.9713), 4326),
    '{"twoWheelerParking": true}'::jsonb,
    'Designated 10-minute delivery parking bay just inside Gate 1.',
    'PENDING_REVIEW',
    0.76,
    NULL,
    NOW(),
    NOW()
);

-- Green Residency Landmarks & Access Paths
INSERT INTO landmarks (id, building_id, name, landmark_type, description, location, verification_status, created_at, updated_at)
VALUES
(
    '11111111-1111-4111-8111-111111111401',
    '11111111-1111-4111-8111-111111111101',
    'Blue Green Residency Gate 2 Signboard',
    'SIGNBOARD',
    'Illuminated blue signboard reading Green Residency - Gate 2.',
    ST_SetSRID(ST_MakePoint(77.6419, 12.9717), 4326),
    'VERIFIED',
    NOW(),
    NOW()
);

INSERT INTO access_paths (id, building_id, source_node_id, destination_node_id, path_geometry, path_type, accessibility_metadata, verification_status, created_at, updated_at)
VALUES
(
    '11111111-1111-4111-8111-111111111501',
    '11111111-1111-4111-8111-111111111101',
    '11111111-1111-4111-8111-111111111202',
    '11111111-1111-4111-8111-111111111302',
    ST_SetSRID(ST_GeomFromText('LINESTRING(77.6419 12.9717, 77.6416 12.9718, 77.6413 12.9720)'), 4326),
    'PEDESTRIAN_WALKWAY',
    '{"paved": true, "stepFree": true}'::jsonb,
    'VERIFIED',
    NOW(),
    NOW()
);

-- 2. Majestic Central Railway Station
INSERT INTO buildings (id, name, address, category, centroid, boundary, verification_status, created_at, updated_at)
VALUES (
    '22222222-2222-4222-8222-222222222101',
    'Majestic Central Railway Station',
    'Gubbi Thotadappa Road, Kempegowda, Bengaluru 560023',
    'RAILWAY_STATION',
    ST_SetSRID(ST_MakePoint(77.5715, 12.9784), 4326),
    ST_SetSRID(ST_GeomFromText('POLYGON((77.5700 12.9776, 77.5730 12.9776, 77.5730 12.9792, 77.5700 12.9792, 77.5700 12.9776))'), 4326),
    'VERIFIED',
    NOW(),
    NOW()
);

INSERT INTO entrances (id, building_id, name, entrance_type, location, accessibility_metadata, access_restrictions, verification_status, confidence_score, last_verified_at, created_at, updated_at)
VALUES
(
    '22222222-2222-4222-8222-222222222201',
    '22222222-2222-4222-8222-222222222101',
    'East Main Concourse Entrance',
    'STATION_ENTRANCE',
    ST_SetSRID(ST_MakePoint(77.5729, 12.9783), 4326),
    '{"wheelchairAccessible": true, "dropOffLane": true}'::jsonb,
    '{"noLongTermParking": true}'::jsonb,
    'VERIFIED',
    0.95,
    NOW(),
    NOW(),
    NOW()
),
(
    '22222222-2222-4222-8222-222222222202',
    '22222222-2222-4222-8222-222222222101',
    'West Footbridge Pedestrian Entrance',
    'PEDESTRIAN_GATE',
    ST_SetSRID(ST_MakePoint(77.5701, 12.9785), 4326),
    '{"wheelchairAccessible": false, "stairs": true}'::jsonb,
    '{"pedestrianOnly": true}'::jsonb,
    'VERIFIED',
    0.88,
    NOW(),
    NOW(),
    NOW()
),
(
    '22222222-2222-4222-8222-222222222203',
    '22222222-2222-4222-8222-222222222101',
    'South Parcel & Courier Gate',
    'DELIVERY_ENTRANCE',
    ST_SetSRID(ST_MakePoint(77.5716, 12.9776), 4326),
    '{"twoWheelerAllowed": true}'::jsonb,
    '{"platformEntryRestricted": true}'::jsonb,
    'VERIFIED',
    0.90,
    NOW(),
    NOW(),
    NOW()
);

INSERT INTO handover_points (id, building_id, name, point_type, location, accessibility_metadata, navigation_instructions, verification_status, confidence_score, last_verified_at, created_at, updated_at)
VALUES
(
    '22222222-2222-4222-8222-222222222301',
    '22222222-2222-4222-8222-222222222101',
    'East Concourse Designated Pickup Zone',
    'PICKUP_ZONE',
    ST_SetSRID(ST_MakePoint(77.5728, 12.9784), 4326),
    '{"twoWheelerParking": true, "wellLit": true}'::jsonb,
    'Stop at Pillar 3 outside East Main Ticket Hall.',
    'VERIFIED',
    0.93,
    NOW(),
    NOW(),
    NOW()
),
(
    '22222222-2222-4222-8222-222222222302',
    '22222222-2222-4222-8222-222222222101',
    'South Parcel Gate Handover Counter',
    'DELIVERY_BAY',
    ST_SetSRID(ST_MakePoint(77.5716, 12.9777), 4326),
    '{"twoWheelerParking": true}'::jsonb,
    'Meet customer at South Parcel Gate outside security barrier.',
    'VERIFIED',
    0.87,
    NOW(),
    NOW(),
    NOW()
);

INSERT INTO landmarks (id, building_id, name, landmark_type, description, location, verification_status, created_at, updated_at)
VALUES
(
    '22222222-2222-4222-8222-222222222401',
    '22222222-2222-4222-8222-222222222101',
    'East Main Ticket Hall',
    'TICKET_HALL',
    'Main passenger concourse beside East entrance.',
    ST_SetSRID(ST_MakePoint(77.5724, 12.9783), 4326),
    'VERIFIED',
    NOW(),
    NOW()
),
(
    '22222222-2222-4222-8222-222222222402',
    '22222222-2222-4222-8222-222222222101',
    'Platforms 1-4 Pedestrian Footbridge',
    'FOOTBRIDGE',
    'Overhead pedestrian footbridge linking West gate to central platforms.',
    ST_SetSRID(ST_MakePoint(77.5708, 12.9784), 4326),
    'VERIFIED',
    NOW(),
    NOW()
);

INSERT INTO access_paths (id, building_id, source_node_id, destination_node_id, path_geometry, path_type, accessibility_metadata, verification_status, created_at, updated_at)
VALUES
(
    '22222222-2222-4222-8222-222222222501',
    '22222222-2222-4222-8222-222222222101',
    '22222222-2222-4222-8222-222222222201',
    '22222222-2222-4222-8222-222222222301',
    ST_SetSRID(ST_GeomFromText('LINESTRING(77.5729 12.9783, 77.5728 12.9784)'), 4326),
    'PEDESTRIAN_WALKWAY',
    '{"stepFree": true}'::jsonb,
    'VERIFIED',
    NOW(),
    NOW()
),
(
    '22222222-2222-4222-8222-222222222502',
    '22222222-2222-4222-8222-222222222101',
    '22222222-2222-4222-8222-222222222202',
    '22222222-2222-4222-8222-222222222402',
    ST_SetSRID(ST_GeomFromText('LINESTRING(77.5701 12.9785, 77.5708 12.9784)'), 4326),
    'FOOTBRIDGE',
    '{"stairs": true, "stepFree": false}'::jsonb,
    'VERIFIED',
    NOW(),
    NOW()
);
