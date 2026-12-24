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

import org.junit.jupiter.api.Test;
import org.n52.series.db.beans.PlatformEntity;
import org.n52.shetland.filter.ExpandFilter;
import org.n52.shetland.filter.ExpandItem;
import org.n52.shetland.filter.SkipTopFilter;
import org.n52.shetland.oasis.odata.query.option.QueryOptions;
import org.n52.shetland.ogc.filter.FilterClause;
import org.n52.shetland.ogc.filter.FilterConstants;
import org.n52.sta.api.CollectionWrapper;
import org.n52.sta.api.dto.ThingDTO;
import org.n52.sta.data.vanilla.OffsetLimitBasedPageRequest;
import org.n52.sta.data.vanilla.repositories.EntityGraphRepository;
import org.n52.sta.data.vanilla.repositories.ThingRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpMethod;

import javax.persistence.EntityManager;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * Regression tests for the {@code @iot.nextLink} pagination flag computed by
 * {@link AbstractSensorThingsEntityServiceImpl#createCollectionWrapperAndExpand}.
 * A next page exists iff the elements already returned ({@code $skip} plus the
 * size of the current page) are fewer than the total number of matching
 * entities.
 */
public class AbstractSensorThingsEntityServiceImplTest {

    private final TestService service = new TestService(mock(EntityManager.class));

    @Test
    public void firstPageOfTwoHasNextPage() {
        // 2 matching entities, $top=1: the first page must advertise a next page
        CollectionWrapper wrapper = service.createCollectionWrapperAndExpand(
            queryOptions(1, null, false), page(1, 0, 1, 2));
        assertTrue(wrapper.hasNextPage());
    }

    @Test
    public void lastPageHasNoNextPage() {
        // 2 matching entities, $top=1, $skip=1: this is the last page
        CollectionWrapper wrapper = service.createCollectionWrapperAndExpand(
            queryOptions(1, 1L, false), page(1, 1, 1, 2));
        assertFalse(wrapper.hasNextPage());
    }

    @Test
    public void exactFitPageHasNoNextPage() {
        // 2 matching entities, $top=2: everything fits on one page
        CollectionWrapper wrapper = service.createCollectionWrapperAndExpand(
            queryOptions(2, null, false), page(2, 0, 2, 2));
        assertFalse(wrapper.hasNextPage());
    }

    @Test
    public void middlePageHasNextPage() {
        // 5 matching entities, $top=2, $skip=2: one more element follows
        CollectionWrapper wrapper = service.createCollectionWrapperAndExpand(
            queryOptions(2, 2L, false), page(2, 2, 2, 5));
        assertTrue(wrapper.hasNextPage());
    }

    @Test
    public void emptyCollectionHasNoNextPage() {
        CollectionWrapper wrapper = service.createCollectionWrapperAndExpand(
            queryOptions(10, null, false), page(0, 0, 10, 0));
        assertFalse(wrapper.hasNextPage());
    }

    @Test
    public void expandedFirstPageOfTwoHasNextPage() {
        CollectionWrapper wrapper = service.createCollectionWrapperAndExpand(
            queryOptions(1, null, true), page(1, 0, 1, 2));
        assertTrue(wrapper.hasNextPage());
    }

    @Test
    public void expandedExactFitPageHasNoNextPage() {
        CollectionWrapper wrapper = service.createCollectionWrapperAndExpand(
            queryOptions(2, null, true), page(2, 0, 2, 2));
        assertFalse(wrapper.hasNextPage());
    }

    private QueryOptions queryOptions(long top, Long skip, boolean expand) {
        Set<FilterClause> filters = new HashSet<>();
        filters.add(new SkipTopFilter(FilterConstants.SkipTopOperator.Top, top));
        if (skip != null) {
            filters.add(new SkipTopFilter(FilterConstants.SkipTopOperator.Skip, skip));
        }
        if (expand) {
            filters.add(new ExpandFilter(new ExpandItem("Locations",
                                                       new QueryOptions("", new HashSet<>()))));
        }
        return new QueryOptions("", filters);
    }

    private Page<PlatformEntity> page(int contentSize, int skip, int top, long total) {
        List<PlatformEntity> content = new ArrayList<>();
        for (int i = 0; i < contentSize; i++) {
            content.add(new PlatformEntity());
        }
        return new PageImpl<>(content, new OffsetLimitBasedPageRequest(skip, top), total);
    }

    /**
     * Minimal concrete service: entity wrapping and expand fetching are stubbed
     * out so only the pagination logic under test runs.
     */
    private static class TestService
        extends AbstractSensorThingsEntityServiceImpl<ThingRepository, ThingDTO, PlatformEntity> {

        TestService(EntityManager em) {
            super(null, em, PlatformEntity.class);
        }

        @Override
        ThingDTO createWrapper(PlatformEntity entity, QueryOptions queryOptions) {
            return null;
        }

        @Override
        protected EntityGraphRepository.FetchGraph[] createFetchGraph(ExpandFilter expandOption) {
            return new EntityGraphRepository.FetchGraph[0];
        }

        @Override
        protected PlatformEntity fetchExpandEntitiesWithFilter(PlatformEntity entity,
                                                               ExpandFilter expandOption) {
            return entity;
        }

        @Override
        protected Specification<PlatformEntity> byRelatedEntityFilter(String relatedId,
                                                                      String relatedType,
                                                                      String ownId) {
            return null;
        }

        @Override
        protected PlatformEntity createOrfetch(PlatformEntity entity) {
            return entity;
        }

        @Override
        protected PlatformEntity updateEntity(String id, PlatformEntity entity, HttpMethod method) {
            return entity;
        }

        @Override
        protected PlatformEntity createOrUpdate(PlatformEntity entity) {
            return entity;
        }

        @Override
        protected PlatformEntity merge(PlatformEntity existing, PlatformEntity toMerge) {
            return existing;
        }

        @Override
        protected void delete(String id) {
        }
    }
}
