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
package org.n52.sta.data.vanilla.service.util;

import org.hibernate.query.criteria.internal.CriteriaBuilderImpl;
import org.junit.jupiter.api.Test;
import org.n52.series.db.beans.PlatformEntity;
import org.n52.shetland.oasis.odata.query.option.QueryOptions;
import org.n52.svalbard.odata.core.QueryOptionsFactory;
import org.n52.svalbard.odata.core.expr.Expr;

import javax.persistence.criteria.CriteriaQuery;
import javax.persistence.criteria.Expression;
import javax.persistence.criteria.Path;
import javax.persistence.criteria.Predicate;
import javax.persistence.criteria.Root;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A $filter comparison with the literal on the left-hand side
 * (e.g. {@code 'a' lt name}) must mean the same as the member-first form
 * ({@code name gt 'a'}). These tests parse real $filter strings through the
 * OData parser used in production and record which comparison the criteria
 * builder is asked to build for the {@code name} path.
 */
public class FilterExprVisitorTest {

    /** Records the comparison methods invoked on the criteria builder. */
    private static class RecordingBuilder extends HibernateSpatialCriteriaBuilderImpl {
        private final List<String> comparisons = new ArrayList<>();

        RecordingBuilder() {
            super(new CriteriaBuilderImpl(null));
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> Expression<T> literal(T value) {
            return (Expression<T>) proxyExpression(value.getClass());
        }

        @Override
        public Predicate equal(Expression<?> x, Object y) {
            comparisons.add("equal");
            return proxyPredicate();
        }

        @Override
        public Predicate notEqual(Expression<?> x, Object y) {
            comparisons.add("notEqual");
            return proxyPredicate();
        }

        @Override
        public Predicate equal(Expression<?> x, Expression<?> y) {
            comparisons.add("equal");
            return proxyPredicate();
        }

        @Override
        public Predicate notEqual(Expression<?> x, Expression<?> y) {
            comparisons.add("notEqual");
            return proxyPredicate();
        }

        @Override
        public <Y extends Comparable<? super Y>> Predicate lessThan(Expression<? extends Y> x,
                                                                    Expression<? extends Y> y) {
            comparisons.add("lessThan");
            return proxyPredicate();
        }

        @Override
        public <Y extends Comparable<? super Y>> Predicate lessThanOrEqualTo(Expression<? extends Y> x,
                                                                             Expression<? extends Y> y) {
            comparisons.add("lessThanOrEqualTo");
            return proxyPredicate();
        }

        @Override
        public <Y extends Comparable<? super Y>> Predicate greaterThan(Expression<? extends Y> x,
                                                                       Expression<? extends Y> y) {
            comparisons.add("greaterThan");
            return proxyPredicate();
        }

        @Override
        public <Y extends Comparable<? super Y>> Predicate greaterThanOrEqualTo(Expression<? extends Y> x,
                                                                                Expression<? extends Y> y) {
            comparisons.add("greaterThanOrEqualTo");
            return proxyPredicate();
        }
    }

    private static Expression<?> proxyExpression(Class<?> javaType) {
        return (Expression<?>) Proxy.newProxyInstance(FilterExprVisitorTest.class.getClassLoader(),
                                                      new Class<?>[] {Expression.class},
                                                      (proxy, method, args) -> {
                                                          if (method.getName().equals("getJavaType")) {
                                                              return javaType;
                                                          }
                                                          throw new UnsupportedOperationException(method.getName());
                                                      });
    }

    private static Predicate proxyPredicate() {
        return (Predicate) Proxy.newProxyInstance(FilterExprVisitorTest.class.getClassLoader(),
                                                  new Class<?>[] {Predicate.class},
                                                  (proxy, method, args) -> {
                                                      throw new UnsupportedOperationException(method.getName());
                                                  });
    }

    @SuppressWarnings("unchecked")
    private static Root<PlatformEntity> proxyRoot() {
        Path<String> namePath = (Path<String>) Proxy.newProxyInstance(
            FilterExprVisitorTest.class.getClassLoader(),
            new Class<?>[] {Path.class},
            (proxy, method, args) -> {
                if (method.getName().equals("getJavaType")) {
                    return String.class;
                }
                throw new UnsupportedOperationException(method.getName());
            });
        return (Root<PlatformEntity>) Proxy.newProxyInstance(
            FilterExprVisitorTest.class.getClassLoader(),
            new Class<?>[] {Root.class},
            (proxy, method, args) -> {
                if (method.getName().equals("getJavaType")) {
                    return PlatformEntity.class;
                }
                if (method.getName().equals("get")) {
                    return namePath;
                }
                throw new UnsupportedOperationException(method.getName());
            });
    }

    private List<String> comparisonsFor(String filter) throws Exception {
        QueryOptions options = new QueryOptionsFactory().createQueryOptions("$filter=" + filter);
        Expr expr = (Expr) options.getFilterFilter().getFilter();
        RecordingBuilder builder = new RecordingBuilder();
        CriteriaQuery<?> query = (CriteriaQuery<?>) Proxy.newProxyInstance(
            getClass().getClassLoader(),
            new Class<?>[] {CriteriaQuery.class},
            (proxy, method, args) -> {
                throw new UnsupportedOperationException(method.getName());
            });
        expr.accept(new FilterExprVisitor<>(proxyRoot(), query, builder));
        return builder.comparisons;
    }

    @Test
    public void memberFirstComparisonsKeepTheirOperator() throws Exception {
        assertEquals(Collections.singletonList("lessThan"), comparisonsFor("name lt 'a'"));
        assertEquals(Collections.singletonList("lessThanOrEqualTo"), comparisonsFor("name le 'a'"));
        assertEquals(Collections.singletonList("greaterThan"), comparisonsFor("name gt 'a'"));
        assertEquals(Collections.singletonList("greaterThanOrEqualTo"), comparisonsFor("name ge 'a'"));
        assertEquals(Collections.singletonList("equal"), comparisonsFor("name eq 'a'"));
        assertEquals(Collections.singletonList("notEqual"), comparisonsFor("name ne 'a'"));
    }

    @Test
    public void literalFirstComparisonsAreFlipped() throws Exception {
        // 'a' lt name  <=>  name gt 'a'
        assertEquals(Collections.singletonList("greaterThan"), comparisonsFor("'a' lt name"));
        // 'a' le name  <=>  name ge 'a'
        assertEquals(Collections.singletonList("greaterThanOrEqualTo"), comparisonsFor("'a' le name"));
        // 'a' gt name  <=>  name lt 'a'
        assertEquals(Collections.singletonList("lessThan"), comparisonsFor("'a' gt name"));
        // 'a' ge name  <=>  name le 'a'
        assertEquals(Collections.singletonList("lessThanOrEqualTo"), comparisonsFor("'a' ge name"));
        // Equality is symmetric.
        assertEquals(Collections.singletonList("equal"), comparisonsFor("'a' eq name"));
        assertEquals(Collections.singletonList("notEqual"), comparisonsFor("'a' ne name"));
    }
}
