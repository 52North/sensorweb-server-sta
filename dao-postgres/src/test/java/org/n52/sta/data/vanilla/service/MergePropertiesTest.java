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
package org.n52.sta.data.vanilla.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import javax.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.n52.series.db.beans.DatasetEntity;
import org.n52.series.db.beans.FormatEntity;
import org.n52.series.db.beans.GeometryEntity;
import org.n52.series.db.beans.PhenomenonEntity;
import org.n52.series.db.beans.PlatformEntity;
import org.n52.series.db.beans.ProcedureEntity;
import org.n52.series.db.beans.parameter.ParameterEntity;
import org.n52.series.db.beans.parameter.ParameterFactory;
import org.n52.series.db.beans.parameter.dataset.DatasetParameterEntity;
import org.n52.series.db.beans.parameter.feature.FeatureParameterEntity;
import org.n52.series.db.beans.parameter.location.LocationParameterEntity;
import org.n52.series.db.beans.parameter.phenomenon.PhenomenonParameterEntity;
import org.n52.series.db.beans.parameter.platform.PlatformParameterEntity;
import org.n52.series.db.beans.parameter.procedure.ProcedureParameterEntity;
import org.n52.series.db.beans.sta.LocationEntity;
import org.n52.series.db.beans.FeatureEntity;
import org.n52.shetland.ogc.om.features.SfConstants;
import org.n52.sta.data.vanilla.MutexFactory;
import org.n52.sta.data.vanilla.repositories.CategoryRepository;
import org.n52.sta.data.vanilla.repositories.DatastreamParameterRepository;
import org.n52.sta.data.vanilla.repositories.DatastreamRepository;
import org.n52.sta.data.vanilla.repositories.FeatureOfInterestParameterRepository;
import org.n52.sta.data.vanilla.repositories.FeatureOfInterestRepository;
import org.n52.sta.data.vanilla.repositories.FormatRepository;
import org.n52.sta.data.vanilla.repositories.LocationEncodingRepository;
import org.n52.sta.data.vanilla.repositories.LocationParameterRepository;
import org.n52.sta.data.vanilla.repositories.LocationRepository;
import org.n52.sta.data.vanilla.repositories.ObservationRepository;
import org.n52.sta.data.vanilla.repositories.PhenomenonParameterRepository;
import org.n52.sta.data.vanilla.repositories.PhenomenonRepository;
import org.n52.sta.data.vanilla.repositories.PlatformParameterRepository;
import org.n52.sta.data.vanilla.repositories.ProcedureHistoryRepository;
import org.n52.sta.data.vanilla.repositories.ProcedureParameterRepository;
import org.n52.sta.data.vanilla.repositories.ProcedureRepository;
import org.n52.sta.data.vanilla.repositories.ThingRepository;
import org.n52.sta.data.vanilla.repositories.UnitRepository;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Regression tests: PATCHing {@code properties} must replace the stored
 * parameters on merge (new parameters saved, old parameter rows deleted),
 * while absent properties (null parameters) leave existing ones untouched.
 */
public class MergePropertiesTest {

    @SuppressWarnings({"unchecked", "rawtypes"})
    private ParameterEntity<?> parameter(ParameterFactory.EntityType type, String name, String value) {
        ParameterEntity parameter = ParameterFactory.from(type, ParameterFactory.ValueType.TEXT);
        parameter.setName(name);
        parameter.setValue(value);
        return parameter;
    }

    private Set<ParameterEntity<?>> parameters(ParameterEntity<?> parameter) {
        return new HashSet<>(Collections.singleton(parameter));
    }

