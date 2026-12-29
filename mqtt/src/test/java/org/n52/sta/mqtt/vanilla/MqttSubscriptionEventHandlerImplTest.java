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
package org.n52.sta.mqtt.vanilla;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.n52.sta.api.CoreRequestUtils;
import org.n52.sta.mqtt.vanilla.subscription.MqttEntityCollectionSubscription;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The watched-entity-type set is the fail-fast gate used before MQTT events
 * are dispatched. Removing one subscription must not remove the entity type
 * while another subscription for the same type is still active, and an
 * unsubscribe from a client that never subscribed must not remove another
 * client's subscription.
 */
class MqttSubscriptionEventHandlerImplTest implements CoreRequestUtils {

    private static MqttSubscriptionEventHandlerImpl handler() {
        return new MqttSubscriptionEventHandlerImpl("http://localhost:8080", true, null, new ObjectMapper());
    }

    private static MqttEntityCollectionSubscription collectionSubscription(String topic) {
        for (Pattern pattern : NAMED_COLL_PATTERNS) {
            Matcher matcher = pattern.matcher(topic);
            if (matcher.matches()) {
                return new MqttEntityCollectionSubscription(topic, matcher);
            }
        }
        throw new IllegalArgumentException("No collection pattern matches topic: " + topic);
    }

    @Test
    void removingOneSubscriptionKeepsEntityTypeWatchedWhileAnotherRemains() {
        MqttSubscriptionEventHandlerImpl handler = handler();
        MqttEntityCollectionSubscription allObservations = collectionSubscription("Observations");
        MqttEntityCollectionSubscription datastreamObservations =
            collectionSubscription("Datastreams(1)/Observations");

        handler.addSubscription(allObservations, "client-a");
        handler.addSubscription(datastreamObservations, "client-b");
        assertTrue(handler.getWatchedEntityTypes().contains("Observations"));

        handler.removeSubscription(allObservations, "client-a");

        assertTrue(handler.getWatchedEntityTypes().contains("Observations"),
                   "Observations must stay watched while client-b's subscription remains");

        handler.removeSubscription(datastreamObservations, "client-b");
        assertFalse(handler.getWatchedEntityTypes().contains("Observations"));
    }

    @Test
    void unsubscribeFromUnknownClientDoesNotRemoveSubscription() {
        MqttSubscriptionEventHandlerImpl handler = handler();
        MqttEntityCollectionSubscription things = collectionSubscription("Things");

        handler.addSubscription(things, "client-a");
        handler.removeSubscription(things, "client-never-subscribed");

        assertTrue(handler.getWatchedEntityTypes().contains("Things"),
                   "An unsubscribe from a different client must not drop client-a's subscription");
    }
}
