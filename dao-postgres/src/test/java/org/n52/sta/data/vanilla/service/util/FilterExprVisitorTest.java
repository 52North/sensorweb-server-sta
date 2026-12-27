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
import org.n52.series.db.beans.DataEntity;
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
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The $filter string functions startswith/endswith/substringof must treat
 * the literal as plain text: LIKE wildcards ({@code %}, {@code _}) inside it
 * must be escaped instead of acting as pattern wildcards. On Observation
 * {@code result} (stored across the category and text columns) the two
 * column checks must be combined with OR, not concatenated into a text
 * expression where a boolean predicate is required. These tests parse real
 * $filter strings through the OData parser used in production and record
 * what the criteria builder is asked to build.
 */
public class FilterExprVisitorTest {

    /** Records like patterns, concat and or invocations on the builder. */
    private static class RecordingBuilder extends HibernateSpatialCriteriaBuilderImpl {
        private final List<String> likePatterns = new ArrayList<>();
        private final List<Character> likeEscapes = new ArrayList<>();
        private final Map<Object, Object> literalValues = new IdentityHashMap<>();
        private int concatCalls;
        private int orCalls;

        RecordingBuilder() {
            super(new CriteriaBuilderImpl(null));
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> Expression<T> literal(T value) {
            Expression<T> expression = (Expression<T>) proxyExpression(value.getClass());
            literalValues.put(expression, value);
            return expression;
        }

        @Override
        public Predicate like(Expression<String> x, Expression<String> pattern) {
            likePatterns.add((String) literalValues.get(pattern));
            likeEscapes.add(null);
            return proxyPredicate();
        }

        @Override
        public Predicate like(Expression<String> x, Expression<String> pattern, char escapeChar) {
            likePatterns.add((String) literalValues.get(pattern));
            likeEscapes.add(escapeChar);
            return proxyPredicate();
        }

        @Override
        public Expression<String> concat(Expression<String> x, Expression<String> y) {
            concatCalls++;
            return proxyExpression(String.class);
        }

        @Override
        public Predicate or(Expression<Boolean> x, Expression<Boolean> y) {
            orCalls++;
            return proxyPredicate();
        }
    }

    private static Expression<String> proxyExpression(Class<?> javaType) {
        return (Expression<String>) Proxy.newProxyInstance(FilterExprVisitorTest.class.getClassLoader(),
                                                           new Class<?>[] {Expression.class},
                                                           (proxy, method, args) -> {
                                                               if (method.getName().equals("getJavaType")) {
                                                                   return javaType;
                                                               }
                                                               throw new UnsupportedOperationException(
                                                                   method.getName());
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
    private static <T> Root<T> proxyRoot(Class<T> javaType) {
        Path<String> path = (Path<String>) Proxy.newProxyInstance(
            FilterExprVisitorTest.class.getClassLoader(),
            new Class<?>[] {Path.class},
            (proxy, method, args) -> {
                if (method.getName().equals("getJavaType")) {
                    return String.class;
                }
                throw new UnsupportedOperationException(method.getName());
            });
        return (Root<T>) Proxy.newProxyInstance(
            FilterExprVisitorTest.class.getClassLoader(),
            new Class<?>[] {Root.class},
            (proxy, method, args) -> {
                if (method.getName().equals("getJavaType")) {
                    return javaType;
                }
                if (method.getName().equals("get")) {
                    return path;
                }
                throw new UnsupportedOperationException(method.getName());
            });
    }

    private RecordingBuilder builderFor(String filter, Class<?> rootType) throws Exception {
        QueryOptions options = new QueryOptionsFactory().createQueryOptions("$filter=" + filter);
        Expr expr = (Expr) options.getFilterFilter().getFilter();
        RecordingBuilder builder = new RecordingBuilder();
        CriteriaQuery<?> query = (CriteriaQuery<?>) Proxy.newProxyInstance(
            getClass().getClassLoader(),
            new Class<?>[] {CriteriaQuery.class},
            (proxy, method, args) -> {
                throw new UnsupportedOperationException(method.getName());
            });
        expr.accept(new FilterExprVisitor<>(proxyRoot(rootType), query, builder));
        return builder;
    }

    @Test
    public void likeWildcardsInLiteralAreEscaped() throws Exception {
        RecordingBuilder builder = builderFor("startswith(name,'a%b_c')", PlatformEntity.class);
        assertEquals(1, builder.likePatterns.size());
        assertEquals("a\\%b\\_c%", builder.likePatterns.get(0));
        assertEquals(Character.valueOf('\\'), builder.likeEscapes.get(0));

        builder = builderFor("endswith(name,'a%b_c')", PlatformEntity.class);
        assertEquals("%a\\%b\\_c", builder.likePatterns.get(0));
        assertEquals(Character.valueOf('\\'), builder.likeEscapes.get(0));

        builder = builderFor("substringof('a%b_c',name)", PlatformEntity.class);
        assertEquals("%a\\%b\\_c%", builder.likePatterns.get(0));
        assertEquals(Character.valueOf('\\'), builder.likeEscapes.get(0));
    }

    @Test
    public void plainLiteralKeepsWorking() throws Exception {
        RecordingBuilder builder = builderFor("startswith(name,'thing')", PlatformEntity.class);
        assertEquals("thing%", builder.likePatterns.get(0));
    }

    @Test
    public void resultStringFilterCombinesColumnsWithOr() throws Exception {
        RecordingBuilder builder = builderFor("startswith(result,'abc')", DataEntity.class);
        assertEquals(2, builder.likePatterns.size());
        assertTrue(builder.likePatterns.stream().allMatch("abc%"::equals));
        assertEquals(1, builder.orCalls);
        assertEquals(0, builder.concatCalls);
    }
}