    private void injectLock(Object service) {
        ReflectionTestUtils.setField(service, "lock", new MutexFactory());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void sensorMergeReplacesParameters() throws Exception {
        ProcedureParameterRepository parameterRepository = mock(ProcedureParameterRepository.class);
        SensorService service = new SensorService(mock(ProcedureRepository.class),
                                                  mock(FormatRepository.class),
                                                  mock(ProcedureHistoryRepository.class),
                                                  mock(DatastreamRepository.class),
                                                  parameterRepository,
                                                  mock(EntityManager.class));
        injectLock(service);
        ProcedureEntity existing = new ProcedureEntity();
        ParameterEntity<?> oldParameter = parameter(ParameterFactory.EntityType.PROCEDURE, "old", "1");
        existing.setParameters(parameters(oldParameter));
        ProcedureEntity toMerge = new ProcedureEntity();
        ParameterEntity<?> newParameter = parameter(ParameterFactory.EntityType.PROCEDURE, "new", "2");
        Set<ParameterEntity<?>> newParameters = parameters(newParameter);
        toMerge.setParameters(newParameters);

        service.merge(existing, toMerge);

        assertEquals(newParameters, existing.getParameters());
        verify(parameterRepository).saveAll((Iterable) newParameters);
        verify(parameterRepository).delete((ProcedureParameterEntity) oldParameter);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void locationMergeReplacesParameters() throws Exception {
        LocationParameterRepository parameterRepository = mock(LocationParameterRepository.class);
        LocationService service = new LocationService(false,
                                                      mock(LocationRepository.class),
                                                      mock(LocationEncodingRepository.class),
                                                      parameterRepository,
                                                      mock(EntityManager.class));
        injectLock(service);
        LocationEntity existing = new LocationEntity();
        ParameterEntity<?> oldParameter = parameter(ParameterFactory.EntityType.LOCATION, "old", "1");
        existing.setParameters(parameters(oldParameter));
        LocationEntity toMerge = new LocationEntity();
        ParameterEntity<?> newParameter = parameter(ParameterFactory.EntityType.LOCATION, "new", "2");
        Set<ParameterEntity<?>> newParameters = parameters(newParameter);
        toMerge.setParameters(newParameters);

        service.merge(existing, toMerge);

        assertEquals(newParameters, existing.getParameters());
        verify(parameterRepository).saveAll((Iterable) newParameters);
        verify(parameterRepository).delete((LocationParameterEntity) oldParameter);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void featureOfInterestMergeReplacesParameters() throws Exception {
        FeatureOfInterestParameterRepository parameterRepository =
            mock(FeatureOfInterestParameterRepository.class);
        FeatureOfInterestService service = new FeatureOfInterestService(
            mock(FeatureOfInterestRepository.class),
            mock(FormatRepository.class),
            mock(ObservationRepository.class),
            mock(DatastreamRepository.class),
            parameterRepository,
            mock(EntityManager.class));
        injectLock(service);
        FeatureEntity existing = new FeatureEntity();
        GeometryEntity geometry = new GeometryEntity();
        geometry.setGeometry(new GeometryFactory().createPoint(new Coordinate(1.0, 2.0)));
        existing.setGeometryEntity(geometry);
        existing.setFeatureType(new FormatEntity()
                                    .setFormat(SfConstants.SAMPLING_FEAT_TYPE_SF_SAMPLING_POINT));
        ParameterEntity<?> oldParameter = parameter(ParameterFactory.EntityType.FEATURE, "old", "1");
        existing.setParameters(parameters(oldParameter));
        FeatureEntity toMerge = new FeatureEntity();
        ParameterEntity<?> newParameter = parameter(ParameterFactory.EntityType.FEATURE, "new", "2");
        Set<ParameterEntity<?>> newParameters = parameters(newParameter);
        toMerge.setParameters(newParameters);

        service.merge(existing, toMerge);

        assertEquals(newParameters, existing.getParameters());
        verify(parameterRepository).saveAll((Iterable) newParameters);
        verify(parameterRepository).delete((FeatureParameterEntity) oldParameter);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void observedPropertyMergeReplacesParameters() throws Exception {
        PhenomenonParameterRepository parameterRepository = mock(PhenomenonParameterRepository.class);
        ObservedPropertyService service = new ObservedPropertyService(mock(PhenomenonRepository.class),
                                                                      mock(DatastreamRepository.class),
                                                                      parameterRepository,
                                                                      mock(EntityManager.class));
        injectLock(service);
        PhenomenonEntity existing = new PhenomenonEntity();
        ParameterEntity<?> oldParameter = parameter(ParameterFactory.EntityType.PHENOMENON, "old", "1");
        existing.setParameters(parameters(oldParameter));
        PhenomenonEntity toMerge = new PhenomenonEntity();
        ParameterEntity<?> newParameter = parameter(ParameterFactory.EntityType.PHENOMENON, "new", "2");
        Set<ParameterEntity<?>> newParameters = parameters(newParameter);
        toMerge.setParameters(newParameters);

        service.merge(existing, toMerge);

        assertEquals(newParameters, existing.getParameters());
        verify(parameterRepository).saveAll((Iterable) newParameters);
        verify(parameterRepository).delete((PhenomenonParameterEntity) oldParameter);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void datastreamMergeReplacesParameters() throws Exception {
        DatastreamParameterRepository parameterRepository = mock(DatastreamParameterRepository.class);
        DatastreamService service = new DatastreamService(mock(DatastreamRepository.class),
                                                          false,
                                                          false,
                                                          mock(UnitRepository.class),
                                                          mock(CategoryRepository.class),
                                                          mock(ObservationRepository.class),
                                                          parameterRepository,
                                                          mock(OfferingService.class),
                                                          mock(FormatService.class),
                                                          mock(EntityManager.class));
        injectLock(service);
        DatasetEntity existing = new DatasetEntity();
        ParameterEntity<?> oldParameter = parameter(ParameterFactory.EntityType.DATASET, "old", "1");
        existing.setParameters(parameters(oldParameter));
        DatasetEntity toMerge = new DatasetEntity();
        ParameterEntity<?> newParameter = parameter(ParameterFactory.EntityType.DATASET, "new", "2");
        Set<ParameterEntity<?>> newParameters = parameters(newParameter);
        toMerge.setParameters(newParameters);

        service.merge(existing, toMerge);

        assertEquals(newParameters, existing.getParameters());
        verify(parameterRepository).saveAll((Iterable) newParameters);
        verify(parameterRepository).delete((DatasetParameterEntity) oldParameter);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void thingMergeReplacesParametersAndDeletesOld() throws Exception {
        PlatformParameterRepository parameterRepository = mock(PlatformParameterRepository.class);
        ThingService service = new ThingService(mock(ThingRepository.class),
                                                parameterRepository,
                                                mock(EntityManager.class));
        injectLock(service);
        PlatformEntity existing = new PlatformEntity();
        existing.setName("existing");
        ParameterEntity<?> oldParameter = parameter(ParameterFactory.EntityType.PLATFORM, "old", "1");
        existing.setParameters(parameters(oldParameter));
        PlatformEntity toMerge = new PlatformEntity();
        toMerge.setName("updated");
        ParameterEntity<?> newParameter = parameter(ParameterFactory.EntityType.PLATFORM, "new", "2");
        Set<ParameterEntity<?>> newParameters = parameters(newParameter);
        toMerge.setParameters(newParameters);

        service.merge(existing, toMerge);

        assertEquals(newParameters, existing.getParameters());
        verify(parameterRepository).saveAll((Iterable) newParameters);
        verify(parameterRepository).delete((PlatformParameterEntity) oldParameter);
    }

    @Test
    public void sensorMergeWithNullParametersLeavesExistingUntouched() throws Exception {
        ProcedureParameterRepository parameterRepository = mock(ProcedureParameterRepository.class);
        SensorService service = new SensorService(mock(ProcedureRepository.class),
                                                  mock(FormatRepository.class),
                                                  mock(ProcedureHistoryRepository.class),
                                                  mock(DatastreamRepository.class),
                                                  parameterRepository,
                                                  mock(EntityManager.class));
        injectLock(service);
        ProcedureEntity existing = new ProcedureEntity();
        Set<ParameterEntity<?>> oldParameters =
            parameters(parameter(ParameterFactory.EntityType.PROCEDURE, "old", "1"));
        existing.setParameters(oldParameters);
        ProcedureEntity toMerge = new ProcedureEntity();
        toMerge.setParameters(null);

        service.merge(existing, toMerge);

        assertSame(oldParameters, existing.getParameters());
        verifyNoInteractions(parameterRepository);
    }
}
