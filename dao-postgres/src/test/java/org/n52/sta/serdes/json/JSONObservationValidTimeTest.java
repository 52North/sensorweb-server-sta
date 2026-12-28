/*
 * Copyright (C) 2018-2021 52°North Initiative for Geospatial Open Source
 * Software GmbH
 *
 * This program is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License version 2 as published
 * by the Free Software Foundation.
 *
 * If the program is linked with libraries which are licensed under one of
 * the following licenses, the combination of the program with the linked
 * library is not considered a "derivative work" of the program:
 *
 *     - Apache License, version 2.0
 *     - Apache Software License, version 1.0
 *     - GNU Lesser General Public License, version 3
 *     - Mozilla Public License, versions 1.0, 1.1 and 2.0
 *     - Common Development and Distribution License (CDDL), version 1.0
 *
 * Therefore the distribution of the program linked with libraries licensed
 * under the aforementioned licenses, is permitted by the copyright holders
 * if the distribution is compliant with both the GNU General Public
 * License version 2 and the aforementioned licenses.
 *
 * This program is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General
 * Public License for more details.
 */
package org.n52.sta.serdes.json;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.n52.shetland.ogc.gml.time.TimeInstant;
import org.n52.shetland.ogc.gml.time.TimePeriod;
import org.n52.sta.api.dto.ObservationDTO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JSONObservationValidTimeTest {

    private JSONObservation observation() throws Exception {
        JSONObservation json = new JSONObservation();
        json.phenomenonTime = "2024-01-01T00:00:00.000Z";
        json.validTime = "2024-06-01T00:00:00.000Z/2024-12-31T00:00:00.000Z";
        json.result = new ObjectMapper().readTree("1");
        json.referencedFromType = "Datastreams";
        json.referencedFromID = "1";
        return json;
    }

    private void assertTimes(ObservationDTO dto) {
        assertTrue(dto.getPhenomenonTime() instanceof TimeInstant,
                   "phenomenonTime must stay the supplied instant, was: " + dto.getPhenomenonTime());
        assertEquals("2024-01-01T00:00:00.000Z",
                     ((TimeInstant) dto.getPhenomenonTime()).getValue().toString());
        assertNotNull(dto.getValidTime(), "validTime must be set on the DTO");
        assertTrue(dto.getValidTime() instanceof TimePeriod,
                   "validTime must be the supplied period, was: " + dto.getValidTime());
        TimePeriod valid = (TimePeriod) dto.getValidTime();
        assertEquals("2024-06-01T00:00:00.000Z", valid.getStart().toString());
        assertEquals("2024-12-31T00:00:00.000Z", valid.getEnd().toString());
    }

    @Test
    void postKeepsPhenomenonTimeAndSetsValidTime() throws Exception {
        assertTimes(observation().parseToDTO(JSONBase.EntityType.FULL));
    }

    @Test
    void patchKeepsPhenomenonTimeAndSetsValidTime() throws Exception {
        assertTimes(observation().parseToDTO(JSONBase.EntityType.PATCH));
    }
}
