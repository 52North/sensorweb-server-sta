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
package org.n52.sta.mqtt.vanilla.subscription;

import org.junit.jupiter.api.Test;
import org.n52.shetland.oasis.odata.query.option.QueryOptions;
import org.n52.sta.api.CoreRequestUtils;
import org.n52.sta.api.dto.StaDTO;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Referenced-entity MQTT subscriptions (OGC 15-078r6, 14.2.2), e.g.
 * {@code Datastreams(52)/Sensor}, use the singular entity name in the topic,
 * while entity events carry the plural collection name (e.g. {@code Sensors}).
 * The subscription must normalize to the plural name so that both the
 * watched-entity-type gate and {@code matches} can succeed.
 */
class MqttEntitySubscriptionTest implements CoreRequestUtils {

    private static StaDTO dto(String id) {
        return new StaDTO() {
            private String dtoId = id;

            @Override public String getId() {
                return dtoId;
            }

            @Override public void setId(String newId) {
                dtoId = newId;
            }

            @Override public QueryOptions getQueryOptions() {
                return null;
            }

            @Override public void setAndParseQueryOptions(QueryOptions qo) {
            }

            @Override public Set<String> getFieldsToSerialize() {
                return null;
            }

            @Override public Map<String, QueryOptions> getFieldsToExpand() {
                return null;
            }

            @Override public boolean hasSelectOption() {
                return false;
            }

            @Override public boolean hasExpandOption() {
                return false;
            }
        };
    }

    private static MqttEntitySubscription subscription(String topic) {
        for (Pattern pattern : NAMED_ENTITY_PATTERNS) {
            Matcher mt = pattern.matcher(topic);
            if (mt.matches()) {
                return new MqttEntitySubscription(topic, mt);
            }
        }
        throw new IllegalArgumentException("No entity pattern matches topic: " + topic);
    }

    private static Map<String, Set<String>> collections(String type, String id) {
        return Collections.singletonMap(type, Collections.singleton(id));
    }

    @Test
    void sensorReferencedByDatastreamMatchesPluralEntityType() {
        MqttEntitySubscription sub = subscription("Datastreams(52)/Sensor");
        assertEquals("Sensors", sub.getEntityType());
        assertTrue(sub.matches(dto("1"), "Sensors", collections("Datastreams", "52"), null));
        assertFalse(sub.matches(dto("1"), "Sensors", collections("Datastreams", "53"), null));
        assertFalse(sub.matches(dto("1"), "Things", collections("Datastreams", "52"), null));
    }

    @Test
    void thingAndObservedPropertyReferencedByDatastreamMatch() {
        MqttEntitySubscription thing = subscription("Datastreams(52)/Thing");
        assertEquals("Things", thing.getEntityType());
        assertTrue(thing.matches(dto("1"), "Things", collections("Datastreams", "52"), null));

        MqttEntitySubscription observedProperty = subscription("Datastreams(52)/ObservedProperty");
        assertEquals("ObservedProperties", observedProperty.getEntityType());
        assertTrue(observedProperty.matches(dto("1"),
                                            "ObservedProperties",
                                            collections("Datastreams", "52"),
                                            null));
    }

    @Test
    void thingReferencedByHistoricalLocationMatches() {
        MqttEntitySubscription sub = subscription("HistoricalLocations(7)/Thing");
        assertEquals("Things", sub.getEntityType());
        assertTrue(sub.matches(dto("1"), "Things", collections("HistoricalLocations", "7"), null));
    }

    @Test
    void datastreamAndFeatureOfInterestReferencedByObservationMatch() {
        MqttEntitySubscription datastream = subscription("Observations(9)/Datastream");
        assertEquals("Datastreams", datastream.getEntityType());
        assertTrue(datastream.matches(dto("1"), "Datastreams", collections("Observations", "9"), null));

        MqttEntitySubscription feature = subscription("Observations(9)/FeatureOfInterest");
        assertEquals("FeaturesOfInterest", feature.getEntityType());
        assertTrue(feature.matches(dto("1"),
                                   "FeaturesOfInterest",
                                   collections("Observations", "9"),
                                   null));
    }

    @Test
    void directEntitySubscriptionStillMatches() {
        MqttEntitySubscription sub = subscription("Things(52)");
        assertEquals("Things", sub.getEntityType());
        assertTrue(sub.matches(dto("52"), "Things", null, null));
        assertFalse(sub.matches(dto("53"), "Things", null, null));
    }
}
